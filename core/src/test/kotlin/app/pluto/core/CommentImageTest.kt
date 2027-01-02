package app.pluto.core

import app.pluto.core.parse.CommentPages
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Comment pictures and GIFs, against invented answers in the shape youtube.com sends. No network. */
class CommentImageTest {
    private fun page(surface: String) = CommentPages.comments(
        Json.parseToJsonElement(
            """{"onResponseReceivedEndpoints":[{"reloadContinuationItemsCommand":{"continuationItems":[
              {"commentThreadRenderer":{"commentViewModel":{"commentViewModel":{
                "commentKey":"k1","commentSurfaceKey":"c1","toolbarSurfaceKey":"t1"}}}}]}}],
              "frameworkUpdates":{"entityBatchUpdate":{"mutations":[
                {"entityKey":"k1","payload":{"commentEntityPayload":{
                  "properties":{"commentId":"c1","content":{"content":"Look at this"},"publishedTime":"1 hour ago"},
                  "author":{"displayName":"@tester"},"toolbar":{}}}},
                {"entityKey":"c1","payload":{"commentSurfaceEntityPayload":$surface}}
              ]}}}""",
        ),
    )

    @Test fun readsTheAttachedPictureAtItsLargestSize() {
        val comment = page(
            """{"imageAttachmentViewModel":{"commentImageAttachmentViewModel":{
              "width":480,"height":270,
              "image":{"sources":[
                {"url":"https://img/small.jpg","width":120,"height":68},
                {"url":"https://img/large.jpg","width":480,"height":270}]}}}}""",
        ).comments.single()
        assertEquals("https://img/large.jpg", comment.image?.url)
        assertEquals(480, comment.image?.width)
        assertEquals(270, comment.image?.height)
        assertEquals("Look at this", comment.text)
    }

    @Test fun readsTheOlderSurfaceWithSourcesDirectlyOnIt() {
        val comment = page(
            """{"imageAttachmentViewModel":{"image":{"sources":[
              {"url":"https://img/gif.gif","width":320,"height":180}]}}}""",
        ).comments.single()
        assertEquals("https://img/gif.gif", comment.image?.url)
        assertEquals(320, comment.image?.width)
    }

    @Test fun aCommentWithoutAPictureKeepsNone() {
        val comment = page("{}").comments.single()
        assertNull(comment.image)
    }
}
