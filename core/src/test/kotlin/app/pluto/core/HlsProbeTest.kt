package app.pluto.core

import app.pluto.core.json.at
import app.pluto.core.json.string
import com.metrolist.innertubex.models.YouTubeClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test

/**
 * Research probe, not a regression test: what HLS master playlist each client
 * returns, and whether its variants and segments actually download. Handles
 * both normal videos (master with variants) and live streams (media playlist
 * directly). Opt in with -Pprobe=true; -Pids=a,b.
 */
class HlsProbeTest {
    @Test fun probe() = runBlocking {
        assumeProbe()
        val yt = YouTube().apply { setLocale("US", "en") }
        val ids = (System.getProperty("oriel.ids") ?: "dQw4w9WgXcQ").split(",")
        val clients = mapOf(
            "IOS" to YouTubeClient.IOS,
            "VISIONOS" to YouTubeClient.VISIONOS,
            "IPADOS" to YouTubeClient.IPADOS,
            "TVHTML5" to YouTubeClient.TVHTML5,
            "TV_SIMPLY" to YouTubeClient.TVHTML5_SIMPLY,
            "ANDROID_VR" to YouTubeClient.ANDROID_VR_1_65_10,
            "ANDROID_VR_NO_AUTH" to YouTubeClient.ANDROID_VR_NO_AUTH,
            "WEB_EMBEDDED" to YouTubeClient.WEB_EMBEDDED_PLAYER,
            "WEB" to YouTubeClient.WEB,
            "MWEB" to YouTubeClient.MWEB,
            "WEB_SAFARI" to YouTubeClient.WEB_SAFARI,
        )
        for (id in ids) for ((name, client) in clients) {
            runCatching {
                val root = yt.rawPlayer(client, id)
                val status = root.at("playabilityStatus", "status").string
                val reason = root.at("playabilityStatus", "reason").string
                val live = root.at("videoDetails", "isLive").string == "true"
                val master = root.at("streamingData", "hlsManifestUrl").string
                val sabr = root.at("streamingData", "serverAbrStreamingUrl").string
                println("HLS $id $name: status=$status${reason?.let { " ($it)" } ?: ""} live=$live master=${master != null} sabr=${sabr != null}")
                if (master == null) return@runCatching
                val ua = client.userAgent
                val masterText = withTimeout(20_000) {
                    yt.http.get(master) { header("User-Agent", ua) }.bodyAsText()
                }
                val lines = masterText.lines()
                val variants = lines.filter { it.startsWith("#EXT-X-STREAM-INF") }
                val segments = lines.count { it.startsWith("#EXTINF") }
                val type = lines.firstOrNull { it.startsWith("#EXT-X-PLAYLIST-TYPE") }
                println("  MASTER variants=${variants.size} segments=$segments $type")
                variants.forEach { v ->
                    val res = Regex("RESOLUTION=([0-9x]+)").find(v)?.groupValues?.get(1)
                    val bw = Regex("BANDWIDTH=([0-9]+)").find(v)?.groupValues?.get(1)
                    val codecs = Regex("CODECS=\"([^\"]+)\"").find(v)?.groupValues?.get(1)
                    val fps = Regex("FRAME-RATE=([0-9.]+)").find(v)?.groupValues?.get(1)
                    println("  VARIANT $res bw=$bw fps=$fps codecs=$codecs")
                }
                println("  MEDIA ${lines.count { it.startsWith("#EXT-X-MEDIA") }} audio renditions")

                val mediaUri = lines.indexOfFirst { it.startsWith("#EXT-X-STREAM-INF") }.takeIf { it >= 0 }?.let { lines[it + 1] }
                val mediaText = if (mediaUri != null) {
                    val media = withTimeout(20_000) {
                        yt.http.get(mediaUri) { header("User-Agent", ua) }
                    }
                    val text = media.bodyAsText()
                    println("  VARIANT_PLAYLIST status=${media.status.value} segments=${text.lines().count { it.startsWith("#EXTINF") }} type=${text.lines().firstOrNull { it.startsWith("#EXT-X-PLAYLIST-TYPE") }}")
                    text
                } else masterText

                val playlistLines = mediaText.lines()
                // A live playlist drops old segments; use the newest one. VOD uses the first.
                val segmentUris = playlistLines.filter { it.isNotBlank() && !it.startsWith("#") }
                val seg = (if (live) segmentUris.lastOrNull() else segmentUris.firstOrNull()) ?: return@runCatching
                val started = System.currentTimeMillis()
                val r = withTimeout(20_000) {
                    yt.http.get(seg) { header("User-Agent", ua) }
                }
                val bytes = r.readRawBytes().size
                println("  SEGMENT status=${r.status.value} bytes=$bytes in ${System.currentTimeMillis() - started} ms")
            }.onFailure { println("HLS $id $name: ERR ${it.javaClass.simpleName}: ${it.message?.take(160)}") }
        }
    }
}
