package app.pluto.ui.player

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import app.pluto.core.YouTube
import app.pluto.core.model.AccountInfo
import app.pluto.core.model.Comment
import app.pluto.core.model.CommentsPage
import app.pluto.core.model.SortOption
import app.pluto.core.deleteComment
import app.pluto.core.editComment
import app.pluto.core.likeComment
import app.pluto.core.parse.CommentRefused
import app.pluto.core.writeComment
import app.pluto.core.writeReply
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CommentsState(
    val loading: Boolean = false,
    val page: CommentsPage? = null,
    val comments: List<Comment> = emptyList(),
    val continuation: String? = null,
    val loadingMore: Boolean = false,
    /** The next page failed: the list then ends in Try again rather than asking over and over. */
    val moreFailed: Boolean = false,
    val sort: List<SortOption> = emptyList(),
    val error: String? = null,
    /** The last load failed (rather than the comments being off): [error] then offers Try again. */
    val failed: Boolean = false,
    /** The comment whose replies are open under it, and those replies. */
    val thread: Comment? = null,
    val replies: List<Comment> = emptyList(),
    val repliesContinuation: String? = null,
    val loadingReplies: Boolean = false,
    val repliesFailed: Boolean = false,
    /** The comment being answered; null while what's written is a comment of its own. */
    val answering: Comment? = null,
    /** The account's own comment currently being edited. */
    val editing: Comment? = null,
    /** Comments marked disliked on this device; YouTube has no comment dislike to send. */
    val disliked: Set<String> = emptySet(),
    val sending: Boolean = false,
)

/**
 * The comments under one video or Short: their order, their pages, and one open thread of replies.
 * [source] loads the first page of comments that carry no token of their own, as a post's don't.
 */
@Stable
class CommentsModel(
    private val yt: YouTube,
    private val scope: CoroutineScope,
    private val source: (suspend () -> CommentsPage?)? = null,
) {
    private val _state = MutableStateFlow(CommentsState())
    val state: StateFlow<CommentsState> = _state.asStateFlow()

    // Tracked so a new video, order or thread cancels them: a late answer would land on whatever is shown by then.
    private var job: Job? = null
    private var moreJob: Job? = null
    private var repliesJob: Job? = null
    private var firstToken: String? = null
    /** Bumped whenever the open reply thread changes, so a late reply page is not shown in a newer thread. */
    private var repliesGeneration = 0
    private val likePending = HashSet<String>()

    /** What's being written. Kept while the panel is closed, gone with the video. */
    var draft by mutableStateOf(TextFieldValue())

    /** The draft and reply target to restore when an edit is cancelled. */
    private var aside: Pair<TextFieldValue, Comment?>? = null

    fun clear(to: CommentsState = CommentsState()) {
        job?.cancel()
        moreJob?.cancel()
        repliesJob?.cancel()
        repliesGeneration++
        firstToken = null
        draft = TextFieldValue()
        aside = null
        _state.value = to
    }

    /** Loads the comments behind [token]; [sort] is the orders to offer if the page doesn't say. */
    fun load(token: String?, sort: List<SortOption> = emptyList()) {
        firstToken = token
        fetch(token ?: return _state.update { CommentsState(error = "Comments are turned off") }, sort)
    }

    /** [previousSort] is the orders as they were before a change of order, put back if it fails. */
    private fun fetch(token: String, sort: List<SortOption>, previousSort: List<SortOption>? = null) {
        job?.cancel()
        // A page of the old order mustn't be appended to the new list.
        moreJob?.cancel()
        closeReplies()
        _state.update { it.copy(loading = true, loadingMore = false, moreFailed = false, error = null, failed = false, comments = if (it.sort.isEmpty()) emptyList() else it.comments) }
        job = scope.launch {
            val p = ask(token)
            if (p == null) {
                _state.update { it.copy(loading = false, failed = true, error = "Couldn't load comments", sort = previousSort ?: it.sort) }
            } else {
                _state.update {
                    CommentsState(page = p, comments = p.comments, continuation = p.continuation,
                        sort = p.sort.ifEmpty { it.sort }.ifEmpty { sort },
                        error = p.disabledReason,
                        answering = it.answering,
                        editing = it.editing,
                        sending = it.sending)
                }
            }
        }
    }

    private suspend fun ask(token: String): CommentsPage? = withContext(Dispatchers.IO) { runCatching { yt.comments(token) }.getOrNull() }

    fun loadMore() {
        val token = _state.value.continuation ?: return
        if (_state.value.loadingMore) return
        _state.update { it.copy(loadingMore = true, moreFailed = false) }
        moreJob = scope.launch {
            val more = ask(token)
            _state.update {
                if (it.continuation != token) it
                else if (more == null) it.copy(loadingMore = false, moreFailed = true)
                else it.copy(comments = (it.comments + more.comments).distinctBy { c -> c.id }, continuation = more.continuation, loadingMore = false)
            }
        }
    }

    fun sort(option: SortOption) {
        val before = _state.value.sort
        _state.update { it.copy(sort = it.sort.map { s -> s.copy(selected = s.token == option.token) }) }
        fetch(option.token, before, previousSort = before)
    }

    /** Tries the last load again, in the order that's selected. */
    fun retry() {
        val from = source
        if (firstToken == null && from != null) return reload(from)
        val s = _state.value.sort
        load(s.firstOrNull { it.selected }?.token ?: firstToken, s)
    }

    /** Loads the first page of a page whose comments have no token, such as a post's. */
    fun reload() {
        val from = source ?: return retry()
        reload(from)
    }

    private fun reload(from: suspend () -> CommentsPage?) {
        job?.cancel()
        moreJob?.cancel()
        closeReplies()
        _state.update { it.copy(loading = true, failed = false, moreFailed = false, error = null) }
        job = scope.launch {
            val p = runCatching { withContext(Dispatchers.IO) { from() } }.getOrNull()
            _state.update {
                if (p == null) it.copy(loading = false, failed = true, error = "Couldn't load comments")
                else CommentsState(
                    page = p, comments = p.comments, continuation = p.continuation, sort = p.sort,
                    error = p.disabledReason, answering = it.answering, editing = it.editing, sending = it.sending,
                )
            }
        }
    }

    /** Likes or unlikes [comment] at once; puts it back if YouTube refuses. */
    fun toggleLike(comment: Comment) {
        val target = !comment.liked
        if ((if (target) comment.likeToken else comment.unlikeToken) == null) return
        if (!likePending.add(comment.id)) return
        updateComment(comment.id) { it.copy(liked = target, likes = stepLikes(it.likes, target)) }
        if (target) _state.update { s -> s.copy(disliked = s.disliked - comment.id) }
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { yt.likeComment(comment, target) }.isSuccess }
            likePending.remove(comment.id)
            if (!ok) updateComment(comment.id) { it.copy(liked = comment.liked, likes = comment.likes) }
        }
    }

    /**
     * Marks [comment] disliked on this device, or clears it. YouTube has no comment dislike for
     * the app to send, so the mark stays here; liking the comment takes the mark back.
     */
    fun toggleDislike(comment: Comment) {
        val on = comment.id !in _state.value.disliked
        _state.update { s -> s.copy(disliked = if (on) s.disliked + comment.id else s.disliked - comment.id) }
        if (on && comment.liked) toggleLike(comment)
    }

    private fun updateComment(id: String, change: (Comment) -> Comment) {
        _state.update { s ->
            val comments = s.comments.map { if (it.id == id) change(it) else it }
            val replies = s.replies.map { if (it.id == id) change(it) else it }
            val thread = s.thread?.let { if (it.id == id) change(it) else it }
            if (comments == s.comments && replies == s.replies && thread == s.thread) s
            else s.copy(comments = comments, replies = replies, thread = thread)
        }
    }

    fun openReplies(comment: Comment) {
        val token = comment.repliesToken ?: return
        repliesJob?.cancel()
        val generation = ++repliesGeneration
        _state.update { it.copy(thread = comment, replies = emptyList(), repliesContinuation = null, loadingReplies = true, repliesFailed = false) }
        repliesJob = scope.launch { addReplies(comment.id, token, generation) }
    }

    fun loadMoreReplies() {
        val c = _state.value
        val token = c.repliesContinuation ?: return
        val thread = c.thread ?: return
        if (c.loadingReplies) return
        val generation = repliesGeneration
        _state.update { it.copy(loadingReplies = true, repliesFailed = false) }
        repliesJob = scope.launch { addReplies(thread.id, token, generation) }
    }

    private suspend fun addReplies(threadId: String, token: String, generation: Int) {
        val page = ask(token)
        // Another thread may have been opened meanwhile; these aren't its replies.
        _state.update {
            when {
                generation != repliesGeneration || it.thread?.id != threadId -> it
                page == null -> it.copy(loadingReplies = false, repliesFailed = true)
                else -> it.copy(replies = (it.replies + page.comments).distinctBy { c -> c.id }, repliesContinuation = page.continuation, loadingReplies = false)
            }
        }
    }

    fun closeReplies() {
        repliesJob?.cancel()
        repliesGeneration++
        _state.update { it.copy(thread = null, replies = emptyList(), repliesContinuation = null, loadingReplies = false, repliesFailed = false) }
    }

    // ---- writing ---------------------------------------------------------------------------

    /** Turns what's written into an answer to [comment], or with null back into a comment. */
    fun answer(comment: Comment?) {
        if (_state.value.editing != null) edit(null)

        val before = _state.value.answering?.let(::mention).orEmpty()
        val mention = comment?.let(::mention).orEmpty()
        val text = mention + draft.text.removePrefix(before)

        draft = TextFieldValue(text, TextRange(text.length))
        _state.update { it.copy(answering = comment) }
    }

    /** Loads [comment]'s original text into the existing writer. */
    fun edit(comment: Comment?) {
        val now = _state.value

        if (comment != null && now.editing == null) {
            aside = draft to now.answering
        }

        val back = aside.takeIf { comment == null }
        if (comment == null) aside = null

        val text = comment?.let { it.editText ?: it.text }

        draft = if (text != null) {
            TextFieldValue(text, TextRange(text.length))
        } else {
            back?.first ?: TextFieldValue()
        }

        _state.update {
            it.copy(
                editing = comment,
                answering = back?.second,
            )
        }
    }

    /** Returns to the normal comment/reply writer. */
    fun stop() {
        if (_state.value.editing != null) edit(null)
        else answer(null)
    }

    /** Updates the existing comment and replaces its displayed text only after success. */
    private fun change(
        comment: Comment,
        text: String,
        onDone: (String?) -> Unit,
    ) = ask(
        onDone,
        "Couldn't change your comment",
        { yt.editComment(comment, text) },
    ) {
        _state.update { state ->
            fun Comment.changed() =
                if (id == comment.id) {
                    copy(
                        text = text,
                        editText = editText?.let { text },
                    )
                } else {
                    this
                }

            state.copy(
                comments = state.comments.map { it.changed() },
                replies = state.replies.map { it.changed() },
                thread = state.thread?.changed(),
            )
        }

        edit(null)
    }

    /** Deletes the account's own comment after YouTube confirms the operation. */
    fun delete(comment: Comment, onDone: (String?) -> Unit) =
        ask(
            onDone,
            "Couldn't delete your comment",
            { yt.deleteComment(comment) },
        ) {
            if (_state.value.editing?.id == comment.id) edit(null)
            if (_state.value.answering?.id == comment.id) answer(null)
            if (_state.value.thread?.id == comment.id) closeReplies()

            _state.update { state ->
                val parent = state.thread?.id.takeIf {
                    state.replies.any { reply -> reply.id == comment.id }
                }

                state.copy(
                    comments = state.comments.mapNotNull {
                        when {
                            it.id == comment.id -> null
                            it.id == parent -> it.copy(
                                replyCount = (it.replyCount - 1).coerceAtLeast(0),
                            )
                            else -> it
                        }
                    },
                    replies = state.replies.filter { it.id != comment.id },
                )
            }
        }

    /**
     * Runs a mutation through the same sending state as posting.
     * The operation is completed even if the comments panel closes after
     * the request has been submitted.
     */
    private fun ask(
        onDone: (String?) -> Unit,
        failure: String,
        what: suspend () -> Unit,
        then: () -> Unit,
    ) {
        if (_state.value.sending) {
            onDone("Still sending the last one")
            return
        }

        val page = firstToken
        _state.update { it.copy(sending = true) }

        scope.launch {
            val result = withContext(Dispatchers.IO + NonCancellable) {
                runCatching { what() }
            }

            if (firstToken != page) return@launch

            if (result.isSuccess) then()

            _state.update { it.copy(sending = false) }

            onDone(
                result.exceptionOrNull()?.let {
                    (it as? CommentRefused)?.message ?: failure
                },
            )
        }
    }

    /** An answer to a reply sits in the same thread, so it names who it's for. */
    private fun mention(comment: Comment) = if (comment.isReply) "@${comment.author.removePrefix("@")} " else ""

    /** Sends what's written as [me]. [onDone] hears null once it's up, or why it isn't; the words are kept then. */
    fun send(me: AccountInfo?, onDone: (String?) -> Unit) {
        val now = _state.value
        val text = draft.text.trim()
        if (now.editing != null) {
            if (text.isNotEmpty()) change(now.editing, text, onDone)
            return
        }
        val to = now.answering
        val token = (if (to != null) to.replyToken else now.page?.writeToken) ?: return
        if (text.isEmpty() || now.sending) return
        val page = firstToken
        _state.update { it.copy(sending = true) }
        scope.launch {
            // Once asked for it's seen through: closing the comments doesn't leave it half sent.
            val sent = withContext(Dispatchers.IO + NonCancellable) {
                runCatching { if (to != null) yt.writeReply(token, text) else yt.writeComment(token, text) }
            }
            if (firstToken != page) return@launch
            sent.onSuccess { put(it ?: written(text, me, to != null), to); draft = TextFieldValue() }
            _state.update { it.copy(sending = false, answering = if (sent.isSuccess) null else it.answering) }
            onDone(sent.exceptionOrNull()?.let { (it as? CommentRefused)?.message ?: "Couldn't post your comment" })
        }
    }

    /** Shows [mine] where it was written: first of the comments, or last in the thread it answers. */
    private fun put(mine: Comment, to: Comment?) = _state.update { s ->
        if (to == null) return@update s.copy(comments = listOf(mine) + s.comments, error = null)
        val open = s.thread
        val inOpen = open != null && (open.id == to.id || s.replies.any { it.id == to.id })
        val parent = if (inOpen) open else to
        val counted = s.comments.map { if (it.id == parent.id) it.copy(replyCount = it.replyCount + 1) else it }
        if (inOpen) s.copy(comments = counted, replies = s.replies + mine)
        else s.copy(comments = counted, thread = parent, replies = listOf(mine), repliesContinuation = parent.repliesToken, loadingReplies = false, repliesFailed = false)
    }

    private fun written(text: String, me: AccountInfo?, reply: Boolean) =
        Comment("mine${System.nanoTime()}", me?.handle ?: me?.name.orEmpty(), me?.avatar, text = text, published = "Just now", isReply = reply)
}

/** Adds or removes one like from YouTube's short count text ("1.2K", "3M"). */
internal fun stepLikes(text: String?, liked: Boolean): String? {
    val trimmed = text?.trim().orEmpty()
    if (trimmed.isEmpty()) return if (liked) "1" else null
    val unit = trimmed.lastOrNull()?.uppercaseChar()
    val scale = when (unit) {
        'K' -> 1_000L
        'M' -> 1_000_000L
        'B' -> 1_000_000_000L
        else -> 1L
    }
    val number = if (scale == 1L) trimmed.filter(Char::isDigit).toLongOrNull() else trimmed.dropLast(1).replace(",", ".").toDoubleOrNull()?.times(scale)?.toLong()
    val count = ((number ?: 0L) + if (liked) 1 else -1).coerceAtLeast(0L)
    return when {
        count == 0L -> null
        count < 1_000L -> count.toString()
        count < 1_000_000L -> formatShort(count, 1_000L, "K")
        count < 1_000_000_000L -> formatShort(count, 1_000_000L, "M")
        else -> formatShort(count, 1_000_000_000L, "B")
    }
}

private fun formatShort(count: Long, scale: Long, suffix: String): String {
    val tenths = (count * 10 + scale / 2) / scale
    val whole = tenths / 10
    val part = tenths % 10
    return if (part == 0L) "$whole$suffix" else "$whole.$part$suffix"
}
