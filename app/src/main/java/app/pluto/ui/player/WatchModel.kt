package app.pluto.ui.player

import androidx.compose.runtime.Stable
import app.pluto.AppGraph
import app.pluto.core.CaptionTrack
import app.pluto.core.Cue
import app.pluto.core.Storyboard
import app.pluto.core.extras.ReturnDislike
import app.pluto.core.model.Item
import app.pluto.core.model.Playlist
import app.pluto.core.model.Video
import app.pluto.core.model.WatchPage
import app.pluto.playback.PlayerConnection
import app.pluto.ui.screens.friendlyError
import app.pluto.ui.screens.notePageFailure
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class WatchState(
    val video: Video? = null,
    val page: WatchPage? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val related: List<Item> = emptyList(),
    val relatedContinuation: String? = null,
    val loadingMore: Boolean = false,
    val votes: ReturnDislike.Votes? = null,
)

data class CaptionsState(
    val tracks: List<CaptionTrack> = emptyList(),
    val selected: CaptionTrack? = null,
    val translateTo: String? = null,
    val cues: List<Cue> = emptyList(),

    // Track-list request.
    val tracksLoaded: Boolean = false,
    val tracksLoading: Boolean = false,
    val tracksFailed: Boolean = false,

    // Cues used by the player caption overlay.
    val cuesLoaded: Boolean = false,
    val cuesLoading: Boolean = false,
    val cuesFailed: Boolean = false,

    // Transcript cues are independent of whether captions are displayed.
    val transcriptTrack: CaptionTrack? = null,
    val transcriptCues: List<Cue>? = null,
    val transcriptLoading: Boolean = false,
    val transcriptFailed: Boolean = false,
)

/**
 * Everything the watch page shows about the video that's playing: its page
 * (title, channel, likes, description, chapters, related), comments,
 * captions and Return YouTube Dislike's estimate. It follows the player, so
 * when Autoplay moves on the page moves with it.
 */
@Stable
class WatchModel(private val graph: AppGraph, private val connection: PlayerConnection, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(WatchState())
    val state: StateFlow<WatchState> = _state.asStateFlow()
    val talk = CommentsModel(graph.yt, scope)
    val chat = LiveChatModel(graph.yt, scope)
    private val _captions = MutableStateFlow(CaptionsState())
    val captions: StateFlow<CaptionsState> = _captions.asStateFlow()
    /** Scrub previews for the video on the page; null until loaded, and for live streams. */
    private val _storyboard = MutableStateFlow<Storyboard?>(null)
    val storyboard: StateFlow<Storyboard?> = _storyboard.asStateFlow()

    private var loadJob: Job? = null
    private var captionsJob: Job? = null
    private var cuesJob: Job? = null
    private var cuesJobTrack: CaptionTrack? = null
    private var cuesJobTranslation: String? = null

    /** True while the transcript panel or Chapters & Ask needs transcript data. */
    private var transcriptWanted = false
    private var storyboardJob: Job? = null
    // Tracked so a new video cancels it: a late answer would otherwise land on whatever the page shows by then.
    private var relatedMoreJob: Job? = null
    /** Released when the current video's captions and storyboard should be fetched; see [load]. */
    private var extrasWanted: CompletableDeferred<Unit>? = null
    private var playlistId: String? = null
    private var index: Int? = null
    /** Comments were opened before the page (and its token) loaded; load them once it does. */
    private var commentsRequested = false

    init {
        scope.launch {
            connection.current.filterNotNull().distinctUntilChangedBy { it.id }.collect { video ->
                if (_state.value.video?.id != video.id) load(video)
            }
        }
    }

    /** Shows [state] as if it had loaded, for screenshots. */
    @androidx.annotation.VisibleForTesting
    internal fun preview(state: WatchState, comments: CommentsState = CommentsState(), storyboard: Storyboard? = null) {
        _state.value = state
        talk.clear(comments)
        _storyboard.value = storyboard
    }

    /** Opens [video]'s page; [playlistId] keeps the playlist panel when it was opened from one. */
    fun load(video: Video, playlistId: String? = this.playlistId, index: Int? = null) {
        this.playlistId = playlistId
        this.index = index
        loadJob?.cancel()
        relatedMoreJob?.cancel()
        captionsJob?.cancel()
        cuesJob?.cancel()
        cuesJob = null
        cuesJobTrack = null
        cuesJobTranslation = null
        transcriptWanted = false
        _captions.value = CaptionsState()
        commentsRequested = false
        talk.clear()
        chat.clear()
        _state.value = WatchState(video = video, loading = true)
        loadJob = scope.launch {
            val page = try {
                Result.success(withContext(Dispatchers.IO) { graph.yt.watch(video.id, playlistId, index, video) })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            // Another video's page may have been opened meanwhile; this answer isn't its.
            if (_state.value.video?.id != video.id) return@launch
            page.onSuccess { p ->
                // A playlist that no longer contains this video stops being the context.
                if (p.playlist == null) this@WatchModel.playlistId = null
                _state.update { it.copy(page = p, loading = false, related = p.related, relatedContinuation = p.relatedContinuation, video = mergeVideo(video, p)) }
                connection.seedUpNext(p.related.filterIsInstance<Video>())
                if (commentsRequested) talk.load(p.commentsToken, p.commentSort.orEmpty())
            }.onFailure { e ->
                graph.notePageFailure("Loading a watch page", e)
                _state.update { it.copy(loading = false, error = friendlyError(e)) }
            }
            if (graph.settings.current.returnDislike && !video.isShort) {
                val votes = withContext(Dispatchers.IO) { runCatching { graph.dislikes.votes(video.id) }.getOrNull() }
                if (_state.value.video?.id == video.id) _state.update { it.copy(votes = votes) }
            }
        }
        // Captions and the scrub storyboard come from one more player request. Unless captions
        // are on, it waits until the video has had a few seconds to start, so it doesn't compete
        // with the first bytes of the video itself; a scrub or the settings sheet asks for it at once.
        val wanted = CompletableDeferred<Unit>().also { extrasWanted = it }
        if (graph.settings.current.captions) wanted.complete(Unit)
        else scope.launch { delay(EXTRAS_DELAY_MS); wanted.complete(Unit) }
        loadCaptions(video.id, wanted)
        loadStoryboard(video, wanted)
    }

    /** A scrub began or the settings sheet opened: fetch this video's captions and storyboard now. */
    fun wantExtras() {
        extrasWanted?.complete(Unit)
    }

    /** Fetched with the captions (one player request serves both). */
    private fun loadStoryboard(video: Video, wanted: Deferred<Unit>) {
        storyboardJob?.cancel()
        _storyboard.value = null
        if (video.isLive || video.isShort) return
        storyboardJob = scope.launch {
            wanted.await()
            val board = withContext(Dispatchers.IO) { runCatching { graph.yt.storyboard(video.id) }.getOrNull() }
            if (_state.value.video?.id == video.id) _storyboard.value = board
        }
    }

    fun retry() = _state.value.video?.let { load(it) }

    /** The page's own copy of the video is richer (title, channel avatar); keep what the card already knew where it isn't. */
    private fun mergeVideo(video: Video, page: WatchPage): Video = page.video.copy(
        thumbnail = page.video.thumbnail ?: video.thumbnail,
        durationSec = page.video.durationSec ?: video.durationSec,
        channel = page.video.channel ?: video.channel,
    )

    /**
     * Puts the long-form videos and playlists in the Next section into [items]' order, keeping
     * the rows around them in place, and makes the video order the player's next/autoplay queue.
     */
    fun setRelatedOrder(items: List<Item>) {
        val ordered = items.filter(::reorderableItem).distinctBy { it.id }
        if (ordered.isEmpty()) return
        val pool = ArrayDeque(ordered)
        val updated = _state.value.related.map { item ->
            if (reorderableItem(item)) pool.removeFirstOrNull() ?: item else item
        }
        _state.update { it.copy(related = updated) }
        connection.setUpNext(ordered.filterIsInstance<Video>())
    }

    private fun reorderableItem(item: Item): Boolean =
        (item is Video && !item.isShort && !item.isUpcoming && item.id.isNotBlank()) ||
            (item is Playlist && item.id.isNotBlank())

    fun loadMoreRelated() {
        val s = _state.value
        val token = s.relatedContinuation ?: return
        if (s.loadingMore) return
        val videoId = s.video?.id
        _state.update { it.copy(loadingMore = true) }
        relatedMoreJob = scope.launch {
            val more = runCatching { withContext(Dispatchers.IO) { graph.yt.relatedMore(token) } }.getOrNull()
            _state.update {
                if (it.video?.id != videoId) it
                else if (more == null) it.copy(loadingMore = false)
                else it.copy(related = (it.related + more.items).distinctBy { i -> i.id }, relatedContinuation = more.continuation, loadingMore = false)
            }
        }
    }

    /** Loads the comments the first time they're opened. */
    fun openComments() {
        commentsRequested = true
        val c = talk.state.value
        if (c.page != null || c.loading || c.failed) return
        val page = _state.value.page ?: return
        talk.load(page.commentsToken, page.commentSort.orEmpty())
    }

    // ---- captions --------------------------------------------------------------------------

    private fun loadCaptions(videoId: String, wanted: Deferred<Unit>) {
        captionsJob?.cancel()
        cuesJob?.cancel()
        cuesJob = null
        cuesJobTrack = null
        cuesJobTranslation = null

        _captions.value = CaptionsState(tracksLoading = true)

        captionsJob = scope.launch {
            wanted.await()

            val result = try {
                Result.success(
                    withContext(Dispatchers.IO) {
                        graph.yt.captionTracks(videoId)
                    },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }

            if (_state.value.video?.id != videoId) return@launch

            val tracks = result.getOrDefault(emptyList())

            _captions.value = CaptionsState(
                tracks = tracks,
                tracksLoaded = result.isSuccess,
                tracksFailed = result.isFailure,
            )

            if (result.isFailure) {
                if (transcriptWanted) {
                    _captions.update { it.copy(transcriptFailed = true) }
                }
                return@launch
            }

            if (graph.settings.current.captions) {
                preferredTrack(tracks)?.let { selectCaptions(it) }
            }

            if (transcriptWanted) {
                wantTranscript()
            }
        }
    }

    /** The user's caption language, else the device's, preferring human captions to auto-generated ones. */
    private fun preferredTrack(tracks: List<CaptionTrack>): CaptionTrack? {
        val wanted = (graph.settings.current.captionLanguage ?: Locale.getDefault().language).lowercase()
        val matching = tracks.filter { it.languageCode.lowercase().substringBefore('-') == wanted.substringBefore('-') }
        return matching.firstOrNull { !it.isAuto } ?: matching.firstOrNull() ?: tracks.firstOrNull { !it.isAuto } ?: tracks.firstOrNull()
    }

    fun selectCaptions(track: CaptionTrack?, translateTo: String? = null) {
        if (track == null) {
            _captions.update {
                it.copy(
                    selected = null,
                    translateTo = null,
                    cues = emptyList(),
                    cuesLoaded = false,
                    cuesLoading = false,
                    cuesFailed = false,
                )
            }
            return
        }

        val before = _captions.value

        if (
            before.selected == track &&
            before.translateTo == translateTo &&
            cuesUsable(before)
        ) {
            return
        }

        _captions.update {
            it.copy(
                selected = track,
                translateTo = translateTo,
                cues = emptyList(),
                cuesLoaded = false,
                cuesLoading = true,
                cuesFailed = false,

                transcriptTrack = if (transcriptWanted) track else it.transcriptTrack,
                transcriptCues = if (transcriptWanted) null else it.transcriptCues,
                transcriptLoading = transcriptWanted,
                transcriptFailed = false,
            )
        }

        requestCues(track, translateTo)
    }

    private fun cuesUsable(state: CaptionsState): Boolean =
        state.cuesLoading || (state.cuesLoaded && !state.cuesFailed)

    /**
     * One request serves both the player caption overlay and the transcript
     * whenever they need the same track and translation.
     */
    private fun requestCues(
        track: CaptionTrack,
        translateTo: String?,
    ) {
        val videoId = _state.value.video?.id ?: return

        if (
            cuesJob?.isActive == true &&
            cuesJobTrack == track &&
            cuesJobTranslation == translateTo
        ) {
            return
        }

        cuesJob?.cancel()

        cuesJobTrack = track
        cuesJobTranslation = translateTo

        cuesJob = scope.launch {
            val result = try {
                Result.success(
                    withContext(Dispatchers.IO) {
                        graph.yt.captionCues(track, translateTo)
                    },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }

            if (_state.value.video?.id != videoId) return@launch

            val cues = result.getOrDefault(emptyList())

            _captions.update { current ->
                var next = current

                if (
                    current.selected == track &&
                    current.translateTo == translateTo
                ) {
                    next = next.copy(
                        cues = cues,
                        cuesLoaded = true,
                        cuesLoading = false,
                        cuesFailed = result.isFailure,
                    )
                }

                if (current.transcriptTrack == track) {
                    next = next.copy(
                        transcriptCues = cues,
                        transcriptLoading = false,
                        transcriptFailed = result.isFailure,
                    )
                }

                next
            }
        }
    }

    /**
     * Requests transcript data using the existing caption tracks and cue
     * infrastructure. It never activates the video caption overlay.
     */
    fun wantTranscript(force: Boolean = false) {
        transcriptWanted = true
        wantExtras()

        val current = _captions.value
        if (awaitingTracks(current)) return
        if (current.tracksFailed) {
            _captions.update { it.copy(transcriptFailed = true) }
            return
        }
        if (current.tracks.isEmpty()) {
            markNoTranscript()
            return
        }

        val track = current.selected ?: preferredTrack(current.tracks) ?: return
        val translation = if (current.selected == track) current.translateTo else null
        if (!force && transcriptAlreadyCurrent(current, track)) return
        if (!force && reusePlayerCues(current, track)) return
        if (!force && attachToCueRequest(current, track, translation)) return

        beginTranscriptLoad(current, track, translation)
    }

    private fun awaitingTracks(current: CaptionsState): Boolean =
        current.tracksLoading || (!current.tracksLoaded && !current.tracksFailed)

    private fun markNoTranscript() = _captions.update {
        it.copy(
            transcriptTrack = null,
            transcriptCues = emptyList(),
            transcriptLoading = false,
            transcriptFailed = false,
        )
    }

    private fun transcriptAlreadyCurrent(current: CaptionsState, track: CaptionTrack): Boolean =
        current.transcriptTrack == track &&
            (current.transcriptLoading || current.transcriptCues != null)

    private fun reusePlayerCues(current: CaptionsState, track: CaptionTrack): Boolean {
        if (current.selected != track || !current.cuesLoaded || current.cuesFailed) return false
        _captions.update {
            it.copy(
                transcriptTrack = track,
                transcriptCues = current.cues,
                transcriptLoading = false,
                transcriptFailed = false,
            )
        }
        return true
    }

    private fun attachToCueRequest(
        current: CaptionsState,
        track: CaptionTrack,
        translation: String?,
    ): Boolean {
        if (current.selected != track || !current.cuesLoading) return false
        val running = cuesJob?.isActive == true &&
            cuesJobTrack == track &&
            cuesJobTranslation == translation
        if (!running) return false
        _captions.update {
            it.copy(
                transcriptTrack = track,
                transcriptCues = null,
                transcriptLoading = true,
                transcriptFailed = false,
            )
        }
        return true
    }

    private fun beginTranscriptLoad(
        current: CaptionsState,
        track: CaptionTrack,
        translation: String?,
    ) {
        val sameTrack = current.selected == track
        _captions.update {
            it.copy(
                transcriptTrack = track,
                transcriptCues = null,
                transcriptLoading = true,
                transcriptFailed = false,
                cuesLoading = if (sameTrack) true else it.cuesLoading,
                cuesLoaded = if (sameTrack) false else it.cuesLoaded,
                cuesFailed = if (sameTrack) false else it.cuesFailed,
            )
        }
        requestCues(track, translation)
    }

    /** Retries whichever part of transcript loading failed. */
    fun retryTranscript() {
        val videoId = _state.value.video?.id ?: return
        transcriptWanted = true

        val current = _captions.value

        if (current.tracksFailed) {
            loadCaptions(
                videoId,
                CompletableDeferred<Unit>().also { it.complete(Unit) },
            )
        } else {
            wantTranscript(force = true)
        }
    }

    fun toggleCaptions() {
        val c = _captions.value
        if (c.selected != null) {
            selectCaptions(null)
            graph.settings.update { it.copy(captions = false) }
        } else {
            preferredTrack(c.tracks)?.let { selectCaptions(it) }
            graph.settings.update { it.copy(captions = true) }
        }
    }

    private companion object {
        const val EXTRAS_DELAY_MS = 4_000L
    }
}
