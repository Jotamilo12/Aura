package com.jotam.aura.util

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.core.net.toUri
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.key.Keyer
import coil.request.Options
import com.jotam.aura.data.ArtworkKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Buffer

/**
 * Resuelve la carátula en tres pasos: la descargada por el usuario (Cover Art Archive),
 * la que MediaStore asocia al álbum y, si no existe, la incrustada en el fichero de audio.
 */
class ArtworkFetcher(
    private val context: Context,
    private val key: ArtworkKey,
) : Fetcher {

    override suspend fun fetch(): FetchResult? = withContext(Dispatchers.IO) {
        readDownloaded() ?: readFromMediaStore() ?: readEmbedded()
    }

    private fun readDownloaded(): FetchResult? {
        if (key.albumId <= 0L) return null
        val file = java.io.File(java.io.File(context.filesDir, "covers"), "${key.albumId}.jpg")
        if (!runCatching { file.isFile }.getOrDefault(false)) return null
        return runCatching { toResult(file.readBytes()) }.getOrNull()
    }

    private fun readFromMediaStore(): FetchResult? {
        if (key.albumId <= 0L) return null
        val uri = ContentUris.withAppendedId(ALBUM_ART_BASE, key.albumId)
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                if (bytes.isEmpty()) null else toResult(bytes)
            }
        }.getOrNull()
    }

    private fun readEmbedded(): FetchResult? {
        if (key.sourceUri.isBlank()) return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, key.sourceUri.toUri())
            retriever.embeddedPicture?.takeIf { it.isNotEmpty() }?.let(::toResult)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun toResult(bytes: ByteArray): FetchResult = SourceResult(
        source = ImageSource(Buffer().apply { write(bytes) }, context),
        mimeType = null,
        dataSource = DataSource.DISK,
    )

    class Factory(private val context: Context) : Fetcher.Factory<ArtworkKey> {
        override fun create(data: ArtworkKey, options: Options, imageLoader: ImageLoader): Fetcher =
            ArtworkFetcher(context, data)
    }

    private companion object {
        val ALBUM_ART_BASE: Uri = "content://media/external/audio/albumart".toUri()
    }
}

/** Sin esto Coil no cachearía en memoria las claves personalizadas. */
class ArtworkKeyer : Keyer<ArtworkKey> {
    override fun key(data: ArtworkKey, options: Options): String =
        if (data.albumId > 0L) "album:${data.albumId}" else "song:${data.sourceUri}"
}
