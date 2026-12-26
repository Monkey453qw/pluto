package com.nuvio.app.features.streams

import com.nuvio.app.core.storage.ProfileScopedKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class LastUsedStreamPayload(
    val links: Map<String, LastUsedLink> = emptyMap(),
    val shows: Map<String, LastUsedShow> = emptyMap(),
)

/**
 * Keeps which source and exact link was last played, per profile, so the next visit to a title
 * puts that source group first and tags the exact link. Choices older than 15 days are ignored
 * at read time and pruned on the next play.
 */
object LastUsedStreamRepository {
    private const val PAYLOAD_KEY = "last_used_stream_payload"
    private const val MAX_LINKS = 300
    private const val MAX_SHOWS = 150

    private val json = Json { ignoreUnknownKeys = true }

    private var loadedStorageKey: String? = null
    private var payload = LastUsedStreamPayload()

    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    fun preferenceFor(
        showKey: String,
        linkKey: String,
        nowMs: Long = epochMs(),
    ): LastUsedStreamPreference {
        val current = currentPayload()
        val show = current.shows[showKey]
            ?.takeIf { LastUsedStreamSelector.isFresh(it.lastUsedAtMs, nowMs) }
        val link = current.links[linkKey]
            ?.takeIf { LastUsedStreamSelector.isFresh(it.lastUsedAtMs, nowMs) }
        val source = link?.let { LastUsedSource(it.addonId, it.addonName, it.sourceName) }
            ?: show?.let { LastUsedSource(it.addonId, it.addonName, it.sourceName) }
        return LastUsedStreamPreference(source = source, link = link)
    }

    fun record(
        stream: StreamItem,
        type: String,
        videoId: String,
        parentMetaId: String? = null,
        season: Int? = null,
        episode: Int? = null,
        nowMs: Long = epochMs(),
    ) {
        if (videoId.isBlank()) return
        val current = currentPayload()
        val showKey = LastUsedStreamSelector.showKey(type, videoId, parentMetaId)
        val linkKey = LastUsedStreamSelector.linkKey(type, videoId, parentMetaId, season, episode)
        val source = LastUsedStreamSelector.sourceOf(stream)
        val freshLinks = current.links.filterValues {
            LastUsedStreamSelector.isFresh(it.lastUsedAtMs, nowMs)
        }
        val freshShows = current.shows.filterValues {
            LastUsedStreamSelector.isFresh(it.lastUsedAtMs, nowMs)
        }
        val updatedLink = LastUsedLink(
            addonId = source.addonId,
            addonName = source.addonName,
            sourceName = source.sourceName,
            streamName = stream.streamLabel,
            streamDescription = stream.streamSubtitle,
            url = stream.url?.trim()?.takeIf { it.isNotEmpty() },
            infoHash = stream.p2pInfoHash ?: stream.infoHash?.trim()?.takeIf { it.isNotEmpty() },
            videoHash = stream.behaviorHints.videoHash,
            videoSize = stream.behaviorHints.videoSize,
            filename = stream.behaviorHints.filename,
            lastUsedAtMs = nowMs,
        )
        val updatedShow = LastUsedShow(
            addonId = source.addonId,
            addonName = source.addonName,
            sourceName = source.sourceName,
            lastUsedAtMs = nowMs,
        )
        val links = (freshLinks + (linkKey to updatedLink))
            .entries
            .sortedByDescending { it.value.lastUsedAtMs }
            .take(MAX_LINKS)
            .associate { it.key to it.value }
        val shows = (freshShows + (showKey to updatedShow))
            .entries
            .sortedByDescending { it.value.lastUsedAtMs }
            .take(MAX_SHOWS)
            .associate { it.key to it.value }
        persist(LastUsedStreamPayload(links = links, shows = shows))
    }

    private fun currentPayload(): LastUsedStreamPayload {
        val storageKey = ProfileScopedKey.of(PAYLOAD_KEY)
        if (storageKey != loadedStorageKey) {
            loadedStorageKey = storageKey
            payload = runCatching {
                LastUsedStreamStorage.loadPayload()
                    ?.let { json.decodeFromString(LastUsedStreamPayload.serializer(), it) }
            }.getOrNull() ?: LastUsedStreamPayload()
        }
        return payload
    }

    private fun persist(updated: LastUsedStreamPayload) {
        payload = updated
        runCatching {
            LastUsedStreamStorage.savePayload(
                json.encodeToString(LastUsedStreamPayload.serializer(), updated),
            )
        }
        _revision.value = _revision.value + 1L
    }
}
