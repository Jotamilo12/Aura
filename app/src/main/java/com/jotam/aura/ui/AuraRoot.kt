package com.jotam.aura.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.jotam.aura.R
import com.jotam.aura.appContainer
import com.jotam.aura.data.MixSuggestion
import com.jotam.aura.data.Song
import com.jotam.aura.playback.PlayerConnection
import com.jotam.aura.ui.components.AddToPlaylistSheet
import com.jotam.aura.ui.components.ConfirmDialog
import com.jotam.aura.ui.components.EmptyState
import com.jotam.aura.ui.components.MiniPlayer
import com.jotam.aura.ui.components.SongActionsSheet
import com.jotam.aura.ui.components.SongInfoDialog
import com.jotam.aura.ui.components.TextInputDialog
import com.jotam.aura.ui.components.UseAsSoundSheet
import com.jotam.aura.util.RingtoneSetter
import com.jotam.aura.util.SongDeleter
import com.jotam.aura.ui.screens.AlbumDetailScreen
import com.jotam.aura.ui.screens.AlbumsScreen
import com.jotam.aura.ui.screens.ArtistDetailScreen
import com.jotam.aura.ui.screens.ArtistsScreen
import com.jotam.aura.ui.screens.EqualizerScreen
import com.jotam.aura.ui.screens.StatsScreen
import com.jotam.aura.ui.screens.FavoritesScreen
import com.jotam.aura.ui.screens.FolderDetailScreen
import com.jotam.aura.ui.screens.FoldersScreen
import com.jotam.aura.ui.screens.HomeScreen
import com.jotam.aura.ui.screens.NowPlayingScreen
import com.jotam.aura.ui.screens.mixTitle
import com.jotam.aura.ui.screens.PlaylistDetailScreen
import com.jotam.aura.ui.screens.PlaylistsScreen
import com.jotam.aura.ui.screens.QueueScreen
import com.jotam.aura.ui.screens.SearchScreen
import com.jotam.aura.ui.screens.SettingsScreen
import com.jotam.aura.ui.screens.SongsScreen
import kotlinx.coroutines.launch

/** Petición para abrir el menú contextual de una canción desde cualquier pantalla. */
data class SongMenuRequest(
    val song: Song,
    val onRemove: (() -> Unit)? = null,
    val removeLabel: String? = null,
)

@Composable
fun AuraRoot(library: LibraryViewModel) {
    val context = LocalContext.current
    val container = remember { context.appContainer }
    val player = container.playerConnection

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequested by remember { mutableStateOf(false) }

    val notificationsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val audioLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        permissionRequested = true
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasPermission =
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
    }

    // La notificación de reproducción se pide siempre que falte, tenga o no que pedirse
    // antes el permiso de audio (p. ej. tras reinstalar con el audio ya concedido).
    var notificationsRequested by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            library.ensureLoaded()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsRequested &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                notificationsRequested = true
                notificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    if (!hasPermission) {
        PermissionRequest(
            deniedBefore = permissionRequested,
            onRequest = { audioLauncher.launch(audioPermission) },
            onOpenSettings = {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    )
                )
            },
        )
        return
    }

    AuraNavigation(library = library, player = player)
}

@Composable
private fun PermissionRequest(
    deniedBefore: Boolean,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmptyState(
            icon = Icons.Rounded.LibraryMusic,
            title = stringResource(R.string.permission_title),
            message = if (deniedBefore) {
                stringResource(R.string.permission_denied_message)
            } else {
                stringResource(R.string.permission_message)
            },
        )
        Button(onClick = onRequest) { Text(stringResource(R.string.permission_grant)) }
        if (deniedBefore) {
            TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.open_settings)) }
        }
    }
}

/**
 * Aviso de fallo de reproducción con el código técnico exacto del error. Permite
 * diagnosticar a distancia: una captura de pantalla basta para saber qué falló.
 */
@Composable
private fun PlaybackAlertBanner(player: PlayerConnection, modifier: Modifier = Modifier) {
    val alert by player.playbackAlert.collectAsStateWithLifecycle()
    val current = alert ?: return
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (current.songTitle.isBlank()) {
                        stringResource(R.string.playback_error_generic)
                    } else {
                        stringResource(R.string.playback_error_song, current.songTitle)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = current.techInfo,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = player::dismissPlaybackAlert) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close))
            }
        }
    }
}

/**
 * Aislado en su propio composable para que el avance del tiempo (2 veces por segundo)
 * no invalide toda la navegación.
 */
@Composable
private fun MiniPlayerBar(
    player: PlayerConnection,
    song: Song,
    onClick: () -> Unit,
) {
    val isPlaying by player.isPlaying.collectAsStateWithLifecycle()
    val positionMs by player.positionMs.collectAsStateWithLifecycle()
    val durationMs by player.durationMs.collectAsStateWithLifecycle()

    MiniPlayer(
        song = song,
        isPlaying = isPlaying,
        progress = if (durationMs > 0L) positionMs.toFloat() / durationMs else 0f,
        onClick = onClick,
        onPlayPause = player::togglePlayPause,
        onNext = player::next,
        onPrevious = player::previous,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun AuraNavigation(library: LibraryViewModel, player: PlayerConnection) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val currentSong by player.currentSong.collectAsStateWithLifecycle()
    val favorites by library.favoriteIds.collectAsStateWithLifecycle()
    val playlists by library.playlists.collectAsStateWithLifecycle()

    var songMenu by remember { mutableStateOf<SongMenuRequest?>(null) }
    var addToPlaylistFor by remember { mutableStateOf<List<Long>?>(null) }
    var infoSong by remember { mutableStateOf<Song?>(null) }
    var newPlaylistFor by remember { mutableStateOf<List<Long>?>(null) }
    var useAsSoundFor by remember { mutableStateOf<Song?>(null) }
    var saveMixAs by remember { mutableStateOf<MixSuggestion?>(null) }
    var confirmDeleteFor by remember { mutableStateOf<Song?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val msgAddedToQueue = stringResource(R.string.msg_added_to_queue)
    val msgPlayingNext = stringResource(R.string.msg_playing_next)
    val msgAddedToPlaylist = stringResource(R.string.msg_added_to_playlist)
    val msgPlaylistCreated = stringResource(R.string.msg_playlist_created)
    val msgSoundSet = stringResource(R.string.msg_sound_set)
    val msgSoundFailed = stringResource(R.string.msg_sound_failed)
    val msgNeedsPermission = stringResource(R.string.msg_sound_permission)
    val msgSongDeleted = stringResource(R.string.msg_song_deleted)
    val msgSongDeleteFailed = stringResource(R.string.msg_song_delete_failed)

    fun shareSong(song: Song) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = song.mimeType.ifBlank { "audio/*" }
            putExtra(Intent.EXTRA_STREAM, song.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { context.startActivity(Intent.createChooser(intent, null)) }
    }

    fun notify(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    // Borrar del teléfono: tras el visto bueno, la canción sale de la cola, de la
    // biblioteca, de favoritos y de las listas sin esperar al reescaneo.
    val deleteSong = rememberSongDeleter(
        onDeleted = { song ->
            player.removeSong(song.id)
            library.onSongDeleted(song)
            if (infoSong?.id == song.id) infoSong = null
            notify(msgSongDeleted)
        },
        onFailed = { notify(msgSongDeleteFailed) },
    )

    /** Desde Android 10 pregunta el propio sistema; antes, lo pregunta Aura. */
    fun requestDelete(song: Song) {
        if (SongDeleter.systemConfirms) deleteSong(song) else confirmDeleteFor = song
    }

    val isNowPlaying = currentRoute == Routes.NOW_PLAYING
    val showBottomBar = currentRoute in BottomDestinations.map { it.route }
    val showMiniPlayer = !isNowPlaying && currentSong != null

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Column(Modifier.fillMaxWidth()) {
                // Visible en todas las pantallas, incluida Reproduciendo (allí es lo
                // único abajo, así que esquiva la barra de gestos del sistema).
                PlaybackAlertBanner(
                    player = player,
                    modifier = if (isNowPlaying) Modifier.navigationBarsPadding() else Modifier,
                )
                if (!isNowPlaying) {
                    AnimatedVisibility(
                        visible = showMiniPlayer,
                        enter = slideInVertically { it } + fadeIn(),
                        exit = slideOutVertically { it } + fadeOut(),
                    ) {
                        currentSong?.let { song ->
                            MiniPlayerBar(
                                player = player,
                                song = song,
                                onClick = { navController.navigate(Routes.NOW_PLAYING) },
                            )
                        }
                    }
                    if (showBottomBar) {
                        NavigationBar(
                            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            BottomDestinations.forEach { destination ->
                                val selected = currentRoute == destination.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        if (!selected) {
                                            navController.navigate(destination.route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            destination.icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    },
                                    label = { Text(stringResource(destination.labelRes)) },
                                )
                            }
                        }
                    } else {
                        Column(Modifier.navigationBarsPadding()) { }
                    }
                }
            }
        },
    ) { scaffoldPadding ->
        // Las pestañas inferiores se funden entre sí; el resto de pantallas entra
        // deslizándose desde la derecha con un ligero paralaje en la que sale.
        val tabEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition =
            { fadeIn(tween(220)) }
        val tabExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition =
            { fadeOut(tween(180)) }

        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            enterTransition = { slideInHorizontally(tween(300)) { it / 4 } + fadeIn(tween(220)) },
            exitTransition = { slideOutHorizontally(tween(300)) { -it / 5 } + fadeOut(tween(200)) },
            popEnterTransition = { slideInHorizontally(tween(300)) { -it / 5 } + fadeIn(tween(220)) },
            popExitTransition = { slideOutHorizontally(tween(300)) { it / 4 } + fadeOut(tween(200)) },
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = scaffoldPadding.calculateBottomPadding()),
        ) {
            composable(
                route = Routes.HOME,
                enterTransition = tabEnter,
                exitTransition = tabExit,
                popEnterTransition = tabEnter,
                popExitTransition = tabExit,
            ) {
                HomeScreen(
                    library = library,
                    player = player,
                    onNavigate = { route -> navController.navigate(route) },
                    onSaveMix = { mix -> saveMixAs = mix },
                )
            }
            composable(
                route = Routes.SONGS,
                enterTransition = tabEnter,
                exitTransition = tabExit,
                popEnterTransition = tabEnter,
                popExitTransition = tabExit,
            ) {
                SongsScreen(
                    library = library,
                    player = player,
                    onNavigate = { route -> navController.navigate(route) },
                    onOpenSongMenu = { songMenu = it },
                )
            }
            composable(
                route = Routes.ALBUMS,
                enterTransition = tabEnter,
                exitTransition = tabExit,
                popEnterTransition = tabEnter,
                popExitTransition = tabExit,
            ) {
                AlbumsScreen(
                    library = library,
                    onNavigate = { route -> navController.navigate(route) },
                    onOpenAlbum = { navController.navigate(Routes.album(it)) },
                )
            }
            composable(
                route = Routes.ARTISTS,
                enterTransition = tabEnter,
                exitTransition = tabExit,
                popEnterTransition = tabEnter,
                popExitTransition = tabExit,
            ) {
                ArtistsScreen(
                    library = library,
                    onNavigate = { route -> navController.navigate(route) },
                    onOpenArtist = { navController.navigate(Routes.artist(it)) },
                )
            }
            composable(
                route = Routes.PLAYLISTS,
                enterTransition = tabEnter,
                exitTransition = tabExit,
                popEnterTransition = tabEnter,
                popExitTransition = tabExit,
            ) {
                PlaylistsScreen(
                    library = library,
                    onNavigate = { route -> navController.navigate(route) },
                    onOpenPlaylist = { navController.navigate(Routes.playlist(it)) },
                )
            }
            composable(Routes.FOLDERS) {
                FoldersScreen(
                    library = library,
                    onBack = { navController.popBackStack() },
                    onOpenFolder = { navController.navigate(Routes.folder(it)) },
                )
            }
            composable(Routes.FAVORITES) {
                FavoritesScreen(
                    library = library,
                    player = player,
                    onBack = { navController.popBackStack() },
                    onOpenSongMenu = { songMenu = it },
                )
            }
            composable(Routes.SEARCH) {
                SearchScreen(
                    library = library,
                    player = player,
                    onBack = { navController.popBackStack() },
                    onOpenAlbum = { navController.navigate(Routes.album(it)) },
                    onOpenArtist = { navController.navigate(Routes.artist(it)) },
                    onOpenSongMenu = { songMenu = it },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    library = library,
                    onBack = { navController.popBackStack() },
                    onOpenEqualizer = { navController.navigate(Routes.EQUALIZER) },
                )
            }
            composable(Routes.EQUALIZER) {
                EqualizerScreen(
                    library = library,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.STATS) {
                StatsScreen(
                    library = library,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.QUEUE) {
                QueueScreen(
                    player = player,
                    onBack = { navController.popBackStack() },
                    onSaveAsPlaylist = { name, songIds ->
                        library.createPlaylist(name, songIds)
                        notify(msgPlaylistCreated)
                    },
                )
            }
            composable(
                route = Routes.NOW_PLAYING,
                enterTransition = { slideInVertically(tween(320)) { it } + fadeIn(tween(220)) },
                exitTransition = { fadeOut(tween(160)) },
                popEnterTransition = { fadeIn(tween(220)) },
                popExitTransition = { slideOutVertically(tween(280)) { it } + fadeOut(tween(220)) },
            ) {
                NowPlayingScreen(
                    library = library,
                    player = player,
                    onBack = { navController.popBackStack() },
                    onOpenQueue = { navController.navigate(Routes.QUEUE) },
                    onOpenAlbum = { navController.navigate(Routes.album(it)) },
                    onOpenArtist = { navController.navigate(Routes.artist(it)) },
                    onAddToPlaylist = { addToPlaylistFor = listOf(it) },
                    onShowInfo = { infoSong = it },
                    onOpenEqualizer = { navController.navigate(Routes.EQUALIZER) },
                    onDeleteSong = { requestDelete(it) },
                )
            }
            composable(
                route = Routes.ALBUM_DETAIL,
                arguments = listOf(navArgument("albumId") { type = NavType.LongType }),
            ) { entry ->
                AlbumDetailScreen(
                    albumId = entry.arguments?.getLong("albumId") ?: 0L,
                    library = library,
                    player = player,
                    onBack = { navController.popBackStack() },
                    onOpenArtist = { navController.navigate(Routes.artist(it)) },
                    onOpenSongMenu = { songMenu = it },
                )
            }
            composable(
                route = Routes.ARTIST_DETAIL,
                arguments = listOf(navArgument("artistId") { type = NavType.LongType }),
            ) { entry ->
                ArtistDetailScreen(
                    artistId = entry.arguments?.getLong("artistId") ?: 0L,
                    library = library,
                    player = player,
                    onBack = { navController.popBackStack() },
                    onOpenAlbum = { navController.navigate(Routes.album(it)) },
                    onOpenSongMenu = { songMenu = it },
                )
            }
            composable(
                route = Routes.PLAYLIST_DETAIL,
                arguments = listOf(navArgument("playlistId") { type = NavType.StringType }),
            ) { entry ->
                PlaylistDetailScreen(
                    playlistId = entry.arguments?.getString("playlistId").orEmpty(),
                    library = library,
                    player = player,
                    onBack = { navController.popBackStack() },
                    onOpenSongMenu = { songMenu = it },
                )
            }
            composable(
                route = Routes.FOLDER_DETAIL,
                arguments = listOf(navArgument("folderPath") { type = NavType.StringType }),
            ) { entry ->
                FolderDetailScreen(
                    folderPath = entry.arguments?.getString("folderPath").orEmpty(),
                    library = library,
                    player = player,
                    onBack = { navController.popBackStack() },
                    onOpenSongMenu = { songMenu = it },
                )
            }
        }
    }

    // ------- Hojas y diálogos globales -------

    songMenu?.let { request ->
        val song = request.song
        SongActionsSheet(
            song = song,
            isFavorite = song.id in favorites,
            onDismiss = { songMenu = null },
            onToggleFavorite = { library.toggleFavorite(song.id) },
            onPlayNext = { player.playNext(listOf(song)); notify(msgPlayingNext) },
            onAddToQueue = { player.addToQueue(listOf(song)); notify(msgAddedToQueue) },
            onAddToPlaylist = { addToPlaylistFor = listOf(song.id) },
            onGoToAlbum = if (song.albumId > 0) {
                { navController.navigate(Routes.album(song.albumId)) }
            } else null,
            onGoToArtist = if (song.artistId > 0) {
                { navController.navigate(Routes.artist(song.artistId)) }
            } else null,
            onShare = { shareSong(song) },
            onShowInfo = { infoSong = song },
            onUseAsSound = { useAsSoundFor = song },
            onRemove = request.onRemove,
            removeLabel = request.removeLabel,
            onDeleteFromDevice = { requestDelete(song) },
        )
    }

    confirmDeleteFor?.let { song ->
        ConfirmDialog(
            title = stringResource(R.string.delete_song_title),
            message = stringResource(R.string.delete_song_message, song.title),
            confirmLabel = stringResource(R.string.delete),
            onDismiss = { confirmDeleteFor = null },
            onConfirm = {
                confirmDeleteFor = null
                deleteSong(song)
            },
        )
    }

    useAsSoundFor?.let { song ->
        UseAsSoundSheet(
            songTitle = song.title,
            onDismiss = { useAsSoundFor = null },
            onSelect = { kind ->
                if (!RingtoneSetter.canWriteSettings(context)) {
                    // Sin este permiso Android no deja cambiar el tono; lo pedimos y volverá a intentarlo.
                    notify(msgNeedsPermission)
                    RingtoneSetter.requestWriteSettings(context)
                } else {
                    val done = RingtoneSetter.apply(context, song, kind)
                    notify(if (done) msgSoundSet else msgSoundFailed)
                }
                useAsSoundFor = null
            },
        )
    }

    addToPlaylistFor?.let { songIds ->
        AddToPlaylistSheet(
            playlists = playlists,
            onDismiss = { addToPlaylistFor = null },
            onSelect = { playlistId ->
                library.addToPlaylist(playlistId, songIds)
                val name = playlists.firstOrNull { it.playlist.id == playlistId }?.playlist?.name.orEmpty()
                addToPlaylistFor = null
                notify(String.format(msgAddedToPlaylist, name))
            },
            onCreateNew = {
                newPlaylistFor = songIds
                addToPlaylistFor = null
            },
        )
    }

    newPlaylistFor?.let { songIds ->
        TextInputDialog(
            title = stringResource(R.string.new_playlist),
            label = stringResource(R.string.playlist_name),
            confirmLabel = stringResource(R.string.create),
            onDismiss = { newPlaylistFor = null },
            onConfirm = { name ->
                library.createPlaylist(name, songIds)
                newPlaylistFor = null
            },
        )
    }

    saveMixAs?.let { mix ->
        TextInputDialog(
            title = stringResource(R.string.mix_save),
            label = stringResource(R.string.playlist_name),
            confirmLabel = stringResource(R.string.create),
            initialValue = mixTitle(mix),
            onDismiss = { saveMixAs = null },
            onConfirm = { name ->
                library.createPlaylist(name, mix.songs.map { it.id }.filter { it > 0 })
                saveMixAs = null
                notify(msgPlaylistCreated)
            },
        )
    }

    infoSong?.let { song ->
        SongInfoDialog(song = song, onDismiss = { infoSong = null })
    }
}
