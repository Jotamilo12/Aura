package com.jotam.aura.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.jotam.aura.appContainer
import com.jotam.aura.data.ArtworkKey
import com.jotam.aura.ui.theme.ArtworkGradients

/**
 * Carátula con degradado de respaldo: si la canción no tiene imagen se ve un
 * degradado estable (siempre el mismo para el mismo álbum) con una nota musical.
 */
@Composable
fun Artwork(
    artworkKey: ArtworkKey?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    seed: Int = 0,
    contentDescription: String? = null,
    overlay: @Composable (BoxScope.() -> Unit)? = null,
) {
    val gradient = remember(seed) { ArtworkGradients[seed.mod(ArtworkGradients.size)] }
    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.linearGradient(gradient)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.9f),
            modifier = Modifier.fillMaxSize(0.38f),
        )
        if (artworkKey != null) {
            val context = LocalContext.current
            // Cambia al descargar una portada nueva, para recargar la imagen al momento.
            val coverVersions by context.appContainer.coverArt.versions.collectAsState()
            val coverVersion = if (artworkKey.albumId > 0L) coverVersions[artworkKey.albumId] ?: 0L else 0L
            // remember por clave: evita recrear la petición (y parpadear) en cada recomposición.
            val request = remember(artworkKey, coverVersion) {
                ImageRequest.Builder(context)
                    .data(artworkKey)
                    .crossfade(true)
                    .apply {
                        if (coverVersion > 0L) {
                            memoryCacheKey("album:${artworkKey.albumId}:$coverVersion")
                        }
                    }
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        overlay?.invoke(this)
    }
}
