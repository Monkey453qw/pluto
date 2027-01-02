package app.pluto.ui.tv

import app.pluto.core.model.ChannelRef
import app.pluto.core.model.ShortInfo
import app.pluto.core.model.ShortSound
import app.pluto.core.model.Video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvSet21LogicTest {
    @Test fun upNextShortsReturnsOnlyShortsAfterCurrentIndex() {
        val queue = listOf(
            Video(id = "s1", title = "One", isShort = true),
            Video(id = "s2", title = "Two", isShort = true),
            Video(id = "s3", title = "Three", isShort = true),
        )
        assertEquals(listOf("s2", "s3"), TvShortsLogic.upNextShorts(queue, 0).map { it.id })
        assertEquals(listOf("s3"), TvShortsLogic.upNextShorts(queue, 1).map { it.id })
        assertTrue(TvShortsLogic.upNextShorts(queue, 2).isEmpty())
        assertTrue(TvShortsLogic.upNextShorts(queue, -1).isEmpty())
        assertTrue(TvShortsLogic.upNextShorts(emptyList(), 0).isEmpty())
    }

    @Test fun shortAudioLineUsesSoundTitleOrOriginalSoundWithChannel() {
        val video = Video(id = "s1", title = "Clip", channel = ChannelRef(id = "c1", name = "Pluto"), isShort = true)
        assertEquals("Original sound · Pluto", TvShortsLogic.shortAudioLine(null, video))

        val infoWithSound = ShortInfo(
            id = "s1",
            channel = ChannelRef(id = "c1", name = "Maker"),
            sound = ShortSound(title = "Chill Beat"),
        )
        assertEquals("Chill Beat · Maker", TvShortsLogic.shortAudioLine(infoWithSound, video))
        assertEquals("Chill Beat", TvShortsLogic.shortAudioLine(infoWithSound.copy(channel = null), video.copy(channel = null)))
        assertNull(TvShortsLogic.shortAudioLine(null, video.copy(channel = null)))
    }

    @Test fun resolveOverlayBackUnwindsKeyboardThenPanelThenExit() {
        assertEquals(TvShortsBackResult.CLOSE_KEYBOARD, TvShortsLogic.resolveOverlayBack(TvShortsOverlayMode.COMMENTS, keyboardOpen = true))
        assertEquals(TvShortsBackResult.CLOSE_PANEL, TvShortsLogic.resolveOverlayBack(TvShortsOverlayMode.COMMENTS, keyboardOpen = false))
        assertEquals(TvShortsBackResult.CLOSE_PANEL, TvShortsLogic.resolveOverlayBack(TvShortsOverlayMode.UP_NEXT, keyboardOpen = false))
        assertEquals(TvShortsBackResult.CLOSE_PANEL, TvShortsLogic.resolveOverlayBack(TvShortsOverlayMode.OPTIONS, keyboardOpen = false))
        assertEquals(TvShortsBackResult.EXIT, TvShortsLogic.resolveOverlayBack(TvShortsOverlayMode.NONE, keyboardOpen = false))
    }

    @Test fun adaptingStatusLineFormatsWhenAdaptiveAndPositiveHeight() {
        assertEquals("Adapting to your connection · up to 1080p", TvWatchLogic.adaptingStatusLine(adaptive = true, maxHeight = 1080))
        assertNull(TvWatchLogic.adaptingStatusLine(adaptive = false, maxHeight = 1080))
        assertNull(TvWatchLogic.adaptingStatusLine(adaptive = true, maxHeight = 0))
    }

    @Test fun shortUrlBuildsStandardShortsLink() {
        assertEquals("https://youtube.com/shorts/abc123", TvShortsLogic.shortUrl("abc123"))
    }
}
