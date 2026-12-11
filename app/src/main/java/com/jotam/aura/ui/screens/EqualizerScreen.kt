package com.jotam.aura.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Launch
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jotam.aura.R
import com.jotam.aura.appContainer
import com.jotam.aura.data.EqualizerSettings
import com.jotam.aura.data.SoundMode
import com.jotam.aura.playback.PlaybackService
import com.jotam.aura.ui.LibraryViewModel
import com.jotam.aura.ui.components.DetailTopBar
import com.jotam.aura.ui.components.MinimalSlider
import kotlinx.coroutines.launch

/**
 * Ecualizador propio: activar, elegir preset del dispositivo, ajustar bandas a mano
 * y reforzar los graves. Todo se guarda y se aplica al instante sobre la reproducción.
 */
@Composable
fun EqualizerScreen(
    library: LibraryViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val container = remember { context.appContainer }
    val controller = container.equalizer
    val scope = rememberCoroutineScope()

    val eq by controller.settings.collectAsStateWithLifecycle()
    val settings by library.settings.collectAsStateWithLifecycle()
    val deviceInfo = remember { controller.deviceInfo() }
    val systemUnavailable = stringResource(R.string.settings_equalizer_unavailable)

    fun save(updated: EqualizerSettings) {
        scope.launch { container.preferences.saveEqualizer(updated) }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            DetailTopBar(title = stringResource(R.string.settings_equalizer), onBack = onBack)
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = innerPadding.calculateTopPadding(), bottom = 32.dp),
        ) {
            // Los modos karaoke/podcast se retiraron: su procesador de audio es el
            // principal sospechoso de dejar sin sonido a algunos dispositivos.
            item(key = "eq_section") {
                Text(
                    text = stringResource(R.string.settings_equalizer),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
                )
            }

            item(key = "enable") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.eq_enable),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = stringResource(R.string.eq_enable_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = eq.enabled,
                        onCheckedChange = { save(eq.copy(enabled = it)) },
                    )
                }
            }

            if (deviceInfo == null) {
                item(key = "unavailable") {
                    Text(
                        text = stringResource(R.string.eq_unavailable),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
            } else {
                // ---------------- Presets ----------------
                if (deviceInfo.presets.isNotEmpty()) {
                    item(key = "presets") {
                        val customLabel = stringResource(R.string.eq_custom)
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(deviceInfo.presets.indices.toList() + listOf(-1)) { preset ->
                                FilterChip(
                                    selected = eq.preset == preset,
                                    enabled = eq.enabled,
                                    onClick = {
                                        if (preset >= 0) {
                                            val levels = controller.levelsForPreset(preset)
                                            save(
                                                eq.copy(
                                                    preset = preset,
                                                    bandLevels = levels ?: eq.bandLevels,
                                                )
                                            )
                                        } else {
                                            save(eq.copy(preset = -1))
                                        }
                                    },
                                    label = {
                                        Text(deviceInfo.presets.getOrNull(preset) ?: customLabel)
                                    },
                                )
                            }
                        }
                    }
                }

                // ---------------- Bandas ----------------
                items(deviceInfo.bands, key = { "band-${it.index}" }) { band ->
                    val level = eq.bandLevels.getOrNull(band.index) ?: 0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = formatFrequency(band.centerFreqHz),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(56.dp),
                        )
                        CommitSlider(
                            value = level.toFloat(),
                            valueRange = deviceInfo.minLevel.toFloat()..deviceInfo.maxLevel.toFloat(),
                            enabled = eq.enabled,
                            onCommit = { new ->
                                val levels = deviceInfo.bands.indices.map { index ->
                                    if (index == band.index) new.toInt()
                                    else eq.bandLevels.getOrNull(index) ?: 0
                                }
                                // Mover una banda a mano pasa a modo personalizado.
                                save(eq.copy(preset = -1, bandLevels = levels))
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "%+d dB".format(level / 100),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(52.dp),
                        )
                    }
                }

                // ---------------- Graves ----------------
                item(key = "bass") {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
                        Text(
                            text = stringResource(R.string.eq_bass_boost),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        CommitSlider(
                            value = eq.bassStrength.toFloat(),
                            valueRange = 0f..1000f,
                            enabled = eq.enabled,
                            onCommit = { save(eq.copy(bassStrength = it.toInt())) },
                        )
                    }
                }
            }

            item(key = "divider") { Spacer(Modifier.height(12.dp)) }

            // Acceso al ecualizador del sistema para quien prefiera el de su fabricante.
            item(key = "system") {
                TextButton(
                    onClick = {
                        val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
                            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, PlaybackService.audioSessionId)
                            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                            putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                        }
                        try {
                            context.startActivity(intent)
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, systemUnavailable, Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.padding(horizontal = 12.dp),
                ) {
                    Icon(Icons.Rounded.Launch, contentDescription = null, modifier = Modifier.width(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.eq_open_system))
                }
            }

            // ---------------- Modo de voz (experimental) ----------------
            // Al activarlo, el servicio reconstruye el reproductor con el motor de voz;
            // en Normal se usa el motor de serie intacto. Si falla en un equipo, basta
            // volver a Normal.
            item(key = "sound_mode") {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
                    Text(
                        text = stringResource(R.string.sound_mode),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    val modes = listOf(
                        SoundMode.NORMAL to stringResource(R.string.sound_mode_normal),
                        SoundMode.KARAOKE to stringResource(R.string.sound_mode_karaoke),
                        SoundMode.PODCAST to stringResource(R.string.sound_mode_podcast),
                    )
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        modes.forEachIndexed { index, (mode, label) ->
                            SegmentedButton(
                                selected = settings.soundMode == mode,
                                onClick = { library.setSoundMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(
                            when (settings.soundMode) {
                                SoundMode.NORMAL -> R.string.sound_mode_normal_desc
                                SoundMode.KARAOKE -> R.string.sound_mode_karaoke_desc
                                SoundMode.PODCAST -> R.string.sound_mode_podcast_desc
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.sound_mode_experimental_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item(key = "hint") { Spacer(Modifier.height(4.dp)) }
        }
    }
}

/** Deslizador que solo persiste el valor al soltar, para no saturar DataStore al arrastrar. */
@Composable
private fun CommitSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onCommit: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragValue by remember { mutableStateOf<Float?>(null) }
    MinimalSlider(
        value = dragValue ?: value,
        onValueChange = { dragValue = it },
        onValueChangeFinished = {
            dragValue?.let(onCommit)
            dragValue = null
        },
        valueRange = valueRange,
        enabled = enabled,
        modifier = modifier,
    )
}

private fun formatFrequency(hz: Int): String =
    if (hz >= 1000) "%.0f kHz".format(hz / 1000f) else "$hz Hz"
