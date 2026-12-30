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

/** How one download is doing, as shown in Settings > Downloads. */
data class DownloadStatus(
    val title: String,
    val progress: Int,
    val state: State,
    val message: String? = null,
) {
    enum class State { QUEUED, RUNNING, SAVING, DONE, FAILED }
}

/** Starts Pluto's own video and audio downloads. WorkManager keeps them running when the app closes. */
class DownloadManager(private val graph: AppGraph) {
    private val context = graph.context
    private val _statuses = MutableStateFlow<Map<String, DownloadStatus>>(emptyMap())
    val statuses: StateFlow<Map<String, DownloadStatus>> = _statuses.asStateFlow()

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
        WorkManager.getInstance(context).enqueue(work)
    }

    /** Replaces the latest status of one download. Called by the worker as it runs. */
    fun report(videoId: String, status: DownloadStatus) {
        _statuses.value = _statuses.value + (videoId to status)
    }

    /** Forgets the finished downloads in the list. Running ones stay. */
    fun clearFinished() {
        _statuses.value = _statuses.value.filterValues {
            it.state == DownloadStatus.State.QUEUED || it.state == DownloadStatus.State.RUNNING || it.state == DownloadStatus.State.SAVING
        }
    }

    companion object {
        const val TAG_DOWNLOAD = "pluto-download"
        const val DEFAULT_FOLDER = "Downloads/Pluto"
    }
}
