package app.pluto.ui

import app.pluto.core.model.Comment
import app.pluto.ui.player.filterComments
import org.junit.Assert.assertEquals
import org.junit.Test

/** Searching comments: words match anywhere, case does not matter, and the loaded order stays. */
class CommentFilterTest {
    private val comments = listOf(
        Comment("a", "@one", text = "The stove first lit up at night."),
        Comment("b", "@two", text = "Rain sounds on the tin roof."),
        Comment("c", "@three", text = "A second STOVE shot at dawn."),
    )

    @Test fun blankQueryKeepsEveryComment() {
        assertEquals(comments, filterComments(comments, ""))
        assertEquals(comments, filterComments(comments, "   "))
    }

    @Test fun matchesTextIgnoringCase() {
        assertEquals(listOf("a", "c"), filterComments(comments, "StOvE").map { it.id })
    }

    @Test fun unmatchedQueryGivesAnEmptyList() {
        assertEquals(emptyList<Comment>(), filterComments(comments, "zzzz"))
    }
}
