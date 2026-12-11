package com.jotam.aura.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.IOException

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * Color de acento del tema; el esquema completo se genera a partir de esta semilla.
 * El orden es el del arcoíris: así el selector se recorre de un vistazo.
 */
enum class AccentColor(val seed: Long) {
    RED(0xFFDC2626),
    ROSE(0xFFF43F5E),
    PINK(0xFFDB2777),
    FUCHSIA(0xFFA21CAF),
    PURPLE(0xFF6A44E8),
    INDIGO(0xFF4F46E5),
    BLUE(0xFF2563EB),
    SKY(0xFF0284C7),
    CYAN(0xFF06B6D4),
    TEAL(0xFF0D9488),
    EMERALD(0xFF10B981),
    GREEN(0xFF16A34A),
    LIME(0xFF65A30D),
    AMBER(0xFFD97706),
    ORANGE(0xFFEA580C),
    MOCHA(0xFF8D6E63),
    SLATE(0xFF475569),
    GRAPHITE(0xFF5B6070),
}

/** Los 15 idiomas más hablados del mundo, más la opción de seguir al sistema. */
enum class AppLanguage(val tag: String?) {
    SYSTEM(null),
    ENGLISH("en"),
    SPANISH("es"),
    CHINESE("zh-CN"),
    HINDI("hi"),
    ARABIC("ar"),
    PORTUGUESE("pt"),
    BENGALI("bn"),
    RUSSIAN("ru"),
    JAPANESE("ja"),
    GERMAN("de"),
    FRENCH("fr"),
    INDONESIAN("in"),
    TURKISH("tr"),
    KOREAN("ko"),
    ITALIAN("it"),
}

/** Procesado de voz aplicado a la reproducción. */
enum class SoundMode { NORMAL, KARAOKE, PODCAST }
enum class SongSort { TITLE, ARTIST, ALBUM, GENRE, DURATION, DATE_ADDED }
enum class AlbumSort { TITLE, ARTIST, YEAR, SONG_COUNT }
enum class ArtistSort { NAME, SONG_COUNT, ALBUM_COUNT }

data class Settings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val accentColor: AccentColor = AccentColor.PURPLE,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val ignoreShortClips: Boolean = true,
    val skipSilence: Boolean = false,
    val soundMode: SoundMode = SoundMode.NORMAL,
    val songSort: SongSort = SongSort.TITLE,
    val songSortAscending: Boolean = true,
    val albumSort: AlbumSort = AlbumSort.TITLE,
    val albumSortAscending: Boolean = true,
    val artistSort: ArtistSort = ArtistSort.NAME,
    val artistSortAscending: Boolean = true,
)

/** Estado persistido del ecualizador propio. Niveles en milibelios; preset -1 = personalizado. */
data class EqualizerSettings(
    val enabled: Boolean = false,
    val preset: Int = -1,
    val bandLevels: List<Int> = emptyList(),
    val bassStrength: Int = 0,
)

/** Una reproducción concreta, con su momento, para las estadísticas de escucha. */
data class PlayEvent(val songId: Long, val timestamp: Long)

/** Última cola reproducida, para retomar donde se quedó el usuario al reabrir la app. */
data class LastSession(
    val songIds: List<Long>,
    val index: Int,
    val positionMs: Long,
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "aura_settings")

class UserPreferences(context: Context) {

    private val store = context.applicationContext.dataStore
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val LANGUAGE = stringPreferencesKey("language")
        // Clave nueva en la 2.0: el karaoke guardado por versiones viejas no debe
        // arrancar el motor experimental por sí solo; ahora es siempre opcional.
        val SOUND_MODE = stringPreferencesKey("sound_mode_v2")
        val IGNORE_SHORT = booleanPreferencesKey("ignore_short_clips")
        val SKIP_SILENCE = booleanPreferencesKey("skip_silence")
        val SONG_SORT = stringPreferencesKey("song_sort")
        val SONG_SORT_ASC = booleanPreferencesKey("song_sort_asc")
        val ALBUM_SORT = stringPreferencesKey("album_sort")
        val ALBUM_SORT_ASC = booleanPreferencesKey("album_sort_asc")
        val ARTIST_SORT = stringPreferencesKey("artist_sort")
        val ARTIST_SORT_ASC = booleanPreferencesKey("artist_sort_asc")
        val FAVORITES = stringPreferencesKey("favorites")
        val PLAYLISTS = stringPreferencesKey("playlists")
        val RECENT = stringPreferencesKey("recently_played")
        val PLAY_COUNTS = stringPreferencesKey("play_counts")
        val LAST_QUEUE = stringPreferencesKey("last_queue")
        val LAST_INDEX = intPreferencesKey("last_index")
        val LAST_POSITION = longPreferencesKey("last_position")
        val PLAY_EVENTS = stringPreferencesKey("play_events")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = intPreferencesKey("eq_preset")
        val EQ_BANDS = stringPreferencesKey("eq_bands")
        val EQ_BASS = intPreferencesKey("eq_bass")
    }

    private val safeData: Flow<Preferences> = store.data.catch { error ->
        if (error is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw error
    }

    /**
     * Toda escritura pasa por aquí. Si el almacenamiento falla —disco lleno, fichero
     * dañado, el sistema cortando la app a media escritura— se pierde ese ajuste y ya
     * está. Antes la excepción subía sin que nadie la recogiera y cerraba Aura de
     * golpe, y estas escrituras las dispara cualquier cosa: marcar un favorito, tocar
     * un botón, o el guardado automático de la posición mientras suena la música.
     */
    private suspend fun write(block: (MutablePreferences) -> Unit) {
        runCatching { store.edit(block) }
    }

    val settings: Flow<Settings> = safeData.map { prefs ->
        Settings(
            themeMode = prefs[Keys.THEME_MODE].toEnum(ThemeMode.SYSTEM),
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            accentColor = prefs[Keys.ACCENT_COLOR].toEnum(AccentColor.PURPLE),
            language = prefs[Keys.LANGUAGE].toEnum(AppLanguage.SYSTEM),
            ignoreShortClips = prefs[Keys.IGNORE_SHORT] ?: true,
            skipSilence = prefs[Keys.SKIP_SILENCE] ?: false,
            soundMode = prefs[Keys.SOUND_MODE].toEnum(SoundMode.NORMAL),
            songSort = prefs[Keys.SONG_SORT].toEnum(SongSort.TITLE),
            songSortAscending = prefs[Keys.SONG_SORT_ASC] ?: true,
            albumSort = prefs[Keys.ALBUM_SORT].toEnum(AlbumSort.TITLE),
            albumSortAscending = prefs[Keys.ALBUM_SORT_ASC] ?: true,
            artistSort = prefs[Keys.ARTIST_SORT].toEnum(ArtistSort.NAME),
            artistSortAscending = prefs[Keys.ARTIST_SORT_ASC] ?: true,
        )
    }

    val favorites: Flow<Set<Long>> = safeData.map { prefs ->
        prefs[Keys.FAVORITES].orEmpty().split(',').mapNotNull { it.trim().toLongOrNull() }.toSet()
    }

    val playlists: Flow<List<Playlist>> = safeData.map { prefs ->
        val raw = prefs[Keys.PLAYLISTS] ?: return@map emptyList()
        runCatching { json.decodeFromString(ListSerializer(Playlist.serializer()), raw) }.getOrDefault(emptyList())
    }

    val recentlyPlayed: Flow<List<Long>> = safeData.map { prefs ->
        prefs[Keys.RECENT].orEmpty().split(',').mapNotNull { it.trim().toLongOrNull() }
    }

    val lastSession: Flow<LastSession?> = safeData.map { prefs ->
        val ids = prefs[Keys.LAST_QUEUE].orEmpty().split(',').mapNotNull { it.trim().toLongOrNull() }
        if (ids.isEmpty()) {
            null
        } else {
            LastSession(
                songIds = ids,
                index = prefs[Keys.LAST_INDEX] ?: 0,
                positionMs = prefs[Keys.LAST_POSITION] ?: 0L,
            )
        }
    }

    val playCounts: Flow<Map<Long, Int>> = safeData.map { prefs ->
        prefs[Keys.PLAY_COUNTS].orEmpty().split(',').mapNotNull { entry ->
            val parts = entry.split(':')
            val id = parts.getOrNull(0)?.trim()?.toLongOrNull() ?: return@mapNotNull null
            val count = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: return@mapNotNull null
            id to count
        }.toMap()
    }

    val playEvents: Flow<List<PlayEvent>> = safeData.map { prefs ->
        prefs[Keys.PLAY_EVENTS].orEmpty().split(',').mapNotNull { entry ->
            val parts = entry.split(':')
            val id = parts.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            val timestamp = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
            PlayEvent(id, timestamp)
        }
    }

    val equalizer: Flow<EqualizerSettings> = safeData.map { prefs ->
        EqualizerSettings(
            enabled = prefs[Keys.EQ_ENABLED] ?: false,
            preset = prefs[Keys.EQ_PRESET] ?: -1,
            bandLevels = prefs[Keys.EQ_BANDS].orEmpty().split(',').mapNotNull { it.toIntOrNull() },
            bassStrength = prefs[Keys.EQ_BASS] ?: 0,
        )
    }

    // ---- Ajustes ----

    suspend fun setThemeMode(mode: ThemeMode) = write { it[Keys.THEME_MODE] = mode.name }
    suspend fun setDynamicColor(enabled: Boolean) = write { it[Keys.DYNAMIC_COLOR] = enabled }
    suspend fun setAccentColor(accent: AccentColor) = write { it[Keys.ACCENT_COLOR] = accent.name }
    suspend fun setLanguage(language: AppLanguage) = write { it[Keys.LANGUAGE] = language.name }
    suspend fun setSoundMode(mode: SoundMode) = write { it[Keys.SOUND_MODE] = mode.name }

    suspend fun setIgnoreShortClips(enabled: Boolean) = write { it[Keys.IGNORE_SHORT] = enabled }
    suspend fun setSkipSilence(enabled: Boolean) = write { it[Keys.SKIP_SILENCE] = enabled }

    suspend fun saveEqualizer(settings: EqualizerSettings) = write { prefs ->
        prefs[Keys.EQ_ENABLED] = settings.enabled
        prefs[Keys.EQ_PRESET] = settings.preset
        prefs[Keys.EQ_BANDS] = settings.bandLevels.joinToString(",")
        prefs[Keys.EQ_BASS] = settings.bassStrength
    }

    suspend fun setSongSort(sort: SongSort, ascending: Boolean) = write {
        it[Keys.SONG_SORT] = sort.name
        it[Keys.SONG_SORT_ASC] = ascending
    }

    suspend fun setAlbumSort(sort: AlbumSort, ascending: Boolean) = write {
        it[Keys.ALBUM_SORT] = sort.name
        it[Keys.ALBUM_SORT_ASC] = ascending
    }

    suspend fun setArtistSort(sort: ArtistSort, ascending: Boolean) = write {
        it[Keys.ARTIST_SORT] = sort.name
        it[Keys.ARTIST_SORT_ASC] = ascending
    }

    // ---- Favoritos ----

    suspend fun toggleFavorite(songId: Long) = write { prefs ->
        val current = prefs[Keys.FAVORITES].orEmpty().split(',')
            .mapNotNull { it.trim().toLongOrNull() }.toMutableSet()
        if (!current.add(songId)) current.remove(songId)
        prefs[Keys.FAVORITES] = current.joinToString(",")
    }

    /** Una canción borrada del teléfono deja de ser favorita y sale de todas las listas. */
    suspend fun forgetSong(songId: Long) {
        write { prefs ->
            val current = prefs[Keys.FAVORITES].orEmpty().split(',')
                .mapNotNull { it.trim().toLongOrNull() }
            if (songId in current) prefs[Keys.FAVORITES] = (current - songId).joinToString(",")
        }
        updatePlaylists { list ->
            list.map { if (songId in it.songIds) it.copy(songIds = it.songIds - songId) else it }
        }
    }

    // ---- Listas de reproducción ----

    private suspend fun updatePlaylists(transform: (List<Playlist>) -> List<Playlist>) {
        write { prefs ->
            val current = prefs[Keys.PLAYLISTS]?.let { raw ->
                runCatching { json.decodeFromString(ListSerializer(Playlist.serializer()), raw) }.getOrDefault(emptyList())
            } ?: emptyList()
            prefs[Keys.PLAYLISTS] = json.encodeToString(ListSerializer(Playlist.serializer()), transform(current))
        }
    }

    suspend fun createPlaylist(name: String, songIds: List<Long> = emptyList()): String {
        val id = "pl_" + System.currentTimeMillis().toString(36) + "_" + (0..9999).random()
        updatePlaylists { it + Playlist(id, name.trim(), songIds, System.currentTimeMillis()) }
        return id
    }

    suspend fun renamePlaylist(id: String, name: String) = updatePlaylists { list ->
        list.map { if (it.id == id) it.copy(name = name.trim()) else it }
    }

    suspend fun deletePlaylist(id: String) = updatePlaylists { list -> list.filterNot { it.id == id } }

    suspend fun addToPlaylist(id: String, songIds: List<Long>) = updatePlaylists { list ->
        list.map { playlist ->
            if (playlist.id != id) playlist
            else playlist.copy(songIds = playlist.songIds + songIds.filterNot { it in playlist.songIds })
        }
    }

    suspend fun removeFromPlaylist(id: String, songId: Long) = updatePlaylists { list ->
        list.map { if (it.id == id) it.copy(songIds = it.songIds - songId) else it }
    }

    // ---- Última sesión ----

    suspend fun saveLastSession(songIds: List<Long>, index: Int, positionMs: Long) = write { prefs ->
        if (songIds.isEmpty()) return@write
        // Con colas enormes se guarda una ventana centrada en la canción actual,
        // para que el índice restaurado siga apuntando a la misma canción.
        val start = if (songIds.size <= MAX_SESSION_QUEUE) 0 else {
            (index - MAX_SESSION_QUEUE / 2).coerceIn(0, songIds.size - MAX_SESSION_QUEUE)
        }
        val window = songIds.subList(start, (start + MAX_SESSION_QUEUE).coerceAtMost(songIds.size))
        prefs[Keys.LAST_QUEUE] = window.joinToString(",")
        prefs[Keys.LAST_INDEX] = (index - start).coerceIn(0, window.size - 1)
        prefs[Keys.LAST_POSITION] = positionMs
    }

    suspend fun saveLastPosition(positionMs: Long) = write { prefs ->
        prefs[Keys.LAST_POSITION] = positionMs
    }

    suspend fun clearLastSession() = write { prefs ->
        prefs.remove(Keys.LAST_QUEUE)
        prefs.remove(Keys.LAST_INDEX)
        prefs.remove(Keys.LAST_POSITION)
    }

    // ---- Historial ----

    suspend fun registerPlayback(songId: Long) = write { prefs ->
        val recent = prefs[Keys.RECENT].orEmpty().split(',')
            .mapNotNull { it.trim().toLongOrNull() }
            .toMutableList()
        recent.remove(songId)
        recent.add(0, songId)
        prefs[Keys.RECENT] = recent.take(MAX_RECENT).joinToString(",")

        val counts = prefs[Keys.PLAY_COUNTS].orEmpty().split(',').mapNotNull { entry ->
            val parts = entry.split(':')
            val id = parts.getOrNull(0)?.trim()?.toLongOrNull() ?: return@mapNotNull null
            val count = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: return@mapNotNull null
            id to count
        }.toMutableList()
        val index = counts.indexOfFirst { it.first == songId }
        if (index >= 0) counts[index] = songId to (counts[index].second + 1) else counts.add(songId to 1)
        prefs[Keys.PLAY_COUNTS] = counts.joinToString(",") { "${it.first}:${it.second}" }

        // Registro con marca de tiempo para las estadísticas por semana y mes.
        val events = prefs[Keys.PLAY_EVENTS].orEmpty().split(',').filter { it.isNotBlank() }
            .takeLast(MAX_EVENTS - 1) + "$songId:${System.currentTimeMillis()}"
        prefs[Keys.PLAY_EVENTS] = events.joinToString(",")
    }

    private companion object {
        const val MAX_RECENT = 60
        /** La cola guardada es la lista entera (antes solo el tramo del reproductor). */
        const val MAX_SESSION_QUEUE = 10_000
        const val MAX_EVENTS = 3_000
    }
}

private inline fun <reified T : Enum<T>> String?.toEnum(fallback: T): T =
    this?.let { name -> runCatching { enumValueOf<T>(name) }.getOrNull() } ?: fallback
