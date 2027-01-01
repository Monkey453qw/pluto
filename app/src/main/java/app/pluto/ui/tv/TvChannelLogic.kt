package app.pluto.ui.tv

import app.pluto.core.model.Channel
import app.pluto.core.model.ChannelTab
import app.pluto.core.model.Chip
import app.pluto.core.model.Feed
import app.pluto.core.model.Item
import app.pluto.core.model.Playlist
import app.pluto.core.model.Post
import app.pluto.core.model.ShelfKind
import app.pluto.core.model.Video

enum class TvChannelTabKind(val label: String) {
    VIDEOS("Videos"),
    SHORTS("Shorts"),
    LIVE("Live"),
    PLAYLISTS("Playlists"),
    POSTS("Posts"),
}

enum class TvChannelBackAction {
    CLOSE_SEARCH,
    EXIT,
}

object TvChannelLogic {
    fun resolveChannelTabs(serverTabs: List<ChannelTab>): List<Pair<TvChannelTabKind, ChannelTab?>> =
        TvChannelTabKind.entries.map { kind -> kind to matchServerTab(serverTabs, kind) }

    private fun matchServerTab(tabs: List<ChannelTab>, kind: TvChannelTabKind): ChannelTab? =
        tabs.firstOrNull { tab ->
            val name = tab.title.trim().lowercase()
            when (kind) {
                TvChannelTabKind.VIDEOS -> name == "videos"
                TvChannelTabKind.SHORTS -> name == "shorts"
                TvChannelTabKind.LIVE -> name == "live"
                TvChannelTabKind.PLAYLISTS -> name == "playlists"
                TvChannelTabKind.POSTS -> name == "posts" || name == "community"
            }
        }

    fun channelStatsLine(channel: Channel): String? =
        listOfNotNull(channel.subscribersText, channel.videosText)
            .filter { it.isNotBlank() }
            .ifEmpty { listOfNotNull(channel.handle?.takeIf { it.isNotBlank() }) }
            .joinToString(" · ")
            .ifBlank { null }

    fun channelSortLabel(sortChips: List<Chip>, selectedSort: String?): String {
        val active = selectedSort
            ?: sortChips.firstOrNull { it.selected }?.title
            ?: return "Latest"
        return if (active.contains("popular", ignoreCase = true)) "Popular videos" else "Latest"
    }

    fun findToggleSortChip(sortChips: List<Chip>, selectedSort: String?): Chip? {
        if (sortChips.isEmpty()) return null
        val currentTitle = selectedSort ?: sortChips.firstOrNull { it.selected }?.title
        val wantsPopular = currentTitle?.contains("popular", ignoreCase = true) != true
        return sortChips.firstOrNull { chip ->
            chip.token != null &&
                if (wantsPopular) {
                    chip.title.contains("popular", ignoreCase = true)
                } else {
                    chip.title.contains("latest", ignoreCase = true) ||
                        chip.title.contains("new", ignoreCase = true)
                }
        }
    }

    fun channelFeedToRows(
        feed: Feed?,
        keyPrefix: String,
        tab: TvChannelTabKind,
        hasServerTab: Boolean,
    ): List<TvFeedRow> {
        if (feed == null) return emptyList()
        if (!hasServerTab) {
            return fallbackRows(feed.items, keyPrefix, tab)
        }
        val rows = ArrayList<TvFeedRow>()
        feed.shelves.forEachIndexed { index, shelf ->
            val posts = shelf.items.filterIsInstance<Post>()
            if (posts.isNotEmpty()) {
                rows += TvFeedRow.Posts("$keyPrefix-posts-$index", shelf.title ?: "Posts", posts)
            }
            val playlists = shelf.items
                .filterIsInstance<Playlist>()
                .filter { !it.isMix && it.id.isNotBlank() }
                .distinctBy { it.id }
                .map { p -> TvPlaylistItem(p.id, p.title, p.countText ?: p.owner?.name, p.thumbnail, p) }
            if (playlists.isNotEmpty()) {
                rows += TvFeedRow.Playlists("$keyPrefix-playlists-$index", shelf.title ?: "Playlists", playlists)
            }
            val channels = shelf.items.filterIsInstance<Channel>()
            if (channels.isNotEmpty()) {
                rows += TvFeedRow.Channels("$keyPrefix-channels-$index", shelf.title ?: "Channels", channels)
            }
            val videos = shelf.items.filterIsInstance<Video>().filter { it.id.isNotBlank() }
            if (videos.isNotEmpty()) {
                val isShorts = tab == TvChannelTabKind.SHORTS ||
                    shelf.kind == ShelfKind.SHORTS ||
                    shelf.kind == ShelfKind.SHORTS_GRID
                rows += TvFeedRow.Videos("$keyPrefix-videos-$index", shelf.title, videos, isShorts)
            }
        }
        return rows
    }

    private fun fallbackRows(
        items: List<Item>,
        keyPrefix: String,
        tab: TvChannelTabKind,
    ): List<TvFeedRow> = when (tab) {
        TvChannelTabKind.VIDEOS -> items.filterIsInstance<Video>()
            .filter { !it.isShort && !it.isLive && it.id.isNotBlank() }
            .distinctBy { it.id }
            .takeIf { it.isNotEmpty() }
            ?.let { listOf(TvFeedRow.Videos("$keyPrefix-v", null, it, isShorts = false)) }
            .orEmpty()
        TvChannelTabKind.SHORTS -> items.filterIsInstance<Video>()
            .filter { it.isShort && it.id.isNotBlank() }
            .distinctBy { it.id }
            .takeIf { it.isNotEmpty() }
            ?.let { listOf(TvFeedRow.Videos("$keyPrefix-s", "Shorts", it, isShorts = true)) }
            .orEmpty()
        TvChannelTabKind.LIVE -> items.filterIsInstance<Video>()
            .filter { it.isLive && it.id.isNotBlank() }
            .distinctBy { it.id }
            .takeIf { it.isNotEmpty() }
            ?.let { listOf(TvFeedRow.Videos("$keyPrefix-l", "Live", it, isShorts = false)) }
            .orEmpty()
        TvChannelTabKind.PLAYLISTS -> items.filterIsInstance<Playlist>()
            .filter { !it.isMix && it.id.isNotBlank() }
            .distinctBy { it.id }
            .map { p -> TvPlaylistItem(p.id, p.title, p.countText ?: p.owner?.name, p.thumbnail, p) }
            .takeIf { it.isNotEmpty() }
            ?.let { listOf(TvFeedRow.Playlists("$keyPrefix-p", "Playlists", it)) }
            .orEmpty()
        TvChannelTabKind.POSTS -> items.filterIsInstance<Post>()
            .distinctBy { it.id }
            .takeIf { it.isNotEmpty() }
            ?.let { listOf(TvFeedRow.Posts("$keyPrefix-posts", "Posts", it)) }
            .orEmpty()
    }

    fun channelUrl(channelId: String): String = "https://youtube.com/channel/$channelId"

    fun resolveBack(searchOpen: Boolean): TvChannelBackAction =
        if (searchOpen) TvChannelBackAction.CLOSE_SEARCH else TvChannelBackAction.EXIT
}
