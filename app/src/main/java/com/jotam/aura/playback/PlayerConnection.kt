package com.jotam.aura.playback

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.jotam.aura.data.MusicLibrary
import com.jotam.aura.data.Song
import com.jotam.aura.data.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Último fallo de reproducción, con su código técnico para poder diagnosticarlo a distancia. */
data class PlaybackAlert(
    val songTitle: String,
    val techInfo: String,
)

/**
 * Puente entre la interfaz y [PlaybackService]. Es un singleton de la aplicación:
 * la conexión sobrevive a las rotaciones y a la navegación entre pantallas.
 */
class PlayerConnection(
    private val context: Context,
    private val library: MusicLibrary,
    private val preferences: UserPreferences,
    private val scope: CoroutineScope,
) {

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private val pendingActions = ArrayDeque<(MediaController) -> Unit>()
    private var lastRegisteredId: String? = null
    private var persistJob: Job? = null
    private var positionSaveJob: Job? = null
    private var topUpJob: Job? = null
    private var restoreJob: Job? = null

    /** Intentos seguidos de conexión fallidos, para reintentar sin quedarse en bucle. */
    private var connectAttempts = 0

    /** Lo usa el temporizador para detener la música al terminar la pista. */
    var onTrackFinished: (() -> Unit)? = null

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _currentSong = MutableStateFlow<Song?>(null)
    val currentSong: StateFlow<Song?> = _currentSong.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _shuffleEnabled = MutableStateFlow(false)
    val shuffleEnabled: StateFlow<Boolean> = _shuffleEnabled.asStateFlow()

    private val _repeatMode = MutableStateFlow(Player.REPEAT_MODE_OFF)
    val repeatMode: StateFlow<Int> = _repeatMode.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _queue = MutableStateFlow<List<Song>>(emptyList())
    val queue: StateFlow<List<Song>> = _queue.asStateFlow()

    private val _queueIndex = MutableStateFlow(0)
    val queueIndex: StateFlow<Int> = _queueIndex.asStateFlow()

    private val _playbackAlert = MutableStateFlow<PlaybackAlert?>(null)
    val playbackAlert: StateFlow<PlaybackAlert?> = _playbackAlert.asStateFlow()

    /** Lo último escuchado, para que el modo aleatorio no lo repita enseguida. */
    private var recentIds: Set<Long> = emptySet()

    /**
     * Selección completa de la que salió la cola actual, en el orden en que el
     * usuario la eligió. Sirve para rebarajar sin perder el contexto.
     */
    private var sourceSongs: List<Song> = emptyList()

    /**
     * La cola completa y la ventana de ella que tiene el reproductor. Con miles de
     * canciones, mandarlas todas de golpe obligaba a media3 a empaquetar la cola
     * entera en cada cambio y la app se quedaba clavada al pulsar aleatorio; por eso
     * el reproductor solo recibe un tramo, pero la pantalla, el guardado y «repetir
     * todo» trabajan con la lista entera. Ver [PlayQueue].
     */
    private val playQueue = PlayQueue<Song> { it.id.toString() }

    /**
     * Cola guardada que el servicio acaba de retomar por su cuenta (Bluetooth, el
     * coche o el widget con la app cerrada). Al reproductor solo le llega la ventana;
     * con esto se reconoce y se recupera la lista entera.
     */
    private var resumedSongs: List<Song> = emptyList()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            // Comprobar la cola es O(ventana): solo se hace cuando realmente ha cambiado.
            val queueChanged = events.contains(Player.EVENT_TIMELINE_CHANGED)
            syncState(rebuildQueue = queueChanged)

            if (events.containsAny(
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_REPEAT_MODE_CHANGED,
                )
            ) {
                scheduleTopUp()
            }

            // Cuenta la escucha solo cuando la pista llega a sonar de verdad: los saltos
            // en cadena por ficheros rotos no deben inflar historial ni estadísticas.
            if (events.containsAny(
                    Player.EVENT_PLAYBACK_STATE_CHANGED,
                    Player.EVENT_PLAY_WHEN_READY_CHANGED,
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                )
            ) {
                registerPlayback(player.currentMediaItem)
            }

            if (queueChanged || events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                persistSession()
            } else if (events.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED) && !player.playWhenReady) {
                // Al pausar, guarda el punto exacto para poder retomarlo al reabrir la
                // app. Con debounce: un bucle de errores dispara ráfagas de pausas y no
                // tiene sentido escribir en disco por cada una.
                positionSaveJob?.cancel()
                positionSaveJob = scope.launch {
                    delay(400)
                    preferences.saveLastPosition(_positionMs.value)
                }
            }

            // En cuanto algo suena de verdad, el aviso de fallo deja de tener sentido.
            if (player.isPlaying) _playbackAlert.value = null
        }

        override fun onPlayerError(error: PlaybackException) {
            val title = controller?.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty()
            val code = "${error.errorCode} · ${error.errorCodeName.removePrefix("ERROR_CODE_")}"
            val cause = error.cause?.message ?: error.message
            _playbackAlert.value = PlaybackAlert(
                songTitle = title,
                techInfo = if (cause.isNullOrBlank()) code else "$code · ${cause.take(160)}",
            )
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) onTrackFinished?.invoke()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) onTrackFinished?.invoke()
        }
    }

    init {
        connect()
        restoreLastSession()
        scope.launch { preferences.recentlyPlayed.collect { recentIds = it.toSet() } }
        scope.launch {
            var ticksSinceSave = 0
            while (true) {
                val active = controller
                if (active != null && active.isPlaying) {
                    _positionMs.value = active.currentPosition.coerceAtLeast(0L)
                    if (++ticksSinceSave >= POSITION_SAVE_TICKS) {
                        ticksSinceSave = 0
                        val position = _positionMs.value
                        scope.launch { preferences.saveLastPosition(position) }
                    }
                    delay(POSITION_POLL_MS)
                } else {
                    // Sin reproducción no hay progreso que pintar: sondeo más relajado.
                    delay(IDLE_POLL_MS)
                }
            }
        }
    }

    private fun connect() {
        if (controllerFuture != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token)
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    // La sesión murió (el motor se reconstruyó al cambiar karaoke, o
                    // Android mató el servicio): reconectamos solos para que los mandos
                    // y el estado de la interfaz sigan vivos sin que se note.
                    if (controller !== this@PlayerConnection.controller) return
                    scope.launch {
                        delay(RECONNECT_DELAY_MS)
                        if (controller === this@PlayerConnection.controller) reconnect()
                    }
                }
            })
            .buildAsync()
        controllerFuture = future
        future.addListener(
            {
                val mediaController = runCatching { future.get() }.getOrNull()
                if (mediaController == null) {
                    // El servicio no arrancó, o rehízo su sesión justo mientras nos
                    // conectábamos. Se suelta el intento y se vuelve a probar solo:
                    // antes la interfaz se quedaba sin mandos, en silencio, hasta que
                    // el usuario tocaba algo. Con tope, para no reintentar sin fin.
                    controllerFuture = null
                    if (connectAttempts < MAX_CONNECT_ATTEMPTS) {
                        connectAttempts++
                        val wait = RECONNECT_DELAY_MS * connectAttempts
                        scope.launch {
                            delay(wait)
                            if (controller == null) connect()
                        }
                    }
                    return@addListener
                }
                connectAttempts = 0
                controller = mediaController
                mediaController.addListener(listener)
                _isConnected.value = true
                syncState()
                registerPlayback(mediaController.currentMediaItem)
                while (pendingActions.isNotEmpty()) {
                    pendingActions.removeFirst()(mediaController)
                }
                // Servicio recién levantado y sin nada cargado: se retoma lo último.
                if (mediaController.mediaItemCount == 0) restoreLastSession()
            },
            MoreExecutors.directExecutor(),
        )
    }

    /**
     * Si el sistema mata el servicio, el controlador queda desconectado y todos los
     * mandos dejan de funcionar en silencio. Lo detectamos y volvemos a conectar.
     */
    private fun reconnect() {
        controller?.let { stale -> runCatching { stale.release() } }
        controller = null
        controllerFuture = null
        _isConnected.value = false
        // Motivo nuevo, presupuesto nuevo de reintentos.
        connectAttempts = 0
        connect()
    }

    /**
     * Deja preparada (en pausa) la última cola que sonó, con su canción y posición
     * exactas, como hacen los grandes reproductores.
     *
     * Se intenta al arrancar y también cada vez que se recupera la conexión con un
     * servicio vacío. Esto último importa: al salir de la app en pausa el servicio se
     * detiene solo, la app lo vuelve a levantar limpio y, como la restauración solo
     * corría una vez al crear el proceso, al volver a entrar no había ni canción ni
     * barra abajo hasta que el usuario ponía música otra vez a mano.
     */
    private fun restoreLastSession() {
        if (restoreJob?.isActive == true) return
        restoreJob = scope.launch {
            val saved = preferences.lastSession.first() ?: return@launch
            // El índice de la biblioteca por identificador se calcula en segundo plano,
            // y `hasScanned` se enciende antes de que esté listo. Esperando a esa
            // bandera se leía un índice todavía vacío: no se encontraba ni una sola
            // canción de la cola guardada, se abandonaba aquí en silencio y no se
            // volvía a intentar, así que al reabrir la app no había reproductor abajo.
            // Con miles de canciones ese hueco es de casi siempre. Ahora se espera al
            // índice de verdad, que es lo que hace falta para traducir la cola.
            val index = library.songsById.first { it.isNotEmpty() }
            val songs = saved.songIds.mapNotNull { index[it] }
            if (songs.isEmpty()) return@launch
            _isConnected.first { it }
            val active = controller ?: return@launch
            // Si el servicio seguía vivo o el usuario ya puso música, no tocamos nada.
            if (active.mediaItemCount > 0) return@launch
            // Si alguna canción de la cola ya no está en el teléfono, el número
            // guardado señala a otra: se busca la que sonaba por su identificador.
            val playingId = saved.songIds.getOrNull(saved.index)
            val startIndex = songs.indexOfFirst { it.id == playingId }
                .takeIf { it >= 0 }
                ?: saved.index.coerceIn(0, songs.lastIndex)
            // Igual que al reproducir: vuelve la cola entera, al reproductor solo la ventana.
            sourceSongs = songs
            val position = saved.positionMs.coerceAtLeast(0L)
            playQueue.start(songs, startIndex, position, ControllerTarget(active))
            publishQueue(active)
            active.prepare()
            active.playWhenReady = false
            // Poner la cola dispara el guardado de sesión, y ese guardado escribe el
            // minuto que haya aquí. Se adelanta al reproductor para que no se guarde
            // un cero mientras el servicio todavía está atendiendo el salto: sería
            // perder justo el minuto que acabamos de recuperar.
            _positionMs.value = position
        }
    }

    /**
     * Guarda ahora mismo por dónde va la reproducción, sin esperar al guardado
     * periódico. Se llama al mandar la app al fondo: entre guardado y guardado pasan
     * diez segundos y el sistema puede cerrar el proceso en cualquier momento, así
     * que sin esto el minuto que se retoma al volver se quedaba corto.
     */
    fun saveStateNow() {
        val active = controller?.takeIf { it.isConnected } ?: return
        if (active.mediaItemCount == 0) return
        val position = active.currentPosition.coerceAtLeast(0L)
        _positionMs.value = position
        val (ids, index) = sessionSnapshot() ?: return
        // Este guardado es el bueno: los que estaban en cola llevan datos más viejos.
        persistJob?.cancel()
        positionSaveJob?.cancel()
        scope.launch { preferences.saveLastSession(ids, index, position) }
    }

    /**
     * Guardar la sesión escribe la cola entera en disco; al saltar canciones rápido
     * (o al sanearse una cola con ficheros rotos) se agrupan los cambios en una sola
     * escritura en vez de una por salto.
     */
    private fun persistSession() {
        persistJob?.cancel()
        persistJob = scope.launch {
            delay(PERSIST_DEBOUNCE_MS)
            val (ids, index) = sessionSnapshot() ?: return@launch
            preferences.saveLastSession(ids, index, _positionMs.value)
        }
    }

    /**
     * La cola entera para guardarla, no solo lo que tiene el reproductor: antes se
     * guardaba la ventana y al reabrir la app «Reproducir todo» se quedaba en un
     * paquete de ~190 canciones. Las pistas sin identificador (llegadas de fuera) no
     * se pueden retomar y se saltan sin descolocar el índice.
     */
    private fun sessionSnapshot(): Pair<List<Long>, Int>? {
        val songs = playQueue.items
        if (songs.isEmpty()) return null
        val current = _queueIndex.value.coerceIn(0, songs.lastIndex)
        val ids = ArrayList<Long>(songs.size)
        var index = 0
        songs.forEachIndexed { position, song ->
            if (song.id > 0) {
                if (position < current) index++
                ids += song.id
            }
        }
        if (ids.isEmpty()) return null
        return ids to index.coerceAtMost(ids.lastIndex)
    }

    private fun withController(block: (MediaController) -> Unit) {
        val active = controller
        when {
            active != null && active.isConnected -> block(active)
            // Se perdió la conexión con el servicio: la recuperamos y la orden espera.
            active != null -> {
                pendingActions.addLast(block)
                reconnect()
            }
            else -> {
                // Una orden del usuario siempre merece un intento limpio.
                connectAttempts = 0
                pendingActions.addLast(block)
                connect()
            }
        }
    }

    /**
     * La cola del reproductor ya viene en el orden en que va a sonar (el barajado lo
     * hacemos nosotros al encolar). Antes se intentaba deducir el orden del
     * ShuffleOrder de ExoPlayer, pero ese orden vive en el servicio y el timeline que
     * recibe la interfaz no lo conoce: la pantalla de cola enseñaba una lista que no era.
     *
     * La pantalla enseña la cola entera de [playQueue], no el tramo del reproductor.
     * Si el reproductor cambió por su cuenta (Android Auto, el asistente, la
     * reanudación desde Bluetooth), la cola se reconoce o se adopta tal cual.
     */
    private fun syncState(rebuildQueue: Boolean = true) {
        val active = controller ?: return
        _isPlaying.value = active.isPlaying
        _repeatMode.value = active.repeatMode
        _playbackSpeed.value = active.playbackParameters.speed
        _durationMs.value = active.duration.takeIf { it != C.TIME_UNSET }?.coerceAtLeast(0L) ?: 0L
        _positionMs.value = active.currentPosition.coerceAtLeast(0L)

        val index = library.songsById.value
        if (rebuildQueue) {
            val target = ControllerTarget(active)
            if (!playQueue.matches(target)) {
                val before = playQueue.items
                playQueue.adopt(target, listOf(before, resumedSongs)) {
                    List(active.mediaItemCount) { position ->
                        val item = active.getMediaItemAt(position)
                        index[item.mediaId.toLongOrNull() ?: -1L] ?: item.toFallbackSong()
                    }
                }
                // Cola que no es la que había: es la nueva selección para el aleatorio.
                if (playQueue.items !== before) sourceSongs = playQueue.items
                resumedSongs = emptyList()
            }
            _queue.value = playQueue.items
        }
        _queueIndex.value = playQueue.logicalIndex(active.currentMediaItemIndex)
        _currentSong.value = active.currentMediaItem?.let { item ->
            index[item.mediaId.toLongOrNull() ?: -1L] ?: item.toFallbackSong()
        }
    }

    /**
     * El reproductor visto como ventana de [playQueue]. Si alguien de fuera le cambió
     * la cola y todavía no llegó el aviso, se adopta antes de tocar nada: las órdenes
     * siempre trabajan sobre una ventana alineada con la cola.
     */
    private fun alignedTarget(player: MediaController): ControllerTarget {
        val target = ControllerTarget(player)
        if (!playQueue.matches(target)) syncState(rebuildQueue = true)
        return target
    }

    /** La cola cambió desde aquí: se enseña y se guarda sin esperar al reproductor. */
    private fun publishQueue(player: Player) {
        _queue.value = playQueue.items
        _queueIndex.value = playQueue.logicalIndex(player.currentMediaItemIndex)
        persistSession()
    }

    /**
     * Mantiene la ventana de la cola: mete la siguiente tanda cuando quedan pocas
     * canciones por delante, suelta las que ya quedaron muy atrás y, con «repetir
     * todo», sigue por el principio de la lista entera. Va con retardo y fuera del
     * aviso del reproductor para no tocar la cola desde dentro de su propio callback.
     */
    private fun scheduleTopUp() {
        if (topUpJob?.isActive == true) return
        topUpJob = scope.launch {
            delay(TOP_UP_DELAY_MS)
            val player = controller?.takeIf { it.isConnected } ?: return@launch
            playQueue.maintain(alignedTarget(player), repeatAll = player.repeatMode == Player.REPEAT_MODE_ALL)
        }
    }

    private fun registerPlayback(item: MediaItem?) {
        val active = controller ?: return
        // Solo cuenta como escucha si la pista está lista y sonando: ni al restaurar la
        // sesión en pausa ni cuando una pista rota salta a la siguiente sin llegar a oírse.
        if (!active.playWhenReady || active.playbackState != Player.STATE_READY) return
        val mediaId = item?.mediaId ?: return
        if (mediaId == lastRegisteredId) return
        lastRegisteredId = mediaId
        val songId = mediaId.toLongOrNull() ?: return
        scope.launch { preferences.registerPlayback(songId) }
    }

    fun dismissPlaybackAlert() {
        _playbackAlert.value = null
    }

    // ---------------- Comandos ----------------

    fun playSongs(songs: List<Song>, startIndex: Int = 0, shuffle: Boolean = false) {
        if (songs.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, songs.lastIndex)
        sourceSongs = songs
        _shuffleEnabled.value = shuffle
        if (shuffle) {
            startQueue(shuffledOrder(songs, safeIndex), cursor = 0)
        } else {
            // La lista entera, también lo que hay antes de la canción elegida: antes se
            // descartaba y con «repetir todo» nunca volvía a sonar.
            startQueue(songs, cursor = safeIndex)
        }
    }

    fun shuffleAll(songs: List<Song>) {
        if (songs.isEmpty()) return
        // Empezar por una que no se acabe de oír: con miles de canciones, arrancar
        // al azar puro hacía que cada sesión repitiera las de la sesión anterior.
        val fresh = songs.indices.filter { songs[it].id !in recentIds }
        val start = fresh.ifEmpty { songs.indices.toList() }.random()
        playSongs(songs, startIndex = start, shuffle = true)
    }

    /**
     * Orden aleatorio propio: la canción que arranca va primero y el resto se baraja
     * entero (una permutación, nunca al azar con repetición), relegando al final lo
     * escuchado hace poco. El barajado interno de ExoPlayer no sabe nada del
     * historial, así que en bibliotecas grandes las mismas canciones reaparecían
     * sesión tras sesión.
     */
    private fun shuffledOrder(songs: List<Song>, startIndex: Int): List<Song> {
        val rest = ArrayList<Song>(songs.size)
        songs.forEachIndexed { index, song -> if (index != startIndex) rest += song }
        rest.shuffle()
        // sortedBy es estable: dentro de cada grupo se respeta el azar ya repartido.
        return listOf(songs[startIndex]) + rest.sortedBy { if (it.id in recentIds) 1 else 0 }
    }

    /**
     * Arranca la cola entera en [cursor]. El reproductor nunca ve más de un par de
     * cientos de canciones a la vez: el resto va entrando por tandas. La cola y el
     * reproductor se cambian juntos dentro de la orden, para que una orden que espera
     * a la conexión no deje la cola por delante del reproductor.
     */
    private fun startQueue(order: List<Song>, cursor: Int) {
        withController { player ->
            // El orden ya es el definitivo: el barajado de ExoPlayer estorba.
            player.shuffleModeEnabled = false
            resumedSongs = emptyList()
            playQueue.start(order, cursor, 0L, ControllerTarget(player))
            player.prepare()
            player.play()
            publishQueue(player)
        }
    }

    /** Si el reproductor quedó parado del todo, lo deja listo para sonar otra vez. */
    private fun prepareIfIdle(player: Player) {
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
    }

    fun togglePlayPause() = withController { player ->
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }

    /** La voz usa la misma resolución de canciones que Android Auto. */
    fun playSearch(query: String) = withController { player ->
        if (query.isNotBlank()) {
            player.setMediaItem(MediaItem.Builder()
                .setRequestMetadata(MediaItem.RequestMetadata.Builder().setSearchQuery(query).build())
                .build())
        }
        player.prepare()
        player.play()
    }

    fun pause() = withController { it.pause() }

    fun next() = withController { player ->
        val target = alignedTarget(player)
        // Si el cursor llegó al final de la ventana, la tanda siguiente entra ahora
        // mismo en vez de aguardar al relleno periódico: pulsar "siguiente" justo ahí
        // saltaba al principio de la ventana, decenas de canciones hacia atrás.
        if (player.currentMediaItemIndex >= player.mediaItemCount - 1) {
            playQueue.maintain(target, repeatAll = player.repeatMode == Player.REPEAT_MODE_ALL, force = true)
        }
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
        } else {
            // Final de la cola entera: vuelve a la primera de la lista, no de la ventana.
            // Si hubo que cargar otra ventana, ya queda colocada en ella.
            playQueue.moveTo(0, target)?.let { player.seekTo(it, 0L) }
            prepareIfIdle(player)
        }
    }

    fun previous() = withController { player ->
        if (player.currentPosition > RESTART_THRESHOLD_MS) {
            player.seekTo(0L)
            return@withController
        }
        val target = alignedTarget(player)
        // En la primera canción cargada, la anterior de la cola entra antes en el
        // reproductor (la ventana suelta lo que quedó muy atrás).
        if (player.currentMediaItemIndex == 0 && !playQueue.loadBehind(target)) {
            // Primera de la cola entera: con «repetir todo» se pasa a la última de la
            // lista, no a la última de la ventana.
            if (player.repeatMode == Player.REPEAT_MODE_ALL && playQueue.size > player.mediaItemCount) {
                playQueue.moveTo(playQueue.size - 1, target)?.let { player.seekTo(it, 0L) }
                prepareIfIdle(player)
                return@withController
            }
        }
        if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem() else player.seekTo(0L)
    }

    fun seekTo(positionMs: Long) = withController { player ->
        player.seekTo(positionMs.coerceAtLeast(0L))
        _positionMs.value = positionMs
    }

    /**
     * Adelanta (positivo) o retrocede (negativo) desde donde va la canción. El punto
     * de partida se le pregunta al reproductor y no al contador de la pantalla, que
     * solo se refresca dos veces por segundo: si no, dos toques seguidos y rápidos
     * saltaban los dos desde el mismo sitio y el segundo no servía de nada.
     */
    fun seekBy(deltaMs: Long) = withController { player ->
        // Mientras no se sabe cuánto dura (todavía preparando) solo se limita por abajo.
        val end = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = (player.currentPosition + deltaMs).coerceIn(0L, end)
        player.seekTo(target)
        _positionMs.value = target
    }

    /**
     * Encender el aleatorio deja detrás lo ya cargado (para poder volver) y baraja
     * por delante toda la selección; apagarlo devuelve la lista de la que salió la
     * cola, entera y en su orden, colocada en la canción que suena. En ambos casos la
     * canción en curso no se corta.
     */
    fun toggleShuffle(): Boolean {
        val enable = !_shuffleEnabled.value
        _shuffleEnabled.value = enable
        val current = _currentSong.value ?: return enable
        withController { player ->
            val target = alignedTarget(player)
            if (player.mediaItemCount == 0) return@withController
            val source = sourceSongs.ifEmpty { playQueue.items }
            val position = source.indexOfFirst { it.id == current.id }
            if (enable) {
                val behind = List(player.currentMediaItemIndex) { playQueue.items[playQueue.logicalIndex(it)] }
                val ahead = if (position >= 0) {
                    shuffledOrder(source, position).drop(1)
                } else {
                    shuffledOrder(listOf(current) + source, 0).drop(1)
                }
                playQueue.rebase(behind + current + ahead, behind.size, target)
            } else {
                if (position < 0) return@withController
                playQueue.rebase(source, position, target)
            }
            publishQueue(player)
        }
        return enable
    }

    /**
     * Devuelve el modo que queda puesto para poder anunciarlo en pantalla. El estado
     * se adelanta al reproductor: si el servicio está reconectando la orden espera,
     * pero el botón y el aviso responden al instante.
     */
    fun cycleRepeatMode(): Int {
        val next = when (_repeatMode.value) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        _repeatMode.value = next
        withController { it.repeatMode = next }
        return next
    }

    fun setSpeed(speed: Float) = withController { it.setPlaybackSpeed(speed) }

    fun playNext(songs: List<Song>) {
        if (songs.isEmpty()) return
        withController { player ->
            val target = alignedTarget(player)
            if (player.mediaItemCount == 0) {
                playSongs(songs)
            } else {
                playQueue.insertNext(songs, target)
                publishQueue(player)
            }
        }
    }

    /** Al final de la cola entera, no de la ventana que tiene el reproductor. */
    fun addToQueue(songs: List<Song>) {
        if (songs.isEmpty()) return
        withController { player ->
            val target = alignedTarget(player)
            if (player.mediaItemCount == 0) {
                playSongs(songs)
            } else {
                playQueue.append(songs, target)
                publishQueue(player)
            }
        }
    }

    /** [displayIndex] es la posición en la cola entera que se ve en pantalla. */
    fun playQueueItem(displayIndex: Int) = withController { player ->
        val target = alignedTarget(player)
        if (displayIndex !in 0 until playQueue.size) return@withController
        // Fuera de la ventana se carga la que rodea a esa canción.
        playQueue.moveTo(displayIndex, target)?.let { player.seekTo(it, 0L) }
        prepareIfIdle(player)
        player.play()
    }

    fun removeFromQueue(displayIndex: Int) = withController { player ->
        val target = alignedTarget(player)
        if (displayIndex !in 0 until playQueue.size) return@withController
        if (playQueue.removeAt(displayIndex, target)) player.prepare()
        if (playQueue.size == 0) clearQueue() else publishQueue(player)
    }

    /**
     * Saca de la cola todas las apariciones de una canción que ya no existe (se borró
     * del teléfono). Si era la que sonaba, el reproductor pasa sola a la siguiente.
     * También sale de la selección de origen, para que ni el aleatorio ni la
     * reanudación la devuelvan.
     */
    fun removeSong(songId: Long) {
        sourceSongs = sourceSongs.filterNot { it.id == songId }
        resumedSongs = resumedSongs.filterNot { it.id == songId }
        val mediaId = songId.toString()
        withController { player ->
            if (playQueue.removeKey(mediaId, alignedTarget(player))) player.prepare()
            if (playQueue.size == 0 || player.mediaItemCount == 0) clearQueue() else publishQueue(player)
        }
    }

    /**
     * Lo que el servicio entrega cuando el sistema pide reanudar sin nada cargado
     * (botones del coche, Bluetooth, el widget con la app cerrada): la ventana de la
     * última cola alrededor de la canción en que se quedó. La lista entera queda
     * apuntada para reconocerla en cuanto el reproductor reciba esa ventana.
     */
    fun windowForResumption(songs: List<Song>, startIndex: Int): Pair<List<Song>, Int> {
        if (songs.isEmpty()) return songs to 0
        val start = startIndex.coerceIn(0, songs.lastIndex)
        resumedSongs = songs
        val range = PlayQueue.initialWindow(songs.size, start)
        return songs.subList(range.first, range.last + 1) to start - range.first
    }

    fun clearQueue() = withController { player ->
        player.stop()
        player.clearMediaItems()
        lastRegisteredId = null
        sourceSongs = emptyList()
        resumedSongs = emptyList()
        playQueue.clear()
        _queue.value = emptyList()
        _queueIndex.value = 0
        // Ni un guardado ni una restauración a medias pueden resucitar la cola que se
        // acaba de vaciar.
        persistJob?.cancel()
        topUpJob?.cancel()
        restoreJob?.cancel()
        scope.launch { preferences.clearLastSession() }
    }
}

private const val POSITION_POLL_MS = 500L
private const val IDLE_POLL_MS = 1_000L
private const val POSITION_SAVE_TICKS = 20
private const val RESTART_THRESHOLD_MS = 3_000L
private const val PERSIST_DEBOUNCE_MS = 1_200L
private const val RECONNECT_DELAY_MS = 300L

/** Reintentos automáticos de conexión antes de esperar a que el usuario toque algo. */
private const val MAX_CONNECT_ATTEMPTS = 5

/** Los tamaños de la ventana y de las tandas viven en [PlayQueue]. */
private const val TOP_UP_DELAY_MS = 300L

/** El MediaController como reproductor de [PlayQueue]. */
private class ControllerTarget(private val player: Player) : QueueTarget<Song> {
    override val count: Int get() = player.mediaItemCount
    override val cursor: Int get() = player.currentMediaItemIndex
    override fun keyAt(index: Int): String = player.getMediaItemAt(index).mediaId
    override fun insert(index: Int, items: List<Song>) =
        player.addMediaItems(index, items.map { it.toMediaItem() })
    override fun remove(fromIndex: Int, toIndex: Int) = player.removeMediaItems(fromIndex, toIndex)
    override fun replace(items: List<Song>, cursor: Int, positionMs: Long) =
        player.setMediaItems(items.map { it.toMediaItem() }, cursor, positionMs)
}
