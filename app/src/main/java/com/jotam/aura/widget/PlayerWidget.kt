package com.jotam.aura.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.view.KeyEvent
import android.widget.RemoteViews
import androidx.core.net.toUri
import androidx.media3.session.MediaButtonReceiver
import com.jotam.aura.AppContainer
import com.jotam.aura.AuraApp
import com.jotam.aura.MainActivity
import com.jotam.aura.R
import com.jotam.aura.data.ArtworkKey
import com.jotam.aura.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Widget de barra (4x1): carátula pequeña, ficha y los tres mandos de siempre.
 * Además es el que recibe las acciones propias de Aura —favorito y aleatorio—,
 * porque está declarado en el manifiesto aunque el usuario no lo tenga puesto.
 */
class AuraWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        PlayerWidget.refresh(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            PlayerWidget.ACTION_TOGGLE_FAVORITE -> PlayerWidget.toggleFavorite(context)
            // Barajar la biblioteca puede exigir esperar al escaneo: se pide tiempo
            // al sistema para no morir a mitad.
            PlayerWidget.ACTION_SHUFFLE_ALL -> PlayerWidget.shuffleEverything(context, goAsync())
        }
        super.onReceive(context, intent)
    }
}

/** Una casilla: la carátula a pantalla completa con el play encima. */
class AuraMiniWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        PlayerWidget.refresh(context)
    }
}

/** Cuatro por dos: carátula grande, álbum, corazón y todos los mandos. */
class AuraLargeWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        PlayerWidget.refresh(context)
    }
}

/**
 * Pinta los widgets. Los mandos de reproducción envían eventos de botón multimedia a
 * través de [MediaButtonReceiver], así que funcionan aunque la app esté cerrada: el
 * sistema arranca el servicio y este retoma la última cola (igual que los botones del
 * carro). El favorito y el aleatorio sí necesitan la app, y por eso van por su propia
 * emisión hacia [AuraWidgetProvider].
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
object PlayerWidget {

    const val ACTION_TOGGLE_FAVORITE = "com.jotam.aura.widget.TOGGLE_FAVORITE"
    const val ACTION_SHUFFLE_ALL = "com.jotam.aura.widget.SHUFFLE_ALL"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var updateJob: Job? = null

    /** La carátula del tema actual se decodifica una sola vez aunque lleguen varios eventos. */
    private var cachedArt: Pair<ArtworkKey, Bitmap?>? = null

    /** Favoritos vigentes, para pintar el corazón del widget grande. */
    @Volatile
    var favoriteIds: Set<Long> = emptySet()

    /** Cada tipo de widget con el diseño que le toca. */
    private val kinds = listOf(
        AuraWidgetProvider::class.java to R.layout.widget_player,
        AuraMiniWidgetProvider::class.java to R.layout.widget_mini,
        AuraLargeWidgetProvider::class.java to R.layout.widget_large,
    )

    /** Repinta con lo que esté sonando ahora mismo. */
    fun refresh(context: Context) {
        val connection = container(context)?.playerConnection
        update(context, connection?.currentSong?.value, connection?.isPlaying?.value == true)
    }

    fun update(context: Context, song: Song?, isPlaying: Boolean) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext) ?: return
        // Solo se trabaja para los widgets que el usuario tenga realmente puestos.
        val targets = runCatching {
            kinds.mapNotNull { (provider, layout) ->
                val ids = manager.getAppWidgetIds(ComponentName(appContext, provider))
                if (ids == null || ids.isEmpty()) null else ids to layout
            }
        }.getOrNull().orEmpty()
        if (targets.isEmpty()) return

        updateJob?.cancel()
        updateJob = scope.launch {
            // Esto corre suelto, fuera de la pantalla: si algo falla aquí (una carátula
            // que no se deja decodificar, una imagen demasiado grande para el sistema)
            // no hay nadie recogiendo el fallo y la app se cierra entera por un widget.
            // Nada de lo que pasa aquí vale eso, así que va todo protegido.
            val artwork = runCatching { song?.let { artworkFor(appContext, it) } }.getOrNull()
            targets.forEach { (ids, layout) ->
                runCatching {
                    val views = when (layout) {
                        R.layout.widget_mini -> buildMini(appContext, artwork, isPlaying)
                        R.layout.widget_large -> buildLarge(appContext, song, artwork, isPlaying)
                        else -> buildBar(appContext, song, artwork, isPlaying)
                    }
                    manager.updateAppWidget(ids, views)
                }
            }
        }
    }

    // ---------------- Diseños ----------------

    private fun buildBar(context: Context, song: Song?, artwork: Bitmap?, isPlaying: Boolean): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_player)
        views.setTextViewText(R.id.widget_title, titleOf(context, song))
        views.setTextViewText(R.id.widget_artist, artistOf(context, song))
        setPlayIcon(context, views, isPlaying)
        setArtwork(views, artwork)
        views.setOnClickPendingIntent(R.id.widget_prev, mediaButton(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS))
        views.setOnClickPendingIntent(R.id.widget_play, mediaButton(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
        views.setOnClickPendingIntent(R.id.widget_next, mediaButton(context, KeyEvent.KEYCODE_MEDIA_NEXT))
        views.setOnClickPendingIntent(R.id.widget_root, openApp(context))
        return views
    }

    private fun buildMini(context: Context, artwork: Bitmap?, isPlaying: Boolean): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_mini)
        setPlayIcon(context, views, isPlaying)
        setArtwork(views, artwork)
        // El botón manda sobre la carátula: tocar el resto abre Aura.
        views.setOnClickPendingIntent(R.id.widget_play, mediaButton(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
        views.setOnClickPendingIntent(R.id.widget_root, openApp(context))
        return views
    }

    private fun buildLarge(context: Context, song: Song?, artwork: Bitmap?, isPlaying: Boolean): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_large)
        views.setTextViewText(R.id.widget_title, titleOf(context, song))
        views.setTextViewText(R.id.widget_artist, artistOf(context, song))
        views.setTextViewText(R.id.widget_album, song?.album.orEmpty())
        setPlayIcon(context, views, isPlaying)
        setArtwork(views, artwork)

        val isFavorite = song != null && song.id in favoriteIds
        views.setImageViewResource(
            R.id.widget_favorite,
            if (isFavorite) R.drawable.ic_widget_favorite else R.drawable.ic_widget_favorite_border,
        )
        views.setContentDescription(
            R.id.widget_favorite,
            context.getString(if (isFavorite) R.string.remove_from_favorites else R.string.add_to_favorites),
        )

        views.setOnClickPendingIntent(R.id.widget_prev, mediaButton(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS))
        views.setOnClickPendingIntent(R.id.widget_play, mediaButton(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
        views.setOnClickPendingIntent(R.id.widget_next, mediaButton(context, KeyEvent.KEYCODE_MEDIA_NEXT))
        views.setOnClickPendingIntent(R.id.widget_favorite, auraAction(context, ACTION_TOGGLE_FAVORITE, REQUEST_FAVORITE))
        views.setOnClickPendingIntent(R.id.widget_shuffle, auraAction(context, ACTION_SHUFFLE_ALL, REQUEST_SHUFFLE))
        views.setOnClickPendingIntent(R.id.widget_open, openApp(context))
        return views
    }

    private fun titleOf(context: Context, song: Song?): String =
        song?.title?.takeIf { it.isNotBlank() } ?: context.getString(R.string.app_name)

    private fun artistOf(context: Context, song: Song?): String = when {
        song == null -> context.getString(R.string.widget_idle)
        song.artist.isBlank() -> context.getString(R.string.unknown_artist)
        else -> song.artist
    }

    private fun setPlayIcon(context: Context, views: RemoteViews, isPlaying: Boolean) {
        views.setImageViewResource(
            R.id.widget_play,
            if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
        )
        views.setContentDescription(
            R.id.widget_play,
            context.getString(if (isPlaying) R.string.pause else R.string.play),
        )
    }

    private fun setArtwork(views: RemoteViews, artwork: Bitmap?) {
        if (artwork != null) {
            views.setImageViewBitmap(R.id.widget_art, artwork)
        } else {
            views.setImageViewResource(R.id.widget_art, R.mipmap.ic_launcher)
        }
    }

    // ---------------- Acciones propias ----------------

    /** Marca o desmarca como favorita la canción que suena. */
    fun toggleFavorite(context: Context) {
        val container = container(context) ?: return
        val song = container.playerConnection.currentSong.value ?: return
        // El observador de favoritos del contenedor repinta el widget al guardarse.
        container.applicationScope.launch { container.preferences.toggleFavorite(song.id) }
    }

    /**
     * Baraja la biblioteca entera y la pone a sonar. Si la app acaba de arrancar por
     * este mismo toque, hay que esperar al escaneo; pasado el margen se deja estar
     * en vez de quedarse colgado.
     */
    fun shuffleEverything(context: Context, pending: BroadcastReceiver.PendingResult?) {
        val container = container(context)
        if (container == null) {
            pending?.finish()
            return
        }
        container.library.ensureLoaded()
        container.applicationScope.launch {
            try {
                val songs = withTimeoutOrNull(SHUFFLE_WAIT_MS) {
                    container.library.songs.first { it.isNotEmpty() }
                }
                if (songs != null) {
                    runCatching { container.playerConnection.shuffleAll(songs) }
                }
            } finally {
                pending?.finish()
            }
        }
    }

    private fun container(context: Context): AppContainer? =
        (context.applicationContext as? AuraApp)?.container

    // ---------------- Carátula ----------------

    private fun artworkFor(context: Context, song: Song): Bitmap? {
        cachedArt?.let { (key, bitmap) -> if (key == song.artworkKey) return bitmap }
        val bytes = readArtworkBytes(context, song)
        val bitmap = bytes?.let { decodeScaled(it, ART_SIZE_PX) }
        cachedArt = song.artworkKey to bitmap
        return bitmap
    }

    private fun readArtworkBytes(context: Context, song: Song): ByteArray? {
        song.albumArtUri?.let { uri ->
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        if (song.uriString.isBlank()) return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, song.uriString.toUri())
            retriever.embeddedPicture
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodeScaled(bytes: ByteArray, targetPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetPx && bounds.outHeight / (sample * 2) >= targetPx) {
            sample *= 2
        }
        return BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        )
    }

    // ---------------- Intents ----------------

    private fun mediaButton(context: Context, keyCode: Int): PendingIntent {
        val intent = Intent(Intent.ACTION_MEDIA_BUTTON).apply {
            component = ComponentName(context, MediaButtonReceiver::class.java)
            putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        }
        return PendingIntent.getBroadcast(
            context,
            keyCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun auraAction(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(action).apply {
            component = ComponentName(context, AuraWidgetProvider::class.java)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        REQUEST_OPEN_APP,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private const val ART_SIZE_PX = 256
    private const val SHUFFLE_WAIT_MS = 8_000L
    private const val REQUEST_OPEN_APP = 100
    private const val REQUEST_FAVORITE = 101
    private const val REQUEST_SHUFFLE = 102
}
