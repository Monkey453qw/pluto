package app.pluto.ui.tv

import app.pluto.data.LibraryState
import app.pluto.ui.screens.Plurals
import app.pluto.ui.screens.resumed

enum class TvLibrarySection(val label: String) {
    HISTORY("History"),
    WATCH_LATER("Watch later"),
    LIKED("Liked videos"),
    PLAYLISTS("Playlists"),
    CHANNELS("Channels"),
}

private const val MAX_LIBRARY_ITEMS = 60

object TvLibraryLogic {
    fun nextSection(current: TvLibrarySection, step: Int): TvLibrarySection {
        val all = TvLibrarySection.entries
        val index = all.indexOf(current).coerceAtLeast(0)
        return all[(index + step).coerceIn(0, all.lastIndex)]
    }

    fun rowsFor(library: LibraryState, section: TvLibrarySection): List<TvFeedRow> = when (section) {
        TvLibrarySection.HISTORY -> {
            val items = library.history
                .asSequence()
                .map { it.video.resumed(library.positions[it.video.id]) }
                .filter { !it.isShort }
                .distinctBy { it.id }
                .take(MAX_LIBRARY_ITEMS)
                .toList()
            videosToTvRows(items, "lib-history")
        }
        TvLibrarySection.WATCH_LATER -> {
            val items = library.watchLater.filter { !it.isShort }.distinctBy { it.id }.take(MAX_LIBRARY_ITEMS)
            videosToTvRows(items, "lib-later")
        }
        TvLibrarySection.LIKED -> {
            val items = library.liked.filter { !it.isShort }.distinctBy { it.id }.take(MAX_LIBRARY_ITEMS)
            videosToTvRows(items, "lib-liked")
        }
        TvLibrarySection.PLAYLISTS -> {
            val playlists = library.localPlaylists.map { local ->
                TvPlaylistItem(
                    id = "local:${local.id}",
                    title = local.name,
                    subtitle = Plurals.count(local.videos.size, "video"),
                    thumbnail = local.videos.firstOrNull()?.thumbnail,
                    localId = local.id,
                )
            } + library.savedPlaylists.map { saved ->
                TvPlaylistItem(
                    id = saved.id,
                    title = saved.title,
                    subtitle = saved.countText ?: saved.owner?.name,
                    thumbnail = saved.thumbnail,
                    source = saved,
                )
            }
            if (playlists.isEmpty()) emptyList()
            else playlists.chunked(12).mapIndexed { i, chunk ->
                TvFeedRow.Playlists(key = "lib-playlists-$i", title = null, items = chunk)
            }
        }
        TvLibrarySection.CHANNELS -> {
            val channels = library.subscriptions.distinctBy { it.id }
            if (channels.isEmpty()) emptyList()
            else channels.chunked(12).mapIndexed { i, chunk ->
                TvFeedRow.Channels(key = "lib-channels-$i", title = null, items = chunk)
            }
        }
    }

    fun emptyMessageFor(section: TvLibrarySection): String = when (section) {
        TvLibrarySection.CHANNELS -> "Follow channels and their new videos gather here."
        else -> "Nothing here yet."
    }
}
