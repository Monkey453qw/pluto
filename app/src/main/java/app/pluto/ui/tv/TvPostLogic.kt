package app.pluto.ui.tv

import app.pluto.core.model.Poll
import app.pluto.core.model.PollChoice
import app.pluto.core.model.Post
import app.pluto.core.parse.Items

object TvPostLogic {
    fun postUrl(postId: String): String = "https://www.youtube.com/post/$postId"

    fun canLikePost(post: Post, liked: Boolean): Boolean =
        (if (liked) post.unlikeAction else post.likeAction) != null

    fun canVoteChoice(choice: PollChoice): Boolean =
        (if (choice.selected) choice.deselectToken else choice.selectToken) != null

    fun applyVoteOptimistic(poll: Poll, choiceIndex: Int): Poll =
        Items.applyLocalPollVote(poll, choiceIndex)

    fun votePreconditionMessage(signedIn: Boolean, choice: PollChoice): String? = when {
        !signedIn -> "Sign in to vote in polls."
        !canVoteChoice(choice) -> "Couldn't vote right now."
        else -> null
    }

    fun pollBarFraction(choice: PollChoice): Float =
        choice.voteRatio?.coerceIn(0f, 1f) ?: 0f
}
