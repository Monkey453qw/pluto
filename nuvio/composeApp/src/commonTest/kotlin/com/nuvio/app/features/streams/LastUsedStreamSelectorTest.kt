package com.nuvio.app.features.streams

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class LastUsedStreamSelectorTest {

    @Test
    fun `keys separate show preference from each episode link`() {
        val show = LastUsedStreamSelector.showKey("series", "ep-3", "tt100")
        val ep1 = LastUsedStreamSelector.linkKey("series", "ep-1", "tt100", 1, 1)
        val ep2 = LastUsedStreamSelector.linkKey("series", "ep-2", "tt100", 1, 2)
        val movie = LastUsedStreamSelector.linkKey("movie", "tt200", "tt200", null, null)

        assertEquals("series|tt100", show)
        assertEquals("series|tt100|s1|e1", ep1)
        assertEquals("series|tt100|s1|e2", ep2)
        assertEquals("movie|tt200|tt200", movie)
        assertTrue(ep1 != ep2)
    }

    @Test
    fun `choice expires exactly fifteen days after it was last played`() {
        val now = 1_800_000_000_000L
        val ttl = LastUsedStreamSelector.TTL_MS

        assertTrue(LastUsedStreamSelector.isFresh(now, now))
        assertTrue(LastUsedStreamSelector.isFresh(now - ttl + 1, now))
        assertFalse(LastUsedStreamSelector.isFresh(now - ttl, now))
        assertFalse(LastUsedStreamSelector.isFresh(now - ttl - 1, now))
        assertFalse(LastUsedStreamSelector.isFresh(0L, now))
    }

    @Test
    fun `preferred addon group moves to top and other groups keep order`() {
        val a = group("addon:a", "Addon A", listOf(stream("Addon A", "Source A", "Link A")))
        val b = group("addon:b", "Addon B", listOf(stream("Addon B", "Source B", "Link B")))
        val c = group("addon:c", "Addon C", listOf(stream("Addon C", "Source C", "Link C")))
        val preference = LastUsedStreamPreference(
            source = LastUsedSource("addon:c", "Addon C", "Source C"),
        )

        val ordered = LastUsedStreamSelector.orderGroups(listOf(a, b, c), preference)

        assertEquals(listOf("addon:c", "addon:a", "addon:b"), ordered.map { it.addonId })
    }

    @Test
    fun `preferred source goes first inside its addon and keeps alphabetical order for the rest`() {
        val zebra = stream("Addon A", "Zebra", "Zebra link")
        val alpha = stream("Addon A", "Alpha", "Alpha link")
        val beta = stream("Addon A", "Beta", "Beta link")
        val group = group("addon:a", "Addon A", listOf(alpha, beta, zebra))
        val preference = LastUsedStreamPreference(
            source = LastUsedSource("addon:a", "Addon A", "Zebra"),
            link = link(zebra),
        )

        val preferred = LastUsedStreamSelector.preferredSourceForGroup(group, preference)
        assertEquals("Zebra", preferred?.sourceName)
        assertTrue(LastUsedStreamSelector.sourceNameMatches("Zebra", preferred))
        assertFalse(LastUsedStreamSelector.sourceNameMatches("Alpha", preferred))
    }

    @Test
    fun `saved link moves first inside its source and is tagged`() {
        val first = stream("Addon A", "Source A", "Other 1080p", url = "https://cdn/other")
        val saved = stream("Addon A", "Source A", "Saved 1080p", url = "https://cdn/saved")
        val third = stream("Addon A", "Source A", "Third 720p", url = "https://cdn/third")
        val group = group("addon:a", "Addon A", listOf(first, saved, third))
        val preference = LastUsedStreamPreference(
            source = LastUsedSource("addon:a", "Addon A", "Source A"),
            link = link(saved),
        )

        val ordered = LastUsedStreamSelector.orderStreamsForSource(
            streams = group.streams,
            group = group,
            sourceName = "Source A",
            preference = preference,
        )

        assertSame(saved, ordered.first())
        assertEquals(listOf(saved, first, third), ordered)
        assertSame(saved, LastUsedStreamSelector.taggedStream(ordered, group, "Source A", preference))
    }

    @Test
    fun `show source still moves first when this episode has no saved link`() {
        val other = stream("Addon A", "Other", "Other link")
        val preferred = stream("Addon A", "Preferred", "Current episode link")
        val group = group("addon:a", "Addon A", listOf(other, preferred))
        val preference = LastUsedStreamPreference(
            source = LastUsedSource("addon:a", "Addon A", "Preferred"),
            link = null,
        )

        val ordered = LastUsedStreamSelector.orderStreamsForSource(
            streams = group.streams,
            group = group,
            sourceName = "Preferred",
            preference = preference,
        )

        assertEquals(listOf(preferred, other), ordered)
        assertNull(LastUsedStreamSelector.taggedStream(ordered, group, "Preferred", preference))
    }

    @Test
    fun `saved link matches by hash, url or fallback fields`() {
        val byHash = stream(
            "Addon A", "Source A", "Hash link",
            infoHash = "ABCDEF0123456789ABCDEF0123456789ABCDEF01",
        )
        val hashLink = LastUsedLink(
            addonId = "addon:a",
            addonName = "Addon A",
            sourceName = "Source A",
            streamName = "Changed name",
            infoHash = "abcdef0123456789abcdef0123456789abcdef01",
            lastUsedAtMs = 10L,
        )
        assertTrue(LastUsedStreamSelector.matches(byHash, hashLink))

        val byUrl = stream("Addon A", "Source A", "Saved 1080p", url = "https://cdn/saved")
        val urlLink = LastUsedLink(
            addonId = "addon:a",
            addonName = "Addon A",
            sourceName = "Source A",
            streamName = "Old name",
            url = "https://cdn/saved",
            lastUsedAtMs = 10L,
        )
        assertTrue(LastUsedStreamSelector.matches(byUrl, urlLink))

        val sizedStream = StreamItem(
            name = "Saved 1080p",
            addonName = "Addon A",
            addonId = "addon:a",
            sourceName = "Source A",
            behaviorHints = StreamBehaviorHints(videoSize = 2L * 1024L * 1024L * 1024L),
        )
        val fallback = LastUsedLink(
            addonId = "addon:a",
            addonName = "Addon A",
            sourceName = "Source A",
            streamName = "Saved 1080p",
            videoSize = 2L * 1024L * 1024L * 1024L,
            lastUsedAtMs = 10L,
        )
        assertTrue(LastUsedStreamSelector.matches(sizedStream, fallback))
        assertFalse(
            LastUsedStreamSelector.matches(
                sizedStream,
                fallback.copy(videoSize = 1L * 1024L * 1024L * 1024L),
            ),
        )
    }

    @Test
    fun `flat player list puts preferred source and saved link first and tags it`() {
        val other = stream("Addon A", "Other", "Other link")
        val preferred = stream("Addon B", "Source B", "Saved link")
        val preferredOther = stream("Addon B", "Source B", "Another link")
        val preference = LastUsedStreamPreference(
            source = LastUsedSource("addon:b", "Addon B", "Source B"),
            link = link(preferred),
        )

        val ordered = LastUsedStreamSelector.orderFlatStreams(
            listOf(other, preferredOther, preferred),
            preference,
        )

        assertEquals(listOf(preferred, preferredOther, other), ordered)
        assertSame(preferred, LastUsedStreamSelector.taggedFlatStream(ordered, preference))
    }

    private fun group(addonId: String, addonName: String, streams: List<StreamItem>) =
        AddonStreamGroup(
            addonName = addonName,
            addonId = addonId,
            streams = streams,
        )

    private fun stream(
        addonName: String,
        sourceName: String,
        name: String,
        url: String? = null,
        infoHash: String? = null,
    ) = StreamItem(
        name = name,
        url = url,
        infoHash = infoHash,
        sourceName = sourceName,
        addonName = addonName,
        addonId = "addon:${addonName.lowercase().removePrefix("addon ")}",
    )

    private fun link(stream: StreamItem) = LastUsedLink(
        addonId = stream.addonId,
        addonName = stream.addonName,
        sourceName = stream.sourceName.orEmpty(),
        streamName = stream.streamLabel,
        url = stream.url,
        infoHash = stream.infoHash,
        lastUsedAtMs = 10L,
    )
}
