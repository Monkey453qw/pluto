package app.pluto.watchtogether

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.pluto.ui.LocalAppState
import app.pluto.ui.components.ActionPill
import app.pluto.ui.components.ActivityIndicator
import app.pluto.ui.components.DestructiveRed
import app.pluto.ui.components.FloatingTopBar
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.PillSize
import app.pluto.ui.components.RowDivider
import app.pluto.ui.components.SHEET_GUTTER
import app.pluto.ui.components.SettingsGroup
import app.pluto.ui.components.SettingsRow
import app.pluto.ui.components.SheetNote
import app.pluto.ui.components.bottomBarsPadding
import app.pluto.ui.components.quietInk
import app.pluto.ui.components.topBarContentPadding
import app.pluto.ui.i18n.AppLocale
import app.pluto.ui.i18n.Text
import java.util.Locale

@Composable
fun WatchTogetherScreen(initialVideoId: String? = null) {
    val app = LocalAppState.current
    val room = remember(app.graph, app.connection) { WatchRoomState(app.graph, app.connection) }
    val state by room.state.collectAsState()
    val currentVideo by app.connection.current.collectAsState()
    val activeVideoId = initialVideoId ?: currentVideo?.id
    var codeInput by rememberSaveable { mutableStateOf("") }
    var advancedOpen by rememberSaveable { mutableStateOf(false) }
    var relayUrl by rememberSaveable { mutableStateOf(WatchRoomClient.DEFAULT_RELAY_URL) }
    DisposableEffect(room) {
        onDispose { room.dispose() }
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = topBarContentPadding(), bottom = bottomBarsPadding(withTabBar = true)),
        ) {
            when (state.phase) {
                ConnectionPhase.CONNECTING -> ConnectingCard()
                ConnectionPhase.CONNECTED -> if (state.inRoom) {
                    ActiveRoomContent(
                        state = state,
                        onCopyCode = {
                            val code = state.roomCode ?: return@ActiveRoomContent
                            app.activity.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(
                                ClipData.newPlainText(code, code),
                            )
                            app.notice("Room code copied")
                        },
                        onSeekBack = { room.requestSeekBy(-15_000L) },
                        onSeekForward = { room.requestSeekBy(15_000L) },
                        onSyncNow = { room.requestSeekTo(app.connection.position()) },
                        onAcceptSeek = { room.respondToSeek(it, accepted = true) },
                        onRejectSeek = { room.respondToSeek(it, accepted = false) },
                        onLeave = room::leave,
                    )
                } else {
                    ConnectingCard()
                }
                else -> LobbyContent(
                    activeVideoTitle = currentVideo?.title,
                    hasVideo = !activeVideoId.isNullOrBlank(),
                    codeInput = codeInput,
                    onCodeChange = { next ->
                        codeInput = next.uppercase().filter { it.isLetterOrDigit() }.take(WatchRoomClient.ROOM_CODE_LENGTH)
                    },
                    advancedOpen = advancedOpen,
                    onToggleAdvanced = { advancedOpen = !advancedOpen },
                    relayUrl = relayUrl,
                    onRelayUrlChange = { relayUrl = it },
                    onCreate = { room.createRoom(relayUrl, activeVideoId) },
                    onJoin = { room.joinRoom(relayUrl, codeInput) },
                )
            }
            state.status?.let { message -> SheetNote(message, modifier = Modifier.padding(top = 4.dp)) }
            state.error?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = DestructiveRed,
                    modifier = Modifier.padding(horizontal = SHEET_GUTTER, vertical = 6.dp),
                )
            }
            if (state.loadingVideo) {
                Row(
                    modifier = Modifier.padding(horizontal = SHEET_GUTTER, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ActivityIndicator(size = 18.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(text = "Loading host video…", style = MaterialTheme.typography.bodyMedium, color = quietInk())
                }
            }
        }
        FloatingTopBar(
            onBack = {
                room.leave()
                app.back()
            },
            title = "Watch together",
            showTitle = true,
        )
    }
}

@Composable
private fun ConnectingCard() {
    SettingsGroup(header = "Room", top = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            ActivityIndicator(size = 20.dp)
            Spacer(Modifier.width(12.dp))
            Text(text = "Connecting…", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun LobbyContent(
    activeVideoTitle: String?,
    hasVideo: Boolean,
    codeInput: String,
    onCodeChange: (String) -> Unit,
    advancedOpen: Boolean,
    onToggleAdvanced: () -> Unit,
    relayUrl: String,
    onRelayUrlChange: (String) -> Unit,
    onCreate: () -> Unit,
    onJoin: () -> Unit,
) {
    val createFooter = when {
        !hasVideo -> "Open a video first to create a room."
        !activeVideoTitle.isNullOrBlank() -> AppLocale.text("Starts with") + " “$activeVideoTitle”."
        else -> "Starts with the current video."
    }
    SettingsGroup(header = "Host a room", footer = createFooter, top = 16.dp) {
        Box(Modifier.padding(16.dp)) {
            ActionPill(
                text = "Create room",
                icon = OrielIcons.WatchTogether,
                onClick = onCreate,
                modifier = Modifier.fillMaxWidth(),
                filled = true,
                size = PillSize.Large,
                enabled = hasVideo,
            )
        }
    }
    SettingsGroup(header = "Join a room", footer = "Enter the 6-character code from the host.") {
        Column(Modifier.padding(16.dp)) {
            SettingsInputField(
                label = "Room code",
                value = codeInput,
                onChange = onCodeChange,
                placeholder = "ABC234",
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            )
            Spacer(Modifier.height(12.dp))
            ActionPill(
                text = "Join room",
                icon = OrielIcons.Play,
                onClick = onJoin,
                modifier = Modifier.fillMaxWidth(),
                filled = true,
                size = PillSize.Large,
                enabled = codeInput.length == WatchRoomClient.ROOM_CODE_LENGTH,
            )
        }
    }
    SettingsGroup(header = "Advanced") {
        SettingsRow(
            title = "Relay server",
            subtitle = when {
                advancedOpen -> null
                relayUrl.isBlank() -> "Not configured"
                else -> relayUrl
            },
            chevron = !advancedOpen,
            onClick = onToggleAdvanced,
        )
        if (advancedOpen) {
            RowDivider(inset = false)
            Column(Modifier.padding(16.dp)) {
                SettingsInputField(
                    label = "WebSocket relay URL (wss://)",
                    value = relayUrl,
                    onChange = onRelayUrlChange,
                    placeholder = "wss://your-worker.workers.dev",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Point this at your deployed Cloudflare Worker relay.",
                    style = MaterialTheme.typography.bodySmall,
                    color = quietInk(),
                )
            }
        }
    }
}

@Composable
private fun ActiveRoomContent(
    state: WatchRoomUiState,
    onCopyCode: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onSyncNow: () -> Unit,
    onAcceptSeek: (String) -> Unit,
    onRejectSeek: (String) -> Unit,
    onLeave: () -> Unit,
) {
    val roleLabel = if (state.role == RoomRole.HOST) "Host" else "Guest"
    val membersText = if (state.members == 1) {
        "1 viewer connected"
    } else {
        "${state.members} " + AppLocale.text("viewers connected")
    }
    SettingsGroup(header = "Room", top = 16.dp) {
        SettingsRow(
            title = state.roomCode.orEmpty(),
            subtitle = membersText,
            value = roleLabel,
            icon = OrielIcons.Copy,
            onClick = onCopyCode,
        )
        RowDivider()
        SettingsRow(title = "Leave room", icon = OrielIcons.Close, destructive = true, onClick = onLeave)
    }
    if (state.role == RoomRole.GUEST) {
        SettingsGroup(
            header = "Seek request",
            footer = "Only the host can change playback. Seek requests wait for host approval.",
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ActionPill(
                    text = "-15s",
                    icon = null,
                    onClick = onSeekBack,
                    modifier = Modifier.weight(1f),
                    filled = false,
                    size = PillSize.Medium,
                )
                ActionPill(
                    text = "+15s",
                    icon = null,
                    onClick = onSeekForward,
                    modifier = Modifier.weight(1f),
                    filled = false,
                    size = PillSize.Medium,
                )
            }
            RowDivider(inset = false)
            SettingsRow(title = "Ask host to jump to my time", icon = OrielIcons.Play, onClick = onSyncNow)
        }
    }
    if (state.role == RoomRole.HOST && state.pendingSeeks.isNotEmpty()) {
        SettingsGroup(header = "Pending seek requests") {
            state.pendingSeeks.forEachIndexed { index, req ->
                if (index > 0) RowDivider(inset = false)
                PendingSeekRow(req, onAccept = { onAcceptSeek(req.requestId) }, onReject = { onRejectSeek(req.requestId) })
            }
        }
    }
}

@Composable
private fun PendingSeekRow(req: PendingSeekRequest, onAccept: () -> Unit, onReject: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text(
            text = AppLocale.text("Guest asked to seek to") + " " + formatTime(req.positionMs),
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium, fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ActionPill(
                text = "Accept",
                icon = OrielIcons.Check,
                onClick = onAccept,
                modifier = Modifier.weight(1f),
                filled = true,
                size = PillSize.Medium,
            )
            ActionPill(
                text = "Reject",
                icon = OrielIcons.Close,
                onClick = onReject,
                modifier = Modifier.weight(1f),
                filled = false,
                size = PillSize.Medium,
            )
        }
    }
}

@Composable
private fun SettingsInputField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = quietInk(), modifier = Modifier.padding(bottom = 5.dp))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            singleLine = true,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = keyboardOptions,
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(
                    Modifier.fillMaxWidth()
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = quietInk())
                    inner()
                }
            },
        )
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.ROOT, "%02d:%02d", m, s)
}
