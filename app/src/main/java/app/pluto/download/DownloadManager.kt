package app.pluto.download

import app.pluto.AppGraph
import app.pluto.core.stream.StreamQuality
import app.pluto.core.stream.StreamRequest
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** How one download is doing, as shown in Settings > Downloads. */
data class DownloadStatus(
    val title: String,
    val progress: Int,
    val state: State,
    val message: String? = null,
) {
    enum class State { QUEUED, RUNNING, PAUSED, SAVING, DONE, FAILED }
}

/** Starts Pluto's own video and audio downloads. WorkManager keeps them running when the app closes. */
class DownloadManager(private val graph: AppGraph) {
    private val context = graph.context
    private val _statuses = MutableStateFlow<Map<String, DownloadStatus>>(emptyMap())
    val statuses: StateFlow<Map<String, DownloadStatus>> = _statuses.asStateFlow()
    private val works = ConcurrentHashMap<String, UUID>()
    private val paused = ConcurrentHashMap.newKeySet<String>()

    /** Every picture height YouTube offers for this video, largest first. */
    suspend fun videoHeights(videoId: String): Result<List<Int>> = withContext(Dispatchers.IO) {
        runCatching {
            graph.resolver.resolveBlocking(StreamRequest(videoId, StreamQuality.HIGH, 1080))
                .availableHeights.distinct().sortedDescending()
        }
    }

    /** [height] null downloads the sound track alone. */
    fun start(videoId: String, title: String, height: Int?, audioQuality: StreamQuality = StreamQuality.HIGH) {
        val settings = graph.settings.current
        paused.remove(videoId)
        report(videoId, DownloadStatus(title, 0, DownloadStatus.State.QUEUED))
        val data = Data.Builder()
            .putString(DownloadWorker.VIDEO_ID, videoId)
            .putString(DownloadWorker.TITLE, title)
            .putInt(DownloadWorker.HEIGHT, height ?: 0)
            .putString(DownloadWorker.AUDIO_QUALITY, audioQuality.name)
            .putString(DownloadWorker.TREE_URI, settings.downloadFolder)
            .build()
        val work = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(data)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .addTag(TAG_DOWNLOAD)
            .build()
        works[videoId] = work.id
        WorkManager.getInstance(context).enqueue(work)
    }

    /** Stops reading for now; the worker stays alive and keeps its partial bytes. */
    fun pause(videoId: String) {
        val status = _statuses.value[videoId] ?: return
        if (status.state != DownloadStatus.State.RUNNING && status.state != DownloadStatus.State.QUEUED) return
        paused.add(videoId)
        report(videoId, status.copy(state = DownloadStatus.State.PAUSED))
    }

    /** Continues a paused download from where it stopped. */
    fun resume(videoId: String) {
        val status = _statuses.value[videoId] ?: return
        if (!paused.remove(videoId)) return
        if (status.state == DownloadStatus.State.PAUSED) report(videoId, status.copy(state = DownloadStatus.State.RUNNING))
    }

    fun isPaused(videoId: String): Boolean = videoId in paused

    /** Stops a download and removes its partial bytes. */
    fun cancel(videoId: String) {
        paused.remove(videoId)
        works[videoId]?.let { id -> runCatching { WorkManager.getInstance(context).cancelWorkById(id) } }
        val status = _statuses.value[videoId]
        if (status != null && status.state != DownloadStatus.State.DONE) {
            report(videoId, status.copy(state = DownloadStatus.State.FAILED, message = "Download cancelled", progress = 0))
        }
    }

    /** Replaces the latest status of one download. Called by the worker as it runs. */
    fun report(videoId: String, status: DownloadStatus) {
        // A late report from a stopped worker must not overwrite a cancel the user just made.
        val current = _statuses.value[videoId]
        if (status.state == DownloadStatus.State.RUNNING && videoId in paused) {
            _statuses.value = _statuses.value + (videoId to status.copy(state = DownloadStatus.State.PAUSED))
            return
        }
        if (current?.message == "Download cancelled" && status.state != DownloadStatus.State.DONE && current.state == DownloadStatus.State.FAILED) return
        _statuses.value = _statuses.value + (videoId to status)
    }

    /** Forgets the finished downloads in the list. Running ones stay. */
    fun clearFinished() {
        _statuses.value = _statuses.value.filterValues {
            it.state == DownloadStatus.State.QUEUED || it.state == DownloadStatus.State.RUNNING ||
                it.state == DownloadStatus.State.PAUSED || it.state == DownloadStatus.State.SAVING
        }
    }

    companion object {
        const val TAG_DOWNLOAD = "pluto-download"
        const val DEFAULT_FOLDER = "Downloads/Pluto"
    }
}
