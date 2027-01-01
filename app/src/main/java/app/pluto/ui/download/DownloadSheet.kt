package app.pluto.ui.download

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pluto.core.model.Video
import app.pluto.core.stream.StreamQuality
import app.pluto.ui.AppState
import app.pluto.ui.i18n.Text
import app.pluto.ui.components.ActivityIndicator
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.OrielSheet
import app.pluto.ui.components.SHEET_GUTTER
import app.pluto.ui.components.SheetNote
import app.pluto.ui.components.SheetTitle
import app.pluto.ui.components.quietInk

private enum class DownloadMode { VIDEO, AUDIO }

@Composable
fun DownloadSheet(app: AppState, video: Video, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val notifyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun askNotifyPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    var mode by remember { mutableStateOf<DownloadMode?>(null) }
    var heights by remember { mutableStateOf<List<Int>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(video.id, mode) {
        if (mode == DownloadMode.VIDEO && heights == null) {
            failed = false
            val result = app.graph.downloads.videoHeights(video.id)
            heights = result.getOrNull()
            failed = result.isFailure
        }
    }
    OrielSheet(onDismiss) {
        SheetTitle("Download", onBack = mode?.let { { mode = null } })
        AnimatedContent(
            targetState = mode,
            transitionSpec = {
                (slideInHorizontally { it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 } + fadeOut())
            },
            label = "download-panel",
        ) { shown ->
            when (shown) {
                null -> TypeTiles(onVideo = { mode = DownloadMode.VIDEO }, onAudio = { mode = DownloadMode.AUDIO })
                DownloadMode.VIDEO -> {
                    val list = heights
                    when {
                        failed -> QualityMessage("Could not load video qualities. Check your connection and try again.") {
                            heights = null
                            mode = null
                        }
                        list == null -> Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) { ActivityIndicator() }
                        list.isEmpty() -> QualityMessage("No qualities found for this video.") { mode = null }
                        else -> Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                            list.forEach { h ->
                                QualityRow(if (h >= 2160) "${h}p (4K)" else "${h}p") {
                                    askNotifyPermission()
                                    app.graph.downloads.start(video.id, video.title, h)
                                    onDismiss()
                                    app.notice("Download started")
                                }
                            }
                        }
                    }
                }
                DownloadMode.AUDIO -> Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                    listOf(
                        Triple(StreamQuality.HIGH, "High quality", "Best audio quality"),
                        Triple(StreamQuality.AUTO, "Normal quality", "Smaller file"),
                        Triple(StreamQuality.LOW, "Low quality", "Saves data"),
                    ).forEach { (q, title, detail) ->
                        QualityRow(title, detail) {
                            askNotifyPermission()
                            app.graph.downloads.start(video.id, video.title, null, q)
                            onDismiss()
                            app.notice("Download started")
                        }
                    }
                }
            }
        }
        SheetNote("Downloads continue in the background after this panel closes. Progress shows in the status bar.")
    }
}

@Composable
private fun TypeTiles(onVideo: () -> Unit, onAudio: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = SHEET_GUTTER, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TypeTile("Video", "Video with sound", OrielIcons.Play, onVideo, Modifier.weight(1f))
        TypeTile("Audio", "Sound only", OrielIcons.AudioOnly, onAudio, Modifier.weight(1f))
    }
}

@Composable
private fun TypeTile(title: String, detail: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.height(132.dp).clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
            .clickable(onClick = onClick).padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
        }
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = quietInk())
        }
    }
}

@Composable
private fun QualityRow(title: String, detail: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = SHEET_GUTTER, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = quietInk()) }
        }
        Icon(OrielIcons.Download, null, tint = quietInk(), modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun QualityMessage(message: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = SHEET_GUTTER, vertical = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = quietInk())
        Spacer(Modifier.height(10.dp))
        Text("Try again", style = MaterialTheme.typography.labelLarge, modifier = Modifier.clickable(onClick = onRetry).padding(8.dp))
    }
}
