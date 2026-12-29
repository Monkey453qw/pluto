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
import app.pluto.ui.i18n.AppLocale
import app.pluto.core.stream.StreamRequest
import app.pluto.graph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicLong

internal class DownloadWorker(private val appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val videoId = inputData.getString(VIDEO_ID) ?: return@withContext Result.failure()
        val title = inputData.getString(TITLE) ?: videoId
        val height = inputData.getInt(HEIGHT, 0).takeIf { it > 0 }
        val audioQuality = runCatching { StreamQuality.valueOf(inputData.getString(AUDIO_QUALITY) ?: "HIGH") }.getOrDefault(StreamQuality.HIGH)
        val treeUri = inputData.getString(TREE_URI).orEmpty()
        val workDir = File(appContext.cacheDir, "downloads/${id}").apply { mkdirs() }
        var lastUpdate = 0L
        try {
            notify(AppLocale.text("Preparing download"), 0, videoId)
            val graph = appContext.graph
            val stream = graph.resolver.resolveBlocking(StreamRequest(videoId, audioQuality, height))
            if (stream.isSabr || stream.isHls) throw IllegalStateException("This video cannot be downloaded")
            val audioUrl = stream.url
            val videoUrl = stream.video?.url
            if (height != null && videoUrl == null) throw IllegalStateException("No video stream for this video")
            val audioFile = File(workDir, "audio.m4a")
            val videoFile = if (height != null) File(workDir, "video.mp4") else null
            val total = (stream.contentLength ?: 0L) + (stream.video?.contentLength ?: 0L)
            val done = AtomicLong(0L)
            val onBytes: suspend (Long) -> Unit = { added ->
                val now = System.currentTimeMillis()
                if (now - lastUpdate > 400) {
                    lastUpdate = now
                    val pct = if (total > 0) ((done.addAndGet(added) * 100) / total).toInt().coerceIn(0, 99) else 0
                    setProgressAsync(Data.Builder().putInt(PROGRESS, pct).build())
                    runCatching { notify(if (height != null) AppLocale.text("Downloading video") else AppLocale.text("Downloading audio"), pct, videoId) }
                } else done.addAndGet(added)
            }
            fetch(audioUrl, stream.headers, audioFile, onBytes)
            if (videoFile != null && videoUrl != null) fetch(videoUrl, stream.headers, videoFile, onBytes)
            notify(AppLocale.text("Saving file"), 99, videoId)
            val safeName = title.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(140).ifEmpty { videoId }
            val base = if (height != null) "$safeName [${videoId}] ${height}p" else "$safeName [${videoId}]"
            val output = File(workDir, if (height != null) "out.mp4" else "out.m4a")
            if (height != null) MediaMux.merge(videoFile!!, audioFile, output) else audioFile.copyTo(output, overwrite = true)
            val mime = if (height != null) "video/mp4" else "audio/mp4"
            val ext = if (height != null) "mp4" else "m4a"
            save(output, "$base.$ext", mime, treeUri)
            notify(AppLocale.text("Download complete"), 100, videoId)
            Result.success()
        } catch (t: Throwable) {
            runCatching { notify(if (isStopped) AppLocale.text("Download cancelled") else AppLocale.text("Download failed"), 0, videoId) }
            Result.failure(Data.Builder().putString(ERROR, t.message ?: AppLocale.text("Download failed")).build())
        } finally {
            workDir.deleteRecursively()
        }
    }

    private suspend fun fetch(url: String, headers: Map<String, String>, target: File, onBytes: suspend (Long) -> Unit) {
        val request = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.build()
        val response = appContext.graph.okHttp.newCall(request).execute()
        response.use {
            if (!it.isSuccessful) throw IllegalStateException("Download failed (${it.code})")
            val body = it.body ?: throw IllegalStateException("Empty download")
            body.byteStream().use { input ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (isStopped) throw IllegalStateException("Cancelled")
                        output.write(buffer, 0, read)
                        onBytes(read.toLong())
                    }
                }
            }
        }
    }

    private fun save(file: File, displayName: String, mime: String, treeUri: String) {
        if (treeUri.isNotBlank()) {
            val tree = Uri.parse(treeUri)
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val doc = DocumentsContract.createDocument(appContext.contentResolver, parent, mime, displayName)
                ?: throw IllegalStateException("Cannot write to the chosen folder")
            appContext.contentResolver.openOutputStream(doc)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                ?: throw IllegalStateException("Cannot write to the chosen folder")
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
                ?: throw IllegalStateException("Cannot save to Downloads")
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                ?: throw IllegalStateException("Cannot save to Downloads")
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } else {
            val dir = File(appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "Pluto").apply { mkdirs() }
            file.copyTo(File(dir, displayName), overwrite = true)
        }
    }

    private suspend fun notify(message: String, progress: Int, videoId: String) {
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
        } else ForegroundInfo(id.hashCode(), notification)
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
