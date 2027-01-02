package app.pluto.ui.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvPlayerStateTest {
    @Test fun clampSeekBoundsWithinZeroAndDuration() {
        assertEquals(0L, TvPlayerLogic.clampSeek(4_000L, -TV_SEEK_STEP_MS, 60_000L))
        assertEquals(20_000L, TvPlayerLogic.clampSeek(10_000L, TV_SEEK_STEP_MS, 60_000L))
        assertEquals(60_000L, TvPlayerLogic.clampSeek(55_000L, TV_SEEK_STEP_MS, 60_000L))
        assertEquals(0L, TvPlayerLogic.clampSeek(3_000L, -TV_SEEK_STEP_MS, 0L))
        assertEquals(13_000L, TvPlayerLogic.clampSeek(3_000L, TV_SEEK_STEP_MS, 0L))
    }

    @Test fun backShowsControlsFirstThenExits() {
        assertEquals(TvPlayerBackAction.SHOW_CONTROLS, TvPlayerLogic.resolveBack(controlsVisible = false, hasError = false))
        assertEquals(TvPlayerBackAction.EXIT, TvPlayerLogic.resolveBack(controlsVisible = true, hasError = false))
        assertEquals(TvPlayerBackAction.EXIT, TvPlayerLogic.resolveBack(controlsVisible = false, hasError = true))
    }

    @Test fun autoHideRunsOnlyWhileActivelyPlaying() {
        assertTrue(
            TvPlayerLogic.shouldAutoHide(
                controlsVisible = true,
                playWhenReady = true,
                buffering = false,
                ended = false,
                hasError = false,
            ),
        )
        assertFalse(TvPlayerLogic.shouldAutoHide(controlsVisible = false, playWhenReady = true, buffering = false, ended = false, hasError = false))
        assertFalse(TvPlayerLogic.shouldAutoHide(controlsVisible = true, playWhenReady = false, buffering = false, ended = false, hasError = false))
        assertFalse(TvPlayerLogic.shouldAutoHide(controlsVisible = true, playWhenReady = true, buffering = true, ended = false, hasError = false))
        assertFalse(TvPlayerLogic.shouldAutoHide(controlsVisible = true, playWhenReady = true, buffering = false, ended = true, hasError = false))
        assertFalse(TvPlayerLogic.shouldAutoHide(controlsVisible = true, playWhenReady = true, buffering = false, ended = false, hasError = true))
    }

    @Test fun resolveActionMapsKeysAndErrorStateSafely() {
        assertEquals(TvPlayerActionEffect.TOGGLE_PLAY, TvPlayerLogic.resolveAction(TvPlayerKeyAction.TOGGLE_PLAY, hasError = false))
        assertEquals(TvPlayerActionEffect.RETRY, TvPlayerLogic.resolveAction(TvPlayerKeyAction.TOGGLE_PLAY, hasError = true))
        assertEquals(TvPlayerActionEffect.SEEK_BACK, TvPlayerLogic.resolveAction(TvPlayerKeyAction.SEEK_BACK, hasError = false))
        assertEquals(TvPlayerActionEffect.SHOW_ONLY, TvPlayerLogic.resolveAction(TvPlayerKeyAction.SEEK_BACK, hasError = true))
        assertEquals(TvPlayerActionEffect.SEEK_FORWARD, TvPlayerLogic.resolveAction(TvPlayerKeyAction.SEEK_FORWARD, hasError = false))
        assertEquals(TvPlayerActionEffect.SHOW_ONLY, TvPlayerLogic.resolveAction(TvPlayerKeyAction.SHOW_CONTROLS, hasError = false))
        assertEquals(TvPlayerActionEffect.IGNORE, TvPlayerLogic.resolveAction(TvPlayerKeyAction.NONE, hasError = false))
    }

    @Test fun progressFractionsClampCleanly() {
        val normal = TvPlayerProgress(positionMs = 30_000L, bufferedMs = 45_000L, durationMs = 60_000L)
        assertEquals(0.5f, normal.playedFraction, 0.001f)
        assertEquals(0.75f, normal.bufferedFraction, 0.001f)

        val unknown = TvPlayerProgress(positionMs = 10_000L, bufferedMs = 20_000L, durationMs = 0L)
        assertEquals(0f, unknown.playedFraction, 0.001f)
        assertEquals(0f, unknown.bufferedFraction, 0.001f)

        val over = TvPlayerProgress(positionMs = 80_000L, bufferedMs = 90_000L, durationMs = 60_000L)
        assertEquals(1f, over.playedFraction, 0.001f)
        assertEquals(1f, over.bufferedFraction, 0.001f)
    }

    @Test fun formatTimeFormatsMinutesAndHours() {
        assertEquals("0:00", TvPlayerLogic.formatTime(-5_000L))
        assertEquals("1:05", TvPlayerLogic.formatTime(65_000L))
        assertEquals("1:01:05", TvPlayerLogic.formatTime(3_665_000L))
    }

    @Test fun keepScreenOnOnlyWhenActivelyPlaying() {
        assertTrue(TvPlayerLogic.shouldKeepScreenOn(playWhenReady = true, ended = false, hasError = false))
        assertFalse(TvPlayerLogic.shouldKeepScreenOn(playWhenReady = false, ended = false, hasError = false))
        assertFalse(TvPlayerLogic.shouldKeepScreenOn(playWhenReady = true, ended = true, hasError = false))
        assertFalse(TvPlayerLogic.shouldKeepScreenOn(playWhenReady = true, ended = false, hasError = true))
    }

    @Test fun speedCaptionAndAudioTrackHelpersValidateSelections() {
        assertEquals(0.25f, TvPlayerLogic.clampSpeed(0.1f), 0.001f)
        assertEquals(1.5f, TvPlayerLogic.clampSpeed(1.5f), 0.001f)
        assertEquals(4f, TvPlayerLogic.clampSpeed(6f), 0.001f)

        val captions = listOf("en", "es", "fr")
        assertEquals("es", TvPlayerLogic.resolveCaptionTrack("en", "es", captions))
        assertEquals("en", TvPlayerLogic.resolveCaptionTrack("en", "de", captions))
        assertEquals(null, TvPlayerLogic.resolveCaptionTrack("en", null, captions))

        val audio = listOf("orig", "es-dub")
        assertEquals("es-dub", TvPlayerLogic.resolveAudioTrack("orig", "es-dub", audio))
        assertEquals("orig", TvPlayerLogic.resolveAudioTrack("orig", "unknown", audio))
    }
}
