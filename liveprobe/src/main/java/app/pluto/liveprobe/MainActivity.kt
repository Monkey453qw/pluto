package app.pluto.liveprobe

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import app.pluto.core.Topic
import app.pluto.core.YouTube
import app.pluto.core.json.arr
import app.pluto.core.json.at
import app.pluto.core.json.string
import app.pluto.core.model.Video
import app.pluto.core.stream.StreamQuality
import app.pluto.core.stream.StreamRequest
import app.pluto.core.stream.StreamResolver
import com.metrolist.innertubex.models.YouTubeClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var output: TextView
    private val buffer = StringBuilder()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 48, 32, 32)
        }
        val title = TextView(this).apply {
            text = "Pluto live probe"
            textSize = 22f
            setTypeface(typeface, Typeface.BOLD)
        }
        status = TextView(this).apply {
            text = "Starting..."
            textSize = 14f
            setPadding(0, 12, 0, 12)
        }
        val runButton = Button(this).apply {
            text = "Run again"
            setOnClickListener { runProbe() }
        }
        val copyButton = Button(this).apply {
            text = "Copy results"
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Pluto live probe", buffer.toString()))
                status.text = "Copied."
            }
        }
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(runButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(copyButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        output = TextView(this).apply {
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(0, 16, 0, 16)
        }
        val scroll = ScrollView(this).apply {
            addView(output)
        }
        root.addView(title)
        root.addView(status)
        root.addView(buttons)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        runProbe()
    }

    private fun runProbe() {
        status.text = "Running. This can take about a minute..."
        buffer.clear()
        output.text = ""
        Thread {
            val result = runCatching { runBlocking { probe() } }.getOrElse { "PROBE ERROR ${it.javaClass.simpleName}: ${it.message}" }
            runOnUiThread {
                buffer.setLength(0)
                buffer.append(result)
                output.text = result
                status.text = "Done. Use Copy results and send it here."
            }
        }.start()
    }

    private suspend fun probe(): String {
        val text = StringBuilder()
        fun line(message: String) {
            text.appendLine(message)
            runOnUiThread {
                buffer.appendLine(message)
                output.text = buffer.toString()
            }
        }
        line("Pluto live probe")
        line("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        val yt = YouTube().apply { setLocale("US", "en") }
        runCatching { yt.ensureVisitorData() }

        val liveItems = runCatching { yt.topic(Topic.LIVE).items.filterIsInstance<Video>().filter { it.isLive } }
        val lives = liveItems.getOrElse {
            line("LIVE_FEED ERROR ${it.javaClass.simpleName}: ${it.message}")
            emptyList()
        }
        lives.take(5).forEach { line("LIVE_FEED ${it.id} '${it.title}'") }
        val liveId = lives.firstOrNull()?.id
        if (liveId == null) line("LIVE_FEED no live item found")
        val ids = listOfNotNull(liveId, "ChiLwLSig0s", "dQw4w9WgXcQ")
        line("TARGETS ${ids.joinToString(",")}")

        val clients = listOf(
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
        for (id in ids) {
            line("=== VIDEO $id ===")
            for ((name, client) in clients) {
                val raw = runCatching {
                    val response = yt.innerTube.player(client, id)
                    Json.parseToJsonElement(response.bodyAsText())
                }
                raw.onSuccess { root ->
                    val status = root.at("playabilityStatus", "status").string
                    val reason = root.at("playabilityStatus", "reason").string
                    val isLive = root.at("videoDetails", "isLive").string == "true"
                    val hls = root.at("streamingData", "hlsManifestUrl").string
                    val sabr = root.at("streamingData", "serverAbrStreamingUrl").string != null
                    val adaptive = root.at("streamingData", "adaptiveFormats").arr.size
                    val formats = root.at("streamingData", "formats").arr.size
                    line("CLIENT $id $name: status=${status ?: "?"} reason=${reason ?: ""} live=$isLive hls=${hls != null} sabr=$sabr adaptive=$adaptive formats=$formats")
                    if (hls != null) {
                        val check = runCatching { checkHls(yt, client, hls, isLive) }
                        check.onSuccess { line("  HLS $id $name: $it") }
                        check.onFailure { line("  HLS $id $name: ERR ${it.javaClass.simpleName}: ${it.message}") }
                    }
                }
                raw.onFailure { line("CLIENT $id $name: ERR ${it.javaClass.simpleName}: ${it.message}") }
            }
            val adaptive = runCatching { yt.adaptiveManifest(id) }
            adaptive.onSuccess { line("ADAPTIVE_MANIFEST $id: ${if (it == null) "null" else "present"}") }
            adaptive.onFailure { line("ADAPTIVE_MANIFEST $id: ERR ${it.javaClass.simpleName}: ${it.message}") }
        }

        val resolver = StreamResolver(yt)
        for (id in ids) {
            val result = runCatching { resolver.resolve(StreamRequest(id, StreamQuality.HIGH, videoHeight = 720)) }
            result.onSuccess { line("RESOLVER $id: OK hls=${it.isHls} live=${it.isLive} heights=${it.availableHeights} video=${it.video?.height} client=${it.clientName}") }
            result.onFailure { line("RESOLVER $id: FAIL ${it.javaClass.simpleName}: ${it.message}") }
        }
        line("END")
        return text.toString()
    }

    private suspend fun checkHls(yt: YouTube, client: YouTubeClient, master: String, live: Boolean): String {
        val ua = client.userAgent
        val masterText = withTimeout(20_000) {
            yt.http.get(master) { header("User-Agent", ua) }.bodyAsText()
        }
        val lines = masterText.lines()
        val variantCount = lines.count { it.startsWith("#EXT-X-STREAM-INF") }
        val out = StringBuilder("master variants=$variantCount segments=${lines.count { it.startsWith("#EXTINF") }}")
        val mediaUri = lines.indexOfFirst { it.startsWith("#EXT-X-STREAM-INF") }.takeIf { it >= 0 }?.let { lines.getOrNull(it + 1) }
        val mediaText = if (mediaUri != null) {
            val media = withTimeout(20_000) { yt.http.get(mediaUri) { header("User-Agent", ua) } }
            val body = media.bodyAsText()
            out.append(" variantStatus=${media.status.value} variantSegments=${body.lines().count { it.startsWith("#EXTINF") }}")
            body
        } else {
            masterText
        }
        val uris = mediaText.lines().filter { it.isNotBlank() && !it.startsWith("#") }
        val segment = (if (live) uris.lastOrNull() else uris.firstOrNull()) ?: return out.append(" noSegment").toString()
        val response = withTimeout(20_000) {
            yt.http.get(segment) { header("User-Agent", ua) }
        }
        val bytes = response.readRawBytes().size
        return out.append(" segmentStatus=${response.status.value} segmentBytes=$bytes").toString()
    }
}
