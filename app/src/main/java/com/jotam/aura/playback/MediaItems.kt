package com.jotam.aura.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.jotam.aura.data.Song

fun Song.toMediaItem(): MediaItem {
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        .setAlbumArtist(artist)
        .setTrackNumber(trackNumber.takeIf { it > 0 })
        .setRecordingYear(year.takeIf { it > 0 })
        .setArtworkUri(albumArtUri)
        .setIsBrowsable(false)
        .setIsPlayable(true)
        .build()

    return MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(uri)
        // El URI se pierde al cruzar el proceso del servicio: lo guardamos aquí para restaurarlo.
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
        .setMediaMetadata(metadata)
        .build()
}

/** Reconstruye una canción a partir de la cola cuando no está en la biblioteca en memoria. */
fun MediaItem.toFallbackSong(): Song = Song(
    id = mediaId.toLongOrNull() ?: -1L,
    title = mediaMetadata.title?.toString().orEmpty(),
    artist = mediaMetadata.artist?.toString().orEmpty(),
    artistId = 0L,
    album = mediaMetadata.albumTitle?.toString().orEmpty(),
    albumId = 0L,
    durationMs = 0L,
    trackNumber = mediaMetadata.trackNumber ?: 0,
    year = mediaMetadata.recordingYear ?: 0,
    path = "",
    sizeBytes = 0L,
    dateAddedSeconds = 0L,
    mimeType = "",
    uriString = (requestMetadata.mediaUri ?: localConfiguration?.uri)?.toString().orEmpty(),
)
