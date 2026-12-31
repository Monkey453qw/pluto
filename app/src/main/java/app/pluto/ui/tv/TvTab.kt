package app.pluto.ui.tv

import app.pluto.core.model.Feed
import app.pluto.core.model.Playlist
import app.pluto.core.model.ShelfKind
import app.pluto.core.model.Video

sealed class TvTab(val id: String, val label: String) {
    data object Home : TvTab("home", "Home")
    data object Subscriptions : TvTab("subscriptions", "Subscriptions")
    data object You : TvTab("you", "You")
    data object Movies : TvTab("movies", "Movies")

    companion object {
        val entries: List<TvTab> by lazy { listOf(Home, Subscriptions, You, Movies) }

        fun fromId(id: String): TvTab = entries.firstOrNull { it.id == id } ?: Home
    }
}

enum class TvFocusDirection { UP, DOWN, LEFT, RIGHT }

sealed interface TvFocusTarget {
    data object Rail : TvFocusTarget
    data class Item(val index: Int) : TvFocusTarget
    data object Stay : TvFocusTarget
}

data class TvFocusState(
    val selectedTab: TvTab = TvTab.Home,
    val lastFocusedItem: Map<String, String> = emptyMap(),
) {
    fun selectTab(tab: TvTab): TvFocusState = copy(selectedTab = tab)

    fun rememberFocus(tab: TvTab, itemKey: String): TvFocusState =
        if (lastFocusedItem[tab.id] == itemKey) this
        else copy(lastFocusedItem = lastFocusedItem + (tab.id to itemKey))

    fun lastFocusFor(tab: TvTab): String? = lastFocusedItem[tab.id]
}

object TvFocusOrder {
    fun nextRailTab(current: TvTab, direction: TvFocusDirection): TvTab {
        val tabs = TvTab.entries
        val index = tabs.indexOf(current).coerceAtLeast(0)
        return when (direction) {
            TvFocusDirection.UP -> tabs[(index - 1).coerceAtLeast(0)]
            TvFocusDirection.DOWN -> tabs[(index + 1).coerceAtMost(tabs.lastIndex)]
            TvFocusDirection.LEFT, TvFocusDirection.RIGHT -> current
        }
    }

    fun resolveHorizontalTarget(index: Int, count: Int, direction: TvFocusDirection): TvFocusTarget =
        when (direction) {
            TvFocusDirection.LEFT -> if (index <= 0) TvFocusTarget.Rail else TvFocusTarget.Item(index - 1)
            TvFocusDirection.RIGHT -> if (index in 0 until count - 1) TvFocusTarget.Item(index + 1) else TvFocusTarget.Stay
            TvFocusDirection.UP, TvFocusDirection.DOWN -> TvFocusTarget.Stay
        }

    fun resolveInitialItemIndex(keys: List<String>, rememberedKey: String?): Int {
        if (keys.isEmpty()) return -1
        if (rememberedKey == null) return 0
        val found = keys.indexOf(rememberedKey)
        return if (found >= 0) found else 0
    }
}

sealed interface TvFeedRow {
    val key: String
    val title: String?

    data class Videos(
        override val key: String,
        override val title: String?,
        val items: List<Video>,
    ) : TvFeedRow

    data class Playlists(
        override val key: String,
        override val title: String?,
        val items: List<TvPlaylistItem>,
    ) : TvFeedRow
}

data class TvPlaylistItem(
    val id: String,
    val title: String,
    val subtitle: String?,
    val thumbnail: String?,
    val source: Playlist? = null,
)

private const val MAX_ROW_VIDEOS = 12

fun feedToTvRows(feed: Feed, keyPrefix: String): List<TvFeedRow> {
    val rows = ArrayList<TvFeedRow>()
    feed.shelves.forEachIndexed { shelfIndex, shelf ->
        if (shelf.kind == ShelfKind.SHORTS || shelf.kind == ShelfKind.SHORTS_GRID) return@forEachIndexed
        val videos = shelf.items.filterIsInstance<Video>().filter { !it.isShort }
        if (videos.isEmpty()) return@forEachIndexed
        if (shelf.kind == ShelfKind.FEED && shelf.title == null && videos.size > MAX_ROW_VIDEOS) {
            videos.chunked(MAX_ROW_VIDEOS).forEachIndexed { chunkIndex, chunk ->
                rows += TvFeedRow.Videos(
                    key = "$keyPrefix-shelf-$shelfIndex-$chunkIndex",
                    title = null,
                    items = chunk,
                )
            }
        } else {
            rows += TvFeedRow.Videos(
                key = "$keyPrefix-shelf-$shelfIndex",
                title = shelf.title,
                items = videos,
            )
        }
    }
    return rows
}
