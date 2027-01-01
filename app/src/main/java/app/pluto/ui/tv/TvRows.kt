package app.pluto.ui.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import app.pluto.core.model.Channel
import app.pluto.core.model.Post
import app.pluto.core.model.Video
import app.pluto.ui.i18n.Text

private data class RowItemRef(
    val rowIndex: Int,
    val itemIndex: Int,
    val key: String,
)

@Composable
fun TvRowsPane(
    rows: List<TvFeedRow>,
    rememberedKey: String?,
    shouldEnterContent: Boolean,
    onEnterConsumed: () -> Unit,
    onItemFocused: (String) -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
    modifier: Modifier = Modifier,
    onPlaylistClick: (TvPlaylistItem) -> Unit = {},
    onChannelClick: (Channel) -> Unit = {},
    footerState: TvContentState? = null,
    footerFocusRequester: FocusRequester? = null,
    onShortClick: ((Video, List<Video>) -> Unit)? = null,
    onPostClick: ((Post) -> Unit)? = null,
    onMoveUpFromFirstRow: (() -> Unit)? = null,
    onFooterFocused: () -> Unit = {},
) {
    val openPost = onPostClick ?: LocalTvPostOpener.current ?: {}
    val openShort = onShortClick ?: LocalTvShortOpener.current
    val columnState = rememberLazyListState()
    val rowStates = remember { HashMap<String, LazyListState>() }
    val itemRequesters = remember { HashMap<String, FocusRequester>() }
    val allRefs = remember(rows) { buildRowItemRefs(rows) }

    LaunchedEffect(shouldEnterContent, allRefs.isNotEmpty()) {
        if (!shouldEnterContent || allRefs.isEmpty()) return@LaunchedEffect
        val keys = allRefs.map { it.key }
        val targetIdx = TvFocusOrder.resolveInitialItemIndex(keys, rememberedKey)
        val target = allRefs.getOrNull(targetIdx) ?: return@LaunchedEffect
        columnState.scrollToItem(target.rowIndex)
        rows.getOrNull(target.rowIndex)?.let { row ->
            rowStates[row.key]?.scrollToItem(target.itemIndex)
        }
        withFrameNanos { }
        itemRequesters[target.key]?.let { requester ->
            runCatching { requester.requestFocus() }
        }
        onEnterConsumed()
    }

    LazyColumn(
        state = columnState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        itemsIndexed(rows, key = { _, row -> row.key }) { rowIndex, row ->
            val rowState = remember(row.key) { rowStates.getOrPut(row.key) { LazyListState() } }
            val moveUp = if (rowIndex == 0) onMoveUpFromFirstRow else null
            Column(modifier = Modifier.fillMaxWidth().moveUpFirstRow(moveUp)) {
                row.title?.takeIf { it.isNotBlank() }?.let { title ->
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                }
                when (row) {
                    is TvFeedRow.Videos -> TvVideoRow(
                        rowKey = row.key,
                        items = row.items,
                        rowState = rowState,
                        itemRequesters = itemRequesters,
                        onItemFocused = onItemFocused,
                        onMoveLeftToRail = onMoveLeftToRail,
                        onVideoClick = onVideoClick,
                        shortsStyle = row.isShorts,
                    )
                    is TvFeedRow.Shorts -> TvVideoRow(
                        rowKey = row.key,
                        items = row.items,
                        rowState = rowState,
                        itemRequesters = itemRequesters,
                        onItemFocused = onItemFocused,
                        onMoveLeftToRail = onMoveLeftToRail,
                        onVideoClick = onVideoClick,
                        onShortClick = openShort,
                        shortsStyle = true,
                    )
                    is TvFeedRow.Playlists -> TvPlaylistRow(
                        row = row,
                        rowState = rowState,
                        itemRequesters = itemRequesters,
                        onItemFocused = onItemFocused,
                        onMoveLeftToRail = onMoveLeftToRail,
                        onPlaylistClick = onPlaylistClick,
                    )
                    is TvFeedRow.Channels -> TvChannelRow(
                        row = row,
                        rowState = rowState,
                        itemRequesters = itemRequesters,
                        onItemFocused = onItemFocused,
                        onMoveLeftToRail = onMoveLeftToRail,
                        onChannelClick = onChannelClick,
                    )
                    is TvFeedRow.Posts -> TvPostRow(
                        row = row,
                        rowState = rowState,
                        itemRequesters = itemRequesters,
                        onItemFocused = onItemFocused,
                        onMoveLeftToRail = onMoveLeftToRail,
                        onPostClick = openPost,
                    )
                }
            }
        }
        if (footerState != null) {
            item(key = "footer-state") {
                TvStateView(
                    state = footerState,
                    focusRequester = footerFocusRequester,
                    onFocused = onFooterFocused,
                    onMoveLeft = onMoveLeftToRail,
                    fillMaxSize = false,
                )
            }
        }
    }
}

@Composable
private fun TvVideoRow(
    rowKey: String,
    items: List<Video>,
    rowState: LazyListState,
    itemRequesters: MutableMap<String, FocusRequester>,
    onItemFocused: (String) -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
    onShortClick: ((Video, List<Video>) -> Unit)? = null,
    shortsStyle: Boolean = false,
) {
    val rowShorts = remember(items) { shortQueue(items) }
    LazyRow(
        state = rowState,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        itemsIndexed(items, key = { _, v -> "$rowKey:${v.id}" }) { index, video ->
            val itemKey = "$rowKey:${video.id}"
            val requester = remember(itemKey) {
                itemRequesters.getOrPut(itemKey) { FocusRequester() }
            }
            val moveLeft = leftTargetOrNull(index, items.size, onMoveLeftToRail)
            val onClick: () -> Unit = {
                if (video.isShort && onShortClick != null) onShortClick(video, rowShorts) else onVideoClick(video)
            }
            if (shortsStyle) {
                TvShortCard(
                    video = video,
                    onClick = onClick,
                    modifier = Modifier.focusRequester(requester),
                    onFocused = { onItemFocused(itemKey) },
                    onMoveLeft = moveLeft,
                )
            } else {
                TvVideoCard(
                    video = video,
                    onClick = onClick,
                    modifier = Modifier.focusRequester(requester),
                    onFocused = { onItemFocused(itemKey) },
                    onMoveLeft = moveLeft,
                )
            }
        }
    }
}

@Composable
private fun TvPlaylistRow(
    row: TvFeedRow.Playlists,
    rowState: LazyListState,
    itemRequesters: MutableMap<String, FocusRequester>,
    onItemFocused: (String) -> Unit,
    onMoveLeftToRail: () -> Unit,
    onPlaylistClick: (TvPlaylistItem) -> Unit,
) {
    LazyRow(
        state = rowState,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        itemsIndexed(row.items, key = { _, p -> "${row.key}:${p.id}" }) { index, playlist ->
            val itemKey = "${row.key}:${playlist.id}"
            val requester = remember(itemKey) {
                itemRequesters.getOrPut(itemKey) { FocusRequester() }
            }
            val moveLeft = leftTargetOrNull(index, row.items.size, onMoveLeftToRail)
            TvPlaylistCard(
                item = playlist,
                onClick = { onPlaylistClick(playlist) },
                modifier = Modifier.focusRequester(requester),
                onFocused = { onItemFocused(itemKey) },
                onMoveLeft = moveLeft,
            )
        }
    }
}

@Composable
private fun TvChannelRow(
    row: TvFeedRow.Channels,
    rowState: LazyListState,
    itemRequesters: MutableMap<String, FocusRequester>,
    onItemFocused: (String) -> Unit,
    onMoveLeftToRail: () -> Unit,
    onChannelClick: (Channel) -> Unit,
) {
    LazyRow(
        state = rowState,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        itemsIndexed(row.items, key = { _, ch -> "${row.key}:${ch.id}" }) { index, channel ->
            val itemKey = "${row.key}:${channel.id}"
            val requester = remember(itemKey) {
                itemRequesters.getOrPut(itemKey) { FocusRequester() }
            }
            val moveLeft = leftTargetOrNull(index, row.items.size, onMoveLeftToRail)
            TvChannelCard(
                channel = channel,
                onClick = { onChannelClick(channel) },
                modifier = Modifier.focusRequester(requester),
                onFocused = { onItemFocused(itemKey) },
                onMoveLeft = moveLeft,
            )
        }
    }
}

@Composable
private fun TvPostRow(
    row: TvFeedRow.Posts,
    rowState: LazyListState,
    itemRequesters: MutableMap<String, FocusRequester>,
    onItemFocused: (String) -> Unit,
    onMoveLeftToRail: () -> Unit,
    onPostClick: (Post) -> Unit,
) {
    LazyRow(
        state = rowState,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        itemsIndexed(row.items, key = { _, p -> "${row.key}:${p.id}" }) { index, post ->
            val itemKey = "${row.key}:${post.id}"
            val requester = remember(itemKey) {
                itemRequesters.getOrPut(itemKey) { FocusRequester() }
            }
            val moveLeft = leftTargetOrNull(index, row.items.size, onMoveLeftToRail)
            TvPostCard(
                post = post,
                onClick = { onPostClick(post) },
                modifier = Modifier.focusRequester(requester),
                onFocused = { onItemFocused(itemKey) },
                onMoveLeft = moveLeft,
            )
        }
    }
}

private fun leftTargetOrNull(index: Int, count: Int, onMoveLeftToRail: () -> Unit): (() -> Unit)? =
    if (TvFocusOrder.resolveHorizontalTarget(index, count, TvFocusDirection.LEFT) == TvFocusTarget.Rail) {
        onMoveLeftToRail
    } else {
        null
    }

private fun buildRowItemRefs(rows: List<TvFeedRow>): List<RowItemRef> = buildList {
    rows.forEachIndexed { rowIndex, row ->
        when (row) {
            is TvFeedRow.Videos -> row.items.forEachIndexed { itemIndex, video ->
                add(RowItemRef(rowIndex, itemIndex, "${row.key}:${video.id}"))
            }
            is TvFeedRow.Playlists -> row.items.forEachIndexed { itemIndex, playlist ->
                add(RowItemRef(rowIndex, itemIndex, "${row.key}:${playlist.id}"))
            }
            is TvFeedRow.Shorts -> row.items.forEachIndexed { itemIndex, video ->
                add(RowItemRef(rowIndex, itemIndex, "${row.key}:${video.id}"))
            }
            is TvFeedRow.Channels -> row.items.forEachIndexed { itemIndex, channel ->
                add(RowItemRef(rowIndex, itemIndex, "${row.key}:${channel.id}"))
            }
            is TvFeedRow.Posts -> row.items.forEachIndexed { itemIndex, post ->
                add(RowItemRef(rowIndex, itemIndex, "${row.key}:${post.id}"))
            }
        }
    }
}

private fun Modifier.moveUpFirstRow(onMoveUp: (() -> Unit)?): Modifier =
    if (onMoveUp == null) {
        this
    } else {
        onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                onMoveUp()
                true
            } else {
                false
            }
        }
    }
