package com.jotam.aura.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jotam.aura.R
import com.jotam.aura.playback.PlayerConnection
import com.jotam.aura.ui.LibraryViewModel
import com.jotam.aura.ui.SongMenuRequest
import com.jotam.aura.ui.components.AlbumCard
import com.jotam.aura.ui.components.ArtistRow
import com.jotam.aura.ui.components.EmptyState
import com.jotam.aura.ui.components.SectionHeader
import com.jotam.aura.ui.components.SongRow

@Composable
fun SearchScreen(
    library: LibraryViewModel,
    player: PlayerConnection,
    onBack: () -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (Long) -> Unit,
    onOpenSongMenu: (SongMenuRequest) -> Unit,
) {
    val query by library.searchQuery.collectAsStateWithLifecycle()
    val results by library.searchResults.collectAsStateWithLifecycle()
    val favorites by library.favoriteIds.collectAsStateWithLifecycle()
    val currentSong by player.currentSong.collectAsStateWithLifecycle()
    val isPlaying by player.isPlaying.collectAsStateWithLifecycle()

    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                )
            }
            OutlinedTextField(
                value = query,
                onValueChange = library::setSearchQuery,
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { library.setSearchQuery("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close))
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.extraLarge,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            if (query.isBlank()) {
                item(key = "prompt") {
                    EmptyState(
                        icon = Icons.Rounded.Search,
                        title = stringResource(R.string.search_prompt),
                    )
                }
            } else if (results.isEmpty) {
                item(key = "no-results") {
                    EmptyState(
                        icon = Icons.Rounded.Search,
                        title = stringResource(R.string.search_empty_title),
                        message = stringResource(R.string.search_empty_message, query),
                    )
                }
            }

            if (results.artists.isNotEmpty()) {
                item(key = "artists-title") { SectionHeader(title = stringResource(R.string.nav_artists)) }
                items(results.artists, key = { "ar-${it.id}" }) { artist ->
                    ArtistRow(
                        artist = artist,
                        onClick = { onOpenArtist(artist.id) },
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            }

            if (results.albums.isNotEmpty()) {
                item(key = "albums-title") { SectionHeader(title = stringResource(R.string.nav_albums)) }
                item(key = "albums-row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(results.albums, key = { it.id }) { album ->
                            AlbumCard(
                                album = album,
                                onClick = { onOpenAlbum(album.id) },
                                modifier = Modifier.width(148.dp),
                            )
                        }
                    }
                }
            }

            if (results.songs.isNotEmpty()) {
                item(key = "songs-title") { SectionHeader(title = stringResource(R.string.nav_songs)) }
                itemsIndexed(results.songs, key = { _, song -> "so-${song.id}" }) { index, song ->
                    SongRow(
                        song = song,
                        onClick = {
                            keyboard?.hide()
                            player.playSongs(results.songs, index)
                        },
                        isCurrent = song.id == currentSong?.id,
                        isPlaying = isPlaying,
                        isFavorite = song.id in favorites,
                        onMoreClick = { onOpenSongMenu(SongMenuRequest(song)) },
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            }

            item(key = "tail") { Spacer(Modifier.padding(8.dp)) }
        }
    }
}
