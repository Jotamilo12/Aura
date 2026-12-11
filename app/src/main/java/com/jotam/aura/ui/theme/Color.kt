package com.jotam.aura.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

val LightColors = lightColorScheme(
    primary = Color(0xFF6A44E8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE8DEFF),
    onPrimaryContainer = Color(0xFF21005E),
    inversePrimary = Color(0xFFCDBDFF),

    secondary = Color(0xFF00A19C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFB9F1EE),
    onSecondaryContainer = Color(0xFF00201F),

    tertiary = Color(0xFFDD3D74),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD9E2),
    onTertiaryContainer = Color(0xFF3E001D),

    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),

    background = Color(0xFFFBF8FF),
    onBackground = Color(0xFF1B1B21),
    surface = Color(0xFFFBF8FF),
    onSurface = Color(0xFF1B1B21),
    surfaceVariant = Color(0xFFE5E0EC),
    onSurfaceVariant = Color(0xFF47464F),
    surfaceTint = Color(0xFF6A44E8),

    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF5F2FA),
    surfaceContainer = Color(0xFFEFECF5),
    surfaceContainerHigh = Color(0xFFE9E6F0),
    surfaceContainerHighest = Color(0xFFE3E0EA),

    outline = Color(0xFF787680),
    outlineVariant = Color(0xFFC8C5D0),
    inverseSurface = Color(0xFF303036),
    inverseOnSurface = Color(0xFFF3EFF7),
    scrim = Color(0xFF000000),
)

val DarkColors = darkColorScheme(
    primary = Color(0xFFCDBDFF),
    onPrimary = Color(0xFF380094),
    primaryContainer = Color(0xFF4F27CE),
    onPrimaryContainer = Color(0xFFE8DEFF),
    inversePrimary = Color(0xFF6A44E8),

    secondary = Color(0xFF5CD9D4),
    onSecondary = Color(0xFF003735),
    secondaryContainer = Color(0xFF00504E),
    onSecondaryContainer = Color(0xFFB9F1EE),

    tertiary = Color(0xFFFFB1C6),
    onTertiary = Color(0xFF650033),
    tertiaryContainer = Color(0xFF8E1150),
    onTertiaryContainer = Color(0xFFFFD9E2),

    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),

    background = Color(0xFF121118),
    onBackground = Color(0xFFE5E1E9),
    surface = Color(0xFF121118),
    onSurface = Color(0xFFE5E1E9),
    surfaceVariant = Color(0xFF47464F),
    onSurfaceVariant = Color(0xFFC8C5D0),
    surfaceTint = Color(0xFFCDBDFF),

    surfaceContainerLowest = Color(0xFF0D0C12),
    surfaceContainerLow = Color(0xFF1A1920),
    surfaceContainer = Color(0xFF1E1D24),
    surfaceContainerHigh = Color(0xFF29282F),
    surfaceContainerHighest = Color(0xFF34333A),

    outline = Color(0xFF928F9A),
    outlineVariant = Color(0xFF47464F),
    inverseSurface = Color(0xFFE5E1E9),
    inverseOnSurface = Color(0xFF303036),
    scrim = Color(0xFF000000),
)

/** Degradados usados como respaldo cuando una canción no tiene carátula. */
val ArtworkGradients = listOf(
    listOf(Color(0xFF8B5CF6), Color(0xFF3B82F6)),
    listOf(Color(0xFFF472B6), Color(0xFF8B5CF6)),
    listOf(Color(0xFF06B6D4), Color(0xFF3B82F6)),
    listOf(Color(0xFFFBBF24), Color(0xFFF472B6)),
    listOf(Color(0xFF34D399), Color(0xFF06B6D4)),
    listOf(Color(0xFFF87171), Color(0xFFFBBF24)),
)
