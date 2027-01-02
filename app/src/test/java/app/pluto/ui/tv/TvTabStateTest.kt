package app.pluto.ui.tv

import app.pluto.core.model.Channel
import app.pluto.core.model.ChannelRef
import app.pluto.core.model.Feed
import app.pluto.core.model.Shelf
import app.pluto.core.model.ShelfKind
import app.pluto.core.model.Video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvTabStateTest {
    @Test fun railOrderMatchesTvHomeDesign() {
        assertEquals(
            listOf(TvTab.Home, TvTab.Shorts, TvTab.Subscriptions, TvTab.Movies),
            TvTab.entries,
        )
        assertEquals(listOf("home", "shorts", "subscriptions", "movies"), TvTab.entries.map { it.id })
        assertEquals("muv.io", TvTab.Movies.label)
    }

    @Test fun fromIdResolvesShortsAndFallsBackToHome() {
        assertEquals(TvTab.Subscriptions, TvTab.fromId("subscriptions"))
        assertEquals(TvTab.Shorts, TvTab.fromId("shorts"))
        assertEquals(TvTab.Home, TvTab.fromId("unknown"))
    }

    @Test fun focusStateRemembersLastItemPerTab() {
        val initial = TvFocusState()
        assertEquals(TvTab.Home, initial.selectedTab)
        assertNull(initial.lastFocusFor(TvTab.Home))

        val updated = initial
            .rememberFocus(TvTab.Home, "home-shelf-0:abc")
            .selectTab(TvTab.Subscriptions)
            .rememberFocus(TvTab.Subscriptions, "subs-shelf-0:xyz")
            .selectTab(TvTab.Home)

        assertEquals(TvTab.Home, updated.selectedTab)
        assertEquals("home-shelf-0:abc", updated.lastFocusFor(TvTab.Home))
        assertEquals("subs-shelf-0:xyz", updated.lastFocusFor(TvTab.Subscriptions))
        assertNull(updated.lastFocusFor(TvTab.You))
    }

    @Test fun railVerticalNavigationClampsAtEnds() {
        assertEquals(TvTab.Home, TvFocusOrder.nextRailTab(TvTab.Home, TvFocusDirection.UP))
        assertEquals(TvTab.Shorts, TvFocusOrder.nextRailTab(TvTab.Home, TvFocusDirection.DOWN))
        assertEquals(TvTab.Subscriptions, TvFocusOrder.nextRailTab(TvTab.Shorts, TvFocusDirection.DOWN))
        assertEquals(TvTab.Home, TvFocusOrder.nextRailTab(TvTab.Shorts, TvFocusDirection.UP))
        assertEquals(TvTab.Movies, TvFocusOrder.nextRailTab(TvTab.Movies, TvFocusDirection.DOWN))
        assertEquals(TvTab.Subscriptions, TvFocusOrder.nextRailTab(TvTab.Movies, TvFocusDirection.UP))
        assertEquals(TvTab.Subscriptions, TvFocusOrder.nextRailTab(TvTab.Subscriptions, TvFocusDirection.LEFT))
        assertEquals(TvTab.Subscriptions, TvFocusOrder.nextRailTab(TvTab.Subscriptions, TvFocusDirection.RIGHT))
    }

    @Test fun horizontalFocusMovesLeftToRailOnlyFromFirstItem() {
        assertEquals(TvFocusTarget.Rail, TvFocusOrder.resolveHorizontalTarget(0, 5, TvFocusDirection.LEFT))
        assertEquals(TvFocusTarget.Item(1), TvFocusOrder.resolveHorizontalTarget(2, 5, TvFocusDirection.LEFT))
        assertEquals(TvFocusTarget.Item(3), TvFocusOrder.resolveHorizontalTarget(2, 5, TvFocusDirection.RIGHT))
        assertEquals(TvFocusTarget.Stay, TvFocusOrder.resolveHorizontalTarget(4, 5, TvFocusDirection.RIGHT))
        assertEquals(TvFocusTarget.Rail, TvFocusOrder.resolveHorizontalTarget(0, 0, TvFocusDirection.LEFT))
        assertEquals(TvFocusTarget.Stay, TvFocusOrder.resolveHorizontalTarget(0, 0, TvFocusDirection.RIGHT))
    }

    @Test fun initialItemIndexPrefersRememberedKeyWhenPresent() {
        val keys = listOf("a", "b", "c")
        assertEquals(1, TvFocusOrder.resolveInitialItemIndex(keys, "b"))
        assertEquals(0, TvFocusOrder.resolveInitialItemIndex(keys, "missing"))
        assertEquals(0, TvFocusOrder.resolveInitialItemIndex(keys, null))
        assertEquals(-1, TvFocusOrder.resolveInitialItemIndex(emptyList(), "b"))
    }

    @Test fun feedToTvRowsKeepsShortsShelfAndChunksLongUntitledFeed() {
        val videos = (1..15).map { Video(id = "v$it", title = "Video $it") }
        val short = Video(id = "s1", title = "Short 1", isShort = true)
        val feed = Feed(
            shelves = listOf(
                Shelf(title = "Shorts", items = listOf(short), kind = ShelfKind.SHORTS),
                Shelf(title = null, items = videos + short, kind = ShelfKind.FEED),
                Shelf(title = "Featured", items = listOf(Video(id = "f1", title = "Feat")), kind = ShelfKind.CAROUSEL),
            ),
        )
        val rows = feedToTvRows(feed, "home")
        assertEquals(4, rows.size)
        val shorts = rows[0] as TvFeedRow.Shorts
        val first = rows[1] as TvFeedRow.Videos
        val second = rows[2] as TvFeedRow.Videos
        val third = rows[3] as TvFeedRow.Videos
        assertEquals("Shorts", shorts.title)
        assertEquals(listOf("s1"), shorts.items.map { it.id })
        assertEquals(12, first.items.size)
        assertEquals(3, second.items.size)
        assertEquals("Featured", third.title)
        assertEquals(1, third.items.size)
    }

    @Test fun shortQueueKeepsShelfOrderOnceEach() {
        val items = listOf(
            Video(id = "s1", title = "One", isShort = true),
            Video(id = "v1", title = "Video"),
            Video(id = "s2", title = "Two", isShort = true),
            Video(id = "s1", title = "One", isShort = true),
        )
        assertEquals(listOf("s1", "s2"), shortQueue(items).map { it.id })
    }

    @Test fun sortSubscriptionsByFeedPrioritizesRecentUploadsAndDeduplicates() {
        val c1 = Channel(id = "c1", title = "Alpha")
        val c2 = Channel(id = "c2", title = "Beta")
        val c3 = Channel(id = "c3", title = "Gamma")
        val feed = Feed(
            shelves = listOf(
                Shelf(
                    items = listOf(
                        Video(id = "v1", title = "Newest", channel = ChannelRef(name = "Gamma", id = "c3")),
                        Video(id = "v2", title = "Second", channel = ChannelRef(name = "Alpha", id = "c1")),
                    ),
                    kind = ShelfKind.FEED,
                ),
            ),
        )
        val sorted = sortSubscriptionsByFeed(listOf(c1, c2, c1, c3), feed)
        assertEquals(listOf("c3", "c1", "c2"), sorted.map { it.id })
    }

    @Test fun videosToTvRowsKeepsShortsDeduplicatesAndChunks() {
        val videos = (1..14).map { Video(id = "v$it", title = "Video $it") }
        val dup = Video(id = "v1", title = "Dup")
        val short = Video(id = "s1", title = "Short", isShort = true)
        val rows = videosToTvRows(listOf(short) + videos + dup, "pl-1")
        assertEquals(2, rows.size)
        assertEquals(12, rows[0].items.size)
        assertEquals("s1", rows[0].items.first().id)
        assertEquals(3, rows[1].items.size)
        assertEquals("pl-1-row-0", rows[0].key)
        assertEquals("pl-1-row-1", rows[1].key)
    }

    @Test fun errorToTvContentStateClassifiesOfflineErrors() {
        val retry = {}
        assertTrue(errorToTvContentState("You're offline. Check your connection and try again.", retry) is TvContentState.Offline)
        assertTrue(errorToTvContentState("Couldn't reach YouTube. Check your connection and try again.", retry) is TvContentState.Offline)
        assertTrue(errorToTvContentState("YouTube took too long to answer. Try again.", retry) is TvContentState.Error)
        assertTrue(errorToTvContentState("Something went wrong loading this page.", retry) is TvContentState.Error)
    }

    @Test fun detailPagesKeepOriginTabForBackRestore() {
        val channel = Channel(id = "c1", title = "Alpha")
        val playlist = TvPlaylistItem(id = "local:p1", title = "Favorites", subtitle = null, thumbnail = null, localId = "p1")
        val chDetail = TvDetailPage.ChannelDetail(channel, fromTab = TvTab.Subscriptions)
        val plDetail = TvDetailPage.PlaylistDetail(playlist, fromTab = TvTab.You)
        assertEquals(TvTab.Subscriptions, chDetail.fromTab)
        assertEquals(TvTab.You, plDetail.fromTab)
    }

    @Test fun focusStateEncodeAndDecodeRestoresTabAndFocusKeys() {
        val original = TvFocusState()
            .selectTab(TvTab.Movies)
            .rememberFocus(TvTab.Home, "home-0:v1")
            .rememberFocus(TvTab.Movies, "movies-trending:movie:tt1")
        val restored = TvFocusState.decode(original.encode())
        assertEquals(TvTab.Movies, restored.selectedTab)
        assertEquals("home-0:v1", restored.lastFocusFor(TvTab.Home))
        assertEquals("movies-trending:movie:tt1", restored.lastFocusFor(TvTab.Movies))

        val fallback = TvFocusState.decode(null)
        assertEquals(TvTab.Home, fallback.selectedTab)
        assertTrue(fallback.lastFocusedItem.isEmpty())

        val malformed = TvFocusState.decode("unknown\nbadline\n\tmissingTab\nyou\tlib-0:x")
        assertEquals(TvTab.Home, malformed.selectedTab)
        assertEquals("lib-0:x", malformed.lastFocusFor(TvTab.You))
    }
}
