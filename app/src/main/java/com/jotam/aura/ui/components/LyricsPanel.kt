package com.jotam.aura.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jotam.aura.R
import com.jotam.aura.lyrics.Lyrics

sealed interface LyricsUiState {
    data object Loading : LyricsUiState

    /** Se buscó y el servicio no la conoce. */
    data object NotFound : LyricsUiState

    data object Error : LyricsUiState

    data class Ready(val lyrics: Lyrics) : LyricsUiState
}

@Composable
fun LyricsPanel(
    state: LyricsUiState,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        LyricsUiState.Loading -> Column(
            modifier = modifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            CircularProgressIndicator()
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.lyrics_searching),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        LyricsUiState.NotFound -> LyricsMessage(
            icon = Icons.Rounded.SearchOff,
            title = R.string.lyrics_not_found_title,
            message = R.string.lyrics_not_found_message,
            onRetry = onRetry,
            modifier = modifier,
        )

        LyricsUiState.Error -> LyricsMessage(
            icon = Icons.Rounded.CloudOff,
            title = R.string.lyrics_error_title,
            message = R.string.lyrics_error_message,
            onRetry = onRetry,
            modifier = modifier,
        )

        is LyricsUiState.Ready -> LyricsContent(
            state = state,
            positionMs = positionMs,
            onSeek = onSeek,
            modifier = modifier,
        )
    }
}

@Composable
private fun LyricsContent(
    state: LyricsUiState.Ready,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lyrics = state.lyrics

    if (lyrics.instrumental) {
        Column(
            modifier = modifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(text = "♪", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.lyrics_instrumental),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    Box(modifier) {
        if (lyrics.isSynced) {
            val listState = rememberLazyListState()
            val currentIndex = lyrics.indexAt(positionMs)

            // Sigue la canción sin pelearse con el usuario cuando este desplaza a mano.
            LaunchedEffect(currentIndex) {
                if (currentIndex >= 0 && !listState.isScrollInProgress) {
                    runCatching { listState.animateScrollToItem((currentIndex - 2).coerceAtLeast(0)) }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .fadedEdges(),
                contentPadding = PaddingValues(top = 24.dp, bottom = 72.dp),
            ) {
                itemsIndexed(lyrics.lines) { index, line ->
                    val isCurrent = index == currentIndex
                    val color by animateColorAsState(
                        targetValue = if (isCurrent) MaterialTheme.colorScheme.onBackground
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        animationSpec = tween(240),
                        label = "lyricLineColor",
                    )
                    // La línea activa crece un poco, ancladas todas al borde izquierdo.
                    val scale by animateFloatAsState(
                        targetValue = if (isCurrent) 1f else 0.94f,
                        animationSpec = tween(240),
                        label = "lyricLineScale",
                    )
                    Text(
                        text = line.text.ifBlank { "♪" },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                        color = color,
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                transformOrigin = TransformOrigin(0f, 0.5f)
                            }
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSeek(line.timeMs) }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .fadedEdges()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 10.dp, end = 10.dp, top = 24.dp, bottom = 72.dp),
            ) {
                Text(
                    text = lyrics.plainText,
                    style = MaterialTheme.typography.bodyLarge,
                    lineHeight = 30.sp,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
    }
}

/** Difumina los bordes superior e inferior para que la letra entre y salga con suavidad. */
private fun Modifier.fadedEdges(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        if (size.height > 0f) {
            val fade = (28.dp.toPx() / size.height).coerceAtMost(0.5f)
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Transparent,
                    fade to Color.Black,
                    1f - fade to Color.Black,
                    1f to Color.Transparent,
                ),
                blendMode = BlendMode.DstIn,
            )
        }
    }

@Composable
private fun LyricsMessage(
    icon: ImageVector,
    @StringRes title: Int,
    @StringRes message: Int,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(44.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        FilledTonalButton(onClick = onRetry) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.retry))
        }
    }
}
