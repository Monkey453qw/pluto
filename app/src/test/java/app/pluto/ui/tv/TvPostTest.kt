package app.pluto.ui.tv

import app.pluto.core.model.Feed
import app.pluto.core.model.Poll
import app.pluto.core.model.PollChoice
import app.pluto.core.model.Post
import app.pluto.core.model.Shelf
import app.pluto.core.model.ShelfKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvPostTest {
    @Test fun postUrlAndLikeCapabilityWorkCorrectly() {
        assertEquals("https://www.youtube.com/post/p1", TvPostLogic.postUrl("p1"))
        val post = Post(id = "p1", title = "Hi", likeAction = "like-tok", unlikeAction = null)
        assertTrue(TvPostLogic.canLikePost(post, liked = false))
        assertFalse(TvPostLogic.canLikePost(post, liked = true))
    }

    @Test fun pollPreconditionsAndOptimisticUpdatesWorkCorrectly() {
        val choiceA = PollChoice("A", voteRatio = 0.6f, votePercentage = "60%", selectToken = "tok-a")
        val choiceB = PollChoice("B", voteRatio = 0.4f, votePercentage = "40%", selectToken = null)
        assertEquals("Sign in to vote in polls.", TvPostLogic.votePreconditionMessage(signedIn = false, choice = choiceA))
        assertEquals("Couldn't vote right now.", TvPostLogic.votePreconditionMessage(signedIn = true, choice = choiceB))
        assertNull(TvPostLogic.votePreconditionMessage(signedIn = true, choice = choiceA))
        assertEquals(0.6f, TvPostLogic.pollBarFraction(choiceA), 0.001f)
        assertEquals(1f, TvPostLogic.pollBarFraction(PollChoice("C", voteRatio = 1.4f)), 0.001f)

        val updated = TvPostLogic.applyVoteOptimistic(Poll(listOf(choiceA, choiceB)), 0)
        assertTrue(updated.choices[0].selected)
        assertFalse(updated.choices[1].selected)
    }

    @Test fun feedToTvRowsEmitsPostRowsAndDetailKeepsOriginTab() {
        val post = Post(id = "post1", title = "Community update")
        val feed = Feed(shelves = listOf(Shelf(title = "Community", items = listOf(post), kind = ShelfKind.CAROUSEL)))
        val rows = feedToTvRows(feed, "home")
        assertEquals(1, rows.size)
        val postRow = rows[0] as TvFeedRow.Posts
        assertEquals("Community", postRow.title)
        assertEquals(listOf("post1"), postRow.items.map { it.id })

        val detail = TvDetailPage.PostDetail(post, fromTab = TvTab.Subscriptions)
        assertEquals(TvTab.Subscriptions, detail.fromTab)
    }
}
