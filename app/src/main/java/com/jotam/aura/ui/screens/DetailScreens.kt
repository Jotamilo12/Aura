package com.jotam.aura.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jotam.aura.R
import com.jotam.aura.appContainer
import kotlinx.coroutines.launch
import com.jotam.aura.data.Song
import com.jotam.aura.data.toAlbums
import com.jotam.aura.playback.PlayerConnection
import com.jotam.aura.ui.LibraryViewModel
import com.jotam.aura.ui.SongMenuRequest
import com.jotam.aura.ui.components.AlbumCard
import com.jotam.aura.ui.components.ConfirmDialog
import com.jotam.aura.ui.components.SectionHeader
import com.jotam.aura.ui.components.TextInputDialog
import com.jotam.aura.ui.components.albumCountLabel
import com.jotam.aura.ui.components.albumLabel
import com.jotam.aura.ui.components.artistLabel
import com.jotam.aura.ui.components.songCountLabel
import com.jotam.aura.util.formatTotalDuration

@Composable
private fun rememberPlaybackContext(
    player: PlayerConnection,
): Pair<Long?, Boolean> {
    val currentSong by player.currentSong.collectAsStateWithLifecycle()
    val isPlaying by player.isPlaying.collectAsStateWithLifecycle()
    return currentSong?.id to isPlaying
}

@Composable
fun AlbumDetailScreen(
    albumId: Long,
    library: LibraryViewModel,
    player: PlayerConnection,
    onBack: () -> Unit,
    onOpenArtist: (Long) -> Unit,
    onOpenSongMenu: (SongMenuRequest) -> Unit,
) {
    val albums by library.albums.collectAsStateWithLifecycle()
    val favorites by library.favoriteIds.collectAsStateWithLifecycle()
    val (currentId, isPlaying) = rememberPlaybackContext(player)
    val album = remember(albums, albumId) { albums.firstOrNull { it.id == albumId } }

    val songs = album?.songs.orEmpty()
    val albumArtistId = songs.firstOrNull()?.artistId ?: 0L
    val subtitle = listOfNotNull(
        artistLabel(album?.artist.orEmpty()),
        songCountLabel(songs.size),
        album?.year?.takeIf { it > 0 }?.toString(),
    ).joinToString("  ·  ")

    CollectionScreen(
        title = albumLabel(album?.title.orEmpty()),
        subtitle = subtitle,
        artworkKey = album?.artworkKey,
        seed = albumId.toInt(),
        songs = songs,
        favorites = favorites,
        currentSongId = currentId,
        isPlaying = isPlaying,
        showTrackNumbers = true,
        onBack = onBack,
        onPlaySong = { player.playSongs(songs, it) },
        onPlayAll = { player.playSongs(songs, 0) },
        onShuffle = { player.shuffleAll(songs) },
        onSongMenu = { onOpenSongMenu(SongMenuRequest(it)) },
        topBarActions = {
            // Buscar la portada en línea (Cover Art Archive) y guardarla.
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            var searching by remember { mutableStateOf(false) }
            val msgFound = stringResource(R.string.cover_found)
            val msgNotFound = stringResource(R.string.cover_not_found)
            val msgError = stringResource(R.string.cover_error)

            if (searching) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    modifier = Modifier.padding(12.dp).width(24.dp),
                )
            } else if (album != null && album.id > 0L) {
                IconButton(onClick = {
                    val target = album
                    searching = true
                    scope.launch {
                        val message = try {
                            if (context.appContainer.coverArt.download(target)) msgFound else msgNotFound
                        } catch (_: Exception) {
                            msgError
                        }
                        searching = false
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Icon(
                        Icons.Rounded.ImageSearch,
                        contentDescription = stringResource(R.string.cover_search),
                    )
                }
            }
            if (albumArtistId > 0L) {
                IconButton(onClick = { onOpenArtist(albumArtistId) }) {
                    Icon(
                        Icons.Rounded.Person,
                        contentDescription = stringResource(R.string.go_to_artist),
                    )
                }
            }
        },
    )
}

@Composable
fun ArtistDetailScreen(
    artistId: Long,
    library: LibraryViewModel,
    player: PlayerConnection,
    onBack: () -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onOpenSongMenu: (SongMenuRequest) -> Unit,
) {
    val artists by library.artists.collectAsStateWithLifecycle()
    val favorites by library.favoriteIds.collectAsStateWithLifecycle()
    val (currentId, isPlaying) = rememberPlaybackContext(player)
    val artist = remember(artists, artistId) { artists.firstOrNull { it.id == artistId } }

    val songs = artist?.songs.orEmpty()
    val artistAlbums = remember(songs) { songs.toAlbums() }
    val albumsTitle = stringResource(R.string.nav_albums)

    CollectionScreen(
        title = artistLabel(artist?.name.orEmpty()),
        subtitle = "${songCountLabel(songs.size)}  ·  ${albumCountLabel(artistAlbums.size)}",
        artworkKey = artist?.artworkKey,
        seed = artistId.toInt(),
        circularArtwork = true,
        songs = songs,
        favorites = favorites,
        currentSongId = currentId,
        isPlaying = isPlaying,
        onBack = onBack,
        onPlaySong = { player.playSongs(songs, it) },
        onPlayAll = { player.playSongs(songs, 0) },
        onShuffle = { player.shuffleAll(songs) },
        onSongMenu = { onOpenSongMenu(SongMenuRequest(it)) },
        headerExtra = if (artistAlbums.size > 1) {
            {
                item(key = "artist-albums-title") { SectionHeader(title = albumsTitle) }
                item(key = "artist-albums") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(artistAlbums, key = { it.id }) { album ->
                            AlbumCard(
                                album = album,
                                onClick = { onOpenAlbum(album.id) },
                                modifier = Modifier.width(148.dp),
                            )
                        }
                    }
                }
            }
        } else null,
    )
}

@Composable
fun PlaylistDetailScreen(
    playlistId: String,
    library: LibraryViewModel,
    player: PlayerConnection,
    onBack: () -> Unit,
    onOpenSongMenu: (SongMenuRequest) -> Unit,
) {
    val playlists by library.playlists.collectAsStateWithLifecycle()
    val favorites by library.favoriteIds.collectAsStateWithLifecycle()
    val (currentId, isPlaying) = rememberPlaybackContext(player)
    val entry = remember(playlists, playlistId) { playlists.firstOrNull { it.playlist.id == playlistId } }

    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    val songs = entry?.songs.orEmpty()
    val name = entry?.playlist?.name.orEmpty()
    val removeLabel = stringResource(R.string.remove_from_playlist)

    CollectionScreen(
        title = name,
        subtitle = "${songCountLabel(songs.size)}  ·  ${formatTotalDuration(songs.sumOf { it.durationMs })}",
        artworkKey = songs.firstOrNull()?.artworkKey,
        seed = playlistId.hashCode(),
        songs = songs,
        favorites = favorites,
        currentSongId = currentId,
        isPlaying = isPlaying,
        emptyTitle = stringResource(R.string.empty_playlist_message),
        onBack = onBack,
        onPlaySong = { player.playSongs(songs, it) },
        onPlayAll = { player.playSongs(songs, 0) },
        onShuffle = { player.shuffleAll(songs) },
        onSongMenu = { song: Song ->
            onOpenSongMenu(
                SongMenuRequest(
                    song = song,
                    onRemove = { library.removeFromPlaylist(playlistId, song.id) },
                    removeLabel = removeLabel,
                )
            )
        },
        topBarActions = {
            IconButton(onClick = { showRename = true }) {
                Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.rename))
            }
            IconButton(onClick = { showDelete = true }) {
                Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete))
            }
        },
    )

    if (showRename) {
        TextInputDialog(
            title = stringResource(R.string.rename_playlist),
            label = stringResource(R.string.playlist_name),
            initialValue = name,
            confirmLabel = stringResource(R.string.save),
            onDismiss = { showRename = false },
            onConfirm = {
                library.renamePlaylist(playlistId, it)
                showRename = false
            },
        )
    }

    if (showDelete) {
        ConfirmDialog(
            title = stringResource(R.string.delete_playlist),
            message = stringResource(R.string.delete_playlist_message, name),
            confirmLabel = stringResource(R.string.delete),
            onDismiss = { showDelete = false },
            onConfirm = {
                library.deletePlaylist(playlistId)
                showDelete = false
                onBack()
            },
        )
    }
}

@Composable
fun FolderDetailScreen(
    folderPath: String,
    library: LibraryViewModel,
    player: PlayerConnection,
    onBack: () -> Unit,
    onOpenSongMenu: (SongMenuRequest) -> Unit,
) {
    val folders by library.folders.collectAsStateWithLifecycle()
    val favorites by library.favoriteIds.collectAsStateWithLifecycle()
    val (currentId, isPlaying) = rememberPlaybackContext(player)
    val folder = remember(folders, folderPath) { folders.firstOrNull { it.path == folderPath } }

    val songs = folder?.songs.orEmpty()

    CollectionScreen(
        title = folder?.name ?: folderPath.substringAfterLast('/'),
        subtitle = "${songCountLabel(songs.size)}  ·  $folderPath",
        artworkKey = songs.firstOrNull()?.artworkKey,
        seed = folderPath.hashCode(),
        songs = songs,
        favorites = favorites,
        currentSongId = currentId,
        isPlaying = isPlaying,
        onBack = onBack,
        onPlaySong = { player.playSongs(songs, it) },
        onPlayAll = { player.playSongs(songs, 0) },
        onShuffle = { player.shuffleAll(songs) },
        onSongMenu = { onOpenSongMenu(SongMenuRequest(it)) },
    )
}

@Composable
fun FavoritesScreen(
    library: LibraryViewModel,
    player: PlayerConnection,
    onBack: () -> Unit,
    onOpenSongMenu: (SongMenuRequest) -> Unit,
) {
    val songs by library.favoriteSongs.collectAsStateWithLifecycle()
    val favorites by library.favoriteIds.collectAsStateWithLifecycle()
    val (currentId, isPlaying) = rememberPlaybackContext(player)

    CollectionScreen(
        title = stringResource(R.string.title_favorites),
        subtitle = songCountLabel(songs.size),
        artworkKey = songs.firstOrNull()?.artworkKey,
        seed = 7,
        songs = songs,
        favorites = favorites,
        currentSongId = currentId,
        isPlaying = isPlaying,
        emptyTitle = stringResource(R.string.empty_favorites_title),
        emptyMessage = stringResource(R.string.empty_favorites_message),
        onBack = onBack,
        onPlaySong = { player.playSongs(songs, it) },
        onPlayAll = { player.playSongs(songs, 0) },
        onShuffle = { player.shuffleAll(songs) },
        onSongMenu = { onOpenSongMenu(SongMenuRequest(it)) },
        onToggleFavorite = { library.toggleFavorite(it.id) },
        topBarActions = {
            Icon(
                Icons.Rounded.Favorite,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(end = 12.dp),
            )
        },
    )
}
