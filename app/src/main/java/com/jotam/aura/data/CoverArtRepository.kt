package com.jotam.aura.data

import android.content.Context
import com.jotam.aura.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Descarga carátulas que faltan, solo cuando el usuario lo pide: busca el álbum en
 * MusicBrainz y baja la portada de Cover Art Archive (ambos gratuitos y sin clave).
 * La imagen queda guardada en el almacenamiento de la app.
 */
class CoverArtRepository(context: Context) {

    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Versión por álbum: cambia al descargar una portada nueva para que la interfaz
     * recargue la imagen sin reiniciar la app.
     */
    private val _versions = MutableStateFlow<Map<Long, Long>>(emptyMap())
    val versions: StateFlow<Map<Long, Long>> = _versions.asStateFlow()

    fun downloadedFile(albumId: Long): File = File(File(appContext.filesDir, COVERS_DIR), "$albumId.jpg")

    /** true si encontró y guardó portada; false si el servicio no la conoce. IOException si falla la red. */
    suspend fun download(album: Album): Boolean = withContext(Dispatchers.IO) {
        if (album.id <= 0L || album.title.isBlank()) return@withContext false

        val bytes = searchReleaseGroups(album).firstNotNullOfOrNull { mbid ->
            fetchImage("$COVER_ART_BASE/release-group/$mbid/front-500")
        } ?: return@withContext false

        val dir = File(appContext.filesDir, COVERS_DIR).apply { mkdirs() }
        File(dir, "${album.id}.jpg").writeBytes(bytes)
        _versions.value = _versions.value + (album.id to System.currentTimeMillis())
        true
    }

    /** Devuelve hasta 3 candidatos de MusicBrainz, el mejor primero. */
    private fun searchReleaseGroups(album: Album): List<String> {
        val query = buildString {
            append("releasegroup:").append(album.title.luceneQuoted())
            if (album.artist.isNotBlank()) {
                append(" AND artist:").append(album.artist.luceneQuoted())
            }
        }
        val url = "$MUSICBRAINZ_BASE/release-group/?query=${query.encode()}&fmt=json&limit=3"
        val body = request(url) ?: return emptyList()
        return runCatching { json.decodeFromString(ReleaseGroupSearch.serializer(), body) }
            .getOrNull()?.releaseGroups?.map { it.id }.orEmpty()
    }

    private fun fetchImage(urlString: String): ByteArray? {
        var url = urlString
        // Cover Art Archive redirige al archivo real; seguimos hasta 4 saltos.
        repeat(4) {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 12_000
                connection.readTimeout = 15_000
                connection.instanceFollowRedirects = true
                connection.setRequestProperty("User-Agent", USER_AGENT)
                when (connection.responseCode) {
                    HttpURLConnection.HTTP_OK -> {
                        val bytes = connection.inputStream.use { it.readBytes() }
                        return bytes.takeIf { it.size > MIN_IMAGE_BYTES }
                    }
                    HttpURLConnection.HTTP_NOT_FOUND -> return null
                    in 300..399 -> {
                        url = connection.getHeaderField("Location") ?: return null
                    }
                    else -> throw IOException("Cover Art Archive respondió ${connection.responseCode}")
                }
            } finally {
                connection.disconnect()
            }
        }
        return null
    }

    /** null solo cuando el servicio responde 404. */
    private fun request(urlString: String): String? {
        val connection = URL(urlString).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("User-Agent", USER_AGENT)
            when (connection.responseCode) {
                HttpURLConnection.HTTP_OK -> connection.inputStream.bufferedReader().use { it.readText() }
                HttpURLConnection.HTTP_NOT_FOUND -> null
                else -> throw IOException("MusicBrainz respondió ${connection.responseCode}")
            }
        } finally {
            connection.disconnect()
        }
    }

    /** Escapa comillas para que un título con `"` no rompa la consulta Lucene. */
    private fun String.luceneQuoted(): String = "\"" + replace("\"", "\\\"") + "\""

    private fun String.encode(): String = URLEncoder.encode(this, "UTF-8")

    @Serializable
    private data class ReleaseGroupSearch(
        @SerialName("release-groups") val releaseGroups: List<ReleaseGroup> = emptyList(),
    )

    @Serializable
    private data class ReleaseGroup(val id: String)

    private companion object {
        const val MUSICBRAINZ_BASE = "https://musicbrainz.org/ws/2"
        const val COVER_ART_BASE = "https://coverartarchive.org"
        // MusicBrainz exige identificarse con la versión real; escrita a mano se
        // quedó clavada en la 1.3 mientras la app iba por la 3.2.
        val USER_AGENT = "Aura/${BuildConfig.VERSION_NAME} (reproductor local Android; https://github.com/Jotamilo12/Aura)"
        const val COVERS_DIR = "covers"
        const val MIN_IMAGE_BYTES = 1_000
    }
}
