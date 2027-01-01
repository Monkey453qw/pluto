package app.pluto.ui.tv

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import app.pluto.core.model.Video
import app.pluto.ui.theme.DarkIsland
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.player.PlayerPlaybackSnapshot
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.watchprogress.WatchProgressPlaybackSession
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.delay

private const val MOVIE_POLL_MS = 250L
private const val PROGRESS_SAVE_MS = 5_000L

data class TvMoviePlaybackRequest(
    val preview: TvMovieCardItem,
    val meta: MetaDetails?,
    val stream: StreamItem,
    val startPositionMs: Long,
)

@Composable
fun TvMoviePlayerScreen(
    request: TvMoviePlaybackRequest,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ytId = request.stream.youTubeIdToResolve
    if (ytId != null) {
        val title = request.meta?.name ?: request.preview.title
        TvWatchScreen(
            video = Video(id = ytId, title = title, thumbnail = request.preview.backdrop ?: request.preview.poster),
            onBack = onBack,
        )
        return
    }
    val url = request.stream.playableDirectUrl
    if (url == null) {
        BackHandler(enabled = true, onBack = onBack)
        DarkIsland {
            Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                TvStateView(state = TvContentState.Error("Unable to play this stream.", onRetry = onBack))
            }
        }
        return
    }
    TvDirectMoviePlayer(request = request, url = url, onBack = onBack, modifier = modifier)
}

@OptIn(UnstableApi::class)
@Composable
private fun TvDirectMoviePlayer(
    request: TvMoviePlaybackRequest,
    url: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val rootRequester = remember { FocusRequester() }
    val headers = request.stream.behaviorHints.proxyHeaders?.request.orEmpty()
    val player = remember(url, headers) { buildMovieExoPlayer(context, headers) }
    val session = remember(request.preview.id, request.stream.url) { buildProgressSession(request, url) }
    val playbackState = remember(url) { MoviePlaybackState(request.startPositionMs.coerceAtLeast(0L)) }

    MoviePlayerBindEffects(player = player, url = url, session = session, state = playbackState)
    MovieLifecyclePause(player = player, onPause = { saveMovieSnapshot(player, session, playbackState, false) })
    LaunchedEffect(Unit) { runCatching { rootRequester.requestFocus() } }
    LaunchedEffect(playbackState.controlsVisible, playbackState.playWhenReady, playbackState.buffering, playbackState.ended, playbackState.error, playbackState.hideSignal) {
        val shouldHide = TvPlayerLogic.shouldAutoHide(
            controlsVisible = playbackState.controlsVisible,
            playWhenReady = playbackState.playWhenReady,
            buffering = playbackState.buffering,
            ended = playbackState.ended,
            hasError = playbackState.error != null,
        )
        if (!shouldHide) return@LaunchedEffect
        delay(TV_CONTROLS_AUTO_HIDE_MS)
        playbackState.controlsVisible = false
    }
    BackHandler(enabled = true) {
        when (TvPlayerLogic.resolveBack(playbackState.controlsVisible, playbackState.error != null)) {
            TvPlayerBackAction.SHOW_CONTROLS -> playbackState.showControls()
            TvPlayerBackAction.EXIT -> onBack()
        }
    }

    val togglePlay: () -> Unit = { toggleMoviePlay(player, playbackState) }
    val retry: () -> Unit = {
        playbackState.error = null
        playbackState.buffering = true
        player.prepare()
        player.play()
    }
    val seekBy: (Long) -> Unit = { delta ->
        val target = TvPlayerLogic.clampSeek(player.currentPosition.coerceAtLeast(0L), delta, playbackState.durationMs)
        player.seekTo(target)
        playbackState.positionMs = target
    }
    val overlayState = TvOverlayState(
        video = Video(id = request.preview.id, title = request.meta?.name ?: request.preview.title),
        progress = TvPlayerProgress(playbackState.positionMs, playbackState.bufferedMs, playbackState.durationMs),
        isLive = false,
        playWhenReady = playbackState.playWhenReady,
        buffering = playbackState.buffering,
        ended = playbackState.ended,
        error = playbackState.error,
        controlsVisible = playbackState.controlsVisible,
    )

    DarkIsland {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .focusRequester(rootRequester)
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val action = mapMovieKey(event.key)
                    if (action == TvPlayerKeyAction.NONE) return@onPreviewKeyEvent false
                    playbackState.showControls()
                    applyMovieKeyEffect(TvPlayerLogic.resolveAction(action, playbackState.error != null), togglePlay, retry, seekBy)
                    true
                },
        ) {
            ContentFrame(player = player, surfaceType = SURFACE_TYPE_TEXTURE_VIEW, modifier = Modifier.fillMaxSize())
            TvPlayerOverlay(state = overlayState, onTogglePlay = togglePlay, onRetry = retry)
        }
    }
}

private class MoviePlaybackState(initialPosMs: Long) {
    var positionMs by mutableLongStateOf(initialPosMs)
    var bufferedMs by mutableLongStateOf(initialPosMs)
    var durationMs by mutableLongStateOf(0L)
    var playWhenReady by mutableStateOf(true)
    var buffering by mutableStateOf(true)
    var ended by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var controlsVisible by mutableStateOf(true)
    var hideSignal by mutableIntStateOf(0)

    fun showControls() {
        controlsVisible = true
        hideSignal++
    }
}

@Composable
private fun MoviePlayerBindEffects(
    player: ExoPlayer,
    url: String,
    session: WatchProgressPlaybackSession,
    state: MoviePlaybackState,
) {
    val view = LocalView.current
    val keepOn = TvPlayerLogic.shouldKeepScreenOn(state.playWhenReady, state.ended, state.error != null)
    DisposableEffect(view, keepOn) {
        val was = view.keepScreenOn
        view.keepScreenOn = keepOn
        onDispose { view.keepScreenOn = was }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                state.buffering = playbackState == Player.STATE_BUFFERING
                state.ended = playbackState == Player.STATE_ENDED
                if (state.ended) saveMovieSnapshot(player, session, state, true)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                state.playWhenReady = player.playWhenReady
                if (!isPlaying) saveMovieSnapshot(player, session, state, state.ended)
            }

            override fun onPlayerError(err: PlaybackException) {
                state.error = err.localizedMessage ?: "Unable to play this stream."
                state.buffering = false
            }
        }
        player.addListener(listener)
        player.setMediaItem(MediaItem.fromUri(url))
        if (state.positionMs > 0L) player.seekTo(state.positionMs)
        player.playWhenReady = true
        player.prepare()
        onDispose {
            saveMovieSnapshot(player, session, state, player.playbackState == Player.STATE_ENDED)
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(player, url) {
        var elapsedSinceSave = 0L
        while (true) {
            state.positionMs = player.currentPosition.coerceAtLeast(0L)
            state.bufferedMs = player.bufferedPosition.coerceAtLeast(state.positionMs)
            state.durationMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: state.durationMs
            elapsedSinceSave += MOVIE_POLL_MS
            if (elapsedSinceSave >= PROGRESS_SAVE_MS && player.isPlaying) {
                saveMovieSnapshot(player, session, state, false)
                elapsedSinceSave = 0L
            }
            delay(MOVIE_POLL_MS)
        }
    }
}

@OptIn(UnstableApi::class)
private fun buildMovieExoPlayer(
    context: android.content.Context,
    headers: Map<String, String>,
): ExoPlayer {
    val dataSource = DefaultHttpDataSource.Factory().apply {
        if (headers.isNotEmpty()) setDefaultRequestProperties(headers)
    }
    return ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
        .build()
}

private fun toggleMoviePlay(player: ExoPlayer, state: MoviePlaybackState) {
    when {
        player.playbackState == Player.STATE_ENDED -> { player.seekTo(0L); player.play() }
        player.playWhenReady -> player.pause()
        else -> player.play()
    }
    state.playWhenReady = player.playWhenReady
}

private fun saveMovieSnapshot(
    player: ExoPlayer,
    session: WatchProgressPlaybackSession,
    state: MoviePlaybackState,
    isEnded: Boolean,
) {
    val pos = player.currentPosition.coerceAtLeast(0L)
    val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: state.durationMs
    persistMovieProgress(session, pos, dur, player.isPlaying, isEnded)
}

@Composable
private fun MovieLifecyclePause(player: ExoPlayer, onPause: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, player) {
        var wasPlaying = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    wasPlaying = player.playWhenReady
                    player.pause()
                    onPause()
                }
                Lifecycle.Event.ON_START -> {
                    if (wasPlaying) {
                        wasPlaying = false
                        player.play()
                    }
                }
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

private fun applyMovieKeyEffect(
    effect: TvPlayerActionEffect,
    onToggle: () -> Unit,
    onRetry: () -> Unit,
    onSeek: (Long) -> Unit,
) {
    when (effect) {
        TvPlayerActionEffect.TOGGLE_PLAY -> onToggle()
        TvPlayerActionEffect.RETRY -> onRetry()
        TvPlayerActionEffect.SEEK_BACK -> onSeek(-TV_SEEK_STEP_MS)
        TvPlayerActionEffect.SEEK_FORWARD -> onSeek(TV_SEEK_STEP_MS)
        TvPlayerActionEffect.PLAY,
        TvPlayerActionEffect.PAUSE -> onToggle()
        TvPlayerActionEffect.OPEN_PANEL,
        TvPlayerActionEffect.SHOW_ONLY,
        TvPlayerActionEffect.IGNORE -> Unit
    }
}

private fun mapMovieKey(key: Key): TvPlayerKeyAction = when (key) {
    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.MediaPlayPause -> TvPlayerKeyAction.TOGGLE_PLAY
    Key.DirectionLeft, Key.MediaRewind -> TvPlayerKeyAction.SEEK_BACK
    Key.DirectionRight, Key.MediaFastForward -> TvPlayerKeyAction.SEEK_FORWARD
    Key.MediaPlay -> TvPlayerKeyAction.PLAY
    Key.MediaPause -> TvPlayerKeyAction.PAUSE
    Key.DirectionUp, Key.DirectionDown -> TvPlayerKeyAction.SHOW_CONTROLS
    else -> TvPlayerKeyAction.NONE
}

private fun buildProgressSession(request: TvMoviePlaybackRequest, url: String): WatchProgressPlaybackSession {
    val meta = request.meta
    val videoId = meta?.defaultVideoId ?: request.preview.id
    return WatchProgressPlaybackSession(
        profileId = runCatching { ProfileRepository.activeProfileId }.getOrDefault(1),
        contentType = request.preview.type,
        parentMetaId = request.preview.id,
        parentMetaType = request.preview.type,
        videoId = videoId,
        title = meta?.name ?: request.preview.title,
        logo = meta?.logo,
        poster = meta?.poster ?: request.preview.poster,
        background = meta?.background ?: request.preview.backdrop,
        providerName = request.stream.addonName,
        providerAddonId = request.stream.addonId,
        lastStreamTitle = request.stream.streamLabel,
        lastStreamSubtitle = request.stream.streamSubtitle,
        lastSourceUrl = url,
    )
}

private fun persistMovieProgress(
    session: WatchProgressPlaybackSession,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    isEnded: Boolean,
) {
    if (durationMs <= 0L && !isEnded) return
    val snapshot = PlayerPlaybackSnapshot(
        isLoading = false,
        isOpening = false,
        isPlaying = isPlaying,
        isEnded = isEnded,
        durationMs = durationMs.coerceAtLeast(0L),
        positionMs = positionMs.coerceAtLeast(0L),
    )
    runCatching { WatchProgressRepository.upsertPlaybackProgress(session = session, snapshot = snapshot) }
}
