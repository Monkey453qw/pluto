package app.pluto.ui.tv

import app.pluto.core.model.Channel
import app.pluto.core.model.ChannelTab
import app.pluto.core.model.Chip
import app.pluto.core.model.Feed
import app.pluto.core.model.Playlist
import app.pluto.core.model.Post
import app.pluto.core.model.Shelf
import app.pluto.core.model.ShelfKind
import app.pluto.core.model.Video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvChannelSearchTest {
    @Test fun resolveChannelTabsOrdersAllFiveAndMatchesCommunityAsPosts() {
        val serverTabs = listOf(
            ChannelTab("Community", "tok-posts"),
            ChannelTab("Videos", "tok-videos"),
            ChannelTab("Playlists", "tok-playlists"),
        )
        val resolved = TvChannelLogic.resolveChannelTabs(serverTabs)
        assertEquals(
            listOf(
                TvChannelTabKind.VIDEOS,
                TvChannelTabKind.SHORTS,
                TvChannelTabKind.LIVE,
                TvChannelTabKind.PLAYLISTS,
                TvChannelTabKind.POSTS,
            ),
            resolved.map { it.first },
        )
        assertEquals("tok-videos", resolved[0].second?.params)
        assertNull(resolved[1].second)
        assertNull(resolved[2].second)
        assertEquals("tok-playlists", resolved[3].second?.params)
        assertEquals("tok-posts", resolved[4].second?.params)
    }

    @Test fun channelStatsLineAndSortChipToggleWork() {
        val full = Channel(id = "c1", title = "Pluto", subscribersText = "10K subscribers", videosText = "42 videos")
        assertEquals("10K subscribers · 42 videos", TvChannelLogic.channelStatsLine(full))

        val handleOnly = Channel(id = "c2", title = "Pluto", handle = "@pluto")
        assertEquals("@pluto", TvChannelLogic.channelStatsLine(handleOnly))
        assertNull(TvChannelLogic.channelStatsLine(Channel(id = "c3", title = "Empty")))

        val chips = listOf(
            Chip(title = "Latest", token = "tok-latest", selected = true),
            Chip(title = "Popular", token = "tok-popular", selected = false),
        )
        assertEquals("Latest", TvChannelLogic.channelSortLabel(chips, selectedSort = null))
        assertEquals("Popular videos", TvChannelLogic.channelSortLabel(chips, selectedSort = "Popular"))
        assertEquals("tok-popular", TvChannelLogic.findToggleSortChip(chips, selectedSort = "Latest")?.token)
        assertEquals("tok-latest", TvChannelLogic.findToggleSortChip(chips, selectedSort = "Popular")?.token)
    }

    @Test fun channelFeedToRowsHandlesServerTabsAndFallbackFiltering() {
        val video = Video(id = "v1", title = "Video")
        val short = Video(id = "s1", title = "Short", isShort = true)
        val live = Video(id = "l1", title = "Live", isLive = true)
        val playlist = Playlist(id = "pl1", title = "List")
        val mix = Playlist(id = "RD1", title = "Mix", isMix = true)
        val post = Post(id = "p1", title = "Hello")
        val feed = Feed(
            shelves = listOf(
                Shelf(kind = ShelfKind.FEED, items = listOf(video, short, live, playlist, mix, post)),
            ),
        )

        val serverRows = TvChannelLogic.channelFeedToRows(feed, "ch", TvChannelTabKind.PLAYLISTS, hasServerTab = true)
        assertTrue(serverRows.any { it is TvFeedRow.Posts })
        assertTrue(serverRows.any { it is TvFeedRow.Playlists && it.items.map { p -> p.id } == listOf("pl1") })
        assertTrue(serverRows.any { it is TvFeedRow.Videos && it.items.size == 3 })

        val fallbackVideos = TvChannelLogic.channelFeedToRows(feed, "ch", TvChannelTabKind.VIDEOS, hasServerTab = false)
        assertEquals(listOf("v1"), (fallbackVideos.single() as TvFeedRow.Videos).items.map { it.id })

        val fallbackShorts = TvChannelLogic.channelFeedToRows(feed, "ch", TvChannelTabKind.SHORTS, hasServerTab = false)
        assertEquals(listOf("s1"), (fallbackShorts.single() as TvFeedRow.Videos).items.map { it.id })

        val fallbackLive = TvChannelLogic.channelFeedToRows(feed, "ch", TvChannelTabKind.LIVE, hasServerTab = false)
        assertEquals(listOf("l1"), (fallbackLive.single() as TvFeedRow.Videos).items.map { it.id })

        val fallbackPosts = TvChannelLogic.channelFeedToRows(feed, "ch", TvChannelTabKind.POSTS, hasServerTab = false)
        assertEquals(listOf("p1"), (fallbackPosts.single() as TvFeedRow.Posts).items.map { it.id })
    }

    @Test fun channelBackActionClosesSearchBeforeExiting() {
        assertEquals(TvChannelBackAction.CLOSE_SEARCH, TvChannelLogic.resolveBack(searchOpen = true))
        assertEquals(TvChannelBackAction.EXIT, TvChannelLogic.resolveBack(searchOpen = false))
    }

    @Test fun searchFiltersCountsAndHeaderLabelsWorkCorrectly() {
        val feed = Feed(
            shelves = listOf(
                Shelf(
                    kind = ShelfKind.FEED,
                    items = listOf(
                        Video(id = "v1", title = "Normal"),
                        Video(id = "s1", title = "Short", isShort = true),
                        Video(id = "l1", title = "Live", isLive = true),
                        Channel(id = "c1", title = "Creator"),
                        Playlist(id = "p1", title = "Playlist"),
                    ),
                ),
            ),
        )
        val all = feedToSearchSections(feed)
        assertEquals(5, all.totalCount)
        assertEquals(listOf("v1", "l1"), filterSearchSections(all, TvSearchFilter.VIDEOS).videos.map { it.id })
        assertEquals(listOf("s1"), filterSearchSections(all, TvSearchFilter.SHORTS).videos.map { it.id })
        assertEquals(listOf("l1"), filterSearchSections(all, TvSearchFilter.LIVE).videos.map { it.id })
        assertTrue(filterSearchSections(all, TvSearchFilter.SHORTS).channels.isEmpty())
        assertTrue(filterSearchSections(all, TvSearchFilter.LIVE).playlists.isEmpty())

        assertEquals("Trending on Pluto", searchHeaderLabel(hasSubmittedQuery = false, count = 5))
        assertEquals("1 result", searchHeaderLabel(hasSubmittedQuery = true, count = 1))
        assertEquals("5 results", searchHeaderLabel(hasSubmittedQuery = true, count = 5))
    }
}
