package com.jotam.aura.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jotam.aura.R
import com.jotam.aura.data.ArtworkKey
import com.jotam.aura.data.Song
import com.jotam.aura.ui.components.Artwork
import com.jotam.aura.ui.components.DetailTopBar
import com.jotam.aura.ui.components.EmptyState
import com.jotam.aura.ui.components.SongRow

/**
 * Pantalla reutilizable para álbum, artista, lista de reproducción, carpeta y favoritos:
 * cabecera con carátula grande, botones de reproducción y el listado de canciones.
 */
@Composable
fun CollectionScreen(
    title: String,
    subtitle: String,
    artworkKey: ArtworkKey?,
    seed: Int,
    songs: List<Song>,
    favorites: Set<Long>,
    currentSongId: Long?,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onPlaySong: (Int) -> Unit,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
    onSongMenu: (Song) -> Unit,
    modifier: Modifier = Modifier,
    /** Si se indica, el corazón de cada fila se puede tocar para quitar o poner el favorito. */
    onToggleFavorite: ((Song) -> Unit)? = null,
    circularArtwork: Boolean = false,
    showTrackNumbers: Boolean = false,
    emptyTitle: String? = null,
    emptyMessage: String? = null,
    topBarActions: @Composable RowScope.() -> Unit = {},
    headerExtra: (LazyListScope.() -> Unit)? = null,
) {
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(rememberTopAppBarState())

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            DetailTopBar(
                title = title,
                onBack = onBack,
                scrollBehavior = scrollBehavior,
                actions = topBarActions,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding(),
                bottom = 24.dp,
            ),
        ) {
            item(key = "header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Artwork(
                        artworkKey = artworkKey,
                        seed = seed,
                        shape = if (circularArtwork) CircleShape else RoundedCornerShape(24.dp),
                        modifier = Modifier.size(196.dp),
                    )
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(20.dp))
                    if (songs.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(onClick = onPlayAll) {
                                Icon(Icons.Rounded.PlayArrow, null, Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.play_all))
                            }
                            FilledTonalButton(onClick = onShuffle) {
                                Icon(Icons.Rounded.Shuffle, null, Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.shuffle_all))
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }

            headerExtra?.invoke(this)

            if (songs.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        icon = Icons.Rounded.MusicNote,
                        title = emptyTitle ?: stringResource(R.string.empty_songs_title),
                        message = emptyMessage,
                    )
                }
            } else {
                itemsIndexed(songs, key = { index, song -> "${song.id}-$index" }) { index, song ->
                    SongRow(
                        song = song,
                        onClick = { onPlaySong(index) },
                        isCurrent = song.id == currentSongId,
                        isPlaying = isPlaying,
                        isFavorite = song.id in favorites,
                        onToggleFavorite = onToggleFavorite?.let { toggle -> { toggle(song) } },
                        trackNumber = if (showTrackNumbers) index + 1 else null,
                        onMoreClick = { onSongMenu(song) },
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            }
        }
    }
}
