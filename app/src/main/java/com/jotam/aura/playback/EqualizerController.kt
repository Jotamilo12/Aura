package com.jotam.aura.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import com.jotam.aura.data.EqualizerSettings
import com.jotam.aura.data.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Ecualizador propio de la app: se engancha a la sesión de audio del reproductor
 * y aplica el estado guardado (preset o bandas personalizadas + refuerzo de graves).
 * Los efectos son del sistema (android.media.audiofx), así que no consumen batería extra.
 */
class EqualizerController(
    private val preferences: UserPreferences,
    scope: CoroutineScope,
) {

    data class Band(val index: Int, val centerFreqHz: Int)

    /** Capacidades del ecualizador del dispositivo; constantes para todo el sistema. */
    data class DeviceInfo(
        val bands: List<Band>,
        val minLevel: Int,
        val maxLevel: Int,
        val presets: List<String>,
    )

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var sessionId = 0

    @Volatile
    private var current = EqualizerSettings()

    private val _settings = MutableStateFlow(EqualizerSettings())
    val settings: StateFlow<EqualizerSettings> = _settings.asStateFlow()

    init {
        scope.launch {
            preferences.equalizer.collect { saved ->
                current = saved
                _settings.value = saved
                apply()
            }
        }
    }

    @Synchronized
    fun attach(audioSessionId: Int) {
        if (audioSessionId == 0 || audioSessionId == sessionId) return
        releaseEffects()
        sessionId = audioSessionId
        apply()
    }

    @Synchronized
    fun detach() {
        releaseEffects()
        sessionId = 0
    }

    /** Lee las capacidades del dispositivo, usando una instancia temporal si aún no hay sesión. */
    fun deviceInfo(): DeviceInfo? {
        val attached = equalizer
        val temp = if (attached == null) {
            // La sesión 0 (mezcla global) solo se usa un instante para leer la configuración.
            runCatching { Equalizer(0, 0) }.getOrNull() ?: return null
        } else null
        val eq = attached ?: temp ?: return null
        return try {
            val range = eq.bandLevelRange
            DeviceInfo(
                bands = (0 until eq.numberOfBands).map { band ->
                    Band(band, eq.getCenterFreq(band.toShort()) / 1000)
                },
                minLevel = range[0].toInt(),
                maxLevel = range[1].toInt(),
                presets = (0 until eq.numberOfPresets).map { eq.getPresetName(it.toShort()) },
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { temp?.release() }
        }
    }

    /** Niveles de banda que produce un preset, para pintar los deslizadores al elegirlo. */
    fun levelsForPreset(preset: Int): List<Int>? {
        val attached = equalizer
        val temp = if (attached == null) runCatching { Equalizer(0, 0) }.getOrNull() ?: return null else null
        val eq = attached ?: temp ?: return null
        return try {
            eq.usePreset(preset.toShort())
            (0 until eq.numberOfBands).map { eq.getBandLevel(it.toShort()).toInt() }
        } catch (_: Exception) {
            null
        } finally {
            // Si se usó la instancia enganchada, apply() restaura el estado real.
            runCatching { temp?.release() }
            if (temp == null) apply()
        }
    }

    private fun releaseEffects() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
    }

    @Synchronized
    private fun apply() {
        val state = current
        // Con el ecualizador apagado no dejamos efectos enganchados a la salida de
        // audio: en algunos dispositivos su sola presencia (aunque estén inactivos)
        // impide crear el AudioTrack y ninguna canción llega a sonar.
        if (!state.enabled || sessionId == 0) {
            releaseEffects()
            return
        }
        if (equalizer == null) runCatching { equalizer = Equalizer(EFFECT_PRIORITY, sessionId) }
        if (bassBoost == null) runCatching { bassBoost = BassBoost(EFFECT_PRIORITY, sessionId) }
        equalizer?.let { eq ->
            runCatching {
                if (state.preset >= 0 && state.preset < eq.numberOfPresets) {
                    eq.usePreset(state.preset.toShort())
                } else {
                    val range = eq.bandLevelRange
                    state.bandLevels.forEachIndexed { band, level ->
                        if (band < eq.numberOfBands) {
                            eq.setBandLevel(
                                band.toShort(),
                                level.coerceIn(range[0].toInt(), range[1].toInt()).toShort(),
                            )
                        }
                    }
                }
                eq.enabled = true
            }
        }
        bassBoost?.let { bb ->
            runCatching {
                if (bb.strengthSupported) bb.setStrength(state.bassStrength.coerceIn(0, 1000).toShort())
                bb.enabled = state.bassStrength > 0
            }
        }
    }

    private companion object {
        const val EFFECT_PRIORITY = 900
    }
}
