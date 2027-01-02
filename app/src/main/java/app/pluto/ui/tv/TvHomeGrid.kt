package app.pluto.ui.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pluto.core.model.Channel
import app.pluto.core.model.Post
import app.pluto.core.model.Video
import app.pluto.ui.i18n.Text

private val GridGap = 14.dp
private const val VIDEO_COLUMNS = 4
private const val SHORTS_COLUMNS = 7

internal class TvHomeGridCallbacks(
    val onItemFocused: (String) -> Unit,
    val onMoveLeftToRail: () -> Unit,
    val onVideoClick: (Video) -> Unit,
    val onShortClick: ((Video, List<Video>) -> Unit)?,
)

private data class GridLine(
    val row: TvFeedRow,
    val lineIndex: Int,
    val items: List<Triple<String, Any, Int>>,
)

private data class TvGridCellData(
    val key: String,
    val row: TvFeedRow,
    val item: Any,
    val firstColumn: Boolean,
    val cellWidth: Dp,
    val focusRequester: FocusRequester,
)

@Composable
internal fun TvHomeShelvesGrid(
    rows: List<TvFeedRow>,
    rememberedKey: String?,
    enterSignal: Int,
    onEnterConsumed: () -> Unit,
    callbacks: TvHomeGridCallbacks,
    modifier: Modifier = Modifier,
) {
    val lines = remember(rows) { buildGridLines(rows) }
    val listState = rememberLazyListState()
    val requesters = remember { HashMap<String, FocusRequester>() }

    LaunchedEffect(enterSignal, rows) {
        if (enterSignal <= 0 || rows.isEmpty()) return@LaunchedEffect
        val targetKey = resolveEnterKey(rows, rememberedKey)
        val lineIndex = lines.indexOfFirst { line -> line.items.any { it.first == targetKey } }
        if (lineIndex >= 0) listState.scrollToItem(lineIndex)
        withFrameNanos { }
        withFrameNanos { }
        requesters[targetKey]?.let { requester -> runCatching { requester.requestFocus() } }
        onEnterConsumed()
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        itemsIndexed(lines, key = { _, line -> "${line.row.key}:${line.lineIndex}" }) { _, line ->
            Column(modifier = Modifier.fillMaxWidth()) {
                if (line.lineIndex == 0) {
                    line.row.title?.takeIf { it.isNotBlank() }?.let { title ->
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
                TvGridLineView(line = line, callbacks = callbacks, requesters = requesters)
            }
        }
    }
}

@Composable
private fun TvGridLineView(
    line: GridLine,
    callbacks: TvHomeGridCallbacks,
    requesters: MutableMap<String, FocusRequester>,
) {
    val columns = columnsFor(line.row)
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val cellWidth = (maxWidth - GridGap * (columns - 1)) / columns
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(GridGap),
        ) {
            line.items.forEach { (key, item, indexInRow) ->
                val requester = requesters[key] ?: remember(key) {
                    FocusRequester().also { requesters[key] = it }
                }
                TvGridCellView(
                    cell = TvGridCellData(
                        key = key,
                        row = line.row,
                        item = item,
                        firstColumn = indexInRow % columns == 0,
                        cellWidth = cellWidth,
                        focusRequester = requester,
                    ),
                    callbacks = callbacks,
                )
            }
        }
    }
}

@Composable
private fun TvGridCellView(cell: TvGridCellData, callbacks: TvHomeGridCallbacks) {
    val onFocused = { callbacks.onItemFocused(cell.key) }
    val moveLeft = if (cell.firstColumn) callbacks.onMoveLeftToRail else null
    val baseModifier = Modifier.focusRequester(cell.focusRequester)
    when (cell.row) {
        is TvFeedRow.Videos -> {
            val video = cell.item as Video
            val onClick = { callbacks.onVideoClick(video) }
            TvVideoCard(video, onClick, baseModifier, width = cell.cellWidth, onFocused = onFocused, onMoveLeft = moveLeft)
        }
        is TvFeedRow.Shorts -> {
            val video = cell.item as Video
            val queue = shortQueue(cell.row.items)
            val onClick = {
                if (video.isShort && callbacks.onShortClick != null) callbacks.onShortClick(video, queue) else callbacks.onVideoClick(video)
            }
            TvShortCard(video, onClick, baseModifier, width = cell.cellWidth, onFocused = onFocused, onMoveLeft = moveLeft)
        }
        is TvFeedRow.Playlists -> {
            val playlist = cell.item as TvPlaylistItem
            TvPlaylistCard(playlist, {}, baseModifier, width = cell.cellWidth, onFocused = onFocused, onMoveLeft = moveLeft)
        }
        is TvFeedRow.Channels -> {
            val channel = cell.item as Channel
            TvChannelCard(channel, {}, baseModifier, width = cell.cellWidth, onFocused = onFocused, onMoveLeft = moveLeft)
        }
        is TvFeedRow.Posts -> {
            val post = cell.item as Post
            val openPost = LocalTvPostOpener.current
            TvPostCard(post, { openPost?.invoke(post) }, baseModifier, onFocused = onFocused, onMoveLeft = moveLeft)
        }
    }
}

private fun columnsFor(row: TvFeedRow): Int = if (row is TvFeedRow.Shorts) SHORTS_COLUMNS else VIDEO_COLUMNS

private fun itemsOfRow(row: TvFeedRow): List<Pair<String, Any>> = when (row) {
    is TvFeedRow.Videos -> row.items.map { "${row.key}:${it.id}" to (it as Any) }
    is TvFeedRow.Shorts -> row.items.map { "${row.key}:${it.id}" to (it as Any) }
    is TvFeedRow.Playlists -> row.items.map { "${row.key}:${it.id}" to (it as Any) }
    is TvFeedRow.Channels -> row.items.map { "${row.key}:${it.id}" to (it as Any) }
    is TvFeedRow.Posts -> row.items.map { "${row.key}:${it.id}" to (it as Any) }
}

private fun buildGridLines(rows: List<TvFeedRow>): List<GridLine> = buildList {
    rows.forEach { row ->
        val columns = columnsFor(row)
        itemsOfRow(row).chunked(columns).forEachIndexed { lineIndex, chunk ->
            val indexed = chunk.mapIndexed { col, (key, item) -> Triple(key, item, lineIndex * columns + col) }
            add(GridLine(row = row, lineIndex = lineIndex, items = indexed))
        }
    }
}

private fun resolveEnterKey(rows: List<TvFeedRow>, rememberedKey: String?): String {
    val keys = rows.flatMap { row -> itemsOfRow(row).map { it.first } }
    if (keys.isEmpty()) return ""
    if (rememberedKey == null) return keys.first()
    return if (keys.contains(rememberedKey)) rememberedKey else keys.first()
}
