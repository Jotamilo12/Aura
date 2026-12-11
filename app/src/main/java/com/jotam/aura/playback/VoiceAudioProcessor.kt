package com.jotam.aura.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import com.jotam.aura.data.SoundMode
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Procesa el audio estéreo separándolo en centro (mid) y laterales (side):
 *
 * - **Karaoke**: la voz suele estar centrada, así que quitamos el centro y dejamos los
 *   laterales. Los graves también viven en el centro, así que los reinyectamos con un
 *   filtro paso bajo para que la base rítmica no desaparezca.
 * - **Podcast**: al revés, subimos el centro (la voz), bajamos los laterales y añadimos
 *   un realce de presencia alrededor de 2,4 kHz, que es donde vive la inteligibilidad.
 *
 * Solo actúa sobre PCM de 16 bits estéreo; cualquier otro formato pasa de largo.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class VoiceAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var mode: SoundMode = SoundMode.NORMAL

    private var lowPassState = 0f
    private var lowPassCoefficient = 0f
    private val presence = Biquad()

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        // Ante cualquier formato que no sepamos tratar nos desactivamos y dejamos pasar
        // el audio. Lanzar una excepción aquí tumbaría la reproducción entera, y este
        // efecto es un extra: nunca debe impedir que suene la música.
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT ||
            inputAudioFormat.channelCount != 2
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }

        val sampleRate = inputAudioFormat.sampleRate.toFloat()
        // Paso bajo de un polo a 190 Hz para conservar bombo y bajo en modo karaoke.
        val dt = 1f / sampleRate
        val rc = 1f / (2f * PI.toFloat() * 190f)
        lowPassCoefficient = dt / (rc + dt)
        presence.setPeaking(sampleRate, centerHz = 2400f, q = 0.9f, gainDb = 4.5f)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val limit = inputBuffer.limit()
        val output = replaceOutputBuffer(limit - inputBuffer.position())

        when (mode) {
            SoundMode.NORMAL -> output.put(inputBuffer)

            SoundMode.KARAOKE -> while (inputBuffer.position() < limit) {
                val left = inputBuffer.short.toFloat()
                val right = inputBuffer.short.toFloat()
                val mid = (left + right) * 0.5f
                val side = (left - right) * 0.5f
                lowPassState += lowPassCoefficient * (mid - lowPassState)
                val sample = side * 1.6f + lowPassState * 0.95f
                val value = clampToPcm(sample)
                output.putShort(value)
                output.putShort(value)
            }

            SoundMode.PODCAST -> while (inputBuffer.position() < limit) {
                val left = inputBuffer.short.toFloat()
                val right = inputBuffer.short.toFloat()
                val mid = (left + right) * 0.5f
                val side = (left - right) * 0.5f
                val voice = presence.process(mid) * 1.25f
                val ambience = side * 0.55f
                output.putShort(clampToPcm(voice + ambience))
                output.putShort(clampToPcm(voice - ambience))
            }
        }

        output.flip()
    }

    override fun onFlush() {
        lowPassState = 0f
        presence.reset()
    }

    override fun onReset() {
        lowPassState = 0f
        lowPassCoefficient = 0f
        presence.reset()
    }

    private fun clampToPcm(value: Float): Short =
        value.coerceIn(Short.MIN_VALUE.toFloat(), Short.MAX_VALUE.toFloat()).toInt().toShort()

    /** Filtro biquad de segundo orden; solo usamos la variante "peaking" para la presencia. */
    private class Biquad {
        private var b0 = 1f
        private var b1 = 0f
        private var b2 = 0f
        private var a1 = 0f
        private var a2 = 0f
        private var x1 = 0f
        private var x2 = 0f
        private var y1 = 0f
        private var y2 = 0f

        fun setPeaking(sampleRate: Float, centerHz: Float, q: Float, gainDb: Float) {
            val a = 10f.pow(gainDb / 40f)
            val w0 = 2f * PI.toFloat() * centerHz / sampleRate
            val alpha = sin(w0) / (2f * q)
            val cosW0 = cos(w0)
            val a0 = 1f + alpha / a
            b0 = (1f + alpha * a) / a0
            b1 = (-2f * cosW0) / a0
            b2 = (1f - alpha * a) / a0
            a1 = (-2f * cosW0) / a0
            a2 = (1f - alpha / a) / a0
            reset()
        }

        fun process(input: Float): Float {
            val output = b0 * input + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = input
            y2 = y1
            y1 = output
            return output
        }

        fun reset() {
            x1 = 0f
            x2 = 0f
            y1 = 0f
            y2 = 0f
        }
    }
}
