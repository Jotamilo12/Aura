package com.jotam.aura.lyrics

import android.content.Context
import com.jotam.aura.BuildConfig
import com.jotam.aura.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Resuelve la letra en tres pasos: la descargada por la app, el fichero .lrc junto al
 * audio y, solo cuando el usuario lo pide, el servicio gratuito LRCLIB (lrclib.net).
 */
class LyricsRepository(context: Context) {

    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }

    /** Canciones que ya sabemos que LRCLIB no conoce: no se vuelve a preguntar en esta sesión. */
    private val missing = ConcurrentHashMap.newKeySet<Long>()

    /** Letra ya disponible en el teléfono, sin tocar la red. */
    suspend fun loadLocal(song: Song): Lyrics? = withContext(Dispatchers.IO) {
        savedFile(song).takeIf { it.isFile }
            ?.let { file -> runCatching { LrcParser.parse(file.readText()) }.getOrNull() }
            ?.let { return@withContext it }

        sidecarFile(song)
            ?.let { file -> runCatching { LrcParser.parse(file.readText()) }.getOrNull() }
    }

    fun knownMissing(song: Song): Boolean = song.id in missing

    /**
     * Busca en LRCLIB y guarda la letra para que quede disponible sin conexión.
     * Devuelve null si el servicio no la conoce; lanza IOException si falla la red.
     */
    suspend fun fetchAndSave(song: Song): Lyrics? = withContext(Dispatchers.IO) {
        val exact = if (song.artist.isNotBlank()) fetchExact(song) else null
        val lyrics = (exact ?: searchBestMatch(song))?.toLyrics()
        if (lyrics == null) {
            missing.add(song.id)
            return@withContext null
        }
        // Las pistas instrumentales no tienen texto que guardar, pero sí son un resultado válido.
        if (!lyrics.instrumental) {
            runCatching {
                val dir = File(appContext.filesDir, LYRICS_DIR).apply { mkdirs() }
                File(dir, "${song.id}.lrc").writeText(lyrics.toFileText())
            }
        }
        lyrics
    }

    /** La letra descargada de una canción que ya no existe no sirve para nada. */
    suspend fun forget(song: Song) = withContext(Dispatchers.IO) {
        missing.remove(song.id)
        runCatching { savedFile(song).delete() }
        Unit
    }

    private fun savedFile(song: Song) = File(File(appContext.filesDir, LYRICS_DIR), "${song.id}.lrc")

    /** Convención habitual: "Cancion.mp3" acompañada de "Cancion.lrc" en la misma carpeta. */
    private fun sidecarFile(song: Song): File? {
        if (song.path.isBlank()) return null
        val base = song.path.substringBeforeLast('.', "")
        if (base.isEmpty()) return null
        return File("$base.lrc").takeIf { runCatching { it.isFile }.getOrDefault(false) }
    }

    // ---------------------------------------------------------------- LRCLIB

    private fun fetchExact(song: Song): LrclibTrack? {
        val url = buildString {
            append(BASE).append("/get?track_name=").append(song.title.encode())
            append("&artist_name=").append(song.artist.encode())
            if (song.album.isNotBlank()) append("&album_name=").append(song.album.encode())
            if (song.durationMs > 0) append("&duration=").append(song.durationMs / 1000)
        }
        val body = request(url) ?: return null
        return runCatching { json.decodeFromString(LrclibTrack.serializer(), body) }.getOrNull()
    }

    private fun searchBestMatch(song: Song): LrclibTrack? {
        val url = buildString {
            append(BASE).append("/search?track_name=").append(song.title.encode())
            if (song.artist.isNotBlank()) append("&artist_name=").append(song.artist.encode())
        }
        val body = request(url) ?: return null
        val candidates = runCatching {
            json.decodeFromString(ListSerializer(LrclibTrack.serializer()), body)
        }.getOrNull().orEmpty().filter { it.hasLyrics }
        if (candidates.isEmpty()) return null

        val targetSeconds = song.durationMs / 1000.0
        // Preferimos duración parecida y letra sincronizada; no tenerla pesa como 15 s de desfase.
        fun score(track: LrclibTrack): Double {
            val drift = track.duration?.let { abs(it - targetSeconds) } ?: 30.0
            return drift + if (track.syncedLyrics.isNullOrBlank()) 15.0 else 0.0
        }
        return candidates.minByOrNull(::score)
    }

    /** null solo cuando el servicio responde 404 (sin resultados). */
    private fun request(urlString: String): String? {
        val connection = URL(urlString).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("User-Agent", USER_AGENT)
            when (connection.responseCode) {
                HttpURLConnection.HTTP_OK ->
                    connection.inputStream.bufferedReader().use { it.readText() }
                HttpURLConnection.HTTP_NOT_FOUND -> null
                else -> throw IOException("LRCLIB respondió ${connection.responseCode}")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun String.encode(): String = URLEncoder.encode(this, "UTF-8")

    @Serializable
    private data class LrclibTrack(
        val duration: Double? = null,
        val instrumental: Boolean = false,
        val plainLyrics: String? = null,
        val syncedLyrics: String? = null,
    ) {
        val hasLyrics: Boolean
            get() = instrumental || !syncedLyrics.isNullOrBlank() || !plainLyrics.isNullOrBlank()

        fun toLyrics(): Lyrics? = when {
            instrumental -> Lyrics(emptyList(), "", instrumental = true)
            else -> syncedLyrics?.takeIf { it.isNotBlank() }?.let(LrcParser::parse)
                ?: plainLyrics?.takeIf { it.isNotBlank() }?.let(LrcParser::parse)
        }
    }

    private companion object {
        const val BASE = "https://lrclib.net/api"
        val USER_AGENT = "Aura/${BuildConfig.VERSION_NAME} (Android; reproductor local)"
        const val LYRICS_DIR = "lyrics"
    }
}
