package app.pluto.ui.tv

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.pluto.core.model.Video
import app.pluto.graph
import app.pluto.ui.components.ActivityIndicator
import app.pluto.ui.i18n.Text
import app.pluto.ui.theme.TilePress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SHORTS_FEED_COLUMNS = 5

@Composable
internal fun TvShortsFeedPane(
    rememberedKey: String?,
    shouldEnterContent: Boolean,
    onEnterConsumed: () -> Unit,
    emptyFocusRequester: FocusRequester,
    onItemFocused: (String) -> Unit,
    onMoveLeftToRail: () -> Unit,
    onShortClick: (Video, List<Video>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val graph = LocalContext.current.graph
    val scope = rememberCoroutineScope()
    var videos by remember { mutableStateOf<List<Video>>(emptyList()) }
    var continuation by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    val itemRequesters = remember { HashMap<String, FocusRequester>() }

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        val result = withContext(Dispatchers.IO) { runCatching { graph.yt.shorts(continuation = null, fresh = reloadKey > 0) } }
        loading = false
        result.onSuccess { batch ->
            videos = batch.ids.distinct().map { id -> Video(id = id, title = "", isShort = true) }
            continuation = batch.continuation
        }.onFailure { err ->
            error = err.message ?: "Something went wrong loading this page."
        }
    }

    LaunchedEffect(shouldEnterContent, videos.isNotEmpty()) {
        if (!shouldEnterContent) return@LaunchedEffect
        withFrameNanos { }
        if (videos.isEmpty()) {
            runCatching { emptyFocusRequester.requestFocus() }
        } else {
            val targetId = rememberedKey?.removePrefix("shorts-feed:") ?: videos.first().id
            val requester = itemRequesters[targetId] ?: itemRequesters[videos.first().id]
            requester?.let { runCatching { it.requestFocus() } }
        }
        onEnterConsumed()
    }

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = "Shorts",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        if (videos.isEmpty()) {
            val state = when {
                loading -> TvContentState.Loading
                error != null -> errorToTvContentState(error.orEmpty()) { reloadKey++ }
                else -> TvContentState.Empty("No Shorts available", actionLabel = "Try again", onAction = { reloadKey++ })
            }
            TvStateView(
                state = state,
                focusRequester = emptyFocusRequester,
                onFocused = { onItemFocused("shorts-state") },
                onMoveLeft = onMoveLeftToRail,
                modifier = Modifier.weight(1f),
            )
            return@Column
        }
        TvShortsGrid(
            videos = videos,
            itemRequesters = itemRequesters,
            showLoadMore = continuation != null || loadingMore,
            loadingMore = loadingMore,
            onItemFocused = onItemFocused,
            onMoveLeftToRail = onMoveLeftToRail,
            onShortClick = onShortClick,
            onLoadMore = {
                val token = continuation ?: return@TvShortsGrid
                if (loadingMore) return@TvShortsGrid
                loadingMore = true
                scope.launch {
                    val more = withContext(Dispatchers.IO) { runCatching { graph.yt.shorts(continuation = token) }.getOrNull() }
                    loadingMore = false
                    if (more != null) {
                        val next = more.ids.map { id -> Video(id = id, title = "", isShort = true) }
                        videos = (videos + next).distinctBy { it.id }
                        continuation = more.continuation
                    }
                }
            },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TvShortsGrid(
    videos: List<Video>,
    itemRequesters: MutableMap<String, FocusRequester>,
    showLoadMore: Boolean,
    loadingMore: Boolean,
    onItemFocused: (String) -> Unit,
    onMoveLeftToRail: () -> Unit,
    onShortClick: (Video, List<Video>) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = remember(videos) { videos.chunked(SHORTS_FEED_COLUMNS) }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        itemsIndexed(rows, key = { i, r -> "shorts-row-$i:${r.first().id}" }) { _, rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                rowItems.forEachIndexed { colIndex, shortVideo ->
                    val requester = remember(shortVideo.id) { itemRequesters.getOrPut(shortVideo.id) { FocusRequester() } }
                    TvShortCard(
                        video = shortVideo,
                        onClick = { onShortClick(shortVideo, videos) },
                        modifier = Modifier.focusRequester(requester),
                        onFocused = { onItemFocused("shorts-feed:${shortVideo.id}") },
                        onMoveLeft = if (colIndex == 0) onMoveLeftToRail else null,
                    )
                }
            }
        }
        if (showLoadMore) {
            item(key = "shorts-load-more") {
                TvShortsLoadMoreRow(loading = loadingMore, onLoadMore = onLoadMore)
            }
        }
    }
}

@Composable
private fun TvShortsLoadMoreRow(
    loading: Boolean,
    onLoadMore: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            ActivityIndicator(size = 22.dp)
        } else {
            Text(
                text = "Load more",
                style = MaterialTheme.typography.labelLarge,
                color = if (focused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .onFocusChanged { focused = it.isFocused }
                    .tvChipSurface(shape = CircleShape, focused = focused, selected = false)
                    .clickable(interactionSource = interaction, indication = TilePress, role = Role.Button, onClick = onLoadMore)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }
    }
}
