package app.pluto.ui.tv

import app.pluto.core.model.Channel
import app.pluto.core.model.Feed
import app.pluto.core.model.Playlist
import app.pluto.core.model.Shelf
import app.pluto.core.model.ShelfKind
import app.pluto.core.model.Video
import app.pluto.data.LibraryState
import app.pluto.data.SettingsState
import app.pluto.data.ThemeMode
import app.pluto.data.VideoQuality
import app.pluto.data.WatchEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvSet20LogicTest {
    @Test fun settingsHubRowsFollowDesignOrderAndFilter() {
        val settings = SettingsState(
            videoWifi = VideoQuality.AUTO,
            videoCellular = VideoQuality.AUTO,
            autoplay = true,
            resumePlayback = true,
            doubleTapSeekSec = 10,
            theme = ThemeMode.SYSTEM,
            streamCacheMb = 1024,
        )
        val rows = TvSettingsLogic.buildHubRows(settings)
        assertEquals(
            listOf(
                TvSettingsHubId.APPEARANCE,
                TvSettingsHubId.QUALITY,
                TvSettingsHubId.PLAYBACK,
                TvSettingsHubId.AUTOPLAY,
                TvSettingsHubId.DOUBLE_TAP,
                TvSettingsHubId.SKIPPING,
                TvSettingsHubId.PRIVACY,
                TvSettingsHubId.WATCH_TOGETHER,
                TvSettingsHubId.LANGUAGE,
                TvSettingsHubId.DEVICE,
                TvSettingsHubId.PHONE_REMOTE,
                TvSettingsHubId.REPORT,
                TvSettingsHubId.LICENCES,
            ),
            rows.map { it.id },
        )
        assertEquals("Auto on Wi-Fi, Auto on Mobile", rows[1].value)
        assertEquals("On", rows[2].value)
        assertEquals("10s", rows[4].value)
        assertEquals("1 GB", rows[9].value)
        assertEquals("Follow device", TvSettingsLogic.themeLabel(ThemeMode.SYSTEM))

        val filtered = TvSettingsLogic.filterHubRows(rows, "wi-fi")
        assertEquals(listOf(TvSettingsHubId.QUALITY), filtered.map { it.id })
        assertTrue(TvSettingsLogic.filterHubRows(rows, "no-such-row").isEmpty())
    }

    @Test fun youShortcutsContinueWatchingAndRecentlyLikedUseRealLibraryState() {
        val v1 = Video(id = "v1", title = "Long", durationSec = 600)
        val v2 = Video(id = "v2", title = "Done", durationSec = 60)
        val v3 = Video(id = "v3", title = "Liked")
        val lib = LibraryState(
            history = listOf(WatchEntry(v1, watchedAt = 2L), WatchEntry(v2, watchedAt = 1L)),
            positions = mapOf("v1" to 180_000L, "v2" to 60_000L),
            watchLater = listOf(v3),
            liked = listOf(v3, v1),
            savedPlaylists = listOf(Playlist(id = "pl1", title = "Favs")),
            subscriptions = listOf(Channel(id = "c1", title = "Chan")),
        )
        val shortcuts = TvLibraryLogic.shortcutSummaries(lib, queueCount = 3)
        assertEquals(
            listOf(2, 1, 2, 1, 1, 3),
            shortcuts.map { it.count },
        )
        val continuing = TvLibraryLogic.continueWatchingItems(lib)
        assertEquals(1, continuing.size)
        assertEquals("v1", continuing.first().video.id)
        assertEquals(7, continuing.first().minutesLeft)

        val liked = TvLibraryLogic.recentlyLikedItems(lib)
        assertEquals(listOf("v3", "v1"), liked.map { it.id })
    }

    @Test fun subscriptionsFiltersAndBadgesHandleLiveSoonAndNormal() {
        val normal = Video(id = "v1", title = "Normal", viewsText = "1K views", publishedText = "3 hours ago")
        val old = Video(id = "v2", title = "Old", viewsText = "5K views", publishedText = "2 weeks ago")
        val short = Video(id = "s1", title = "Short", isShort = true, publishedText = "5 days ago")
        val live = Video(id = "l1", title = "Live", isLive = true, viewsText = "1.2K watching")
        val soon = Video(id = "u1", title = "Soon", isUpcoming = true, publishedText = "Premieres Oct 21")
        val feed = Feed(shelves = listOf(Shelf(kind = ShelfKind.FEED, items = listOf(normal, old, short, live, soon))))

        assertEquals(5, TvSubscriptionsLogic.filterVideos(feed, TvSubsFilter.ALL).size)
        assertEquals(listOf("v1", "l1"), TvSubscriptionsLogic.filterVideos(feed, TvSubsFilter.TODAY).map { it.id })
        assertEquals(listOf("v1", "v2", "l1", "u1"), TvSubscriptionsLogic.filterVideos(feed, TvSubsFilter.VIDEOS).map { it.id })
        assertEquals(listOf("s1"), TvSubscriptionsLogic.filterVideos(feed, TvSubsFilter.SHORTS).map { it.id })
        assertEquals(listOf("l1"), TvSubscriptionsLogic.filterVideos(feed, TvSubsFilter.LIVE).map { it.id })

        assertEquals(TvSubBadgeKind.LIVE, TvSubscriptionsLogic.badgeKind(live))
        assertEquals("1.2K watching", TvSubscriptionsLogic.statusMeta(live))
        assertEquals(TvSubBadgeKind.SOON, TvSubscriptionsLogic.badgeKind(soon))
        assertEquals("Premieres Oct 21", TvSubscriptionsLogic.statusMeta(soon))
        assertEquals(TvSubBadgeKind.NORMAL, TvSubscriptionsLogic.badgeKind(normal))
        assertEquals("1K views · 3 hours ago", TvSubscriptionsLogic.statusMeta(normal))
        assertNull(TvSubscriptionsLogic.statusMeta(Video(id = "v9", title = "Plain")))
    }
}
