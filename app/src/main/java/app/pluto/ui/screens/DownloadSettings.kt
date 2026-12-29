package app.pluto.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import app.pluto.ui.components.SheetActions
import app.pluto.ui.components.SheetRow
import app.pluto.download.DownloadManager

@Composable
internal fun DownloadsSettings(p: SettingsPage) {
    val context = LocalContext.current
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
}
