package app.pluto.core

import app.pluto.core.json.at
import app.pluto.core.json.string
import com.metrolist.innertubex.models.YouTubeClient
import io.ktor.client.statement.bodyAsText
import java.net.URI
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json

/** A live stream's HLS manifest and the user agent its playlists and segments need. */
data class LiveManifest(val url: String, val userAgent: String)

private val liveClients = listOf(YouTubeClient.VISIONOS, YouTubeClient.ANDROID_VR_1_65_10)
private const val LIVE_CLIENT_TIMEOUT_MS = 12_000L

/**
 * The HLS manifest for a live stream, asked directly from the clients that
 * returned a working manifest and segments without a token on a phone network:
 * visionOS first, then Android VR. Null when neither answers with a live HLS
 * manifest, so the caller can fall back to normal stream extraction.
 *
 * Not cached: a live manifest is fetched when playback prepares, and a retry
 * must get a fresh URL rather than replay a refused one.
 */
suspend fun YouTube.liveManifest(videoId: String): LiveManifest? {
    ensureVisitorData()
    for (client in liveClients) {
        val root = withTimeoutOrNull(LIVE_CLIENT_TIMEOUT_MS) {
            runCatching {
                val response = innerTube.player(client, videoId)
                Json.parseToJsonElement(response.bodyAsText())
            }.getOrNull()
        } ?: continue
        if (root.at("playabilityStatus", "status").string != "OK") continue
        if (root.at("videoDetails", "isLive").string != "true") continue
        val url = root.at("streamingData", "hlsManifestUrl").string ?: continue
        if (!isYouTubeManifest(url)) continue
        return LiveManifest(url, client.userAgent)
    }
    return null
}

/** Only an HTTPS manifest on YouTube's media hosts may be opened. */
internal fun isYouTubeManifest(url: String): Boolean {
    val parsed = runCatching { URI(url) }.getOrNull() ?: return false
    val host = parsed.host?.lowercase() ?: return false
    if (!parsed.scheme.equals("https", ignoreCase = true) || parsed.userInfo != null) return false
    if (parsed.port != -1 && parsed.port != 443) return false
    return host == "googlevideo.com" || host.endsWith(".googlevideo.com") ||
        host == "youtube.com" || host.endsWith(".youtube.com")
}
