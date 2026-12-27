package app.pluto.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class QualitySwitchPolicyTest {
    @Test fun waitsWhileTheNewQualityIsNotReady() {
        assertEquals(
            QualitySwitchPolicy.Action.WAIT,
            QualitySwitchPolicy.decide(elapsedMs = 4_999, ready = false, failed = false),
        )
    }

    @Test fun fiveSecondFallbackForcesTheSwitch() {
        assertEquals(
            QualitySwitchPolicy.Action.FORCE_SWITCH,
            QualitySwitchPolicy.decide(elapsedMs = QualitySwitchPolicy.FALLBACK_TIMEOUT_MS, ready = false, failed = false),
        )
    }

    @Test fun switchesAsSoonAsEnoughBufferIsReady() {
        assertEquals(
            QualitySwitchPolicy.Action.SWITCH,
            QualitySwitchPolicy.decide(elapsedMs = 600, ready = true, failed = false),
        )
    }

    @Test fun failureReturnsToTheOldQualityEvenAfterTheTimeout() {
        assertEquals(
            QualitySwitchPolicy.Action.CANCEL,
            QualitySwitchPolicy.decide(elapsedMs = 6_000, ready = false, failed = true),
        )
    }
}
