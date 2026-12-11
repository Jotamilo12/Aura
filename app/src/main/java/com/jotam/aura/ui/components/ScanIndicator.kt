package com.jotam.aura.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jotam.aura.R
import com.jotam.aura.data.ScanPhase
import com.jotam.aura.data.ScanProgress
import java.text.NumberFormat
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin

private const val BAR_COUNT = 42

/**
 * Barra de escaneo con forma de onda de audio: el tramo ya leído queda encendido y
 * late, el que falta se ve plano y apagado, y el cabezal lleva un halo que levanta
 * las barras que está tocando. El porcentaje sale de las filas reales del cursor de
 * MediaStore, así que avanza de verdad en vez de ser una animación de adorno.
 */
@Composable
fun ScanIndicator(
    progress: ScanProgress,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "scan")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1_500, easing = LinearEasing), RepeatMode.Restart),
        label = "pulse",
    )
    // Mientras no se conoce el total, el cabezal recorre la onda de lado a lado.
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1_400, easing = LinearEasing), RepeatMode.Restart),
        label = "sweep",
    )
    val settled by animateFloatAsState(
        targetValue = progress.fraction,
        animationSpec = tween(400, easing = LinearEasing),
        label = "fraction",
    )

    val indeterminate = progress.isIndeterminate
    val head = if (indeterminate) sweep else settled

    // Alturas fijas por barra: la onda no puede cambiar de forma en cada recomposición.
    val seeds = remember {
        List(BAR_COUNT) { index ->
            val noise = sin(index * 12.9898f) * 43758.55f
            0.30f + 0.70f * abs(noise - floor(noise))
        }
    }
    val numbers = remember { NumberFormat.getIntegerInstance() }

    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val resting = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp),
        ) {
            // Barra y hueco del mismo ancho, para que la onda respire.
            val slot = size.width / (BAR_COUNT * 2f - 1f)
            val centerY = size.height / 2f
            val headBar = head * (BAR_COUNT - 1)

            for (index in 0 until BAR_COUNT) {
                val distance = abs(index - headBar)
                val glow = exp(-(distance * distance) / 7f)
                val done = !indeterminate && index <= headBar
                val beat = if (done) 0.68f + 0.32f * sin(pulse * 1.7f + index * 0.5f) else 0.34f
                val amplitude = (seeds[index] * beat * (1f + glow * 1.1f)).coerceIn(0.06f, 1f)
                val barHeight = (size.height * 0.92f * amplitude).coerceAtLeast(slot)
                val color = if (done) {
                    lerp(primary, tertiary, index / (BAR_COUNT - 1f))
                } else {
                    lerp(resting, primary, glow)
                }
                val alpha = if (done) 1f else (0.18f + glow * 0.7f).coerceAtMost(1f)

                drawRoundRect(
                    color = color.copy(alpha = alpha),
                    topLeft = Offset(index * slot * 2f, centerY - barHeight / 2f),
                    size = Size(slot, barHeight),
                    cornerRadius = CornerRadius(slot / 2f),
                )
            }
        }

        if (!indeterminate) {
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = (head * 100).toInt().toString(),
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 46.sp,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "%",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 4.dp, bottom = 9.dp),
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = when (progress.phase) {
                ScanPhase.GENRES -> stringResource(R.string.scan_genres)
                ScanPhase.FINISHING -> stringResource(R.string.scan_finishing)
                else -> stringResource(R.string.loading_library)
            },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )

        if (progress.total > 0) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(
                    R.string.scan_counter,
                    numbers.format(progress.processed),
                    numbers.format(progress.total),
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        // El título va cambiando a toda velocidad: es lo que hace que se vea trabajar.
        Spacer(Modifier.height(8.dp))
        Box(modifier = Modifier.height(20.dp), contentAlignment = Alignment.Center) {
            Crossfade(
                targetState = progress.currentTitle,
                animationSpec = tween(200),
                label = "scanTitle",
            ) { title ->
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
