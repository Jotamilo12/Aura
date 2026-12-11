package com.jotam.aura.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jotam.aura.R
import com.jotam.aura.data.MixSuggestion
import com.jotam.aura.data.Song
import com.jotam.aura.playback.PlayerConnection
import com.jotam.aura.ui.LibraryViewModel
import com.jotam.aura.ui.Routes
import com.jotam.aura.ui.components.Artwork
import com.jotam.aura.ui.components.bouncyClick
import com.jotam.aura.ui.components.EmptyState
import com.jotam.aura.ui.components.ScanIndicator
import com.jotam.aura.ui.components.MainTopBar
import com.jotam.aura.ui.components.SectionHeader
import com.jotam.aura.ui.components.SongCard
import com.jotam.aura.ui.components.songCountLabel
import java.time.LocalTime

@Composable
fun HomeScreen(
    library: LibraryViewModel,
    player: PlayerConnection,
    onNavigate: (String) -> Unit,
    onSaveMix: (MixSuggestion) -> Unit,
) {
    val allSongs by library.allSongs.collectAsStateWithLifecycle()
    val recentlyPlayed by library.recentlyPlayed.collectAsStateWithLifecycle()
    val mostPlayed by library.mostPlayed.collectAsStateWithLifecycle()
    val recentlyAdded by library.recentlyAdded.collectAsStateWithLifecycle()
    val mixes by library.mixSuggestions.collectAsStateWithLifecycle()
    val isLoading by library.isLoading.collectAsStateWithLifecycle()
    val scanProgress by library.scanProgress.collectAsStateWithLifecycle()

    val greeting = when (LocalTime.now().hour) {
        in 5..11 -> stringResource(R.string.greeting_morning)
        in 12..19 -> stringResource(R.string.greeting_afternoon)
        else -> stringResource(R.string.greeting_evening)
    }

    // El contenido de LazyColumn no es @Composable, así que los textos se resuelven antes.
    val titleRecentlyPlayed = stringResource(R.string.title_recently_played)
    val titleMostPlayed = stringResource(R.string.title_most_played)
    val titleRecentlyAdded = stringResource(R.string.title_recently_added)
    val titleMixes = stringResource(R.string.title_mixes)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            MainTopBar(
                title = greeting,
                onSearchClick = { onNavigate(Routes.SEARCH) },
                onSettingsClick = { onNavigate(Routes.SETTINGS) },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = innerPadding.calculateTopPadding(), bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(key = "subtitle") {
                Text(
                    text = stringResource(R.string.greeting_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                )
            }

            item(key = "quick") {
                // Los accesos rápidos comparten fondo: cada uno con su propio tono
                // (morado, lavanda, gris claro, gris oscuro) hacía que la pantalla
                // pareciera un mosaico. El icono es lo que distingue a cada uno.
                val quickContainer = MaterialTheme.colorScheme.surfaceContainerHigh
                val quickContent = MaterialTheme.colorScheme.onSurface
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        QuickCard(
                            icon = Icons.Rounded.Shuffle,
                            label = stringResource(R.string.quick_shuffle),
                            container = quickContainer,
                            content = quickContent,
                            modifier = Modifier.weight(1f),
                            onClick = { player.shuffleAll(allSongs) },
                        )
                        QuickCard(
                            icon = Icons.Rounded.Favorite,
                            label = stringResource(R.string.quick_favorites),
                            container = quickContainer,
                            content = quickContent,
                            modifier = Modifier.weight(1f),
                            onClick = { onNavigate(Routes.FAVORITES) },
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        QuickCard(
                            icon = Icons.Rounded.LibraryMusic,
                            label = stringResource(R.string.nav_songs),
                            container = quickContainer,
                            content = quickContent,
                            modifier = Modifier.weight(1f),
                            onClick = { onNavigate(Routes.SONGS) },
                        )
                        QuickCard(
                            icon = Icons.Rounded.Folder,
                            label = stringResource(R.string.quick_folders),
                            container = quickContainer,
                            content = quickContent,
                            modifier = Modifier.weight(1f),
                            onClick = { onNavigate(Routes.FOLDERS) },
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        QuickCard(
                            icon = Icons.Rounded.BarChart,
                            label = stringResource(R.string.stats_title),
                            container = quickContainer,
                            content = quickContent,
                            modifier = Modifier.weight(1f),
                            onClick = { onNavigate(Routes.STATS) },
                        )
                    }
                }
            }

            if (isLoading && allSongs.isEmpty()) {
                item(key = "loading") { ScanIndicator(scanProgress) }
            }

            if (!isLoading && allSongs.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        icon = Icons.Rounded.LibraryMusic,
                        title = stringResource(R.string.empty_songs_title),
                        message = stringResource(R.string.empty_songs_message),
                        actionLabel = stringResource(R.string.settings_rescan),
                        onAction = { library.refresh() },
                    )
                }
            }

            if (mixes.isNotEmpty()) {
                item(key = "mixes-title") { SectionHeader(title = titleMixes) }
                item(key = "mixes-row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(mixes, key = { it.id }) { mix ->
                            MixCard(
                                mix = mix,
                                onPlay = { player.playSongs(mix.songs, 0) },
                                onSave = { onSaveMix(mix) },
                            )
                        }
                    }
                }
            }

            songCarousel(
                key = "recent",
                title = titleRecentlyPlayed,
                songs = recentlyPlayed,
                onPlay = { list, index -> player.playSongs(list, index) },
            )
            songCarousel(
                key = "most",
                title = titleMostPlayed,
                songs = mostPlayed,
                onPlay = { list, index -> player.playSongs(list, index) },
            )
            songCarousel(
                key = "added",
                title = titleRecentlyAdded,
                songs = recentlyAdded,
                onPlay = { list, index -> player.playSongs(list, index) },
            )
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.songCarousel(
    key: String,
    title: String,
    songs: List<Song>,
    onPlay: (List<Song>, Int) -> Unit,
) {
    if (songs.isEmpty()) return
    item(key = "$key-title") { SectionHeader(title = title) }
    item(key = "$key-row") {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(songs, key = { it.id }) { song ->
                SongCard(
                    song = song,
                    onClick = { onPlay(songs, songs.indexOf(song)) },
                )
            }
        }
    }
}

/** Nombre visible de un mix; los que llevan artista o década se componen aquí. */
@Composable
fun mixTitle(mix: MixSuggestion): String = when (mix.kind) {
    MixSuggestion.Kind.ARTIST -> stringResource(R.string.mix_artist, mix.argument)
    MixSuggestion.Kind.DECADE -> stringResource(R.string.mix_decade, mix.argument)
    MixSuggestion.Kind.REDISCOVER -> stringResource(R.string.mix_rediscover)
    MixSuggestion.Kind.FAVORITES -> stringResource(R.string.mix_favorites)
    MixSuggestion.Kind.FRESH -> stringResource(R.string.mix_fresh)
    MixSuggestion.Kind.MOST_PLAYED -> stringResource(R.string.mix_most_played)
}

@Composable
private fun MixCard(
    mix: MixSuggestion,
    onPlay: () -> Unit,
    onSave: () -> Unit,
) {
    val cover = mix.songs.firstOrNull()
    Column(
        modifier = Modifier
            .width(168.dp)
            .bouncyClick(onClick = onPlay)
            .clip(RoundedCornerShape(20.dp)),
    ) {
        Box {
            Artwork(
                artworkKey = cover?.artworkKey,
                seed = mix.id.hashCode(),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            )
            // Velo oscuro para que el nombre del mix se lea sobre cualquier carátula.
            Box(
                Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                        )
                    )
            )
            Text(
                text = mixTitle(mix),
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, end = 44.dp, bottom = 10.dp),
            )
            IconButton(
                onClick = onSave,
                modifier = Modifier.align(Alignment.BottomEnd),
            ) {
                Icon(
                    Icons.Rounded.PlaylistAdd,
                    contentDescription = stringResource(R.string.mix_save),
                    tint = Color.White,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = songCountLabel(mix.songs.size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun QuickCard(
    icon: ImageVector,
    label: String,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(72.dp)
            .bouncyClick(onClick = onClick)
            .clip(RoundedCornerShape(20.dp))
            .background(container)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = content,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
