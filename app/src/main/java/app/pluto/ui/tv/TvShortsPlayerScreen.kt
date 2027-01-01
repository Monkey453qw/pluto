package app.pluto.ui.tv

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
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
import app.pluto.core.model.Channel
import app.pluto.core.model.ShortInfo
import app.pluto.core.model.Video
import app.pluto.graph
import app.pluto.playback.PlayerConnection
import app.pluto.ui.components.RemoteImage
import app.pluto.ui.player.FramedVideo
import app.pluto.ui.player.WatchModel
import app.pluto.ui.theme.DarkIsland
import app.pluto.util.Thumbnails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val SHORT_POLL_MS = 250L
private val ShortPanels = listOf(TvPlayerPanel.QUALITY, TvPlayerPanel.CAPTIONS)

@Composable
fun TvShortsPlayerScreen(
    queue: List<Video>,
    startId: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cleanQueue = remember(queue) { shortQueue(queue) }
    if (cleanQueue.isEmpty()) {
        BackHandler(enabled = true, onBack = onBack)
        DarkIsland {
            Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                TvStateView(state = TvContentState.Empty("Nothing here yet."))
            }
        }
        return
    }
    TvShortsActivePlayer(queue = cleanQueue, startId = startId, onBack = onBack, modifier = modifier)
}

private data class TvShortsStageEnv(
    val graph: AppGraph,
    val connection: PlayerConnection,
    val watchModel: WatchModel,
    val rootRequester: FocusRequester,
)

@Composable
private fun TvShortsActivePlayer(
    queue: List<Video>,
    startId: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val graph = context.graph
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val rootRequester = remember { FocusRequester() }
    val connection = remember(context.applicationContext, graph) { PlayerConnection(context.applicationContext, graph) }
    val watchModel = remember(graph, connection) { WatchModel(graph, connection, scope) }

    var currentIndex by rememberSaveable(startId, queue.size) { mutableIntStateOf(TvShortsLogic.initialIndex(queue, startId)) }
    val safeIndex = currentIndex.coerceIn(0, queue.lastIndex)
    val currentShort = queue[safeIndex]
    var infoMap by remember { mutableStateOf<Map<String, ShortInfo>>(emptyMap()) }
    val recorded = remember { HashMap<String, Boolean>() }
    var overlayMode by remember { mutableStateOf(TvShortsOverlayMode.NONE) }
    var optionsPanel by remember { mutableStateOf(TvPlayerPanel.QUALITY) }
    var commentKeyboardOpen by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var notice by remember(currentShort.id) { mutableStateOf<String?>(null) }
    var positionMs by remember(currentShort.id) { mutableLongStateOf(0L) }
    val currentInfo = infoMap[currentShort.id]

    val likedIds by graph.library.likedIds.collectAsState()
    val dislikedIds by graph.library.dislikedIds.collectAsState()
    val watchLaterIds by graph.library.watchLaterIds.collectAsState()
    val subscribedIds by graph.library.subscribedIds.collectAsState()

    TvShortsLifecycle(connection = connection)
    TvShortsLoadEffects(graph, connection, watchModel, queue, safeIndex) { id, info -> infoMap = infoMap + (id to info) }
    LaunchedEffect(Unit) { runCatching { rootRequester.requestFocus() } }
    LaunchedEffect(currentShort.id, currentInfo?.title) {
        if (TvShortsLogic.shouldRecord(recorded, currentShort.id, currentInfo?.title)) {
            recorded[currentShort.id] = !currentInfo?.title.isNullOrBlank()
            recordTvShortShown(graph, currentShort.id, currentInfo)
        }
    }

    val playback = collectTvShortPlayback(connection, currentShort)
    LaunchedEffect(playback.surfacePlayer, muted) {
        playback.surfacePlayer?.volume = if (muted) 0f else 1f
    }
    TvShortsKeepScreenOn(TvPlayerLogic.shouldKeepScreenOn(playback.playWhenReady, playback.ended, playback.error != null))
    LaunchedEffect(connection, currentShort.id, playback.matchingCurrent) {
        if (!playback.matchingCurrent) return@LaunchedEffect
        while (true) {
            positionMs = connection.position().coerceAtLeast(0L)
            delay(SHORT_POLL_MS)
        }
    }

    val channelRef = currentInfo?.channel ?: currentShort.channel
    val display = TvShortDisplayState(
        video = currentShort,
        info = currentInfo,
        index = safeIndex,
        total = queue.size,
        positionMs = positionMs,
        durationMs = playback.durationMs,
        playWhenReady = playback.playWhenReady,
        buffering = playback.buffering,
        error = playback.error,
        muted = muted,
        liked = currentShort.id in likedIds,
        disliked = currentShort.id in dislikedIds,
        saved = currentShort.id in watchLaterIds,
        following = channelRef?.id?.let { it in subscribedIds } == true,
        notice = notice,
    )
    val closePanel: () -> Unit = {
        commentKeyboardOpen = false
        overlayMode = TvShortsOverlayMode.NONE
        runCatching { rootRequester.requestFocus() }
    }
    BackHandler(enabled = true) {
        when (TvShortsLogic.resolveOverlayBack(overlayMode, commentKeyboardOpen)) {
            TvShortsBackResult.CLOSE_KEYBOARD -> commentKeyboardOpen = false
            TvShortsBackResult.CLOSE_PANEL -> closePanel()
            TvShortsBackResult.EXIT -> onBack()
        }
    }
    val move: (TvShortsDirection) -> Unit = { dir ->
        val next = TvShortsLogic.nextIndex(safeIndex, queue.size, dir)
        if (next != safeIndex) {
            overlayMode = TvShortsOverlayMode.NONE
            commentKeyboardOpen = false
            currentIndex = next
        }
    }
    val actions = TvShortsOverlayActions(
        onRetry = { connection.retry() },
        onPrev = { move(TvShortsDirection.UP) },
        onNext = { move(TvShortsDirection.DOWN) },
        onTogglePlay = { if (display.error != null) connection.retry() else connection.togglePlay() },
        onToggleMute = { muted = !muted },
        onOpenMore = { overlayMode = TvShortsOverlayMode.OPTIONS },
        onOpenUpNext = { overlayMode = TvShortsOverlayMode.UP_NEXT },
        onLike = { graph.actions.toggleLike(currentShort) },
        onDislike = { graph.actions.toggleDislike(currentShort) },
        onSave = {
            val added = graph.actions.toggleWatchLater(currentShort)
            notice = if (added) "Saved to Watch later" else "Removed from Watch later"
        },
        onShare = {
            clipboard.setText(AnnotatedString(TvShortsLogic.shortUrl(currentShort.id)))
            notice = "Link copied"
        },
        onOpenComments = { overlayMode = TvShortsOverlayMode.COMMENTS },
        onToggleFollow = {
            val id = channelRef?.id ?: return@TvShortsOverlayActions
            graph.actions.toggleSubscribed(Channel(id, channelRef.name, channelRef.avatar, verified = channelRef.verified))
        },
    )
    TvShortsPlayerStage(
        env = TvShortsStageEnv(graph, connection, watchModel, rootRequester),
        display = display,
        surfacePlayer = playback.surfacePlayer,
        overlayMode = overlayMode,
        optionsPanel = optionsPanel,
        commentKeyboardOpen = commentKeyboardOpen,
        upNext = TvShortsLogic.upNextShorts(queue, safeIndex),
        actions = actions,
        onOptionsPanel = { optionsPanel = it },
        onKeyboardOpen = { commentKeyboardOpen = it },
        onSelectShort = { picked ->
            val targetIdx = queue.indexOfFirst { it.id == picked.id }
            if (targetIdx >= 0) {
                overlayMode = TvShortsOverlayMode.NONE
                currentIndex = targetIdx
            }
        },
        onClosePanel = closePanel,
        onMove = move,
        onSeekBy = { delta ->
            positionMs = TvShortsLogic.clampSeek(positionMs, delta, display.durationMs)
            connection.seekBy(delta)
        },
        modifier = modifier,
    )
}

@Composable
private fun TvShortsPlayerStage(
    env: TvShortsStageEnv,
    display: TvShortDisplayState,
    surfacePlayer: Player?,
    overlayMode: TvShortsOverlayMode,
    optionsPanel: TvPlayerPanel,
    commentKeyboardOpen: Boolean,
    upNext: List<Video>,
    actions: TvShortsOverlayActions,
    onOptionsPanel: (TvPlayerPanel) -> Unit,
    onKeyboardOpen: (Boolean) -> Unit,
    onSelectShort: (Video) -> Unit,
    onClosePanel: () -> Unit,
    onMove: (TvShortsDirection) -> Unit,
    onSeekBy: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var stageFocused by remember { mutableStateOf(false) }
    val panelOpen = overlayMode != TvShortsOverlayMode.NONE
    DarkIsland {
        Row(
            modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TvShortsSideRailIndicator()
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .focusRequester(env.rootRequester)
                    .onFocusChanged { stageFocused = it.isFocused }
                    .onPreviewKeyEvent { event ->
                        if (panelOpen || !stageFocused || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        dispatchShortKey(TvShortKeyEnv(env.connection, onMove, onSeekBy, actions.onOpenMore), mapTvShortsKey(event.key), display.error != null)
                    }
                    .focusable(),
            ) {
                val pageTransition = TvStyle.pageTransition()
                AnimatedContent(
                    targetState = display.video,
                    transitionSpec = { pageTransition },
                    label = "tvShortVideo",
                    modifier = Modifier.fillMaxSize(),
                ) { shownShort ->
                    TvShortVideoLayer(surfacePlayer = surfacePlayer, video = shownShort)
                }
                TvShortsOverlay(state = display, panelOpen = panelOpen, actions = actions)
            }
            when (overlayMode) {
                TvShortsOverlayMode.COMMENTS -> TvShortsCommentsPanel(
                    graph = env.graph,
                    watchModel = env.watchModel,
                    shortId = display.video.id,
                    info = display.info,
                    keyboardOpen = commentKeyboardOpen,
                    onKeyboardOpen = onKeyboardOpen,
                    onClose = onClosePanel,
                )
                TvShortsOverlayMode.UP_NEXT -> TvShortsUpNextPanel(
                    items = upNext,
                    onSelectShort = onSelectShort,
                    onClose = onClosePanel,
                )
                TvShortsOverlayMode.OPTIONS -> TvSidePanel(
                    panels = ShortPanels,
                    activePanel = optionsPanel,
                    focusFirstItem = true,
                    onFirstItemFocused = {},
                    onSelectPanel = onOptionsPanel,
                    onClose = onClosePanel,
                    onUserActivity = {},
                    graph = env.graph,
                    connection = env.connection,
                    watchModel = env.watchModel,
                    currentVideo = display.video,
                    positionMs = display.positionMs,
                    onPlayRelated = {},
                )
                TvShortsOverlayMode.NONE -> Unit
            }
        }
    }
}

@Composable
private fun TvShortsLoadEffects(
    graph: AppGraph,
    connection: PlayerConnection,
    watchModel: WatchModel,
    queue: List<Video>,
    index: Int,
    onInfoLoaded: (String, ShortInfo) -> Unit,
) {
    val active = queue[index]
    LaunchedEffect(connection, watchModel, active.id) {
        connection.playVideo(active)
        if (watchModel.state.value.video?.id != active.id) watchModel.load(active)
        val info = withContext(Dispatchers.IO) { runCatching { graph.yt.shortInfo(active.id) }.getOrNull() }
        if (info != null) onInfoLoaded(active.id, info)
        queue.drop(index + 1).take(2).forEach { next ->
            val prefetched = withContext(Dispatchers.IO) { runCatching { graph.yt.shortInfo(next.id) }.getOrNull() }
            if (prefetched != null) onInfoLoaded(next.id, prefetched)
        }
    }
}

private data class TvShortPlayback(
    val matchingCurrent: Boolean,
    val surfacePlayer: Player?,
    val durationMs: Long,
    val playWhenReady: Boolean,
    val buffering: Boolean,
    val ended: Boolean,
    val error: String?,
)

@Composable
private fun collectTvShortPlayback(connection: PlayerConnection, video: Video): TvShortPlayback {
    val current by connection.current.collectAsState()
    val isPlaying by connection.isPlaying.collectAsState()
    val playWhenReady by connection.playWhenReady.collectAsState()
    val buffering by connection.buffering.collectAsState()
    val ended by connection.ended.collectAsState()
    val rawDuration by connection.duration.collectAsState()
    val error by connection.error.collectAsState()
    val surfacePlayer by connection.surfacePlayer.collectAsState()
    val matching = current?.id == video.id
    val durationMs = if (matching && rawDuration > 0L && rawDuration != C.TIME_UNSET) rawDuration else (video.durationSec ?: 0) * 1000L
    return TvShortPlayback(matching, surfacePlayer, durationMs, matching && playWhenReady, !matching || (buffering && !isPlaying), matching && ended, if (matching) error else null)
}

@OptIn(UnstableApi::class)
@Composable
private fun TvShortVideoLayer(surfacePlayer: Player?, video: Video) {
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
                shutter = { TvShortPoster(video) },
            )
            if (framed?.id != video.id) TvShortPoster(video)
        } else {
            TvShortPoster(video)
        }
    }
}

@Composable
private fun TvShortPoster(video: Video) {
    RemoteImage(url = Thumbnails.frame(video.id, 720), modifier = Modifier.fillMaxSize(), shape = RoundedCornerShape(0.dp), border = false)
}

@Composable
private fun TvShortsKeepScreenOn(active: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, active) {
        val wasKeptOn = view.keepScreenOn
        view.keepScreenOn = active
        onDispose { view.keepScreenOn = wasKeptOn }
    }
}

@Composable
private fun TvShortsLifecycle(connection: PlayerConnection) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(connection, lifecycleOwner) {
        connection.connect()
        connection.setVideoVisible(true)
        var wasPlaying = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> { wasPlaying = connection.playWhenReady.value; connection.pause() }
                Lifecycle.Event.ON_START -> if (wasPlaying) { wasPlaying = false; connection.play() }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer); connection.pause(); connection.dispose() }
    }
}

private class TvShortKeyEnv(
    val connection: PlayerConnection,
    val onMove: (TvShortsDirection) -> Unit,
    val onSeekBy: (Long) -> Unit,
    val onOpenPanel: () -> Unit,
)

private fun dispatchShortKey(env: TvShortKeyEnv, action: TvShortsKeyAction, hasError: Boolean): Boolean = when (action) {
    TvShortsKeyAction.PREV -> { env.onMove(TvShortsDirection.UP); true }
    TvShortsKeyAction.NEXT -> { env.onMove(TvShortsDirection.DOWN); true }
    TvShortsKeyAction.TOGGLE_PLAY -> {
        if (hasError) env.connection.retry() else env.connection.togglePlay()
        true
    }
    TvShortsKeyAction.PLAY -> { env.connection.play(); true }
    TvShortsKeyAction.PAUSE -> { env.connection.pause(); true }
    TvShortsKeyAction.SEEK_BACK -> { env.onSeekBy(-TV_SHORT_SEEK_STEP_MS); true }
    TvShortsKeyAction.SEEK_FORWARD -> { env.onSeekBy(TV_SHORT_SEEK_STEP_MS); true }
    TvShortsKeyAction.OPEN_PANEL -> { env.onOpenPanel(); true }
    TvShortsKeyAction.NONE -> false
}

private fun mapTvShortsKey(key: Key): TvShortsKeyAction = when (key) {
    Key.DirectionUp -> TvShortsKeyAction.PREV
    Key.DirectionDown -> TvShortsKeyAction.NEXT
    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.MediaPlayPause -> TvShortsKeyAction.TOGGLE_PLAY
    Key.DirectionLeft, Key.MediaRewind -> TvShortsKeyAction.SEEK_BACK
    Key.DirectionRight, Key.MediaFastForward -> TvShortsKeyAction.SEEK_FORWARD
    Key.MediaPlay -> TvShortsKeyAction.PLAY
    Key.MediaPause -> TvShortsKeyAction.PAUSE
    Key.Menu, Key.Captions -> TvShortsKeyAction.OPEN_PANEL
    else -> TvShortsKeyAction.NONE
}
