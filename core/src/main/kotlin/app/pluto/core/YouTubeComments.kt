package app.pluto.core

import app.pluto.core.model.Comment
import app.pluto.core.model.Post
import app.pluto.core.parse.CommentPages
import app.pluto.core.parse.CommentRefused
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** The longest comment YouTube takes. */
const val COMMENT_LIMIT = 10_000

/** Writes [text] under the video whose comments gave [token], in public, as the account signed in. */
suspend fun YouTube.writeComment(token: String, text: String): Comment? =
    CommentPages.written(
        raw("comment/create_comment") {
            put("commentText", text)
            put("createCommentParams", token)
        },
    )

/** Answers the comment that gave [token]. */
suspend fun YouTube.writeReply(token: String, text: String): Comment? =
    CommentPages.written(
        raw("comment/create_comment_reply") {
            put("commentText", text)
            put("createReplyParams", token)
        },
    )?.copy(isReply = true)

/** Replaces the text of [comment], which must belong to the signed-in account. */
suspend fun YouTube.editComment(comment: Comment, text: String) {
    val token = comment.editToken ?: throw CommentRefused(null)

    val response = if (comment.isReply) {
        raw("comment/update_comment_reply") {
            put("replyText", text)
            put("updateReplyParams", token)
        }
    } else {
        raw("comment/update_comment") {
            put("commentText", text)
            put("updateCommentParams", token)
        }
    }

    CommentPages.checkTaken(response)
}

/** Deletes [comment], which must belong to the signed-in account. */
suspend fun YouTube.deleteComment(comment: Comment) {
    val token = comment.deleteToken ?: throw CommentRefused(null)

    CommentPages.checkTaken(
        raw("comment/perform_comment_action") {
            putJsonArray("actions") {
                add(token)
            }
        },
    )
}

/** Likes or unlikes [comment] as the signed-in account. */
suspend fun YouTube.likeComment(comment: Comment, liked: Boolean) {
    val token = (if (liked) comment.likeToken else comment.unlikeToken) ?: throw CommentRefused(null)

    CommentPages.checkTaken(
        raw("comment/perform_comment_action") {
            putJsonArray("actions") {
                add(token)
            }
        },
    )
}


/** Likes or unlikes a community [post] as the signed-in account. */
suspend fun YouTube.likePost(post: Post, liked: Boolean) {
    val token = (if (liked) post.likeAction else post.unlikeAction) ?: throw CommentRefused(null)

    CommentPages.checkTaken(
        raw("comment/perform_comment_action") {
            putJsonArray("actions") {
                add(token)
            }
        },
    )
}
