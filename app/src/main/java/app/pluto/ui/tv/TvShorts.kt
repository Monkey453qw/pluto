package app.pluto.ui.tv

import app.pluto.AppGraph
import app.pluto.core.model.ShortInfo
import app.pluto.core.model.Video

const val TV_SHORT_SEEK_STEP_MS = 5_000L

enum class TvShortsDirection {
    UP,
    DOWN,
}

enum class TvShortsKeyAction {
    PREV,
    NEXT,
    TOGGLE_PLAY,
    PLAY,
    PAUSE,
    SEEK_BACK,
    SEEK_FORWARD,
    OPEN_PANEL,
    NONE,
}

enum class TvShortsOverlayMode {
    NONE,
    COMMENTS,
    UP_NEXT,
    OPTIONS,
}

enum class TvShortsBackResult {
    CLOSE_KEYBOARD,
    CLOSE_PANEL,
    EXIT,
}

/** Extracts a deduplicated queue of valid Shorts from [items]. */
fun shortQueue(items: List<Video>): List<Video> =
    items.filter { it.isShort && it.id.isNotBlank() }.distinctBy { it.id }

/**
 * Records a Short viewing in Pluto's caches and history, respecting pauseHistory and
 * leaving an existing titled entry untouched when [info] has no title yet.
 */
fun recordTvShortShown(
    graph: AppGraph,
    id: String,
    info: ShortInfo? = null,
) {
    if (id.isBlank()) return
    graph.caches.markShortShown(id)
    if (graph.settings.current.pauseHistory) return
    val title = info?.title?.takeIf { it.isNotBlank() }
    if (title == null && graph.library.state.value.history.any { it.video.id == id && it.video.title.isNotBlank() }) {
        return
    }
    graph.library.addHistory(
        Video(
            id = id,
            title = title.orEmpty(),
            channel = info?.channel,
            isShort = true,
        ),
    )
}

object TvShortsLogic {
    fun buildQueueFromStart(startVideo: Video, queue: List<Video>): List<Video> {
        val base = shortQueue(queue)
        if (!startVideo.isShort || startVideo.id.isBlank()) return base
        return if (base.any { it.id == startVideo.id }) base else listOf(startVideo) + base
    }

    fun initialIndex(queue: List<Video>, startId: String?): Int {
        if (queue.isEmpty()) return -1
        if (startId.isNullOrBlank()) return 0
        val found = queue.indexOfFirst { it.id == startId }
        return if (found >= 0) found else 0
    }

    fun nextIndex(currentIndex: Int, size: Int, direction: TvShortsDirection): Int {
        if (size <= 0) return -1
        val clamped = currentIndex.coerceIn(0, size - 1)
        return when (direction) {
            TvShortsDirection.UP -> (clamped - 1).coerceAtLeast(0)
            TvShortsDirection.DOWN -> (clamped + 1).coerceAtMost(size - 1)
        }
    }

    fun upNextShorts(queue: List<Video>, currentIndex: Int): List<Video> {
        if (queue.isEmpty() || currentIndex !in queue.indices) return emptyList()
        return queue.drop(currentIndex + 1)
    }

    fun shortAudioLine(info: ShortInfo?, video: Video): String? {
        val sound = info?.sound?.title?.takeIf { it.isNotBlank() }
        val channel = (info?.channel?.name ?: video.channel?.name)?.takeIf { it.isNotBlank() }
        return when {
            sound != null && channel != null -> "$sound · $channel"
            sound != null -> sound
            channel != null -> "Original sound · $channel"
            else -> null
        }
    }

    fun shortUrl(videoId: String): String = "https://youtube.com/shorts/$videoId"

    fun positionLabel(index: Int, total: Int): String {
        if (total <= 0 || index !in 0 until total) return ""
        return "${index + 1} / $total"
    }

    /**
     * Prevents double-recording on recomposition while allowing one update when
     * the Short's title arrives from [ShortInfo].
     */
    fun shouldRecord(
        recordedWithTitle: Map<String, Boolean>,
        id: String,
        title: String?,
    ): Boolean {
        if (id.isBlank()) return false
        val hasTitle = !title.isNullOrBlank()
        val previous = recordedWithTitle[id] ?: return true
        return !previous && hasTitle
    }

    fun clampSeek(positionMs: Long, deltaMs: Long, durationMs: Long): Long {
        val target = (positionMs + deltaMs).coerceAtLeast(0L)
        return if (durationMs > 0L) target.coerceAtMost(durationMs) else target
    }

    fun resolveBack(panelOpen: Boolean): TvWatchBackAction =
        if (panelOpen) TvWatchBackAction.CLOSE_PANEL else TvWatchBackAction.EXIT

    fun resolveOverlayBack(mode: TvShortsOverlayMode, keyboardOpen: Boolean): TvShortsBackResult = when {
        keyboardOpen -> TvShortsBackResult.CLOSE_KEYBOARD
        mode != TvShortsOverlayMode.NONE -> TvShortsBackResult.CLOSE_PANEL
        else -> TvShortsBackResult.EXIT
    }
}
