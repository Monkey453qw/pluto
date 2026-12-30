package app.pluto.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import app.pluto.core.stream.StreamQuality
import app.pluto.core.stream.StreamRequest
import app.pluto.graph
import app.pluto.ui.i18n.AppLocale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.atomic.AtomicLong

internal class DownloadWorker(private val appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val videoId = inputData.getString(VIDEO_ID) ?: return@withContext Result.failure()
        val input = DownloadInput(
            videoId = videoId,
            title = inputData.getString(TITLE) ?: videoId,
            height = inputData.getInt(HEIGHT, 0).takeIf { it > 0 },
            audioQuality = runCatching { StreamQuality.valueOf(inputData.getString(AUDIO_QUALITY) ?: "HIGH") }
                .getOrDefault(StreamQuality.HIGH),
            treeUri = inputData.getString(TREE_URI).orEmpty(),
        )
        val workDir = File(appContext.cacheDir, "downloads/$id").apply { mkdirs() }
        val downloads = appContext.graph.downloads
        try {
            report(downloads, input, DownloadStatus.State.RUNNING, 0)
            download(input, workDir)
            report(downloads, input, DownloadStatus.State.DONE, 100)
            Result.success()
        } catch (t: Throwable) {
            val message = if (isStopped) AppLocale.text("Download cancelled") else AppLocale.text("Download failed")
            val detail = t.message?.takeIf { it.isNotBlank() && it != message }?.let { "$message: $it" } ?: message
            report(downloads, input, DownloadStatus.State.FAILED, 0, detail)
            runCatching { postNotification(detail, 0, ongoing = false) }
            Result.failure(Data.Builder().putString(ERROR, detail).build())
        } finally {
            workDir.deleteRecursively()
        }
    }

    private data class DownloadInput(
        val videoId: String,
        val title: String,
        val height: Int?,
        val audioQuality: StreamQuality,
        val treeUri: String,
    )

    private suspend fun download(input: DownloadInput, workDir: File) {
        val videoId = input.videoId
        val title = input.title
        val height = input.height
        val audioQuality = input.audioQuality
        val treeUri = input.treeUri
        val downloads = appContext.graph.downloads
        safeForeground(AppLocale.text("Preparing download"), 0)
        val stream = appContext.graph.resolver.resolveBlocking(StreamRequest(videoId, audioQuality, height))
        check(!stream.isSabr) { "This video only offers SABR streams, which cannot be saved" }
        check(!stream.isHls) { "Live streams cannot be downloaded" }
        val videoUrl = stream.video?.url
        if (height != null) checkNotNull(videoUrl) { "No video stream for this video" }
        val audioFile = File(workDir, "audio.m4a")
        val videoFile = if (height != null) File(workDir, "video.mp4") else null
        val total = (stream.contentLength ?: 0L) + (stream.video?.contentLength ?: 0L)
        val done = AtomicLong(0L)
        var lastUpdate = 0L
        val onBytes: suspend (Long) -> Unit = { added ->
            val now = System.currentTimeMillis()
            if (now - lastUpdate > 400) {
                lastUpdate = now
                val pct = if (total > 0) ((done.addAndGet(added) * 100) / total).toInt().coerceIn(0, 99) else 0
                runCatching { setProgressAsync(Data.Builder().putInt(PROGRESS, pct).build()) }
                safeForeground(progressLabel(height != null), pct)
                report(downloads, input, DownloadStatus.State.RUNNING, pct)
            } else {
                done.addAndGet(added)
            }
        }
        fetch(stream.url, stream.headers, audioFile, onBytes)
        if (videoFile != null) fetch(checkNotNull(videoUrl), stream.headers, videoFile, onBytes)
        safeForeground(AppLocale.text("Saving file"), 99)
        report(downloads, input, DownloadStatus.State.SAVING, 99)
        val safeName = title.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(140).ifEmpty { videoId }
        val base = if (height != null) "$safeName [$videoId] ${height}p" else "$safeName [$videoId]"
        val output = File(workDir, if (height != null) "out.mp4" else "out.m4a")
        if (height != null) MediaMux.merge(checkNotNull(videoFile), audioFile, output) else audioFile.copyTo(output, overwrite = true)
        val mime = if (height != null) "video/mp4" else "audio/mp4"
        val ext = if (height != null) "mp4" else "m4a"
        save(output, "$base.$ext", mime, treeUri)
        runCatching { setProgressAsync(Data.Builder().putInt(PROGRESS, 100).build()) }
        postNotification(AppLocale.text("Download complete"), 100, ongoing = false)
    }

    private fun report(downloads: app.pluto.download.DownloadManager, input: DownloadInput, state: DownloadStatus.State, progress: Int, message: String? = null) {
        runCatching { downloads.report(input.videoId, DownloadStatus(input.title, progress, state, message)) }
    }

    private fun progressLabel(video: Boolean): String =
        AppLocale.text(if (video) "Downloading video" else "Downloading audio")

    private suspend fun fetch(url: String, headers: Map<String, String>, target: File, onBytes: suspend (Long) -> Unit) {
        val request = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.build()
        withContext(Dispatchers.IO) {
            appContext.graph.okHttp.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "Download failed (${response.code})" }
                val body = response.body ?: error("Empty download")
                body.byteStream().use { input -> copyStream(input, target, onBytes) }
            }
        }
    }

    private suspend fun copyStream(input: InputStream, target: File, onBytes: suspend (Long) -> Unit) {
        FileOutputStream(target).use { output ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                check(!isStopped) { "Cancelled" }
                output.write(buffer, 0, read)
                onBytes(read.toLong())
            }
        }
    }

    private fun save(file: File, displayName: String, mime: String, treeUri: String) {
        if (treeUri.isNotBlank()) {
            val tree = treeUri.toUri()
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val doc = DocumentsContract.createDocument(appContext.contentResolver, parent, mime, displayName)
                ?: error("Cannot write to the chosen folder")
            appContext.contentResolver.openOutputStream(doc)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                ?: error("Cannot write to the chosen folder")
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Pluto")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = appContext.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Cannot save to Downloads")
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                ?: error("Cannot save to Downloads")
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } else {
            val dir = File(appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "Pluto").apply { mkdirs() }
            file.copyTo(File(dir, displayName), overwrite = true)
        }
    }

    /** Keeps the download alive as a foreground worker. A blocked foreground call never fails the download. */
    private suspend fun safeForeground(message: String, progress: Int) {
        runCatching {
            ensureChannel()
            val notification = buildNotification(message, progress, ongoing = true)
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ForegroundInfo(FOREGROUND_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                ForegroundInfo(FOREGROUND_ID, notification)
            }
            setForeground(info)
        }.onFailure {
            runCatching { postNotification(message, progress, ongoing = true) }
        }
    }

    /** Posts the progress or result notification directly, so it stays after the work ends. */
    private fun postNotification(message: String, progress: Int, ongoing: Boolean) {
        ensureChannel()
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(FOREGROUND_ID, buildNotification(message, progress, ongoing))
    }

    /** The channel must exist before startForeground, or Android rejects the notification. */
    private fun ensureChannel() {
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun buildNotification(message: String, progress: Int, ongoing: Boolean): android.app.Notification {
        val builder = NotificationCompat.Builder(appContext, CHANNEL)
            .setSmallIcon(app.pluto.R.drawable.ic_notification)
            .setContentTitle("Pluto")
            .setContentText(message)
            .setOngoing(ongoing)
        if (ongoing) builder.setProgress(100, progress, progress == 0)
        else builder.setAutoCancel(true)
        return builder.build()
    }

    companion object {
        const val VIDEO_ID = "video_id"
        const val TITLE = "title"
        const val HEIGHT = "height"
        const val AUDIO_QUALITY = "audio_quality"
        const val TREE_URI = "tree_uri"
        const val PROGRESS = "progress"
        const val ERROR = "error"
        private const val CHANNEL = "pluto_downloads"
        private const val FOREGROUND_ID = 4107
    }
}
