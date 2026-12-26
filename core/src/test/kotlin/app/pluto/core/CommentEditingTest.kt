package app.pluto.core

import app.pluto.core.model.Comment
import app.pluto.core.parse.CommentPages
import app.pluto.core.parse.CommentRefused
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CommentEditingTest {

    private val commentResponse = """
        {
          "onResponseReceivedEndpoints": [
            {
              "reloadContinuationItemsCommand": {
                "continuationItems": [
                  {
                    "commentThreadRenderer": {
                      "commentViewModel": {
                        "commentViewModel": {
                          "commentKey": "comment-key",
                          "toolbarSurfaceKey": "surface-key"
                        }
                      }
                    }
                  }
                ]
              }
            }
          ],
          "frameworkUpdates": {
            "entityBatchUpdate": {
              "mutations": [
                {
                  "entityKey": "comment-key",
                  "payload": {
                    "commentEntityPayload": {
                      "properties": {
                        "commentId": "comment-id",
                        "content": {
                          "content": "My original comment"
                        }
                      },
                      "author": {
                        "displayName": "Tester"
                      },
                      "toolbar": {}
                    }
                  }
                },
                {
                  "entityKey": "surface-key",
                  "payload": {
                    "engagementToolbarSurfaceEntityPayload": {
                      "commentDialogRenderer": {
                        "editableText": "Original editable text",
                        "updateCommentEndpoint": {
                          "updateCommentParams": "edit-token"
                        }
                      },
                      "items": [
                        {
                          "iconType": "DELETE",
                          "confirmDialogRenderer": {
                            "performCommentActionEndpoint": {
                              "action": "delete-token"
                            }
                          }
                        }
                      ]
                    }
                  }
                }
              ]
            }
          }
        }
    """.trimIndent()

    private fun fakeYouTube(
        answer: String,
        requests: MutableList<Pair<String, String>>,
    ) = YouTube(
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                val body = Buffer().also {
                    request.body?.writeTo(it)
                }.readUtf8()

                requests += request.url.encodedPath to body

                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(
                        answer.toResponseBody(
                            "application/json".toMediaType(),
                        ),
                    )
                    .build()
            }
            .build(),
    )

    @Test
    fun parsesOwnCommentEditAndDeleteCapabilities() {
        val comment = CommentPages.comments(
            Json.parseToJsonElement(commentResponse),
        ).comments.single()

        assertEquals("comment-id", comment.id)
        assertEquals("My original comment", comment.text)
        assertEquals("edit-token", comment.editToken)
        assertEquals("Original editable text", comment.editText)
        assertEquals("delete-token", comment.deleteToken)
    }

    @Test
    fun editUsesTheTopLevelCommentEndpoint() = runBlocking {
        val requests = mutableListOf<Pair<String, String>>()
        val yt = fakeYouTube(
            """{"actionResult":{"status":"STATUS_SUCCEEDED"}}""",
            requests,
        )

        val comment = Comment(
            id = "c1",
            author = "Tester",
            text = "Before",
            editToken = "edit-token",
        )

        yt.editComment(comment, "After")

        assertEquals(
            "/youtubei/v1/comment/update_comment",
            requests.single().first,
        )

        val body = Json.parseToJsonElement(
            requests.single().second,
        ).jsonObject

        assertEquals(
            "edit-token",
            body.getValue("updateCommentParams").jsonPrimitive.content,
        )
        assertEquals(
            "After",
            body.getValue("commentText").jsonPrimitive.content,
        )
    }

    @Test
    fun editUsesTheReplyEndpointForReplies() = runBlocking {
        val requests = mutableListOf<Pair<String, String>>()
        val yt = fakeYouTube(
            """{"actionResult":{"status":"STATUS_SUCCEEDED"}}""",
            requests,
        )

        val reply = Comment(
            id = "r1",
            author = "Tester",
            text = "Before",
            isReply = true,
            editToken = "reply-edit-token",
        )

        yt.editComment(reply, "After")

        assertEquals(
            "/youtubei/v1/comment/update_comment_reply",
            requests.single().first,
        )

        val body = Json.parseToJsonElement(
            requests.single().second,
        ).jsonObject

        assertEquals(
            "reply-edit-token",
            body.getValue("updateReplyParams").jsonPrimitive.content,
        )
        assertEquals(
            "After",
            body.getValue("replyText").jsonPrimitive.content,
        )
    }

    @Test
    fun deletionUsesTheServerProvidedActionToken() = runBlocking {
        val requests = mutableListOf<Pair<String, String>>()
        val yt = fakeYouTube(
            """{"actionResult":{"status":"STATUS_SUCCEEDED"}}""",
            requests,
        )

        val comment = Comment(
            id = "c1",
            author = "Tester",
            text = "Mine",
            editToken = "edit-token",
            deleteToken = "delete-token",
        )

        yt.deleteComment(comment)

        assertEquals(
            "/youtubei/v1/comment/perform_comment_action",
            requests.single().first,
        )

        val body = Json.parseToJsonElement(
            requests.single().second,
        ).jsonObject

        assertEquals(
            "delete-token",
            body.getValue("actions")
                .jsonArray.single().jsonPrimitive.content,
        )
    }

    @Test
    fun failedActionResultsAreRejected() {
        val response = Json.parseToJsonElement(
            """
            {
              "actionResults": [
                {
                  "status": "STATUS_FAILED",
                  "feedback": {
                    "simpleText": "You cannot edit this comment"
                  }
                }
              ]
            }
            """.trimIndent(),
        )

        val error = assertFailsWith<CommentRefused> {
            CommentPages.checkTaken(response)
        }

        assertEquals(
            "You cannot edit this comment",
            error.message,
        )
    }

    @Test
    fun missingEditAndDeleteTokensAreRejected() = runBlocking {
        val yt = fakeYouTube(
            """{"actionResult":{"status":"STATUS_SUCCEEDED"}}""",
            mutableListOf(),
        )

        val comment = Comment(
            id = "c1",
            author = "Tester",
            text = "Mine",
        )

        assertFailsWith<CommentRefused> {
            yt.editComment(comment, "Changed")
        }

        assertFailsWith<CommentRefused> {
            yt.deleteComment(comment)
        }
    }
}
