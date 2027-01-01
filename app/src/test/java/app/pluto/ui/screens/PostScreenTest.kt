package app.pluto.ui.screens

import app.pluto.core.model.Poll
import app.pluto.core.model.PollChoice
import app.pluto.core.model.Post
import app.pluto.util.AppJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PostScreenTest {
    private fun post() = Post(
        id = "Ugkx1",
        title = "A post about the new episode",
        likesText = "1.2K",
        commentsText = "48",
        images = listOf("https://example.com/a.jpg"),
        poll = Poll(choices = listOf(PollChoice("Yes", selected = true, selectToken = "tok")), totalVotesText = "9"),
        liked = true,
        likeAction = "like-tok",
        unlikeAction = "unlike-tok",
        commentsParams = "params-tok",
    )

    @Test fun encodedPostComesBackWhole() {
        val encoded = AppJson.encodeToString(Post.serializer(), post())
        val back = decodePost(encoded)
        assertEquals(post(), back)
    }

    @Test fun unreadablePayloadIsNoPost() {
        assertNull(decodePost(""))
        assertNull(decodePost("{\"not a post\": true}"))
        assertTrue(post().poll?.hasVoted == true)
    }
}
