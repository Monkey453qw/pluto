package app.pluto.ui.tv

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import app.pluto.core.model.Video
import app.pluto.graph
import app.pluto.playback.PlayerConnection
import app.pluto.ui.components.RemoteImage
import app.pluto.ui.player.FramedVideo
import app.pluto.util.Thumbnails
import kotlinx.coroutines.delay

private const val POSITION_POLL_MS = 250L

@Composable
fun TvWatchScreen(
    video: Video,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val graph = context.graph
    val rootRequester = remember { FocusRequester() }
    val connection = remember(context.applicationContext, graph) {
        PlayerConnection(context.applicationContext, graph)
    }
    TvKeepScreenOn()
    TvPlayerLifecycle(connection = connection)
    LaunchedEffect(connection, video.id) {
        connection.playVideo(video)
        rootRequester.requestFocus()
    }

    val overlayState = collectTvOverlayState(
        connection = connection,
        video = video,
        initialPositionMs = remember(video.id) { graph.library.position(video.id) ?: 0L },
    )
    var positionMs by remember(video.id) { mutableLongStateOf(overlayState.progress.positionMs) }
    var bufferedMs by remember(video.id) { mutableLongStateOf(overlayState.progress.bufferedMs) }
    var controlsVisible by remember(video.id) { mutableStateOf(true) }
    var hideSignal by remember(video.id) { mutableIntStateOf(0) }

    val matchingCurrent = overlayState.matchingCurrent
    LaunchedEffect(connection, video.id, matchingCurrent) {
        if (!matchingCurrent) return@LaunchedEffect
        while (true) {
            positionMs = connection.position().coerceAtLeast(0L)
            bufferedMs = connection.bufferedPosition().coerceAtLeast(positionMs)
            delay(POSITION_POLL_MS)
        }
    }
    val overlay = overlayState.toOverlay(positionMs, bufferedMs, controlsVisible)
    LaunchedEffect(controlsVisible, hideSignal, overlay.playWhenReady, overlay.buffering, overlay.ended, overlay.error) {
        if (!TvPlayerLogic.shouldAutoHide(controlsVisible, overlay.playWhenReady, overlay.buffering, overlay.ended, overlay.error != null)) {
            return@LaunchedEffect
        }
        delay(TV_CONTROLS_AUTO_HIDE_MS)
        controlsVisible = false
    }

    val showControls: () -> Unit = { controlsVisible = true; hideSignal++ }
    val onRetry: () -> Unit = { showControls(); connection.retry() }
    val seekBy: (Long) -> Unit = { deltaMs ->
        showControls()
        positionMs = TvPlayerLogic.clampSeek(positionMs, deltaMs, overlay.progress.durationMs)
        connection.seekBy(deltaMs)
    }
    BackHandler(enabled = true) {
        if (TvPlayerLogic.resolveBack(controlsVisible, overlay.error != null) == TvPlayerBackAction.EXIT) onBack()
        else showControls()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootRequester)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val effect = TvPlayerLogic.resolveAction(mapTvPlayerKey(event.key), overlay.error != null)
                dispatchTvPlayerEffect(effect, connection, showControls, seekBy, onRetry)
            }
            .focusable(),
    ) {
        TvVideoLayer(surfacePlayer = overlayState.surfacePlayer, video = overlay.video)
        TvPlayerOverlay(
            state = overlay,
            onTogglePlay = { showControls(); connection.togglePlay() },
            onRetry = onRetry,
        )
    }
}

private data class TvCollectedPlayback(
    val video: Video,
    val matchingCurrent: Boolean,
    val surfacePlayer: Player?,
    val progress: TvPlayerProgress,
    val isLive: Boolean,
    val playWhenReady: Boolean,
    val buffering: Boolean,
    val ended: Boolean,
    val error: String?,
) {
    fun toOverlay(positionMs: Long, bufferedMs: Long, controlsVisible: Boolean): TvOverlayState = TvOverlayState(
        video = video,
        progress = TvPlayerProgress(positionMs, bufferedMs, progress.durationMs),
        isLive = isLive,
        playWhenReady = playWhenReady,
        buffering = buffering,
        ended = ended,
        error = error,
        controlsVisible = controlsVisible,
    )
}

@Composable
private fun collectTvOverlayState(
    connection: PlayerConnection,
    video: Video,
    initialPositionMs: Long,
): TvCollectedPlayback {
    val currentVideo by connection.current.collectAsState()
    val rawPlaying by connection.isPlaying.collectAsState()
    val rawPlayWhenReady by connection.playWhenReady.collectAsState()
    val rawBuffering by connection.buffering.collectAsState()
    val rawEnded by connection.ended.collectAsState()
    val rawDuration by connection.duration.collectAsState()
    val rawLive by connection.isLive.collectAsState()
    val rawError by connection.error.collectAsState()
    val surfacePlayer by connection.surfacePlayer.collectAsState()

    val matching = currentVideo?.id == video.id
    val displayVideo = if (matching) currentVideo ?: video else video
    val durationMs = if (matching && rawDuration > 0L && rawDuration != C.TIME_UNSET) {
        rawDuration
    } else {
        (video.durationSec ?: 0) * 1000L
    }
    return TvCollectedPlayback(
        video = displayVideo,
        matchingCurrent = matching,
        surfacePlayer = surfacePlayer,
        progress = TvPlayerProgress(initialPositionMs, initialPositionMs, durationMs),
        isLive = if (matching) rawLive else video.isLive,
        playWhenReady = matching && rawPlayWhenReady,
        buffering = !matching || (rawBuffering && !rawPlaying),
        ended = matching && rawEnded,
        error = if (matching) rawError else null,
    )
}

@Composable
private fun TvKeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        val wasKeptOn = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = wasKeptOn }
    }
}

@Composable
private fun TvPlayerLifecycle(connection: PlayerConnection) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(connection, lifecycleOwner) {
        connection.connect()
        connection.setVideoVisible(true)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) connection.pause()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            connection.pause()
            connection.dispose()
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun TvVideoLayer(
    surfacePlayer: Player?,
    video: Video,
) {
    val framed = remember(surfacePlayer) { surfacePlayer?.let(::FramedVideo) }
    DisposableEffect(framed) {
        framed?.let { it.player.addListener(it) }
        onDispose { framed?.let { it.player.removeListener(it) } }
    }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (surfacePlayer != null) {
            ContentFrame(
                player = surfacePlayer,
                modifier = Modifier.fillMaxSize(),
                surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                contentScale = ContentScale.Fit,
                keepContentOnReset = false,
                shutter = { TvVideoPoster(video) },
            )
            if (framed?.id != video.id) TvVideoPoster(video)
        } else {
            TvVideoPoster(video)
        }
    }
}

@Composable
private fun TvVideoPoster(video: Video) {
    RemoteImage(
        url = Thumbnails.frame(video.id, 720),
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(0.dp),
        border = false,
    )
}

private fun dispatchTvPlayerEffect(
    effect: TvPlayerActionEffect,
    connection: PlayerConnection,
    showControls: () -> Unit,
    seekBy: (Long) -> Unit,
    onRetry: () -> Unit,
): Boolean {
    if (effect == TvPlayerActionEffect.IGNORE) return false
    when (effect) {
        TvPlayerActionEffect.TOGGLE_PLAY -> { showControls(); connection.togglePlay() }
        TvPlayerActionEffect.RETRY -> onRetry()
        TvPlayerActionEffect.SEEK_BACK -> seekBy(-TV_SEEK_STEP_MS)
        TvPlayerActionEffect.SEEK_FORWARD -> seekBy(TV_SEEK_STEP_MS)
        TvPlayerActionEffect.PLAY -> { showControls(); connection.play() }
        TvPlayerActionEffect.PAUSE -> { showControls(); connection.pause() }
        TvPlayerActionEffect.SHOW_ONLY -> showControls()
        TvPlayerActionEffect.IGNORE -> Unit
    }
    return true
}

private fun mapTvPlayerKey(key: Key): TvPlayerKeyAction = when (key) {
    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.MediaPlayPause -> TvPlayerKeyAction.TOGGLE_PLAY
    Key.DirectionLeft, Key.MediaRewind -> TvPlayerKeyAction.SEEK_BACK
    Key.DirectionRight, Key.MediaFastForward -> TvPlayerKeyAction.SEEK_FORWARD
    Key.DirectionUp, Key.DirectionDown -> TvPlayerKeyAction.SHOW_CONTROLS
    Key.MediaPlay -> TvPlayerKeyAction.PLAY
    Key.MediaPause -> TvPlayerKeyAction.PAUSE
    else -> TvPlayerKeyAction.NONE
}
