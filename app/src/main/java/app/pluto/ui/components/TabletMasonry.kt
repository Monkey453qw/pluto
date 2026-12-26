package app.pluto.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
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

/** One tile of the tablet masonry: a single item, a pair of small videos, or a Shorts poster. */
internal data class MasonryEntry(
    val items: List<Item> = emptyList(),
    val span: Int = 1,
    val shortsFeed: List<String> = emptyList(),
    val pair: Boolean = false,
)

/** One section of the tablet Home feed: a run of masonry tiles, or the Shorts shelf. */
internal sealed interface TabletHomeSection {
    data class Masonry(val items: List<Item>, val shortsFeed: List<String>) : TabletHomeSection
    data class Shorts(val shorts: List<Video>) : TabletHomeSection
}

/** Every normal video is widened to two columns at this point in each run of five, to keep heights varied. */
private const val WIDE_EVERY = 5
private const val PAIR_AT = 2

private val TABLET_MASONRY_GAP = 12.dp
private val TABLET_MASONRY_PADDING = 16.dp
private val SHORTS_SHELF_CARD_WIDTH = 118.dp
private val SHORTS_SHELF_GAP = 12.dp
private const val SHORTS_SHELF_ASPECT = 9f / 14f

/**
 * A tablet's Home feed: masonry runs of wide video cards, small two-up video pairs and posts,
 * with Shorts kept in their own horizontal shelf between runs. Every next masonry card goes into
 * the currently shortest column, so no column is left with a black gap between chunks.
 */
fun LazyListScope.tabletHome(feed: Feed, keyPrefix: String, columns: Int) {
    tabletHomeSections(feed).forEachIndexed { index, section ->
        when (section) {
            is TabletHomeSection.Masonry -> tabletMasonryRun(
                items = section.items,
                key = "$keyPrefix-masonry-$index",
                shortsFeed = section.shortsFeed,
                columns = columns,
            )
            is TabletHomeSection.Shorts -> item(key = "$keyPrefix-shorts", contentType = "shortsShelf") {
                TabletShortsShelf(section.shorts)
            }
        }
    }
}

/** The feed split at its Shorts shelf: short videos never enter the main masonry stream. */
internal fun tabletHomeSections(feed: Feed): List<TabletHomeSection> {
    val allShorts = feed.shelves.flatMap { it.items.filterIsInstance<Video>().filter { it.isShort } }.distinctBy { it.id }
    val shortsIds = allShorts.map { it.id }
    val sections = ArrayList<TabletHomeSection>()
    val seen = HashSet<String>()
    val items = ArrayList<Item>()
    fun flush() {
        if (items.isEmpty()) return
        sections += TabletHomeSection.Masonry(items.toList(), shortsIds)
        items.clear()
    }
    var shortsPlaced = false
    for (shelf in feed.shelves) {
        if (shelf.kind != ShelfKind.SHORTS) {
            collectTabletItems(shelf.items, seen, items)
        } else if (!shortsPlaced && allShorts.isNotEmpty()) {
            flush()
            sections += TabletHomeSection.Shorts(allShorts)
            shortsPlaced = true
        }
    }
    if (!shortsPlaced && allShorts.isNotEmpty()) {
        flush()
        sections += TabletHomeSection.Shorts(allShorts)
    }
    flush()
    return sections
}

/** Adds a shelf's non-Shorts items that were not seen before. */
private fun collectTabletItems(source: List<Item>, seen: MutableSet<String>, target: MutableList<Item>) {
    for (item in source) {
        if (item is Video && item.isShort) continue
        if (seen.add(item.id)) target += item
    }
}

/** One masonry run: the same varied cards as before, with no Shorts mixed in. */
private fun LazyListScope.tabletMasonryRun(items: List<Item>, key: String, shortsFeed: List<String>, columns: Int) {
    if (items.isEmpty()) return
    item(key = key, contentType = "masonry$columns") {
        val entries = masonryEntries(items, columns, shortsFeed)
        MasonryFlow(
            columns = columns,
            spacing = TABLET_MASONRY_GAP,
            spans = entries.map { it.span },
            modifier = Modifier.fillMaxWidth().padding(horizontal = TABLET_MASONRY_PADDING, vertical = FEED_GAP / 2),
        ) {
            entries.forEach { entry ->
                CompositionLocalProvider(LocalShortsFeed provides entry.shortsFeed) { MasonryTile(entry) }
            }
        }
    }
}

@Composable
private fun TabletShortsShelf(shorts: List<Video>) {
    val distinct = remember(shorts) { shorts.distinctBy { it.id } }
    val ids = remember(distinct) { distinct.map { it.id } }
    CompositionLocalProvider(LocalShortsFeed provides ids) {
        Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 18.dp)) {
            SectionHeader("Shorts", icon = OrielIcons.Shorts)
            LazyRow(
                contentPadding = PaddingValues(horizontal = TABLET_MASONRY_PADDING),
                horizontalArrangement = Arrangement.spacedBy(SHORTS_SHELF_GAP),
            ) {
                items(distinct, key = { it.id }, contentType = { "short" }) {
                    ShortCard(
                        it,
                        width = SHORTS_SHELF_CARD_WIDTH,
                        corner = CARD_CORNER,
                        aspectRatio = SHORTS_SHELF_ASPECT,
                    )
                }
            }
        }
    }
}

/** Videos from a library/queue/history list, arranged with the same varied cards as Home. */
fun LazyListScope.tabletMasonryVideos(videos: List<Video>, keyPrefix: String, columns: Int) {
    if (videos.isEmpty()) return
    item(key = "$keyPrefix-masonry", contentType = "masonry$columns") {
        val entries = masonryVideoEntries(videos, columns)
        MasonryFlow(
            columns = columns,
            spacing = FEED_GAP,
            spans = entries.map { it.span },
            modifier = Modifier.fillMaxWidth().padding(horizontal = FEED_GAP, vertical = FEED_GAP / 2),
        ) {
            entries.forEach { entry ->
                CompositionLocalProvider(LocalShortsFeed provides entry.shortsFeed) { MasonryTile(entry) }
            }
        }
    }
}

/** Compact shortest-column grid for heterogeneous library tiles (playlists/channels). */
fun <T> LazyListScope.tabletMasonryItems(
    values: List<T>,
    keyPrefix: String,
    columns: Int,
    keyOf: (T) -> String,
    content: @Composable (T) -> Unit,
) {
    if (values.isEmpty()) return
    item(key = "$keyPrefix-masonry", contentType = "$keyPrefix-masonry$columns") {
        MasonryFlow(
            columns = columns,
            spacing = FEED_GAP,
            spans = List(values.size) { 1 },
            modifier = Modifier.fillMaxWidth().padding(horizontal = FEED_GAP, vertical = FEED_GAP / 2),
        ) {
            values.forEach { value ->
                Box(Modifier.fillMaxWidth()) { key(keyOf(value)) { content(value) } }
            }
        }
    }
}

/** Pure video-list variant of Home's ordering rules; useful for regression tests. */
internal fun masonryVideoEntries(videos: List<Video>, columns: Int): List<MasonryEntry> {
    val unique = videos.distinctBy { it.id }
    val shorts = unique.filter { it.isShort }.map { it.id }
    val raw = unique.map { video -> MasonryEntry(items = listOf(video), shortsFeed = shorts) }
    return arrangeEntries(raw, columns)
}

/** The feed's non-Short items in masonry order: every fifth video wide, and some video pairs. */
internal fun masonryEntries(feed: Feed, columns: Int): List<MasonryEntry> {
    val items = feed.shelves.flatMap { it.items }.filterNot { it is Video && it.isShort }
    val shorts = feed.shelves.flatMap { it.items }.filterIsInstance<Video>().filter { it.isShort }.map { it.id }.distinct()
    return masonryEntries(items, columns, shorts)
}

internal fun masonryEntries(items: List<Item>, columns: Int, shortsFeed: List<String>): List<MasonryEntry> =
    arrangeEntries(rawEntries(items, shortsFeed), columns)

private fun rawEntries(items: List<Item>, shortsFeed: List<String>): List<MasonryEntry> {
    val raw = ArrayList<MasonryEntry>()
    val seen = HashSet<String>()
    items.forEach { item ->
        if (item is Video && item.isShort) return@forEach
        if (seen.add(item.id)) raw += MasonryEntry(items = listOf(item), shortsFeed = shortsFeed)
    }
    return raw
}

private fun normalVideo(item: Item?): Video? = (item as? Video)?.takeUnless { it.isShort }

private fun arrangeEntries(raw: List<MasonryEntry>, columns: Int): List<MasonryEntry> {
    val entries = ArrayList<MasonryEntry>()
    var normal = 0
    var i = 0
    while (i < raw.size) {
        val item = raw[i].items.first()
        val pairStart = normal % WIDE_EVERY == PAIR_AT && normalVideo(item) != null && normalVideo(raw.getOrNull(i + 1)?.items?.firstOrNull()) != null
        when {
            pairStart -> {
                entries += MasonryEntry(items = listOf(item, raw[i + 1].items.first()), shortsFeed = raw[i].shortsFeed, pair = true)
                normal += 2
                i += 2
            }
            else -> {
                val wide = columns >= 3 && normalVideo(item) != null && normal % WIDE_EVERY == WIDE_EVERY - 1
                entries += if (wide) raw[i].copy(span = 2.coerceAtMost(columns)) else raw[i]
                if (normalVideo(item) != null) normal++
                i++
            }
        }
    }
    return entries
}

@Composable
private fun MasonryTile(entry: MasonryEntry) {
    if (entry.pair) {
        // Two small cards side by side when the column is wide enough; otherwise one above the other.
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth < 180.dp) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FEED_GAP / 2)) {
                    entry.items.forEach { item -> Box(Modifier.fillMaxWidth()) { ItemTile(item) } }
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FEED_GAP / 2)) {
                    entry.items.forEach { item -> Box(Modifier.weight(1f)) { ItemTile(item) } }
                }
            }
        }
        return
    }
    entry.items.firstOrNull()?.let { ItemTile(it) }
}

@Composable
private fun ItemTile(item: Item) {
    when (item) {
        is Video -> if (item.isShort) {
            ShortCard(item, Modifier.fillMaxWidth(), width = null, corner = CARD_CORNER)
        } else {
            FeedCard(item, CardSize.HALF, Modifier.fillMaxWidth())
        }
        is Post -> PostCard(item, Modifier.fillMaxWidth(), inset = false)
        else -> Box(Modifier.fillMaxWidth()) { ItemCard(item) }
    }
}

/** Where a tile went: its first column and its top. */
internal data class MasonryPlacement(val column: Int, val top: Int)

/** The shortest-column rule, kept apart from Compose so it can be checked directly. */
internal class MasonryColumns(private val columns: Int, private val gap: Int) {
    private val heights = IntArray(columns)
    var bottom = 0
        private set

    /** Where the next card goes and how many columns it can really take without leaving a hole. */
    fun plan(span: Int): MasonrySlot {
        val requested = span.coerceIn(1, columns)
        // A wide card is only safe when every column it covers has exactly the same height;
        // otherwise it would leave a permanent hole above the shorter column.
        val wideColumn = if (requested > 1) {
            (0..columns - requested).firstOrNull { c ->
                (c until c + requested).all { heights[it] == heights[c] }
            }
        } else {
            null
        }
        val column = wideColumn ?: (0 until columns).minByOrNull { heights[it] } ?: 0
        return MasonrySlot(column, heights[column], if (wideColumn != null) requested else 1)
    }

    fun commit(slot: MasonrySlot, height: Int) {
        for (c in slot.column until slot.column + slot.span) heights[c] = slot.top + height + gap
        bottom = maxOf(bottom, slot.top + height)
    }

    fun place(span: Int, height: Int): MasonryPlacement {
        val slot = plan(span)
        commit(slot, height)
        return MasonryPlacement(slot.column, slot.top)
    }
}

/** A planned card: where it starts and the column count it will really use. */
internal data class MasonrySlot(val column: Int, val top: Int, val span: Int)

/**
 * Lays children into [columns] equal columns, each at the top of the shortest column that can
 * hold it. A child with a larger span takes that many neighbouring columns and starts below
 * them all. Heights follow the cards' own content, so the grid fills every gap as it goes.
 */
@Composable
private fun MasonryFlow(columns: Int, spacing: Dp, spans: List<Int>, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val gap = spacing.roundToPx()
        val width = constraints.maxWidth
        val columnWidth = ((width - gap * (columns - 1)) / columns).coerceAtLeast(1)
        val flow = MasonryColumns(columns, gap)
        val placed = ArrayList<Pair<Placeable, MasonrySlot>>()
        measurables.forEachIndexed { i, measurable ->
            val slot = flow.plan(spans.getOrElse(i) { 1 })
            val itemWidth = columnWidth * slot.span + gap * (slot.span - 1)
            val placeable = measurable.measure(Constraints(minWidth = itemWidth, maxWidth = itemWidth))
            flow.commit(slot, placeable.height)
            placed += placeable to slot
        }
        layout(width, flow.bottom.coerceAtLeast(0)) {
            placed.forEach { (p, at) ->
                val x = at.column * (columnWidth + gap)
                p.place(x, at.top)
            }
        }
    }
}
