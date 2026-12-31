package app.pluto.ui.tv

import com.nuvio.app.features.addons.AddonManifest
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.HomeUiState
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.streams.AddonStreamGroup
import com.nuvio.app.features.streams.StreamAutoPlayMode
import com.nuvio.app.features.streams.StreamAutoPlaySource
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvMoviesStateTest {
    @Test fun buildRowsIncludesContinueWatchingAndFiltersCompleted() {
        val active = WatchProgressEntry(
            contentType = "movie",
            parentMetaId = "tt1",
            parentMetaType = "movie",
            videoId = "tt1",
            title = "In Progress",
            lastPositionMs = 30_000L,
            durationMs = 100_000L,
            lastUpdatedEpochMs = 1L,
        )
        val done = active.copy(parentMetaId = "tt2", videoId = "tt2", isCompleted = true)
        val section = HomeCatalogSection(
            key = "trending",
            title = "Trending Movies",
            subtitle = "",
            addonName = "Catalog",
            target = CatalogTarget.Addon(
                manifestUrl = "https://example.com/manifest.json",
                contentType = "movie",
                catalogId = "top",
            ),
            items = listOf(MetaPreview(id = "tt3", type = "movie", name = "Dune", releaseInfo = "2024", imdbRating = "8.5")),
        )
        val rows = TvMovieCatalogLogic.buildRows(listOf(active, done), listOf(section))
        assertEquals(2, rows.size)
        assertEquals("Continue watching", rows[0].title)
        assertEquals(1, rows[0].items.size)
        assertEquals(0.3f, rows[0].items[0].progress ?: 0f, 0.01f)
        assertEquals("Trending Movies", rows[1].title)
        assertEquals("2024 · ★ 8.5", rows[1].items[0].subtitle)
    }

    @Test fun resolveCatalogStateCoversAuthMissingLoadingErrorAndEmpty() {
        assertTrue(
            TvMovieCatalogLogic.resolveCatalogState(false, true, HomeUiState()) {} is TvContentState.Error,
        )
        val missing = TvMovieCatalogLogic.resolveCatalogState(false, false, HomeUiState()) {}
        assertTrue(missing is TvContentState.Empty && missing.message == TV_MOVIES_MISSING_PROVIDERS)
        assertTrue(
            TvMovieCatalogLogic.resolveCatalogState(true, false, HomeUiState(isLoading = true)) {} is TvContentState.Loading,
        )
        assertTrue(
            TvMovieCatalogLogic.resolveCatalogState(true, false, HomeUiState(errorMessage = "boom")) {} is TvContentState.Error,
        )
        assertTrue(
            TvMovieCatalogLogic.resolveCatalogState(true, false, HomeUiState(errorMessage = "Device offline")) {} is TvContentState.Offline,
        )
        assertTrue(
            TvMovieCatalogLogic.resolveCatalogState(true, false, HomeUiState()) {} is TvContentState.Empty,
        )
    }

    @Test fun formatMetaSubtitleAndPlayLabelWorkCorrectly() {
        assertEquals("2024 · 2h 10m · ★ 8.1", TvMovieCatalogLogic.formatMetaSubtitle("2024", "2h 10m", "8.1"))
        assertNull(TvMovieCatalogLogic.formatMetaSubtitle(null, "", "  "))
        val resumable = WatchProgressEntry(
            contentType = "movie",
            parentMetaId = "tt1",
            parentMetaType = "movie",
            videoId = "tt1",
            title = "Movie",
            lastPositionMs = 10_000L,
            durationMs = 100_000L,
            lastUpdatedEpochMs = 1L,
        )
        assertEquals("Resume", TvMovieCatalogLogic.resolvePlayLabel(resumable))
        assertEquals("Play", TvMovieCatalogLogic.resolvePlayLabel(resumable.copy(isCompleted = true)))
        assertEquals("Play", TvMovieCatalogLogic.resolvePlayLabel(null))
    }

    @Test fun pickPlayableStreamSkipsTorrentsAndRespectsOrder() {
        val addon = ManagedAddon(
            manifestUrl = "https://example.com/manifest.json",
            manifest = AddonManifest(
                id = "a1",
                name = "FastAddon",
                description = "",
                version = "1.0.0",
                resources = emptyList(),
                types = listOf("movie"),
                transportUrl = "https://example.com/manifest.json",
            ),
        )
        val torrent = StreamItem(infoHash = "abc", addonName = "FastAddon", addonId = "addon:a1")
        val direct = StreamItem(url = "https://cdn.example.com/movie.mp4", addonName = "FastAddon", addonId = "addon:a1")
        val yt = StreamItem(ytId = "dQw4w9WgXcQ", addonName = "Other", addonId = "addon:a2")
        val groups = listOf(AddonStreamGroup("FastAddon", "addon:a1", listOf(torrent, direct, yt)))
        val config = TvStreamSelectionConfig(
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("FastAddon"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            debridEnabled = false,
            activeResolverProviderId = null,
        )
        assertEquals(direct, TvMovieCatalogLogic.pickPlayableStream(groups, listOf(addon), config))
        assertEquals(
            yt,
            TvMovieCatalogLogic.pickPlayableStream(
                listOf(AddonStreamGroup("Other", "addon:a2", listOf(yt))),
                listOf(addon),
                config,
            ),
        )
    }
}
