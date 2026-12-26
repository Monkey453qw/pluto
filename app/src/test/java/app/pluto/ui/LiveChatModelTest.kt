package app.pluto.ui

import app.pluto.core.YouTube
import app.pluto.core.model.ChatMessage
import app.pluto.core.model.ChatPage
import app.pluto.ui.player.LiveChatModel
import app.pluto.ui.player.mergeChatMessages
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class LiveChatModelTest {

    @Test
    fun messageAndAuthorRemovalsAreAppliedToExistingMessages() {
        val previous = listOf(
            ChatMessage(
                id = "keep",
                author = "Keep",
                channelId = "UCkeep",
                text = "Still here",
            ),
            ChatMessage(
                id = "remove-by-author",
                author = "Removed author",
                channelId = "UCremoved",
                text = "Gone",
            ),
            ChatMessage(
                id = "remove-by-id",
                author = "Another author",
                channelId = "UCanother",
                text = "Also gone",
            ),
        )

        val page = ChatPage(
            messages = listOf(
                ChatMessage(
                    id = "new",
                    author = "New",
                    channelId = "UCnew",
                    text = "Newest",
                ),
            ),
            removedIds = setOf("remove-by-id"),
            removedAuthors = setOf("UCremoved"),
            continuation = "next",
        )

        val merged = mergeChatMessages(previous, page)

        assertEquals(
            listOf("new", "keep"),
            merged.map(ChatMessage::id),
        )
    }

    @Test
    fun stopCancelsTheWaitAndPreventsAnotherRequest() = runBlocking {
        val requests = AtomicInteger()
        val waiting = CompletableDeferred<Unit>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

        val yt = YouTube(
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    requests.incrementAndGet()
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(
                            pageResponse("next", "hello").toResponseBody(
                                "application/json".toMediaType(),
                            ),
                        )
                        .build()
                }
                .build(),
        )

        val model = LiveChatModel(
            yt = yt,
            scope = scope,
            waitForNext = { _ ->
                waiting.complete(Unit)
                awaitCancellation()
            },
        )

        model.start("video-one", "initial-token")

        withTimeout(5_000) {
            waiting.await()
        }

        assertEquals(1, requests.get())
        assertEquals("hello", model.state.value.messages.single().text)

        model.stop()
        delay(50)

        assertEquals(1, requests.get())
        assertFalse(model.state.value.loading)
    }

    @Test
    fun switchingVideoReplacesTheOldChatSession() = runBlocking {
        val requests = AtomicInteger()
        val waiting = CompletableDeferred<Unit>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

        val yt = YouTube(
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val count = requests.incrementAndGet()
                    val message = if (count == 1) "first video" else "second video"

                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(
                            pageResponse("next-$count", message).toResponseBody(
                                "application/json".toMediaType(),
                            ),
                        )
                        .build()
                }
                .build(),
        )

        val model = LiveChatModel(
            yt = yt,
            scope = scope,
            waitForNext = { _ ->
                waiting.complete(Unit)
                awaitCancellation()
            },
        )

        model.start("video-one", "token-one")

        withTimeout(5_000) {
            waiting.await()
        }

        model.start("video-two", "token-two")

        withTimeout(5_000) {
            while (model.state.value.messages.firstOrNull()?.text != "second video") {
                delay(10)
            }
        }

        assertEquals("second video", model.state.value.messages.first().text)
        assertEquals(2, requests.get())

        model.stop()
    }

    @Test
    fun failedContinuationStopsAndExplicitRetryStartsFromOriginalToken() = runBlocking {
        val requests = AtomicInteger()
        val requestedBodies = mutableListOf<String>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

        val yt = YouTube(
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val request = chain.request()
                    requestedBodies += Buffer().also {
                        request.body?.writeTo(it)
                    }.readUtf8()

                    val count = requests.incrementAndGet()

                    if (count <= 3) {
                        Response.Builder()
                            .request(request)
                            .protocol(Protocol.HTTP_1_1)
                            .code(400)
                            .message("Bad Request")
                            .body(
                                """{"error":{"message":"Continuation expired"}}"""
                                    .toResponseBody("application/json".toMediaType()),
                            )
                            .build()
                    } else {
                        Response.Builder()
                            .request(request)
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(
                                pageResponse(null, "recovered").toResponseBody(
                                    "application/json".toMediaType(),
                                ),
                            )
                            .build()
                    }
                }
                .build(),
        )

        val model = LiveChatModel(
            yt = yt,
            scope = scope,
            retryMs = 0,
            waitForNext = { _ -> },
        )

        model.start("video", "original-token")

        withTimeout(5_000) {
            while (!model.state.value.failed) delay(10)
        }

        assertEquals(3, requests.get())
        assertTrue(model.state.value.failed)

        model.retry()

        withTimeout(5_000) {
            while (model.state.value.messages.none { it.text == "recovered" }) {
                delay(10)
            }
        }

        assertEquals(4, requests.get())
        assertFalse(model.state.value.failed)
        assertTrue(
            requestedBodies.last().contains(
                """"continuation":"original-token"""",
            ),
        )
    }

    private fun pageResponse(
        continuation: String?,
        text: String,
    ): String {
        val next = continuation?.let {
            """
            "continuations": [
              {
                "timedContinuationData": {
                  "continuation": "$it",
                  "timeoutMs": 1000
                }
              }
            ]
            """
        } ?: """"continuations": []"""

        val actions = if (text.isEmpty()) {
            "[]"
        } else {
            """
            [
              {
                "addChatItemAction": {
                  "item": {
                    "liveChatTextMessageRenderer": {
                      "id": "message-$text",
                      "authorName": {"simpleText": "Tester"},
                      "authorExternalChannelId": "UCtester",
                      "message": {
                        "runs": [{"text": "$text"}]
                      }
                    }
                  }
                }
              }
            ]
            """.trimIndent()
        }

        return """
            {
              "continuationContents": {
                "liveChatContinuation": {
                  "actions": $actions,
                  $next
                }
              }
            }
        """.trimIndent()
    }
}
