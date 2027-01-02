package app.pluto.ui.tv

import app.pluto.core.model.Video
import app.pluto.data.LibraryState
import app.pluto.ui.screens.Plurals
import app.pluto.ui.screens.resumed
import kotlin.math.ceil

enum class TvLibrarySection(val label: String) {
    HISTORY("History"),
    WATCH_LATER("Watch later"),
    LIKED("Liked videos"),
    PLAYLISTS("Playlists"),
    CHANNELS("Channels"),
}

enum class TvYouShortcutKind(val label: String) {
    HISTORY("History"),
    WATCH_LATER("Watch later"),
    LIKED("Liked"),
    PLAYLISTS("Playlists"),
    CHANNELS("Channels"),
    QUEUE("Queue"),
}

data class TvYouShortcut(
    val kind: TvYouShortcutKind,
    val count: Int,
) {
    val section: TvLibrarySection?
        get() = when (kind) {
            TvYouShortcutKind.HISTORY -> TvLibrarySection.HISTORY
            TvYouShortcutKind.WATCH_LATER -> TvLibrarySection.WATCH_LATER
            TvYouShortcutKind.LIKED -> TvLibrarySection.LIKED
            TvYouShortcutKind.PLAYLISTS -> TvLibrarySection.PLAYLISTS
            TvYouShortcutKind.CHANNELS -> TvLibrarySection.CHANNELS
            TvYouShortcutKind.QUEUE -> null
        }
}

data class TvContinueItem(
    val video: Video,
    val minutesLeft: Int,
)

private const val MAX_LIBRARY_ITEMS = 60
private const val MAX_OVERVIEW_ITEMS = 12
private const val MS_PER_MINUTE = 60_000.0

object TvLibraryLogic {
    fun nextSection(current: TvLibrarySection, step: Int): TvLibrarySection {
        val all = TvLibrarySection.entries
        val index = all.indexOf(current).coerceAtLeast(0)
        return all[(index + step).coerceIn(0, all.lastIndex)]
    }

    fun shortcutSummaries(library: LibraryState, queueCount: Int = 0): List<TvYouShortcut> = listOf(
        TvYouShortcut(TvYouShortcutKind.HISTORY, library.history.distinctBy { it.video.id }.size),
        TvYouShortcut(TvYouShortcutKind.WATCH_LATER, library.watchLater.distinctBy { it.id }.size),
        TvYouShortcut(TvYouShortcutKind.LIKED, library.liked.distinctBy { it.id }.size),
        TvYouShortcut(TvYouShortcutKind.PLAYLISTS, library.localPlaylists.size + library.savedPlaylists.size),
        TvYouShortcut(TvYouShortcutKind.CHANNELS, library.subscriptions.distinctBy { it.id }.size),
        TvYouShortcut(TvYouShortcutKind.QUEUE, queueCount.coerceAtLeast(0)),
    )

    fun continueWatchingItems(library: LibraryState): List<TvContinueItem> =
        library.history
            .asSequence()
            .distinctBy { it.video.id }
            .mapNotNull { entry ->
                val video = entry.video.resumed(library.positions[entry.video.id])
                val posMs = library.positions[video.id] ?: return@mapNotNull null
                val durationMs = (video.durationSec ?: 0) * 1000L
                if (posMs <= 0L || durationMs <= posMs) return@mapNotNull null
                val mins = ceil((durationMs - posMs).toDouble() / MS_PER_MINUTE).toInt().coerceAtLeast(1)
                TvContinueItem(video = video, minutesLeft = mins)
            }
            .take(MAX_OVERVIEW_ITEMS)
            .toList()

    fun recentlyLikedItems(library: LibraryState): List<Video> =
        library.liked
            .distinctBy { it.id }
            .take(MAX_OVERVIEW_ITEMS)

    fun rowsFor(library: LibraryState, section: TvLibrarySection): List<TvFeedRow> = when (section) {
        TvLibrarySection.HISTORY -> {
            val items = library.history
                .asSequence()
                .map { it.video.resumed(library.positions[it.video.id]) }
                .distinctBy { it.id }
                .take(MAX_LIBRARY_ITEMS)
                .toList()
            videosToTvRows(items, "lib-history")
        }
        TvLibrarySection.WATCH_LATER -> {
            val items = library.watchLater.distinctBy { it.id }.take(MAX_LIBRARY_ITEMS)
            videosToTvRows(items, "lib-later")
        }
        TvLibrarySection.LIKED -> {
            val items = library.liked.distinctBy { it.id }.take(MAX_LIBRARY_ITEMS)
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
