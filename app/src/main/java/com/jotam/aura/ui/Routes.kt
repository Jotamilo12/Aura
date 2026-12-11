package com.jotam.aura.ui

import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.ui.graphics.vector.ImageVector
import com.jotam.aura.R

object Routes {
    const val HOME = "home"
    const val SONGS = "songs"
    const val ALBUMS = "albums"
    const val ARTISTS = "artists"
    const val PLAYLISTS = "playlists"

    const val FOLDERS = "folders"
    const val FAVORITES = "favorites"
    const val SEARCH = "search"
    const val SETTINGS = "settings"
    const val EQUALIZER = "equalizer"
    const val STATS = "stats"
    const val QUEUE = "queue"
    const val NOW_PLAYING = "now_playing"

    const val ALBUM_DETAIL = "album/{albumId}"
    const val ARTIST_DETAIL = "artist/{artistId}"
    const val PLAYLIST_DETAIL = "playlist/{playlistId}"
    const val FOLDER_DETAIL = "folder/{folderPath}"

    fun album(id: Long) = "album/$id"
    fun artist(id: Long) = "artist/$id"
    fun playlist(id: String) = "playlist/${Uri.encode(id)}"
    fun folder(path: String) = "folder/${Uri.encode(path)}"
}

data class BottomDestination(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
)

val BottomDestinations = listOf(
    BottomDestination(Routes.HOME, R.string.nav_home, Icons.Rounded.Home),
    BottomDestination(Routes.SONGS, R.string.nav_songs, Icons.Rounded.MusicNote),
    BottomDestination(Routes.ALBUMS, R.string.nav_albums, Icons.Rounded.Album),
    BottomDestination(Routes.ARTISTS, R.string.nav_artists, Icons.Rounded.Person),
    BottomDestination(Routes.PLAYLISTS, R.string.nav_playlists, Icons.Rounded.QueueMusic),
)
