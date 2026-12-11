package com.jotam.aura.playback

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.jotam.aura.R
import com.jotam.aura.appContainer
import com.jotam.aura.data.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** Biblioteca accesible sin abrir la pantalla del teléfono, también por MediaBrowserCompat. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
open class CarMediaLibrary(
    private val context: Context,
    private val scope: CoroutineScope,
) : MediaLibrarySession.Callback {
    private fun root(): MediaItem = MediaItem.Builder()
        .setMediaId(ROOT)
        .setMediaMetadata(MediaMetadata.Builder()
            .setTitle(context.getString(R.string.nav_songs))
            .setIsBrowsable(true).setIsPlayable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED).build())
        .build()

    // El navegador antiguo puede bloquear esperando la raíz: siempre es inmediata.
    override fun onGetLibraryRoot(
        session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?,
    ): ListenableFuture<LibraryResult<MediaItem>> =
        Futures.immediateFuture(LibraryResult.ofItem(root(), params))

    override fun onGetChildren(
        session: MediaLibrarySession, browser: MediaSession.ControllerInfo,
        parentId: String, page: Int, pageSize: Int, params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = libraryRequest {
        if (parentId != ROOT) return@libraryRequest LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        val songs = songs()
        LibraryResult.ofItemList(CarCatalog.page(songs, page, pageSize).map { it.toMediaItem() }, params)
    }

    override fun onGetItem(
        session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String,
    ): ListenableFuture<LibraryResult<MediaItem>> {
        if (mediaId == ROOT) return Futures.immediateFuture(LibraryResult.ofItem(root(), null))
        return libraryRequest {
            val song = songs().firstOrNull { it.id.toString() == mediaId }
            if (song == null) LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            else LibraryResult.ofItem(song.toMediaItem(), null)
        }
    }

    override fun onSearch(
        session: MediaLibrarySession, browser: MediaSession.ControllerInfo,
        query: String, params: LibraryParams?,
    ): ListenableFuture<LibraryResult<Void>> = libraryRequest {
        val found = search(songs(), query)
        session.notifySearchResultChanged(browser, query, found.size, params)
        LibraryResult.ofVoid(params)
    }

    override fun onGetSearchResult(
        session: MediaLibrarySession, browser: MediaSession.ControllerInfo,
        query: String, page: Int, pageSize: Int, params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = libraryRequest {
        val found = search(songs(), query)
        LibraryResult.ofItemList(CarCatalog.page(found, page, pageSize).map { it.toMediaItem() }, params)
    }

    override fun onAddMediaItems(
        mediaSession: MediaSession, controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>,
    ): ListenableFuture<MutableList<MediaItem>> = request {
        // La interfaz propia ya aporta el URI. El coche normalmente solo aporta el ID.
        val index = if (mediaItems.any { it.localConfiguration == null && it.requestMetadata.mediaUri == null })
            songs().associateBy { it.id.toString() } else emptyMap()
        mediaItems.map { item ->
            index[item.mediaId]?.toMediaItem() ?: item.localConfiguration?.let { item }
                ?: item.requestMetadata.mediaUri?.let { item.buildUpon().setUri(it).build() }
                ?: throw IllegalArgumentException("Canción no disponible: ${item.mediaId}")
        }.toMutableList()
    }

    override fun onSetMediaItems(
        mediaSession: MediaSession, controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long,
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        val selected = mediaItems.singleOrNull()
        // playFromMediaId/playFromSearch llegan sin URI. Cargamos una cola completa
        // para que siguiente/anterior funcionen después de elegir desde el coche.
        if (selected != null && (controller.packageName != context.packageName ||
                (selected.localConfiguration == null && selected.requestMetadata.mediaUri == null))) {
            return request {
                val all = songs()
                val query = selected.requestMetadata.searchQuery
                val queue = if (query != null) search(all, query) else all
                val uri = selected.requestMetadata.mediaUri ?: selected.localConfiguration?.uri
                val index = if (query != null) 0 else queue.indexOfFirst {
                    it.id.toString() == selected.mediaId || (uri != null && it.uri == uri)
                }
                require(queue.isNotEmpty() && index >= 0) { "Canción no disponible" }
                MediaSession.MediaItemsWithStartPosition(
                    queue.map { it.toMediaItem() }, index,
                    if (startPositionMs == C.TIME_UNSET) 0L else startPositionMs.coerceAtLeast(0L),
                )
            }
        }
        return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
    }

    private suspend fun songs(): List<Song> {
        val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
            else Manifest.permission.READ_EXTERNAL_STORAGE
        if (ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED)
            throw SecurityException("Abre Aura en el teléfono y permite el acceso a tu música")
        val library = context.appContainer.library
        library.ensureLoaded()
        withTimeout(15_000L) { library.hasScanned.first { it } }
        // songs se publica antes de hasScanned, sin la carrera del índice derivado.
        val snapshot = library.songs.value
        return withContext(Dispatchers.Default) { snapshot.sortedBy { it.titleKey } }
    }

    private suspend fun search(songs: List<Song>, query: String): List<Song> = withContext(Dispatchers.Default) {
        val key = CarCatalog.searchKey(query)
        songs.filter { CarCatalog.searchKey("${it.title} ${it.artist} ${it.album}").contains(key) }
    }

    private fun <T : Any> libraryRequest(block: suspend () -> LibraryResult<T>): ListenableFuture<LibraryResult<T>> = request {
        try { block() }
        catch (error: SecurityException) { LibraryResult.ofError<T>(SessionError.ERROR_PERMISSION_DENIED) }
    }

    private fun <T> request(block: suspend () -> T): ListenableFuture<T> {
        val result = SettableFuture.create<T>()
        val job = scope.launch {
            try { result.set(block()) }
            catch (error: CancellationException) { result.cancel(false); throw error }
            catch (error: Exception) { result.setException(error) }
        }
        result.addListener({ if (result.isCancelled) job.cancel() }, { it.run() })
        return result
    }

    companion object { private const val ROOT = "aura:library" }
}
