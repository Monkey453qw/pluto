package app.pluto.ui.tv

import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import app.pluto.AppGraph
import app.pluto.core.model.Video
import app.pluto.core.stream.StreamRequest
import app.pluto.playback.PlayerConnection
import app.pluto.ui.components.RemoteImage
import app.pluto.ui.player.FramedVideo
import app.pluto.util.Thumbnails
import kotlinx.coroutines.delay

/** The overlay chrome flags and labels that do not come from playback state. */
internal data class TvOverlayChrome(
    val controlsVisible: Boolean,
    val speedText: String,
    val qualityText: String,
    val captionsOn: Boolean,
    val fullscreen: Boolean,
)

internal data class TvCollectedPlayback(
    val video: Video,
    val matchingCurrent: Boolean,
    val surfacePlayer: Player?,
    val durationMs: Long,
    val isLive: Boolean,
    val playWhenReady: Boolean,
    val buffering: Boolean,
    val ended: Boolean,
    val error: String?,
) {
    fun toOverlay(
        positionMs: Long,
        bufferedMs: Long,
        chrome: TvOverlayChrome,
        repeatOn: Boolean = false,
        locked: Boolean = false,
        adaptingText: String? = null,
    ): TvOverlayState = TvOverlayState(
        video = video,
        progress = TvPlayerProgress(positionMs, bufferedMs, durationMs),
        isLive = isLive,
        playWhenReady = playWhenReady,
        buffering = buffering,
        ended = ended,
        error = error,
        controlsVisible = chrome.controlsVisible,
        speedText = chrome.speedText,
        qualityText = chrome.qualityText,
        captionsOn = chrome.captionsOn,
        fullscreen = chrome.fullscreen,
        showTopTitle = chrome.fullscreen,
        repeatOn = repeatOn,
        locked = locked,
        adaptingText = adaptingText,
    )
}

@Composable
internal fun collectTvPlaybackState(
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
        durationMs = durationMs.coerceAtLeast(initialPositionMs.takeIf { durationMs <= 0L } ?: 0L),
        isLive = if (matching) rawLive else video.isLive,
        playWhenReady = matching && rawPlayWhenReady,
        buffering = !matching || (rawBuffering && !rawPlaying),
        ended = matching && rawEnded,
        error = if (matching) rawError else null,
    )
}

@Composable
internal fun rememberTvAdaptiveHeight(
    graph: AppGraph,
    connection: PlayerConnection,
    videoId: String,
    chosenHeight: Int?,
    videoSize: VideoSize,
): Int? {
    val metered by graph.network.metered.collectAsState()
    val stream = remember(videoId, metered, chosenHeight) {
        graph.resolver.cached(StreamRequest(videoId, graph.settings.streamQuality(metered), connection.currentHeight()))
    }
    return if (connection.currentAdaptive() && videoSize.width > 0 && videoSize.height > 0) {
        minOf(videoSize.width, videoSize.height)
    } else {
        stream?.video?.height
    }
}

@Composable
internal fun TvAutoHideEffect(
    controlsVisible: Boolean,
    fullscreen: Boolean,
    sheetOpen: Boolean,
    hideSignal: Int,
    overlay: TvOverlayState,
    onHide: () -> Unit,
) {
    LaunchedEffect(
        controlsVisible,
        fullscreen,
        sheetOpen,
        hideSignal,
        overlay.playWhenReady,
        overlay.buffering,
        overlay.ended,
        overlay.error,
    ) {
        if (!fullscreen || sheetOpen) return@LaunchedEffect
        val hide = TvPlayerLogic.shouldAutoHide(
            controlsVisible,
            overlay.playWhenReady,
            overlay.buffering,
            overlay.ended,
            overlay.error != null,
        )
        if (!hide) return@LaunchedEffect
        delay(TV_CONTROLS_AUTO_HIDE_MS)
        onHide()
    }
}

@Composable
internal fun TvKeepScreenOn(active: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, active) {
        val wasKeptOn = view.keepScreenOn
        view.keepScreenOn = active
        onDispose { view.keepScreenOn = wasKeptOn }
    }
}

@Composable
internal fun TvPlayerLifecycle(connection: PlayerConnection) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(connection, lifecycleOwner) {
        connection.connect()
        connection.setVideoVisible(true)
        var wasPlaying = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    wasPlaying = connection.playWhenReady.value
                    connection.pause()
                }
                Lifecycle.Event.ON_START -> if (wasPlaying) {
                    wasPlaying = false
                    connection.play()
                }
                else -> Unit
            }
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
internal fun TvVideoLayer(surfacePlayer: Player?, video: Video) {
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

/** The callbacks a player key effect needs. */
internal class TvPlayerEffectActions(
    val showControls: () -> Unit,
    val seekBy: (Long) -> Unit,
    val onRetry: () -> Unit,
    val onOpenPanel: () -> Unit,
)

internal fun dispatchTvPlayerEffect(
    effect: TvPlayerActionEffect,
    connection: PlayerConnection,
    actions: TvPlayerEffectActions,
): Boolean {
    if (effect == TvPlayerActionEffect.IGNORE) return false
    when (effect) {
        TvPlayerActionEffect.TOGGLE_PLAY -> { actions.showControls(); connection.togglePlay() }
        TvPlayerActionEffect.RETRY -> actions.onRetry()
        TvPlayerActionEffect.SEEK_BACK -> actions.seekBy(-TV_SEEK_STEP_MS)
        TvPlayerActionEffect.SEEK_FORWARD -> actions.seekBy(TV_SEEK_STEP_MS)
        TvPlayerActionEffect.PLAY -> { actions.showControls(); connection.play() }
        TvPlayerActionEffect.PAUSE -> { actions.showControls(); connection.pause() }
        TvPlayerActionEffect.OPEN_PANEL -> actions.onOpenPanel()
        TvPlayerActionEffect.SHOW_ONLY -> actions.showControls()
        TvPlayerActionEffect.IGNORE -> Unit
    }
    return true
}

internal fun mapTvPlayerKey(key: Key): TvPlayerKeyAction = when (key) {
    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.MediaPlayPause -> TvPlayerKeyAction.TOGGLE_PLAY
    Key.DirectionLeft, Key.MediaRewind -> TvPlayerKeyAction.SEEK_BACK
    Key.DirectionRight, Key.MediaFastForward -> TvPlayerKeyAction.SEEK_FORWARD
    Key.Menu, Key.Captions -> TvPlayerKeyAction.OPEN_PANEL
    Key.DirectionUp, Key.DirectionDown -> TvPlayerKeyAction.NONE
    Key.MediaPlay -> TvPlayerKeyAction.PLAY
    Key.MediaPause -> TvPlayerKeyAction.PAUSE
    else -> TvPlayerKeyAction.NONE
}
