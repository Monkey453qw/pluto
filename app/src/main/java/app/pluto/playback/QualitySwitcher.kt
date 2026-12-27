package app.pluto.playback

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import app.pluto.AppGraph
import app.pluto.core.stream.StreamRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Switches fixed-quality video while it plays: the old item keeps playing from its cached
 * bytes with loading paused, a second ExoPlayer fills the shared cache for the new quality
 * from the current position, and the main player moves to it once enough is buffered, or
 * after five seconds with the usual spinner. A failed new quality leaves the old one playing.
 */
@OptIn(UnstableApi::class)
internal class QualitySwitcher(
    private val graph: AppGraph,
    private val player: ExoPlayer,
    private val scope: CoroutineScope,
    private val ready: ReadyVideos,
    private val onFailed: (Int?) -> Unit,
) {
    private var job: Job? = null
    private var staging: ExoPlayer? = null
    private var token: Any? = null

    fun start(oldItem: MediaItem, oldOverride: Int?, targetHeight: Int?, targetItem: MediaItem) {
        cancel()
        ready.setLoadingPaused(true)
        pauseOldNetwork(oldItem)
        QualitySwitchStatus.set(qualityLabelFor(targetHeight))
        val startPosition = player.currentPosition.coerceAtLeast(0L)
        val staged = buildStagingPlayer()
        staging = staged
        staged.setMediaItem(targetItem, startPosition)
        staged.prepare()
        val begun = SystemClock.elapsedRealtime()
        val mine = Any()
        token = mine
        job = scope.launch {
            var action = QualitySwitchPolicy.Action.WAIT
            try {
                while (isActive && token === mine) {
                    delay(POLL_MS)
                    if (player.currentMediaItem != oldItem) { cancel(); return@launch }
                    val stagedEnd = staged.currentPosition + staged.totalBufferedDuration
                    val ahead = stagedEnd - player.currentPosition
                    val readyNow = ahead >= QualitySwitchPolicy.READY_BUFFER_MS || staged.playbackState == Player.STATE_ENDED
                    action = QualitySwitchPolicy.decide(
                        elapsedMs = SystemClock.elapsedRealtime() - begun,
                        ready = readyNow,
                        failed = staged.playerError != null,
                    )
                    if (action != QualitySwitchPolicy.Action.WAIT) break
                }
                if (!isActive || token !== mine) return@launch
                when (action) {
                    QualitySwitchPolicy.Action.CANCEL, QualitySwitchPolicy.Action.WAIT -> {
                        onFailed(oldOverride)
                        cleanup(mine)
                    }
                    QualitySwitchPolicy.Action.SWITCH, QualitySwitchPolicy.Action.FORCE_SWITCH -> switchTo(oldItem, targetItem, mine)
                }
            } finally {
                if (token === mine) cleanup(mine)
            }
        }
    }

    fun cancel() {
        token = null
        job?.cancel()
        job = null
        releaseStaging()
        ready.setLoadingPaused(false)
        graph.dataSources.resumeNetwork()
        QualitySwitchStatus.set(null)
    }

    private fun switchTo(oldItem: MediaItem, targetItem: MediaItem, mine: Any) {
        if (token !== mine || player.currentMediaItem != oldItem) {
            cleanup(mine)
            return
        }
        val index = player.currentMediaItemIndex
        val position = player.currentPosition
        try {
            if (index >= 0) {
                player.replaceMediaItem(index, targetItem)
                player.seekTo(index, position)
                player.prepare()
            }
        } finally {
            cleanup(mine)
        }
    }

    private fun cleanup(mine: Any) {
        if (token !== mine) return
        token = null
        job = null
        releaseStaging()
        ready.setLoadingPaused(false)
        graph.dataSources.resumeNetwork()
        QualitySwitchStatus.set(null)
    }

    private fun releaseStaging() {
        staging?.let { runCatching { it.release() } }
        staging = null
    }

    private fun buildStagingPlayer(): ExoPlayer {
        val context = graph.context
        return ExoPlayer.Builder(context)
            .setRenderersFactory(DefaultRenderersFactory(context).setEnableDecoderFallback(true))
            .setMediaSourceFactory(
                OrielMediaSourceFactory(graph.dataSources.playback, graph.dataSources.live, graph.adaptive.dataSource, graph::audioPreference) {
                    graph.settings.lowAudio(graph.network.metered.value)
                },
            )
            .setLoadControl(Abr.loadControl { graph.connection.roomy })
            .setTrackSelector(graph.abr.trackSelector(context))
            .build()
            .apply {
                volume = 0f
                trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                    .build()
            }
    }

    private fun pauseOldNetwork(oldItem: MediaItem) {
        val id = oldItem.mediaId
        when (MediaItems.kind(oldItem)) {
            MediaItems.KIND_AV -> {
                val height = MediaItems.height(oldItem) ?: MediaItems.DEFAULT_HEIGHT
                val quality = graph.settings.streamQuality(graph.network.metered.value)
                val oldVideoKey = graph.resolver.cached(StreamRequest(id, quality, height))?.video?.itag?.let { "v:$id:$it" }
                if (oldVideoKey != null) graph.dataSources.pauseNetwork { key -> key == oldVideoKey }
            }
            MediaItems.KIND_ABR -> graph.dataSources.pauseNetwork { key -> key?.startsWith("h:$id:") == true }
            else -> Unit
        }
    }

    private companion object {
        const val POLL_MS = 100L
    }
}

/** The pending switch label shown by the player UI, for the one playback service. */
internal object QualitySwitchStatus {
    private val _switchingTo = MutableStateFlow<String?>(null)
    val switchingTo: StateFlow<String?> = _switchingTo.asStateFlow()

    fun set(label: String?) {
        _switchingTo.value = label
    }
}

internal fun qualityLabelFor(height: Int?): String = when {
    height == null -> "Auto"
    height >= 2160 -> "4K"
    else -> "${height}p"
}
