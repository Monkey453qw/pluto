package app.pluto.ui.tv

import app.pluto.core.model.Channel
import app.pluto.core.model.ChannelRef
import app.pluto.core.model.Comment
import app.pluto.core.model.SortOption
import app.pluto.core.model.Video
import app.pluto.core.model.WatchPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvWatchLogicTest {
    @Test fun wideLayoutMatchesSixteenByNineAndWider() {
        assertTrue(TvWatchLogic.isWideWatchLayout(widthDp = 1280, heightDp = 720))
        assertTrue(TvWatchLogic.isWideWatchLayout(widthDp = 1920, heightDp = 1080))
        assertTrue(TvWatchLogic.isWideWatchLayout(widthDp = 2560, heightDp = 1080))
        assertFalse(TvWatchLogic.isWideWatchLayout(widthDp = 1200, heightDp = 750))
        assertFalse(TvWatchLogic.isWideWatchLayout(widthDp = 1024, heightDp = 768))
        assertFalse(TvWatchLogic.isWideWatchLayout(widthDp = 1280, heightDp = 0))
    }

    @Test fun rightTabsIncludeChatOnlyWhenAvailable() {
        assertEquals(
            listOf(TvWatchRightTab.NEXT, TvWatchRightTab.FROM_CREATOR, TvWatchRightTab.SHORTS, TvWatchRightTab.COMMENTS),
            TvWatchLogic.rightTabs(hasLiveChat = false),
        )
        assertEquals(
            listOf(
                TvWatchRightTab.NEXT,
                TvWatchRightTab.FROM_CREATOR,
                TvWatchRightTab.SHORTS,
                TvWatchRightTab.COMMENTS,
                TvWatchRightTab.CHAT,
            ),
            TvWatchLogic.rightTabs(hasLiveChat = true),
        )
    }

    @Test fun filterQueueSeparatesNextFromCreatorAndShorts() {
        val creatorA = ChannelRef(id = "chA", name = "Creator A")
        val creatorB = ChannelRef(id = "chB", name = "Creator B")
        val items = listOf(
            Video(id = "v1", title = "One", channel = creatorA),
            Video(id = "v2", title = "Two", channel = creatorB),
            Video(id = "s1", title = "Short A", channel = creatorA, isShort = true),
            Video(id = "u1", title = "Upcoming", channel = creatorA, isUpcoming = true),
            Channel(id = "chA", title = "Creator A"),
            Video(id = "v1", title = "Duplicate", channel = creatorA),
        )
        assertEquals(listOf("v1", "v2", "s1"), TvWatchLogic.filterQueue(items, TvWatchRightTab.NEXT, "chA").map { it.id })
        assertEquals(listOf("v1", "s1"), TvWatchLogic.filterQueue(items, TvWatchRightTab.FROM_CREATOR, "chA").map { it.id })
        assertTrue(TvWatchLogic.filterQueue(items, TvWatchRightTab.FROM_CREATOR, null).isEmpty())
        assertEquals(listOf("s1"), TvWatchLogic.filterQueue(items, TvWatchRightTab.SHORTS, "chA").map { it.id })
        assertTrue(TvWatchLogic.filterQueue(items, TvWatchRightTab.COMMENTS, "chA").isEmpty())
    }

    @Test fun commentFilterSortAndTimedWorkCorrectly() {
        val c1 = Comment(id = "1", author = "Alice", text = "Great intro at 2:10")
        val c2 = Comment(id = "2", author = "Bob", text = "Check 0:30 for the reveal")
        val c3 = Comment(id = "3", author = "Carol", text = "No timestamp here")
        val c4 = Comment(id = "4", author = "Dan", text = "Too late at 15:00")

        assertEquals(listOf("1", "2"), TvWatchLogic.filterComments(listOf(c1, c2, c3), "0:").map { it.id })
        assertEquals(listOf("2"), TvWatchLogic.filterComments(listOf(c1, c2, c3), "bob").map { it.id })
        assertEquals(listOf("1", "2", "3"), TvWatchLogic.filterComments(listOf(c1, c2, c3), "  ").map { it.id })

        val timed = TvWatchLogic.sortCommentsForMode(listOf(c1, c2, c3, c4), TvCommentSortMode.TIMED, durationMs = 600_000L)
        assertEquals(listOf("2", "1"), timed.map { it.id })

        val opts = listOf(
            SortOption(title = "Top comments", token = "t1", selected = true),
            SortOption(title = "Newest first", token = "t2", selected = false),
        )
        assertEquals("t1", TvWatchLogic.findSortOption(opts, TvCommentSortMode.TOP)?.token)
        assertEquals("t2", TvWatchLogic.findSortOption(opts, TvCommentSortMode.NEW)?.token)
        assertNull(TvWatchLogic.findSortOption(opts, TvCommentSortMode.TIMED))
    }

    @Test fun qualityViewsSleepAndBackResolutionWork() {
        assertEquals("Audio only", TvWatchLogic.qualityChipLabel(1080, 720, audioOnly = true, isLive = false))
        assertEquals("Auto", TvWatchLogic.qualityChipLabel(1080, 720, audioOnly = false, isLive = true))
        assertEquals("1080p", TvWatchLogic.qualityChipLabel(1080, 720, audioOnly = false, isLive = false))
        assertEquals("4K", TvWatchLogic.qualityChipLabel(null, 2160, audioOnly = false, isLive = false))
        assertEquals("Auto", TvWatchLogic.qualityChipLabel(null, null, audioOnly = false, isLive = false))

        val video = Video(id = "v1", title = "Demo", viewsText = "10 views", publishedText = "1 day ago")
        val page = WatchPage(video = video, viewCount = "1,234 views", relativeDate = "Today")
        assertEquals("1,234 views · Today", TvWatchLogic.viewsAndDateLine(page, video))
        assertEquals("10 views · 1 day ago", TvWatchLogic.viewsAndDateLine(null, video))

        assertEquals("Off", TvWatchLogic.sleepSummary(null, sleepAtEnd = false, nowMs = 1_000L))
        assertEquals("End of video", TvWatchLogic.sleepSummary(null, sleepAtEnd = true, nowMs = 1_000L))
        assertEquals("15 minutes", TvWatchLogic.sleepSummary(15 * 60_000L, sleepAtEnd = false, nowMs = 1_000L))

        assertEquals(TvWatchBackMode.CLOSE_SHEET, TvWatchLogic.resolveBack(TvWatchBackInput(true, true, true, true, true, false)))
        assertEquals(TvWatchBackMode.CLOSE_KEYBOARD, TvWatchLogic.resolveBack(TvWatchBackInput(false, true, true, true, true, false)))
        assertEquals(TvWatchBackMode.CLOSE_RIGHT_OVERLAY, TvWatchLogic.resolveBack(TvWatchBackInput(false, false, true, true, true, false)))
        assertEquals(TvWatchBackMode.SHOW_CONTROLS, TvWatchLogic.resolveBack(TvWatchBackInput(false, false, false, true, false, false)))
        assertEquals(TvWatchBackMode.EXIT_FULLSCREEN, TvWatchLogic.resolveBack(TvWatchBackInput(false, false, false, true, true, false)))
        assertEquals(TvWatchBackMode.EXIT, TvWatchLogic.resolveBack(TvWatchBackInput(false, false, false, false, true, false)))
    }
}
