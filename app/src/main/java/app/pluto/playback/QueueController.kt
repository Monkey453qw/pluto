package app.pluto.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import app.pluto.AppGraph
import app.pluto.core.model.Video
import app.pluto.util.AppJson
import app.pluto.util.AtomicJson
import app.pluto.util.CrashLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File

/** Where the queue came from, and how to continue it once it runs out. */
@Serializable
data class QueueContext(
    val title: String? = null,
    /** The playlist or mix being played, if any. */
    val playlistId: String? = null,
    /** The next page of that playlist, so a long one keeps going past what was loaded. */
    val continuation: String? = null,
    /** A mix (RD…) continues from YouTube's own panel rather than a page token. */
    val isMix: Boolean = false,
)

@Serializable
private data class SavedQueue(
    val videos: List<Video>,
    val index: Int,
    val positionMs: Long,
    val context: QueueContext,
    val audioOnly: Boolean = false,
)

/**
 * Queue semantics on top of ExoPlayer's playlist, owned by the playback
 * service so they keep working with the UI gone:
 *
 * - tapping a video plays it at once; Autoplay lines up what YouTube
 *   recommends next once it's near the end, as the YouTube app does;
 * - a playlist plays in order and pages itself in as it goes; a mix extends
 *   from YouTube's own panel;
 * - quality changes and audio-only mode rebuild the items in place, keeping
 *   the position;
 * - the queue survives process death and is restored paused.
 *
 * Main thread only, like the player it drives.
 */
@OptIn(UnstableApi::class)
class QueueController(
    private val player: ExoPlayer,
    private val graph: AppGraph,
    private val scope: CoroutineScope,
    private val ready: ReadyVideos,
) {
    private val _context = MutableStateFlow(QueueContext())
    val context: StateFlow<QueueContext> = _context.asStateFlow()

    /** Sound only: no picture is fetched at all, which is what saves data and battery. */
    private val _audioOnly = MutableStateFlow(false)
    val audioOnly: StateFlow<Boolean> = _audioOnly.asStateFlow()

    /** A height picked from the quality menu; remembered across videos and app restarts. */
    private val _heightOverride = MutableStateFlow<Int?>(graph.settings.current.lastQualityHeight)
    val heightOverride: StateFlow<Int?> = _heightOverride.asStateFlow()
    private val qualitySwitch = QualitySwitcher(graph, player, scope, ready) { old -> _heightOverride.value = old }

    private var extending: Job? = null
    /**
     * The last video an extension was asked for, and when. [onNearEnd] runs four times a second
     * near the end, and a fetch that keeps failing would otherwise be asked for again every time.
     */
    private var extendTried: Pair<String, Long>? = null
    /** The speed play() last set; the player's differing from it means the user chose another. */
    private var appliedSpeed: Float? = null
    /** The watch page's Next order, consumed one video at a time as playback advances. */
    private var upNext: List<Video> = emptyList()
    private var saveJob: Job? = null
    /** The active profile's saved queue: each profile comes back to what it was playing. */
    @Volatile
    private var file = queueFile()

    private fun queueFile() = File(graph.profiles.dir(graph.account.active.value.id), "queue.json")

    private val fileLock = Any()

    /** Set while a switch has let go of one profile and the next isn't in place: nothing is saved to either. */
    private var held = false

    fun height(): Int? = if (_audioOnly.value) null else _heightOverride.value ?: graph.settings.videoHeight(graph.network.metered.value)

    /** Videos whose HLS ladder was refused or missing this session: Auto plays them at a fixed height. */
    private val noLadder = HashSet<String>()

    /**
     * YouTube's HLS ladder, capped at the chosen height: Auto and every fixed height up to 1080p
     * play on it, so a quality change is only a cap change and never reloads the stream. Heights
     * above the ladder (1440p, 4K) use the fixed progressive streams.
     */
    fun adaptive(video: Video): Boolean =
        !_audioOnly.value && video.id !in noLadder && (_heightOverride.value ?: 0) <= LADDER_MAX_HEIGHT

    fun item(video: Video): MediaItem = MediaItems.build(video, height(), adaptive(video))

    init {
        // Auto's ceiling follows the network as it changes, without rebuilding anything:
        // the data saver holds the ladder at 480p, and lifting it lets it climb again.
        scope.launch {
            combine(graph.network.metered, graph.settings.state, _heightOverride) { metered, _, override -> override ?: graph.settings.videoHeight(metered) }
                .distinctUntilChanged()
                .collect { capAdaptive(it) }
        }
    }

    /** Puts back the ceiling the settings and the picked quality give. */
    fun restoreCeiling() = capAdaptive()

    private fun capAdaptive(height: Int = _heightOverride.value ?: graph.settings.videoHeight(graph.network.metered.value)) {
        // Both sides at the long edge of [height]p, so a portrait video's ladder is capped the same.
        val long = (height * 16 + 8) / 9
        val pinned = _heightOverride.value
        val params = player.trackSelectionParameters.buildUpon().setMaxVideoSize(long, long)
        // A picked quality stays on that rung: the floor equals the ceiling, so the ladder cannot drop
        // below it when the line slows. Auto has no floor and keeps adapting.
        if (pinned != null) params.setMinVideoSize(pinned, pinned) else params.setMinVideoSize(0, 0)
        player.trackSelectionParameters = params.build()
    }

    private fun startPosition(video: Video): Long = when {
        video.isLive -> C.TIME_UNSET
        graph.settings.current.resumePlayback -> graph.library.position(video.id) ?: 0L
        else -> 0L
    }

    // ---- starting playback --------------------------------------------------------------

    /** Plays [videos] from [startIndex]; the context says how to continue past the end. */
    fun play(videos: List<Video>, startIndex: Int = 0, context: QueueContext = QueueContext(), positionMs: Long? = null, shuffle: Boolean = false) {
        if (videos.isEmpty()) return
        qualitySwitch.cancel()
        val rememberedHeight = graph.settings.current.lastQualityHeight
        if (_heightOverride.value != rememberedHeight) _heightOverride.value = rememberedHeight
        // Counts only: never which video.
        graph.telemetry.track("video_play", mapOf("short" to videos[startIndex.coerceIn(videos.indices)].isShort, "queue" to (videos.size > 1), "shuffle" to shuffle))
        extending?.cancel()
        extendTried = null
        upNext = emptyList()
        _context.value = context
        player.shuffleModeEnabled = shuffle
        val start = if (shuffle && startIndex == 0) videos.indices.random() else startIndex.coerceIn(videos.indices)
        val from = positionMs ?: startPosition(videos[start])
        val loaded = if (videos.size == 1) ready.take(item(videos[0]), from) else null
        if (loaded != null) player.setMediaSource(loaded, from) else player.setMediaItems(videos.map(::item), start, from)
        // The default speed until the user picks one; after that, their pick carries over to
        // every tapped video this session, as it does through Autoplay.
        val speed = player.playbackParameters.speed
        if (appliedSpeed == null || speed == appliedSpeed) {
            val settings = graph.settings.current
            val default = settings.lastSpeed ?: settings.defaultSpeed
            appliedSpeed = default
            player.setPlaybackSpeed(default)
        }
        player.prepare()
        player.play()
    }

    /** Loads [video] ahead of a tap, if it's one Auto would play: its opening, or, not [full], just its tracks. */
    fun ready(video: Video, full: Boolean): Boolean {
        if (video.isLive || !adaptive(video)) return false
        ready.ready(item(video), startPosition(video), full)
        return true
    }

    /** Plays one video, keeping the playlist it's part of when there is one. */
    fun playVideo(video: Video, context: QueueContext = QueueContext(), positionMs: Long? = null) {
        if (player.currentMediaItem?.mediaId == video.id) {
            positionMs?.let { player.seekTo(it) }
            player.play()
            return
        }
        play(listOf(video), 0, context, positionMs)
        if (context.playlistId != null) maybeExtend(force = true)
    }

    fun playNext(videos: List<Video>) {
        if (videos.isEmpty()) return
        if (player.mediaItemCount == 0) return play(videos)
        player.addMediaItems(player.currentMediaItemIndex + 1, videos.map(::item))
    }

    fun addToQueue(videos: List<Video>) {
        if (videos.isEmpty()) return
        if (player.mediaItemCount == 0) return play(videos)
        player.addMediaItems(videos.map(::item))
    }

    /** Replaces the Next order used by Autoplay and the Next button. */
    fun setUpNext(videos: List<Video>) {
        upNext = videos.filter(::eligible).distinctBy { it.id }
    }

    /** Takes the watch page's initial Next order only when playback has no order waiting yet. */
    fun seedUpNext(videos: List<Video>) {
        if (upNext.isEmpty()) setUpNext(videos)
    }

    /** Skips ahead, first lining up the watch page's next ordered video when the queue has none. */
    fun next() {
        if (!player.hasNextMediaItem()) appendNextUpNext()
        if (player.hasNextMediaItem()) player.seekToNextMediaItem()
    }

    private fun eligible(video: Video) = !video.isShort && !video.isUpcoming && video.id.isNotBlank()

    /** The first ordered video not already around the current one in the player's timeline. */
    private fun takeUpNext(): Video? {
        if (upNext.isEmpty()) return null
        val queued = HashSet<String>()
        queued += player.currentMediaItem?.mediaId.orEmpty()
        for (i in 0 until player.mediaItemCount) queued += player.getMediaItemAt(i).mediaId
        val index = upNext.indexOfFirst { it.id !in queued }
        if (index < 0) {
            upNext = emptyList()
            return null
        }
        val next = upNext[index]
        upNext = upNext.filterIndexed { i, _ -> i != index }
        return next
    }

    private fun appendNextUpNext(): Boolean {
        val next = takeUpNext() ?: return false
        player.addMediaItems(listOf(item(next)))
        return true
    }

    // ---- continuing ----------------------------------------------------------------------

    fun onTransition() = maybeExtend()

    /** Called as playback nears the end of the last item, so Autoplay is ready before it's needed. */
    fun onNearEnd() = maybeExtend()

    private fun maybeExtend(force: Boolean = false) {
        if (player.mediaItemCount == 0) return
        val remaining = player.mediaItemCount - player.currentMediaItemIndex - 1
        if (!force && remaining > EXTEND_WHEN_REMAINING) return
        if (extending?.isActive == true) return
        val ctx = _context.value
        val last = MediaItems.video(player.getMediaItemAt(player.mediaItemCount - 1)) ?: return
        val now = android.os.SystemClock.elapsedRealtime()
        extendTried?.let { (id, at) -> if (!force && id == last.id && now - at < EXTEND_RETRY_MS) return }
        extendTried = last.id to now
        extending = scope.launch {
            when {
                ctx.continuation != null -> {
                    val page = runCatching { withContext(Dispatchers.IO) { graph.yt.more(ctx.continuation) } }.getOrNull() ?: return@launch
                    append(page.items.filterIsInstance<Video>())
                    _context.value = ctx.copy(continuation = page.continuation)
                }
                ctx.playlistId != null -> {
                    val page = runCatching { withContext(Dispatchers.IO) { graph.yt.watch(last.id, ctx.playlistId) } }.getOrNull() ?: return@launch
                    val panel = page.playlist ?: return@launch
                    val after = panel.videos.drop(panel.currentIndex + 1)
                    append(after)
                    _context.value = ctx.copy(title = ctx.title ?: panel.title, isMix = panel.isMix)
                }
                // Autoplay follows the watch page's Next order first, then falls back to YouTube's recommendations
                // once that order is exhausted.
                remaining == 0 && graph.settings.current.autoplay -> {
                    takeUpNext()?.let { next -> append(listOf(next)); return@launch }
                    val page = runCatching { withContext(Dispatchers.IO) { graph.yt.watch(last.id) } }.getOrNull() ?: return@launch
                    val recent = graph.library.watchedIds()
                    val queued = (0 until player.mediaItemCount).mapTo(HashSet()) { player.getMediaItemAt(it).mediaId }
                    val next = page.related.filterIsInstance<Video>().firstOrNull { !it.isShort && !it.isUpcoming && it.id !in recent && it.id !in queued }
                        ?: page.related.filterIsInstance<Video>().firstOrNull { it.id !in queued && !it.isUpcoming }
                    next?.let { append(listOf(it)) }
                }
            }
        }
    }

    /** Appends what isn't queued already. */
    private fun append(videos: List<Video>) {
        val present = HashSet<String>()
        for (i in 0 until player.mediaItemCount) present += player.getMediaItemAt(i).mediaId
        val fresh = videos.filterNot { it.id in present }.distinctBy { it.id }
        if (fresh.isNotEmpty()) player.addMediaItems(fresh.map(::item))
    }

    // ---- quality & audio-only --------------------------------------------------------------

    fun setAudioOnly(enabled: Boolean) {
        if (_audioOnly.value == enabled) return
        qualitySwitch.cancel()
        _audioOnly.value = enabled
        rebuild()
    }

    /** Picks a height and remembers it; null goes back to the network setting (Auto). */
    fun setHeight(height: Int?) {
        val previous = _heightOverride.value
        rememberLastQuality(height)
        if (previous == height) return
        _heightOverride.value = height
        if (_audioOnly.value) return cancelAndRebuild()
        val current = player.currentMediaItem
        val video = MediaItems.video(current)
        val target = video?.let(::item)
        if (isSameTrack(current, target)) return qualitySwitch.cancel()
        if (MediaItems.kind(current) == MediaItems.KIND_ABR && MediaItems.kind(target) == MediaItems.KIND_ABR) {
            // Both on the ladder: the new height is only a ceiling, the stream keeps playing.
            qualitySwitch.cancel()
            capAdaptive(height ?: graph.settings.videoHeight(graph.network.metered.value))
            return
        }
        if (canSwitchInPlace(current, video)) qualitySwitch.start(current!!, previous, height, target!!) else cancelAndRebuild()
    }

    /** Keeps the last picked quality as a global preference, shared by every video and network. */
    private fun rememberLastQuality(height: Int?) {
        graph.settings.update { if (it.lastQualityHeight == height) it else it.copy(lastQualityHeight = height) }
    }

    private fun cancelAndRebuild() {
        qualitySwitch.cancel()
        rebuild()
    }

    private fun isSameTrack(current: MediaItem?, target: MediaItem?): Boolean =
        current != null && target != null &&
            (MediaItems.kind(current) == MediaItems.KIND_ABR && MediaItems.kind(target) == MediaItems.KIND_ABR ||
                target.localConfiguration?.uri == current.localConfiguration?.uri)

    /** True when the playing on-demand video can move to the new quality in place. */
    private fun canSwitchInPlace(current: MediaItem?, video: Video?): Boolean {
        if (current == null || video == null || video.isLive) return false
        if (MediaItems.kind(current) == MediaItems.KIND_HLS) return false
        return player.playbackState != Player.STATE_IDLE
    }

    /** Rebuilds every queued item for the new mode, keeping the position of the current one. */
    private fun rebuild() {
        qualitySwitch.cancel()
        if (player.mediaItemCount == 0) return
        val index = player.currentMediaItemIndex
        val position = player.currentPosition
        val wasPlaying = player.playWhenReady
        val videos = (0 until player.mediaItemCount).mapNotNull { MediaItems.video(player.getMediaItemAt(it)) }
        if (videos.size != player.mediaItemCount) return
        val current = player.currentMediaItem
        if (index + 1 < videos.size) player.replaceMediaItems(index + 1, videos.size, videos.drop(index + 1).map(::item))
        // A live stream keeps its manifest; only on-demand video switches streams.
        if (MediaItems.kind(current) != MediaItems.KIND_HLS) {
            player.replaceMediaItem(index, item(videos[index]))
            player.seekTo(index, position)
        }
        player.playWhenReady = wasPlaying
        player.prepare()
    }

    /** Auto's HLS ladder wasn't offered or was refused: this video plays at a fixed height from where it was. */
    fun switchToProgressive(index: Int) {
        if (index !in 0 until player.mediaItemCount) return
        val item = player.getMediaItemAt(index)
        if (MediaItems.kind(item) != MediaItems.KIND_ABR) return
        noLadder += item.mediaId
        graph.yt.forgetAdaptiveManifest(item.mediaId)
        val position = if (index == player.currentMediaItemIndex) player.currentPosition else 0L
        player.replaceMediaItem(index, MediaItems.asProgressive(item))
        player.seekTo(index, position)
        player.prepare()
        player.play()
    }

    /** A progressive item turned out to be live: swap it for its HLS manifest. */
    fun switchToLive(index: Int) {
        if (index !in 0 until player.mediaItemCount) return
        player.replaceMediaItem(index, MediaItems.asLive(player.getMediaItemAt(index)))
        player.seekToDefaultPosition(index)
        player.prepare()
        player.play()
    }

    /** A progressive request found HLS: live plays as live, an on-demand video plays as HLS in place. */
    fun fallbackToHls(index: Int) {
        if (MediaItems.video(player.currentMediaItem)?.isLive == true) switchToLive(index) else switchToOnDemandHls(index)
    }

    /** Moves a fixed-quality item that came back as HLS onto the HLS source, keeping its place. */
    fun switchToOnDemandHls(index: Int) {
        if (index !in 0 until player.mediaItemCount) return
        val at = player.currentPosition
        player.replaceMediaItem(index, MediaItems.asOnDemandHls(player.getMediaItemAt(index)))
        player.seekTo(index, at)
        player.prepare()
        player.play()
    }

    // ---- persistence ---------------------------------------------------------------------

    fun scheduleSave() {
        if (held || !graph.settings.current.persistQueue) return
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(1_000)
            val saved = snapshot()
            withContext(Dispatchers.IO) { write(saved) }
        }
    }

    /** Writes the queue now, on this thread: for the service going away, when a delayed save would be cancelled with it. */
    fun saveNow() {
        if (held || !graph.settings.current.persistQueue) return
        saveJob?.cancel()
        write(snapshot())
    }

    private fun snapshot(): SavedQueue {
        val videos = (0 until player.mediaItemCount).mapNotNull { MediaItems.video(player.getMediaItemAt(it)) }
        val index = player.currentMediaItemIndex.coerceIn(0, (videos.size - 1).coerceAtLeast(0))
        // A window around what's playing, so a long queue played deep into still restores to it.
        val window = savedWindow(videos.size, index)
        return SavedQueue(videos.subList(window.first, window.last + 1), index - window.first, player.currentPosition, _context.value, _audioOnly.value)
    }

    /** From the main thread's [saveNow] and the IO dispatcher's scheduled saves alike, one at a time. */
    private fun write(saved: SavedQueue) = synchronized(fileLock) {
        runCatching { AtomicJson.write(file, AppJson.encodeToString(SavedQueue.serializer(), saved)) }
            .onFailure { CrashLog.nonFatal(graph.context, "Queue save", it) }
        Unit
    }

    private fun readSaved(): SavedQueue? = synchronized(fileLock) {
        // Files from before profiles may still be on their way into the profile's directory.
        runCatching { graph.profiles.adoptLegacyFiles() }
        runCatching { AtomicJson.read(file)?.let { AppJson.decodeFromString(SavedQueue.serializer(), it) } }.getOrNull()?.takeIf { it.videos.isNotEmpty() }
    }

    /**
     * Restores the last session's queue, paused where it was left. It isn't
     * prepared until it's played: preparing would buffer up to a minute of
     * the old video at launch, competing with the first screen for the network
     * and spending data on a video that may never be resumed.
     *
     * The file is read and decoded on IO: the service starts on the main thread during launch.
     * Anything played meanwhile is the queue, and the saved one is left.
     */
    fun restore() {
        if (player.mediaItemCount > 0 || !graph.settings.current.persistQueue) return
        scope.launch {
            val saved = withContext(Dispatchers.IO) { readSaved() } ?: return@launch
            if (player.mediaItemCount == 0) apply(saved)
        }
    }

    private fun apply(saved: SavedQueue) {
        _context.value = saved.context
        _audioOnly.value = saved.audioOnly
        player.playWhenReady = false
        player.setMediaItems(saved.videos.map(::item), saved.index.coerceIn(saved.videos.indices), saved.positionMs)
        player.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady) return
                player.removeListener(this)
                if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0 && player.playerError == null) player.prepare()
            }
        })
    }

    /** The profile in use is being left: its queue is written, and nothing is saved again until [enterProfile]. */
    fun leaveProfile() {
        qualitySwitch.cancel()
        saveNow()
        saveJob?.cancel()
        held = true
    }

    /** The next profile is in place: its queue comes back, paused, as on a cold start. */
    fun enterProfile() {
        qualitySwitch.cancel()
        file = queueFile()
        // Normally already empty; not if leaving ran out of time, and the last profile's queue mustn't become this one's.
        player.stop()
        player.clearMediaItems()
        upNext = emptyList()
        held = false
        _context.value = QueueContext()
        _audioOnly.value = false
        restore()
    }

    fun savedQueue(): Pair<List<MediaItem>, Pair<Int, Long>>? {
        val saved = readSaved() ?: return null
        return saved.videos.map(::item) to (saved.index.coerceIn(saved.videos.indices) to saved.positionMs)
    }

    internal companion object {
        private const val EXTEND_WHEN_REMAINING = 2
        /** The top rung YouTube's HLS ladder offers; higher fixed heights use progressive streams. */
        const val LADDER_MAX_HEIGHT = 1080
        const val MAX_SAVED = 300
        private const val EXTEND_RETRY_MS = 30_000L

        /** Which of [size] queued videos are saved: at most [MAX_SAVED], centred on [index] where the ends allow. */
        fun savedWindow(size: Int, index: Int, max: Int = MAX_SAVED): IntRange {
            val from = (index - max / 2).coerceIn(0, (size - max).coerceAtLeast(0))
            return from until (from + max).coerceAtMost(size)
        }
    }
}
