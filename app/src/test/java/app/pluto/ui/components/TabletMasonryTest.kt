package app.pluto.ui.components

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

        val sections = tabletHomeSections(Fixtures.homeFeed)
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
