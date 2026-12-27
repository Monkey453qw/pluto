package app.pluto.playback

/** Decides a pending quality switch: wait for the new quality, switch, force the switch after 5 s, or drop it on error. */
internal object QualitySwitchPolicy {
    const val READY_BUFFER_MS = 2_000L
    const val FALLBACK_TIMEOUT_MS = 5_000L

    enum class Action { WAIT, SWITCH, FORCE_SWITCH, CANCEL }

    fun decide(elapsedMs: Long, ready: Boolean, failed: Boolean): Action = when {
        failed -> Action.CANCEL
        ready -> Action.SWITCH
        elapsedMs >= FALLBACK_TIMEOUT_MS -> Action.FORCE_SWITCH
        else -> Action.WAIT
    }
}
