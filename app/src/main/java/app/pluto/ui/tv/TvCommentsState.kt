package app.pluto.ui.tv

import app.pluto.core.model.ChatMessage
import app.pluto.core.model.Comment
import app.pluto.ui.player.LiveChatState
import app.pluto.ui.player.stepLikes

enum class TvCommentRowAction {
    TOGGLE_REPLIES,
    TOGGLE_LIKE,
    NONE,
}

object TvCommentsLogic {
    fun canToggleLike(comment: Comment): Boolean =
        (if (comment.liked) comment.unlikeToken else comment.likeToken) != null

    fun canExpandReplies(comment: Comment): Boolean =
        comment.repliesToken != null && comment.replyCount > 0

    fun optimisticLike(comment: Comment): Comment {
        val target = !comment.liked
        return comment.copy(
            liked = target,
            likes = stepLikes(comment.likes, target),
        )
    }

    fun resolveOkAction(comment: Comment): TvCommentRowAction = when {
        canExpandReplies(comment) -> TvCommentRowAction.TOGGLE_REPLIES
        canToggleLike(comment) -> TvCommentRowAction.TOGGLE_LIKE
        else -> TvCommentRowAction.NONE
    }

    fun badgeLabel(comment: Comment): String? = when {
        comment.pinned -> "Pinned"
        comment.isCreator -> "Creator"
        comment.isArtist -> "Artist"
        else -> null
    }
}

object TvLiveChatLogic {
    fun displayMessages(newestFirst: List<ChatMessage>): List<ChatMessage> =
        newestFirst.asReversed()

    fun shouldPoll(
        panelOpen: Boolean,
        isLive: Boolean,
        chatToken: String?,
        ended: Boolean = false,
    ): Boolean = panelOpen && isLive && !ended && !chatToken.isNullOrBlank()

    fun roleLabel(message: ChatMessage): String? = when {
        message.isOwner -> "Owner"
        message.isModerator -> "Moderator"
        message.isMember -> "Member"
        else -> null
    }

    fun statusState(
        isLive: Boolean,
        chatToken: String?,
        state: LiveChatState,
        onRetry: () -> Unit,
        ended: Boolean = false,
    ): TvContentState? = when {
        ended || !isLive || chatToken.isNullOrBlank() -> TvContentState.Empty("Chat is off")
        state.messages.isNotEmpty() -> null
        state.loading -> TvContentState.Loading
        state.failed -> TvContentState.Error("Couldn't load the live chat.", onRetry = onRetry)
        state.over -> TvContentState.Empty("This live chat has ended.")
        else -> TvContentState.Empty("Waiting for messages…")
    }

    fun shouldAutoScrollBottom(
        atBottom: Boolean,
        previousLastId: String?,
        nextLastId: String?,
    ): Boolean {
        if (nextLastId == null) return false
        if (previousLastId == null) return true
        return atBottom && previousLastId != nextLastId
    }
}
