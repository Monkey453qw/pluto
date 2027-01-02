package app.pluto.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.pluto.core.model.Channel
import app.pluto.core.model.ChannelTab
import app.pluto.core.model.Video
import app.pluto.graph
import app.pluto.ui.i18n.Text
import app.pluto.ui.screens.ChannelModel
import app.pluto.ui.screens.PlaylistModel
import app.pluto.ui.screens.Plurals
import app.pluto.ui.screens.collectSlice

@Composable
fun TvChannelPane(
    initialChannel: Channel,
    shouldEnterContent: Boolean,
    onRequestEnter: () -> Unit,
    onEnterConsumed: () -> Unit,
    onContentFocused: () -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
    params: String? = null,
    onPlaylistClick: (TvPlaylistItem) -> Unit = {},
) {
    val graph = LocalContext.current.graph
    val clipboard = LocalClipboardManager.current
    val openPost = LocalTvPostOpener.current ?: {}
    val openShort = LocalTvShortOpener.current ?: { v, _ -> onVideoClick(v) }
    val model: ChannelModel = viewModel(key = "tv-channel:${initialChannel.id}:$params") {
        ChannelModel(graph, initialChannel.id, params)
    }
    val state by model.state.collectAsState()
    val subscribedIds by graph.library.subscribedIds.collectAsState()
    val firstTabRequester = remember { FocusRequester() }
    var activeTab by remember(initialChannel.id) { mutableStateOf(TvChannelTabKind.VIDEOS) }
    var gridMode by remember(initialChannel.id) { mutableStateOf(true) }
    var searchOpen by remember(initialChannel.id) { mutableStateOf(false) }
    var searchQuery by remember(initialChannel.id) { mutableStateOf("") }
    var shareNotice by remember(initialChannel.id) { mutableStateOf<String?>(null) }

    val channel = state.page?.channel ?: initialChannel
    val following = channel.id in subscribedIds
    val statsLine = remember(channel) { TvChannelLogic.channelStatsLine(channel) }
    val description = channel.description ?: state.about?.description
    val resolvedTabs = remember(state.tabs) { TvChannelLogic.resolveChannelTabs(state.tabs) }
    val matchedServerTab = resolvedTabs.firstOrNull { it.first == activeTab }?.second
    val sortLabel = remember(state.sortChips, state.selectedSort) {
        TvChannelLogic.channelSortLabel(state.sortChips, state.selectedSort)
    }
    val toggleSortChip = remember(state.sortChips, state.selectedSort) {
        TvChannelLogic.findToggleSortChip(state.sortChips, state.selectedSort)
    }
    val rows = remember(state.feed, initialChannel.id, activeTab, matchedServerTab != null, state.searchQuery) {
        TvChannelLogic.channelFeedToRows(
            feed = state.feed,
            keyPrefix = "ch-${initialChannel.id}-${activeTab.name}",
            tab = activeTab,
            hasServerTab = matchedServerTab != null || state.searchQuery != null,
        )
    }

    LaunchedEffect(state.page?.aboutToken, channel.description) {
        if (channel.description.isNullOrBlank() && state.page?.aboutToken != null) {
            model.loadAbout()
        }
    }
    LaunchedEffect(shouldEnterContent) {
        if (!shouldEnterContent) return@LaunchedEffect
        withFrameNanos { }
        runCatching { firstTabRequester.requestFocus() }
        onEnterConsumed()
    }
    BackHandler(enabled = searchOpen) {
        channelBack(searchOpen, { searchOpen = it }, { searchQuery = it }, model::clearSearch)
    }

    val onRetry: () -> Unit = {
        onRequestEnter()
        model.retry()
    }
    val contentState = channelContentState(state.loading, state.loadingTab, state.error, state.feed?.message, onRetry)

    Column(modifier = Modifier.fillMaxSize()) {
        TvChannelTopBar(
            gridMode = gridMode,
            searchOpen = searchOpen,
            shareNotice = shareNotice,
            actions = TvChannelTopBarActions(
                onBack = onMoveLeftToRail,
                onToggleGrid = { gridMode = !gridMode },
                onToggleSearch = {
                    channelSearchToggle(searchOpen, { searchOpen = it }, { searchQuery = it }, model::clearSearch)
                },
                onShare = {
                    clipboard.setText(AnnotatedString(TvChannelLogic.channelUrl(channel.id)))
                    shareNotice = "Link copied"
                },
            ),
        )
        Spacer(Modifier.height(10.dp))
        TvChannelIdentityHeader(
            channel = channel,
            statsLine = statsLine,
            description = description,
            following = following,
            onToggleFollow = { graph.actions.toggleSubscribed(channel) },
        )
        Spacer(Modifier.height(12.dp))
        TvChannelTabsAndSort(
            activeTab = activeTab,
            sortLabel = sortLabel,
            canSort = toggleSortChip != null,
            firstTabRequester = firstTabRequester,
            onSelectTab = { kind ->
                activeTab = kind
                searchOpen = false
                searchQuery = ""
                selectChannelTab(kind, resolvedTabs, model::selectTab)
            },
            onToggleSort = { toggleSortChip?.let { model.sort(it) } },
        )
        if (searchOpen) {
            Spacer(Modifier.height(10.dp))
            TvChannelSearchPanel(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                onSubmit = { model.search(searchQuery) },
                onClear = { searchQuery = ""; model.clearSearch() },
            )
        }
        Spacer(Modifier.height(10.dp))
        TvChannelBody(
            rows = rows,
            gridMode = gridMode,
            contentState = contentState,
            onContentFocused = onContentFocused,
            onMoveLeftToRail = onMoveLeftToRail,
            onVideoClick = onVideoClick,
            onShortClick = openShort,
            onPlaylistClick = onPlaylistClick,
            onPostClick = openPost,
            onLoadMore = if (state.feed?.continuation != null && !state.loadingMore) { { model.loadMore() } } else null,
        )
    }
}

@Composable
private fun TvChannelBody(
    rows: List<TvFeedRow>,
    gridMode: Boolean,
    contentState: TvContentState,
    onContentFocused: () -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
    onShortClick: (Video, List<Video>) -> Unit,
    onPlaylistClick: (TvPlaylistItem) -> Unit,
    onPostClick: (app.pluto.core.model.Post) -> Unit,
    onLoadMore: (() -> Unit)?,
) {
    if (rows.isEmpty()) {
        TvStateView(
            state = contentState,
            onFocused = onContentFocused,
            onMoveLeft = onMoveLeftToRail,
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    Column(modifier = Modifier.fillMaxSize()) {
        val listMod = Modifier.weight(1f)
        if (gridMode) {
            TvChannelGrid(
                rows = rows,
                onVideoClick = onVideoClick,
                onShortClick = onShortClick,
                onPlaylistClick = onPlaylistClick,
                onPostClick = onPostClick,
                onMoveLeft = onMoveLeftToRail,
                modifier = listMod,
            )
        } else {
            TvRowsPane(
                rows = rows,
                rememberedKey = null,
                shouldEnterContent = false,
                onEnterConsumed = {},
                onItemFocused = { onContentFocused() },
                onMoveLeftToRail = onMoveLeftToRail,
                onVideoClick = onVideoClick,
                onPlaylistClick = onPlaylistClick,
                onShortClick = onShortClick,
                onPostClick = onPostClick,
                modifier = listMod,
            )
        }
        if (onLoadMore != null) {
            TvWatchTabChip(label = "Load more", selected = false, onClick = onLoadMore)
        }
    }
}

@Composable
fun TvPlaylistPane(
    item: TvPlaylistItem,
    shouldEnterContent: Boolean,
    onRequestEnter: () -> Unit,
    onEnterConsumed: () -> Unit,
    onContentFocused: () -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
) {
    val localId = item.localId ?: item.id.takeIf { it.startsWith("local:") }?.removePrefix("local:")
    if (localId != null) {
        TvLocalPlaylistPane(
            localId = localId,
            fallbackTitle = item.title,
            fallbackSubtitle = item.subtitle,
            shouldEnterContent = shouldEnterContent,
            onEnterConsumed = onEnterConsumed,
            onContentFocused = onContentFocused,
            onMoveLeftToRail = onMoveLeftToRail,
            onVideoClick = onVideoClick,
        )
    } else {
        TvSavedPlaylistPane(
            playlistId = item.source?.id ?: item.id,
            fallbackItem = item,
            shouldEnterContent = shouldEnterContent,
            onRequestEnter = onRequestEnter,
            onEnterConsumed = onEnterConsumed,
            onContentFocused = onContentFocused,
            onMoveLeftToRail = onMoveLeftToRail,
            onVideoClick = onVideoClick,
        )
    }
}

@Composable
private fun TvLocalPlaylistPane(
    localId: String,
    fallbackTitle: String,
    fallbackSubtitle: String?,
    shouldEnterContent: Boolean,
    onEnterConsumed: () -> Unit,
    onContentFocused: () -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
) {
    val graph = LocalContext.current.graph
    val found by graph.library.state.collectSlice { s -> s.localPlaylists.firstOrNull { it.id == localId } }
    val title = found?.name ?: fallbackTitle
    val videos = remember(found?.videos) {
        found?.videos.orEmpty().distinctBy { it.id }
    }
    val subtitle = if (found != null) Plurals.count(videos.size, "video") else fallbackSubtitle
    val rows = remember(videos, localId) { videosToTvRows(videos, "local-$localId") }
    val contentState = if (found == null) {
        TvContentState.Empty("This playlist was deleted.")
    } else {
        TvContentState.Empty("This playlist is empty.")
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TvPlaylistHeader(title = title, subtitle = subtitle)
        Spacer(Modifier.height(16.dp))
        TvDetailContent(
            rows = rows,
            contentState = contentState,
            shouldEnterContent = shouldEnterContent,
            onEnterConsumed = onEnterConsumed,
            onContentFocused = onContentFocused,
            onMoveLeftToRail = onMoveLeftToRail,
            onVideoClick = onVideoClick,
        )
    }
}

@Composable
private fun TvSavedPlaylistPane(
    playlistId: String,
    fallbackItem: TvPlaylistItem,
    shouldEnterContent: Boolean,
    onRequestEnter: () -> Unit,
    onEnterConsumed: () -> Unit,
    onContentFocused: () -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
) {
    val graph = LocalContext.current.graph
    val model: PlaylistModel = viewModel(key = "tv-playlist:$playlistId") {
        PlaylistModel(graph, playlistId)
    }
    val state by model.state.collectAsState()
    val page = state.page
    val playlist = page?.playlist ?: fallbackItem.source
    val title = playlist?.title ?: fallbackItem.title
    val subtitle = listOfNotNull(
        playlist?.owner?.name,
        page?.metadata?.firstOrNull() ?: playlist?.countText,
    ).joinToString(" · ").ifBlank { fallbackItem.subtitle.orEmpty() }
    val rows = remember(page?.videos, playlistId) {
        page?.videos?.let { videosToTvRows(it, "pl-$playlistId") }.orEmpty()
    }
    val onRetry: () -> Unit = {
        onRequestEnter()
        model.load(true)
    }
    val contentState = when {
        state.loading -> TvContentState.Loading
        state.error != null -> errorToTvContentState(state.error.orEmpty(), onRetry)
        else -> TvContentState.Empty("This playlist is empty.")
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TvPlaylistHeader(title = title, subtitle = subtitle.ifBlank { null })
        Spacer(Modifier.height(16.dp))
        TvDetailContent(
            rows = rows,
            contentState = contentState,
            shouldEnterContent = shouldEnterContent,
            onEnterConsumed = onEnterConsumed,
            onContentFocused = onContentFocused,
            onMoveLeftToRail = onMoveLeftToRail,
            onVideoClick = onVideoClick,
        )
    }
}

@Composable
private fun TvDetailContent(
    rows: List<TvFeedRow>,
    contentState: TvContentState,
    shouldEnterContent: Boolean,
    onEnterConsumed: () -> Unit,
    onContentFocused: () -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
) {
    val stateFocusRequester = remember { FocusRequester() }
    var lastFocusedKey by remember { mutableStateOf<String?>(null) }
    if (rows.isNotEmpty()) {
        TvRowsPane(
            rows = rows,
            rememberedKey = lastFocusedKey,
            shouldEnterContent = shouldEnterContent,
            onEnterConsumed = onEnterConsumed,
            onItemFocused = { itemKey ->
                lastFocusedKey = itemKey
                onContentFocused()
            },
            onMoveLeftToRail = onMoveLeftToRail,
            onVideoClick = onVideoClick,
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    val stateKey = when (contentState) {
        is TvContentState.Loading -> "loading"
        is TvContentState.Offline -> "offline"
        is TvContentState.Error -> "error"
        is TvContentState.Empty -> "empty"
    }
    LaunchedEffect(shouldEnterContent, stateKey) {
        if (!shouldEnterContent) return@LaunchedEffect
        withFrameNanos { }
        runCatching { stateFocusRequester.requestFocus() }
        if (contentState !is TvContentState.Loading) onEnterConsumed()
    }
    TvStateView(
        state = contentState,
        focusRequester = stateFocusRequester,
        onFocused = onContentFocused,
        onMoveLeft = onMoveLeftToRail,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun TvPlaylistHeader(title: String, subtitle: String?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Opens or closes the channel search box, clearing the old search on close. */
private fun channelSearchToggle(
    searchOpen: Boolean,
    onOpen: (Boolean) -> Unit,
    onQuery: (String) -> Unit,
    onClear: () -> Unit,
) {
    if (searchOpen) {
        onOpen(false)
        onQuery("")
        onClear()
    } else {
        onOpen(true)
    }
}

/** Asks the server for the matching channel tab when the channel offers one. */
private fun selectChannelTab(
    kind: TvChannelTabKind,
    resolvedTabs: List<Pair<TvChannelTabKind, ChannelTab?>>,
    onSelect: (ChannelTab) -> Unit,
) {
    val tab = resolvedTabs.firstOrNull { it.first == kind }?.second
    if (tab != null) onSelect(tab)
}

/** Closes the channel search box on Back when it is open. */
private fun channelBack(
    searchOpen: Boolean,
    onOpen: (Boolean) -> Unit,
    onQuery: (String) -> Unit,
    onClear: () -> Unit,
) {
    if (TvChannelLogic.resolveBack(searchOpen) == TvChannelBackAction.CLOSE_SEARCH) {
        onOpen(false)
        onQuery("")
        onClear()
    }
}

private fun channelContentState(
    loading: Boolean,
    loadingTab: Boolean,
    error: String?,
    feedMessage: String?,
    onRetry: () -> Unit,
): TvContentState = when {
    loading || loadingTab -> TvContentState.Loading
    error != null -> errorToTvContentState(error, onRetry)
    else -> TvContentState.Empty(feedMessage ?: "Nothing here yet.", actionLabel = "Try again", onAction = onRetry)
}
