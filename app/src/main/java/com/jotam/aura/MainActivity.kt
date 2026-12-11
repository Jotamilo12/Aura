package com.jotam.aura

import android.os.Bundle
import android.app.SearchManager
import android.content.Intent
import android.provider.MediaStore
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jotam.aura.data.AppLanguage
import com.jotam.aura.ui.AuraRoot
import com.jotam.aura.ui.LibraryViewModel
import com.jotam.aura.ui.theme.AuraTheme

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleMediaSearch(intent)

        setContent {
            val library: LibraryViewModel = viewModel(factory = LibraryViewModel.Factory)
            val settings by library.settings.collectAsStateWithLifecycle()

            LaunchedEffect(settings.language) { applyLanguage(settings.language) }

            AuraTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor,
                accentColor = settings.accentColor,
            ) {
                Surface(
                    modifier = Modifier,
                    color = MaterialTheme.colorScheme.background,
                ) {
                    AuraRoot(library = library)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleMediaSearch(intent)
    }

    private fun handleMediaSearch(intent: Intent?) {
        if (intent?.action == MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) {
            appContainer.playerConnection.playSearch(intent.getStringExtra(SearchManager.QUERY).orEmpty())
        }
    }

    /**
     * Al salir de la app se apunta el minuto exacto. El guardado automático va cada
     * diez segundos y el sistema puede cerrar el proceso sin avisar: este es el
     * momento seguro para dejar escrito por dónde iba la canción, que es lo que se
     * retoma la próxima vez que se abre.
     */
    override fun onStop() {
        super.onStop()
        appContainer.playerConnection.saveStateNow()
    }

    /** Cambia el idioma de la app sin tocar el del sistema (Android 13+ lo muestra en Ajustes). */
    private fun applyLanguage(language: AppLanguage) {
        val desired = language.tag
            ?.let { LocaleListCompat.forLanguageTags(it) }
            ?: LocaleListCompat.getEmptyLocaleList()
        if (AppCompatDelegate.getApplicationLocales() != desired) {
            AppCompatDelegate.setApplicationLocales(desired)
        }
    }
}
