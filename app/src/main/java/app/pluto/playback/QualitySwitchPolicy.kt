package app.pluto.playback

/** Decides a pending quality switch: wait for the new quality, switch when it can play, or drop it on error or timeout. */
internal object QualitySwitchPolicy {
    const val READY_BUFFER_MS = 750L
    const val SWITCH_TIMEOUT_MS = 8_000L

    enum class Action { WAIT, SWITCH, CANCEL }

    fun decide(elapsedMs: Long, ready: Boolean, failed: Boolean): Action = when {
        failed -> Action.CANCEL
        ready -> Action.SWITCH
        elapsedMs >= SWITCH_TIMEOUT_MS -> Action.CANCEL
        else -> Action.WAIT
    }
}
