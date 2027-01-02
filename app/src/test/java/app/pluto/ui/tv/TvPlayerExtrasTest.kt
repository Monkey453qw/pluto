package app.pluto.ui.tv

import app.pluto.core.Cue
import app.pluto.core.model.Channel
import app.pluto.core.model.Video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvPlayerExtrasTest {
    @Test fun availablePanelsIncludeOptionalSectionsOnlyWhenPresent() {
        assertEquals(
            listOf(TvPlayerPanel.QUALITY, TvPlayerPanel.CAPTIONS, TvPlayerPanel.SPEED),
            TvPlayerExtrasLogic.availablePanels(hasAudioChoices = false, hasChapters = false, hasRelated = false),
        )
        assertEquals(
            listOf(
                TvPlayerPanel.QUALITY,
                TvPlayerPanel.CAPTIONS,
                TvPlayerPanel.SPEED,
                TvPlayerPanel.AUDIO,
                TvPlayerPanel.CHAPTERS,
                TvPlayerPanel.RELATED,
            ),
            TvPlayerExtrasLogic.availablePanels(hasAudioChoices = true, hasChapters = true, hasRelated = true),
        )
    }

    @Test fun nextPanelClampsAtEnds() {
        val panels = listOf(TvPlayerPanel.QUALITY, TvPlayerPanel.CAPTIONS, TvPlayerPanel.SPEED)
        assertEquals(TvPlayerPanel.QUALITY, TvPlayerExtrasLogic.nextPanel(TvPlayerPanel.QUALITY, panels, -1))
        assertEquals(TvPlayerPanel.CAPTIONS, TvPlayerExtrasLogic.nextPanel(TvPlayerPanel.QUALITY, panels, 1))
        assertEquals(TvPlayerPanel.SPEED, TvPlayerExtrasLogic.nextPanel(TvPlayerPanel.SPEED, panels, 1))
    }

    @Test fun filterRelatedVideosKeepsShortsDropsUpcomingBlankAndDuplicates() {
        val items = listOf(
            Video(id = "v1", title = "One"),
            Video(id = "v1", title = "Dup"),
            Video(id = "s1", title = "Short", isShort = true),
            Video(id = "u1", title = "Soon", isUpcoming = true),
            Video(id = "", title = "Blank"),
            Channel(id = "c1", title = "Channel"),
            Video(id = "v2", title = "Two"),
        )
        assertEquals(listOf("v1", "s1", "v2"), TvPlayerExtrasLogic.filterRelatedVideos(items).map { it.id })
    }

    @Test fun qualityHeightsAndLabelsMatchPhoneConventions() {
        assertEquals(listOf(1080, 720, 480), TvPlayerExtrasLogic.qualityHeights(listOf(720, 1080, 720, 90, 480)))
        assertEquals(listOf(2160, 1440, 1080, 720, 480, 360, 240, 144), TvPlayerExtrasLogic.qualityHeights(emptyList()))
        assertEquals("4K", TvPlayerExtrasLogic.qualityLabel(2160))
        assertEquals("1080p", TvPlayerExtrasLogic.qualityLabel(1080))
    }

    @Test fun activeCueTextMatchesCurrentPlaybackWindow() {
        val cues = listOf(
            Cue(startMs = 0L, endMs = 2_000L, text = "Hello"),
            Cue(startMs = 2_500L, endMs = 5_000L, text = "World"),
        )
        assertEquals("Hello", TvPlayerExtrasLogic.activeCueText(cues, 1_000L))
        assertNull(TvPlayerExtrasLogic.activeCueText(cues, 2_200L))
        assertEquals("World", TvPlayerExtrasLogic.activeCueText(cues, 2_500L))
        assertNull(TvPlayerExtrasLogic.activeCueText(cues, 5_000L))
    }

    @Test fun resolveWatchBackClosesPanelBeforeControlsOrExit() {
        assertEquals(TvWatchBackAction.CLOSE_PANEL, TvPlayerExtrasLogic.resolveWatchBack(panelOpen = true, controlsVisible = true, hasError = false))
        assertEquals(TvWatchBackAction.CLOSE_PANEL, TvPlayerExtrasLogic.resolveWatchBack(panelOpen = true, controlsVisible = false, hasError = true))
        assertEquals(TvWatchBackAction.SHOW_CONTROLS, TvPlayerExtrasLogic.resolveWatchBack(panelOpen = false, controlsVisible = false, hasError = false))
        assertEquals(TvWatchBackAction.EXIT, TvPlayerExtrasLogic.resolveWatchBack(panelOpen = false, controlsVisible = true, hasError = false))
        assertEquals(TvWatchBackAction.EXIT, TvPlayerExtrasLogic.resolveWatchBack(panelOpen = false, controlsVisible = false, hasError = true))
    }

    @Test fun autoHideClosesOpenPanelOrControlsOnlyWhenPlaying() {
        assertTrue(TvPlayerExtrasLogic.shouldAutoHideExtras(controlsVisible = false, panelOpen = true, playback = TvPlaybackConditions(playWhenReady = true, buffering = false, ended = false, hasError = false)))
        assertTrue(TvPlayerExtrasLogic.shouldAutoHideExtras(controlsVisible = true, panelOpen = false, playback = TvPlaybackConditions(playWhenReady = true, buffering = false, ended = false, hasError = false)))
        assertFalse(TvPlayerExtrasLogic.shouldAutoHideExtras(controlsVisible = false, panelOpen = false, playback = TvPlaybackConditions(playWhenReady = true, buffering = false, ended = false, hasError = false)))
        assertFalse(TvPlayerExtrasLogic.shouldAutoHideExtras(controlsVisible = false, panelOpen = true, playback = TvPlaybackConditions(playWhenReady = false, buffering = false, ended = false, hasError = false)))
        assertFalse(TvPlayerExtrasLogic.shouldAutoHideExtras(controlsVisible = false, panelOpen = true, playback = TvPlaybackConditions(playWhenReady = true, buffering = false, ended = true, hasError = false)))
    }

    @Test fun panelSwitchingWalksAllPanelsAndHandlesEmptyList() {
        val all = TvPlayerExtrasLogic.availablePanels(hasAudioChoices = true, hasChapters = true, hasRelated = true)
        var current = all.first()
        val visited = mutableListOf(current)
        repeat(all.size - 1) {
            current = TvPlayerExtrasLogic.nextPanel(current, all, 1)
            visited.add(current)
        }
        assertEquals(all, visited)
        assertEquals(TvPlayerPanel.QUALITY, TvPlayerExtrasLogic.nextPanel(TvPlayerPanel.QUALITY, emptyList(), 1))
        assertEquals(TvWatchBackAction.CLOSE_PANEL, TvPlayerExtrasLogic.resolveWatchBack(panelOpen = true, controlsVisible = false, hasError = false))
    }
}
