package app.pluto.playback

import androidx.annotation.OptIn
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.TrackGroupArray
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.upstream.Allocator

/** Holds network opens for the old quality while a switch is pending; cached bytes keep reading. */
internal class NetworkGate {
    private val lock = Object()
    private var predicate: ((String?) -> Boolean)? = null

    fun pause(match: (String?) -> Boolean) = synchronized(lock) {
        predicate = match
    }

    fun resume() = synchronized(lock) {
        predicate = null
        lock.notifyAll()
    }

    fun await(key: String?) {
        synchronized(lock) {
            while (predicate?.invoke(key) == true) {
                try {
                    lock.wait()
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
internal class GatedDataSource(private val upstream: DataSource, private val gate: NetworkGate) : DataSource by upstream {
    private var key: String? = null

    override fun open(dataSpec: DataSpec): Long {
        key = dataSpec.key
        gate.await(key)
        return upstream.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        gate.await(key)
        return upstream.read(buffer, offset, length)
    }
}

/** A LoadControl wrapper that can pause new loads while the old quality keeps playing from its buffer. */
@OptIn(UnstableApi::class)
internal class PausableLoadControl(private val delegate: LoadControl, private val paused: () -> Boolean) : LoadControl {
    override fun getAllocator(playerId: PlayerId): Allocator = delegate.getAllocator(playerId)

    override fun onPrepared(playerId: PlayerId) = delegate.onPrepared(playerId)
    override fun onPrepared() = delegate.onPrepared()

    override fun onTracksSelected(
        playerId: PlayerId,
        timeline: Timeline,
        mediaPeriodId: MediaSource.MediaPeriodId,
        renderers: Array<Renderer>,
        trackGroups: TrackGroupArray,
        trackSelections: Array<ExoTrackSelection>,
    ) = delegate.onTracksSelected(playerId, timeline, mediaPeriodId, renderers, trackGroups, trackSelections)

    override fun onTracksSelected(
        timeline: Timeline,
        mediaPeriodId: MediaSource.MediaPeriodId,
        renderers: Array<Renderer>,
        trackGroups: TrackGroupArray,
        trackSelections: Array<ExoTrackSelection>,
    ) = delegate.onTracksSelected(timeline, mediaPeriodId, renderers, trackGroups, trackSelections)

    override fun onTracksSelected(
        renderers: Array<Renderer>,
        trackGroups: TrackGroupArray,
        trackSelections: Array<ExoTrackSelection>,
    ) = delegate.onTracksSelected(renderers, trackGroups, trackSelections)

    override fun onTracksSelected(
        parameters: LoadControl.Parameters,
        trackGroups: TrackGroupArray,
        trackSelections: Array<ExoTrackSelection>,
    ) = delegate.onTracksSelected(parameters, trackGroups, trackSelections)

    override fun onStopped(playerId: PlayerId) = delegate.onStopped(playerId)
    override fun onStopped() = delegate.onStopped()
    override fun onReleased(playerId: PlayerId) = delegate.onReleased(playerId)
    override fun onReleased() = delegate.onReleased()

    override fun getBackBufferDurationUs(playerId: PlayerId): Long = delegate.getBackBufferDurationUs(playerId)
    override fun getBackBufferDurationUs(): Long = delegate.getBackBufferDurationUs()
    override fun retainBackBufferFromKeyframe(playerId: PlayerId): Boolean = delegate.retainBackBufferFromKeyframe(playerId)
    override fun retainBackBufferFromKeyframe(): Boolean = delegate.retainBackBufferFromKeyframe()

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean =
        !paused() && delegate.shouldContinueLoading(parameters)

    override fun shouldContinueLoading(playbackPositionUs: Long, bufferedDurationUs: Long, playbackSpeed: Float): Boolean =
        !paused() && delegate.shouldContinueLoading(playbackPositionUs, bufferedDurationUs, playbackSpeed)

    override fun shouldContinuePreloading(
        playerId: PlayerId,
        timeline: Timeline,
        mediaPeriodId: MediaSource.MediaPeriodId,
        bufferedDurationUs: Long,
    ): Boolean = delegate.shouldContinuePreloading(playerId, timeline, mediaPeriodId, bufferedDurationUs)

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean =
        delegate.shouldStartPlayback(parameters)

    override fun shouldStartPlayback(
        timeline: Timeline,
        mediaPeriodId: MediaSource.MediaPeriodId,
        bufferedDurationUs: Long,
        playbackSpeed: Float,
        rebuffering: Boolean,
        targetLiveOffsetUs: Long,
    ): Boolean = delegate.shouldStartPlayback(timeline, mediaPeriodId, bufferedDurationUs, playbackSpeed, rebuffering, targetLiveOffsetUs)

    override fun shouldStartPlayback(
        bufferedDurationUs: Long,
        playbackSpeed: Float,
        rebuffering: Boolean,
        targetLiveOffsetUs: Long,
    ): Boolean = delegate.shouldStartPlayback(bufferedDurationUs, playbackSpeed, rebuffering, targetLiveOffsetUs)
}
