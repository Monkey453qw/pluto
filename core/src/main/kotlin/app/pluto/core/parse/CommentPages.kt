package app.pluto.core.parse

import app.pluto.core.json.arr
import app.pluto.core.json.at
import app.pluto.core.json.bool
import app.pluto.core.json.findAll
import app.pluto.core.json.findFirst
import app.pluto.core.json.get
import app.pluto.core.json.int
import app.pluto.core.json.long
import app.pluto.core.json.renderer
import app.pluto.core.json.rendererKey
import app.pluto.core.json.string
import app.pluto.core.json.text
import app.pluto.core.model.Comment
import app.pluto.core.model.CommentImage
import app.pluto.core.model.CommentsPage
import app.pluto.core.model.SortOption
import kotlinx.serialization.json.JsonElement

/** YouTube didn't take a comment; [message] is its own reason, when it gave one. */
class CommentRefused(message: String?) : Exception(message)

/** Comments as youtube.com sends them, and what it answers when one is written. */
object CommentPages {
    internal fun sortOptions(items: List<JsonElement>): List<SortOption> = items.mapNotNull { s ->
        val token = s.at("serviceEndpoint", "continuationCommand", "token").string
            ?: s.at("continuation", "reloadContinuationData", "continuation").string
            ?: return@mapNotNull null
        SortOption(s["title"].string ?: return@mapNotNull null, token, s["selected"].bool == true)
    }

    fun comments(root: JsonElement): CommentsPage {
        val entities = entities(root)
        val items = root["onResponseReceivedEndpoints"].arr.flatMap { ep ->
            (ep.at("reloadContinuationItemsCommand", "continuationItems") ?: ep.at("appendContinuationItemsAction", "continuationItems")).arr
        }
        var countText: String? = null
        var sort = emptyList<SortOption>()
        var disabled: String? = null
        var continuation: String? = null
        val comments = ArrayList<Comment>()
        for (item in items) {
            when (item.rendererKey) {
                "commentsHeaderRenderer" -> {
                    val h = item.renderer
                    countText = h["countText"].text ?: h["commentsCount"].text
                    sort = sortOptions(h.at("sortMenu", "sortFilterSubMenuRenderer", "subMenuItems").arr)
                }
                "commentThreadRenderer" -> {
                    val t = item.renderer
                    val vm = t.at("commentViewModel", "commentViewModel") ?: t["commentViewModel"]
                    val repliesToken = t.at("replies", "commentRepliesRenderer", "subThreads").arr.firstNotNullOfOrNull {
                        it.at("continuationItemRenderer", "continuationEndpoint", "continuationCommand", "token").string
                    } ?: t.at("replies", "commentRepliesRenderer", "contents").arr.firstNotNullOfOrNull {
                        it.at("continuationItemRenderer", "continuationEndpoint", "continuationCommand", "token").string
                    }
                    commentFrom(vm, entities, repliesToken, isReply = false)?.let(comments::add)
                }
                "commentViewModel" -> commentFrom(item.renderer, entities, null, isReply = true)?.let(comments::add)
                "continuationItemRenderer" -> {
                    val c = item.renderer
                    continuation = c.at("continuationEndpoint", "continuationCommand", "token").string
                        ?: c.at("button", "buttonRenderer", "command", "continuationCommand", "token").string
                }
                "messageRenderer" -> disabled = item.renderer["text"].text
            }
        }
        // Only a signed-in session is given one, and only where comments can be written.
        val writeToken = items.firstNotNullOfOrNull { it.findFirst("createCommentEndpoint") }?.get("createCommentParams").string
        return CommentsPage(countText, comments, continuation, sort, disabled, writeToken)
    }

    /** The comment or reply YouTube says it took; null when it took it without showing it. */
    fun written(root: JsonElement): Comment? {
        checkTaken(root)
        return root.findFirst("commentViewModel")
            ?.let { it["commentViewModel"] ?: it }
            ?.let { commentFrom(it, entities(root), null, isReply = false) }
    }

    /** Throws [CommentRefused] unless YouTube accepted the requested action. */
    fun checkTaken(root: JsonElement) {
        val result = root["actionResult"] ?: root["actionResults"][0]
        val status = result["status"].string
        if (status != null && status != "STATUS_SUCCEEDED") {
            throw CommentRefused(
                result["feedback"].text ?: root.findFirst("errorMessage").text,
            )
        }
    }

    private fun entities(root: JsonElement): Map<String, JsonElement> {
        val entities = HashMap<String, JsonElement>()
        root.at("frameworkUpdates", "entityBatchUpdate", "mutations").arr.forEach { m ->
            val key = m["entityKey"].string ?: return@forEach
            m["payload"]?.let { entities[key] = it }
        }
        return entities
    }

    private fun commentFrom(vm: JsonElement?, entities: Map<String, JsonElement>, repliesToken: String?, isReply: Boolean): Comment? {
        val key = vm["commentKey"].string ?: return null
        val entity = entities[key]?.get("commentEntityPayload") ?: return null
        val props = entity["properties"]
        val author = entity["author"]
        val toolbar = entity["toolbar"]
        val toolbarState = vm["toolbarStateKey"].string?.let { entities[it]?.get("engagementToolbarStateEntityPayload") }
        val surface = vm["toolbarSurfaceKey"].string?.let { entities[it]?.get("engagementToolbarSurfaceEntityPayload") }
        val own = Own(surface)
        val liked = toolbarState["likeState"].string == "TOOLBAR_LIKE_STATE_LIKED"
        val actions = LikeActions(surface)
        return Comment(
            id = props["commentId"].string ?: key,
            author = author["displayName"].string ?: "",
            authorAvatar = author["avatarThumbnailUrl"].string,
            authorChannelId = author["channelId"].string,
            text = props.at("content", "content").string ?: "",
            published = props["publishedTime"].string,
            likes = likeCount(toolbar, liked),
            liked = liked,
            likeToken = actions.like,
            unlikeToken = actions.unlike,
            image = commentImage(vm, entities),
            replyCount = toolbar["replyCount"].string?.filter(Char::isDigit)?.toIntOrNull() ?: 0,
            repliesToken = repliesToken,
            pinned = vm["pinnedText"] != null,
            hearted = toolbarState["heartState"].string == "TOOLBAR_HEART_STATE_HEARTED",
            verified = author["isVerified"].bool == true,
            isArtist = author["isArtist"].bool == true,
            isCreator = author["isCreator"].bool == true,
            isReply = isReply || (props["replyLevel"].long ?: 0L) > 0L,
            replyToken = surface?.findFirst("createCommentReplyEndpoint")?.get("createReplyParams").string,
            editToken = own.edit,
            editText = own.typed,
            deleteToken = own.delete.takeIf { own.edit != null },
        )
    }

    /** The picture or GIF attached to a comment; newer answers keep it on the comment's own surface. */
    private fun commentImage(vm: JsonElement?, entities: Map<String, JsonElement>): CommentImage? {
        val surface = vm["commentSurfaceKey"].string?.let { entities[it] }?.get("commentSurfaceEntityPayload")
        val view = surface?.get("imageAttachmentViewModel")
        val attachment = view?.get("commentImageAttachmentViewModel") ?: view
        val image = attachment?.get("image") ?: return null
        val sources = image["sources"].arr.ifEmpty { image["thumbnails"].arr }
        val best = sources.maxByOrNull { (it["width"].int ?: 0) * (it["height"].int ?: 0) } ?: return null
        val url = best["url"].string?.takeIf { it.isNotBlank() } ?: return null
        return CommentImage(
            url = url,
            width = attachment["width"].int ?: best["width"].int ?: 0,
            height = attachment["height"].int ?: best["height"].int ?: 0,
        )
    }

    private fun likeCount(toolbar: JsonElement?, liked: Boolean): String? {
        fun shown(name: String) = toolbar[name].string?.takeIf { it.isNotBlank() && it != "0" }
        return (if (liked) shown("likeCountLiked") else null) ?: shown("likeCountNotliked")
    }

    /** The opaque actions that like and unlike a comment. */
    private class LikeActions(surface: JsonElement?) {
        private val menu = surface
        private fun action(name: String) = menu?.get(name)?.findFirst("performCommentActionEndpoint")?.get("action").string
        val like = action("likeCommand")
        val unlike = action("unlikeCommand")
    }

    /** What the menu on [surface] offers whoever wrote the comment. */
    private class Own(surface: JsonElement?) {
        private val dialog = surface?.findFirst("commentDialogRenderer")

        val edit = (
            dialog?.findFirst("updateCommentEndpoint")?.get("updateCommentParams")
                ?: dialog?.findFirst("updateCommentReplyEndpoint")?.get("updateReplyParams")
            ).string

        val typed = dialog?.get("editableText").text

        // Only the delete menu action is accepted. Like and pin actions can also
        // contain confirmation dialogs, so selecting the first dialog is unsafe.
        private val asking = surface?.findAll("items").orEmpty()
            .flatMap { it.arr }
            .filter { it.findAll("confirmDialogRenderer").size == 1 }

        private val unmarked =
            surface?.findFirst("iconType") == null &&
                surface?.findAll("confirmDialogRenderer")?.size == 1

        private val deleting =
            asking.lastOrNull { item ->
                item.findAll("iconType").any { it.string == "DELETE" }
            } ?: asking.lastOrNull().takeIf { unmarked }

        val delete = deleting
            ?.findFirst("performCommentActionEndpoint")
            ?.get("action")
            .string
    }
}
