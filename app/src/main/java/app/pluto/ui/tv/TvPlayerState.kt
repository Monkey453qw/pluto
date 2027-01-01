package app.pluto.ui.tv

import app.pluto.util.Format

const val TV_SEEK_STEP_MS = 10_000L
const val TV_CONTROLS_AUTO_HIDE_MS = 4_000L

enum class TvPlayerKeyAction {
    TOGGLE_PLAY,
    SEEK_BACK,
    SEEK_FORWARD,
    SHOW_CONTROLS,
    OPEN_PANEL,
    PLAY,
    PAUSE,
    NONE,
}

enum class TvPlayerActionEffect {
    TOGGLE_PLAY,
    RETRY,
    SEEK_BACK,
    SEEK_FORWARD,
    PLAY,
    PAUSE,
    OPEN_PANEL,
    SHOW_ONLY,
    IGNORE,
}

enum class TvPlayerBackAction {
    SHOW_CONTROLS,
    EXIT,
}

data class TvPlayerProgress(
    val positionMs: Long,
    val bufferedMs: Long,
    val durationMs: Long,
) {
    val playedFraction: Float = fraction(positionMs, durationMs)
    val bufferedFraction: Float = fraction(bufferedMs, durationMs)

    private fun fraction(valueMs: Long, totalMs: Long): Float =
        if (totalMs <= 0L) 0f else (valueMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
}

object TvPlayerLogic {
    fun clampSeek(positionMs: Long, deltaMs: Long, durationMs: Long): Long {
        val target = positionMs + deltaMs
        return if (durationMs > 0L) target.coerceIn(0L, durationMs) else target.coerceAtLeast(0L)
    }

    fun resolveBack(controlsVisible: Boolean, hasError: Boolean): TvPlayerBackAction =
        if (controlsVisible || hasError) TvPlayerBackAction.EXIT else TvPlayerBackAction.SHOW_CONTROLS

    fun shouldAutoHide(
        controlsVisible: Boolean,
        playWhenReady: Boolean,
        buffering: Boolean,
        ended: Boolean,
        hasError: Boolean,
    ): Boolean = controlsVisible && playWhenReady && !buffering && !ended && !hasError

    fun resolveAction(action: TvPlayerKeyAction, hasError: Boolean): TvPlayerActionEffect = when (action) {
        TvPlayerKeyAction.TOGGLE_PLAY -> if (hasError) TvPlayerActionEffect.RETRY else TvPlayerActionEffect.TOGGLE_PLAY
        TvPlayerKeyAction.SEEK_BACK -> if (hasError) TvPlayerActionEffect.SHOW_ONLY else TvPlayerActionEffect.SEEK_BACK
        TvPlayerKeyAction.SEEK_FORWARD -> if (hasError) TvPlayerActionEffect.SHOW_ONLY else TvPlayerActionEffect.SEEK_FORWARD
        TvPlayerKeyAction.SHOW_CONTROLS -> TvPlayerActionEffect.SHOW_ONLY
        TvPlayerKeyAction.OPEN_PANEL -> if (hasError) TvPlayerActionEffect.SHOW_ONLY else TvPlayerActionEffect.OPEN_PANEL
        TvPlayerKeyAction.PLAY -> if (hasError) TvPlayerActionEffect.RETRY else TvPlayerActionEffect.PLAY
        TvPlayerKeyAction.PAUSE -> if (hasError) TvPlayerActionEffect.SHOW_ONLY else TvPlayerActionEffect.PAUSE
        TvPlayerKeyAction.NONE -> TvPlayerActionEffect.IGNORE
    }

    fun shouldKeepScreenOn(
        playWhenReady: Boolean,
        ended: Boolean,
        hasError: Boolean,
    ): Boolean = playWhenReady && !ended && !hasError

    fun clampSpeed(speed: Float): Float = speed.coerceIn(0.25f, 4f)

    fun resolveCaptionTrack(
        current: String?,
        selected: String?,
        available: List<String>,
    ): String? {
        if (selected == null) return null
        return if (selected in available) selected else current
    }

    fun resolveAudioTrack(
        current: String?,
        selected: String,
        available: List<String>,
    ): String? = if (selected in available) selected else current

    fun formatTime(positionMs: Long): String = Format.duration(positionMs.coerceAtLeast(0L) / 1000L)
}
