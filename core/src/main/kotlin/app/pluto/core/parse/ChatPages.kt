package app.pluto.core.parse

import app.pluto.core.json.arr
import app.pluto.core.json.at
import app.pluto.core.json.bool
import app.pluto.core.json.get
import app.pluto.core.json.long
import app.pluto.core.json.renderer
import app.pluto.core.json.rendererKey
import app.pluto.core.json.string
import app.pluto.core.json.text
import app.pluto.core.model.ChatMessage
import app.pluto.core.model.ChatPage
import kotlinx.serialization.json.JsonElement

/**
 * Parses the live-chat bar and continuation pages returned by InnerTube.
 */
object ChatPages {

    /**
     * The conversation bar is absent for videos without chat.
     * Replays expose a chat renderer too, but must not be polled as live chat.
     */
    internal fun token(bar: JsonElement?): String? {
        if (bar == null || bar["isReplay"].bool == true) return null

        return bar["continuations"].arr
            .firstOrNull()
            ?.renderer
            ?.get("continuation")
            ?.string
            ?.takeIf(String::isNotBlank)
    }

    fun page(root: JsonElement): ChatPage {
        val chat = root.at("continuationContents", "liveChatContinuation")
        val actions = chat["actions"].arr
        val next = chat["continuations"].arr.firstOrNull()?.renderer

        val messages = actions.mapNotNull { action ->
            message(action.at("addChatItemAction", "item"))
        }

        val removedIds = actions.mapNotNullTo(LinkedHashSet()) { action ->
            (
                action["removeChatItemAction"]
                    ?: action["markChatItemAsDeletedAction"]
                )["targetItemId"].string
        }

        val removedAuthors = actions.mapNotNullTo(LinkedHashSet()) { action ->
            (
                action["removeChatItemByAuthorAction"]
                    ?: action["markChatItemsByAuthorAsDeletedAction"]
                )["externalChannelId"].string
        }

        return ChatPage(
            messages = messages,
            removedIds = removedIds,
            removedAuthors = removedAuthors,
            continuation = next?.get("continuation")?.string
                ?.takeIf(String::isNotBlank),
            waitMs = (next?.get("timeoutMs")?.long ?: 5_000L)
                .coerceIn(MIN_WAIT_MS, MAX_WAIT_MS),
        )
    }

    private fun message(item: JsonElement?): ChatMessage? {
        if (item == null) return null

        val key = item.rendererKey
        if (
            key != "liveChatTextMessageRenderer" &&
            key != "liveChatPaidMessageRenderer"
        ) {
            return null
        }

        val message = item.renderer
        val badges = message["authorBadges"].arr.map {
            it["liveChatAuthorBadgeRenderer"]
        }
        val roles = badges.mapNotNull {
            it.at("icon", "iconType").string
        }

        val text = words(message["message"])
        val paid = message["purchaseAmountText"].text

        // Paid messages can have an amount and no ordinary message text.
        if (text.isEmpty() && paid == null) return null

        return ChatMessage(
            id = message["id"].string ?: return null,
            author = message["authorName"].text.orEmpty(),
            avatar = message.at("authorPhoto", "thumbnails")
                .arr.lastOrNull()?.get("url")?.string,
            channelId = message["authorExternalChannelId"].string,
            text = text,
            paid = paid,
            isOwner = "OWNER" in roles,
            isModerator = "MODERATOR" in roles,
            isMember = badges.any { it["customThumbnail"] != null },
        )
    }

    /**
     * Keeps standard emoji as Unicode. For custom channel emoji, use the
     * channel-specific emoji name because the image URL is not a text value.
     */
    private fun words(message: JsonElement?): String =
        message["runs"].arr.joinToString("") { run ->
            val emoji = run["emoji"]
                ?: return@joinToString run["text"].string.orEmpty()

            val name = emoji["shortcuts"].arr.firstOrNull()?.string.orEmpty()

            if (emoji["isCustomEmoji"].bool == true) {
                name
            } else {
                emoji["emojiId"].string ?: name
            }
        }.trim()

    private const val MIN_WAIT_MS = 1_000L
    private const val MAX_WAIT_MS = 15_000L
}
