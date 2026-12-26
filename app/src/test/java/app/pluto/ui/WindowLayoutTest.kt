package app.pluto.ui

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** How the window's size becomes columns, widths and panes. */
class WindowLayoutTest {
    private fun layout(w: Int, h: Int, smallest: Int = minOf(w, h)) = WindowLayout(w.dp, h.dp, smallest.dp)

    @Test fun phoneKeepsItsLayoutInEveryOrientation() {
        val portrait = layout(412, 915)
        val landscape = layout(915, 412)
        for (l in listOf(portrait, landscape)) {
            assertFalse(l.wide)
            assertFalse(l.splitWatch)
            PageWidth.entries.forEach { kind ->
                assertEquals(1, l.columns(kind))
                assertEquals(0.dp, l.inset(kind))
            }
            assertEquals(3, l.shortColumns(PageWidth.Feed))
        }
    }

    @Test fun feedGainsColumnsWithTheWidth() {
        assertEquals(1, layout(560, 900, smallest = 700).columns(PageWidth.Feed))
        assertEquals(2, layout(600, 960).columns(PageWidth.Feed))
        assertEquals("portrait tablet: comfortable medium cards", 3, layout(800, 1280).columns(PageWidth.Feed))
        assertEquals("landscape tablet: comfortable medium cards", 6, layout(1280, 800).columns(PageWidth.Feed))
        assertEquals(6, layout(1600, 1000).columns(PageWidth.Feed))
    }

    @Test fun tabletMasonryUsesAtMostFourColumnsAndAdaptsToWidth() {
        assertEquals("1920x1200 tablet at 280 dpi", 4, layout(1097, 686).masonryColumns(PageWidth.Feed))
        assertEquals("landscape 10-inch tablet", 4, layout(1280, 800).masonryColumns(PageWidth.Feed))
        assertEquals("portrait 10-inch tablet", 3, layout(800, 1280).masonryColumns(PageWidth.Feed))
        assertEquals("small tablet", 2, layout(600, 960).masonryColumns(PageWidth.Feed))
        assertEquals("phone portrait keeps its layout", 1, layout(412, 915).masonryColumns(PageWidth.Feed))
        assertEquals("phone landscape keeps its layout", 1, layout(915, 412).masonryColumns(PageWidth.Feed))
        for (w in 600..1600 step 25) {
            val l = layout(w, 1000)
            val count = l.masonryColumns(PageWidth.Feed)
            val usable = l.contentWidth(PageWidth.Feed).value - 32f
            assertTrue("$w dp: $count columns", count in 2..4)
            assertTrue("$w dp: each column keeps the minimum card width", (usable - 12f * (count - 1)) / count >= 200f)
        }
    }

    @Test fun noColumnGoesNarrowerThanTheMinimumCard() {
        for (w in 600..1600 step 25) {
            val l = layout(w, 1000)
            val count = l.columns(PageWidth.Feed)
            val usable = l.contentWidth(PageWidth.Feed).value - 16f
            assertTrue("$w dp: $count columns", (usable - 8f * (count - 1)) / count >= 200f)
        }
    }

    @Test fun listsAndFormsStayOneCentredColumn() {
        val tablet = layout(1280, 800)
        assertEquals(1, tablet.columns(PageWidth.List))
        assertEquals(1, tablet.columns(PageWidth.Form))
        assertEquals(760.dp, tablet.contentWidth(PageWidth.List))
        assertEquals(680.dp, tablet.contentWidth(PageWidth.Form))
        assertEquals(300.dp, tablet.inset(PageWidth.Form))
        // Narrower than the cap: nothing to centre.
        assertEquals(0.dp, layout(600, 960).inset(PageWidth.List))
    }

    @Test fun feedIsCappedOnHugeScreens() {
        val huge = layout(2400, 1500)
        assertEquals(1600.dp, huge.contentWidth(PageWidth.Feed))
        assertEquals(400.dp, huge.inset(PageWidth.Feed))
    }

    @Test fun shortsUseNormalPosterWidth() {
        assertEquals(4, layout(600, 960).shortColumns(PageWidth.Feed))
        assertEquals(5, layout(800, 1280).shortColumns(PageWidth.Feed))
        assertEquals(8, layout(1280, 800).shortColumns(PageWidth.Feed))
    }

    @Test fun watchPageSplitsOnlyOnWideLandscapeTablets() {
        assertTrue(layout(1280, 800).splitWatch)
        assertFalse("portrait tablet", layout(800, 1280).splitWatch)
        assertTrue("small tablet, landscape", layout(960, 600).splitWatch)
        assertFalse("tablet split to a narrow window", layout(500, 800, smallest = 800).splitWatch)
    }
}
