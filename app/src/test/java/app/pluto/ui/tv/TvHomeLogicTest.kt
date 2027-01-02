package app.pluto.ui.tv

import app.pluto.core.model.Channel
import app.pluto.core.model.Chip
import app.pluto.core.model.Feed
import app.pluto.core.model.Post
import app.pluto.core.model.Shelf
import app.pluto.core.model.ShelfKind
import app.pluto.core.model.Video
import app.pluto.data.WatchEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvHomeLogicTest {
    @Test fun composeHomeRowsOrdersVideosShortsContinueWatchingAndOthers() {
        val v1 = Video(id = "v1", title = "Main video")
        val s1 = Video(id = "s1", title = "Short 1", isShort = true)
        val ch = Channel(id = "c1", title = "Chan")
        val post = Post(id = "p1", title = "Update")
        val hist = Video(id = "h1", title = "Watched halfway", durationSec = 100)
        val histShort = Video(id = "hs1", title = "Short hist", isShort = true)
        val feed = Feed(
            shelves = listOf(
                Shelf(title = "Community", items = listOf(post), kind = ShelfKind.CAROUSEL),
                Shelf(title = null, items = listOf(s1), kind = ShelfKind.SHORTS),
                Shelf(title = "For you", items = listOf(v1), kind = ShelfKind.FEED),
                Shelf(title = "Creators", items = listOf(ch), kind = ShelfKind.CAROUSEL),
            ),
        )
        val rows = TvHomeLogic.composeHomeRows(
            feed = feed,
            history = listOf(WatchEntry(hist, 10L), WatchEntry(histShort, 20L)),
            positions = mapOf("h1" to 45_000L),
        )
        assertEquals(5, rows.size)
        assertEquals("For you", rows[0].title)
        assertFalse((rows[0] as TvFeedRow.Videos).isShorts)
        assertEquals("Shorts", rows[1].title)
        assertEquals(listOf("s1"), (rows[1] as TvFeedRow.Shorts).items.map { it.id })
        assertEquals("Continue watching", rows[2].title)
        val continueVideos = (rows[2] as TvFeedRow.Videos).items
        assertEquals(listOf("h1"), continueVideos.map { it.id })
        assertEquals(0.45f, continueVideos.first().progress ?: 0f, 0.01f)
        assertTrue(rows[3] is TvFeedRow.Posts)
        assertTrue(rows[4] is TvFeedRow.Channels)
    }

    @Test fun composeHomeRowsOmitsContinueWatchingWhenHistoryEmpty() {
        val feed = Feed(shelves = listOf(Shelf(title = "Feed", items = listOf(Video("v1", "A")), kind = ShelfKind.FEED)))
        val rows = TvHomeLogic.composeHomeRows(feed = feed, history = emptyList(), positions = emptyMap())
        assertEquals(1, rows.size)
        assertEquals("Feed", rows.first().title)
    }

    @Test fun categorySelectionResolvesAllAndToggleBackToNull() {
        val chips = listOf(
            Chip("All", selected = true),
            Chip("Music", token = "topic:MUSIC"),
            Chip("Gaming", token = "topic:GAMING"),
        )
        assertEquals("All", TvHomeLogic.activeCategoryLabel(chips, null))
        assertEquals("Music", TvHomeLogic.activeCategoryLabel(chips, "Music"))
        assertNull(TvHomeLogic.resolveCategorySelection(chips[0], chips.first(), "Music"))
        assertEquals("Music", TvHomeLogic.resolveCategorySelection(chips[1], chips.first(), null))
        assertNull(TvHomeLogic.resolveCategorySelection(chips[1], chips.first(), "Music"))
        assertNull(TvHomeLogic.resolveCategorySelection(Chip("All"), chips.first(), "Gaming"))
    }
}
