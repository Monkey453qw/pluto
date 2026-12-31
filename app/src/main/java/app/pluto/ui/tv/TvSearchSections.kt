package app.pluto.ui.tv

import app.pluto.core.model.Channel
import app.pluto.core.model.Playlist
import app.pluto.core.model.SearchPage
import app.pluto.core.model.Video

data class TvSearchSections(
    val videos: List<Video> = emptyList(),
    val channels: List<Channel> = emptyList(),
    val playlists: List<TvPlaylistItem> = emptyList(),
) {
    val isEmpty: Boolean get() = videos.isEmpty() && channels.isEmpty() && playlists.isEmpty()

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

fun splitSearchSections(page: SearchPage?): TvSearchSections {
    if (page == null) return TvSearchSections()
    val items = page.feed.items
    val videos = items
        .filterIsInstance<Video>()
        .filter { !it.isShort && it.id.isNotBlank() }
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
