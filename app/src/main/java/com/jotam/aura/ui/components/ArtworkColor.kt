package com.jotam.aura.ui.components

import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import com.jotam.aura.data.ArtworkKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Extrae el color dominante de la carátula para teñir el fondo de "Reproduciendo".
 * Si la canción no tiene imagen se usa el color primario del tema.
 */
@Composable
fun rememberArtworkAccent(artworkKey: ArtworkKey?): Color {
    val context = LocalContext.current
    val fallback = MaterialTheme.colorScheme.primary
    var target by remember { mutableStateOf(fallback) }

    LaunchedEffect(artworkKey, fallback) {
        target = fallback
        val key = artworkKey ?: return@LaunchedEffect
        val result = runCatching {
            context.imageLoader.execute(
                ImageRequest.Builder(context)
                    .data(key)
                    .size(192)
                    .allowHardware(false)
                    .build()
            )
        }.getOrNull() ?: return@LaunchedEffect

        val bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: return@LaunchedEffect
        val extracted = withContext(Dispatchers.Default) {
            runCatching {
                val palette = Palette.from(bitmap).maximumColorCount(20).generate()
                palette.vibrantSwatch?.rgb
                    ?: palette.lightVibrantSwatch?.rgb
                    ?: palette.darkVibrantSwatch?.rgb
                    ?: palette.mutedSwatch?.rgb
                    ?: palette.dominantSwatch?.rgb
            }.getOrNull()
        }
        if (extracted != null) target = Color(extracted)
    }

    val animated by animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 700),
        label = "artworkAccent",
    )
    return animated
}
