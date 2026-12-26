package app.pluto.ui.player

import androidx.compose.runtime.Stable
import app.pluto.core.YouTube
import app.pluto.core.model.ChatMessage
import app.pluto.core.model.ChatPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LiveChatState(
    /** Newest message first. */
    val messages: List<ChatMessage> = emptyList(),
    val loading: Boolean = true,
    val failed: Boolean = false,
    val over: Boolean = false,
)

private const val KEPT_MESSAGES = 250

/**
 * Keeps one stream's live chat while its panel is open.
 *
 * start() is idempotent for an already-followed stream. stop() cancels both
 * an in-flight HTTP request and the wait before the next continuation.
 */
@Stable
class LiveChatModel(
    private val yt: YouTube,
    private val scope: CoroutineScope,
    private val retryMs: Long = 2_000L,
    private val waitForNext: suspend (Long) -> Unit = { delay(it) },
) {
    private val _state = MutableStateFlow(LiveChatState())
    val state: StateFlow<LiveChatState> = _state.asStateFlow()

    private var openedVideoId: String? = null
    private var openedToken: String? = null
    private var nextToken: String? = null
    private var job: Job? = null
    private var generation = 0L

    /**
     * Starts or resumes the chat for this video.
     * A different video/token always discards the previous stream's messages.
     */
    fun start(videoId: String, token: String) {
        if (openedVideoId != videoId || openedToken != token) {
            stop()
            openedVideoId = videoId
            openedToken = token
            nextToken = token
            _state.value = LiveChatState()
        }

        if (job?.isActive == true) return
        if (_state.value.failed || _state.value.over || nextToken == null) return

        followFromNext()
    }

    /**
     * Stops network activity but retains messages and the next continuation.
     * Reopening the same panel resumes from that continuation.
     */
    fun stop() {
        generation++
        job?.cancel()
        job = null
    }

    /** A different watch video owns a completely different chat. */
    fun clear() {
        stop()
        openedVideoId = null
        openedToken = null
        nextToken = null
        _state.value = LiveChatState()
    }

    /**
     * A failed/expired continuation is not retried forever. An explicit user
     * retry restarts from the watch page's original token.
     */
    fun retry() {
        val videoId = openedVideoId ?: return
        val token = openedToken ?: return

        stop()
        nextToken = token
        _state.update {
            it.copy(
                loading = it.messages.isEmpty(),
                failed = false,
                over = false,
            )
        }
        if (videoId.isNotBlank()) followFromNext()
    }

    private fun followFromNext() {
        val videoId = openedVideoId ?: return
        val session = ++generation
        job = scope.launch { followSession(videoId, session) }
    }

    private fun isCurrent(videoId: String, session: Long): Boolean =
        generation == session && openedVideoId == videoId

    private suspend fun followSession(videoId: String, session: Long) {
        var failures = 0

        while (generation == session) {
            val continuation = nextToken ?: return

            val page = try {
                requestPage(continuation)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (!isCurrent(videoId, session)) return
                failures++
                if (failures < MAX_FAILURES) {
                    delay(retryMs * failures)
                    continue
                }
                failExpired()
                return
            }

            if (!isCurrent(videoId, session)) return
            failures = 0
            nextToken = page.continuation
            publish(page)

            if (page.continuation == null) return
            waitForNext(page.waitMs)
        }
    }

    private suspend fun requestPage(continuation: String): ChatPage =
        withContext(Dispatchers.IO) {
            yt.liveChat(continuation)
        }

    private fun failExpired() {
        // The continuation may have expired. Keep the messages and let Retry
        // restart from the watch page's original token.
        nextToken = openedToken
        _state.update {
            it.copy(
                loading = false,
                failed = true,
            )
        }
    }

    private fun publish(page: ChatPage) {
        _state.update { old ->
            old.copy(
                messages = mergeChatMessages(old.messages, page),
                loading = false,
                failed = false,
                over = page.continuation == null,
            )
        }
    }

    private companion object {
        const val MAX_FAILURES = 3
    }
}

/**
 * Applies additions and moderation removals to the accumulated newest-first
 * list. Author removals apply to older messages too.
 */
internal fun mergeChatMessages(
    previous: List<ChatMessage>,
    page: ChatPage,
): List<ChatMessage> =
    (page.messages.asReversed() + previous)
        .distinctBy(ChatMessage::id)
        .filterNot { it.id in page.removedIds }
        .filterNot { it.channelId != null && it.channelId in page.removedAuthors }
        .take(KEPT_MESSAGES)
