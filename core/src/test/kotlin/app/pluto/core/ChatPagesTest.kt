package app.pluto.core

import app.pluto.core.parse.ChatPages
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChatPagesTest {

    @Test
    fun extractsInitialContinuationFromConversationBar() {
        val bar = Json.parseToJsonElement(
            """
            {
              "isReplay": false,
              "continuations": [
                {
                  "timedContinuationData": {
                    "continuation": "initial-chat-token",
                    "timeoutMs": 5000
                  }
                }
              ]
            }
            """.trimIndent(),
        )

        assertEquals("initial-chat-token", ChatPages.token(bar))
    }

    @Test
    fun replayDoesNotExposeLiveContinuation() {
        val bar = Json.parseToJsonElement(
            """
            {
              "isReplay": true,
              "continuations": [
                {
                  "timedContinuationData": {
                    "continuation": "replay-token"
                  }
                }
              ]
            }
            """.trimIndent(),
        )

        assertNull(ChatPages.token(bar))
    }

    @Test
    fun missingConversationBarHasNoToken() {
        assertNull(ChatPages.token(null))
    }

    @Test
    fun parsesTextPaidMessagesRolesAndNextContinuation() {
        val root = Json.parseToJsonElement(
            """
            {
              "continuationContents": {
                "liveChatContinuation": {
                  "actions": [
                    {
                      "addChatItemAction": {
                        "item": {
                          "liveChatTextMessageRenderer": {
                            "id": "m1",
                            "authorName": {"simpleText": "@owner"},
                            "authorExternalChannelId": "UCowner",
                            "authorPhoto": {
                              "thumbnails": [
                                {"url": "https://example.test/avatar.jpg"}
                              ]
                            },
                            "authorBadges": [
                              {
                                "liveChatAuthorBadgeRenderer": {
                                  "icon": {"iconType": "OWNER"}
                                }
                              }
                            ],
                            "message": {
                              "runs": [
                                {"text": "Hello "},
                                {
                                  "emoji": {
                                    "emojiId": "😀",
                                    "shortcuts": [":smile:"],
                                    "isCustomEmoji": false
                                  }
                                }
                              ]
                            }
                          }
                        }
                      }
                    },
                    {
                      "addChatItemAction": {
                        "item": {
                          "liveChatPaidMessageRenderer": {
                            "id": "m2",
                            "authorName": {"simpleText": "Supporter"},
                            "authorExternalChannelId": "UCsupporter",
                            "purchaseAmountText": {"simpleText": "$5.00"},
                            "message": {
                              "runs": [{"text": "Thanks!"}]
                            },
                            "authorBadges": [
                              {
                                "liveChatAuthorBadgeRenderer": {
                                  "customThumbnail": {
                                    "thumbnails": [
                                      {"url": "https://example.test/member.jpg"}
                                    ]
                                  }
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  ],
                  "continuations": [
                    {
                      "timedContinuationData": {
                        "continuation": "next-token",
                        "timeoutMs": 7000
                      }
                    }
                  ]
                }
              }
            }
            """.trimIndent(),
        )

        val page = ChatPages.page(root)

        assertEquals(2, page.messages.size)
        assertEquals("m1", page.messages[0].id)
        assertEquals("@owner", page.messages[0].author)
        assertEquals("Hello 😀", page.messages[0].text)
        assertEquals("UCowner", page.messages[0].channelId)
        assertEquals("https://example.test/avatar.jpg", page.messages[0].avatar)
        assertTrue(page.messages[0].isOwner)

        assertEquals("m2", page.messages[1].id)
        assertEquals("Thanks!", page.messages[1].text)
        assertEquals("$5.00", page.messages[1].paid)
        assertTrue(page.messages[1].isMember)

        assertEquals("next-token", page.continuation)
        assertEquals(7000L, page.waitMs)
    }

    @Test
    fun parsesMessageAndAuthorRemovalActions() {
        val root = Json.parseToJsonElement(
            """
            {
              "continuationContents": {
                "liveChatContinuation": {
                  "actions": [
                    {
                      "removeChatItemAction": {
                        "targetItemId": "removed-one"
                      }
                    },
                    {
                      "markChatItemAsDeletedAction": {
                        "targetItemId": "removed-two"
                      }
                    },
                    {
                      "removeChatItemByAuthorAction": {
                        "externalChannelId": "UCremoved"
                      }
                    },
                    {
                      "markChatItemsByAuthorAsDeletedAction": {
                        "externalChannelId": "UCalso-removed"
                      }
                    }
                  ],
                  "continuations": [
                    {
                      "invalidationContinuationData": {
                        "continuation": "after-removals",
                        "timeoutMs": 9000
                      }
                    }
                  ]
                }
              }
            }
            """.trimIndent(),
        )

        val page = ChatPages.page(root)

        assertEquals(
            setOf("removed-one", "removed-two"),
            page.removedIds,
        )
        assertEquals(
            setOf("UCremoved", "UCalso-removed"),
            page.removedAuthors,
        )
        assertEquals("after-removals", page.continuation)
        assertEquals(9000L, page.waitMs)
    }

    @Test
    fun continuationWaitIsClamped() {
        val tooShort = pageWithWait(10)
        val tooLong = pageWithWait(90_000)

        assertEquals(1_000L, tooShort.waitMs)
        assertEquals(15_000L, tooLong.waitMs)
    }

    @Test
    fun missingContinuationMarksChatAsEnded() {
        val root = Json.parseToJsonElement(
            """
            {
              "continuationContents": {
                "liveChatContinuation": {
                  "actions": [],
                  "continuations": []
                }
              }
            }
            """.trimIndent(),
        )

        assertNull(ChatPages.page(root).continuation)
    }

    @Test
    fun liveChatUsesItsOwnEndpointAndContinuationBody() = runBlocking {
        var path: String? = null
        var requestBody: String? = null

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                path = request.url.encodedPath
                requestBody = Buffer().also {
                    request.body?.writeTo(it)
                }.readUtf8()

                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(
                        """
                        {
                          "continuationContents": {
                            "liveChatContinuation": {
                              "actions": [],
                              "continuations": []
                            }
                          }
                        }
                        """.trimIndent().toResponseBody(
                            "application/json".toMediaType(),
                        ),
                    )
                    .build()
            }
            .build()

        YouTube(client).liveChat("chat-token")

        assertEquals(
            "/youtubei/v1/live_chat/get_live_chat",
            path,
        )
        assertTrue(
            requestBody.orEmpty().contains(
                """"continuation":"chat-token"""",
            ),
        )
    }

    private fun pageWithWait(waitMs: Long) = ChatPages.page(
        Json.parseToJsonElement(
            """
            {
              "continuationContents": {
                "liveChatContinuation": {
                  "actions": [],
                  "continuations": [
                    {
                      "timedContinuationData": {
                        "continuation": "next",
                        "timeoutMs": $waitMs
                      }
                    }
                  ]
                }
              }
            }
            """.trimIndent(),
        ),
    )
@Test
fun watchPageReadsLiveChatTokenFromConversationBar() {
    val root = Json.parseToJsonElement(
        """
        {
          "contents": {
            "twoColumnWatchNextResults": {
              "results": {
                "results": {
                  "contents": []
                }
              },
              "secondaryResults": {
                "secondaryResults": {
                  "results": []
                }
              },
              "conversationBar": {
                "liveChatRenderer": {
                  "isReplay": false,
                  "continuations": [
                    {
                      "timedContinuationData": {
                        "continuation": "watch-page-chat-token",
                        "timeoutMs": 5000
                      }
                    }
                  ]
                }
              }
            }
          },
          "engagementPanels": []
        }
        """.trimIndent(),
    )

    assertEquals(
        "watch-page-chat-token",
        app.pluto.core.parse.Pages.watch("video-id", root).chatToken,
    )
}
}
