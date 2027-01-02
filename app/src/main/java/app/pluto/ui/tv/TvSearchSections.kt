package app.pluto.ui.tv

import app.pluto.core.model.Channel
import app.pluto.core.model.Feed
import app.pluto.core.model.Playlist
import app.pluto.core.model.SearchPage
import app.pluto.core.model.Video

data class TvSearchSections(
    val videos: List<Video> = emptyList(),
    val channels: List<Channel> = emptyList(),
    val playlists: List<TvPlaylistItem> = emptyList(),
) {
    val isEmpty: Boolean get() = videos.isEmpty() && channels.isEmpty() && playlists.isEmpty()

    val totalCount: Int get() = videos.size + channels.size + playlists.size

    fun toRows(): List<TvFeedRow> = buildList {
        if (videos.isNotEmpty()) {
            add(TvFeedRow.Videos(key = "search-videos", title = "Videos", items = videos))
        }
        if (channels.isNotEmpty()) {
            add(TvFeedRow.Channels(key = "search-channels", title = "Channels", items = channels))
        }
        if (playlists.isNotEmpty()) {
            add(TvFeedRow.Playlists(key = "search-playlists", title = "Playlists", items = playlists))
        }
    }
}

/** The chips over the TV search results: every kind, or only the ones of that kind. */
enum class TvSearchFilter(val label: String) {
    ALL("All"),
    VIDEOS("Videos"),
    SHORTS("Shorts"),
    LIVE("Live"),
}

/** Keeps only what the active chip asks for: a Short is never a video here, and a live stream is its own kind. */
fun filterSearchSections(sections: TvSearchSections, filter: TvSearchFilter): TvSearchSections = when (filter) {
    TvSearchFilter.ALL -> sections
    TvSearchFilter.VIDEOS -> sections.copy(
        videos = sections.videos.filter { !it.isShort },
    )
    TvSearchFilter.SHORTS -> TvSearchSections(videos = sections.videos.filter { it.isShort })
    TvSearchFilter.LIVE -> TvSearchSections(videos = sections.videos.filter { it.isLive })
}

/** Trending, before a query: the same sections as one feed of its own. */
fun feedToSearchSections(feed: Feed?): TvSearchSections {
    if (feed == null) return TvSearchSections()
    val items = feed.shelves.flatMap { it.items }
    return TvSearchSections(
        videos = items.filterIsInstance<Video>().filter { it.id.isNotBlank() }.distinctBy { it.id },
        channels = items.filterIsInstance<Channel>().filter { it.id.isNotBlank() }.distinctBy { it.id },
        playlists = items
            .filterIsInstance<Playlist>()
            .filter { !it.isMix && it.id.isNotBlank() }
            .distinctBy { it.id }
            .map { p ->
                TvPlaylistItem(
                    id = p.id,
                    title = p.title,
                    subtitle = p.countText ?: p.owner?.name,
                    thumbnail = p.thumbnail,
                    source = p,
                )
            },
    )
}

fun splitSearchSections(page: SearchPage?): TvSearchSections {
    if (page == null) return TvSearchSections()
    val items = page.feed.items
    val videos = items
        .filterIsInstance<Video>()
        .filter { it.id.isNotBlank() }
        .distinctBy { it.id }
    val channels = items
        .filterIsInstance<Channel>()
        .filter { it.id.isNotBlank() }
        .distinctBy { it.id }
    val playlists = items
        .filterIsInstance<Playlist>()
        .filter { !it.isMix && it.id.isNotBlank() }
        .distinctBy { it.id }
        .map { p ->
            TvPlaylistItem(
                id = p.id,
                title = p.title,
                subtitle = p.countText ?: p.owner?.name,
                thumbnail = p.thumbnail,
                source = p,
            )
        }
    return TvSearchSections(videos = videos, channels = channels, playlists = playlists)
}

/** The heading over the results: trending before a query, then how many came back. */
fun searchHeaderLabel(hasSubmittedQuery: Boolean, count: Int): String = when {
    !hasSubmittedQuery -> "Trending on Pluto"
    count == 1 -> "1 result"
    else -> "$count results"
}
