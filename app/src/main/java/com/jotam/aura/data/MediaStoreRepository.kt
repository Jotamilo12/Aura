package com.jotam.aura.data

import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.database.getIntOrNull
import androidx.core.database.getLongOrNull
import androidx.core.database.getStringOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.io.File

/** Lee la música local del dispositivo a través de MediaStore. */
class MediaStoreRepository(private val context: Context) {

    private val collection: Uri
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

    /**
     * [onProgress] se llama desde el hilo de entrada/salida mientras se recorre el
     * cursor, como mucho unas cien veces por escaneo, para alimentar la barra de
     * porcentaje sin inundar la interfaz de actualizaciones.
     */
    suspend fun loadSongs(
        minDurationMs: Long,
        onProgress: (ScanProgress) -> Unit = {},
    ): List<Song> = withContext(Dispatchers.IO) {
        onProgress(ScanProgress(phase = ScanPhase.STARTING))

        // En Android 11+ el género viene en la propia fila; antes hay que cruzarlo
        // con la tabla de géneros, así que se prepara el índice una sola vez.
        val genreColumn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) MediaStore.Audio.Media.GENRE else null
        val legacyGenres = if (genreColumn == null) {
            onProgress(ScanProgress(phase = ScanPhase.GENRES))
            loadGenresBySongId()
        } else {
            emptyMap()
        }

        val projection = listOfNotNull(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ARTIST_ID,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.MIME_TYPE,
            genreColumn,
        ).toTypedArray()
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        val result = ArrayList<Song>()
        // El recorrido entero va protegido, no solo la consulta: si una fila viene
        // rara o el proveedor se cae a media lectura, se guarda lo que se alcanzó a
        // leer en vez de dejar que el fallo suba y cierre la app durante el escaneo.
        runCatching {
            context.contentResolver.query(collection, projection, selection, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val artistIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST_ID)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
                val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val genreCol = genreColumn?.let { cursor.getColumnIndex(it) } ?: -1

                val total = cursor.count
                // Un aviso por cada 1 % del cursor: con 2000 canciones son cien avisos,
                // bastantes para que la barra avance sola y pocos para no ahogar la interfaz.
                val step = (total / 100).coerceAtLeast(1)
                var row = 0
                var lastTitle = ""

                while (cursor.moveToNext()) {
                    row++
                    if (row % step == 0 || row == total) {
                        onProgress(ScanProgress(ScanPhase.READING, row, total, result.size, lastTitle))
                    }

                    val duration = cursor.getLongOrNull(durationCol) ?: 0L
                    if (duration < minDurationMs) continue

                    val id = cursor.getLong(idCol)
                    val path = cursor.getStringOrNull(dataCol).orEmpty()
                    // MediaStore tarda en olvidar los ficheros borrados: sus filas fantasma
                    // llenaban la app de canciones que solo daban error al reproducirlas.
                    if (path.isNotEmpty() && !File(path).exists()) continue
                    // Notas de voz y audios recibidos por mensajería: no son música.
                    if (isMessagingAudio(path)) continue
                    val rawTitle = cursor.getStringOrNull(titleCol)?.takeIf { it.isNotBlank() }
                        ?: path.substringAfterLast('/').substringBeforeLast('.')
                    lastTitle = rawTitle
                    // El número de pista viene como disco*1000 + pista en muchos ficheros.
                    val rawTrack = cursor.getIntOrNull(trackCol) ?: 0

                    result += Song(
                        id = id,
                        title = rawTitle,
                        artist = cursor.getStringOrNull(artistCol).sanitizeTag(),
                        artistId = cursor.getLongOrNull(artistIdCol) ?: 0L,
                        album = cursor.getStringOrNull(albumCol).sanitizeTag(),
                        albumId = cursor.getLongOrNull(albumIdCol) ?: 0L,
                        durationMs = duration,
                        trackNumber = if (rawTrack > 1000) rawTrack % 1000 else rawTrack,
                        year = cursor.getIntOrNull(yearCol) ?: 0,
                        path = path,
                        sizeBytes = cursor.getLongOrNull(sizeCol) ?: 0L,
                        dateAddedSeconds = cursor.getLongOrNull(dateCol) ?: 0L,
                        mimeType = cursor.getStringOrNull(mimeCol).orEmpty(),
                        uriString = ContentUris.withAppendedId(collection, id).toString(),
                        genre = if (genreCol >= 0) {
                            cursor.getStringOrNull(genreCol).sanitizeGenre()
                        } else {
                            legacyGenres[id].sanitizeGenre()
                        },
                    )
                }
            }
        }
        onProgress(ScanProgress(phase = ScanPhase.FINISHING, found = result.size))
        result
    }

    /**
     * Antes de Android 11 el género no está en la fila de la canción: hay que recorrer
     * la tabla de géneros y sus miembros. Se hace una sola vez por escaneo.
     */
    private fun loadGenresBySongId(): Map<Long, String> {
        val byId = HashMap<Long, String>()
        // Igual que arriba: el género es un adorno, y ninguna rareza de la tabla de
        // géneros puede llevarse por delante el escaneo entero.
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME),
                null,
                null,
                null,
            )?.use { genres ->
                val idCol = genres.getColumnIndexOrThrow(MediaStore.Audio.Genres._ID)
                val nameCol = genres.getColumnIndexOrThrow(MediaStore.Audio.Genres.NAME)
                while (genres.moveToNext()) {
                    val name = genres.getStringOrNull(nameCol).sanitizeGenre()
                    if (name.isEmpty()) continue
                    val genreId = genres.getLong(idCol)
                    runCatching {
                        context.contentResolver.query(
                            MediaStore.Audio.Genres.Members.getContentUri("external", genreId),
                            arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID),
                            null,
                            null,
                            null,
                        )?.use { members ->
                            val audioCol =
                                members.getColumnIndexOrThrow(MediaStore.Audio.Genres.Members.AUDIO_ID)
                            while (members.moveToNext()) byId[members.getLong(audioCol)] = name
                        }
                    }
                }
            }
        }
        return byId
    }

    /** Emite cada vez que MediaStore cambia, para refrescar la biblioteca sin reiniciar la app. */
    fun observeChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        context.contentResolver.registerContentObserver(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            true,
            observer,
        )
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }
}

private fun String?.sanitizeTag(): String =
    if (this == null || this == MediaStore.UNKNOWN_STRING || this.isBlank()) "" else this

/**
 * Muchos ficheros guardan el género como el número del catálogo ID3 ("(13)", "17"),
 * que no le dice nada a nadie; esos se descartan igual que los vacíos.
 */
private fun String?.sanitizeGenre(): String {
    val clean = sanitizeTag().trim()
    if (clean.isEmpty()) return ""
    return if (clean.trim('(', ')').toIntOrNull() != null) "" else clean
}
