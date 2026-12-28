package app.pluto.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class QualitySwitchPolicyTest {
    @Test fun waitsBeforeTimeout() {
        assertEquals(
            QualitySwitchPolicy.Action.WAIT,
            QualitySwitchPolicy.decide(elapsedMs = 1_000, ready = false, failed = false),
        )
    }

    @Test fun cancelsAtTimeoutWithoutReadyTarget() {
        assertEquals(
            QualitySwitchPolicy.Action.CANCEL,
            QualitySwitchPolicy.decide(elapsedMs = QualitySwitchPolicy.SWITCH_TIMEOUT_MS, ready = false, failed = false),
        )
    }

    @Test fun switchesWhenReady() {
        assertEquals(
            QualitySwitchPolicy.Action.SWITCH,
            QualitySwitchPolicy.decide(elapsedMs = 600, ready = true, failed = false),
        )
    }

    @Test fun stagesBeforePlayPosition() {
        assertEquals(0L, QualitySwitchPolicy.stageStartMs(1_000))
        assertEquals(7_000L, QualitySwitchPolicy.stageStartMs(10_000))
    }

    @Test fun cancelsOnFailure() {
        assertEquals(
            QualitySwitchPolicy.Action.CANCEL,
            QualitySwitchPolicy.decide(elapsedMs = 6_000, ready = false, failed = true),
        )
    }
}
