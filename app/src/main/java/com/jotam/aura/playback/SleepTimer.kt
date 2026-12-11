package com.jotam.aura.playback

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Temporizador para dormir. Vive en el ámbito de la aplicación para que siga corriendo
 * aunque la pantalla se cierre mientras el servicio de reproducción sigue activo.
 */
class SleepTimer(
    private val scope: CoroutineScope,
    private val onFinished: () -> Unit,
) {

    private val _remainingMs = MutableStateFlow<Long?>(null)
    val remainingMs: StateFlow<Long?> = _remainingMs.asStateFlow()

    private val _stopAtTrackEnd = MutableStateFlow(false)
    val stopAtTrackEnd: StateFlow<Boolean> = _stopAtTrackEnd.asStateFlow()

    val isRunning: Boolean get() = _remainingMs.value != null || _stopAtTrackEnd.value

    private var job: Job? = null

    fun start(minutes: Int) {
        cancel()
        val totalMs = minutes.coerceAtLeast(0) * 60_000L
        _remainingMs.value = totalMs
        job = scope.launch {
            val deadline = SystemClock.elapsedRealtime() + totalMs
            var left = totalMs
            while (isActive && left > 0) {
                delay(1_000)
                left = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0)
                _remainingMs.value = left.coerceAtLeast(0)
            }
            if (isActive) {
                onFinished()
                _remainingMs.value = null
            }
        }
    }

    fun stopAtEndOfCurrentTrack() {
        cancel()
        _stopAtTrackEnd.value = true
    }

    /** Lo llama [PlayerConnection] cuando cambia de pista. */
    fun onTrackChanged() {
        if (_stopAtTrackEnd.value) {
            _stopAtTrackEnd.value = false
            onFinished()
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        _remainingMs.value = null
        _stopAtTrackEnd.value = false
    }
}
