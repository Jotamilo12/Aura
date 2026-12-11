package com.jotam.aura.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jotam.aura.BuildConfig
import com.jotam.aura.R
import com.jotam.aura.data.AccentColor
import com.jotam.aura.data.AppLanguage
import com.jotam.aura.data.ThemeMode
import com.jotam.aura.ui.LibraryViewModel
import com.jotam.aura.ui.components.DetailTopBar
import com.jotam.aura.ui.theme.accentGradient

@Composable
fun SettingsScreen(
    library: LibraryViewModel,
    onBack: () -> Unit,
    onOpenEqualizer: () -> Unit,
) {
    val context = LocalContext.current
    val settings by library.settings.collectAsStateWithLifecycle()

    var showLanguagePicker by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            DetailTopBar(title = stringResource(R.string.title_settings), onBack = onBack)
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = innerPadding.calculateTopPadding(), bottom = 32.dp),
        ) {
            // ---------------- Apariencia ----------------
            item(key = "appearance") { SettingsSectionTitle(stringResource(R.string.settings_appearance)) }

            item(key = "theme") {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.DarkMode,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(16.dp))
                        Text(
                            text = stringResource(R.string.settings_theme),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    val options = listOf(
                        ThemeMode.SYSTEM to stringResource(R.string.settings_theme_system),
                        ThemeMode.LIGHT to stringResource(R.string.settings_theme_light),
                        ThemeMode.DARK to stringResource(R.string.settings_theme_dark),
                    )
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        options.forEachIndexed { index, (mode, label) ->
                            SegmentedButton(
                                selected = settings.themeMode == mode,
                                onClick = { library.setThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            )
                        }
                    }
                }
            }

            item(key = "dynamic") {
                SettingsSwitchRow(
                    icon = Icons.Rounded.Palette,
                    title = stringResource(R.string.settings_dynamic_color),
                    subtitle = stringResource(R.string.settings_dynamic_color_desc),
                    checked = settings.dynamicColor,
                    onCheckedChange = library::setDynamicColor,
                )
            }

            item(key = "accent") {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.ColorLens,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.settings_accent),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(
                                text = if (settings.dynamicColor) {
                                    stringResource(R.string.settings_accent_dynamic_hint)
                                } else {
                                    stringResource(R.string.settings_accent_desc)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    // Todos los colores a la vista en filas que se ajustan al ancho:
                    // con una tira horizontal la mitad quedaba escondida.
                    val darkUi = MaterialTheme.colorScheme.background.luminance() < 0.5f
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AccentColor.entries.forEach { accent ->
                            AccentTile(
                                colors = accentGradient(accent, darkUi),
                                selected = !settings.dynamicColor && settings.accentColor == accent,
                                dimmed = settings.dynamicColor,
                                onClick = {
                                    // Tocar un color siempre hace algo visible: si el
                                    // color dinámico estaba puesto se apaga solo, que
                                    // era lo que dejaba el selector muerto sin avisar.
                                    if (settings.dynamicColor) library.setDynamicColor(false)
                                    library.setAccentColor(accent)
                                },
                            )
                        }
                    }
                }
            }

            item(key = "language") {
                SettingsClickRow(
                    icon = Icons.Rounded.Language,
                    title = stringResource(R.string.settings_language),
                    subtitle = languageLabel(settings.language),
                    onClick = { showLanguagePicker = true },
                )
            }

            item(key = "divider1") { Spacer(Modifier.height(12.dp)) }

            // ---------------- Biblioteca ----------------
            item(key = "library") { SettingsSectionTitle(stringResource(R.string.settings_library)) }

            item(key = "short") {
                SettingsSwitchRow(
                    icon = Icons.Rounded.Timer,
                    title = stringResource(R.string.settings_ignore_short),
                    subtitle = stringResource(R.string.settings_ignore_short_desc),
                    checked = settings.ignoreShortClips,
                    onCheckedChange = library::setIgnoreShortClips,
                )
            }

            item(key = "divider2") { Spacer(Modifier.height(12.dp)) }

            // ---------------- Reproducción ----------------
            item(key = "playback") { SettingsSectionTitle(stringResource(R.string.settings_playback)) }

            item(key = "equalizer") {
                SettingsClickRow(
                    icon = Icons.Rounded.Equalizer,
                    title = stringResource(R.string.settings_equalizer),
                    subtitle = stringResource(R.string.settings_equalizer_own_desc),
                    onClick = onOpenEqualizer,
                )
            }

            item(key = "skip_silence") {
                SettingsSwitchRow(
                    icon = Icons.Rounded.GraphicEq,
                    title = stringResource(R.string.settings_skip_silence),
                    subtitle = stringResource(R.string.settings_skip_silence_desc),
                    checked = settings.skipSilence,
                    onCheckedChange = library::setSkipSilence,
                )
            }

            item(key = "divider3") { Spacer(Modifier.height(12.dp)) }

            // ---------------- Acerca de ----------------
            item(key = "about") { SettingsSectionTitle(stringResource(R.string.settings_about)) }

            item(key = "version") {
                SettingsClickRow(
                    icon = Icons.Rounded.Info,
                    title = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                    subtitle = stringResource(R.string.settings_about_desc),
                    onClick = {},
                )
            }

            item(key = "credit") {
                SettingsClickRow(
                    icon = Icons.Rounded.Favorite,
                    title = stringResource(R.string.about_credit),
                    subtitle = null,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/jotamilo12"))
                            )
                        }
                    },
                )
            }
        }
    }

    if (showLanguagePicker) {
        ModalBottomSheet(onDismissRequest = { showLanguagePicker = false }) {
            Column(Modifier.navigationBarsPadding()) {
                Text(
                    text = stringResource(R.string.settings_language),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                LazyColumn {
                    items(AppLanguage.entries.toList()) { language ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    library.setLanguage(language)
                                    showLanguagePicker = false
                                }
                                .padding(horizontal = 20.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = settings.language == language,
                                onClick = {
                                    library.setLanguage(language)
                                    showLanguagePicker = false
                                },
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(languageLabel(language), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/**
 * Muestra de color: un azulejo con el degradado del tema, no un punto plano. El
 * elegido crece un poco, se rodea de un aro y saca la marca; los demás se quedan
 * quietos, así que la fila no baila al cambiar de color.
 */
@Composable
private fun AccentTile(
    colors: List<Color>,
    selected: Boolean,
    dimmed: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = spring(dampingRatio = 0.55f),
        label = "accent-scale",
    )
    val ring by animateDpAsState(
        targetValue = if (selected) 3.dp else 0.dp,
        label = "accent-ring",
    )
    val check by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.5f),
        label = "accent-check",
    )
    Box(
        modifier = Modifier
            .size(60.dp)
            .scale(scale)
            .alpha(if (dimmed) 0.45f else 1f)
            .clip(shape)
            .background(Brush.linearGradient(colors))
            .border(width = ring, color = MaterialTheme.colorScheme.onSurface, shape = shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (check > 0.01f) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .size(24.dp)
                    .scale(check),
            )
        }
    }
}

/**
 * Cada idioma se muestra escrito en sí mismo, que es como los reconoce quien lo habla.
 * "Seguir al sistema" sí se traduce, porque lo lee el usuario en su idioma actual.
 */
@Composable
private fun languageLabel(language: AppLanguage): String = when (language) {
    AppLanguage.SYSTEM -> stringResource(R.string.settings_language_system)
    AppLanguage.ENGLISH -> "English"
    AppLanguage.SPANISH -> "Español"
    AppLanguage.CHINESE -> "中文"
    AppLanguage.HINDI -> "हिन्दी"
    AppLanguage.ARABIC -> "العربية"
    AppLanguage.PORTUGUESE -> "Português"
    AppLanguage.BENGALI -> "বাংলা"
    AppLanguage.RUSSIAN -> "Русский"
    AppLanguage.JAPANESE -> "日本語"
    AppLanguage.GERMAN -> "Deutsch"
    AppLanguage.FRENCH -> "Français"
    AppLanguage.INDONESIAN -> "Bahasa Indonesia"
    AppLanguage.TURKISH -> "Türkçe"
    AppLanguage.KOREAN -> "한국어"
    AppLanguage.ITALIAN -> "Italiano"
}

@Composable
private fun SettingsSectionTitle(title: String) {
    // Etiqueta pequeña y tenue: las secciones se separan con aire, no con líneas ni color.
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 4.dp),
    )
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsClickRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
