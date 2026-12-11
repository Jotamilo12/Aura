package com.jotam.aura

import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.jotam.aura.data.CoverArtRepository
import com.jotam.aura.data.MediaStoreRepository
import com.jotam.aura.data.MusicLibrary
import com.jotam.aura.data.UserPreferences
import com.jotam.aura.lyrics.LyricsRepository
import com.jotam.aura.playback.EqualizerController
import com.jotam.aura.playback.PlayerConnection
import com.jotam.aura.playback.SleepTimer
import com.jotam.aura.util.ArtworkFetcher
import com.jotam.aura.util.ArtworkKeyer
import com.jotam.aura.widget.PlayerWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AuraApp : Application(), ImageLoaderFactory {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components {
            add(ArtworkKeyer())
            add(ArtworkFetcher.Factory(this@AuraApp))
        }
        .crossfade(220)
        .memoryCache {
            MemoryCache.Builder(this@AuraApp).maxSizePercent(0.25).build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("artwork"))
                .maxSizeBytes(96L * 1024 * 1024)
                .build()
        }
        .build()
}

/** Inyección de dependencias manual: suficiente para una app de este tamaño. */
class AppContainer(application: Application) {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val preferences = UserPreferences(application)

    private val repository = MediaStoreRepository(application)

    val library = MusicLibrary(repository, preferences, applicationScope)

    val lyricsRepository = LyricsRepository(application)

    val coverArt = CoverArtRepository(application)

    val equalizer = EqualizerController(preferences, applicationScope)

    val playerConnection = PlayerConnection(application, library, preferences, applicationScope)

    val sleepTimer = SleepTimer(applicationScope) { playerConnection.pause() }

    init {
        // "Parar al terminar la canción" necesita que el reproductor avise del cambio de pista.
        playerConnection.onTrackFinished = { sleepTimer.onTrackChanged() }

        // El widget grande pinta el corazón de la canción actual: necesita la lista
        // de favoritos y repintarse en cuanto cambia.
        applicationScope.launch {
            preferences.favorites.collect { ids ->
                PlayerWidget.favoriteIds = ids
                PlayerWidget.update(
                    context = application,
                    song = playerConnection.currentSong.value,
                    isPlaying = playerConnection.isPlaying.value,
                )
            }
        }
    }
}

val Context.appContainer: AppContainer
    get() = (applicationContext as AuraApp).container
