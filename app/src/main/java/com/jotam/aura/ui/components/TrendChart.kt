package com.jotam.aura.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jotam.aura.data.TrendBucket

/**
 * Gráfico de barras de la actividad de escucha. Tocar una barra muestra su detalle,
 * que es más útil en móvil que intentar leer etiquetas diminutas.
 */
@Composable
fun TrendChart(
    buckets: List<TrendBucket>,
    minutesLabel: (Long) -> String,
    modifier: Modifier = Modifier,
) {
    if (buckets.isEmpty()) return

    var selected by remember(buckets) { mutableIntStateOf(-1) }
    val peak = buckets.maxOf { it.minutes }.coerceAtLeast(1L)
    // Con muchas barras (un mes) las etiquetas no caben todas: se muestran salteadas.
    val labelStep = if (buckets.size > 14) 7 else 1

    Column(modifier) {
        val detail = buckets.getOrNull(selected)
        Text(
            text = if (detail != null) {
                "${detail.fullLabel} · ${minutesLabel(detail.minutes)}"
            } else {
                buckets.first().fullLabel + " – " + buckets.last().fullLabel
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp),
            horizontalArrangement = Arrangement.spacedBy(if (buckets.size > 14) 2.dp else 6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            buckets.forEachIndexed { index, bucket ->
                val fraction = (bucket.minutes.toFloat() / peak).coerceIn(0f, 1f)
                val animated by animateFloatAsState(
                    targetValue = fraction,
                    animationSpec = tween(420),
                    label = "bar$index",
                )
                val isSelected = index == selected
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { selected = if (isSelected) -1 else index },
                    verticalArrangement = Arrangement.Bottom,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        // Un mínimo visible deja claro que el día existe aunque no se oyera nada.
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(animated.coerceAtLeast(0.02f))
                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                .background(
                                    if (bucket.minutes == 0L) {
                                        Brush.verticalGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                                            )
                                        )
                                    } else {
                                        Brush.verticalGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primary,
                                                MaterialTheme.colorScheme.tertiary,
                                            )
                                        )
                                    }
                                )
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (index % labelStep == 0 || isSelected) bucket.label else "",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
