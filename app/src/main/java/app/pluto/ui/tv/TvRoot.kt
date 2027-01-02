package app.pluto.ui.tv

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.pluto.core.YouTube
import app.pluto.core.model.Feed
import app.pluto.core.model.Video
import app.pluto.data.HomeComposer
import app.pluto.data.LibraryState
import app.pluto.graph
import app.pluto.ui.i18n.AppLocale
import app.pluto.ui.screens.FeedModel
import app.pluto.ui.screens.HomeSeen
import app.pluto.ui.screens.Plurals
import app.pluto.ui.screens.accountOwner
import app.pluto.ui.screens.collectSlice
import app.pluto.ui.screens.freshHome
import app.pluto.ui.screens.localSubscriptionFeed
import app.pluto.ui.screens.resumed

private val TvHorizontalMargin = 48.dp
private val TvVerticalMargin = 27.dp
private val TvPaneGap = 24.dp

@Composable
fun TvRoot(
    onVideoClick: ((Video) -> Unit)? = null,
    onPlaylistClick: ((TvPlaylistItem) -> Unit)? = null,
) {
    val context = LocalContext.current
    val fallbackClick: () -> Unit = {
        Toast.makeText(
            context,
            AppLocale.text("TV mode is not ready yet"),
            Toast.LENGTH_SHORT,
        ).show()
    }
    TvShell(
        onVideoClick = onVideoClick ?: { fallbackClick() },
        onPlaylistClick = onPlaylistClick ?: { fallbackClick() },
    )
}

@Composable
fun TvShell(
    onVideoClick: (Video) -> Unit,
    onPlaylistClick: (TvPlaylistItem) -> Unit = {},
) {
    var focusState by remember { mutableStateOf(TvFocusState()) }
    var pendingEnterTab by remember { mutableStateOf<TvTab?>(null) }
    val railRequesters = remember {
        TvTab.entries.associateWith { FocusRequester() }
    }
    val emptyFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        railRequesters[focusState.selectedTab]?.requestFocus()
    }

    val returnToRail: () -> Unit = {
        pendingEnterTab = null
        railRequesters[focusState.selectedTab]?.requestFocus()
    }
    val rememberFocused: (TvTab, String) -> Unit = { tab, key ->
        focusState = focusState.rememberFocus(tab, key)
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = TvHorizontalMargin, vertical = TvVerticalMargin),
        horizontalArrangement = Arrangement.spacedBy(TvPaneGap),
    ) {
        TvSideRail(
            selectedTab = focusState.selectedTab,
            focusRequesters = railRequesters,
            onSelect = { tab ->
                if (tab != focusState.selectedTab) pendingEnterTab = null
                focusState = focusState.selectTab(tab)
            },
            onEnterContent = { tab ->
                focusState = focusState.selectTab(tab)
                pendingEnterTab = tab
            },
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            when (focusState.selectedTab) {
                TvTab.Home -> TvHomePane(
                    rememberedKey = focusState.lastFocusFor(TvTab.Home),
                    shouldEnterContent = pendingEnterTab == TvTab.Home,
                    onEnterConsumed = { if (pendingEnterTab == TvTab.Home) pendingEnterTab = null },
                    emptyFocusRequester = emptyFocusRequester,
                    onItemFocused = { rememberFocused(TvTab.Home, it) },
                    onMoveLeftToRail = returnToRail,
                    onVideoClick = onVideoClick,
                )
                TvTab.Subscriptions -> TvSubscriptionsPane(
                    rememberedKey = focusState.lastFocusFor(TvTab.Subscriptions),
                    shouldEnterContent = pendingEnterTab == TvTab.Subscriptions,
                    onEnterConsumed = { if (pendingEnterTab == TvTab.Subscriptions) pendingEnterTab = null },
                    emptyFocusRequester = emptyFocusRequester,
                    onItemFocused = { rememberFocused(TvTab.Subscriptions, it) },
                    onMoveLeftToRail = returnToRail,
                    onVideoClick = onVideoClick,
                )
                TvTab.You -> TvYouPane(
                    rememberedKey = focusState.lastFocusFor(TvTab.You),
                    shouldEnterContent = pendingEnterTab == TvTab.You,
                    onEnterConsumed = { if (pendingEnterTab == TvTab.You) pendingEnterTab = null },
                    emptyFocusRequester = emptyFocusRequester,
                    onItemFocused = { rememberFocused(TvTab.You, it) },
                    onMoveLeftToRail = returnToRail,
                    onVideoClick = onVideoClick,
                    onPlaylistClick = onPlaylistClick,
                )
                TvTab.Movies -> {
                    val shouldEnter = pendingEnterTab == TvTab.Movies
                    LaunchedEffect(shouldEnter) {
                        if (shouldEnter) {
                            runCatching { emptyFocusRequester.requestFocus() }
                            pendingEnterTab = null
                        }
                    }
                    TvStateView(
                        state = TvContentState.Empty("Movies on TV are coming later."),
                        focusRequester = emptyFocusRequester,
                        onFocused = { rememberFocused(TvTab.Movies, "movies-empty") },
                        onMoveLeft = returnToRail,
                    )
                }
            }
        }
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
) {
    val context = LocalContext.current
    val graph = context.graph
    val signedIn by graph.account.signedIn.collectAsState()
    val account by graph.account.account.collectAsState()
    val profile by graph.account.active.collectAsState()
    val showPlaylists by graph.settings.state.collectSlice { it.homePlaylists }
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
    val shownFeed = remember(state.feed, showPlaylists) {
        state.feed?.let { raw ->
            val withoutShorts = HomeComposer.dropShorts(raw)
            if (showPlaylists) withoutShorts else HomeComposer.dropPlaylists(withoutShorts)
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
    TvFeedPane(
        keyPrefix = "subs",
        feed = state.feed?.let(HomeComposer::dropShorts),
        loading = state.loading,
        error = state.error,
        emptyMessage = state.feed?.message ?: "No new videos from your channels.",
        onRetry = { model.reload(fresh = true) },
        rememberedKey = rememberedKey,
        shouldEnterContent = shouldEnterContent,
        onEnterConsumed = onEnterConsumed,
        emptyFocusRequester = emptyFocusRequester,
        onItemFocused = onItemFocused,
        onMoveLeftToRail = onMoveLeftToRail,
        onVideoClick = onVideoClick,
    )
}

@Composable
private fun TvYouPane(
    rememberedKey: String?,
    shouldEnterContent: Boolean,
    onEnterConsumed: () -> Unit,
    emptyFocusRequester: FocusRequester,
    onItemFocused: (String) -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
    onPlaylistClick: (TvPlaylistItem) -> Unit,
) {
    val graph = LocalContext.current.graph
    val rows by graph.library.state.collectSlice(::buildYouRows)
    if (rows.isEmpty()) {
        LaunchedEffect(shouldEnterContent) {
            if (shouldEnterContent) {
                runCatching { emptyFocusRequester.requestFocus() }
                onEnterConsumed()
            }
        }
        TvStateView(
            state = TvContentState.Empty("Nothing here yet."),
            focusRequester = emptyFocusRequester,
            onFocused = { onItemFocused("you-empty") },
            onMoveLeft = onMoveLeftToRail,
        )
        return
    }
    TvRowsPane(
        rows = rows,
        rememberedKey = rememberedKey,
        shouldEnterContent = shouldEnterContent,
        onEnterConsumed = onEnterConsumed,
        onItemFocused = onItemFocused,
        onMoveLeftToRail = onMoveLeftToRail,
        onVideoClick = onVideoClick,
        onPlaylistClick = onPlaylistClick,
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
        error != null && error.contains("offline", ignoreCase = true) -> TvContentState.Offline(error, onRetry)
        error != null -> TvContentState.Error(error, onRetry)
        else -> TvContentState.Empty(emptyMessage, actionLabel = "Try again", onAction = onRetry)
    }
    TvStateView(
        state = contentState,
        focusRequester = emptyFocusRequester,
        onFocused = { onItemFocused("$keyPrefix-state") },
        onMoveLeft = onMoveLeftToRail,
    )
}

private fun buildYouRows(library: LibraryState): List<TvFeedRow> = buildList {
    val history = library.history
        .asSequence()
        .map { it.video.resumed(library.positions[it.video.id]) }
        .filter { !it.isShort }
        .distinctBy { it.id }
        .take(30)
        .toList()
    if (history.isNotEmpty()) {
        add(TvFeedRow.Videos(key = "you-history", title = "History", items = history))
    }
    val later = library.watchLater.filter { !it.isShort }.take(30)
    if (later.isNotEmpty()) {
        add(TvFeedRow.Videos(key = "you-later", title = "Watch later", items = later))
    }
    val playlists = library.localPlaylists.map { local ->
        TvPlaylistItem(
            id = "local:${local.id}",
            title = local.name,
            subtitle = Plurals.count(local.videos.size, "video"),
            thumbnail = local.videos.firstOrNull()?.thumbnail,
        )
    } + library.savedPlaylists.map { saved ->
        TvPlaylistItem(
            id = saved.id,
            title = saved.title,
            subtitle = saved.countText ?: saved.owner?.name,
            thumbnail = saved.thumbnail,
            source = saved,
        )
    }
    if (playlists.isNotEmpty()) {
        add(TvFeedRow.Playlists(key = "you-playlists", title = "Playlists", items = playlists))
    }
}
