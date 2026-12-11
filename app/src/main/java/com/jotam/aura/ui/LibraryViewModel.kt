package com.jotam.aura.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jotam.aura.appContainer
import com.jotam.aura.data.Album
import com.jotam.aura.data.AlbumSort
import com.jotam.aura.data.AccentColor
import com.jotam.aura.data.AppLanguage
import com.jotam.aura.data.Artist
import com.jotam.aura.data.ArtistSort
import com.jotam.aura.data.Genre
import com.jotam.aura.data.MixSuggestion
import com.jotam.aura.data.MusicFolder
import com.jotam.aura.data.PlayEvent
import com.jotam.aura.data.Playlist
import com.jotam.aura.data.ScanProgress
import com.jotam.aura.data.buildMixSuggestions
import com.jotam.aura.data.Settings
import com.jotam.aura.data.Song
import com.jotam.aura.data.SongSort
import com.jotam.aura.data.SoundMode
import com.jotam.aura.data.ThemeMode
import com.jotam.aura.data.normalizeForSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PlaylistWithSongs(val playlist: Playlist, val songs: List<Song>)

data class SearchResults(
    val songs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
) {
    val isEmpty: Boolean get() = songs.isEmpty() && albums.isEmpty() && artists.isEmpty()
}

class LibraryViewModel(application: Application) : AndroidViewModel(application) {

    private val container = application.appContainer
    private val preferences = container.preferences
    private val library = container.library

    // Regla de esta pantalla: nada que recorra la biblioteca entera se calcula en el
    // hilo que dibuja. Ordenar, filtrar, agrupar y leer los ajustes del disco van
    // todos a segundo plano; lo único que llega al hilo de la pantalla es la lista ya
    // hecha. Sin esto, con miles de canciones la app se congelaba en cada arranque,
    // en cada búsqueda y en cada cambio de orden.
    val settings: StateFlow<Settings> = preferences.settings
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, Settings())

    val isLoading: StateFlow<Boolean> = library.isLoading

    val scanProgress: StateFlow<ScanProgress> = library.scanProgress

    val allSongs: StateFlow<List<Song>> = library.songs

    val songs: StateFlow<List<Song>> = combine(library.songs, settings) { list, config ->
        list.applySort(config.songSort, config.songSortAscending)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val albums: StateFlow<List<Album>> = combine(library.albums, settings) { list, config ->
        list.applySort(config.albumSort, config.albumSortAscending)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val artists: StateFlow<List<Artist>> = combine(library.artists, settings) { list, config ->
        list.applySort(config.artistSort, config.artistSortAscending)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val folders: StateFlow<List<MusicFolder>> = library.folders

    val genres: StateFlow<List<Genre>> = library.genres

    // El historial se reescribe con cada canción y cada guardado de posición, así que
    // estas dos listas —miles de entradas guardadas como texto— se volvían a leer y
    // trocear cada pocos segundos mientras suena la música. En segundo plano.
    val playEvents: StateFlow<List<PlayEvent>> = preferences.playEvents
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playCountsById: StateFlow<Map<Long, Int>> = preferences.playCounts
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val songsById: StateFlow<Map<Long, Song>> = library.songsById

    val favoriteIds: StateFlow<Set<Long>> = preferences.favorites
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val favoriteSongs: StateFlow<List<Song>> = combine(songs, favoriteIds) { list, ids ->
        list.filter { it.id in ids }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists: StateFlow<List<PlaylistWithSongs>> =
        combine(preferences.playlists, library.songsById) { stored, index ->
            stored.map { playlist ->
                PlaylistWithSongs(playlist, playlist.songIds.mapNotNull { index[it] })
            }
        }.flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentlyPlayed: StateFlow<List<Song>> =
        combine(preferences.recentlyPlayed, library.songsById) { ids, index ->
            ids.mapNotNull { index[it] }
        }.flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val mostPlayed: StateFlow<List<Song>> =
        combine(preferences.playCounts, library.songsById) { counts, index ->
            counts.entries
                .sortedByDescending { it.value }
                .mapNotNull { index[it.key] }
                .take(20)
        }.flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentlyAdded: StateFlow<List<Song>> = library.songs
        .map { list -> list.sortedByDescending { it.dateAddedSeconds }.take(20) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Mixes propuestos en la pantalla de inicio; se recalculan al cambiar la biblioteca o el historial. */
    val mixSuggestions: StateFlow<List<MixSuggestion>> = combine(
        library.songs,
        preferences.playCounts,
        preferences.recentlyPlayed,
        preferences.favorites,
    ) { songs, counts, recent, favorites ->
        buildMixSuggestions(songs, counts, recent, favorites)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val searchResults: StateFlow<SearchResults> =
        combine(_searchQuery, library.songs, library.albums, library.artists) { query, songs, albums, artists ->
            val term = query.trim().normalizeForSearch()
            if (term.isBlank()) {
                SearchResults()
            } else {
                SearchResults(
                    songs = songs.filter { term in it.searchIndex }.take(60),
                    albums = albums.filter { term in it.titleKey || term in it.artistKey }.take(20),
                    artists = artists.filter { term in it.nameKey }.take(20),
                )
            }
        }.flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchResults())

    // ---------------- Acciones ----------------

    fun ensureLoaded() = library.ensureLoaded()

    fun refresh() = library.refresh()

    fun setSearchQuery(query: String) { _searchQuery.value = query }

    fun toggleFavorite(songId: Long) = viewModelScope.launch { preferences.toggleFavorite(songId) }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { preferences.setThemeMode(mode) }

    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { preferences.setDynamicColor(enabled) }

    /** Elegir un color a mano implica renunciar al color dinámico del sistema. */
    fun setAccentColor(accent: AccentColor) = viewModelScope.launch {
        preferences.setAccentColor(accent)
        preferences.setDynamicColor(false)
    }

    fun setSoundMode(mode: SoundMode) = viewModelScope.launch { preferences.setSoundMode(mode) }

    fun setLanguage(language: AppLanguage) = viewModelScope.launch { preferences.setLanguage(language) }

    fun setIgnoreShortClips(enabled: Boolean) = viewModelScope.launch { preferences.setIgnoreShortClips(enabled) }

    // El servicio escucha el ajuste y rehace la salida de audio con el detector
    // calibrado; no hace falta avisarle aparte.
    fun setSkipSilence(enabled: Boolean) = viewModelScope.launch { preferences.setSkipSilence(enabled) }

    fun setSongSort(sort: SongSort, ascending: Boolean) = viewModelScope.launch { preferences.setSongSort(sort, ascending) }

    fun setAlbumSort(sort: AlbumSort, ascending: Boolean) = viewModelScope.launch { preferences.setAlbumSort(sort, ascending) }

    fun setArtistSort(sort: ArtistSort, ascending: Boolean) = viewModelScope.launch { preferences.setArtistSort(sort, ascending) }

    fun createPlaylist(name: String, songIds: List<Long> = emptyList()) =
        viewModelScope.launch { preferences.createPlaylist(name, songIds) }

    fun renamePlaylist(id: String, name: String) = viewModelScope.launch { preferences.renamePlaylist(id, name) }

    fun deletePlaylist(id: String) = viewModelScope.launch { preferences.deletePlaylist(id) }

    fun addToPlaylist(playlistId: String, songIds: List<Long>) =
        viewModelScope.launch { preferences.addToPlaylist(playlistId, songIds) }

    fun removeFromPlaylist(playlistId: String, songId: Long) =
        viewModelScope.launch { preferences.removeFromPlaylist(playlistId, songId) }

    /** Limpia el rastro de una canción que se acaba de borrar del teléfono. */
    fun onSongDeleted(song: Song) {
        library.forget(song.id)
        viewModelScope.launch {
            preferences.forgetSong(song.id)
            container.lyricsRepository.forget(song)
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as Application
                LibraryViewModel(application)
            }
        }
    }
}
