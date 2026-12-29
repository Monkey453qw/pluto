package app.pluto.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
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
        try {
            download(input, workDir)
            Result.success()
        } catch (t: Throwable) {
            val message = if (isStopped) AppLocale.text("Download cancelled") else AppLocale.text("Download failed")
            runCatching { notify(message, 0) }
            Result.failure(Data.Builder().putString(ERROR, t.message ?: message).build())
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
        notify(AppLocale.text("Preparing download"), 0)
        val stream = appContext.graph.resolver.resolveBlocking(StreamRequest(videoId, audioQuality, height))
        check(!stream.isSabr && !stream.isHls) { "This video cannot be downloaded" }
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
                setProgressAsync(Data.Builder().putInt(PROGRESS, pct).build())
                runCatching { notify(progressLabel(height != null), pct) }
            } else {
                done.addAndGet(added)
            }
        }
        fetch(stream.url, stream.headers, audioFile, onBytes)
        if (videoFile != null) fetch(checkNotNull(videoUrl), stream.headers, videoFile, onBytes)
        notify(AppLocale.text("Saving file"), 99)
        val safeName = title.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(140).ifEmpty { videoId }
        val base = if (height != null) "$safeName [$videoId] ${height}p" else "$safeName [$videoId]"
        val output = File(workDir, if (height != null) "out.mp4" else "out.m4a")
        if (height != null) MediaMux.merge(checkNotNull(videoFile), audioFile, output) else audioFile.copyTo(output, overwrite = true)
        val mime = if (height != null) "video/mp4" else "audio/mp4"
        val ext = if (height != null) "mp4" else "m4a"
        save(output, "$base.$ext", mime, treeUri)
        notify(AppLocale.text("Download complete"), 100)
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
            val tree = Uri.parse(treeUri)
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

    private suspend fun notify(message: String, progress: Int) {
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW))
        }
        val notification = NotificationCompat.Builder(appContext, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Pluto")
            .setContentText(message)
            .setProgress(100, progress, progress == 0)
            .setOngoing(progress < 100)
            .build()
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(id.hashCode(), notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(id.hashCode(), notification)
        }
        setForeground(info)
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
    }
}
