package app.pluto.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.pluto.download.DownloadManager
import app.pluto.download.DownloadStatus
import app.pluto.ui.components.SheetActions
import app.pluto.ui.components.SheetRow
import app.pluto.ui.i18n.AppLocale
import app.pluto.ui.i18n.Text

@Composable
internal fun DownloadsSettings(p: SettingsPage) {
    val context = LocalContext.current
    val statuses by p.graph.downloads.statuses.collectAsState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            val name = uri.lastPathSegment?.substringAfterLast(':')?.takeIf { it.isNotBlank() } ?: "Chosen folder"
            p.set { it.copy(downloadFolder = uri.toString(), downloadFolderName = name) }
        }
    }
    SheetRow(
        "Download location",
        onClick = { picker.launch(null) },
        detail = "Where video and audio files are saved",
        value = p.s.downloadFolderName.ifBlank { DownloadManager.DEFAULT_FOLDER },
        line = false,
    )
    if (p.s.downloadFolder.isNotBlank()) {
        SheetActions(listOf("Use default folder" to { p.set { it.copy(downloadFolder = "", downloadFolderName = "") } }))
    }
    if (statuses.isNotEmpty()) {
        Column(Modifier.padding(top = 16.dp)) {
            Text("Recent downloads", style = MaterialTheme.typography.titleSmall)
            statuses.forEach { (id, st) ->
                val running = st.state == DownloadStatus.State.RUNNING || st.state == DownloadStatus.State.PAUSED ||
                    st.state == DownloadStatus.State.QUEUED || st.state == DownloadStatus.State.SAVING
                SheetRow(
                    st.title,
                    onClick = { if (running) p.graph.downloads.cancel(id) },
                    detail = if (running) "${downloadLine(st)}  ·  ${AppLocale.text("Tap to cancel")}" else downloadLine(st),
                )
            }
            SheetActions(listOf("Clear finished" to { p.graph.downloads.clearFinished() }))
        }
    }
}

private fun downloadLine(st: DownloadStatus): String {
    val percent = st.progress.toString()
    return when (st.state) {
        DownloadStatus.State.QUEUED -> AppLocale.text("Waiting to start")
        DownloadStatus.State.RUNNING -> AppLocale.format("Downloading {percent}%", "percent" to percent)
        DownloadStatus.State.PAUSED -> AppLocale.format("Paused at {percent}%", "percent" to percent)
        DownloadStatus.State.SAVING -> AppLocale.text("Saving file")
        DownloadStatus.State.DONE -> AppLocale.text("Saved to Downloads")
        DownloadStatus.State.FAILED -> st.message ?: AppLocale.text("Download failed")
    }
}
