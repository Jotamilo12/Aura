package com.jotam.aura.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jotam.aura.R
import com.jotam.aura.data.AlbumSort
import com.jotam.aura.data.ArtistSort
import com.jotam.aura.data.SongSort
import com.jotam.aura.playback.PlayerConnection
import com.jotam.aura.ui.LibraryViewModel
import com.jotam.aura.ui.Routes
import com.jotam.aura.ui.SongMenuRequest
import com.jotam.aura.ui.components.AlbumCard
import com.jotam.aura.ui.components.ArtistRow
import com.jotam.aura.ui.components.DetailTopBar
import com.jotam.aura.ui.components.EmptyState
import com.jotam.aura.ui.components.FolderRow
import com.jotam.aura.ui.components.ScanIndicator
import com.jotam.aura.ui.components.MainTopBar
import com.jotam.aura.ui.components.PlaylistRow
import com.jotam.aura.ui.components.SectionHeader
import com.jotam.aura.ui.components.SongRow
import com.jotam.aura.ui.components.SortSheet
import com.jotam.aura.ui.components.TextInputDialog
import com.jotam.aura.ui.components.songCountLabel

// ------------------------------------------------------------------ Canciones

@Composable
fun SongsScreen(
    library: LibraryViewModel,
    player: PlayerConnection,
    onNavigate: (String) -> Unit,
    onOpenSongMenu: (SongMenuRequest) -> Unit,
) {
    val songs by library.songs.collectAsStateWithLifecycle()
    val favorites by library.favoriteIds.collectAsStateWithLifecycle()
    val settings by library.settings.collectAsStateWithLifecycle()
    val isLoading by library.isLoading.collectAsStateWithLifecycle()
    val scanProgress by library.scanProgress.collectAsStateWithLifecycle()
    val currentSong by player.currentSong.collectAsStateWithLifecycle()
    val isPlaying by player.isPlaying.collectAsStateWithLifecycle()

    var showSort by remember { mutableStateOf(false) }

    val sortOptions = listOf(
        SongSort.TITLE to stringResource(R.string.sort_title),
        SongSort.ARTIST to stringResource(R.string.sort_artist),
        SongSort.ALBUM to stringResource(R.string.sort_album),
        SongSort.GENRE to stringResource(R.string.sort_genre),
        SongSort.DURATION to stringResource(R.string.sort_duration),
        SongSort.DATE_ADDED to stringResource(R.string.sort_date_added),
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            MainTopBar(
                title = stringResource(R.string.nav_songs),
                onSearchClick = { onNavigate(Routes.SEARCH) },
                onSettingsClick = { onNavigate(Routes.SETTINGS) },
                extraActions = {
                    IconButton(onClick = { showSort = true }) {
                        Icon(Icons.Rounded.SwapVert, contentDescription = stringResource(R.string.sort_by))
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = innerPadding.calculateTopPadding(), bottom = 24.dp),
        ) {
            if (songs.isNotEmpty()) {
                item(key = "actions") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Button(onClick = { player.playSongs(songs, 0) }) {
                            Icon(Icons.Rounded.PlayArrow, null, Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.play_all))
                        }
                        FilledTonalButton(onClick = { player.shuffleAll(songs) }) {
                            Icon(Icons.Rounded.Shuffle, null, Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.shuffle_all))
                        }
                    }
                }
                item(key = "count") {
                    Text(
                        text = songCountLabel(songs.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                }
            }

            if (isLoading && songs.isEmpty()) {
                item(key = "loading") { ScanIndicator(scanProgress) }
            } else if (songs.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        icon = Icons.Rounded.MusicNote,
                        title = stringResource(R.string.empty_songs_title),
                        message = stringResource(R.string.empty_songs_message),
                    )
                }
            }

            itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
                SongRow(
                    song = song,
                    onClick = { player.playSongs(songs, index) },
                    isCurrent = song.id == currentSong?.id,
                    isPlaying = isPlaying,
                    isFavorite = song.id in favorites,
                    onMoreClick = { onOpenSongMenu(SongMenuRequest(song)) },
                    // Al cambiar el orden las filas se deslizan a su nuevo sitio
                    // en vez de saltar de golpe.
                    modifier = Modifier
                        .animateItem()
                        .padding(horizontal = 8.dp),
                )
            }
        }
    }

    if (showSort) {
        SortSheet(
            options = sortOptions,
            selected = settings.songSort,
            ascending = settings.songSortAscending,
            onSelect = { sort, ascending -> library.setSongSort(sort, ascending) },
            onDismiss = { showSort = false },
        )
    }
}

// ------------------------------------------------------------------ Álbumes

@Composable
fun AlbumsScreen(
    library: LibraryViewModel,
    onNavigate: (String) -> Unit,
    onOpenAlbum: (Long) -> Unit,
) {
    val albums by library.albums.collectAsStateWithLifecycle()
    val settings by library.settings.collectAsStateWithLifecycle()
    val isLoading by library.isLoading.collectAsStateWithLifecycle()
    val scanProgress by library.scanProgress.collectAsStateWithLifecycle()

    var showSort by remember { mutableStateOf(false) }

    val sortOptions = listOf(
        AlbumSort.TITLE to stringResource(R.string.sort_title),
        AlbumSort.ARTIST to stringResource(R.string.sort_artist),
        AlbumSort.YEAR to stringResource(R.string.sort_year),
        AlbumSort.SONG_COUNT to stringResource(R.string.sort_song_count),
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            MainTopBar(
                title = stringResource(R.string.nav_albums),
                onSearchClick = { onNavigate(Routes.SEARCH) },
                onSettingsClick = { onNavigate(Routes.SETTINGS) },
                extraActions = {
                    IconButton(onClick = { showSort = true }) {
                        Icon(Icons.Rounded.SwapVert, contentDescription = stringResource(R.string.sort_by))
                    }
                },
            )
        },
    ) { innerPadding ->
        if (albums.isEmpty()) {
            if (isLoading) {
                ScanIndicator(
                    progress = scanProgress,
                    modifier = Modifier.padding(top = innerPadding.calculateTopPadding() + 24.dp),
                )
            } else {
                EmptyState(
                    icon = Icons.Rounded.Album,
                    title = stringResource(R.string.empty_albums),
                    modifier = Modifier.padding(top = innerPadding.calculateTopPadding() + 48.dp),
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 156.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 10.dp,
                    end = 10.dp,
                    top = innerPadding.calculateTopPadding(),
                    bottom = 24.dp,
                ),
            ) {
                items(albums, key = { it.id }) { album ->
                    AlbumCard(album = album, onClick = { onOpenAlbum(album.id) })
                }
            }
        }
    }

    if (showSort) {
        SortSheet(
            options = sortOptions,
            selected = settings.albumSort,
            ascending = settings.albumSortAscending,
            onSelect = { sort, ascending -> library.setAlbumSort(sort, ascending) },
            onDismiss = { showSort = false },
        )
    }
}

// ------------------------------------------------------------------ Artistas

@Composable
fun ArtistsScreen(
    library: LibraryViewModel,
    onNavigate: (String) -> Unit,
    onOpenArtist: (Long) -> Unit,
) {
    val artists by library.artists.collectAsStateWithLifecycle()
    val settings by library.settings.collectAsStateWithLifecycle()
    val isLoading by library.isLoading.collectAsStateWithLifecycle()
    val scanProgress by library.scanProgress.collectAsStateWithLifecycle()

    var showSort by remember { mutableStateOf(false) }

    val sortOptions = listOf(
        ArtistSort.NAME to stringResource(R.string.sort_name),
        ArtistSort.SONG_COUNT to stringResource(R.string.sort_song_count),
        ArtistSort.ALBUM_COUNT to stringResource(R.string.nav_albums),
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            MainTopBar(
                title = stringResource(R.string.nav_artists),
                onSearchClick = { onNavigate(Routes.SEARCH) },
                onSettingsClick = { onNavigate(Routes.SETTINGS) },
                extraActions = {
                    IconButton(onClick = { showSort = true }) {
                        Icon(Icons.Rounded.SwapVert, contentDescription = stringResource(R.string.sort_by))
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = innerPadding.calculateTopPadding(), bottom = 24.dp),
        ) {
            if (artists.isEmpty()) {
                item(key = "empty") {
                    if (isLoading) {
                        ScanIndicator(scanProgress)
                    } else {
                        EmptyState(
                            icon = Icons.Rounded.Person,
                            title = stringResource(R.string.empty_artists),
                        )
                    }
                }
            }
            items(artists, key = { it.id }) { artist ->
                ArtistRow(
                    artist = artist,
                    onClick = { onOpenArtist(artist.id) },
                    modifier = Modifier
                        .animateItem()
                        .padding(horizontal = 8.dp),
                )
            }
        }
    }

    if (showSort) {
        SortSheet(
            options = sortOptions,
            selected = settings.artistSort,
            ascending = settings.artistSortAscending,
            onSelect = { sort, ascending -> library.setArtistSort(sort, ascending) },
            onDismiss = { showSort = false },
        )
    }
}

// ------------------------------------------------------------------ Listas

@Composable
fun PlaylistsScreen(
    library: LibraryViewModel,
    onNavigate: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
) {
    val playlists by library.playlists.collectAsStateWithLifecycle()
    val favorites by library.favoriteSongs.collectAsStateWithLifecycle()

    var showCreate by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            MainTopBar(
                title = stringResource(R.string.nav_playlists),
                onSearchClick = { onNavigate(Routes.SEARCH) },
                onSettingsClick = { onNavigate(Routes.SETTINGS) },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreate = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.new_playlist)) },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = innerPadding.calculateTopPadding(), bottom = 96.dp),
        ) {
            item(key = "favorites") {
                PlaylistRow(
                    name = stringResource(R.string.title_favorites),
                    songCount = favorites.size,
                    songs = favorites,
                    onClick = { onNavigate(Routes.FAVORITES) },
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            item(key = "folders") {
                FolderShortcutRow(onClick = { onNavigate(Routes.FOLDERS) })
            }

            if (playlists.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        icon = Icons.Rounded.QueueMusic,
                        title = stringResource(R.string.empty_playlists_title),
                        message = stringResource(R.string.empty_playlists_message),
                    )
                }
            }

            items(playlists, key = { it.playlist.id }) { entry ->
                PlaylistRow(
                    name = entry.playlist.name,
                    songCount = entry.songs.size,
                    songs = entry.songs,
                    onClick = { onOpenPlaylist(entry.playlist.id) },
                    modifier = Modifier
                        .animateItem()
                        .padding(horizontal = 8.dp),
                )
            }
        }
    }

    if (showCreate) {
        TextInputDialog(
            title = stringResource(R.string.new_playlist),
            label = stringResource(R.string.playlist_name),
            confirmLabel = stringResource(R.string.create),
            onDismiss = { showCreate = false },
            onConfirm = {
                library.createPlaylist(it)
                showCreate = false
            },
        )
    }
}

@Composable
private fun FolderShortcutRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = stringResource(R.string.title_folders),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

// ------------------------------------------------------------------ Carpetas

@Composable
fun FoldersScreen(
    library: LibraryViewModel,
    onBack: () -> Unit,
    onOpenFolder: (String) -> Unit,
) {
    val folders by library.folders.collectAsStateWithLifecycle()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            DetailTopBar(title = stringResource(R.string.title_folders), onBack = onBack)
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = innerPadding.calculateTopPadding(), bottom = 24.dp),
        ) {
            if (folders.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        icon = Icons.Rounded.Folder,
                        title = stringResource(R.string.empty_folders),
                    )
                }
            }
            items(folders, key = { it.path }) { folder ->
                FolderRow(
                    folder = folder,
                    onClick = { onOpenFolder(folder.path) },
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }
}
