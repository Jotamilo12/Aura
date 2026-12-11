package com.jotam.aura.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jotam.aura.R
import com.jotam.aura.playback.PlayerConnection
import com.jotam.aura.ui.components.ConfirmDialog
import com.jotam.aura.ui.components.DetailTopBar
import com.jotam.aura.ui.components.EmptyState
import com.jotam.aura.ui.components.SongRow
import com.jotam.aura.ui.components.TextInputDialog
import com.jotam.aura.ui.components.songCountLabel

@Composable
fun QueueScreen(
    player: PlayerConnection,
    onBack: () -> Unit,
    onSaveAsPlaylist: (String, List<Long>) -> Unit,
) {
    val queue by player.queue.collectAsStateWithLifecycle()
    val queueIndex by player.queueIndex.collectAsStateWithLifecycle()
    val isPlaying by player.isPlaying.collectAsStateWithLifecycle()

    var showSaveDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()

    LaunchedEffect(queueIndex, queue.size) {
        if (queue.isNotEmpty() && queueIndex in queue.indices) {
            // +1 por la cabecera con el total de canciones.
            runCatching { listState.scrollToItem(queueIndex.coerceAtLeast(0) + 1) }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            DetailTopBar(
                title = stringResource(R.string.title_queue),
                onBack = onBack,
                actions = {
                    if (queue.isNotEmpty()) {
                        IconButton(onClick = { showSaveDialog = true }) {
                            Icon(
                                Icons.Rounded.PlaylistAdd,
                                contentDescription = stringResource(R.string.save_queue_as_playlist),
                            )
                        }
                        IconButton(onClick = { showClearConfirm = true }) {
                            Icon(
                                Icons.Rounded.DeleteSweep,
                                contentDescription = stringResource(R.string.clear_queue),
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = innerPadding.calculateTopPadding(), bottom = 24.dp),
        ) {
            if (queue.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        icon = Icons.Rounded.QueueMusic,
                        title = stringResource(R.string.empty_queue),
                    )
                }
            } else {
                // La cola es la lista entera, no el tramo que tiene cargado el
                // reproductor: el total lo deja claro.
                item(key = "count") {
                    Text(
                        text = songCountLabel(queue.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                }
            }
            itemsIndexed(queue, key = { index, song -> "${song.id}-$index" }) { index, song ->
                SongRow(
                    song = song,
                    onClick = { player.playQueueItem(index) },
                    isCurrent = index == queueIndex,
                    isPlaying = isPlaying,
                    onMoreClick = { player.removeFromQueue(index) },
                    moreIcon = Icons.Rounded.Close,
                    moreContentDescription = stringResource(R.string.remove_from_queue),
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }

    // Vaciar la cola para la música y se pierde el orden actual: mejor preguntar antes.
    if (showClearConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.clear_queue),
            message = stringResource(R.string.clear_queue_confirm),
            confirmLabel = stringResource(R.string.clear_queue),
            onDismiss = { showClearConfirm = false },
            onConfirm = {
                showClearConfirm = false
                player.clearQueue()
                onBack()
            },
        )
    }

    if (showSaveDialog) {
        TextInputDialog(
            title = stringResource(R.string.save_queue_as_playlist),
            label = stringResource(R.string.playlist_name),
            confirmLabel = stringResource(R.string.create),
            onDismiss = { showSaveDialog = false },
            onConfirm = { name ->
                onSaveAsPlaylist(name, queue.map { it.id }.filter { it > 0 })
                showSaveDialog = false
            },
        )
    }
}
