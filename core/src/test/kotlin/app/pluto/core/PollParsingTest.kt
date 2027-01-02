package app.pluto.core

import app.pluto.core.model.Poll
import app.pluto.core.model.PollChoice
import app.pluto.core.model.Post
import app.pluto.core.parse.CommentRefused
import app.pluto.core.parse.Items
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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PollParsingTest {
    private val json = Json { ignoreUnknownKeys = true }

    private val postFixture = """
        {
          "backstagePostRenderer": {
            "postId": "UgkxPost1",
            "contentText": { "simpleText": "Best format?" },
            "authorText": {
              "runs": [
                {
                  "text": "Pluto Channel",
                  "navigationEndpoint": { "browseEndpoint": { "browseId": "UC123" } }
                }
              ]
            },
            "actionButtons": {
              "commentActionButtonsRenderer": {
                "replyButton": {
                  "buttonRenderer": {
                    "text": { "simpleText": "12" },
                    "navigationEndpoint": {
                      "browseEndpoint": {
                        "browseId": "FEcomment_details",
                        "params": "post-params-1"
                      }
                    }
                  }
                }
              }
            },
            "backstageAttachment": {
              "pollRenderer": {
                "totalVotes": { "simpleText": "1.2K votes" },
                "choices": [
                  {
                    "text": { "simpleText": "Option A" },
                    "voteRatio": 0.65,
                    "votePercentage": { "simpleText": "65%" },
                    "selected": false,
                    "selectServiceEndpoint": {
                      "performCommentActionEndpoint": { "action": "vote-token-a" }
                    },
                    "deselectServiceEndpoint": {
                      "performCommentActionEndpoint": { "action": "unvote-token-a" }
                    }
                  },
                  {
                    "text": { "simpleText": "Option B" },
                    "voteRatioIfNotSelected": 0.35,
                    "votePercentageIfNotSelected": { "simpleText": "35%" },
                    "selected": true,
                    "serviceEndpoint": {
                      "performCommentActionEndpoint": { "action": "vote-token-b" }
                    },
                    "deselectServiceEndpoint": {
                      "performCommentActionEndpoint": { "action": "unvote-token-b" }
                    }
                  }
                ]
              }
            }
          }
        }
    """.trimIndent()

    @Test fun parsesPollChoicesTokensPercentagesAndTotals() {
        val item = Items.item(json.parseToJsonElement(postFixture)) as? Post
        assertNotNull(item)
        assertEquals(listOf("Option A", "Option B"), item.pollChoices)
        assertEquals("FEcomment_details", item.commentsBrowseId)
        assertEquals("post-params-1", item.commentsParams)

        val poll = assertNotNull(item.poll)
        assertEquals("1.2K votes", poll.totalVotesText)
        assertTrue(poll.hasVoted)
        assertEquals(2, poll.choices.size)

        val first = poll.choices[0]
        assertEquals("Option A", first.text)
        assertEquals(0.65f, first.voteRatio)
        assertEquals("65%", first.votePercentage)
        assertFalse(first.selected)
        assertEquals("vote-token-a", first.selectToken)
        assertEquals("unvote-token-a", first.deselectToken)

        val second = poll.choices[1]
        assertEquals("Option B", second.text)
        assertEquals(0.35f, second.voteRatio)
        assertEquals("35%", second.votePercentage)
        assertTrue(second.selected)
        assertEquals("vote-token-b", second.selectToken)
    }

    @Test fun applyLocalPollVoteSelectsAndDeselectsOnlyTargetChoice() {
        val poll = Poll(
            choices = listOf(
                PollChoice("A", selectToken = "ta"),
                PollChoice("B", selected = true, deselectToken = "ub"),
            ),
            totalVotesText = "10 votes",
        )
        val switched = Items.applyLocalPollVote(poll, 0)
        assertTrue(switched.choices[0].selected)
        assertFalse(switched.choices[1].selected)

        val cleared = Items.applyLocalPollVote(switched, 0)
        assertFalse(cleared.choices[0].selected)
        assertFalse(cleared.choices[1].selected)
    }

    @Test fun votePollPostsChoiceTokenAndReturnsUpdatedPoll() = runBlocking {
        var sentBody = ""
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val buffer = Buffer()
                req.body?.writeTo(buffer)
                sentBody = buffer.readUtf8()
                val body = """
                    {
                      "actionResult": { "status": "STATUS_SUCCEEDED" },
                      "pollRenderer": {
                        "totalVotes": { "simpleText": "11 votes" },
                        "choices": [
                          {
                            "text": { "simpleText": "A" },
                            "voteRatio": 0.7,
                            "votePercentage": { "simpleText": "70%" },
                            "selected": true
                          },
                          {
                            "text": { "simpleText": "B" },
                            "voteRatio": 0.3,
                            "votePercentage": { "simpleText": "30%" },
                            "selected": false
                          }
                        ]
                      }
                    }
                """.trimIndent()
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val yt = YouTube(client)
        val initial = Poll(
            choices = listOf(
                PollChoice("A", selectToken = "vote-token-a"),
                PollChoice("B", selectToken = "vote-token-b"),
            ),
            totalVotesText = "10 votes",
        )
        val updated = yt.votePoll(initial, 0)
        val actions = json.parseToJsonElement(sentBody).jsonObject["actions"]!!.jsonArray
        assertEquals("vote-token-a", actions[0].jsonPrimitive.content)
        assertEquals("11 votes", updated.totalVotesText)
        assertTrue(updated.choices[0].selected)
        assertEquals("70%", updated.choices[0].votePercentage)
    }

    @Test fun votePollThrowsWhenTokenMissingOrActionRefused() = runBlocking {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("""{"actionResult":{"status":"STATUS_FAILED","feedback":{"simpleText":"Denied"}}}""".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        val yt = YouTube(client)
        assertFailsWith<CommentRefused> {
            yt.votePoll(Poll(listOf(PollChoice("A", selectToken = null))), 0)
        }
        assertFailsWith<CommentRefused> {
            yt.votePoll(Poll(listOf(PollChoice("A", selectToken = "tok"))), 0)
        }
    }
}
