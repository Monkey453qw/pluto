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
import app.pluto.core.stream.ResolvedStream
import app.pluto.core.stream.StreamQuality
import app.pluto.core.stream.StreamRequest
import app.pluto.graph
import app.pluto.ui.i18n.AppLocale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
        } catch (c: CancellationException) {
            report(downloads, input, DownloadStatus.State.FAILED, 0, AppLocale.text("Download cancelled"))
            throw c
        } catch (t: Throwable) {
            val message = if (isStopped) AppLocale.text("Download cancelled") else AppLocale.text("Download failed")
            val detail = t.message?.takeIf { it.isNotBlank() && it != message }?.let { "$message: $it" } ?: message
            report(downloads, input, DownloadStatus.State.FAILED, 0, detail)
            runCatching { postResultNotification(input, detail, failed = true) }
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
        safeForeground(input, AppLocale.text("Preparing download"), 0)
        val stream = appContext.graph.resolver.resolveBlocking(StreamRequest(videoId, audioQuality, height))
        check(!stream.isHls) { "Live streams cannot be downloaded" }
        val videoUrl = stream.video?.url
        if (height != null) checkNotNull(videoUrl) { "No video stream for this video" }
        val audioFile = File(workDir, "audio.m4a")
        val videoFile = if (height != null) File(workDir, "video.mp4") else null
        val total = streamBytes(stream, video = false) + if (height != null) streamBytes(stream, video = true) else 0L
        val done = AtomicLong(0L)
        var lastUpdate = 0L
        val onBytes: suspend (Long) -> Unit = { added ->
            val now = System.currentTimeMillis()
            val current = done.addAndGet(added)
            if (now - lastUpdate > 400) {
                lastUpdate = now
                val pct = if (total > 0) ((current * 100) / total).toInt().coerceIn(0, 99) else 0
                runCatching { setProgressAsync(Data.Builder().putInt(PROGRESS, pct).build()) }
                if (downloads.isPaused(videoId)) {
                    safeForeground(input, AppLocale.text("Download paused"), pct)
                    report(downloads, input, DownloadStatus.State.PAUSED, pct)
                } else {
                    safeForeground(input, progressLabel(height != null), pct)
                    report(downloads, input, DownloadStatus.State.RUNNING, pct)
                }
            }
        }
        fetch(input, stream, video = false, checkNotNull(stream.url), audioFile, onBytes)
        if (videoFile != null) fetch(input, stream, video = true, checkNotNull(videoUrl), videoFile, onBytes)
        safeForeground(input, AppLocale.text("Saving file"), 99)
        report(downloads, input, DownloadStatus.State.SAVING, 99)
        val safeName = title.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(140).ifEmpty { videoId }
        val base = if (height != null) "$safeName [$videoId] ${height}p" else "$safeName [$videoId]"
        val output = File(workDir, if (height != null) "out.mp4" else "out.m4a")
        if (height != null) MediaMux.merge(checkNotNull(videoFile), audioFile, output) else audioFile.copyTo(output, overwrite = true)
        val mime = if (height != null) "video/mp4" else "audio/mp4"
        val ext = if (height != null) "mp4" else "m4a"
        save(output, "$base.$ext", mime, treeUri)
        runCatching { setProgressAsync(Data.Builder().putInt(PROGRESS, 100).build()) }
        runCatching { postResultNotification(input, AppLocale.text("Download complete"), failed = false) }
    }

    private fun streamBytes(stream: ResolvedStream, video: Boolean): Long {
        if (stream.isSabr) {
            val bootstrap = if (video) stream.sabrVideo else stream.sabrAudio
            return runCatching { appContext.graph.resolver.sabr.contentLength(checkNotNull(bootstrap), video) }.getOrNull()
                ?.takeIf { it > 0 } ?: 0L
        }
        return (if (video) stream.video?.contentLength else stream.contentLength)?.takeIf { it > 0 } ?: 0L
    }

    private fun report(downloads: app.pluto.download.DownloadManager, input: DownloadInput, state: DownloadStatus.State, progress: Int, message: String? = null) {
        runCatching { downloads.report(input.videoId, DownloadStatus(input.title, progress, state, message)) }
    }

    private fun progressLabel(video: Boolean): String =
        AppLocale.text(if (video) "Downloading video" else "Downloading audio")

    /** Waits while the user has paused this download. Throws when the work is stopped. */
    private suspend fun waitWhilePaused(input: DownloadInput, downloads: app.pluto.download.DownloadManager) {
        var announced = false
        while (downloads.isPaused(input.videoId)) {
            if (isStopped) throw CancellationException("Cancelled")
            if (!announced) {
                announced = true
                safeForeground(input, AppLocale.text("Download paused"), 0)
            }
            delay(300)
        }
    }

    private suspend fun fetch(
        input: DownloadInput,
        stream: ResolvedStream,
        video: Boolean,
        url: String,
        target: File,
        onBytes: suspend (Long) -> Unit,
    ) {
        val downloads = appContext.graph.downloads
        if (url.startsWith("sabr://")) {
            fetchSabr(input, stream, video, url, target, onBytes)
            return
        }
        fetchChunked(input, url, stream.headers, target, onBytes, downloads)
    }

    /** Reads a `sabr://` name as a file through the resolver's SABR reader. */
    private suspend fun fetchSabr(
        input: DownloadInput,
        stream: ResolvedStream,
        video: Boolean,
        url: String,
        target: File,
        onBytes: suspend (Long) -> Unit,
    ) {
        val downloads = appContext.graph.downloads
        val bootstrap = (if (video) stream.sabrVideo else stream.sabrAudio) ?: error("No SABR format")
        val reader = appContext.graph.resolver.sabr.open(url, bootstrap, video, 0, null)
        try {
            FileOutputStream(target).use { output ->
                val buffer = ByteArray(256 * 1024)
                while (true) {
                    waitWhilePaused(input, downloads)
                    check(!isStopped) { "Cancelled" }
                    val read = reader.read(buffer, 0, buffer.size)
                    if (read < 0) break
                    if (read == 0) continue
                    output.write(buffer, 0, read)
                    onBytes(read.toLong())
                }
            }
        } finally {
            runCatching { reader.close() }
        }
    }

    /**
     * Downloads a googlevideo URL as bounded range requests, the same way playback does.
     * Open-ended reads are throttled by googlevideo to about real time; bounded chunks run at line speed.
     */
    private suspend fun fetchChunked(
        input: DownloadInput,
        url: String,
        headers: Map<String, String>,
        target: File,
        onBytes: suspend (Long) -> Unit,
        downloads: app.pluto.download.DownloadManager,
    ) {
        var position = 0L
        var total: Long? = null
        FileOutputStream(target).use { output ->
            while (true) {
                waitWhilePaused(input, downloads)
                check(!isStopped) { "Cancelled" }
                val start = position
                val end = start + CHUNK - 1
                val request = Request.Builder().url(url).apply {
                    headers.forEach { (k, v) -> header(k, v) }
                    header("Range", "bytes=$start-$end")
                }.build()
                var attempt = 0
                var finished = false
                while (true) {
                    appContext.graph.okHttp.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            val retry = response.code in RETRY_CODES && attempt < MAX_RETRIES
                            if (retry) {
                                attempt++
                                delay(1200L * attempt)
                                return@use
                            }
                            error(if (response.code == 403) "YouTube refused the video link. Try again." else "Download failed (${response.code})")
                        }
                        val body = response.body ?: error("Empty download")
                        val partial = response.code == 206
                        if (!partial && start > 0L) error("YouTube refused the range request")
                        if (!partial) total = body.contentLength().takeIf { it > 0 }
                        if (partial) parseTotal(response.header("Content-Range"))?.let { total = it }
                        val limit = if (partial) CHUNK else Long.MAX_VALUE
                        var readInChunk = 0L
                        body.byteStream().use { inStream -> readInChunk = copyChunk(input, inStream, output, limit, onBytes, downloads) }
                        position += readInChunk
                        if (!partial || position >= (total ?: Long.MAX_VALUE) || readInChunk < CHUNK) finished = true
                    }
                    break
                }
                if (finished) break
            }
        }
    }

    private suspend fun copyChunk(
        input: DownloadInput,
        stream: InputStream,
        output: FileOutputStream,
        limit: Long,
        onBytes: suspend (Long) -> Unit,
        downloads: app.pluto.download.DownloadManager,
    ): Long {
        val buffer = ByteArray(256 * 1024)
        var written = 0L
        while (written < limit) {
            waitWhilePaused(input, downloads)
            check(!isStopped) { "Cancelled" }
            val want = minOf(buffer.size.toLong(), limit - written).toInt()
            val read = stream.read(buffer, 0, want)
            if (read < 0) break
            if (read == 0) continue
            output.write(buffer, 0, read)
            written += read
            onBytes(read.toLong())
        }
        return written
    }

    private fun parseTotal(range: String?): Long? {
        val value = range?.substringAfterLast('/')?.trim() ?: return null
        return value.toLongOrNull()?.takeIf { it > 0 }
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

    private fun notificationId(input: DownloadInput): Int = FOREGROUND_ID_BASE + (input.videoId.hashCode() and 0xFFF)

    /** Keeps the download alive as a foreground worker. A blocked foreground call never fails the download. */
    private suspend fun safeForeground(input: DownloadInput, message: String, progress: Int) {
        runCatching {
            ensureChannel()
            val notification = buildNotification(input, message, progress, ongoing = true)
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ForegroundInfo(notificationId(input), notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                ForegroundInfo(notificationId(input), notification)
            }
            setForeground(info)
        }.onFailure {
            runCatching { postNotification(input, message, progress, ongoing = true) }
        }
    }

    /** Posts the progress notification directly, so it stays after the work ends. */
    private fun postNotification(input: DownloadInput, message: String, progress: Int, ongoing: Boolean) {
        ensureChannel()
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(notificationId(input), buildNotification(input, message, progress, ongoing))
    }

    /**
     * The finished or failed notice uses its own channel and id, so the system does not
     * clear it together with the foreground progress notification when the work ends.
     */
    private fun postResultNotification(input: DownloadInput, message: String, failed: Boolean) {
        ensureResultChannel()
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(appContext, RESULT_CHANNEL)
            .setSmallIcon(app.pluto.R.drawable.ic_notification)
            .setContentTitle(input.title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        manager.notify(notificationId(input) + RESULT_ID_OFFSET, notification)
        if (failed) manager.cancel(notificationId(input))
    }

    /** The channel must exist before startForeground, or Android rejects the notification. */
    private fun ensureChannel() {
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun ensureResultChannel() {
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(RESULT_CHANNEL) == null) {
            manager.createNotificationChannel(NotificationChannel(RESULT_CHANNEL, "Download results", NotificationManager.IMPORTANCE_DEFAULT))
        }
    }

    private fun buildNotification(input: DownloadInput, message: String, progress: Int, ongoing: Boolean): android.app.Notification {
        val builder = NotificationCompat.Builder(appContext, CHANNEL)
            .setSmallIcon(app.pluto.R.drawable.ic_notification)
            .setContentTitle(input.title)
            .setContentText(message)
            .setOngoing(ongoing)
        if (ongoing) builder.setProgress(100, progress, progress == 0 && message != AppLocale.text("Download paused"))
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
        private const val RESULT_CHANNEL = "pluto_download_results"
        private const val FOREGROUND_ID_BASE = 4100
        private const val RESULT_ID_OFFSET = 2000
        private const val CHUNK = 8L * 1024 * 1024
        private const val MAX_RETRIES = 4
        private val RETRY_CODES = setOf(403, 429, 500, 502, 503, 504)
    }
}
