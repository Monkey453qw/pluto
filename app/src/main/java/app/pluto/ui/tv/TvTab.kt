package app.pluto.ui.tv

import app.pluto.core.model.Channel
import app.pluto.core.model.Feed
import app.pluto.core.model.Playlist
import app.pluto.core.model.Post
import app.pluto.core.model.ShelfKind
import app.pluto.core.model.Video

sealed class TvTab(val id: String, val label: String) {
    data object Home : TvTab("home", "Home")
    data object Shorts : TvTab("shorts", "Shorts")
    data object Subscriptions : TvTab("subscriptions", "Subscriptions")
    data object You : TvTab("you", "You")
    data object Movies : TvTab("movies", "muv.io")

    companion object {
        val entries: List<TvTab> by lazy { listOf(Home, Shorts, Subscriptions, Movies) }

        fun fromId(id: String): TvTab = entries.firstOrNull { it.id == id } ?: Home
    }
}

sealed interface TvDetailPage {
    val fromTab: TvTab

    data class ChannelDetail(
        val channel: Channel,
        override val fromTab: TvTab,
    ) : TvDetailPage

    data class PlaylistDetail(
        val item: TvPlaylistItem,
        override val fromTab: TvTab,
    ) : TvDetailPage

    data class PostDetail(
        val post: Post,
        override val fromTab: TvTab,
    ) : TvDetailPage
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

    fun encode(): String = buildString {
        append(selectedTab.id)
        lastFocusedItem.forEach { (tabId, key) ->
            append('\n').append(tabId).append('\t').append(key)
        }
    }

    companion object {
        fun decode(encoded: String?): TvFocusState {
            if (encoded.isNullOrEmpty()) return TvFocusState()
            val lines = encoded.split('\n')
            val tab = TvTab.fromId(lines.first())
            val map = buildMap {
                lines.drop(1).forEach { entry ->
                    val sep = entry.indexOf('\t')
                    if (sep > 0 && sep + 1 < entry.length) {
                        put(entry.substring(0, sep), entry.substring(sep + 1))
                    }
                }
            }
            return TvFocusState(selectedTab = tab, lastFocusedItem = map)
        }
    }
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
        val isShorts: Boolean = false,
    ) : TvFeedRow

    data class Playlists(
        override val key: String,
        override val title: String?,
        val items: List<TvPlaylistItem>,
    ) : TvFeedRow

    data class Channels(
        override val key: String,
        override val title: String?,
        val items: List<Channel>,
    ) : TvFeedRow

    /** A Shorts shelf, kept apart from the videos: each short opens the Shorts player from its place in the row. */
    data class Shorts(
        override val key: String,
        override val title: String?,
        val items: List<Video>,
    ) : TvFeedRow

    data class Posts(
        override val key: String,
        override val title: String?,
        val items: List<Post>,
    ) : TvFeedRow
}

data class TvPlaylistItem(
    val id: String,
    val title: String,
    val subtitle: String?,
    val thumbnail: String?,
    val source: Playlist? = null,
    val localId: String? = null,
)

private const val MAX_ROW_VIDEOS = 12

fun feedToTvRows(feed: Feed, keyPrefix: String): List<TvFeedRow> {
    val rows = ArrayList<TvFeedRow>()
    feed.shelves.forEachIndexed { shelfIndex, shelf ->
        val isShortsShelf = shelf.kind == ShelfKind.SHORTS || shelf.kind == ShelfKind.SHORTS_GRID
        val posts = shelf.items.filterIsInstance<Post>()
        val channels = shelf.items.filterIsInstance<Channel>()
        if (channels.isNotEmpty()) {
            rows += TvFeedRow.Channels(
                key = "$keyPrefix-channels-$shelfIndex",
                title = shelf.title?.takeIf { it.isNotBlank() } ?: "Channels",
                items = channels,
            )
        }
        if (posts.isNotEmpty()) {
            rows += TvFeedRow.Posts(
                key = "$keyPrefix-posts-$shelfIndex",
                title = shelf.title?.takeIf { it.isNotBlank() } ?: "Posts",
                items = posts,
            )
        }
        if (shelf.kind == ShelfKind.SHORTS || shelf.kind == ShelfKind.SHORTS_GRID) {
            val shorts = shelf.items.filterIsInstance<Video>().filter { it.isShort }.distinctBy { it.id }.take(MAX_ROW_VIDEOS)
            if (shorts.isNotEmpty()) {
                rows += TvFeedRow.Shorts(
                    key = "$keyPrefix-shorts-$shelfIndex",
                    title = shelf.title?.takeIf { it.isNotBlank() } ?: "Shorts",
                    items = shorts,
                )
            }
            return@forEachIndexed
        }
        val videos = shelf.items.filterIsInstance<Video>().filter { !it.isShort }
        if (videos.isEmpty()) return@forEachIndexed
        if (shelf.kind == ShelfKind.FEED && shelf.title == null && videos.size > MAX_ROW_VIDEOS) {
            videos.chunked(MAX_ROW_VIDEOS).forEachIndexed { chunkIndex, chunk ->
                rows += TvFeedRow.Videos(
                    key = "$keyPrefix-shelf-$shelfIndex-$chunkIndex",
                    title = null,
                    items = chunk,
                    isShorts = isShortsShelf,
                )
            }
        } else {
            rows += TvFeedRow.Videos(
                key = "$keyPrefix-shelf-$shelfIndex",
                title = shelf.title,
                items = videos,
                isShorts = isShortsShelf,
            )
        }
    }
    return rows
}

fun videosToTvRows(videos: List<Video>, keyPrefix: String): List<TvFeedRow.Videos> =
    videos
        .distinctBy { it.id }
        .chunked(MAX_ROW_VIDEOS)
        .mapIndexed { index, chunk ->
            TvFeedRow.Videos(
                key = "$keyPrefix-row-$index",
                title = null,
                items = chunk,
            )
        }

fun sortSubscriptionsByFeed(channels: List<Channel>, feed: Feed?): List<Channel> {
    val order = HashMap<String, Int>()
    feed?.items?.forEachIndexed { index, item ->
        (item as? Video)?.channel?.id?.let { order.putIfAbsent(it, index) }
    }
    return channels.distinctBy { it.id }.sortedBy { order[it.id] ?: Int.MAX_VALUE }
}

fun isOfflineError(error: String): Boolean =
    error.contains("offline", ignoreCase = true) ||
        error.contains("check your connection", ignoreCase = true)

fun errorToTvContentState(error: String, onRetry: () -> Unit): TvContentState =
    if (isOfflineError(error)) TvContentState.Offline(error, onRetry)
    else TvContentState.Error(error, onRetry)
