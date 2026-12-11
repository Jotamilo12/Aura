package com.jotam.aura.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.jotam.aura.data.AccentColor
import kotlin.math.abs

/**
 * Construye un esquema Material 3 completo a partir del color de acento elegido.
 * Trabajamos en HSL: conservamos el tono del acento y movemos saturación y luminosidad
 * para obtener contenedores, superficies y contrastes coherentes en claro y oscuro.
 */
fun accentColorScheme(accent: AccentColor, dark: Boolean): ColorScheme {
    val (hue, saturation, _) = Color(accent.seed.toInt()).toHsl()
    // El acento neutro se mantiene apagado; el resto se satura para que el color se note.
    val base = saturation.coerceIn(0.10f, 0.82f)
    val tertiaryHue = (hue + 55f) % 360f
    val secondaryHue = (hue + 335f) % 360f

    return if (dark) {
        darkColorScheme(
            primary = hsl(hue, base * 0.85f, 0.78f),
            onPrimary = hsl(hue, base, 0.16f),
            primaryContainer = hsl(hue, base * 0.9f, 0.32f),
            onPrimaryContainer = hsl(hue, base * 0.55f, 0.91f),
            inversePrimary = hsl(hue, base, 0.44f),

            secondary = hsl(secondaryHue, base * 0.5f, 0.76f),
            onSecondary = hsl(secondaryHue, base * 0.6f, 0.16f),
            secondaryContainer = hsl(secondaryHue, base * 0.55f, 0.28f),
            onSecondaryContainer = hsl(secondaryHue, base * 0.4f, 0.89f),

            tertiary = hsl(tertiaryHue, base * 0.6f, 0.77f),
            onTertiary = hsl(tertiaryHue, base * 0.7f, 0.17f),
            tertiaryContainer = hsl(tertiaryHue, base * 0.6f, 0.30f),
            onTertiaryContainer = hsl(tertiaryHue, base * 0.45f, 0.90f),

            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6),

            background = hsl(hue, base * 0.22f, 0.075f),
            onBackground = hsl(hue, base * 0.12f, 0.90f),
            surface = hsl(hue, base * 0.22f, 0.075f),
            onSurface = hsl(hue, base * 0.12f, 0.90f),
            surfaceVariant = hsl(hue, base * 0.14f, 0.28f),
            onSurfaceVariant = hsl(hue, base * 0.12f, 0.79f),
            surfaceTint = hsl(hue, base * 0.85f, 0.78f),

            surfaceContainerLowest = hsl(hue, base * 0.22f, 0.05f),
            surfaceContainerLow = hsl(hue, base * 0.20f, 0.10f),
            surfaceContainer = hsl(hue, base * 0.18f, 0.13f),
            surfaceContainerHigh = hsl(hue, base * 0.16f, 0.18f),
            surfaceContainerHighest = hsl(hue, base * 0.15f, 0.22f),

            outline = hsl(hue, base * 0.10f, 0.58f),
            outlineVariant = hsl(hue, base * 0.14f, 0.29f),
            inverseSurface = hsl(hue, base * 0.10f, 0.90f),
            inverseOnSurface = hsl(hue, base * 0.16f, 0.20f),
            scrim = Color.Black,
        )
    } else {
        lightColorScheme(
            primary = hsl(hue, base, 0.43f),
            onPrimary = Color.White,
            primaryContainer = hsl(hue, base * 0.72f, 0.90f),
            onPrimaryContainer = hsl(hue, base, 0.16f),
            inversePrimary = hsl(hue, base * 0.85f, 0.78f),

            secondary = hsl(secondaryHue, base * 0.55f, 0.40f),
            onSecondary = Color.White,
            secondaryContainer = hsl(secondaryHue, base * 0.45f, 0.89f),
            onSecondaryContainer = hsl(secondaryHue, base * 0.7f, 0.15f),

            tertiary = hsl(tertiaryHue, base * 0.7f, 0.42f),
            onTertiary = Color.White,
            tertiaryContainer = hsl(tertiaryHue, base * 0.5f, 0.90f),
            onTertiaryContainer = hsl(tertiaryHue, base * 0.75f, 0.15f),

            error = Color(0xFFBA1A1A),
            onError = Color.White,
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002),

            background = hsl(hue, base * 0.35f, 0.985f),
            onBackground = hsl(hue, base * 0.20f, 0.11f),
            surface = hsl(hue, base * 0.35f, 0.985f),
            onSurface = hsl(hue, base * 0.20f, 0.11f),
            surfaceVariant = hsl(hue, base * 0.20f, 0.90f),
            onSurfaceVariant = hsl(hue, base * 0.15f, 0.31f),
            surfaceTint = hsl(hue, base, 0.43f),

            surfaceContainerLowest = Color.White,
            surfaceContainerLow = hsl(hue, base * 0.30f, 0.975f),
            surfaceContainer = hsl(hue, base * 0.28f, 0.955f),
            surfaceContainerHigh = hsl(hue, base * 0.26f, 0.935f),
            surfaceContainerHighest = hsl(hue, base * 0.24f, 0.915f),

            outline = hsl(hue, base * 0.12f, 0.50f),
            outlineVariant = hsl(hue, base * 0.18f, 0.80f),
            inverseSurface = hsl(hue, base * 0.16f, 0.20f),
            inverseOnSurface = hsl(hue, base * 0.20f, 0.96f),
            scrim = Color.Black,
        )
    }
}

/**
 * Tres tonos del mismo acento para pintar la muestra en degradado: uno claro, el
 * color de verdad y uno profundo, con un giro pequeño de tono en cada extremo.
 * Un círculo plano no dice cómo se va a ver la app; el degradado sí, y además
 * hace que elegir color se parezca más a elegir un ambiente que a picar un punto.
 */
fun accentGradient(accent: AccentColor, dark: Boolean): List<Color> {
    val (hue, saturation, _) = Color(accent.seed.toInt()).toHsl()
    val base = saturation.coerceIn(0.12f, 0.85f)
    return if (dark) {
        listOf(
            hsl(hue + 18f, base * 0.9f, 0.72f),
            hsl(hue, base, 0.55f),
            hsl(hue - 18f, base * 0.95f, 0.36f),
        )
    } else {
        listOf(
            hsl(hue + 18f, base * 0.9f, 0.66f),
            hsl(hue, base, 0.48f),
            hsl(hue - 18f, base * 0.95f, 0.31f),
        )
    }
}

// ------------------------------------------------------------------ HSL

private fun hsl(hue: Float, saturation: Float, lightness: Float): Color {
    val s = saturation.coerceIn(0f, 1f)
    val l = lightness.coerceIn(0f, 1f)
    val c = (1f - abs(2f * l - 1f)) * s
    val hPrime = ((hue % 360f) + 360f) % 360f / 60f
    val x = c * (1f - abs(hPrime % 2f - 1f))
    val (r1, g1, b1) = when (hPrime.toInt()) {
        0 -> Triple(c, x, 0f)
        1 -> Triple(x, c, 0f)
        2 -> Triple(0f, c, x)
        3 -> Triple(0f, x, c)
        4 -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val m = l - c / 2f
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
    )
}

/** Devuelve (tono 0-360, saturación 0-1, luminosidad 0-1). */
private fun Color.toHsl(): Triple<Float, Float, Float> {
    val r = red
    val g = green
    val b = blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val lightness = (max + min) / 2f
    if (delta == 0f) return Triple(0f, 0f, lightness)

    val saturation = delta / (1f - abs(2f * lightness - 1f))
    val hue = when (max) {
        r -> 60f * (((g - b) / delta) % 6f)
        g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }
    return Triple(((hue % 360f) + 360f) % 360f, saturation.coerceIn(0f, 1f), lightness)
}
