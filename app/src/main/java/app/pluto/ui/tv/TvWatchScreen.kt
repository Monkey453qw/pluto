package app.pluto.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import app.pluto.AppGraph
import app.pluto.core.extras.Segment
import app.pluto.core.model.Video
import app.pluto.graph
import app.pluto.playback.PlayerConnection
import app.pluto.ui.components.LandscapeAmbient
import app.pluto.ui.player.WatchModel
import app.pluto.ui.player.WatchState
import app.pluto.ui.player.speedLabel
import app.pluto.ui.theme.DarkIsland
import app.pluto.util.Thumbnails
import app.pluto.watchtogether.WatchRoomState
import kotlinx.coroutines.delay

private const val POSITION_POLL_MS = 250L
private val WatchMarginH = 36.dp
private val WatchMarginV = 20.dp
private val NarrowPanelWidth = 400.dp

private class TvWatchSession(
    video: Video,
    val graph: AppGraph,
    val connection: PlayerConnection,
    val watchModel: WatchModel,
    val watchRoom: WatchRoomState,
) {
    val playerRequester = FocusRequester()
    val rightPanelRequester = FocusRequester()
    var activeVideo by mutableStateOf(video)
    var activeShort by mutableStateOf<Pair<Video, List<Video>>?>(null)
    var fullscreen by mutableStateOf(false)
    var rightTab by mutableStateOf(TvWatchRightTab.NEXT)
    var rightOverlayOpen by mutableStateOf(false)
    var activeSettingsPane by mutableStateOf<TvSettingsSubPane?>(null)
    var searchKeyboardOpen by mutableStateOf(false)
    var controlsVisible by mutableStateOf(true)
    var locked by mutableStateOf(false)
    var hideSignal by mutableIntStateOf(0)

    fun showControls() {
        controlsVisible = true
        hideSignal++
    }

    fun openSettings(pane: TvSettingsSubPane) {
        watchModel.wantExtras()
        showControls()
        activeSettingsPane = pane
    }

    fun playRelated(next: Video, related: List<app.pluto.core.model.Item>) {
        activeSettingsPane = null
        rightOverlayOpen = false
        searchKeyboardOpen = false
        locked = false
        if (next.isShort) {
            connection.pause()
            activeShort = next to shortQueue(related.filterIsInstance<Video>())
        } else {
            activeVideo = next
            rightTab = TvWatchRightTab.NEXT
            showControls()
        }
    }

    fun handleBack(hasError: Boolean, onExit: () -> Unit) {
        if (locked) {
            locked = false
            showControls()
            return
        }
        val action = TvWatchLogic.resolveBack(
            TvWatchBackInput(
                sheetOpen = activeSettingsPane != null,
                keyboardOpen = searchKeyboardOpen,
                rightOverlayOpen = rightOverlayOpen,
                fullscreen = fullscreen,
                controlsVisible = controlsVisible,
                hasError = hasError,
            ),
        )
        when (action) {
            TvWatchBackMode.CLOSE_SHEET -> closeSettingsStep()
            TvWatchBackMode.CLOSE_KEYBOARD -> searchKeyboardOpen = false
            TvWatchBackMode.CLOSE_RIGHT_OVERLAY -> closeRightOverlay()
            TvWatchBackMode.SHOW_CONTROLS -> showControls()
            TvWatchBackMode.EXIT_FULLSCREEN -> {
                fullscreen = false
                showControls()
                runCatching { playerRequester.requestFocus() }
            }
            TvWatchBackMode.EXIT -> onExit()
        }
    }

    private fun closeSettingsStep() {
        activeSettingsPane = if (activeSettingsPane != TvSettingsSubPane.HOME) TvSettingsSubPane.HOME else null
        if (activeSettingsPane == null) runCatching { playerRequester.requestFocus() }
    }

    fun closeRightOverlay() {
        rightOverlayOpen = false
        runCatching { playerRequester.requestFocus() }
    }
}

@Composable
fun TvWatchScreen(
    video: Video,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val graph = context.graph
    val scope = rememberCoroutineScope()
    val connection = remember(context.applicationContext, graph) { PlayerConnection(context.applicationContext, graph) }
    val watchModel = remember(graph, connection) { WatchModel(graph, connection, scope) }
    val watchRoom = remember(graph, connection) { WatchRoomState(graph, connection) }
    val session = remember(video.id, graph, connection, watchModel, watchRoom) {
        TvWatchSession(video, graph, connection, watchModel, watchRoom)
    }

    TvPlayerLifecycle(connection = connection)
    DisposableEffect(watchModel, watchRoom) {
        onDispose {
            watchModel.chat.stop()
            watchRoom.dispose()
        }
    }
    LaunchedEffect(connection, watchModel, session.activeVideo.id) {
        connection.playVideo(session.activeVideo)
        if (watchModel.state.value.video?.id != session.activeVideo.id) watchModel.load(session.activeVideo)
        runCatching { session.playerRequester.requestFocus() }
    }

    TvWatchScreenContent(session = session, onBack = onBack)
}

@Composable
private fun TvWatchScreenContent(
    session: TvWatchSession,
    onBack: () -> Unit,
) {
    val activeVideo = session.activeVideo
    val initialPos = remember(activeVideo.id) { session.graph.library.position(activeVideo.id) ?: 0L }
    val playback = collectTvPlaybackState(session.connection, activeVideo, initialPos)
    val watchState by session.watchModel.state.collectAsState()
    val captions by session.watchModel.captions.collectAsState()
    val settings by session.graph.settings.state.collectAsState()
    val speed by session.connection.speed.collectAsState()
    val chosenHeight by session.connection.heightOverride.collectAsState()
    val audioOnly by session.connection.audioOnly.collectAsState()
    val skipped by session.connection.skipped.collectAsState()
    val videoSize by session.connection.videoSize.collectAsState()
    val repeat by session.connection.repeat.collectAsState()
    val metered by session.graph.network.metered.collectAsState()
    val adaptiveHeight = rememberTvAdaptiveHeight(session.graph, session.connection, activeVideo.id, chosenHeight, videoSize)
    val adaptingText = TvWatchLogic.adaptingStatusLine(
        adaptive = session.connection.currentAdaptive() && !audioOnly,
        maxHeight = session.graph.settings.videoHeight(metered),
    )

    var positionMs by remember(activeVideo.id) { mutableLongStateOf(initialPos) }
    var bufferedMs by remember(activeVideo.id) { mutableLongStateOf(initialPos) }
    val hasLiveChat = playback.isLive || watchState.page?.chatToken != null
    val hasRelated = remember(watchState.related) { TvPlayerExtrasLogic.filterRelatedVideos(watchState.related).isNotEmpty() }
    val cueText = if (captions.selected != null) TvPlayerExtrasLogic.activeCueText(captions.cues, positionMs) else null
    val overlay = playback.toOverlay(
        positionMs = positionMs,
        bufferedMs = bufferedMs,
        chrome = TvOverlayChrome(
            controlsVisible = session.controlsVisible || !session.fullscreen,
            speedText = speedLabel(speed),
            qualityText = TvWatchLogic.qualityChipLabel(chosenHeight, adaptiveHeight, audioOnly, playback.isLive),
            captionsOn = captions.selected != null,
            fullscreen = session.fullscreen,
        ),
        repeatOn = repeat == Player.REPEAT_MODE_ONE,
        locked = session.locked,
        adaptingText = adaptingText,
    )

    TvKeepScreenOn(active = TvPlayerLogic.shouldKeepScreenOn(overlay.playWhenReady, overlay.ended, overlay.error != null))
    TvWatchPlaybackEffects(
        session = session,
        activeVideoId = activeVideo.id,
        matchingCurrent = playback.matchingCurrent,
        hasRelated = hasRelated,
        overlay = overlay,
        onPosition = { pos, buf -> positionMs = pos; bufferedMs = buf },
    )
    BackHandler(enabled = session.activeShort == null) {
        session.handleBack(hasError = overlay.error != null, onExit = onBack)
    }

    val seekBy: (Long) -> Unit = { deltaMs ->
        session.showControls()
        positionMs = TvPlayerLogic.clampSeek(positionMs, deltaMs, overlay.progress.durationMs)
        session.connection.seekBy(deltaMs)
    }
    val onRetry: () -> Unit = { session.showControls(); session.connection.retry() }
    val ctx = LocalContext.current

    DarkIsland {
        BoxWithConstraints(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            if (settings.ambientLight && !audioOnly) {
                LandscapeAmbient(Thumbnails.of(activeVideo, 320), Modifier.fillMaxSize())
            }
            val wide = TvWatchLogic.isWideWatchLayout(maxWidth.value.toInt(), maxHeight.value.toInt())
            val blocked = session.activeShort != null || session.activeSettingsPane != null || session.rightOverlayOpen
            val onPip: () -> Unit = {
                val act = ctx.unwrapWatchActivity()
                if (act != null) app.pluto.ui.player.enterPip(act, videoSize)
            }
            val playerBox: @Composable (Modifier) -> Unit = { mod ->
                TvWatchVideoBox(
                    overlay = overlay,
                    surfacePlayer = playback.surfacePlayer,
                    cueText = cueText,
                    skipped = skipped,
                    chipActions = buildChipActions(session, hasLiveChat, onPip),
                    playerRequester = session.playerRequester,
                    blocked = blocked,
                    onTogglePlay = { session.showControls(); session.connection.togglePlay() },
                    onRetry = onRetry,
                    onUndoSkip = { session.showControls(); session.connection.undoSkip() },
                    onKeyEvent = { key -> handleWatchKey(session, key, overlay.error != null, seekBy, onRetry) },
                    modifier = mod,
                )
            }
            if (session.fullscreen) {
                playerBox(Modifier.fillMaxSize())
            } else {
                TvWatchInlineLayout(wide, blocked, session, watchState, overlay, hasLiveChat, playerBox)
            }
            TvWatchOverlaysHost(wide, session, watchState, overlay.progress.durationMs, overlay.ended, positionMs)
        }
    }
}

@Composable
private fun TvWatchPlaybackEffects(
    session: TvWatchSession,
    activeVideoId: String,
    matchingCurrent: Boolean,
    hasRelated: Boolean,
    overlay: TvOverlayState,
    onPosition: (Long, Long) -> Unit,
) {
    LaunchedEffect(session.connection, activeVideoId, matchingCurrent) {
        if (!matchingCurrent) return@LaunchedEffect
        while (true) {
            val pos = session.connection.position().coerceAtLeast(0L)
            val buf = session.connection.bufferedPosition().coerceAtLeast(pos)
            onPosition(pos, buf)
            delay(POSITION_POLL_MS)
        }
    }
    LaunchedEffect(overlay.ended, hasRelated) {
        if (overlay.ended && hasRelated) {
            session.rightTab = TvWatchRightTab.NEXT
            session.showControls()
            session.fullscreen = false
            session.locked = false
            runCatching { session.rightPanelRequester.requestFocus() }
        }
    }
    TvAutoHideEffect(session.controlsVisible, session.fullscreen, session.activeSettingsPane != null || session.locked, session.hideSignal, overlay) {
        session.controlsVisible = false
    }
}

private fun handleWatchKey(
    session: TvWatchSession,
    key: Key,
    hasError: Boolean,
    seekBy: (Long) -> Unit,
    onRetry: () -> Unit,
): Boolean {
    if (session.locked) return false
    val effect = TvPlayerLogic.resolveAction(mapTvPlayerKey(key), hasError)
    return dispatchTvPlayerEffect(
        effect = effect,
        connection = session.connection,
        actions = TvPlayerEffectActions(
            showControls = session::showControls,
            seekBy = seekBy,
            onRetry = onRetry,
            onOpenPanel = { session.openSettings(TvSettingsSubPane.HOME) },
        ),
    )
}

private fun buildChipActions(
    session: TvWatchSession,
    hasLiveChat: Boolean,
    onPip: () -> Unit,
): TvOverlayChipActions = TvOverlayChipActions(
    onOpenSpeed = { session.openSettings(TvSettingsSubPane.SPEED) },
    onOpenQuality = { session.openSettings(TvSettingsSubPane.QUALITY) },
    onOpenCaptions = { session.openSettings(TvSettingsSubPane.CAPTIONS) },
    onToggleFullscreen = {
        session.fullscreen = !session.fullscreen
        if (!session.fullscreen) session.locked = false
        session.showControls()
    },
    onOpenSettings = { session.openSettings(TvSettingsSubPane.HOME) },
    onOpenComments = if (session.fullscreen) {
        { session.fullscreen = false; session.locked = false; session.rightTab = TvWatchRightTab.COMMENTS; session.rightOverlayOpen = true }
    } else null,
    onOpenChat = if (session.fullscreen && hasLiveChat) {
        { session.fullscreen = false; session.locked = false; session.rightTab = TvWatchRightTab.CHAT; session.rightOverlayOpen = true }
    } else null,
    onPrevious = if (session.fullscreen) { { session.showControls(); session.connection.previous() } } else null,
    onNext = if (session.fullscreen) { { session.showControls(); session.connection.next() } } else null,
    onToggleRepeat = if (session.fullscreen) { { session.showControls(); session.connection.toggleLoop() } } else null,
    onPip = if (session.fullscreen) onPip else null,
    onToggleLock = if (session.fullscreen) { { session.locked = !session.locked; session.showControls() } } else null,
)

private tailrec fun android.content.Context.unwrapWatchActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.unwrapWatchActivity()
    else -> null
}

@Composable
private fun TvWatchInlineLayout(
    wide: Boolean,
    blocked: Boolean,
    session: TvWatchSession,
    watchState: WatchState,
    overlay: TvOverlayState,
    hasLiveChat: Boolean,
    playerBox: @Composable (Modifier) -> Unit,
) {
    val shownVideo = watchState.video?.takeIf { it.id == session.activeVideo.id } ?: session.activeVideo
    val rightTabs = remember(hasLiveChat) { TvWatchLogic.rightTabs(hasLiveChat) }
    val openRightTab: (TvWatchRightTab) -> Unit = { tab ->
        session.rightTab = tab
        if (wide) runCatching { session.rightPanelRequester.requestFocus() } else session.rightOverlayOpen = true
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .let { if (blocked) it.focusProperties { canFocus = false } else it }
            .padding(horizontal = WatchMarginH, vertical = WatchMarginV),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(if (wide) 0.63f else 1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            playerBox(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(TvStyle.panelShape()))
            TvWatchDetailsSection(
                graph = session.graph,
                video = shownVideo,
                watchState = watchState,
                callbacks = TvWatchDetailsCallbacks(
                    onOpenComments = { openRightTab(TvWatchRightTab.COMMENTS) },
                    onOpenChat = if (hasLiveChat) { { openRightTab(TvWatchRightTab.CHAT) } } else null,
                    onOpenSettings = { session.openSettings(TvSettingsSubPane.HOME) },
                ),
            )
        }
        if (wide) {
            TvWatchRightPanel(
                activeTab = session.rightTab,
                tabs = rightTabs,
                onSelectTab = { session.rightTab = it },
                watchModel = session.watchModel,
                watchState = watchState,
                currentVideo = shownVideo,
                durationMs = overlay.progress.durationMs,
                ended = overlay.ended,
                searchKeyboardOpen = session.searchKeyboardOpen,
                onSearchKeyboardOpen = { session.searchKeyboardOpen = it },
                onPlayRelated = { session.playRelated(it, watchState.related) },
                focusRequester = session.rightPanelRequester,
                modifier = Modifier.weight(0.37f).fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun BoxScope.TvWatchOverlaysHost(
    wide: Boolean,
    session: TvWatchSession,
    watchState: WatchState,
    durationMs: Long,
    ended: Boolean,
    positionMs: Long,
) {
    val shownVideo = watchState.video?.takeIf { it.id == session.activeVideo.id } ?: session.activeVideo
    val hasLiveChat = shownVideo.isLive || watchState.page?.chatToken != null
    val rightTabs = remember(hasLiveChat) { TvWatchLogic.rightTabs(hasLiveChat) }

    if (narrowOverlayAllowed(wide, session)) {
        TvWatchRightPanel(
            activeTab = session.rightTab,
            tabs = rightTabs,
            onSelectTab = { session.rightTab = it },
            watchModel = session.watchModel,
            watchState = watchState,
            currentVideo = shownVideo,
            durationMs = durationMs,
            ended = ended,
            searchKeyboardOpen = session.searchKeyboardOpen,
            onSearchKeyboardOpen = { session.searchKeyboardOpen = it },
            onPlayRelated = { session.playRelated(it, watchState.related) },
            focusRequester = session.rightPanelRequester,
            autoFocus = true,
            onClose = { session.closeRightOverlay() },
            modifier = Modifier.align(Alignment.CenterEnd).width(NarrowPanelWidth).padding(WatchMarginV),
        )
    }

    session.activeSettingsPane?.let { pane ->
        TvWatchSettingsSheet(
            pane = pane,
            onSelectPane = { session.activeSettingsPane = it },
            onClose = {
                session.activeSettingsPane = null
                runCatching { session.playerRequester.requestFocus() }
            },
            graph = session.graph,
            connection = session.connection,
            watchModel = session.watchModel,
            watchRoom = session.watchRoom,
            currentVideo = shownVideo,
            positionMs = positionMs,
            modifier = Modifier.align(Alignment.CenterEnd).padding(horizontal = WatchMarginH, vertical = WatchMarginV),
        )
    }

    session.activeShort?.let { (startShort, queue) ->
        TvShortsPlayerScreen(
            queue = TvShortsLogic.buildQueueFromStart(startShort, queue),
            startId = startShort.id,
            onBack = {
                session.activeShort = null
                runCatching { session.playerRequester.requestFocus() }
            },
        )
    }
}

@Composable
private fun TvWatchVideoBox(
    overlay: TvOverlayState,
    surfacePlayer: Player?,
    cueText: String?,
    skipped: Segment?,
    chipActions: TvOverlayChipActions,
    playerRequester: FocusRequester,
    blocked: Boolean,
    onTogglePlay: () -> Unit,
    onRetry: () -> Unit,
    onUndoSkip: () -> Unit,
    onKeyEvent: (Key) -> Boolean,
    modifier: Modifier = Modifier,
) {
    var boxFocused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .let { if (blocked) it.focusProperties { canFocus = false } else it }
            .background(MaterialTheme.colorScheme.scrim)
            .focusRequester(playerRequester)
            .onFocusChanged { boxFocused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (blocked || !boxFocused || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                onKeyEvent(event.key)
            }
            .focusable(),
    ) {
        TvVideoLayer(surfacePlayer = surfacePlayer, video = overlay.video)
        TvPlayerOverlay(
            state = overlay,
            onTogglePlay = onTogglePlay,
            onRetry = onRetry,
            chipActions = chipActions,
        )
        TvCaptionLine(
            text = cueText,
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = 72.dp),
        )
        skipped?.let { segment ->
            TvSponsorSkippedPill(
                segment = segment,
                onUndo = onUndoSkip,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = 72.dp),
            )
        }
    }
}

/** The narrow right overlay shows only when no settings sheet, Shorts player or fullscreen covers it. */
private fun narrowOverlayAllowed(wide: Boolean, session: TvWatchSession): Boolean {
    if (wide || session.fullscreen || !session.rightOverlayOpen) return false
    return session.activeSettingsPane == null && session.activeShort == null
}
