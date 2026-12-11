package com.jotam.aura.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.jotam.aura.MainActivity
import com.jotam.aura.R
import com.jotam.aura.appContainer
import com.jotam.aura.data.SoundMode
import com.jotam.aura.widget.PlayerWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Servicio que mantiene la reproducción viva en segundo plano y publica la sesión
 * multimedia (notificación, pantalla de bloqueo, auriculares, Bluetooth, Android Auto).
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private var mediaSession: MediaLibrarySession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var exoPlayer: ExoPlayer

    /** Procesador karaoke/podcast; solo existe mientras el motor experimental está activo. */
    private var voiceProcessor: VoiceAudioProcessor? = null

    /** Con qué motor se construyó el reproductor actual. */
    private var voiceEngineActive = false

    /** Si el reproductor actual lleva el detector de silencios calibrado. */
    private var silenceSkipActive = false

    /** Errores de reproducción seguidos sin que ninguna pista llegue a sonar. */
    private var consecutiveErrors = 0

    /** Pista ya reintentada una vez: si vuelve a fallar no se reintenta en bucle. */
    private var retriedItemId: String? = null

    /** Autocuración de la salida de audio: soltar los efectos se prueba una sola vez. */
    private var effectsDetachTried = false

    /** true mientras el propio servicio salta una pista rota (no es un salto del usuario). */
    private var internalSkip = false

    private var steadyPlaybackJob: Job? = null
    private var widgetJob: Job? = null

    override fun onCreate() {
        super.onCreate()

        val container = applicationContext.appContainer

        // El reproductor nace con el motor de serie, sin preguntarle nada al disco.
        // Antes se leían aquí los ajustes bloqueando el hilo principal: el sistema
        // está creando el servicio en ese momento y no puede esperar a que el
        // almacenamiento conteste, y de ahí salen los "la app no responde" al
        // arrancar. Si el usuario tiene algún extra encendido, el recolector de
        // ajustes de abajo rehace el motor un instante después, que es el mismo
        // camino que ya se usa al encender el ajuste con la app abierta.
        createPlayerAndSession(useVoiceEngine = false, skipSilence = false)

        // Ajustes vivos: se aplican sin reiniciar el servicio.
        serviceScope.launch {
            container.preferences.settings.collect { settings ->
                // Tanto el motor de voz como el detector de silencios se montan al
                // construir la salida de audio, así que cambiarlos exige un
                // reproductor nuevo; el resto se aplica en caliente.
                val wantsVoiceEngine = settings.soundMode != SoundMode.NORMAL
                if (wantsVoiceEngine != voiceEngineActive || settings.skipSilence != silenceSkipActive) {
                    rebuildPlayer(wantsVoiceEngine, settings.skipSilence)
                }
                voiceProcessor?.mode = settings.soundMode
            }
        }

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(NOTIFICATION_CHANNEL_ID)
                .setChannelName(R.string.notification_channel_name)
                .build()
                .apply { setSmallIcon(R.drawable.ic_notification) },
        )
    }

    private val playerListener: Player.Listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // Un salto hecho por el usuario estrena el presupuesto de reintentos;
                // los saltos automáticos del propio saneo de errores no.
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK && !internalSkip) resetErrorStreak()
                internalSkip = false
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                // Una cola nueva puesta por el usuario también estrena el presupuesto.
                if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) resetErrorStreak()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                // El perdón de la racha de errores exige sonar un rato de verdad:
                // llegar a "listo" un instante no basta. Una pista que fallaba justo
                // al arrancar recuperaba su presupuesto en cada intento y entraba en
                // un bucle infinito de play/pausa que tumbaba la app y el celular.
                steadyPlaybackJob?.cancel()
                if (isPlaying) {
                    steadyPlaybackJob = serviceScope.launch {
                        delay(STEADY_PLAYBACK_MS)
                        resetErrorStreak()
                    }
                }
            }

            /**
             * Ninguna pista puede dejar muerta la sesión, pero la cola ya no se poda:
             *
             * - Si falla la salida de audio (AudioTrack), el fichero no tiene la culpa:
             *   una vez por servicio soltamos los efectos del ecualizador —en algunos
             *   móviles son ellos los que rompen el audio— y reintentamos la misma pista.
             * - Un fallo del fichero (no existe, formato roto, sin descodificador) salta
             *   a la siguiente pista sin sacarla de la cola.
             * - Cualquier otro fallo se reintenta una sola vez y, si repite, se pausa.
             *
             * Tope de errores seguidos: al llegar se pausa en vez de barrer la cola, y la
             * interfaz muestra el código exacto del último error.
             */
            override fun onPlayerError(error: PlaybackException) {
                consecutiveErrors++
                if (consecutiveErrors >= MAX_ERROR_SKIPS) {
                    exoPlayer.pause()
                    return
                }
                val isOutputError = error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED
                val isFileError = error.errorCode in FILE_ERROR_CODES
                val currentId = exoPlayer.currentMediaItem?.mediaId
                when {
                    isOutputError && !effectsDetachTried -> {
                        effectsDetachTried = true
                        applicationContext.appContainer.equalizer.detach()
                        exoPlayer.prepare()
                    }
                    !isFileError && currentId != null && currentId != retriedItemId -> {
                        retriedItemId = currentId
                        exoPlayer.prepare()
                    }
                    isFileError && exoPlayer.hasNextMediaItem() -> {
                        internalSkip = true
                        exoPlayer.seekToNextMediaItem()
                        exoPlayer.prepare()
                    }
                    else -> exoPlayer.pause()
                }
            }

            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(
                        Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_IS_PLAYING_CHANGED,
                        Player.EVENT_TIMELINE_CHANGED,
                    )
                ) {
                    updateWidget(player)
                }
            }
    }

    private val analyticsListener = object : AnalyticsListener {
        override fun onAudioSessionIdChanged(eventTime: AnalyticsListener.EventTime, newSessionId: Int) {
            audioSessionId = newSessionId
            applicationContext.appContainer.equalizer.attach(newSessionId)
        }
    }

    /**
     * Construye reproductor y sesión. Con los dos extras apagados es el motor de
     * serie intacto —el que funciona en cualquier equipo— y ese es el caso normal.
     * Cada extra que se enciende monta su procesador sobre la salida de serie; si
     * alguno fallara en un equipo, apagar el ajuste reconstruye el motor limpio al
     * instante.
     */
    private fun createPlayerAndSession(useVoiceEngine: Boolean, skipSilence: Boolean) {
        voiceEngineActive = useVoiceEngine
        silenceSkipActive = skipSilence
        voiceProcessor = if (useVoiceEngine) VoiceAudioProcessor() else null

        val builder = if (useVoiceEngine || skipSilence) {
            ExoPlayer.Builder(this, tunedRenderersFactory(useVoiceEngine, skipSilence))
        } else {
            // Motor de audio de serie, igual que en las primeras versiones: una cadena
            // de procesadores siempre presente dejaba sin sonido a algunos móviles.
            ExoPlayer.Builder(this)
        }
        exoPlayer = builder
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        exoPlayer.skipSilenceEnabled = skipSilence

        // Ecualizador propio sobre la sesión de audio del reproductor.
        audioSessionId = exoPlayer.audioSessionId
        applicationContext.appContainer.equalizer.attach(exoPlayer.audioSessionId)
        exoPlayer.addAnalyticsListener(analyticsListener)
        exoPlayer.addListener(playerListener)

        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val session = mediaSession
        if (session == null) {
            mediaSession = MediaLibrarySession.Builder(this, exoPlayer, AuraSessionCallback())
                .setSessionActivity(openApp)
                .build()
        } else {
            // Android Auto conserva el mismo token y sus controles conectados.
            session.player = exoPlayer
        }
    }

    /**
     * La salida de audio DE SERIE con dos piezas cambiadas, y solo cuando hacen falta:
     *
     * - El procesador de voz (karaoke/podcast), que va al principio de la cadena.
     * - El detector de silencios calibrado. El de fábrica toma por silencio todo lo
     *   que baje de unos -30 dBFS durante apenas 0,15 s, y con eso se merienda el
     *   final de cualquier canción que se apague poco a poco. El nuestro exige
     *   1,5 s seguidos por debajo de -42 dBFS: los huecos de verdad los sigue
     *   quitando y los fundidos de salida los deja enteros.
     *
     * Lo demás (velocidad, tono) queda con los procesadores de serie.
     */
    private fun tunedRenderersFactory(useVoiceEngine: Boolean, skipSilence: Boolean): RenderersFactory =
        object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                val extras = if (useVoiceEngine) {
                    arrayOf<AudioProcessor>(requireNotNull(voiceProcessor))
                } else {
                    emptyArray()
                }
                val silenceSkipper = if (skipSilence) {
                    SilenceSkippingAudioProcessor(
                        SILENCE_MIN_DURATION_US,
                        SILENCE_PADDING_US,
                        SILENCE_THRESHOLD_LEVEL,
                    )
                } else {
                    SilenceSkippingAudioProcessor()
                }
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessorChain(
                        DefaultAudioSink.DefaultAudioProcessorChain(
                            extras,
                            silenceSkipper,
                            SonicAudioProcessor(),
                        )
                    )
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }

    /**
     * Cambia de motor sin perder nada: guarda cola, posición y estado, recrea
     * el reproductor, mantiene la sesión y sus mandos conectados y
     * restaura todo tal cual estaba.
     */
    private fun rebuildPlayer(useVoiceEngine: Boolean, skipSilence: Boolean) {
        val old = exoPlayer
        val items = List(old.mediaItemCount) { old.getMediaItemAt(it) }
        val startIndex = if (items.isEmpty()) 0 else old.currentMediaItemIndex.coerceIn(0, items.lastIndex)
        val position = old.currentPosition.coerceAtLeast(0L)
        val wasPlaying = old.playWhenReady
        val repeat = old.repeatMode
        val shuffle = old.shuffleModeEnabled
        val playbackParameters = old.playbackParameters
        val volume = old.volume

        steadyPlaybackJob?.cancel()
        widgetJob?.cancel()
        resetErrorStreak()
        effectsDetachTried = false
        internalSkip = false

        old.removeListener(playerListener)
        old.removeAnalyticsListener(analyticsListener)
        old.pause()

        createPlayerAndSession(useVoiceEngine, skipSilence)

        exoPlayer.repeatMode = repeat
        exoPlayer.shuffleModeEnabled = shuffle
        exoPlayer.playbackParameters = playbackParameters
        exoPlayer.volume = volume
        if (items.isNotEmpty()) {
            exoPlayer.setMediaItems(items, startIndex, position)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = wasPlaying
        }
        old.release()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        updateWidget(null)
        serviceScope.cancel()
        audioSessionId = 0
        applicationContext.appContainer.equalizer.detach()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    private fun updateWidget(player: Player?) {
        if (player == null) {
            widgetJob?.cancel()
            PlayerWidget.update(applicationContext, null, false)
            return
        }
        // En ráfagas (bucles de error, saltos rápidos) el widget se pintaba decenas
        // de veces por segundo y ahogaba al sistema: como mucho una actualización
        // cada cuarto de segundo, leyendo el estado real en ese momento.
        if (widgetJob?.isActive == true) return
        widgetJob = serviceScope.launch {
            delay(WIDGET_THROTTLE_MS)
            val item = exoPlayer.currentMediaItem
            val song = item?.let { current ->
                applicationContext.appContainer.library.songsById.value[current.mediaId.toLongOrNull()]
                    ?: current.toFallbackSong()
            }
            PlayerWidget.update(applicationContext, song, exoPlayer.isPlaying)
        }
    }

    private fun resetErrorStreak() {
        consecutiveErrors = 0
        retriedItemId = null
    }

    /**
     * - Restaura el URI de los [MediaItem] que cruzan la frontera del proceso
     *   (Android lo elimina; lo recuperamos desde `requestMetadata`).
     * - Retoma la última cola cuando el sistema pide reanudar sin nada cargado
     *   (botones del carro, Bluetooth o el widget con la app cerrada).
     */
    private inner class AuraSessionCallback : CarMediaLibrary(this@PlaybackService, serviceScope) {

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
            serviceScope.launch {
                try {
                    val container = applicationContext.appContainer
                    val saved = container.preferences.lastSession.first()
                    if (saved == null) {
                        future.setException(IllegalStateException("Sin sesión guardada"))
                        return@launch
                    }
                    container.library.ensureLoaded()
                    // El índice por identificador se arma en segundo plano y la bandera
                    // de "ya escaneado" se enciende antes: mirarla dejaba leer un índice
                    // vacío y se daba por perdida una cola que sí existía. Con tope, que
                    // aquí hay un mando esperando respuesta (el carro, el Bluetooth).
                    val index = withTimeoutOrNull(LIBRARY_WAIT_MS) {
                        container.library.songsById.first { it.isNotEmpty() }
                    }.orEmpty()
                    val songs = saved.songIds.mapNotNull { index[it] }
                    if (songs.isEmpty()) {
                        future.setException(IllegalStateException("La cola guardada ya no existe"))
                        return@launch
                    }
                    // Si alguna canción ya no está en el teléfono, el número guardado
                    // apunta a otra: la que sonaba se busca por su identificador.
                    val playingId = saved.songIds.getOrNull(saved.index)
                    val startIndex = songs.indexOfFirst { it.id == playingId }
                        .takeIf { it >= 0 }
                        ?: saved.index.coerceIn(0, songs.lastIndex)
                    // La cola guardada ya es la lista entera (miles de canciones): al
                    // reproductor solo le llega la ventana y la app reconoce el resto.
                    val (window, windowIndex) = container.playerConnection
                        .windowForResumption(songs, startIndex)
                    future.set(
                        MediaSession.MediaItemsWithStartPosition(
                            window.map { it.toMediaItem() },
                            windowIndex,
                            saved.positionMs.coerceAtLeast(0L),
                        )
                    )
                } catch (error: Exception) {
                    future.setException(error)
                }
            }
            return future
        }
    }

    companion object {
        private const val NOTIFICATION_CHANNEL_ID = "aura_playback"

        /** Silencio mínimo para que valga la pena saltarlo: 1,5 s. */
        private const val SILENCE_MIN_DURATION_US = 1_500_000L

        /** Trocito de silencio que se conserva, para que no suene todo pegado. */
        private const val SILENCE_PADDING_US = 120_000L

        /** Umbral de silencio (~-42 dBFS); el de fábrica son ~-30 dBFS. */
        private const val SILENCE_THRESHOLD_LEVEL: Short = 256

        /** Lo máximo que se espera a que la biblioteca esté indexada para retomar la cola. */
        private const val LIBRARY_WAIT_MS = 15_000L

        private const val MAX_ERROR_SKIPS = 10
        private const val STEADY_PLAYBACK_MS = 3_000L
        private const val WIDGET_THROTTLE_MS = 250L

        /** E/S, contenedor malformado o descodificador: fallos propios de esa pista. */
        private val FILE_ERROR_CODES = 2000..4999

        /**
         * El servicio corre en el mismo proceso que la interfaz, así que exponemos aquí
         * la sesión de audio para poder abrir el ecualizador del sistema sobre ella.
         */
        @Volatile
        var audioSessionId: Int = 0
            private set
    }
}
