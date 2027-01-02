package app.pluto.playback

import android.content.Context
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import app.pluto.util.VideoCaps
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultAllocator
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter

/**
 * How Auto picks a rung, shared by the main player and Shorts.
 *
 * Media3's defaults start every session on a guess from the country (often 360p-720p on a
 * fast line) and climb only after ten seconds buffered. Here the first pick comes from
 * what this network actually measured last time (kept per Wi-Fi and per mobile), and a
 * higher rung is taken after five seconds in hand, so a video settles at its best within
 * moments rather than half a minute. One meter serves both players, so a Short's
 * measurement helps the next video and the other way round.
 */
@UnstableApi
class Abr(context: Context) {
    private val prefs = context.getSharedPreferences("abr", Context.MODE_PRIVATE)

    val meter: DefaultBandwidthMeter = DefaultBandwidthMeter.Builder(context).apply {
        val wifi = prefs.getLong(KEY_WIFI, DEFAULT_WIFI)
        val cell = prefs.getLong(KEY_CELL, DEFAULT_CELL)
        for (t in WIFI_TYPES) setInitialBitrateEstimate(t, wifi)
        for (t in CELL_TYPES) setInitialBitrateEstimate(t, cell)
        // A switch between Wi-Fi and mobile starts from that network's own estimate.
        setResetOnNetworkTypeChange(true)
    }.build()

    /**
     * Media3 adapts within one codec, and given H.264 and VP9 ladders that both stop at the
     * screen's height it takes H.264, which has more rungs. Where VP9 decodes in hardware it's
     * asked for first ([VideoCaps.hardwareVp9]). Above 1080p the ladder is VP9 alone, so a 1440p
     * or 4K screen gets it either way.
     */
    fun trackSelector(context: Context, preferVp9: Boolean = VideoCaps.hardwareVp9()): DefaultTrackSelector =
        DefaultTrackSelector(
            context,
            AdaptiveTrackSelection.Factory(
                /* minDurationForQualityIncreaseMs = */ 5_000,
                /* maxDurationForQualityDecreaseMs = */ 20_000,
                /* minDurationToRetainAfterDiscardMs = */ 20_000,
                /* bandwidthFraction = */ 0.8f,
            ),
        ).apply {
            if (preferVp9) setParameters(buildUponParameters().setPreferredVideoMimeTypes(MimeTypes.VIDEO_VP9, MimeTypes.VIDEO_H264))
        }

    /** Remembers this network's measured bandwidth for the next session's first pick. */
    fun save(metered: Boolean) {
        val estimate = meter.bitrateEstimate
        if (estimate <= 0) return
        // A little under what was measured: a first pick that stalls costs more than one a rung low.
        prefs.edit().putLong(if (metered) KEY_CELL else KEY_WIFI, (estimate * 0.85).toLong().coerceIn(MIN, MAX)).apply()
    }

    companion object {
        private const val KEY_WIFI = "wifi"
        private const val KEY_CELL = "cell"
        private const val DEFAULT_WIFI = 12_000_000L
        private const val DEFAULT_CELL = 5_000_000L
        private const val MIN = 200_000L
        private const val MAX = 80_000_000L
        private val WIFI_TYPES = intArrayOf(C.NETWORK_TYPE_WIFI, C.NETWORK_TYPE_ETHERNET, C.NETWORK_TYPE_OTHER, C.NETWORK_TYPE_UNKNOWN)
        private val CELL_TYPES = intArrayOf(C.NETWORK_TYPE_5G_SA, C.NETWORK_TYPE_5G_NSA, C.NETWORK_TYPE_4G, C.NETWORK_TYPE_3G, C.NETWORK_TYPE_2G, C.NETWORK_TYPE_CELLULAR_UNKNOWN)

        /**
         * Starts on 1.5 s, on 0.8 s when [brisk], on 0.35 s when [quick]; resumes after a stall on 3 s, buffers 90 s
         * ahead and more while the line fills faster than playback (see [QuickStart]), keeps 15 s behind for skip-back.
         */
        fun loadControl(quick: () -> Boolean = { false }, brisk: () -> Boolean = { false }): LoadControl = QuickStart(quick, brisk)
    }
}

/**
 * Over a fast line a third of a second is enough to start on: the rest arrives faster than it plays. A fast
 * answered line that is counted by the byte ([brisk]) starts on less than a second, so a mobile start is soon
 * without running the buffer dry the moment it plays.
 *
 * Ahead of the play position it holds 90 s, and grows while the line keeps filling faster than playback eats it:
 * 3 min at 1.3x real time, up to 8 min at 1.8x, so a dropped connection plays on from what is already in hand.
 * All of it stays within a share of the app heap, so a 4K stream fills less time than a small one.
 */
@UnstableApi
private class QuickStart(private val quick: () -> Boolean, private val brisk: () -> Boolean) : DefaultLoadControl(
    DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE),
    45_000, 45_000, BASE_MAX_MS, BASE_MAX_MS, 1_500, 1_500, 3_000, 3_000, C.LENGTH_UNSET, false, false, 15_000, true,
) {
    private val byteBudget = (Runtime.getRuntime().maxMemory() / 4).toInt().coerceIn(MIN_BUDGET_BYTES, MAX_BUDGET_BYTES)
    private var sampleAtMs = 0L
    private var sampleBufferedUs = 0L
    private var rate = 0f
    private var tier = 0

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean {
        if (parameters.rebuffering || parameters.targetLiveOffsetUs != C.TIME_UNSET) return super.shouldStartPlayback(parameters)
        val mark = when {
            quick() -> 350_000
            brisk() -> 800_000
            else -> return super.shouldStartPlayback(parameters)
        }
        return parameters.bufferedDurationUs >= mark * parameters.playbackSpeed || super.shouldStartPlayback(parameters)
    }

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        val bufferedUs = parameters.bufferedDurationUs
        if (bufferedUs >= ceilingUs() || getAllocator(parameters.playerId).totalBytesAllocated >= byteBudget) {
            // At the ceiling the line is idle, so what fills after this says nothing of its speed.
            sampleAtMs = 0L
            return false
        }
        measure(bufferedUs, parameters.playbackSpeed)
        return super.shouldContinueLoading(parameters) || bufferedUs < ceilingUs()
    }

    /** Media seconds gained per wall second, smoothed, so one slow chunk doesn't drop the ceiling. */
    private fun measure(bufferedUs: Long, playbackSpeed: Float) {
        val now = SystemClock.elapsedRealtime()
        if (sampleAtMs == 0L) {
            sampleAtMs = now
            sampleBufferedUs = bufferedUs
            return
        }
        val elapsedMs = now - sampleAtMs
        if (elapsedMs < SAMPLE_MS) return
        val seconds = elapsedMs / 1_000f
        val gained = (bufferedUs - sampleBufferedUs) / 1_000_000f + seconds * playbackSpeed
        rate = if (rate == 0f) gained / seconds else rate * 0.65f + (gained / seconds) * 0.35f
        sampleAtMs = now
        sampleBufferedUs = bufferedUs
        retier()
    }

    private fun retier() {
        tier = when (tier) {
            0 -> if (rate >= 1.8f) 2 else if (rate >= 1.3f) 1 else 0
            1 -> if (rate >= 1.8f) 2 else if (rate < 0.9f) 0 else 1
            else -> if (rate >= 1.4f) 2 else if (rate >= 1.0f) 1 else 0
        }
    }

    private fun ceilingUs(): Long = when (tier) {
        2 -> LONG_MAX_US
        1 -> MID_MAX_US
        else -> BASE_MAX_US
    }
}

private const val BASE_MAX_MS = 90_000
private const val BASE_MAX_US = BASE_MAX_MS * 1_000L
private const val MID_MAX_US = 180_000_000L
private const val LONG_MAX_US = 480_000_000L
private const val SAMPLE_MS = 500L
private const val MIN_BUDGET_BYTES = 32 * 1024 * 1024
private const val MAX_BUDGET_BYTES = 128 * 1024 * 1024
