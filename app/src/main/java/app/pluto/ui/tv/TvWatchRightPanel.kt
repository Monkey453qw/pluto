package app.pluto.ui.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pluto.core.model.Video
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.i18n.Text
import app.pluto.ui.player.WatchModel
import app.pluto.ui.player.WatchState
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accent

@Composable
internal fun TvWatchRightPanel(
    activeTab: TvWatchRightTab,
    tabs: List<TvWatchRightTab>,
    onSelectTab: (TvWatchRightTab) -> Unit,
    watchModel: WatchModel,
    watchState: WatchState,
    currentVideo: Video,
    durationMs: Long,
    ended: Boolean,
    searchKeyboardOpen: Boolean,
    onSearchKeyboardOpen: (Boolean) -> Unit,
    onPlayRelated: (Video) -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    autoFocus: Boolean = false,
    onClose: (() -> Unit)? = null,
) {
    val firstContentRequester = remember { FocusRequester() }
    val activeTabRequester = remember { FocusRequester() }
    val keyboardFirstKey = remember { FocusRequester() }
    var sortMode by remember(currentVideo.id) { mutableStateOf(TvCommentSortMode.TOP) }
    var commentQuery by remember(currentVideo.id) { mutableStateOf("") }

    LaunchedEffect(focusRequester, autoFocus) {
        if (autoFocus && focusRequester != null) {
            withFrameNanos { }
            runCatching { focusRequester.requestFocus() }
        }
    }
    LaunchedEffect(searchKeyboardOpen) {
        if (searchKeyboardOpen) {
            withFrameNanos { }
            runCatching { keyboardFirstKey.requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .tvPanelSurface(shape = TvStyle.panelShape(), overVideo = onClose != null)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TvRightPanelTabBar(
            tabs = tabs,
            activeTab = activeTab,
            activeTabRequester = focusRequester ?: activeTabRequester,
            onSelectTab = onSelectTab,
            onClose = onClose,
        )
        when (activeTab) {
            TvWatchRightTab.NEXT,
            TvWatchRightTab.FROM_CREATOR,
            TvWatchRightTab.SHORTS,
            -> TvWatchQueueTabBody(
                tab = activeTab,
                watchState = watchState,
                creatorId = currentVideo.channel?.id,
                firstRequester = firstContentRequester,
                onPlayRelated = onPlayRelated,
                onLoadMore = { watchModel.loadMoreRelated() },
                onRetry = { watchModel.retry() },
            )
            TvWatchRightTab.COMMENTS -> TvWatchCommentsTabBody(
                watchModel = watchModel,
                watchState = watchState,
                videoId = currentVideo.id,
                durationMs = durationMs,
                sortMode = sortMode,
                onSortMode = { sortMode = it },
                query = commentQuery,
                onQueryChange = { commentQuery = it },
                keyboardOpen = searchKeyboardOpen,
                onKeyboardOpen = onSearchKeyboardOpen,
                keyboardFirstKey = keyboardFirstKey,
                firstRequester = firstContentRequester,
            )
            TvWatchRightTab.CHAT -> TvLiveChatPanel(
                watchModel = watchModel,
                videoId = currentVideo.id,
                isLive = currentVideo.isLive || watchState.page?.chatToken != null,
                chatToken = watchState.page?.chatToken,
                firstRequester = firstContentRequester,
                ended = ended,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun TvRightPanelTabBar(
    tabs: List<TvWatchRightTab>,
    activeTab: TvWatchRightTab,
    activeTabRequester: FocusRequester,
    onSelectTab: (TvWatchRightTab) -> Unit,
    onClose: (() -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(vertical = 2.dp),
        ) {
            itemsIndexed(tabs, key = { _, t -> t.name }) { _, tab ->
                val mod = if (tab == activeTab) Modifier.focusRequester(activeTabRequester) else Modifier
                TvWatchTabChip(
                    label = tab.label,
                    selected = tab == activeTab,
                    onClick = { onSelectTab(tab) },
                    modifier = mod,
                )
            }
        }
        if (onClose != null) {
            TvWatchTabChip(
                label = "Close",
                selected = false,
                onClick = onClose,
            )
        }
    }
}

@Composable
private fun TvWatchQueueTabBody(
    tab: TvWatchRightTab,
    watchState: WatchState,
    creatorId: String?,
    firstRequester: FocusRequester,
    onPlayRelated: (Video) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
) {
    val videos = remember(watchState.related, tab, creatorId) {
        TvWatchLogic.filterQueue(watchState.related, tab, creatorId)
    }
    if (videos.isEmpty()) {
        val state = when {
            watchState.loading -> TvContentState.Loading
            watchState.error != null -> errorToTvContentState(watchState.error.orEmpty(), onRetry)
            tab == TvWatchRightTab.FROM_CREATOR -> TvContentState.Empty("No videos from this creator")
            tab == TvWatchRightTab.SHORTS -> TvContentState.Empty("No Shorts here")
            else -> TvContentState.Empty("No related videos")
        }
        TvStateView(
            state = state,
            focusRequester = firstRequester,
            fillMaxSize = false,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )
        return
    }
    Column(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            TvRelatedList(
                videos = videos,
                firstRequester = firstRequester,
                onPlay = onPlayRelated,
            )
        }
        if (tab == TvWatchRightTab.NEXT && watchState.relatedContinuation != null) {
            Spacer(Modifier.height(8.dp))
            TvWatchTabChip(
                label = "Load more",
                selected = false,
                onClick = onLoadMore,
            )
        }
    }
}

@Composable
private fun TvWatchCommentsTabBody(
    watchModel: WatchModel,
    watchState: WatchState,
    videoId: String,
    durationMs: Long,
    sortMode: TvCommentSortMode,
    onSortMode: (TvCommentSortMode) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    keyboardOpen: Boolean,
    onKeyboardOpen: (Boolean) -> Unit,
    keyboardFirstKey: FocusRequester,
    firstRequester: FocusRequester,
) {
    val commentsState by watchModel.talk.state.collectAsState()
    LaunchedEffect(watchModel, videoId, watchState.page?.commentsToken) {
        watchModel.openComments()
    }
    val onRetry: () -> Unit = {
        if (commentsState.failed) watchModel.talk.retry() else watchModel.openComments()
    }

    TvCommentSortRow(
        sortMode = sortMode,
        onSelectMode = { mode ->
            onSortMode(mode)
            TvWatchLogic.findSortOption(commentsState.sort, mode)?.let { watchModel.talk.sort(it) }
        },
    )
    TvCommentSearchBar(
        query = query,
        keyboardOpen = keyboardOpen,
        onToggleKeyboard = { onKeyboardOpen(!keyboardOpen) },
        onClear = { onQueryChange("") },
    )
    if (keyboardOpen) {
        TvOnScreenKeyboard(
            onKey = { key -> onQueryChange(TvKeyboardLogic.applyKey(query, key)) },
            onSubmit = { onKeyboardOpen(false) },
            submitLabel = "Done",
            firstKeyRequester = keyboardFirstKey,
        )
    }

    val baseState = commentsStateFor(commentsState, watchState.loading, onRetry)
    if (baseState != null) {
        TvStateView(
            state = baseState,
            focusRequester = firstRequester,
            fillMaxSize = false,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        return
    }

    val displayed = remember(commentsState.comments, sortMode, durationMs, query) {
        val sorted = TvWatchLogic.sortCommentsForMode(commentsState.comments, sortMode, durationMs)
        TvWatchLogic.filterComments(sorted, query)
    }
    if (displayed.isEmpty()) {
        TvStateView(
            state = TvContentState.Empty("No matching comments"),
            focusRequester = firstRequester,
            fillMaxSize = false,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        return
    }

    val filteredState = remember(commentsState, displayed) {
        commentsState.copy(comments = displayed)
    }
    TvCommentsList(
        state = filteredState,
        talk = watchModel.talk,
        firstRequester = firstRequester,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun TvCommentSortRow(
    sortMode: TvCommentSortMode,
    onSelectMode: (TvCommentSortMode) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TvCommentSortMode.entries.forEach { mode ->
            TvWatchTabChip(
                label = mode.label,
                selected = mode == sortMode,
                onClick = { onSelectMode(mode) },
            )
        }
    }
}

@Composable
private fun TvCommentSearchBar(
    query: String,
    keyboardOpen: Boolean,
    onToggleKeyboard: () -> Unit,
    onClear: () -> Unit,
) {
    val searchInteraction = remember { MutableInteractionSource() }
    var searchFocused by remember { mutableStateOf(false) }
    val fg = if (searchFocused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .semantics { contentDescription = "Search comments" }
                .onFocusChanged { searchFocused = it.isFocused }
                .tvChipSurface(shape = CircleShape, focused = searchFocused, selected = keyboardOpen)
                .clickable(interactionSource = searchInteraction, indication = TilePress, role = Role.Button, onClick = onToggleKeyboard)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(imageVector = OrielIcons.Search, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = query.ifBlank { "Search comments" },
                style = MaterialTheme.typography.bodySmall,
                color = if (query.isBlank() && !searchFocused) MaterialTheme.colorScheme.onSurfaceVariant else fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (query.isNotEmpty()) {
            TvWatchTabChip(label = "Clear", selected = false, onClick = onClear)
        }
    }
}

@Composable
internal fun TvWatchTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val targetFg = when {
        focused -> MaterialTheme.colorScheme.onPrimary
        selected -> accent()
        else -> MaterialTheme.colorScheme.onSurface
    }
    val fg by animateColorAsState(targetFg, TvStyle.colorSpec(), label = "tvWatchTabFg")

    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = fg,
        maxLines = 1,
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .tvChipSurface(shape = CircleShape, focused = focused, selected = selected)
            .clickable(interactionSource = interaction, indication = TilePress, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
