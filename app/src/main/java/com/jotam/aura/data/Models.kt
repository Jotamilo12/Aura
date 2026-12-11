package com.jotam.aura.data

import android.net.Uri
import androidx.core.net.toUri
import kotlinx.serialization.Serializable

/** Clave usada por Coil para resolver la carátula (primero MediaStore, luego la incrustada en el fichero). */
data class ArtworkKey(val albumId: Long, val sourceUri: String)

data class Song(
    val id: Long,
    val title: String,
    /** Vacío cuando MediaStore no conoce el artista; la UI muestra el texto traducido. */
    val artist: String,
    val artistId: Long,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val trackNumber: Int,
    val year: Int,
    val path: String,
    val sizeBytes: Long,
    val dateAddedSeconds: Long,
    val mimeType: String,
    val uriString: String,
    /** Vacío cuando el fichero no trae etiqueta de género. */
    val genre: String = "",
) {
    val uri: Uri get() = uriString.toUri()
    val artworkKey: ArtworkKey get() = ArtworkKey(albumId, uriString)

    /** URI de carátula de MediaStore, usada por la notificación y la pantalla de bloqueo. */
    val albumArtUri: Uri?
        get() = if (albumId > 0) android.content.ContentUris.withAppendedId(ALBUM_ART_BASE, albumId) else null

    val folderPath: String get() = path.substringBeforeLast('/', "")

    /** Texto usado para buscar sin importar mayúsculas ni acentos. */
    val searchIndex: String by lazy(LazyThreadSafetyMode.PUBLICATION) { "$title $artist $album".normalizeForSearch() }

    /**
     * Claves de orden, ya limpias de acentos y en minúsculas, calculadas una sola vez
     * por canción. Ordenar una biblioteca grande compara decenas de miles de veces, y
     * normalizar el texto dentro de cada comparación dejaba la pantalla congelada
     * varios segundos cada vez que se abría la lista.
     */
    val titleKey: String by lazy(LazyThreadSafetyMode.PUBLICATION) { title.normalizeForSearch() }
    val artistKey: String by lazy(LazyThreadSafetyMode.PUBLICATION) { artist.normalizeForSearch() }
    val albumKey: String by lazy(LazyThreadSafetyMode.PUBLICATION) { album.normalizeForSearch() }
    val genreKey: String by lazy(LazyThreadSafetyMode.PUBLICATION) { genre.normalizeForSearch() }

    companion object {
        val ALBUM_ART_BASE: Uri = "content://media/external/audio/albumart".toUri()
    }
}

data class Album(
    val id: Long,
    val title: String,
    val artist: String,
    val year: Int,
    val songs: List<Song>,
) {
    val songCount: Int get() = songs.size
    val artworkKey: ArtworkKey? get() = songs.firstOrNull()?.artworkKey
    val titleKey: String by lazy(LazyThreadSafetyMode.PUBLICATION) { title.normalizeForSearch() }
    val artistKey: String by lazy(LazyThreadSafetyMode.PUBLICATION) { artist.normalizeForSearch() }
}

data class Artist(
    val id: Long,
    val name: String,
    val songs: List<Song>,
) {
    val songCount: Int get() = songs.size
    val albumCount: Int get() = songs.map { it.albumId }.distinct().size
    val artworkKey: ArtworkKey? get() = songs.firstOrNull()?.artworkKey
    val nameKey: String by lazy(LazyThreadSafetyMode.PUBLICATION) { name.normalizeForSearch() }
}

/** Canciones que comparten etiqueta de género. */
data class Genre(
    val name: String,
    val songs: List<Song>,
) {
    val songCount: Int get() = songs.size
    val artworkKey: ArtworkKey? get() = songs.firstOrNull()?.artworkKey
    val nameKey: String by lazy(LazyThreadSafetyMode.PUBLICATION) { name.normalizeForSearch() }
}

/** En qué anda el escaneo, para que la pantalla de carga diga algo concreto. */
enum class ScanPhase { STARTING, GENRES, READING, FINISHING }

/**
 * Avance del escaneo de MediaStore. [total] es el número de filas que devolvió la
 * consulta, así que el porcentaje es real y no una animación de adorno. Mientras no
 * se conoce el total (al arrancar o leyendo la tabla de géneros) la barra se muestra
 * en modo indeterminado.
 */
data class ScanProgress(
    val phase: ScanPhase = ScanPhase.STARTING,
    val processed: Int = 0,
    val total: Int = 0,
    val found: Int = 0,
    val currentTitle: String = "",
) {
    /** Sin total todavía: la barra se mueve sola en vez de marcar un porcentaje. */
    val isIndeterminate: Boolean get() = phase != ScanPhase.FINISHING && total <= 0

    val fraction: Float
        get() = when {
            phase == ScanPhase.FINISHING -> 1f
            total <= 0 -> 0f
            else -> (processed.toFloat() / total).coerceIn(0f, 1f)
        }
}

data class MusicFolder(
    val path: String,
    val songs: List<Song>,
) {
    val name: String get() = path.substringAfterLast('/', path).ifBlank { path }
    val songCount: Int get() = songs.size
    val nameKey: String by lazy(LazyThreadSafetyMode.PUBLICATION) { name.normalizeForSearch() }
}

@Serializable
data class Playlist(
    val id: String,
    val name: String,
    val songIds: List<Long> = emptyList(),
    val createdAt: Long = 0L,
)

/**
 * Los acentos, ya separados de su letra por la descomposición. Compilar esta
 * expresión cuesta más que usarla, así que se compila una sola vez en toda la vida
 * de la app: antes se rehacía en cada llamada, y hay decenas de miles por lista.
 */
private val COMBINING_MARKS = Regex("\\p{Mn}+")

/** Quita acentos y pasa a minúsculas para que "cancion" encuentre "Canción". */
fun String.normalizeForSearch(): String {
    val decomposed = java.text.Normalizer.normalize(this, java.text.Normalizer.Form.NFD)
    return decomposed.replace(COMBINING_MARKS, "").lowercase()
}
