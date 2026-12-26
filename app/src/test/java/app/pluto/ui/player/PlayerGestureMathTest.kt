package app.pluto.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fullscreen swipe tuning and the system safe zones that must stay free. */
class PlayerGestureMathTest {
    private val w = 1000f
    private val h = 500f
    private val d = 2f // xhdpi: 16 dp = 32 px, 24 dp edge = 48 px

    @Test fun systemZonesKeepTheTopBottomAndSideEdgesFree() {
        assertTrue(inSystemSafeArea(500f, 20f, w, h, d))
        assertTrue(inSystemSafeArea(500f, 480f, w, h, d))
        assertTrue(inSystemSafeArea(20f, 250f, w, h, d))
        assertTrue(inSystemSafeArea(980f, 250f, w, h, d))
        assertFalse(inSystemSafeArea(500f, 250f, w, h, d))
        assertFalse(inSystemSafeArea(100f, 250f, w, h, d))
    }

    @Test fun sideSwipesUseOnlyTheOuterThirtyPercentInsideTheMiddleBand() {
        assertEquals(PlayerSwipe.BRIGHTNESS, sideSwipeAt(200f, 250f, w, h, d))
        assertEquals(PlayerSwipe.BRIGHTNESS, sideSwipeAt(300f, 250f, w, h, d))
        assertNull(sideSwipeAt(500f, 250f, w, h, d))
        assertEquals(PlayerSwipe.VOLUME, sideSwipeAt(700f, 250f, w, h, d))
        assertEquals(PlayerSwipe.VOLUME, sideSwipeAt(800f, 250f, w, h, d))
        assertNull("top zone", sideSwipeAt(200f, 60f, w, h, d))
        assertNull("bottom zone", sideSwipeAt(200f, 450f, w, h, d))
        assertNull("side edge", sideSwipeAt(20f, 250f, w, h, d))
    }

    @Test fun swipeNeedsSixteenDpBeforeItStarts() {
        val short = detectPlayerSwipe(dx = 0f, dy = -30f, startX = 200f, startY = 250f, width = w, height = h, density = d, fullscreen = true, sideSwipes = true, canSeek = true)
        assertNull("under 32 px", short)
        val long = detectPlayerSwipe(dx = 0f, dy = -40f, startX = 200f, startY = 250f, width = w, height = h, density = d, fullscreen = true, sideSwipes = true, canSeek = true)
        assertEquals(PlayerSwipe.BRIGHTNESS, long)
    }

    @Test fun dominantAxisDecidesTheGesture() {
        assertEquals(
            PlayerSwipe.BRIGHTNESS,
            detectPlayerSwipe(0f, -80f, 200f, 250f, w, h, d, true, true, true),
        )
        assertNull(
            "equal diagonal waits",
            detectPlayerSwipe(-60f, -70f, 200f, 250f, w, h, d, true, true, true),
        )
        assertEquals(
            PlayerSwipe.SEEK,
            detectPlayerSwipe(80f, 10f, 200f, 250f, w, h, d, true, true, true),
        )
        assertNull(
            "live streams do not seek",
            detectPlayerSwipe(80f, 10f, 200f, 250f, w, h, d, true, true, false),
        )
        assertNull(
            "side swipes off",
            detectPlayerSwipe(0f, -80f, 200f, 250f, w, h, d, true, false, true),
        )
        assertNull(
            "portrait has no brightness or volume swipe",
            detectPlayerSwipe(0f, -80f, 200f, 250f, w, h, d, false, true, true),
        )
    }

    @Test fun seekBrightnessAndVolumeFollowTheTuningValues() {
        assertEquals(20_000L, seekDeltaMs(100f * d, d))
        assertEquals(1f, brightnessAfter(0.5f, -120f * d, d), 0.0001f)
        assertEquals(0.01f, brightnessAfter(0.01f, 100f * d, d), 0.0001f)
        assertEquals(8, volumeAfter(0, -120f * d, d, 15))
        assertEquals(0, volumeAfter(0, 200f * d, d, 15))
        assertEquals(15, volumeAfter(15, -200f * d, d, 15))
        assertEquals(0.5f, volumeFraction(5, 10), 0.0001f)
    }
}
