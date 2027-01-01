package app.pluto.ui.tv

import app.pluto.core.model.Video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvShortsTest {
    @Test fun shortQueueFiltersAndDeduplicates() {
        val items = listOf(
            Video(id = "v1", title = "Long", isShort = false),
            Video(id = "s1", title = "Short 1", isShort = true),
            Video(id = "s1", title = "Short 1 dup", isShort = true),
            Video(id = "", title = "Blank", isShort = true),
            Video(id = "s2", title = "Short 2", isShort = true),
        )
        assertEquals(listOf("s1", "s2"), shortQueue(items).map { it.id })
    }

    @Test fun buildQueueFromStartPrependsMissingStartShort() {
        val s1 = Video(id = "s1", title = "One", isShort = true)
        val s2 = Video(id = "s2", title = "Two", isShort = true)
        val s3 = Video(id = "s3", title = "Three", isShort = true)
        assertEquals(listOf("s1", "s2", "s3"), TvShortsLogic.buildQueueFromStart(s1, listOf(s2, s3)).map { it.id })
        assertEquals(listOf("s2", "s3"), TvShortsLogic.buildQueueFromStart(s3, listOf(s2, s3)).map { it.id })
    }

    @Test fun initialIndexAndNavigationClampAtEnds() {
        val queue = listOf(
            Video(id = "s1", title = "One", isShort = true),
            Video(id = "s2", title = "Two", isShort = true),
            Video(id = "s3", title = "Three", isShort = true),
        )
        assertEquals(1, TvShortsLogic.initialIndex(queue, "s2"))
        assertEquals(0, TvShortsLogic.initialIndex(queue, "missing"))
        assertEquals(-1, TvShortsLogic.initialIndex(emptyList(), "s1"))

        assertEquals(0, TvShortsLogic.nextIndex(0, queue.size, TvShortsDirection.UP))
        assertEquals(1, TvShortsLogic.nextIndex(0, queue.size, TvShortsDirection.DOWN))
        assertEquals(1, TvShortsLogic.nextIndex(2, queue.size, TvShortsDirection.UP))
        assertEquals(2, TvShortsLogic.nextIndex(2, queue.size, TvShortsDirection.DOWN))
        assertEquals(-1, TvShortsLogic.nextIndex(0, 0, TvShortsDirection.DOWN))
    }

    @Test fun positionLabelAndSeekClampingWorkCorrectly() {
        assertEquals("2 / 8", TvShortsLogic.positionLabel(1, 8))
        assertEquals("", TvShortsLogic.positionLabel(0, 0))
        assertEquals("", TvShortsLogic.positionLabel(8, 8))

        assertEquals(0L, TvShortsLogic.clampSeek(2_000L, -TV_SHORT_SEEK_STEP_MS, 30_000L))
        assertEquals(30_000L, TvShortsLogic.clampSeek(28_000L, TV_SHORT_SEEK_STEP_MS, 30_000L))
        assertEquals(15_000L, TvShortsLogic.clampSeek(10_000L, TV_SHORT_SEEK_STEP_MS, 30_000L))
    }

    @Test fun shouldRecordPreventsDoubleRecordingAndAllowsTitleUpgrade() {
        val seen = HashMap<String, Boolean>()
        assertTrue(TvShortsLogic.shouldRecord(seen, "s1", null))
        seen["s1"] = false
        assertFalse(TvShortsLogic.shouldRecord(seen, "s1", null))
        assertFalse(TvShortsLogic.shouldRecord(seen, "s1", ""))
        assertTrue(TvShortsLogic.shouldRecord(seen, "s1", "Real title"))
        seen["s1"] = true
        assertFalse(TvShortsLogic.shouldRecord(seen, "s1", "Real title"))
        assertFalse(TvShortsLogic.shouldRecord(seen, "s1", null))
        assertFalse(TvShortsLogic.shouldRecord(seen, "", "Title"))
    }

    @Test fun resolveBackClosesPanelBeforeExiting() {
        assertEquals(TvWatchBackAction.CLOSE_PANEL, TvShortsLogic.resolveBack(panelOpen = true))
        assertEquals(TvWatchBackAction.EXIT, TvShortsLogic.resolveBack(panelOpen = false))
    }
}
