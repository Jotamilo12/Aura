package com.jotam.aura.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.jotam.aura.R
import com.jotam.aura.appContainer
import com.jotam.aura.data.Song
import com.jotam.aura.playback.PlayerConnection
import com.jotam.aura.ui.LibraryViewModel
import com.jotam.aura.ui.components.Artwork
import com.jotam.aura.ui.components.EmptyState
import com.jotam.aura.ui.components.LyricsPanel
import com.jotam.aura.ui.components.LyricsUiState
import com.jotam.aura.ui.components.MinimalSlider
import com.jotam.aura.ui.components.PlaybackSpeedSheet
import com.jotam.aura.ui.components.SheetItem
import com.jotam.aura.ui.components.SheetTitle
import com.jotam.aura.ui.components.SleepTimerSheet
import com.jotam.aura.ui.components.UseAsSoundSheet
import com.jotam.aura.ui.components.artistLabel
import com.jotam.aura.ui.components.rememberArtworkAccent
import com.jotam.aura.util.RingtoneSetter
import com.jotam.aura.util.formatDuration
import com.jotam.aura.util.formatSpeed
import com.jotam.aura.util.formatTimer
import kotlin.math.absoluteValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Lo que salta el doble toque sobre la carátula. */
private const val SEEK_STEP_MS = 5_000L

@Composable
fun NowPlayingScreen(
    library: LibraryViewModel,
    player: PlayerConnection,
    onBack: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (Long) -> Unit,
    onAddToPlaylist: (Long) -> Unit,
    onShowInfo: (Song) -> Unit,
    onOpenEqualizer: () -> Unit,
    onDeleteSong: (Song) -> Unit,
) {
    val context = LocalContext.current
    val sleepTimer = remember { context.appContainer.sleepTimer }
    val lyricsRepository = remember { context.appContainer.lyricsRepository }
    val scope = rememberCoroutineScope()

    val currentSong by player.currentSong.collectAsStateWithLifecycle()
    val isPlaying by player.isPlaying.collectAsStateWithLifecycle()
    val positionMs by player.positionMs.collectAsStateWithLifecycle()
    val durationMs by player.durationMs.collectAsStateWithLifecycle()
    val shuffleEnabled by player.shuffleEnabled.collectAsStateWithLifecycle()
    val repeatMode by player.repeatMode.collectAsStateWithLifecycle()
    val speed by player.playbackSpeed.collectAsStateWithLifecycle()
    val queue by player.queue.collectAsStateWithLifecycle()
    val queueIndex by player.queueIndex.collectAsStateWithLifecycle()
    val favorites by library.favoriteIds.collectAsStateWithLifecycle()
    val settings by library.settings.collectAsStateWithLifecycle()
    val timerRemaining by sleepTimer.remainingMs.collectAsStateWithLifecycle()
    val stopAtTrackEnd by sleepTimer.stopAtTrackEnd.collectAsStateWithLifecycle()

    val song = currentSong
    if (song == null) {
        Box(Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = Alignment.Center) {
            EmptyState(
                icon = Icons.Rounded.QueueMusic,
                title = stringResource(R.string.empty_queue),
                actionLabel = stringResource(R.string.back),
                onAction = onBack,
            )
        }
        return
    }

    val accent = rememberArtworkAccent(song.artworkKey)
    val background = MaterialTheme.colorScheme.background

    // La cabecera va encima de la parte más fuerte del color de la carátula, y ese
    // color lo pone la portada: con una clara (amarillos, beige) el texto del tema
    // oscuro desaparecía, y con una oscura pasaba lo mismo en el tema claro. Aquí el
    // texto elige blanco o negro según lo que tenga debajo, así que se lee siempre.
    val onAccent = if (accent.luminance() > 0.5f) Color.Black else Color.White

    var showMore by remember { mutableStateOf(false) }
    var showTimer by remember { mutableStateOf(false) }
    var showSpeed by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var showUseAsSound by remember { mutableStateOf(false) }
    var lyricsState by remember { mutableStateOf<LyricsUiState>(LyricsUiState.Loading) }
    var lyricsAttempt by remember { mutableIntStateOf(0) }

    // Una sola vía: si la letra está guardada se muestra; si no, se descarga y queda
    // guardada para las próximas veces. El usuario no tiene que elegir nada.
    LaunchedEffect(song.id, showLyrics, lyricsAttempt) {
        if (!showLyrics) return@LaunchedEffect
        lyricsState = LyricsUiState.Loading
        val local = lyricsRepository.loadLocal(song)
        if (local != null) {
            lyricsState = LyricsUiState.Ready(local)
            return@LaunchedEffect
        }
        // Ya sabemos que no existe: no repetimos la búsqueda al volver a abrir el panel.
        if (lyricsAttempt == 0 && lyricsRepository.knownMissing(song)) {
            lyricsState = LyricsUiState.NotFound
            return@LaunchedEffect
        }
        val result = try {
            lyricsRepository.fetchAndSave(song)?.let { LyricsUiState.Ready(it) } ?: LyricsUiState.NotFound
        } catch (_: Exception) {
            LyricsUiState.Error
        }
        // Evita pisar el estado si la canción cambió mientras se buscaba.
        if (player.currentSong.value?.id == song.id) lyricsState = result
    }

    var isSeeking by remember { mutableStateOf(false) }
    var seekFraction by remember { mutableFloatStateOf(0f) }

    // ---------- Doble toque sobre la carátula ----------
    // La mitad derecha adelanta cinco segundos y la izquierda los retrocede, igual que
    // en los reproductores de vídeo. Cinco segundos de canción no se notan a simple
    // vista, así que el gesto se acusa con un círculo que aparece del lado tocado: sin
    // él no habría manera de saber si el toque llegó.
    val haptics = LocalHapticFeedback.current
    var seekHintForward by remember { mutableStateOf(false) }
    var seekHintPulse by remember { mutableIntStateOf(0) }

    fun seekByDoubleTap(x: Float, width: Int) {
        val forward = x > width / 2f
        player.seekBy(if (forward) SEEK_STEP_MS else -SEEK_STEP_MS)
        seekHintForward = forward
        // Sube en cada toque para que el aviso vuelva a empezar en vez de irse a la
        // mitad cuando se toca dos veces seguidas.
        seekHintPulse++
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    LaunchedEffect(seekHintPulse) {
        if (seekHintPulse == 0) return@LaunchedEffect
        delay(700)
        seekHintPulse = 0
    }

    // Al tocar aleatorio o repetir se dice en palabras cómo queda. Solo hay un aviso
    // a la vez: si se toca varias veces seguidas el nuevo reemplaza al anterior en
    // lugar de encolarse y quedarse en pantalla mucho después.
    val msgShuffleOn = stringResource(R.string.shuffle_on)
    val msgShuffleOff = stringResource(R.string.shuffle_off)
    val msgRepeatOff = stringResource(R.string.repeat_off)
    val msgRepeatAll = stringResource(R.string.repeat_all)
    val msgRepeatOne = stringResource(R.string.repeat_one)
    var modeToast by remember { mutableStateOf<Toast?>(null) }
    fun announce(message: String) {
        modeToast?.cancel()
        modeToast = Toast.makeText(context, message, Toast.LENGTH_SHORT).also { it.show() }
    }

    val progress = when {
        isSeeking -> seekFraction
        durationMs > 0L -> (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
        else -> 0f
    }

    // La carátula "respira": se encoge ligeramente al pausar, como en Apple Music.
    val playScale by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.9f,
        animationSpec = tween(320),
        label = "playScale",
    )

    // --- Sincronización entre el carrusel y la cola real ---
    // Son dos avisos que se muerden la cola: el carrusel persigue a la canción que
    // suena y, a la vez, dejar el carrusel quieto en otra tarjeta cambia de canción.
    // Sin saber quién movió qué, cualquier movimiento que hacía la propia app se leía
    // como si el usuario hubiera deslizado y la app se ponía a saltar sola de canción
    // en canción. Pasaba de dos maneras:
    //
    //  - Al quitar o añadir canciones a la cola (o al aleatorio), la misma canción
    //    pasa a estar en otra posición y todos los números se corren. El carrusel
    //    recorre la cola entera, no el tramo cargado en el reproductor.
    //  - Pulsar "siguiente" dos veces seguidas corta la animación del carrusel a
    //    medio camino, y este se queda en reposo en una tarjeta intermedia.
    //
    // Ahora el carrusel solo manda cuando el que lo movió fue el dedo, y lo que se
    // compara es qué canción es, no en qué número de página está.
    val pagerState = rememberPagerState(initialPage = queueIndex.coerceAtLeast(0)) { queue.size }

    // Se enciende al tocar el carrusel y se apaga en cuanto se atiende dónde quedó.
    var swiped by remember { mutableStateOf(false) }

    // La canción a la que ya se movió el carrusel por su cuenta.
    var syncedSongId by remember { mutableLongStateOf(song.id) }

    // Con la letra en pantalla el carrusel no está compuesto, así que no se entera de
    // los cambios de canción y al cerrar la letra seguía enseñando la carátula de la
    // que sonaba al abrirla. Por eso `showLyrics` también reinicia esta sincronización:
    // al volver a la carátula se coloca en la canción que suena ahora.
    LaunchedEffect(queueIndex, showLyrics) {
        if (queue.isEmpty() || queueIndex !in queue.indices) return@LaunchedEffect
        val target = queue[queueIndex].id
        // Misma canción en otro número: la cola se recortó, en pantalla no se ha
        // movido nada. Se salta sin animación; deslizar aquí sería inventarse un
        // movimiento que el usuario no ha hecho.
        val onlyReindexed = target == syncedSongId
        syncedSongId = target
        // Nunca se le quita el carrusel de debajo del dedo: si se está moviendo,
        // se espera a que pare.
        snapshotFlow { pagerState.isScrollInProgress }.first { !it }
        if (pagerState.currentPage == queueIndex) return@LaunchedEffect
        // Lo que viene es un movimiento de la app, no del usuario.
        swiped = false
        runCatching {
            // Animar un carrusel que no está en pantalla no lleva a ninguna parte:
            // mientras se ve la letra, y al volver de ella, el salto es seco.
            if (onlyReindexed || showLyrics) pagerState.scrollToPage(queueIndex)
            else pagerState.animateScrollToPage(queueIndex)
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            if (!swiped) return@collect
            swiped = false
            val target = queue.getOrNull(page) ?: return@collect
            if (target.id != player.currentSong.value?.id) player.playQueueItem(page)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // El color de la carátula, a plena intensidad arriba y apagándose hacia
            // el fondo de la pantalla. Sin ajuste: siempre así.
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        accent,
                        accent.copy(alpha = 0.35f),
                        background,
                        background,
                    )
                )
            )
    ) {
        // El margen lateral ya no lo pone la columna sino cada parte de la pantalla:
        // así la banda de la carátula llega de borde a borde y el doble toque se puede
        // dar en el extremo, que es donde el dedo cae con más confianza.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
        ) {
            // ---------- Cabecera ----------
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.back),
                        tint = onAccent,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.title_now_playing).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = onAccent.copy(alpha = 0.75f),
                    )
                    Text(
                        text = song.album.ifBlank { stringResource(R.string.unknown_album) },
                        style = MaterialTheme.typography.labelLarge,
                        color = onAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(enabled = song.albumId > 0) { onOpenAlbum(song.albumId) },
                    )
                }
                IconButton(onClick = { showMore = true }) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.more_options),
                        tint = onAccent,
                    )
                }
            }

            // ---------- Carátula / letra ----------
            AnimatedContent(
                targetState = showLyrics,
                transitionSpec = {
                    (fadeIn(tween(260)) + scaleIn(initialScale = 0.96f, animationSpec = tween(260)))
                        .togetherWith(fadeOut(tween(180)))
                },
                label = "lyricsToggle",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) { lyricsVisible ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        // Toda la banda, no solo la carátula: los márgenes de los lados y
                        // el aire de arriba y abajo también cuentan. Escucha el gesto la
                        // caja de fuera y no cada tarjeta, así que el carrusel se sigue
                        // deslizando igual: el doble toque se cancela solo en cuanto el
                        // dedo se mueve y el arrastre pasa de largo.
                        .then(
                            // Con la letra en pantalla manda ella: sus renglones ya se
                            // tocan para saltar al minuto que dicen.
                            if (lyricsVisible) Modifier
                            else Modifier.pointerInput(Unit) {
                                detectTapGestures(
                                    onDoubleTap = { seekByDoubleTap(it.x, size.width) },
                                )
                            }
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                if (lyricsVisible) {
                    LyricsPanel(
                        state = lyricsState,
                        positionMs = positionMs,
                        onSeek = player::seekTo,
                        onRetry = { lyricsAttempt++ },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                    )
                } else if (queue.isEmpty()) {
                    Artwork(
                        artworkKey = song.artworkKey,
                        seed = song.albumId.toInt(),
                        shape = RoundedCornerShape(28.dp),
                        contentDescription = stringResource(R.string.album_art),
                        modifier = Modifier
                            // El margen que ya no pone la columna, para que la carátula
                            // siga midiendo lo mismo que antes.
                            .padding(horizontal = 24.dp)
                            .fillMaxWidth(0.82f)
                            .aspectRatio(1f)
                            .graphicsLayer {
                                scaleX = playScale
                                scaleY = playScale
                            },
                    )
                } else {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxWidth()
                            // La prueba de que el movimiento lo hizo el usuario. Se mira
                            // en la fase inicial y sin consumir nada: el carrusel recibe
                            // el gesto exactamente igual que antes.
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        if (event.type == PointerEventType.Press) swiped = true
                                    }
                                }
                            },
                        // 34 dp de asomo más los 24 dp de margen que ya no pone la
                        // columna: la carátula queda exactamente del mismo tamaño.
                        contentPadding = PaddingValues(horizontal = 58.dp),
                        pageSpacing = 12.dp,
                    ) { page ->
                        val offset =
                            ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
                        val isCurrentPage = page == pagerState.currentPage
                        val scale = lerp(0.84f, 1f, 1f - offset.coerceIn(0f, 1f)) *
                            (if (isCurrentPage) playScale else 1f)
                        val pageSong = queue.getOrNull(page) ?: song
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    alpha = lerp(0.55f, 1f, 1f - offset.coerceIn(0f, 1f))
                                }
                                .shadow(18.dp, RoundedCornerShape(28.dp)),
                        ) {
                            Artwork(
                                artworkKey = pageSong.artworkKey,
                                seed = pageSong.albumId.toInt(),
                                shape = RoundedCornerShape(28.dp),
                                contentDescription = if (isCurrentPage) stringResource(R.string.album_art) else null,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }

                // El aviso del salto, en el centro de la mitad que se tocó, para que se
                // vea de un vistazo cuál de las dos manda. Esta caja no lleva ningún
                // gesto encima, así que no le quita el toque ni al carrusel ni a la
                // banda: para el reparto de toques es como si no estuviera.
                Box(
                    modifier = Modifier
                        .align(if (seekHintForward) Alignment.CenterEnd else Alignment.CenterStart)
                        .fillMaxHeight()
                        .fillMaxWidth(0.5f),
                    contentAlignment = Alignment.Center,
                ) {
                    SeekPulse(
                        visible = !lyricsVisible && seekHintPulse > 0,
                        forward = seekHintForward,
                    )
                }
                }
            }

            Spacer(Modifier.height(20.dp))

            // ---------- Título y favorito ----------
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = artistLabel(song.artist),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(enabled = song.artistId > 0) { onOpenArtist(song.artistId) },
                    )
                }
                val isFavorite = song.id in favorites
                val favoriteScale = remember { Animatable(1f) }
                IconButton(onClick = {
                    library.toggleFavorite(song.id)
                    // Pequeño rebote al marcar o quitar el favorito.
                    scope.launch {
                        favoriteScale.snapTo(0.7f)
                        favoriteScale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium,
                            ),
                        )
                    }
                }) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = stringResource(
                            if (isFavorite) R.string.remove_from_favorites else R.string.add_to_favorites
                        ),
                        tint = if (isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(28.dp)
                            .graphicsLayer {
                                scaleX = favoriteScale.value
                                scaleY = favoriteScale.value
                            },
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // ---------- Barra de progreso ----------
            MinimalSlider(
                value = progress,
                onValueChange = {
                    isSeeking = true
                    seekFraction = it
                },
                onValueChangeFinished = {
                    if (durationMs > 0L) player.seekTo((seekFraction * durationMs).toLong())
                    isSeeking = false
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatDuration(if (isSeeking) (seekFraction * durationMs).toLong() else positionMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = formatDuration(durationMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(8.dp))

            // ---------- Controles ----------
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ModeToggle(
                    icon = Icons.Rounded.Shuffle,
                    contentDescription = stringResource(
                        if (shuffleEnabled) R.string.shuffle_on else R.string.shuffle_off
                    ),
                    active = shuffleEnabled,
                    onClick = { announce(if (player.toggleShuffle()) msgShuffleOn else msgShuffleOff) },
                )
                IconButton(onClick = player::previous, modifier = Modifier.size(56.dp)) {
                    Icon(
                        Icons.Rounded.SkipPrevious,
                        contentDescription = stringResource(R.string.previous),
                        modifier = Modifier.size(40.dp),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Surface(
                    onClick = player::togglePlayPause,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 8.dp,
                    modifier = Modifier.size(74.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        // El icono no cambia de golpe: el saliente se encoge mientras el nuevo crece.
                        AnimatedContent(
                            targetState = isPlaying,
                            transitionSpec = {
                                (scaleIn(initialScale = 0.6f, animationSpec = tween(160)) + fadeIn(tween(160)))
                                    .togetherWith(scaleOut(targetScale = 0.6f, animationSpec = tween(120)) + fadeOut(tween(120)))
                            },
                            label = "playPauseIcon",
                        ) { playing ->
                            Icon(
                                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(if (playing) R.string.pause else R.string.play),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(38.dp),
                            )
                        }
                    }
                }
                IconButton(onClick = player::next, modifier = Modifier.size(56.dp)) {
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = stringResource(R.string.next),
                        modifier = Modifier.size(40.dp),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                ModeToggle(
                    icon = if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne
                    else Icons.Rounded.Repeat,
                    contentDescription = stringResource(
                        when (repeatMode) {
                            Player.REPEAT_MODE_ONE -> R.string.repeat_one
                            Player.REPEAT_MODE_ALL -> R.string.repeat_all
                            else -> R.string.repeat_off
                        }
                    ),
                    active = repeatMode != Player.REPEAT_MODE_OFF,
                    onClick = {
                        announce(
                            when (player.cycleRepeatMode()) {
                                Player.REPEAT_MODE_ONE -> msgRepeatOne
                                Player.REPEAT_MODE_ALL -> msgRepeatAll
                                else -> msgRepeatOff
                            }
                        )
                    },
                )
            }

            Spacer(Modifier.height(8.dp))

            // ---------- Acciones inferiores ----------
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val timerMs = timerRemaining
                BottomAction(
                    icon = Icons.Rounded.Timer,
                    label = when {
                        timerMs != null -> formatTimer(timerMs)
                        stopAtTrackEnd -> stringResource(R.string.sleep_timer_end_of_track)
                        else -> stringResource(R.string.sleep_timer)
                    },
                    highlighted = timerMs != null || stopAtTrackEnd,
                    onClick = { showTimer = true },
                    modifier = Modifier.weight(1f),
                )
                BottomAction(
                    icon = Icons.Rounded.Speed,
                    label = stringResource(R.string.speed_value, formatSpeed(speed)),
                    highlighted = speed != 1f,
                    onClick = { showSpeed = true },
                    modifier = Modifier.weight(1f),
                )
                BottomAction(
                    icon = Icons.Rounded.Lyrics,
                    label = stringResource(R.string.lyrics),
                    highlighted = showLyrics,
                    onClick = { showLyrics = !showLyrics },
                    modifier = Modifier.weight(1f),
                )
                BottomAction(
                    icon = Icons.Rounded.QueueMusic,
                    label = stringResource(R.string.title_queue),
                    highlighted = false,
                    onClick = onOpenQueue,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    // ---------- Hojas ----------
    if (showMore) {
        ModalBottomSheet(onDismissRequest = { showMore = false }) {
            Column(
                Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp)
            ) {
                SheetTitle(song.title)
                SheetItem(
                    icon = Icons.Rounded.PlaylistAdd,
                    title = stringResource(R.string.add_to_playlist),
                    onClick = { showMore = false; onAddToPlaylist(song.id) },
                )
                SheetItem(
                    icon = Icons.Rounded.Equalizer,
                    title = stringResource(R.string.settings_equalizer),
                    onClick = { showMore = false; onOpenEqualizer() },
                )
                SheetItem(
                    icon = Icons.Rounded.Alarm,
                    title = stringResource(R.string.use_as_sound),
                    onClick = { showMore = false; showUseAsSound = true },
                )
                SheetItem(
                    icon = Icons.Rounded.Info,
                    title = stringResource(R.string.song_info),
                    onClick = { showMore = false; onShowInfo(song) },
                )
                if (song.albumId > 0) {
                    SheetItem(
                        icon = Icons.Rounded.Album,
                        title = stringResource(R.string.go_to_album),
                        onClick = { showMore = false; onOpenAlbum(song.albumId) },
                    )
                }
                if (song.artistId > 0) {
                    SheetItem(
                        icon = Icons.Rounded.Person,
                        title = stringResource(R.string.go_to_artist),
                        onClick = { showMore = false; onOpenArtist(song.artistId) },
                    )
                }
                SheetItem(
                    icon = Icons.Rounded.Share,
                    title = stringResource(R.string.share),
                    onClick = {
                        showMore = false
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = song.mimeType.ifBlank { "audio/*" }
                            putExtra(Intent.EXTRA_STREAM, song.uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        runCatching { context.startActivity(Intent.createChooser(intent, null)) }
                    },
                )
                SheetItem(
                    icon = Icons.Rounded.DeleteForever,
                    title = stringResource(R.string.delete_from_device),
                    tint = MaterialTheme.colorScheme.error,
                    onClick = { showMore = false; onDeleteSong(song) },
                )
            }
        }
    }

    if (showTimer) {
        SleepTimerSheet(
            isActive = timerRemaining != null || stopAtTrackEnd,
            remainingLabel = timerRemaining?.let { formatTimer(it) },
            onDismiss = { showTimer = false },
            onSelectMinutes = sleepTimer::start,
            onEndOfTrack = sleepTimer::stopAtEndOfCurrentTrack,
            onCancel = sleepTimer::cancel,
        )
    }

    if (showSpeed) {
        PlaybackSpeedSheet(
            current = speed,
            onDismiss = { showSpeed = false },
            onSelect = player::setSpeed,
        )
    }

    if (showUseAsSound) {
        val msgSet = stringResource(R.string.msg_sound_set)
        val msgFailed = stringResource(R.string.msg_sound_failed)
        val msgPermission = stringResource(R.string.msg_sound_permission)
        UseAsSoundSheet(
            songTitle = song.title,
            onDismiss = { showUseAsSound = false },
            onSelect = { kind ->
                if (!RingtoneSetter.canWriteSettings(context)) {
                    Toast.makeText(context, msgPermission, Toast.LENGTH_LONG).show()
                    RingtoneSetter.requestWriteSettings(context)
                } else {
                    val done = RingtoneSetter.apply(context, song, kind)
                    Toast.makeText(context, if (done) msgSet else msgFailed, Toast.LENGTH_SHORT).show()
                }
                showUseAsSound = false
            },
        )
    }
}

/**
 * El acuse del doble toque: un círculo oscuro con la flecha y el 5 que aparece de
 * golpe y se desvanece. Vive en su propia función porque dentro de la pantalla hay una
 * Column abierta y allí `AnimatedVisibility` se resuelve al de ColumnScope, que no
 * sirve dentro de un Box.
 */
@Composable
private fun SeekPulse(
    visible: Boolean,
    forward: Boolean,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.6f, animationSpec = tween(160)),
        exit = fadeOut(tween(240)) + scaleOut(targetScale = 0.85f, animationSpec = tween(240)),
        modifier = modifier,
    ) {
        // Caja pelada y no un Surface: el de Material se traga los toques que caen
        // encima suyo, y este círculo aparece justo donde el dedo acaba de dar, así
        // que se comería el siguiente doble toque en el mismo sitio.
        Box(
            modifier = Modifier
                // Negro fijo y no un color del tema: debajo está la carátula, que puede
                // ser de cualquier color, y así el icono blanco se lee siempre.
                .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                .padding(14.dp),
        ) {
            Icon(
                imageVector = if (forward) Icons.Rounded.Forward5 else Icons.Rounded.Replay5,
                contentDescription = stringResource(
                    if (forward) R.string.seek_forward_5 else R.string.seek_back_5
                ),
                tint = Color.White,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

/**
 * Aleatorio y repetir. Encendidos no cambian solo de color: el icono se mete en un
 * círculo del color de acento y le sale un punto debajo, así se ve de un vistazo
 * cuál está oprimido incluso de reojo.
 */
@Composable
private fun ModeToggle(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val background by animateColorAsState(
        targetValue = if (active) accent.copy(alpha = 0.18f) else Color.Transparent,
        animationSpec = tween(220),
        label = "modeBackground",
    )
    val tint by animateColorAsState(
        targetValue = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(220),
        label = "modeTint",
    )
    val pop = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()

    Box(modifier = Modifier.size(56.dp), contentAlignment = Alignment.Center) {
        IconButton(
            onClick = {
                // Mismo rebote que el corazón de favoritos: confirma el toque.
                scope.launch {
                    pop.snapTo(0.7f)
                    pop.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                    )
                }
                onClick()
            },
            modifier = Modifier.size(46.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(background, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = tint,
                    modifier = Modifier
                        .size(24.dp)
                        .graphicsLayer {
                            scaleX = pop.value
                            scaleY = pop.value
                        },
                )
            }
        }
        AnimatedVisibility(
            visible = active,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.3f),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.3f),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Box(
                Modifier
                    .size(5.dp)
                    .background(accent, CircleShape)
            )
        }
    }
}

@Composable
private fun BottomAction(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
