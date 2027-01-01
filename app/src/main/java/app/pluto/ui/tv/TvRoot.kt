package app.pluto.ui.tv

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import app.pluto.core.YouTube
import app.pluto.core.model.Channel
import app.pluto.core.model.Feed
import app.pluto.core.model.Post
import app.pluto.core.model.Video
import app.pluto.data.HomeComposer
import app.pluto.graph
import app.pluto.ui.screens.FeedModel
import app.pluto.ui.screens.HomeSeen
import app.pluto.ui.screens.accountOwner
import app.pluto.ui.screens.collectSlice
import app.pluto.ui.screens.freshHome
import app.pluto.ui.screens.localSubscriptionFeed

internal val LocalTvPostOpener = staticCompositionLocalOf<((Post) -> Unit)?> { null }

/** Opens the TV Shorts player from any card; set by [TvRoot] while the shell is shown. */
internal val LocalTvShortOpener = staticCompositionLocalOf<((Video, List<Video>) -> Unit)?> { null }

@Composable
fun TvRoot(
    onVideoClick: ((Video) -> Unit)? = null,
    onChannelClick: ((Channel) -> Unit)? = null,
    onPlaylistClick: ((TvPlaylistItem) -> Unit)? = null,
) {
    var watching by remember { mutableStateOf<Video?>(null) }
    var watchingShort by remember { mutableStateOf<Pair<Video, List<Video>>?>(null) }
    var restoreFocus by remember { mutableIntStateOf(0) }
    val activeVideo = watching
    val activeShort = watchingShort
    val handleVideoClick: (Video) -> Unit = onVideoClick ?: { video ->
        if (video.isShort) watchingShort = video to listOf(video) else watching = video
    }
    val handleShortClick: (Video, List<Video>) -> Unit = { video, queue -> watchingShort = video to queue }
    val covered = activeVideo != null || activeShort != null
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize().let { if (covered) it.focusProperties { canFocus = false } else it },
        ) {
            CompositionLocalProvider(LocalTvShortOpener provides handleShortClick) {
                TvShell(
                    onVideoClick = handleVideoClick,
                    onChannelClick = onChannelClick,
                    onPlaylistClick = onPlaylistClick,
                    restoreFocus = restoreFocus,
                    onShortClick = handleShortClick,
                )
            }
        }
        if (activeVideo != null) {
            TvWatchScreen(
                video = activeVideo,
                onBack = { watching = null; restoreFocus++ },
            )
        }
        if (activeShort != null) {
            TvShortsPlayerScreen(
                queue = TvShortsLogic.buildQueueFromStart(activeShort.first, activeShort.second),
                startId = activeShort.first.id,
                onBack = { watchingShort = null; restoreFocus++ },
            )
        }
    }
}

@Composable
internal fun TvTabContent(
    tab: TvTab,
    focusState: TvFocusState,
    pendingEnterTab: TvTab?,
    onEnterConsumed: (TvTab) -> Unit,
    emptyFocusRequester: FocusRequester,
    onItemFocused: (TvTab, String) -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
    onChannelClick: (Channel) -> Unit,
    onPlaylistClick: (TvPlaylistItem) -> Unit,
    onShortClick: ((Video, List<Video>) -> Unit)? = null,
) {
    when (tab) {
        TvTab.Home -> TvHomePane(
            rememberedKey = focusState.lastFocusFor(TvTab.Home),
            shouldEnterContent = pendingEnterTab == TvTab.Home,
            onEnterConsumed = { onEnterConsumed(TvTab.Home) },
            emptyFocusRequester = emptyFocusRequester,
            onItemFocused = { onItemFocused(TvTab.Home, it) },
            onMoveLeftToRail = onMoveLeftToRail,
            onVideoClick = onVideoClick,
            onShortClick = onShortClick,
        )
        TvTab.Subscriptions -> TvSubscriptionsPane(
            rememberedKey = focusState.lastFocusFor(TvTab.Subscriptions),
            shouldEnterContent = pendingEnterTab == TvTab.Subscriptions,
            onEnterConsumed = { onEnterConsumed(TvTab.Subscriptions) },
            emptyFocusRequester = emptyFocusRequester,
            onItemFocused = { onItemFocused(TvTab.Subscriptions, it) },
            onMoveLeftToRail = onMoveLeftToRail,
            onVideoClick = onVideoClick,
            onChannelClick = onChannelClick,
            onShortClick = onShortClick,
        )
        TvTab.You -> TvLibraryPane(
            config = TvLibraryPaneConfig(
                rememberedKey = focusState.lastFocusFor(TvTab.You),
                shouldEnterContent = pendingEnterTab == TvTab.You,
                onEnterConsumed = { onEnterConsumed(TvTab.You) },
                emptyFocusRequester = emptyFocusRequester,
                onItemFocused = { onItemFocused(TvTab.You, it) },
                onMoveLeftToRail = onMoveLeftToRail,
                onVideoClick = onVideoClick,
                onChannelClick = onChannelClick,
                onPlaylistClick = onPlaylistClick,
            ),
        )
        TvTab.Movies -> TvMoviesPane(
            config = TvMoviesPaneConfig(
                rememberedKey = focusState.lastFocusFor(TvTab.Movies),
                shouldEnterContent = pendingEnterTab == TvTab.Movies,
                onEnterConsumed = { onEnterConsumed(TvTab.Movies) },
                emptyFocusRequester = emptyFocusRequester,
                onItemFocused = { onItemFocused(TvTab.Movies, it) },
                onMoveLeftToRail = onMoveLeftToRail,
            ),
        )
    }
}

@Composable
private fun TvHomePane(
    rememberedKey: String?,
    shouldEnterContent: Boolean,
    onEnterConsumed: () -> Unit,
    emptyFocusRequester: FocusRequester,
    onItemFocused: (String) -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
    onShortClick: ((Video, List<Video>) -> Unit)? = null,
) {
    val context = LocalContext.current
    val graph = context.graph
    val signedIn by graph.account.signedIn.collectAsState()
    val account by graph.account.account.collectAsState()
    val profile by graph.account.active.collectAsState()
    val showPlaylists by graph.settings.state.collectSlice { it.homePlaylists }
    val showShorts by graph.settings.state.collectSlice { it.homeShorts }
    val homeSeen = remember(profile.id, signedIn) { HomeSeen(context, "${profile.id}_$signedIn") }
    val model: FeedModel = viewModel(key = "tv-home:${profile.id}:$signedIn") {
        FeedModel(
            graph = graph,
            cacheKey = "home-$signedIn",
            load = { fresh ->
                if (signedIn) {
                    if (fresh) freshHome(graph, homeSeen.snapshot()) else graph.yt.browse(YouTube.HOME, fresh = false)
                } else {
                    graph.homeComposer.compose(fresh)
                }
            },
            more = { token ->
                if (token.startsWith(HomeComposer.MORE)) graph.homeComposer.more(token) else graph.yt.more(token)
            },
            hideWatched = true,
        )
    }
    val state by model.state.collectAsState()
    LaunchedEffect(state.feed, homeSeen) { state.feed?.let(homeSeen::record) }
    val owner = accountOwner(account)
    LaunchedEffect(model, owner) {
        if (owner == null || model.owner == owner) return@LaunchedEffect
        val before = model.owner
        model.owner = owner
        if (before != null) model.reload(fresh = true)
    }
    val shownFeed = remember(state.feed, showPlaylists, showShorts) {
        state.feed?.let { raw ->
            val withoutPlaylists = if (showPlaylists) raw else HomeComposer.dropPlaylists(raw)
            if (showShorts) withoutPlaylists else HomeComposer.dropShorts(withoutPlaylists)
        }
    }
    TvFeedPane(
        keyPrefix = "home",
        feed = shownFeed,
        loading = state.loading,
        error = state.error,
        emptyMessage = "Nothing here yet.",
        onRetry = { model.reload(fresh = true) },
        rememberedKey = rememberedKey,
        shouldEnterContent = shouldEnterContent,
        onEnterConsumed = onEnterConsumed,
        emptyFocusRequester = emptyFocusRequester,
        onItemFocused = onItemFocused,
        onMoveLeftToRail = onMoveLeftToRail,
        onVideoClick = onVideoClick,
        onShortClick = onShortClick,
    )
}

@Composable
private fun TvSubscriptionsPane(
    rememberedKey: String?,
    shouldEnterContent: Boolean,
    onEnterConsumed: () -> Unit,
    emptyFocusRequester: FocusRequester,
    onItemFocused: (String) -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
    onChannelClick: (Channel) -> Unit,
    onShortClick: ((Video, List<Video>) -> Unit)? = null,
) {
    val graph = LocalContext.current.graph
    val signedIn by graph.account.signedIn.collectAsState()
    val channels by graph.library.state.collectSlice { it.subscriptions }
    val profile by graph.account.active.collectAsState()
    val model: FeedModel = viewModel(key = "tv-subs:${profile.id}:$signedIn") {
        FeedModel(
            graph = graph,
            cacheKey = "subs-$signedIn",
            load = { fresh ->
                if (signedIn) graph.yt.browse(YouTube.SUBSCRIPTIONS, fresh = fresh) else localSubscriptionFeed(graph, fresh = fresh)
            },
            maxAgeMs = 5 * 60_000L,
        )
    }
    val state by model.state.collectAsState()
    val followedIds = remember(channels) { channels.map { it.id }.toSet() }
    LaunchedEffect(followedIds) {
        val before = model.builtFrom
        model.builtFrom = followedIds
        if (!signedIn && before != null && before != followedIds) model.reload(fresh = false, quiet = true)
    }
    if (!signedIn && channels.isEmpty()) {
        LaunchedEffect(shouldEnterContent) {
            if (shouldEnterContent) {
                runCatching { emptyFocusRequester.requestFocus() }
                onEnterConsumed()
            }
        }
        TvStateView(
            state = TvContentState.Empty("Follow channels and their new videos gather here."),
            focusRequester = emptyFocusRequester,
            onFocused = { onItemFocused("subs-empty") },
            onMoveLeft = onMoveLeftToRail,
        )
        return
    }
    val shownFeed = state.feed
    val onRetry: () -> Unit = { model.reload(fresh = true) }
    if (channels.isEmpty()) {
        TvFeedPane(
            keyPrefix = "subs",
            feed = shownFeed,
            loading = state.loading,
            error = state.error,
            emptyMessage = state.feed?.message ?: "No new videos from your channels.",
            onRetry = onRetry,
            rememberedKey = rememberedKey,
            shouldEnterContent = shouldEnterContent,
            onEnterConsumed = onEnterConsumed,
            emptyFocusRequester = emptyFocusRequester,
            onItemFocused = onItemFocused,
            onMoveLeftToRail = onMoveLeftToRail,
            onVideoClick = onVideoClick,
            onShortClick = onShortClick,
        )
        return
    }
    val orderedChannels = remember(channels, shownFeed) { sortSubscriptionsByFeed(channels, shownFeed) }
    val feedRows = remember(shownFeed) { shownFeed?.let { feedToTvRows(it, "subs") }.orEmpty() }
    val rows = remember(orderedChannels, feedRows) {
        listOf(TvFeedRow.Channels(key = "subs-channels", title = "Channels", items = orderedChannels)) + feedRows
    }
    val footerState = if (feedRows.isEmpty()) {
        when {
            state.loading -> TvContentState.Loading
            state.error != null -> errorToTvContentState(state.error.orEmpty(), onRetry)
            else -> TvContentState.Empty(
                state.feed?.message ?: "No new videos from your channels.",
                actionLabel = "Try again",
                onAction = onRetry,
            )
        }
    } else {
        null
    }
    TvRowsPane(
        rows = rows,
        rememberedKey = rememberedKey,
        shouldEnterContent = shouldEnterContent,
        onEnterConsumed = onEnterConsumed,
        onItemFocused = onItemFocused,
        onMoveLeftToRail = onMoveLeftToRail,
        onVideoClick = onVideoClick,
        onChannelClick = onChannelClick,
        onShortClick = onShortClick,
        footerState = footerState,
        footerFocusRequester = emptyFocusRequester,
        onFooterFocused = { onItemFocused("subs-state") },
    )
}

@Composable
private fun TvFeedPane(
    keyPrefix: String,
    feed: Feed?,
    loading: Boolean,
    error: String?,
    emptyMessage: String,
    onRetry: () -> Unit,
    rememberedKey: String?,
    shouldEnterContent: Boolean,
    onEnterConsumed: () -> Unit,
    emptyFocusRequester: FocusRequester,
    onItemFocused: (String) -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
    onShortClick: ((Video, List<Video>) -> Unit)? = null,
) {
    val rows = remember(feed, keyPrefix) {
        feed?.let { feedToTvRows(it, keyPrefix) }.orEmpty()
    }
    if (rows.isNotEmpty()) {
        TvRowsPane(
            rows = rows,
            rememberedKey = rememberedKey,
            shouldEnterContent = shouldEnterContent,
            onEnterConsumed = onEnterConsumed,
            onItemFocused = onItemFocused,
            onMoveLeftToRail = onMoveLeftToRail,
            onVideoClick = onVideoClick,
            onShortClick = onShortClick,
        )
        return
    }
    LaunchedEffect(shouldEnterContent, loading, error) {
        if (shouldEnterContent) {
            runCatching { emptyFocusRequester.requestFocus() }
            onEnterConsumed()
        }
    }
    val contentState = when {
        loading -> TvContentState.Loading
        error != null -> errorToTvContentState(error, onRetry)
        else -> TvContentState.Empty(emptyMessage, actionLabel = "Try again", onAction = onRetry)
    }
    TvStateView(
        state = contentState,
        focusRequester = emptyFocusRequester,
        onFocused = { onItemFocused("$keyPrefix-state") },
        onMoveLeft = onMoveLeftToRail,
    )
}
