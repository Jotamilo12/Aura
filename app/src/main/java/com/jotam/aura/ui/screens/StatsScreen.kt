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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jotam.aura.R
import com.jotam.aura.data.ListeningReport
import com.jotam.aura.data.RankedEntry
import com.jotam.aura.data.Song
import com.jotam.aura.data.StatsPeriod
import com.jotam.aura.data.buildListeningReport
import com.jotam.aura.ui.LibraryViewModel
import com.jotam.aura.ui.components.Artwork
import com.jotam.aura.ui.components.DetailTopBar
import com.jotam.aura.ui.components.EmptyState
import com.jotam.aura.ui.components.TrendChart
import com.jotam.aura.ui.components.artistLabel

/**
 * Resumen de escucha al estilo "wrapped": totales grandes, gráfico de tendencia y
 * podios de canciones, artistas y álbumes, por semana, mes, año o desde siempre.
 */
@Composable
fun StatsScreen(
    library: LibraryViewModel,
    onBack: () -> Unit,
) {
    val playEvents by library.playEvents.collectAsStateWithLifecycle()
    val playCounts by library.playCountsById.collectAsStateWithLifecycle()
    val songsById by library.songsById.collectAsStateWithLifecycle()

    var period by rememberSaveable { mutableStateOf(StatsPeriod.WEEK) }

    val report = remember(period, playEvents, playCounts, songsById) {
        buildListeningReport(
            period = period,
            events = playEvents,
            songsById = songsById,
            allTimeCounts = playCounts,
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            DetailTopBar(title = stringResource(R.string.stats_title), onBack = onBack)
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = innerPadding.calculateTopPadding(), bottom = 36.dp),
        ) {
            item(key = "period") {
                val options = listOf(
                    StatsPeriod.WEEK to stringResource(R.string.stats_week),
                    StatsPeriod.MONTH to stringResource(R.string.stats_month),
                    StatsPeriod.YEAR to stringResource(R.string.stats_year),
                    StatsPeriod.ALL to stringResource(R.string.stats_all),
                )
                SingleChoiceSegmentedButtonRow(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    options.forEachIndexed { index, (value, label) ->
                        SegmentedButton(
                            selected = period == value,
                            onClick = { period = value },
                            shape = SegmentedButtonDefaults.itemShape(index, options.size),
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        )
                    }
                }
            }

            if (report.isEmpty) {
                item(key = "empty") {
                    EmptyState(
                        icon = Icons.Rounded.BarChart,
                        title = stringResource(R.string.stats_empty_title),
                        message = stringResource(R.string.stats_empty_message),
                    )
                }
                return@LazyColumn
            }

            // ---------- Titular ----------
            item(key = "hero") { HeroCard(report) }

            // ---------- Tendencia ----------
            item(key = "trend") {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Spacer(Modifier.height(22.dp))
                    Text(
                        text = stringResource(R.string.stats_trend),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(10.dp))
                    TrendChart(
                        buckets = report.buckets,
                        minutesLabel = { minutes -> "$minutes min" },
                    )
                }
            }

            // ---------- Datos sueltos ----------
            item(key = "insights") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 22.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    InsightTile(
                        icon = Icons.Rounded.LocalFireDepartment,
                        value = "${report.streakDays}",
                        label = stringResource(R.string.stats_streak),
                        modifier = Modifier.weight(1f),
                    )
                    InsightTile(
                        icon = Icons.Rounded.Explore,
                        value = "${report.discoveries}",
                        label = stringResource(R.string.stats_discoveries),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            report.busiest?.let { busiest ->
                item(key = "busiest") {
                    Text(
                        text = stringResource(
                            R.string.stats_busiest,
                            busiest.fullLabel,
                            busiest.minutes,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
            }

            // ---------- Podio de canciones ----------
            if (report.topSongs.isNotEmpty()) {
                item(key = "songs-title") { RankTitle(stringResource(R.string.stats_top_songs)) }
                item(key = "number-one") { NumberOneSong(report.topSongs.first()) }
                itemsIndexedRanked(report.topSongs.drop(1)) { rank, entry ->
                    RankedRow(
                        rank = rank + 2,
                        title = entry.value.title,
                        subtitle = artistLabel(entry.value.artist),
                        plays = entry.plays,
                        song = entry.value,
                    )
                }
            }

            // ---------- Artistas ----------
            if (report.topArtists.isNotEmpty()) {
                item(key = "artists-title") { RankTitle(stringResource(R.string.stats_top_artists)) }
                itemsIndexedRanked(report.topArtists) { rank, entry ->
                    RankedRow(
                        rank = rank + 1,
                        title = artistLabel(entry.value),
                        subtitle = null,
                        plays = entry.plays,
                        song = null,
                    )
                }
            }

            // ---------- Álbumes ----------
            if (report.topAlbums.isNotEmpty()) {
                item(key = "albums-title") { RankTitle(stringResource(R.string.stats_top_albums)) }
                itemsIndexedRanked(report.topAlbums) { rank, entry ->
                    RankedRow(
                        rank = rank + 1,
                        title = entry.value.album,
                        subtitle = artistLabel(entry.value.artist),
                        plays = entry.plays,
                        song = entry.value,
                    )
                }
            }
        }
    }
}

/** Azúcar para listar entradas rankeadas sin repetir la clave en cada llamada. */
private fun <T> androidx.compose.foundation.lazy.LazyListScope.itemsIndexedRanked(
    entries: List<RankedEntry<T>>,
    content: @Composable (Int, RankedEntry<T>) -> Unit,
) {
    entries.forEachIndexed { index, entry ->
        item(key = "rank-${entry.value.hashCode()}-$index") { content(index, entry) }
    }
}

@Composable
private fun HeroCard(report: ListeningReport) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.tertiary,
                    )
                )
            )
            .padding(24.dp),
    ) {
        Text(
            text = stringResource(R.string.stats_minutes).uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.85f),
        )
        Text(
            text = "${report.minutes}",
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )

        report.minutesChangePercent?.let { change ->
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (change >= 0) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(
                        if (change >= 0) R.string.stats_change_up else R.string.stats_change_down,
                        kotlin.math.abs(change),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.92f),
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            HeroFigure("${report.plays}", stringResource(R.string.stats_plays))
            HeroFigure("${report.distinctSongs}", stringResource(R.string.stats_songs))
            HeroFigure("${report.distinctArtists}", stringResource(R.string.stats_artists))
        }
    }
}

@Composable
private fun HeroFigure(value: String, label: String) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.85f),
        )
    }
}

@Composable
private fun InsightTile(
    icon: ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RankTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 10.dp),
    )
}

/** La canción número uno se presenta en grande, como la portada de un resumen anual. */
@Composable
private fun NumberOneSong(entry: RankedEntry<Song>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Artwork(
                artworkKey = entry.value.artworkKey,
                seed = entry.value.albumId.toInt(),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .width(112.dp)
                    .aspectRatio(1f),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "1",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.stats_number_one),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = entry.value.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = artistLabel(entry.value.artist),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.stats_play_count, entry.plays) +
                    "  ·  " + stringResource(R.string.stats_minutes_value, entry.minutes),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RankedRow(
    rank: Int,
    title: String,
    subtitle: String?,
    plays: Int,
    song: Song?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$rank",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(28.dp),
        )
        if (song != null) {
            Artwork(
                artworkKey = song.artworkKey,
                seed = song.albumId.toInt(),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(44.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = title.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.stats_play_count, plays),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
