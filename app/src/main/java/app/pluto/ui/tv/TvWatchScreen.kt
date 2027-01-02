package app.pluto.ui.tv

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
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
import app.pluto.AppGraph
import app.pluto.core.extras.Segment
import app.pluto.core.model.Video
import app.pluto.graph
import app.pluto.playback.PlayerConnection
import app.pluto.ui.components.RemoteImage
import app.pluto.ui.player.FramedVideo
import app.pluto.ui.player.WatchModel
import app.pluto.ui.theme.DarkIsland
import app.pluto.util.Thumbnails
import kotlinx.coroutines.delay

private const val POSITION_POLL_MS = 250L
private val OverlayHorizontalMargin = 48.dp
private val OverlayVerticalMargin = 27.dp

@Composable
fun TvWatchScreen(
    video: Video,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val graph = context.graph
    val scope = rememberCoroutineScope()
    val rootRequester = remember { FocusRequester() }
    val connection = remember(context.applicationContext, graph) { PlayerConnection(context.applicationContext, graph) }
    val watchModel = remember(graph, connection) { WatchModel(graph, connection, scope) }
    var activeVideo by remember(video.id) { mutableStateOf(video) }
    var activeShort by remember(video.id) { mutableStateOf<Pair<Video, List<Video>>?>(null) }

    TvPlayerLifecycle(connection = connection)
    LaunchedEffect(connection, watchModel, activeVideo.id) {
        connection.playVideo(activeVideo)
        if (watchModel.state.value.video?.id != activeVideo.id) watchModel.load(activeVideo)
        rootRequester.requestFocus()
    }

    val initialPos = remember(activeVideo.id) { graph.library.position(activeVideo.id) ?: 0L }
    val overlayState = collectTvOverlayState(connection, activeVideo, initialPos)
    val extras = collectTvExtras(connection, watchModel, overlayState.isLive)
    var positionMs by remember(activeVideo.id) { mutableLongStateOf(initialPos) }
    var bufferedMs by remember(activeVideo.id) { mutableLongStateOf(initialPos) }
    var controlsVisible by remember(activeVideo.id) { mutableStateOf(true) }
    var activePanel by remember(activeVideo.id) { mutableStateOf<TvPlayerPanel?>(null) }
    var focusFirstPanelItem by remember(activeVideo.id) { mutableStateOf(false) }
    var hideSignal by remember(activeVideo.id) { mutableIntStateOf(0) }
    val overlay = overlayState.toOverlay(positionMs, bufferedMs, controlsVisible)
    TvKeepScreenOn(active = TvPlayerLogic.shouldKeepScreenOn(overlay.playWhenReady, overlay.ended, overlay.error != null))
    DisposableEffect(watchModel) {
        onDispose { watchModel.chat.stop() }
    }

    LaunchedEffect(connection, activeVideo.id, overlayState.matchingCurrent) {
        if (!overlayState.matchingCurrent) return@LaunchedEffect
        while (true) {
            positionMs = connection.position().coerceAtLeast(0L)
            bufferedMs = connection.bufferedPosition().coerceAtLeast(positionMs)
            delay(POSITION_POLL_MS)
        }
    }
    LaunchedEffect(overlay.ended, extras.hasRelated) {
        if (overlay.ended && extras.hasRelated) {
            controlsVisible = true
            focusFirstPanelItem = true
            activePanel = TvPlayerPanel.RELATED
        }
    }
    TvAutoHideEffect(controlsVisible, activePanel, hideSignal, overlay) {
        val hadPanel = activePanel != null
        activePanel = null
        controlsVisible = false
        if (hadPanel) runCatching { rootRequester.requestFocus() }
    }

    val showControls: () -> Unit = { controlsVisible = true; hideSignal++ }
    val closePanel: () -> Unit = { activePanel = null; focusFirstPanelItem = false; showControls(); runCatching { rootRequester.requestFocus() } }
    val openPanel: (TvPlayerPanel) -> Unit = { panel -> watchModel.wantExtras(); showControls(); focusFirstPanelItem = false; activePanel = panel }
    val onRetry: () -> Unit = { showControls(); connection.retry() }
    val seekBy: (Long) -> Unit = { deltaMs ->
        showControls()
        positionMs = TvPlayerLogic.clampSeek(positionMs, deltaMs, overlay.progress.durationMs)
        connection.seekBy(deltaMs)
    }
    BackHandler(enabled = activeShort == null) {
        handleWatchBack(
            action = TvPlayerExtrasLogic.resolveWatchBack(activePanel != null, controlsVisible, overlay.error != null),
            onClosePanel = closePanel,
            onShowControls = showControls,
            onExit = onBack,
        )
    }

    DarkIsland {
        Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .apply { if (activeShort != null) focusProperties { canFocus = false } }
                .background(MaterialTheme.colorScheme.background)
                .focusRequester(rootRequester)
                .onPreviewKeyEvent { event ->
                    if (activeShort != null || activePanel != null || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val effect = TvPlayerLogic.resolveAction(mapTvPlayerKey(event.key), overlay.error != null)
                    dispatchTvPlayerEffect(
                        effect = effect,
                        connection = connection,
                        actions = TvPlayerEffectActions(
                            showControls = showControls,
                            seekBy = seekBy,
                            onRetry = onRetry,
                            onOpenPanel = { openPanel(extras.panels.first()) },
                        ),
                    )
                }
                .focusable(),
        ) {
            TvVideoLayer(surfacePlayer = overlayState.surfacePlayer, video = overlay.video)
            TvWatchOverlayHost(
                overlay = overlay,
                cueText = extras.cueTextFor(positionMs),
                skipped = extras.skipped,
                panels = extras.panels,
                activePanel = activePanel,
                focusFirstPanelItem = focusFirstPanelItem,
                onFirstItemFocused = { focusFirstPanelItem = false },
                onTogglePlay = { showControls(); connection.togglePlay() },
                onRetry = onRetry,
                onUndoSkip = { showControls(); connection.undoSkip() },
                onOpenPanel = openPanel,
                onSelectPanel = { selected -> showControls(); focusFirstPanelItem = false; activePanel = selected },
                onClosePanel = closePanel,
                onUserActivity = { hideSignal++ },
                graph = graph,
                connection = connection,
                watchModel = watchModel,
                positionMs = positionMs,
                onPlayRelated = { next ->
                    activePanel = null
                    focusFirstPanelItem = false
                    routeRelated(
                        next = next,
                        related = watchModel.state.value.related.filterIsInstance<Video>(),
                        onVideo = { activeVideo = it },
                        onShort = { target -> connection.pause(); activeShort = target },
                    )
                },
            )
        }
        activeShort?.let { (startShort, queue) ->
            TvShortsPlayerScreen(
                queue = TvShortsLogic.buildQueueFromStart(startShort, queue),
                startId = startShort.id,
                onBack = {
                    activeShort = null
                    runCatching { rootRequester.requestFocus() }
                },
            )
        }
        }
    }
}

/** Applies the Back action resolved by [TvPlayerExtrasLogic.resolveWatchBack]. */
private fun handleWatchBack(
    action: TvWatchBackAction,
    onClosePanel: () -> Unit,
    onShowControls: () -> Unit,
    onExit: () -> Unit,
) {
    when (action) {
        TvWatchBackAction.CLOSE_PANEL -> onClosePanel()
        TvWatchBackAction.SHOW_CONTROLS -> onShowControls()
        TvWatchBackAction.EXIT -> onExit()
    }
}

/** Routes a related video to the normal player or to a Shorts queue with its shelf order. */
private fun routeRelated(
    next: Video,
    related: List<Video>,
    onVideo: (Video) -> Unit,
    onShort: (Pair<Video, List<Video>>) -> Unit,
) {
    if (next.isShort) onShort(next to shortQueue(related.filterIsInstance<Video>())) else onVideo(next)
}

@Composable
private fun BoxScope.TvWatchOverlayHost(
    overlay: TvOverlayState,
    cueText: String?,
    skipped: Segment?,
    panels: List<TvPlayerPanel>,
    activePanel: TvPlayerPanel?,
    focusFirstPanelItem: Boolean,
    onFirstItemFocused: () -> Unit,
    onTogglePlay: () -> Unit,
    onRetry: () -> Unit,
    onUndoSkip: () -> Unit,
    onOpenPanel: (TvPlayerPanel) -> Unit,
    onSelectPanel: (TvPlayerPanel) -> Unit,
    onClosePanel: () -> Unit,
    onUserActivity: () -> Unit,
    graph: AppGraph,
    connection: PlayerConnection,
    watchModel: WatchModel,
    positionMs: Long,
    onPlayRelated: (Video) -> Unit,
) {
    val bottomPad = if (overlay.controlsVisible || overlay.error != null) 96.dp else 44.dp
    TvPlayerOverlay(
        state = overlay,
        onTogglePlay = onTogglePlay,
        onRetry = onRetry,
        onOpenOptions = if (activePanel == null) { { onOpenPanel(panels.first()) } } else null,
        onOpenComments = if (activePanel == null) { { onOpenPanel(TvPlayerPanel.COMMENTS) } } else null,
        onOpenChat = if (activePanel == null && TvPlayerPanel.CHAT in panels) { { onOpenPanel(TvPlayerPanel.CHAT) } } else null,
    )
    TvCaptionLine(
        text = cueText,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(horizontal = OverlayHorizontalMargin)
            .padding(bottom = bottomPad),
    )
    skipped?.let { segment ->
        TvSponsorSkippedPill(
            segment = segment,
            onUndo = onUndoSkip,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = OverlayHorizontalMargin)
                .padding(bottom = bottomPad - 4.dp),
        )
    }
    if (activePanel != null) {
        TvSidePanel(
            panels = panels,
            activePanel = activePanel,
            focusFirstItem = focusFirstPanelItem,
            onFirstItemFocused = onFirstItemFocused,
            onSelectPanel = onSelectPanel,
            onClose = onClosePanel,
            onUserActivity = onUserActivity,
            graph = graph,
            connection = connection,
            watchModel = watchModel,
            currentVideo = overlay.video,
            positionMs = positionMs,
            onPlayRelated = onPlayRelated,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(horizontal = OverlayHorizontalMargin, vertical = OverlayVerticalMargin),
        )
    }
}

private data class TvExtrasSnapshot(
    val panels: List<TvPlayerPanel>,
    val hasRelated: Boolean,
    val skipped: Segment?,
    val cues: List<app.pluto.core.Cue>,
    val captionsOn: Boolean,
) {
    fun cueTextFor(positionMs: Long): String? =
        if (captionsOn) TvPlayerExtrasLogic.activeCueText(cues, positionMs) else null
}

@Composable
private fun collectTvExtras(
    connection: PlayerConnection,
    watchModel: WatchModel,
    isLive: Boolean,
): TvExtrasSnapshot {
    val captions by watchModel.captions.collectAsState()
    val watchState by watchModel.state.collectAsState()
    val audioTracks by connection.audioTracks.collectAsState()
    val skipped by connection.skipped.collectAsState()
    val hasChapters = remember(watchState.page?.chapters) { watchState.page?.chapters.orEmpty().isNotEmpty() }
    val hasRelated = remember(watchState.related) { TvPlayerExtrasLogic.filterRelatedVideos(watchState.related).isNotEmpty() }
    val hasLiveChat = isLive || watchState.page?.chatToken != null
    val panels = remember(audioTracks.size, hasChapters, hasRelated, hasLiveChat) {
        TvPlayerExtrasLogic.availablePanels(
            hasAudioChoices = audioTracks.size > 1,
            hasChapters = hasChapters,
            hasRelated = hasRelated,
            hasComments = true,
            hasLiveChat = hasLiveChat,
        )
    }
    return TvExtrasSnapshot(panels, hasRelated, skipped, captions.cues, captions.selected != null)
}

@Composable
private fun TvAutoHideEffect(
    controlsVisible: Boolean,
    activePanel: TvPlayerPanel?,
    hideSignal: Int,
    overlay: TvOverlayState,
    onHide: () -> Unit,
) {
    LaunchedEffect(controlsVisible, activePanel, hideSignal, overlay.playWhenReady, overlay.buffering, overlay.ended, overlay.error) {
        if (activePanel?.staysOpen == true) return@LaunchedEffect
        val panelOpen = activePanel != null
        val playback = TvPlaybackConditions(
            playWhenReady = overlay.playWhenReady,
            buffering = overlay.buffering,
            ended = overlay.ended,
            hasError = overlay.error != null,
        )
        if (!TvPlayerExtrasLogic.shouldAutoHideExtras(controlsVisible, panelOpen, playback)) {
            return@LaunchedEffect
        }
        delay(TV_CONTROLS_AUTO_HIDE_MS)
        onHide()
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
    val durationMs = if (matching && rawDuration > 0L && rawDuration != C.TIME_UNSET) rawDuration else (video.durationSec ?: 0) * 1000L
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
private fun TvKeepScreenOn(active: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, active) {
        val wasKeptOn = view.keepScreenOn
        view.keepScreenOn = active
        onDispose { view.keepScreenOn = wasKeptOn }
    }
}

@Composable
private fun TvPlayerLifecycle(connection: PlayerConnection) {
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
                Lifecycle.Event.ON_START -> {
                    if (wasPlaying) {
                        wasPlaying = false
                        connection.play()
                    }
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
private fun TvVideoLayer(surfacePlayer: Player?, video: Video) {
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

class TvPlayerEffectActions(
    val showControls: () -> Unit,
    val seekBy: (Long) -> Unit,
    val onRetry: () -> Unit,
    val onOpenPanel: () -> Unit,
)

private fun dispatchTvPlayerEffect(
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

private fun mapTvPlayerKey(key: Key): TvPlayerKeyAction = when (key) {
    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.MediaPlayPause -> TvPlayerKeyAction.TOGGLE_PLAY
    Key.DirectionLeft, Key.MediaRewind -> TvPlayerKeyAction.SEEK_BACK
    Key.DirectionRight, Key.MediaFastForward -> TvPlayerKeyAction.SEEK_FORWARD
    Key.DirectionUp, Key.Menu, Key.Captions -> TvPlayerKeyAction.OPEN_PANEL
    Key.DirectionDown -> TvPlayerKeyAction.SHOW_CONTROLS
    Key.MediaPlay -> TvPlayerKeyAction.PLAY
    Key.MediaPause -> TvPlayerKeyAction.PAUSE
    else -> TvPlayerKeyAction.NONE
}
