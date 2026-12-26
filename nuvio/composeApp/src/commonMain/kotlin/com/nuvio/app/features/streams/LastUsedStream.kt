package com.nuvio.app.features.streams

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.serialization.Serializable

@Serializable
data class LastUsedLink(
    val addonId: String = "",
    val addonName: String = "",
    val sourceName: String = "",
    val streamName: String = "",
    val streamDescription: String? = null,
    val url: String? = null,
    val infoHash: String? = null,
    val videoHash: String? = null,
    val videoSize: Long? = null,
    val filename: String? = null,
    val lastUsedAtMs: Long = 0L,
)

@Serializable
data class LastUsedShow(
    val addonId: String = "",
    val addonName: String = "",
    val sourceName: String = "",
    val lastUsedAtMs: Long = 0L,
)

data class LastUsedSource(
    val addonId: String = "",
    val addonName: String = "",
    val sourceName: String = "",
)

data class LastUsedStreamPreference(
    val source: LastUsedSource? = null,
    val link: LastUsedLink? = null,
)

internal val LocalLastUsedStreamPreference = staticCompositionLocalOf { LastUsedStreamPreference() }

@Composable
internal fun rememberLastUsedStreamPreference(
    type: String,
    videoId: String,
    parentMetaId: String?,
    season: Int?,
    episode: Int?,
): LastUsedStreamPreference {
    val revision by LastUsedStreamRepository.revision.collectAsStateWithLifecycle()
    val showKey = remember(type, videoId, parentMetaId) {
        LastUsedStreamSelector.showKey(type, videoId, parentMetaId)
    }
    val linkKey = remember(type, videoId, parentMetaId, season, episode) {
        LastUsedStreamSelector.linkKey(type, videoId, parentMetaId, season, episode)
    }
    return remember(revision, showKey, linkKey) {
        LastUsedStreamRepository.preferenceFor(showKey, linkKey)
    }
}

/**
 * Rules for the last used stream shown in a title's stream list.
 *
 * A saved link is tagged and moved first inside its source, the source's card is moved first
 * inside its addon group, and the addon group is moved to the top of the list. When the current
 * episode has no saved link, the show's preferred source still goes to the top. Everything else
 * keeps Nuvio's normal addon and alphabetical source order.
 */
object LastUsedStreamSelector {
    const val TTL_MS: Long = 15L * 24L * 60L * 60L * 1000L

    fun showKey(type: String, videoId: String, parentMetaId: String?): String {
        val normalizedType = type.trim().lowercase()
        val base = parentMetaId?.trim()?.takeIf { it.isNotEmpty() } ?: videoId.trim()
        return "$normalizedType|$base"
    }

    fun linkKey(
        type: String,
        videoId: String,
        parentMetaId: String?,
        season: Int?,
        episode: Int?,
    ): String {
        val normalizedType = type.trim().lowercase()
        val parent = parentMetaId?.trim()?.takeIf { it.isNotEmpty() }
        return if (parent != null && season != null && episode != null) {
            "$normalizedType|$parent|s$season|e$episode"
        } else {
            "${showKey(type, videoId, parentMetaId)}|${videoId.trim()}"
        }
    }

    fun isFresh(lastUsedAtMs: Long, nowMs: Long): Boolean =
        lastUsedAtMs > 0L && nowMs - lastUsedAtMs < TTL_MS

    fun sourceOf(stream: StreamItem): LastUsedSource = LastUsedSource(
        addonId = stream.addonId.trim(),
        addonName = stream.addonName.trim(),
        sourceName = sourceNameOf(stream),
    )

    fun sourceNameOf(stream: StreamItem): String =
        stream.sourceName?.trim()?.takeIf { it.isNotEmpty() } ?: stream.addonName.trim()

    fun matchesGroup(group: AddonStreamGroup, source: LastUsedSource?): Boolean {
        if (source == null) return false
        return if (source.addonId.isNotEmpty() && group.addonId.isNotBlank()) {
            source.addonId == group.addonId.trim()
        } else {
            normalize(source.addonName) == normalize(group.addonName)
        }
    }

    fun matchesStreamSource(stream: StreamItem, source: LastUsedSource?): Boolean {
        if (source == null) return false
        if (source.addonId.isNotEmpty() && stream.addonId.isNotBlank()) {
            if (source.addonId != stream.addonId.trim()) return false
        } else if (normalize(source.addonName) != normalize(stream.addonName)) {
            return false
        }
        val wantedSource = source.sourceName.ifBlank { source.addonName }
        return normalize(wantedSource) == normalize(sourceNameOf(stream))
    }

    fun sourceNameMatches(sourceName: String, source: LastUsedSource?): Boolean {
        if (source == null) return false
        val wantedSource = source.sourceName.ifBlank { source.addonName }
        return normalize(sourceName) == normalize(wantedSource)
    }

    fun preferredSourceForGroup(
        group: AddonStreamGroup,
        preference: LastUsedStreamPreference,
    ): LastUsedSource? = preference.source?.takeIf { matchesGroup(group, it) }

    fun orderGroups(
        groups: List<AddonStreamGroup>,
        preference: LastUsedStreamPreference,
    ): List<AddonStreamGroup> {
        val source = preference.source ?: return groups
        val preferredIndex = groups.indexOfFirst { matchesGroup(it, source) }
        if (preferredIndex <= 0) return groups
        val preferredGroup = groups[preferredIndex]
        return buildList(groups.size) {
            add(preferredGroup)
            groups.forEachIndexed { index, group ->
                if (index != preferredIndex) add(group)
            }
        }
    }

    fun orderStreamsForSource(
        streams: List<StreamItem>,
        group: AddonStreamGroup,
        sourceName: String,
        preference: LastUsedStreamPreference,
    ): List<StreamItem> {
        val source = preference.source ?: return streams
        if (!matchesGroup(group, source) || !sourceNameMatches(sourceName, source)) return streams
        val link = preference.link ?: return streams
        val matchIndex = streams.indexOfFirst { matches(it, link) }
        if (matchIndex <= 0) return streams
        return buildList(streams.size) {
            add(streams[matchIndex])
            streams.forEachIndexed { index, stream ->
                if (index != matchIndex) add(stream)
            }
        }
    }

    fun taggedStream(
        streams: List<StreamItem>,
        group: AddonStreamGroup,
        sourceName: String,
        preference: LastUsedStreamPreference,
    ): StreamItem? {
        val source = preference.source ?: return null
        val link = preference.link ?: return null
        if (!matchesGroup(group, source) || !sourceNameMatches(sourceName, source)) return null
        return streams.firstOrNull { matches(it, link) }
    }

    fun orderFlatStreams(
        streams: List<StreamItem>,
        preference: LastUsedStreamPreference,
    ): List<StreamItem> {
        val source = preference.source ?: return streams
        val matchingSource = streams.filter { matchesStreamSource(it, source) }
        if (matchingSource.isEmpty()) return streams
        val rest = streams.filterNot { matchesStreamSource(it, source) }
        val link = preference.link
        val orderedSource = if (link != null) {
            val matchIndex = matchingSource.indexOfFirst { matches(it, link) }
            if (matchIndex > 0) {
                buildList(matchingSource.size) {
                    add(matchingSource[matchIndex])
                    matchingSource.forEachIndexed { index, stream ->
                        if (index != matchIndex) add(stream)
                    }
                }
            } else {
                matchingSource
            }
        } else {
            matchingSource
        }
        return orderedSource + rest
    }

    fun taggedFlatStream(
        streams: List<StreamItem>,
        preference: LastUsedStreamPreference,
    ): StreamItem? {
        val source = preference.source ?: return null
        val link = preference.link ?: return null
        return streams.firstOrNull { matchesStreamSource(it, source) && matches(it, link) }
    }

    fun matches(stream: StreamItem, link: LastUsedLink?): Boolean {
        if (link == null) return false
        val storedInfoHash = link.infoHash?.trim()?.takeIf { it.isNotEmpty() }
        if (storedInfoHash != null) {
            return stream.p2pInfoHash.equals(storedInfoHash, ignoreCase = true)
        }
        val storedUrl = link.url?.trim()?.takeIf { it.isNotEmpty() }
        if (storedUrl != null && stream.url?.trim() == storedUrl) return true
        val storedVideoHash = link.videoHash?.trim()?.takeIf { it.isNotEmpty() }
        if (storedVideoHash != null && stream.behaviorHints.videoHash == storedVideoHash) return true
        if (normalize(link.streamName) != normalize(stream.streamLabel)) return false
        if (!link.filename.isNullOrBlank() && link.filename != stream.behaviorHints.filename) return false
        if (link.videoSize != null && link.videoSize != stream.behaviorHints.videoSize) return false
        if (!link.streamDescription.isNullOrBlank() &&
            normalize(link.streamDescription) != normalize(stream.streamSubtitle.orEmpty())
        ) {
            return false
        }
        return true
    }

    private fun normalize(value: String): String =
        value.trim().lowercase().replace(Regex("\\s+"), " ")
}
