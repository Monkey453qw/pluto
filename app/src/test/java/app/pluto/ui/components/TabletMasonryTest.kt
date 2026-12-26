package app.pluto.ui.components

import app.pluto.core.model.Feed
import app.pluto.core.model.Shelf
import app.pluto.core.model.ShelfKind
import app.pluto.core.model.Video
import app.pluto.ui.Fixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The tablet masonry: no chunk gaps, Shorts kept out of the grid, wide cards and small pairs kept. */
class TabletMasonryTest {
    @Test fun shortsAreNotMixedIntoTheGridAndHaveTheirOwnShelf() {
        val entries = masonryEntries(Fixtures.homeFeed, columns = 4)
        val ids = entries.flatMap { e -> e.items.map { it.id } }
        assertTrue("no Short is a masonry tile", Fixtures.shorts.none { it.id in ids })

        val sections = tabletHomeSections(Fixtures.homeFeed, columns = 4)
        val masonryIds = sections.filterIsInstance<TabletHomeSection.Masonry>().flatMap { it.items }.map { it.id }
        assertTrue("Shorts never enter a masonry run", Fixtures.shorts.none { it.id in masonryIds })

        val shortsSections = sections.filterIsInstance<TabletHomeSection.Shorts>()
        assertEquals("Shorts get one shelf", 1, shortsSections.size)
        val shelfIds = shortsSections.single().shorts.map { it.id }
        assertEquals("every Short is listed once", Fixtures.shorts.map { it.id }.distinct(), shelfIds)
        assertEquals("no duplicate Shorts", shelfIds.distinct().size, shelfIds.size)

        val at = sections.indexOfFirst { it is TabletHomeSection.Shorts }
        assertTrue("masonry comes before the Shorts shelf as on a phone", sections.take(at).any { it is TabletHomeSection.Masonry })
        assertTrue("masonry continues after the Shorts shelf", sections.drop(at + 1).any { it is TabletHomeSection.Masonry })
    }

    @Test fun fiveItemRunBeforeShortsDefersTheLeftoverCard() {
        val mixed = listOf(
            Fixtures.video(0),
            Fixtures.savedPlaylist.copy(id = "PLfixtureA", title = "First playlist"),
            Fixtures.video(1),
            Fixtures.savedPlaylist.copy(id = "PLfixtureB", title = "Second playlist"),
            Fixtures.video(2),
        )
        val feed = Feed(
            shelves = listOf(
                Shelf(items = mixed, kind = ShelfKind.FEED),
                Shelf(title = "Shorts", items = Fixtures.shorts.take(2), kind = ShelfKind.SHORTS),
                Shelf(items = listOf(Fixtures.video(3)), kind = ShelfKind.FEED),
            ),
        )
        val sections = tabletHomeSections(feed, columns = 4)
        val shortsAt = sections.indexOfFirst { it is TabletHomeSection.Shorts }
        assertTrue("Shorts keep their own shelf", shortsAt > 0)
        val before = sections[shortsAt - 1] as TabletHomeSection.Masonry
        val beforeEntries = tabletMasonryEntries(before, columns = 4)
        assertEquals("the run above Shorts fills whole rows", 0, beforeEntries.size % 4)
        assertEquals("no single leftover card in its own column", 4, beforeEntries.size)
        assertTrue("no wide card overflows the filled rows", beforeEntries.all { it.span == 1 })
        val masonryIds = sections.filterIsInstance<TabletHomeSection.Masonry>().flatMap { it.items }.map { it.id }
        val expected = mixed.map { it.id } + Fixtures.video(3).id
        assertEquals("every non-Short item is shown exactly once", expected, masonryIds)
        val afterIds = sections.drop(shortsAt + 1).filterIsInstance<TabletHomeSection.Masonry>().flatMap { it.items }.map { it.id }
        assertTrue("the leftover card moved after Shorts", Fixtures.video(2).id in afterIds)
    }

    @Test fun someVideosAreWideAndSomeMakeTwoUpPairs() {
        val entries = masonryEntries(Fixtures.homeFeed, columns = 3)
        assertTrue("wide cards keep their larger size", entries.any { it.span == 2 })
        assertTrue("small two-up pairs use a column's width", entries.any { it.pair && it.items.size == 2 })
    }

    @Test fun everyNextCardGoesIntoTheShortestColumn() {
        val flow = MasonryColumns(columns = 3, gap = 10)
        assertEquals(MasonryPlacement(column = 0, top = 0), flow.place(span = 1, height = 100))
        assertEquals(MasonryPlacement(column = 1, top = 0), flow.place(span = 1, height = 50))
        assertEquals(MasonryPlacement(column = 2, top = 0), flow.place(span = 1, height = 80))
        // Column 1 is shortest (50 + gap), so the next card fills it instead of leaving a hole.
        assertEquals(MasonryPlacement(column = 1, top = 60), flow.place(span = 1, height = 40))
        // Now column 2 is shortest.
        assertEquals(MasonryPlacement(column = 2, top = 90), flow.place(span = 1, height = 40))
        // A wide card takes two columns and starts below the higher of the two.
        assertEquals(MasonryPlacement(column = 0, top = 110), flow.place(span = 2, height = 30))
        assertEquals(140, flow.bottom)
    }

    @Test fun wideCardsOnlyOccupyEqualHeightColumns() {
        val flow = MasonryColumns(columns = 3, gap = 10)
        assertEquals(MasonryPlacement(0, 0), flow.place(1, 100))
        assertEquals(MasonryPlacement(1, 0), flow.place(1, 50))
        assertEquals(MasonryPlacement(2, 0), flow.place(1, 80))
        assertEquals(MasonryPlacement(1, 60), flow.place(1, 40))
        assertEquals(MasonryPlacement(2, 90), flow.place(1, 40))
        // Columns 0 and 1 are equal here, so the wide card can take both without a hole.
        assertEquals(MasonryPlacement(0, 110), flow.place(2, 30))
        assertEquals(140, flow.bottom)
    }

    @Test fun wideCardsPickTheShortestEqualHeightPair() {
        val flow = MasonryColumns(columns = 4, gap = 0)
        flow.commit(MasonrySlot(0, 0, 1), 120)
        flow.commit(MasonrySlot(1, 0, 1), 120)
        flow.commit(MasonrySlot(2, 0, 1), 40)
        flow.commit(MasonrySlot(3, 0, 1), 40)
        assertEquals(MasonrySlot(2, 40, 2), flow.plan(2))
    }

    @Test fun unequalColumnsDemoteWideCardsToOneColumn() {
        val flow = MasonryColumns(columns = 3, gap = 10)
        assertEquals(MasonryPlacement(0, 0), flow.place(1, 100))
        assertEquals(MasonryPlacement(1, 0), flow.place(1, 50))
        assertEquals(MasonryPlacement(2, 0), flow.place(1, 80))
        // No neighbouring pair is at the same height, so a requested wide card uses the shortest column.
        val slot = flow.plan(2)
        assertEquals(1, slot.column)
        assertEquals(60, slot.top)
        assertEquals(1, slot.span)
        flow.commit(slot, 30)
        assertEquals(100, flow.bottom)
    }

    @Test fun libraryVideoMasonryKeepsEveryVideoAndShortAndVariesCardSizes() {
        val videos = Fixtures.videos.take(9) + Fixtures.shorts.take(2)
        val entries = masonryVideoEntries(videos, columns = 3)
        assertEquals(videos.map { it.id }.toSet(), entries.flatMap { it.items }.map { it.id }.toSet())
        assertTrue(entries.any { it.span == 2 })
        assertTrue(entries.any { (it.items.singleOrNull() as? Video)?.isShort == true })
    }

    @Test fun masonryAtTwoColumnsKeepsEveryNonShortItemOnce() {
        val feed = Fixtures.homeFeed
        val entries = masonryEntries(feed, columns = 2)
        assertTrue("wide cards need three columns", entries.none { it.span > 2 })
        val expected = feed.items.filterNot { (it as? Video)?.isShort == true }.map { it.id }.distinct()
        assertEquals(expected, entries.flatMap { e -> e.items.map { it.id } }.distinct())
    }
}
