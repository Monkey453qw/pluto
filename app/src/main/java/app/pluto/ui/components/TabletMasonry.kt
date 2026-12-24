package app.pluto.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pluto.core.model.Feed
import app.pluto.core.model.Item
import app.pluto.core.model.Post
import app.pluto.core.model.ShelfKind
import app.pluto.core.model.Video
import app.pluto.ui.components.LocalShortsFeed

private class MasonryEntry(
    val item: Item?,
    val header: String?,
    val span: Int,
    val shortsFeed: List<String>,
)

private const val CHUNK = 14

/**
 * A tablet's Home feed: an irregular masonry of wide video cards, tall Shorts tiles and
 * text or image posts, with section titles spanning the full width. Each chunk of the feed
 * is one lazy list item, so paging, scroll state and the page's pull to refresh stay as
 * they are on phones.
 */
fun LazyListScope.tabletMasonry(feed: Feed, keyPrefix: String, columns: Int) {
    val allShorts = feed.shelves.flatMap { it.items }.filter { it is Video && it.isShort }.map { it.id }.distinct()
    val entries = ArrayList<MasonryEntry>()
    var videos = 0
    feed.shelves.forEach { shelf ->
        val shelfShorts = shelf.items.filter { it is Video && it.isShort }.map { it.id }.ifEmpty { allShorts }
        if (shelf.kind == ShelfKind.SHORTS && !shelf.title.isNullOrBlank()) {
            entries += MasonryEntry(null, shelf.title, columns, shelfShorts)
        }
        val items = shelf.items.distinctBy { it.id }
        items.forEach { item ->
            val small = shelf.kind == ShelfKind.SHORTS || shelf.kind == ShelfKind.SHORTS_GRID
            val wide = item is Video && !item.isShort && !small
            val span = if (columns >= 3 && wide && videos % 5 == 4) 2 else 1
            if (wide) videos++
            entries += MasonryEntry(item, null, span.coerceAtMost(columns), shelfShorts)
        }
    }
    val chunks = entries.chunked(CHUNK)
    items(
        chunks.size,
        key = { "$keyPrefix-masonry-$it" },
        contentType = { "masonry$columns" },
    ) { index ->
        val chunk = chunks[index]
        MasonryFlow(
            columns = columns,
            spacing = FEED_GAP,
            spans = chunk.map { it.span },
            modifier = Modifier.fillMaxWidth().padding(horizontal = FEED_GAP, vertical = FEED_GAP / 2),
        ) {
            chunk.forEach { entry ->
                CompositionLocalProvider(LocalShortsFeed provides entry.shortsFeed) {
                    MasonryTile(entry)
                }
            }
        }
    }
}

@Composable
private fun MasonryTile(entry: MasonryEntry) {
    val title = entry.header
    if (title != null) {
        SectionHeader(title)
        return
    }
    when (val item = entry.item) {
        is Video -> if (item.isShort) {
            ShortCard(item, Modifier.fillMaxWidth(), width = null, corner = CARD_CORNER)
        } else {
            FeedCard(item, CardSize.HALF, Modifier.fillMaxWidth())
        }
        is Post -> PostCard(item, Modifier.fillMaxWidth(), inset = false)
        null -> Unit
        else -> Box(Modifier.fillMaxWidth()) { ItemCard(item) }
    }
}

/**
 * Lays children into [columns] equal columns, each at the top of the shortest column that can
 * hold it. A child with a larger span takes that many neighbouring columns and starts below
 * them all, so section titles run the full width. Heights follow the cards' own content.
 */
@Composable
private fun MasonryFlow(columns: Int, spacing: Dp, spans: List<Int>, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val gap = spacing.roundToPx()
        val width = constraints.maxWidth
        val columnWidth = ((width - gap * (columns - 1)) / columns).coerceAtLeast(1)
        val heights = IntArray(columns)
        val placed = ArrayList<Pair<Placeable, Pair<Int, Int>>>()
        var bottom = 0
        measurables.forEachIndexed { i, measurable ->
            val span = spans.getOrElse(i) { 1 }.coerceIn(1, columns)
            val itemWidth = columnWidth * span + gap * (span - 1)
            val placeable = measurable.measure(Constraints(minWidth = itemWidth, maxWidth = itemWidth))
            var bestCol = 0
            var bestTop = Int.MAX_VALUE
            for (c in 0..(columns - span)) {
                val top = (c until c + span).maxOf { heights[it] }
                if (top < bestTop) { bestTop = top; bestCol = c }
            }
            val top = if (bestTop == Int.MAX_VALUE) 0 else bestTop
            for (c in bestCol until bestCol + span) heights[c] = top + placeable.height + gap
            placed += placeable to (bestCol to top)
            bottom = maxOf(bottom, top + placeable.height)
        }
        layout(width, bottom.coerceAtLeast(0)) {
            placed.forEach { (p, at) ->
                val x = at.first * (columnWidth + gap)
                p.place(x, at.second)
            }
        }
    }
}
