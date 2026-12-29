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
import kotlinx.coroutines.withContext

/** Starts Pluto's own video and audio downloads. WorkManager keeps them running when the app closes. */
class DownloadManager(private val graph: AppGraph) {
    private val context = graph.context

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

    companion object {
        const val TAG_DOWNLOAD = "pluto-download"
        const val DEFAULT_FOLDER = "Downloads/Pluto"
    }
}
