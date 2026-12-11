package com.jotam.aura.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jotam.aura.R
import com.jotam.aura.data.Song
import com.jotam.aura.ui.PlaylistWithSongs
import com.jotam.aura.util.RingtoneKind
import com.jotam.aura.util.formatSpeed
import kotlin.math.roundToInt

@Composable
fun SheetItem(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint)
        Spacer(Modifier.width(20.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun SheetTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
    )
}

// ---------------------------------------------------------------- Tono, alarma o notificación

/** Elige para qué se usará la canción; el permiso se pide solo si hace falta. */
@Composable
fun UseAsSoundSheet(
    songTitle: String,
    onDismiss: () -> Unit,
    onSelect: (RingtoneKind) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding()) {
            SheetTitle(songTitle)
            SheetItem(
                icon = Icons.Rounded.Call,
                title = stringResource(R.string.use_as_ringtone),
                onClick = { onSelect(RingtoneKind.RINGTONE); onDismiss() },
            )
            SheetItem(
                icon = Icons.Rounded.Alarm,
                title = stringResource(R.string.use_as_alarm),
                onClick = { onSelect(RingtoneKind.ALARM); onDismiss() },
            )
            SheetItem(
                icon = Icons.Rounded.Notifications,
                title = stringResource(R.string.use_as_notification),
                onClick = { onSelect(RingtoneKind.NOTIFICATION); onDismiss() },
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

// ---------------------------------------------------------------- Acciones de canción

@Composable
fun SongActionsSheet(
    song: Song,
    isFavorite: Boolean,
    onDismiss: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onGoToAlbum: (() -> Unit)? = null,
    onGoToArtist: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onShowInfo: () -> Unit,
    onUseAsSound: () -> Unit,
    onRemove: (() -> Unit)? = null,
    removeLabel: String? = null,
    onDeleteFromDevice: (() -> Unit)? = null,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.navigationBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(
                    artworkKey = song.artworkKey,
                    seed = song.albumId.toInt(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(54.dp),
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = artistLabel(song.artist),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )

            SheetItem(
                icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                title = stringResource(if (isFavorite) R.string.remove_from_favorites else R.string.add_to_favorites),
                tint = if (isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = { onToggleFavorite(); onDismiss() },
            )
            SheetItem(
                icon = Icons.Rounded.PlaylistPlay,
                title = stringResource(R.string.play_next),
                onClick = { onPlayNext(); onDismiss() },
            )
            SheetItem(
                icon = Icons.Rounded.QueueMusic,
                title = stringResource(R.string.add_to_queue),
                onClick = { onAddToQueue(); onDismiss() },
            )
            SheetItem(
                icon = Icons.Rounded.PlaylistAdd,
                title = stringResource(R.string.add_to_playlist),
                onClick = { onAddToPlaylist(); onDismiss() },
            )
            if (onGoToAlbum != null) {
                SheetItem(
                    icon = Icons.Rounded.Album,
                    title = stringResource(R.string.go_to_album),
                    onClick = { onGoToAlbum(); onDismiss() },
                )
            }
            if (onGoToArtist != null) {
                SheetItem(
                    icon = Icons.Rounded.Person,
                    title = stringResource(R.string.go_to_artist),
                    onClick = { onGoToArtist(); onDismiss() },
                )
            }
            if (onShare != null) {
                SheetItem(
                    icon = Icons.Rounded.Share,
                    title = stringResource(R.string.share),
                    onClick = { onShare(); onDismiss() },
                )
            }
            SheetItem(
                icon = Icons.Rounded.Alarm,
                title = stringResource(R.string.use_as_sound),
                onClick = { onUseAsSound(); onDismiss() },
            )
            SheetItem(
                icon = Icons.Rounded.Info,
                title = stringResource(R.string.song_info),
                onClick = { onShowInfo(); onDismiss() },
            )
            if (onRemove != null && removeLabel != null) {
                SheetItem(
                    icon = Icons.Rounded.Delete,
                    title = removeLabel,
                    tint = MaterialTheme.colorScheme.error,
                    onClick = { onRemove(); onDismiss() },
                )
            }
            // Borra el archivo, no solo lo quita de una lista: va el último y en rojo.
            if (onDeleteFromDevice != null) {
                SheetItem(
                    icon = Icons.Rounded.DeleteForever,
                    title = stringResource(R.string.delete_from_device),
                    tint = MaterialTheme.colorScheme.error,
                    onClick = { onDeleteFromDevice(); onDismiss() },
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

// ---------------------------------------------------------------- Ordenar

@Composable
fun <T> SortSheet(
    options: List<Pair<T, String>>,
    selected: T,
    ascending: Boolean,
    onSelect: (T, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding()) {
            SheetTitle(stringResource(R.string.sort_by))
            options.forEach { (value, label) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(value, ascending) }
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = value == selected, onClick = { onSelect(value, ascending) })
                    Spacer(Modifier.width(8.dp))
                    Text(label, style = MaterialTheme.typography.bodyLarge)
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilterChip(
                    selected = ascending,
                    onClick = { onSelect(selected, true) },
                    label = { Text(stringResource(R.string.sort_ascending)) },
                    leadingIcon = { Icon(Icons.Rounded.ArrowUpward, null, Modifier.size(18.dp)) },
                )
                FilterChip(
                    selected = !ascending,
                    onClick = { onSelect(selected, false) },
                    label = { Text(stringResource(R.string.sort_descending)) },
                    leadingIcon = { Icon(Icons.Rounded.ArrowDownward, null, Modifier.size(18.dp)) },
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// ---------------------------------------------------------------- Añadir a lista

@Composable
fun AddToPlaylistSheet(
    playlists: List<PlaylistWithSongs>,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    onCreateNew: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding()) {
            SheetTitle(stringResource(R.string.add_to_playlist))
            SheetItem(
                icon = Icons.Rounded.Add,
                title = stringResource(R.string.new_playlist),
                tint = MaterialTheme.colorScheme.primary,
                onClick = onCreateNew,
            )
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
            LazyColumn(modifier = Modifier.height(if (playlists.size > 5) 320.dp else (playlists.size * 72).dp)) {
                items(playlists, key = { it.playlist.id }) { entry ->
                    PlaylistRow(
                        name = entry.playlist.name,
                        songCount = entry.playlist.songIds.size,
                        songs = entry.songs,
                        onClick = { onSelect(entry.playlist.id) },
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// ---------------------------------------------------------------- Temporizador

@Composable
fun SleepTimerSheet(
    isActive: Boolean,
    remainingLabel: String?,
    onDismiss: () -> Unit,
    onSelectMinutes: (Int) -> Unit,
    onEndOfTrack: () -> Unit,
    onCancel: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding()) {
            SheetTitle(stringResource(R.string.sleep_timer))
            if (isActive && remainingLabel != null) {
                Text(
                    text = stringResource(R.string.sleep_timer_active, remainingLabel),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
            }
            listOf(10, 15, 30, 45, 60, 90).forEach { minutes ->
                SheetItem(
                    icon = Icons.Rounded.Timer,
                    title = stringResource(R.string.sleep_timer_minutes, minutes),
                    onClick = { onSelectMinutes(minutes); onDismiss() },
                )
            }
            SheetItem(
                icon = Icons.Rounded.Timer,
                title = stringResource(R.string.sleep_timer_end_of_track),
                onClick = { onEndOfTrack(); onDismiss() },
            )
            if (isActive) {
                HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
                SheetItem(
                    icon = Icons.Rounded.Delete,
                    title = stringResource(R.string.sleep_timer_cancel),
                    tint = MaterialTheme.colorScheme.error,
                    onClick = { onCancel(); onDismiss() },
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// ---------------------------------------------------------------- Velocidad

/** De media a doble, en pasos de 0,05: el recorrido habitual en los reproductores. */
private const val SPEED_MIN_PERCENT = 50
private const val SPEED_MAX_PERCENT = 200
private const val SPEED_STEP_PERCENT = 5

/**
 * Lleva el valor al múltiplo de 0,05 más cercano. La cuenta va en enteros a propósito:
 * hacerla con decimales dejaba valores como 1,0000001, que no es "normal" ni para el
 * botón de reinicio ni para la marca del acceso rápido de la pantalla de reproducción.
 */
private fun snapSpeed(value: Float): Float {
    val percent = ((value * 100f / SPEED_STEP_PERCENT).roundToInt() * SPEED_STEP_PERCENT)
        .coerceIn(SPEED_MIN_PERCENT, SPEED_MAX_PERCENT)
    return percent / 100f
}

private fun isNormalSpeed(value: Float): Boolean = kotlin.math.abs(value - 1f) < 0.001f

/**
 * Velocidad de reproducción. Antes eran seis fichas apretadas en una sola fila que no
 * cabía de ancho en el teléfono, y debajo un renglón que se limitaba a repetir el valor
 * elegido. Ahora manda el número —grande, y en el color de acento cuando no es el
 * normal— y debajo una sola barra, con un botón de menos y otro de más para afinar de
 * 0,05 en 0,05. El cambio se oye al momento porque la hoja ya no se cierra al tocar: se
 * afina escuchando y se cierra cuando suena bien.
 */
@Composable
fun PlaybackSpeedSheet(
    current: Float,
    onDismiss: () -> Unit,
    onSelect: (Float) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        // El deslizador se pinta con su propio valor y no con el que devuelve el
        // reproductor: ese llega con retraso y, en pleno arrastre, tiraba del pulgar
        // hacia atrás. Fuera del arrastre los dos van al mismo compás.
        var dragging by remember { mutableStateOf(false) }
        var draft by remember { mutableFloatStateOf(snapSpeed(current)) }
        LaunchedEffect(current) { if (!dragging) draft = snapSpeed(current) }

        fun apply(value: Float) {
            val snapped = snapSpeed(value)
            if (snapped == draft) return
            draft = snapped
            onSelect(snapped)
        }

        val normal = isNormalSpeed(draft)
        val accent = if (normal) MaterialTheme.colorScheme.onSurface
        else MaterialTheme.colorScheme.primary

        Column(
            modifier = Modifier.navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth()) { SheetTitle(stringResource(R.string.playback_speed)) }

            // ---------- El valor, en grande ----------
            Text(
                text = stringResource(R.string.speed_value, formatSpeed(draft)),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Medium,
                color = accent,
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
            )
            Text(
                text = stringResource(if (normal) R.string.speed_normal else R.string.speed_changed),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(18.dp))

            // ---------- Menos, deslizador, más ----------
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SpeedNudge(
                    icon = Icons.Rounded.Remove,
                    description = stringResource(R.string.speed_slower),
                    enabled = draft > SPEED_MIN_PERCENT / 100f,
                    onClick = { apply(draft - SPEED_STEP_PERCENT / 100f) },
                )
                MinimalSlider(
                    value = draft,
                    onValueChange = { raw ->
                        dragging = true
                        apply(raw)
                    },
                    onValueChangeFinished = { dragging = false },
                    valueRange = SPEED_MIN_PERCENT / 100f..SPEED_MAX_PERCENT / 100f,
                    activeColor = accent,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                )
                SpeedNudge(
                    icon = Icons.Rounded.Add,
                    description = stringResource(R.string.speed_faster),
                    enabled = draft < SPEED_MAX_PERCENT / 100f,
                    onClick = { apply(draft + SPEED_STEP_PERCENT / 100f) },
                )
            }

            // ---------- Marcas bajo el deslizador ----------
            // El margen deja fuera los dos botones redondos, así las marcas caen sobre
            // el recorrido del pulgar y no sobre toda la fila.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 76.dp, end = 76.dp, top = 2.dp),
            ) {
                listOf(0.5f, 1f, 1.5f, 2f).forEachIndexed { position, mark ->
                    Text(
                        text = stringResource(R.string.speed_value, formatSpeed(mark)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        textAlign = when (position) {
                            0 -> TextAlign.Start
                            3 -> TextAlign.End
                            else -> TextAlign.Center
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            // ---------- Volver a la normal ----------
            // Solo aparece cuando hay algo que deshacer: a velocidad normal sería un
            // botón que no hace nada.
            if (!normal) {
                Surface(
                    onClick = { apply(1f) },
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.speed_reset),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

/** Botón redondo de menos o más, para afinar de 0,05 en 0,05. */
@Composable
private fun SpeedNudge(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    FilledTonalIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(44.dp),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Icon(icon, contentDescription = description, modifier = Modifier.size(22.dp))
    }
}
