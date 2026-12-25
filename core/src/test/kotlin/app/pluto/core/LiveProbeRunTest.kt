package app.pluto.core

import kotlin.test.BeforeTest
import kotlin.test.Test

/**
 * One-off diagnostic: runs the live and normal-stream probes on CI without
 * needing a workflow change. Remove this class after reading the result.
 */
class LiveProbeRunTest {
    @BeforeTest fun props() {
        System.setProperty("oriel.live", "true")
        System.setProperty("oriel.probe", "true")
        System.setProperty("oriel.ids", "jfKfPfyJRdk,ChiLwLSig0s")
        System.setProperty("oriel.streams", "jfKfPfyJRdk@720,ChiLwLSig0s@720")
    }

    @Test fun hls() = HlsProbeTest().probe()

    @Test fun rawClients() = PlayerProbeTest().probe()

    @Test fun resolver() = StreamDebugTest().debug()
}
