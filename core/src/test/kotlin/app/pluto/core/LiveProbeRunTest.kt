package app.pluto.core

import app.pluto.core.model.Video
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

/**
 * One-off diagnostic: runs the live and normal-stream probes on CI against
 * the first currently-live item in YouTube's Live topic. Remove this class
 * after reading the result.
 */
class LiveProbeRunTest {
    private val liveId: String = runBlocking {
        val yt = YouTube().apply { setLocale("US", "en") }
        val items = yt.topic(Topic.LIVE).items.filterIsInstance<Video>()
        items.take(5).forEach { println("LIVE_FEED ${it.id} live=${it.isLive} '${it.title}'") }
        items.firstOrNull { it.isLive }?.id ?: error("no live video in Topic.LIVE")
    }

    @BeforeTest fun props() {
        println("LIVE_PROBE_ID $liveId")
        System.setProperty("oriel.live", "true")
        System.setProperty("oriel.probe", "true")
        System.setProperty("oriel.ids", "$liveId,ChiLwLSig0s")
        System.setProperty("oriel.streams", "$liveId@720,ChiLwLSig0s@720")
    }

    @AfterTest fun restore() {
        listOf("oriel.live", "oriel.probe", "oriel.ids", "oriel.streams").forEach(System::clearProperty)
    }

    @Test fun hls() = HlsProbeTest().probe()

    @Test fun rawClients() = PlayerProbeTest().probe()

    @Test fun resolver() = StreamDebugTest().debug()
}
