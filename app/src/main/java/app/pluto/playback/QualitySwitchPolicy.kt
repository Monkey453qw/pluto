package app.pluto.playback

/** Decides a pending quality switch: wait for the new quality, switch when it can play, or drop it on error or timeout. */
internal object QualitySwitchPolicy {
    /** How much of the new quality must be buffered ahead of the play position before the switch commits. */
    const val READY_BUFFER_MS = 300L
    const val SWITCH_TIMEOUT_MS = 8_000L

    /** How far before the current position the new quality starts buffering, so its keyframe and audio are in cache too. */
    const val PREROLL_MS = 3_000L

    enum class Action { WAIT, SWITCH, CANCEL }

    fun decide(elapsedMs: Long, ready: Boolean, failed: Boolean): Action = when {
        failed -> Action.CANCEL
        ready -> Action.SWITCH
        elapsedMs >= SWITCH_TIMEOUT_MS -> Action.CANCEL
        else -> Action.WAIT
    }

    /** Where the staging player starts reading: a little before the play position. */
    fun stageStartMs(positionMs: Long): Long = (positionMs - PREROLL_MS).coerceAtLeast(0L)
}
