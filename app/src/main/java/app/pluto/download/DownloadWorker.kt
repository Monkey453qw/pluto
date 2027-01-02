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
import app.pluto.core.stream.SabrReader
import app.pluto.core.stream.SabrStreamException
import app.pluto.core.stream.StreamQuality
import app.pluto.core.stream.StreamRequest
import app.pluto.graph
import app.pluto.ui.i18n.AppLocale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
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
        val treeUri = input.treeUri
        val downloads = appContext.graph.downloads
        safeForeground(input, AppLocale.text("Preparing download"), 0)
        val stream = resolveStream(input)
        check(!stream.isHls) { AppLocale.text("Live streams cannot be downloaded") }
        val videoUrl = stream.video?.url
        if (height != null) checkNotNull(videoUrl) { AppLocale.text("No video stream for this video") }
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
        val reportLock = Mutex()
        val safeOnBytes: suspend (Long) -> Unit = { added -> reportLock.withLock { onBytes(added) } }
        fetchTrack(input, stream, TrackJob(video = false, audioFile, safeOnBytes, done))
        if (videoFile != null) fetchTrack(input, stream, TrackJob(video = true, videoFile, safeOnBytes, done))
        safeForeground(input, AppLocale.text("Saving file"), 99)
        report(downloads, input, DownloadStatus.State.SAVING, 99)
        val safeName = title.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(140).ifEmpty { videoId }
        val base = if (height != null) "$safeName [$videoId] ${height}p" else "$safeName [$videoId]"
        val output: File
        val mime: String
        val ext: String
        if (height != null) {
            output = MediaMux.merge(checkNotNull(videoFile), audioFile, File(workDir, "out"))
            val webm = output.extension == "webm"
            mime = if (webm) "video/webm" else "video/mp4"
            ext = output.extension
        } else {
            output = File(workDir, "out.m4a")
            audioFile.copyTo(output, overwrite = true)
            mime = "audio/mp4"
            ext = "m4a"
        }
        save(output, "$base.$ext", mime, treeUri)
        runCatching { setProgressAsync(Data.Builder().putInt(PROGRESS, 100).build()) }
        runCatching { postResultNotification(input, AppLocale.text("Download complete"), failed = false) }
    }

    /**
     * The stream for [input], with the picture and sound in the same container.
     * A video download is merged with the sound, so both must be the same container family:
     * MP4 (AAC) audio for an MP4 picture, WebM (Opus) audio for a WebM picture.
     */
    private fun resolveStream(input: DownloadInput): ResolvedStream {
        val resolver = appContext.graph.resolver
        val audioQuality = if (input.height != null) StreamQuality.MP4 else input.audioQuality
        val stream = resolver.resolveBlocking(StreamRequest(input.videoId, audioQuality, input.height))
        if (input.height != null && stream.video?.mimeType?.contains("webm", ignoreCase = true) == true) {
            return resolver.resolveBlocking(StreamRequest(input.videoId, StreamQuality.AUTO, input.height))
        }
        return stream
    }

    /**
     * Fetches one track. YouTube can stop a SABR read partway with an attestation
     * challenge; like the player, a fresh resolve gets a new session. The bytes
     * already saved stay, and the new session carries on from the next byte, so a
     * long video can finish over several sessions.
     */
    private data class TrackJob(
        val video: Boolean,
        val target: File,
        val onBytes: suspend (Long) -> Unit,
        val done: AtomicLong,
    )

    private suspend fun fetchTrack(input: DownloadInput, first: ResolvedStream, job: TrackJob) {
        var stream = first
        var sessions = 0
        var stalled = 0
        while (true) {
            val before = job.target.length()
            val counting: suspend (Long) -> Unit = { added -> job.onBytes(added) }
            try {
                val url = checkNotNull(if (job.video) stream.video?.url else stream.url)
                Transfer(input, stream, counting).fetch(video = job.video, url = url, target = job.target)
                return
            } catch (e: SabrStreamException) {
                if (!e.refused || ++sessions > SABR_MAX_SESSIONS || stalled >= SABR_MAX_STALLS) throw e
                stalled = if (job.target.length() > before) 0 else stalled + 1
                val resolver = appContext.graph.resolver
                runCatching { resolver.onRefused(if (job.video) checkNotNull(stream.video?.url) else stream.url) }
                resolver.invalidate(input.videoId)
                stream = resolveStream(input)
            }
        }
    }

    private fun streamBytes(stream: ResolvedStream, video: Boolean): Long {
        if (stream.isSabr) {
            val bootstrap = if (video) stream.sabrVideo else stream.sabrAudio
            return runCatching { appContext.graph.resolver.sabr.contentLength(checkNotNull(bootstrap), video) }.getOrNull()
                ?.takeIf { it > 0 } ?: 0L
        }
        return (if (video) stream.video?.contentLength else stream.contentLength)?.takeIf { it > 0 } ?: 0L
    }

    private fun report(downloads: DownloadManager, input: DownloadInput, state: DownloadStatus.State, progress: Int, message: String? = null) {
        runCatching { downloads.report(input.videoId, DownloadStatus(input.title, progress, state, message)) }
    }

    private fun progressLabel(video: Boolean): String =
        AppLocale.text(if (video) "Downloading video" else "Downloading audio")

    private data class Outcome(val read: Long, val total: Long?, val done: Boolean)

    /**
     * Moves bytes for one download. googlevideo throttles long open-ended reads to about real time,
     * so plain links are read as bounded range chunks. When the file size is known the chunks are
     * spread over several connections at once, written straight into place, which is much faster.
     * SABR formats are read through the resolver's SABR reader.
     */
    private inner class Transfer(
        private val input: DownloadInput,
        private val stream: ResolvedStream,
        private val onBytes: suspend (Long) -> Unit,
    ) {
        private val downloads get() = appContext.graph.downloads

        suspend fun fetch(video: Boolean, url: String, target: File) {
            if (url.startsWith("sabr://")) {
                fetchSabr(video, url, target)
                return
            }
            val total = probeTotal(url, stream.headers)
            if (total != null && total >= CHUNK) fetchParallel(url, stream.headers, target, total)
            else fetchChunked(url, stream.headers, target)
        }

        /** The file size from one tiny range request, or null when the link does not do ranges. */
        private suspend fun probeTotal(url: String, headers: Map<String, String>): Long? {
            val request = Request.Builder().url(url).apply {
                headers.forEach { (k, v) -> header(k, v) }
                header("Range", "bytes=0-0")
            }.build()
            return runCatching {
                appContext.graph.okHttp.newCall(request).execute().use { response ->
                    if (response.code == 206) parseTotal(response.header("Content-Range")) else null
                }
            }.getOrNull()
        }

        /** Fetches the file as range chunks over [PARALLEL] connections at once, each written at its offset. */
        private suspend fun fetchParallel(url: String, headers: Map<String, String>, target: File, total: Long) {
            val chunks = ((total + CHUNK - 1) / CHUNK).toInt()
            val workers = minOf(PARALLEL, chunks)
            RandomAccessFile(target, "rw").use { file ->
                file.setLength(total)
                val channel = file.channel
                coroutineScope {
                    repeat(workers) { worker ->
                        launch(Dispatchers.IO) {
                            var index = worker
                            while (index < chunks) {
                                val start = index * CHUNK
                                val size = minOf(CHUNK, total - start)
                                fetchPiece(url, headers, start, size, channel)
                                index += workers
                            }
                        }
                    }
                }
            }
        }

        private suspend fun fetchPiece(url: String, headers: Map<String, String>, start: Long, size: Long, channel: FileChannel) {
            val request = Request.Builder().url(url).apply {
                headers.forEach { (k, v) -> header(k, v) }
                header("Range", "bytes=$start-${start + size - 1}")
            }.build()
            var attempt = 0
            while (true) {
                waitWhilePaused()
                check(!isStopped) { "Cancelled" }
                val refusal: Int?
                appContext.graph.okHttp.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        writePiece(response, start, size, channel)
                        return
                    }
                    refusal = response.code
                }
                if (refusal !in RETRY_CODES || attempt >= MAX_RETRIES) {
                    error(if (refusal == 403) AppLocale.text("YouTube refused the video link. Try again.") else "Download failed ($refusal)")
                }
                attempt++
                delay(1200L * attempt)
            }
        }

        private suspend fun writePiece(response: Response, start: Long, size: Long, channel: FileChannel) {
            val body = response.body ?: error("Empty download")
            val buffer = ByteArray(256 * 1024)
            var written = 0L
            body.byteStream().use { input ->
                while (written < size) {
                    waitWhilePaused()
                    check(!isStopped) { "Cancelled" }
                    val want = minOf(buffer.size.toLong(), size - written).toInt()
                    val read = input.read(buffer, 0, want)
                    if (read < 0) break
                    if (read == 0) continue
                    val piece = ByteBuffer.wrap(buffer, 0, read)
                    var position = start + written
                    while (piece.hasRemaining()) position += channel.write(piece, position)
                    written += read
                    onBytes(read.toLong())
                }
            }
            if (written < size) error(AppLocale.text("Download interrupted"))
        }

        /** Waits while the user has paused this download. Throws when the work is stopped. */
        private suspend fun waitWhilePaused() {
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

        private suspend fun fetchSabr(video: Boolean, url: String, target: File) {
            val bootstrap = (if (video) stream.sabrVideo else stream.sabrAudio) ?: error("No SABR format")
            val reader = appContext.graph.resolver.sabr.open(url, bootstrap, video, target.length(), null)
            try {
                FileOutputStream(target, true).use { output -> copySabr(reader, output) }
            } finally {
                runCatching { reader.close() }
            }
        }

        private suspend fun copySabr(reader: SabrReader, output: FileOutputStream) {
            val buffer = ByteArray(256 * 1024)
            while (true) {
                waitWhilePaused()
                check(!isStopped) { "Cancelled" }
                val read = reader.read(buffer, 0, buffer.size)
                if (read < 0) return
                if (read == 0) continue
                output.write(buffer, 0, read)
                onBytes(read.toLong())
            }
        }

        private suspend fun fetchChunked(url: String, headers: Map<String, String>, target: File) {
            var position = 0L
            var total: Long? = null
            FileOutputStream(target).use { output ->
                while (total == null || position < total) {
                    waitWhilePaused()
                    check(!isStopped) { "Cancelled" }
                    val outcome = fetchRange(url, headers, position, output)
                    total = outcome.total ?: total
                    position += outcome.read
                    if (outcome.done || outcome.read == 0L) return@use
                }
            }
        }

        private suspend fun fetchRange(url: String, headers: Map<String, String>, start: Long, output: FileOutputStream): Outcome {
            val request = Request.Builder().url(url).apply {
                headers.forEach { (k, v) -> header(k, v) }
                header("Range", "bytes=$start-${start + CHUNK - 1}")
            }.build()
            var attempt = 0
            while (true) {
                val refusal: Int?
                appContext.graph.okHttp.newCall(request).execute().use { response ->
                    if (response.isSuccessful) return readResponse(response, start, output)
                    refusal = response.code
                }
                if (refusal !in RETRY_CODES || attempt >= MAX_RETRIES) {
                    error(if (refusal == 403) AppLocale.text("YouTube refused the video link. Try again.") else "Download failed ($refusal)")
                }
                attempt++
                delay(1200L * attempt)
            }
        }

        private suspend fun readResponse(response: Response, start: Long, output: FileOutputStream): Outcome {
            val body = response.body ?: error("Empty download")
            val partial = response.code == 206
            if (!partial && start > 0L) error(AppLocale.text("YouTube refused the range request"))
            val total = if (partial) parseTotal(response.header("Content-Range")) else body.contentLength().takeIf { it > 0 }
            val limit = if (partial) CHUNK else Long.MAX_VALUE
            val read = body.byteStream().use { copyChunk(it, output, limit) }
            val fileTotal = total?.let { if (partial) it else start + it }
            val done = !partial || read < CHUNK || (fileTotal != null && start + read >= fileTotal)
            return Outcome(read, fileTotal, done)
        }

        private suspend fun copyChunk(streamIn: InputStream, output: FileOutputStream, limit: Long): Long {
            val buffer = ByteArray(256 * 1024)
            var written = 0L
            while (written < limit) {
                waitWhilePaused()
                check(!isStopped) { "Cancelled" }
                val want = minOf(buffer.size.toLong(), limit - written).toInt()
                val read = streamIn.read(buffer, 0, want)
                if (read < 0) break
                if (read == 0) continue
                output.write(buffer, 0, read)
                written += read
                onBytes(read.toLong())
            }
            return written
        }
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
                ?: error(AppLocale.text("Cannot write to the chosen folder"))
            appContext.contentResolver.openOutputStream(doc)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                ?: error(AppLocale.text("Cannot write to the chosen folder"))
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
                ?: error(AppLocale.text("Cannot save to Downloads"))
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                ?: error(AppLocale.text("Cannot save to Downloads"))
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
        private const val PARALLEL = 4
        private const val MAX_RETRIES = 4
        private const val SABR_MAX_SESSIONS = 200
        private const val SABR_MAX_STALLS = 2
        private val RETRY_CODES = setOf(403, 429, 500, 502, 503, 504)
    }
}
