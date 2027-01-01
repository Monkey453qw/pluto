package app.pluto.ui.tv

import app.pluto.core.model.Comment
import app.pluto.core.model.Item
import app.pluto.core.model.SortOption
import app.pluto.core.model.Video
import app.pluto.core.model.WatchPage
import app.pluto.ui.player.moments

private const val WIDE_ASPECT_THRESHOLD = (16f / 9f) - 0.01f
private const val MS_PER_MINUTE = 60_000L

enum class TvWatchRightTab(val label: String) {
    NEXT("Next"),
    FROM_CREATOR("From creator"),
    SHORTS("Shorts"),
    COMMENTS("Comments"),
    CHAT("Live chat"),
}

enum class TvCommentSortMode(val label: String) {
    TOP("Top"),
    NEW("New"),
    TIMED("Timed"),
}

enum class TvSettingsSubPane(val label: String) {
    HOME("Settings"),
    SPEED("Speed"),
    QUALITY("Quality"),
    CAPTIONS("Captions"),
    AUDIO("Audio"),
    SLEEP("Sleep timer"),
    CHAPTERS("Chapters"),
    WATCH_TOGETHER("Watch together"),
}

enum class TvWatchBackMode {
    CLOSE_SHEET,
    CLOSE_KEYBOARD,
    CLOSE_RIGHT_OVERLAY,
    EXIT_FULLSCREEN,
    SHOW_CONTROLS,
    EXIT,
}

data class TvWatchBackInput(
    val sheetOpen: Boolean,
    val keyboardOpen: Boolean,
    val rightOverlayOpen: Boolean,
    val fullscreen: Boolean,
    val controlsVisible: Boolean,
    val hasError: Boolean,
)

object TvWatchLogic {
    val sleepDurationsMinutes: List<Int> = listOf(15, 30, 45, 60, 90)

    fun isWideWatchLayout(widthDp: Int, heightDp: Int): Boolean =
        heightDp > 0 && widthDp.toFloat() / heightDp.toFloat() >= WIDE_ASPECT_THRESHOLD

    fun rightTabs(hasLiveChat: Boolean): List<TvWatchRightTab> = buildList {
        add(TvWatchRightTab.NEXT)
        add(TvWatchRightTab.FROM_CREATOR)
        add(TvWatchRightTab.SHORTS)
        add(TvWatchRightTab.COMMENTS)
        if (hasLiveChat) add(TvWatchRightTab.CHAT)
    }

    fun filterQueue(
        related: List<Item>,
        tab: TvWatchRightTab,
        creatorId: String?,
    ): List<Video> {
        val videos = TvPlayerExtrasLogic.filterRelatedVideos(related)
        return when (tab) {
            TvWatchRightTab.NEXT -> videos
            TvWatchRightTab.FROM_CREATOR -> if (creatorId.isNullOrBlank()) {
                emptyList()
            } else {
                videos.filter { it.channel?.id == creatorId }
            }
            TvWatchRightTab.SHORTS -> videos.filter { it.isShort }
            TvWatchRightTab.COMMENTS, TvWatchRightTab.CHAT -> emptyList()
        }
    }

    fun filterComments(comments: List<Comment>, query: String): List<Comment> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return comments
        return comments.filter {
            it.text.contains(trimmed, ignoreCase = true) ||
                it.author.contains(trimmed, ignoreCase = true)
        }
    }

    fun sortCommentsForMode(
        comments: List<Comment>,
        mode: TvCommentSortMode,
        durationMs: Long,
    ): List<Comment> {
        if (mode != TvCommentSortMode.TIMED) return comments
        val limit = if (durationMs > 0L) durationMs else Long.MAX_VALUE
        return comments
            .mapNotNull { comment ->
                moments(comment.text).firstOrNull { it <= limit }?.let { comment to it }
            }
            .sortedBy { it.second }
            .map { it.first }
    }

    fun findSortOption(options: List<SortOption>, mode: TvCommentSortMode): SortOption? = when (mode) {
        TvCommentSortMode.TOP -> options.firstOrNull { it.title.startsWith("Top", ignoreCase = true) }
        TvCommentSortMode.NEW -> options.firstOrNull { it.title.startsWith("New", ignoreCase = true) }
        TvCommentSortMode.TIMED -> null
    }

    fun qualityChipLabel(
        chosenHeight: Int?,
        adaptiveHeight: Int?,
        audioOnly: Boolean,
        isLive: Boolean,
    ): String = when {
        audioOnly -> "Audio only"
        isLive -> "Auto"
        chosenHeight != null -> TvPlayerExtrasLogic.qualityLabel(chosenHeight)
        adaptiveHeight != null -> TvPlayerExtrasLogic.qualityLabel(adaptiveHeight)
        else -> "Auto"
    }

    fun viewsAndDateLine(page: WatchPage?, video: Video): String? {
        val views = page?.viewCount ?: page?.viewCountShort ?: video.viewsText
        val date = page?.date ?: page?.relativeDate ?: video.publishedText
        return listOfNotNull(views, date).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { null }
    }

    fun sleepSummary(sleepAtMs: Long?, sleepAtEnd: Boolean, nowMs: Long): String = when {
        sleepAtEnd -> "End of video"
        sleepAtMs != null && sleepAtMs > nowMs -> "${(sleepAtMs - nowMs) / MS_PER_MINUTE + 1} minutes"
        else -> "Off"
    }

    fun adaptingStatusLine(adaptive: Boolean, maxHeight: Int): String? =
        if (adaptive && maxHeight > 0) "Adapting to your connection · up to ${maxHeight}p" else null

    fun watchUrl(videoId: String): String = "https://youtube.com/watch?v=$videoId"

    fun resolveBack(input: TvWatchBackInput): TvWatchBackMode = when {
        input.sheetOpen -> TvWatchBackMode.CLOSE_SHEET
        input.keyboardOpen -> TvWatchBackMode.CLOSE_KEYBOARD
        input.rightOverlayOpen -> TvWatchBackMode.CLOSE_RIGHT_OVERLAY
        input.fullscreen && !input.controlsVisible && !input.hasError -> TvWatchBackMode.SHOW_CONTROLS
        input.fullscreen -> TvWatchBackMode.EXIT_FULLSCREEN
        else -> TvWatchBackMode.EXIT
    }
}
