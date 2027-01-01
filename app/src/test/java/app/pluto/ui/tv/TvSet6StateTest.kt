package app.pluto.ui.tv

import app.pluto.core.model.Channel
import app.pluto.core.model.Feed
import app.pluto.core.model.Playlist
import app.pluto.core.model.SearchPage
import app.pluto.core.model.Shelf
import app.pluto.core.model.ShelfKind
import app.pluto.core.model.Video
import app.pluto.data.LibraryState
import app.pluto.data.LocalPlaylist
import app.pluto.data.SettingsState
import app.pluto.data.VisualStyle
import app.pluto.data.WatchEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvSet6StateTest {
    @Test fun keyboardLogicAppendsSpaceBackspaceAndClear() {
        var text = ""
        text = TvKeyboardLogic.applyKey(text, "A")
        text = TvKeyboardLogic.applyKey(text, "B")
        text = TvKeyboardLogic.applyKey(text, TV_KEY_SPACE)
        text = TvKeyboardLogic.applyKey(text, "1")
        assertEquals("ab 1", text)
        assertEquals("ab ", TvKeyboardLogic.applyKey(text, TV_KEY_BACKSPACE))
        assertEquals("", TvKeyboardLogic.applyKey("", TV_KEY_BACKSPACE))
        assertEquals("", TvKeyboardLogic.applyKey(text, TV_KEY_CLEAR))
        assertEquals("ab 1", TvKeyboardLogic.applyKey(text, TV_KEY_SUBMIT))
    }

    @Test fun splitSearchSectionsSeparatesTypesKeepsShortsAndDropsMixes() {
        val page = SearchPage(
            feed = Feed(
                shelves = listOf(
                    Shelf(
                        items = listOf(
                            Video(id = "v1", title = "Long"),
                            Video(id = "s1", title = "Short", isShort = true),
                            Channel(id = "c1", title = "Chan"),
                            Playlist(id = "p1", title = "List"),
                            Playlist(id = "m1", title = "Mix", isMix = true),
                        ),
                        kind = ShelfKind.FEED,
                    ),
                ),
            ),
        )
        val sections = splitSearchSections(page)
        assertEquals(listOf("v1", "s1"), sections.videos.map { it.id })
        assertEquals(listOf("c1"), sections.channels.map { it.id })
        assertEquals(listOf("p1"), sections.playlists.map { it.id })
        assertFalse(sections.isEmpty)
        assertEquals(3, sections.toRows().size)
    }

    @Test fun librarySectionsReadRealListsAndKeepShorts() {
        val v1 = Video(id = "v1", title = "One", durationSec = 100)
        val short = Video(id = "s1", title = "Short", isShort = true)
        val ch = Channel(id = "c1", title = "Chan")
        val pl = Playlist(id = "p1", title = "Saved")
        val local = LocalPlaylist(id = "lp1", name = "Local", videos = listOf(v1))
        val lib = LibraryState(
            history = listOf(WatchEntry(v1, 1L), WatchEntry(short, 2L)),
            positions = mapOf("v1" to 50_000L),
            watchLater = listOf(v1, short),
            liked = listOf(v1, short),
            localPlaylists = listOf(local),
            savedPlaylists = listOf(pl),
            subscriptions = listOf(ch),
        )
        assertEquals(2, TvLibraryLogic.rowsFor(lib, TvLibrarySection.HISTORY).first().let { (it as TvFeedRow.Videos).items.size })
        assertEquals(0.5f, (TvLibraryLogic.rowsFor(lib, TvLibrarySection.HISTORY).first() as TvFeedRow.Videos).items.first().progress ?: 0f, 0.01f)
        assertEquals(2, (TvLibraryLogic.rowsFor(lib, TvLibrarySection.WATCH_LATER).first() as TvFeedRow.Videos).items.size)
        assertEquals(2, (TvLibraryLogic.rowsFor(lib, TvLibrarySection.LIKED).first() as TvFeedRow.Videos).items.size)
        assertEquals(2, (TvLibraryLogic.rowsFor(lib, TvLibrarySection.PLAYLISTS).first() as TvFeedRow.Playlists).items.size)
        assertEquals(1, (TvLibraryLogic.rowsFor(lib, TvLibrarySection.CHANNELS).first() as TvFeedRow.Channels).items.size)
        assertTrue(TvLibraryLogic.rowsFor(LibraryState(), TvLibrarySection.HISTORY).isEmpty())
    }

    @Test fun libraryNextSectionClampsAtEnds() {
        assertEquals(TvLibrarySection.HISTORY, TvLibraryLogic.nextSection(TvLibrarySection.HISTORY, -1))
        assertEquals(TvLibrarySection.WATCH_LATER, TvLibraryLogic.nextSection(TvLibrarySection.HISTORY, 1))
        assertEquals(TvLibrarySection.CHANNELS, TvLibraryLogic.nextSection(TvLibrarySection.CHANNELS, 1))
    }

    @Test fun settingsBackAndCaptionLanguageWorkCorrectly() {
        assertEquals(TvSettingsBackAction.CLOSE_PANEL, TvSettingsLogic.resolveBack(hasOpenPanel = true))
        assertEquals(TvSettingsBackAction.EXIT, TvSettingsLogic.resolveBack(hasOpenPanel = false))
        assertEquals("Auto", TvSettingsLogic.formatCaptionLanguage(null))
        assertEquals("Auto", TvSettingsLogic.formatCaptionLanguage("  "))
        assertEquals("en", TvSettingsLogic.formatCaptionLanguage("en"))
        val items = TvSettingsLogic.buildItems(SettingsState(), "Signed out", "1.5.2")
        assertTrue(items.any { it.key == "default-speed" })
        assertTrue(items.any { it.key == "caption-language" && it is TvSettingsItem.TextEntry })
        assertTrue(items.any { it.key == "sponsorblock" && it is TvSettingsItem.Toggle })
        assertTrue(items.any { it.key == "version" && it.value == "1.5.2" })
    }

    @Test fun settingsExposeAppearanceControlsWithoutHomeLayout() {
        val glass = TvSettingsLogic.buildItems(
            SettingsState(visualStyle = VisualStyle.LIQUID_GLASS, reduceBlur = true, reduceAnimation = true, liquidGlass = true, liquidMotion = true),
            "Signed out",
            "1.5.2",
        )
        assertTrue(glass.any { it.key == "visual-style" })
        assertTrue(glass.any { it.key == "theme-mode" })
        assertTrue(glass.any { it.key == "accent" })
        assertFalse(glass.any { it.key == "material-accent" })
        assertTrue(glass.any { it.key == "true-black" })
        assertTrue(glass.any { it.key == "wash" })
        assertFalse(glass.any { it.key == "home-layout" })
        val liquidGlass = glass.first { it.key == "liquid-glass" } as TvSettingsItem.Toggle
        assertFalse(liquidGlass.enabled)
        assertFalse(liquidGlass.checked)
        val liquidMotion = glass.first { it.key == "liquid-motion" } as TvSettingsItem.Toggle
        assertFalse(liquidMotion.enabled)
        assertFalse(liquidMotion.checked)

        val expressive = TvSettingsLogic.buildItems(
            SettingsState(visualStyle = VisualStyle.MATERIAL_YOU),
            "Signed out",
            "1.5.2",
        )
        assertTrue(expressive.any { it.key == "material-accent" })
        assertFalse(expressive.any { it.key == "accent" })
    }
}
