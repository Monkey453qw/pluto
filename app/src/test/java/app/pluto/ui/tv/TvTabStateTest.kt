package app.pluto.ui.tv

import app.pluto.core.model.Feed
import app.pluto.core.model.Shelf
import app.pluto.core.model.ShelfKind
import app.pluto.core.model.Video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TvTabStateTest {
    @Test fun railOrderExcludesShorts() {
        assertEquals(
            listOf(TvTab.Home, TvTab.Subscriptions, TvTab.You, TvTab.Movies),
            TvTab.entries,
        )
        assertEquals(listOf("home", "subscriptions", "you", "movies"), TvTab.entries.map { it.id })
    }

    @Test fun fromIdFallsBackToHome() {
        assertEquals(TvTab.Subscriptions, TvTab.fromId("subscriptions"))
        assertEquals(TvTab.Home, TvTab.fromId("shorts"))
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
        assertEquals(TvTab.Subscriptions, TvFocusOrder.nextRailTab(TvTab.Home, TvFocusDirection.DOWN))
        assertEquals(TvTab.Home, TvFocusOrder.nextRailTab(TvTab.Subscriptions, TvFocusDirection.UP))
        assertEquals(TvTab.Movies, TvFocusOrder.nextRailTab(TvTab.Movies, TvFocusDirection.DOWN))
        assertEquals(TvTab.You, TvFocusOrder.nextRailTab(TvTab.Movies, TvFocusDirection.UP))
        assertEquals(TvTab.You, TvFocusOrder.nextRailTab(TvTab.You, TvFocusDirection.LEFT))
        assertEquals(TvTab.You, TvFocusOrder.nextRailTab(TvTab.You, TvFocusDirection.RIGHT))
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

    @Test fun feedToTvRowsDropsShortsAndChunksLongUntitledFeed() {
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
        assertEquals(3, rows.size)
        val first = rows[0] as TvFeedRow.Videos
        val second = rows[1] as TvFeedRow.Videos
        val third = rows[2] as TvFeedRow.Videos
        assertEquals(12, first.items.size)
        assertEquals(3, second.items.size)
        assertEquals("Featured", third.title)
        assertEquals(1, third.items.size)
    }
}
