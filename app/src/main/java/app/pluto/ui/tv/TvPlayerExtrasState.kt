package app.pluto.ui.tv

import app.pluto.core.Cue
import app.pluto.core.model.Item
import app.pluto.core.model.Video

enum class TvPlayerPanel(val label: String) {
    QUALITY("Quality"),
    CAPTIONS("Captions"),
    SPEED("Speed"),
    AUDIO("Audio"),
    CHAPTERS("Chapters"),
    RELATED("Related"),
    COMMENTS("Comments"),
    CHAT("Live chat"),
    ;

    val staysOpen: Boolean get() = this == COMMENTS || this == CHAT
}

enum class TvWatchBackAction {
    CLOSE_PANEL,
    SHOW_CONTROLS,
    EXIT,
}

data class TvPlaybackConditions(
    val playWhenReady: Boolean,
    val buffering: Boolean,
    val ended: Boolean,
    val hasError: Boolean,
)

private val FALLBACK_QUALITY_HEIGHTS = listOf(2160, 1440, 1080, 720, 480, 360, 240, 144)

object TvPlayerExtrasLogic {
    fun availablePanels(
        hasAudioChoices: Boolean,
        hasChapters: Boolean,
        hasRelated: Boolean,
        hasComments: Boolean = false,
        hasLiveChat: Boolean = false,
    ): List<TvPlayerPanel> = buildList {
        add(TvPlayerPanel.QUALITY)
        add(TvPlayerPanel.CAPTIONS)
        add(TvPlayerPanel.SPEED)
        if (hasAudioChoices) add(TvPlayerPanel.AUDIO)
        if (hasChapters) add(TvPlayerPanel.CHAPTERS)
        if (hasRelated) add(TvPlayerPanel.RELATED)
        if (hasComments) add(TvPlayerPanel.COMMENTS)
        if (hasLiveChat) add(TvPlayerPanel.CHAT)
    }

    fun nextPanel(current: TvPlayerPanel, panels: List<TvPlayerPanel>, step: Int): TvPlayerPanel {
        if (panels.isEmpty()) return current
        val index = panels.indexOf(current).coerceAtLeast(0)
        return panels[(index + step).coerceIn(0, panels.lastIndex)]
    }

    fun filterRelatedVideos(items: List<Item>): List<Video> =
        items
            .filterIsInstance<Video>()
            .filter { !it.isShort && !it.isUpcoming && it.id.isNotBlank() }
            .distinctBy { it.id }

    fun qualityHeights(availableHeights: List<Int>?): List<Int> =
        availableHeights
            ?.filter { it >= 144 }
            ?.distinct()
            ?.sortedDescending()
            .orEmpty()
            .ifEmpty { FALLBACK_QUALITY_HEIGHTS }

    fun qualityLabel(height: Int): String =
        if (height >= 2160) "4K" else "${height}p"

    fun activeCueText(cues: List<Cue>, positionMs: Long): String? =
        cues.lastOrNull { it.startMs <= positionMs && positionMs < it.endMs }?.text

    fun resolveWatchBack(
        panelOpen: Boolean,
        controlsVisible: Boolean,
        hasError: Boolean,
    ): TvWatchBackAction = when {
        panelOpen -> TvWatchBackAction.CLOSE_PANEL
        controlsVisible || hasError -> TvWatchBackAction.EXIT
        else -> TvWatchBackAction.SHOW_CONTROLS
    }

    fun shouldAutoHideExtras(
        controlsVisible: Boolean,
        panelOpen: Boolean,
        playback: TvPlaybackConditions,
    ): Boolean = (controlsVisible || panelOpen) &&
        playback.playWhenReady &&
        !playback.buffering &&
        !playback.ended &&
        !playback.hasError
}
