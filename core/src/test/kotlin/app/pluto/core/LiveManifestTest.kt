package app.pluto.core

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LiveManifestTest {
    @Test fun acceptsOnlyYouTubeHttpsManifests() {
        assertTrue(isYouTubeManifest("https://manifest.googlevideo.com/api/manifest/hls_variant/playlist/index.m3u8"))
        assertTrue(isYouTubeManifest("https://www.youtube.com/live.m3u8"))
        assertFalse(isYouTubeManifest("http://manifest.googlevideo.com/api/manifest/hls_variant/playlist/index.m3u8"))
        assertFalse(isYouTubeManifest("https://manifest.googlevideo.com.evil.example/live.m3u8"))
        assertFalse(isYouTubeManifest("https://user" + "@" + "www.youtube.com/live.m3u8"))
    }
}
