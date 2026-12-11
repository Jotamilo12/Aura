package com.jotam.aura.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Fuente única de verdad de la biblioteca musical.
 * Vive mientras vive la aplicación, así que sobrevive a los cambios de configuración.
 */
class MusicLibrary(
    private val repository: MediaStoreRepository,
    private val preferences: UserPreferences,
    private val scope: CoroutineScope,
) {

    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs: StateFlow<List<Song>> = _songs.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _hasScanned = MutableStateFlow(false)
    val hasScanned: StateFlow<Boolean> = _hasScanned.asStateFlow()

    /** Avance del escaneo en curso, para la barra de porcentaje. */
    private val _scanProgress = MutableStateFlow(ScanProgress())
    val scanProgress: StateFlow<ScanProgress> = _scanProgress.asStateFlow()

    private val loadMutex = Mutex()
    private var observingChanges = false

    // Agrupar y ordenar miles de canciones cuesta cientos de milisegundos, y estas
    // cinco derivaciones se rehacen a la vez en cuanto termina un escaneo. Corrían en
    // el hilo de la pantalla, así que la app se quedaba tiesa justo entonces y Android
    // llegaba a ofrecer cerrarla. Ahora se calculan en segundo plano.
    val songsById: StateFlow<Map<Long, Song>> = _songs
        .map { list -> list.associateBy { it.id } }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    val albums: StateFlow<List<Album>> = _songs
        .map { list -> list.toAlbums() }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val artists: StateFlow<List<Artist>> = _songs
        .map { list -> list.toArtists() }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val genres: StateFlow<List<Genre>> = _songs
        .map { list -> list.toGenres() }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val folders: StateFlow<List<MusicFolder>> = _songs
        .map { list -> list.toFolders() }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    init {
        // Un cambio en el ajuste de clips cortos vuelve a escanear.
        preferences.settings
            .map { it.ignoreShortClips }
            .distinctUntilChanged()
            .onEach { if (_hasScanned.value) refresh() }
            .launchIn(scope)
    }

    /** Se llama una vez concedido el permiso de lectura. */
    fun ensureLoaded() {
        if (_hasScanned.value || _isLoading.value) return
        refresh()
        if (!observingChanges) {
            observingChanges = true
            // Al copiar mucha música nueva, MediaStore avisa de cambios sin parar mientras
            // indexa; un margen corto provocaba reescaneos casi continuos durante minutos.
            repository.observeChanges()
                .debounce(3_000)
                .onEach { refresh() }
                .launchIn(scope)
        }
    }

    /**
     * Quita al momento una canción recién borrada del teléfono. MediaStore avisará del
     * cambio y el reescaneo llegará a lo mismo, pero con segundos de retraso: mientras
     * tanto la canción seguiría en las listas y tocarla daría error.
     */
    fun forget(songId: Long) {
        _songs.value = _songs.value.filterNot { it.id == songId }
    }

    fun refresh() {
        scope.launch {
            loadMutex.withLock {
                _isLoading.value = true
                _scanProgress.value = ScanProgress()
                val ignoreShort = preferences.settings.first().ignoreShortClips
                val minDuration = if (ignoreShort) 30_000L else 1_000L
                _songs.value = repository.loadSongs(minDuration) { _scanProgress.value = it }
                _hasScanned.value = true
                _isLoading.value = false
            }
        }
    }
}

fun List<Song>.toAlbums(): List<Album> =
    groupBy { it.albumId }
        .map { (albumId, songs) ->
            val ordered = songs.sortedWith(compareBy({ it.trackNumber }, { it.titleKey }))
            Album(
                id = albumId,
                title = ordered.first().album,
                artist = ordered.groupingBy { it.artist }.eachCount().maxByOrNull { it.value }?.key.orEmpty(),
                year = ordered.maxOf { it.year },
                songs = ordered,
            )
        }
        .sortedBy { it.titleKey }

fun List<Song>.toArtists(): List<Artist> =
    groupBy { it.artistId }
        .map { (artistId, songs) ->
            Artist(
                id = artistId,
                name = songs.first().artist,
                songs = songs.sortedWith(compareBy({ it.albumKey }, { it.trackNumber }, { it.titleKey })),
            )
        }
        .sortedBy { it.nameKey }

/**
 * Agrupa por género ignorando mayúsculas y acentos ("Rock", "rock" y "ROCK" son uno
 * solo) y se queda con la grafía más repetida como nombre visible.
 */
fun List<Song>.toGenres(): List<Genre> =
    filter { it.genre.isNotBlank() }
        .groupBy { it.genreKey }
        .map { (_, songs) ->
            Genre(
                name = songs.groupingBy { it.genre }.eachCount().maxByOrNull { it.value }?.key.orEmpty(),
                songs = songs.sortedBy { it.titleKey },
            )
        }
        .sortedWith(compareByDescending<Genre> { it.songCount }.thenBy { it.nameKey })

fun List<Song>.toFolders(): List<MusicFolder> =
    groupBy { it.folderPath }
        .filterKeys { it.isNotBlank() }
        .map { (path, songs) -> MusicFolder(path, songs.sortedBy { it.titleKey }) }
        .sortedBy { it.nameKey }
