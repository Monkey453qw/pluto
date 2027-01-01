package app.pluto.ui.tv

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import app.pluto.AppGraph
import app.pluto.core.model.Video
import app.pluto.playback.PlayerConnection
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.i18n.Text
import app.pluto.ui.player.WatchModel
import app.pluto.ui.player.enterPip
import app.pluto.ui.player.speedLabel
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accent
import app.pluto.watchtogether.ConnectionPhase
import app.pluto.watchtogether.WatchRoomClient
import app.pluto.watchtogether.WatchRoomState

private val SettingsSheetWidth = 420.dp

@Composable
internal fun TvWatchSettingsSheet(
    pane: TvSettingsSubPane,
    onSelectPane: (TvSettingsSubPane) -> Unit,
    onClose: () -> Unit,
    graph: AppGraph,
    connection: PlayerConnection,
    watchModel: WatchModel,
    watchRoom: WatchRoomState,
    currentVideo: Video,
    positionMs: Long,
    modifier: Modifier = Modifier,
) {
    val firstRequester = remember { FocusRequester() }
    LaunchedEffect(pane) {
        withFrameNanos { }
        runCatching { firstRequester.requestFocus() }
    }

    Column(
        modifier = modifier
            .width(SettingsSheetWidth)
            .fillMaxHeight()
            .tvPanelArrival()
            .tvPanelSurface(shape = TvStyle.panelShape(), overVideo = true)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TvSettingsSheetHeader(
            pane = pane,
            onBack = { onSelectPane(TvSettingsSubPane.HOME) },
            onClose = onClose,
        )
        TvSettingsSheetBody(
            pane = pane,
            firstRequester = firstRequester,
            onSelectPane = onSelectPane,
            onClose = onClose,
            graph = graph,
            connection = connection,
            watchModel = watchModel,
            watchRoom = watchRoom,
            currentVideo = currentVideo,
            positionMs = positionMs,
        )
    }
}

@Composable
private fun TvSettingsSheetHeader(
    pane: TvSettingsSubPane,
    onBack: () -> Unit,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (pane != TvSettingsSubPane.HOME) {
                TvWatchTabChip(label = "Back", selected = false, onClick = onBack)
            }
            Text(
                text = pane.label,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TvWatchTabChip(label = "Close", selected = false, onClick = onClose)
    }
}

@Composable
private fun TvSettingsSheetBody(
    pane: TvSettingsSubPane,
    firstRequester: FocusRequester,
    onSelectPane: (TvSettingsSubPane) -> Unit,
    onClose: () -> Unit,
    graph: AppGraph,
    connection: PlayerConnection,
    watchModel: WatchModel,
    watchRoom: WatchRoomState,
    currentVideo: Video,
    positionMs: Long,
) {
    val captions by watchModel.captions.collectAsState()
    val watchState by watchModel.state.collectAsState()
    val audioTracks by connection.audioTracks.collectAsState()
    val chapters = remember(watchState.page?.chapters) {
        watchState.page?.chapters.orEmpty().distinctBy { it.startMs }
    }
    val backHome: () -> Unit = { onSelectPane(TvSettingsSubPane.HOME) }

    when (pane) {
        TvSettingsSubPane.HOME -> TvSettingsHomeList(
            graph = graph,
            connection = connection,
            watchModel = watchModel,
            firstRequester = firstRequester,
            onSelectPane = onSelectPane,
            onClose = onClose,
        )
        TvSettingsSubPane.SPEED -> {
            val speed by connection.speed.collectAsState()
            TvSpeedList(connection, speed, firstRequester, backHome)
        }
        TvSettingsSubPane.QUALITY -> TvQualityList(graph, connection, currentVideo, firstRequester, backHome)
        TvSettingsSubPane.CAPTIONS -> TvCaptionsList(graph, watchModel, captions, firstRequester, backHome)
        TvSettingsSubPane.AUDIO -> TvAudioList(connection, audioTracks, firstRequester, backHome)
        TvSettingsSubPane.SLEEP -> TvSleepTimerList(connection, firstRequester, backHome)
        TvSettingsSubPane.CHAPTERS -> {
            if (chapters.isEmpty()) {
                TvStateView(
                    state = TvContentState.Empty("Chapters"),
                    focusRequester = firstRequester,
                    fillMaxSize = false,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
            } else {
                TvChaptersList(chapters, positionMs, firstRequester) { ms ->
                    connection.seekTo(ms)
                    onClose()
                }
            }
        }
        TvSettingsSubPane.WATCH_TOGETHER -> TvWatchTogetherPane(
            watchRoom = watchRoom,
            currentVideoId = currentVideo.id,
            firstRequester = firstRequester,
        )
    }
}

@Composable
private fun TvSettingsHomeList(
    graph: AppGraph,
    connection: PlayerConnection,
    watchModel: WatchModel,
    firstRequester: FocusRequester,
    onSelectPane: (TvSettingsSubPane) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val settings by graph.settings.state.collectAsState()
    val captions by watchModel.captions.collectAsState()
    val watchState by watchModel.state.collectAsState()
    val speed by connection.speed.collectAsState()
    val chosenHeight by connection.heightOverride.collectAsState()
    val audioOnly by connection.audioOnly.collectAsState()
    val isLive by connection.isLive.collectAsState()
    val repeat by connection.repeat.collectAsState()
    val audioTracks by connection.audioTracks.collectAsState()
    val sleepAt by connection.sleepAt.collectAsState()
    val sleepAtEnd by connection.sleepAtEnd.collectAsState()
    val videoSize by connection.videoSize.collectAsState()
    var pipNotice by remember { mutableStateOf<String?>(null) }

    val chapterCount = watchState.page?.chapters.orEmpty().distinctBy { it.startMs }.size
    val qualityValue = TvWatchLogic.qualityChipLabel(chosenHeight, null, audioOnly, isLive)
    val captionsValue = captions.selected?.name ?: if (captions.tracks.isEmpty()) "None" else "Off"
    val sleepValue = remember(sleepAt, sleepAtEnd) {
        TvWatchLogic.sleepSummary(sleepAt, sleepAtEnd, System.currentTimeMillis())
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "set-speed") {
            TvSettingsNavRow(
                OrielIcons.Speed, "Speed", speedLabel(speed),
                modifier = Modifier.focusRequester(firstRequester),
            ) { onSelectPane(TvSettingsSubPane.SPEED) }
        }
        item(key = "set-quality") {
            TvSettingsNavRow(OrielIcons.Quality, "Quality", qualityValue) {
                onSelectPane(TvSettingsSubPane.QUALITY)
            }
        }
        item(key = "set-captions") {
            TvSettingsNavRow(OrielIcons.Captions, "Captions", captionsValue) {
                watchModel.wantExtras()
                onSelectPane(TvSettingsSubPane.CAPTIONS)
            }
        }
        if (audioTracks.size > 1) {
            item(key = "set-audio") {
                val selectedName = audioTracks.firstOrNull { it.selected }?.name ?: "Original"
                TvSettingsNavRow(OrielIcons.Language, "Audio", selectedName) {
                    onSelectPane(TvSettingsSubPane.AUDIO)
                }
            }
        }
        item(key = "set-sleep") {
            TvSettingsNavRow(OrielIcons.Sleep, "Sleep timer", sleepValue) {
                onSelectPane(TvSettingsSubPane.SLEEP)
            }
        }
        item(key = "set-chapters") {
            TvSettingsNavRow(OrielIcons.Chapters, "Chapters & Ask", if (chapterCount > 0) "$chapterCount" else "Timestamps") {
                onSelectPane(TvSettingsSubPane.CHAPTERS)
            }
        }
        item(key = "set-wt") {
            TvSettingsNavRow(OrielIcons.WatchTogether, "Watch together", "Host or join") {
                onSelectPane(TvSettingsSubPane.WATCH_TOGETHER)
            }
        }
        item(key = "set-audio-only") {
            TvSettingsToggleRow(OrielIcons.AudioOnly, "Audio only", audioOnly) {
                connection.setAudioOnly(!audioOnly)
            }
        }
        item(key = "set-loop") {
            TvSettingsToggleRow(OrielIcons.Loop, "Loop", repeat == Player.REPEAT_MODE_ONE) {
                connection.toggleLoop()
            }
        }
        item(key = "set-autoplay") {
            TvSettingsToggleRow(OrielIcons.Autoplay, "Autoplay", settings.autoplay) {
                graph.settings.update { it.copy(autoplay = !it.autoplay) }
            }
        }
        item(key = "set-float") {
            TvSettingsNavRow(OrielIcons.Pip, "Float", pipNotice.orEmpty()) {
                val activity = context.unwrapActivity()
                if (activity != null && enterPip(activity, videoSize)) {
                    onClose()
                } else {
                    pipNotice = "Not supported on this device"
                }
            }
        }
        item(key = "set-ambient") {
            TvSettingsToggleRow(
                icon = OrielIcons.Liquid,
                label = "Ambient light",
                checked = settings.ambientLight,
                detail = "Soft glow around the video in landscape",
            ) {
                graph.settings.update { it.copy(ambientLight = !it.ambientLight) }
            }
        }
    }
}

@Composable
private fun TvSleepTimerList(
    connection: PlayerConnection,
    firstRequester: FocusRequester,
    onDone: () -> Unit,
) {
    val sleepAt by connection.sleepAt.collectAsState()
    val sleepAtEnd by connection.sleepAtEnd.collectAsState()
    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item(key = "sleep-off") {
            TvSettingsToggleRow(
                icon = OrielIcons.Sleep,
                label = "Off",
                checked = sleepAt == null && !sleepAtEnd,
                modifier = Modifier.focusRequester(firstRequester),
                onToggle = { connection.cancelSleepTimer(); onDone() },
            )
        }
        TvWatchLogic.sleepDurationsMinutes.forEach { mins ->
            item(key = "sleep-$mins") {
                TvSettingsNavRow(OrielIcons.Sleep, "$mins minutes", "") {
                    connection.setSleepTimer(mins)
                    onDone()
                }
            }
        }
        item(key = "sleep-end") {
            TvSettingsToggleRow(
                icon = OrielIcons.Sleep,
                label = "End of video",
                checked = sleepAtEnd,
                onToggle = { connection.sleepAtEndOfVideo(); onDone() },
            )
        }
    }
}

@Composable
private fun TvWatchTogetherPane(
    watchRoom: WatchRoomState,
    currentVideoId: String,
    firstRequester: FocusRequester,
) {
    val state by watchRoom.state.collectAsState()
    val clipboard = LocalClipboardManager.current
    var codeInput by remember { mutableStateOf("") }
    var statusNotice by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (state.phase == ConnectionPhase.CONNECTED && state.inRoom) {
            Text(
                text = "Room code",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = state.roomCode.orEmpty(),
                style = MaterialTheme.typography.headlineSmall,
                color = accent(),
            )
            TvSettingsNavRow(
                OrielIcons.Copy, "Room code", state.roomCode.orEmpty(),
                modifier = Modifier.focusRequester(firstRequester),
            ) {
                state.roomCode?.let {
                    clipboard.setText(AnnotatedString(it))
                    statusNotice = "Room code copied"
                }
            }
            if (state.canControl) {
                TvSettingsNavRow(OrielIcons.Close, "End room", "") { watchRoom.endRoom() }
            }
            TvSettingsNavRow(OrielIcons.Back, "Leave room", "") { watchRoom.leave() }
        } else {
            TvSettingsNavRow(
                OrielIcons.WatchTogether, "Create room", "Host or join",
                modifier = Modifier.focusRequester(firstRequester),
            ) {
                watchRoom.createRoom(WatchRoomClient.DEFAULT_RELAY_URL, currentVideoId)
            }
            Text(
                text = codeInput.ifBlank { "Enter room code" },
                style = MaterialTheme.typography.titleMedium,
                color = if (codeInput.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            TvOnScreenKeyboard(
                onKey = { key ->
                    val next = TvKeyboardLogic.applyKey(codeInput, key)
                    codeInput = next.uppercase().filter { it.isLetterOrDigit() }.take(WatchRoomClient.ROOM_CODE_LENGTH)
                },
                onSubmit = {
                    if (codeInput.length == WatchRoomClient.ROOM_CODE_LENGTH) {
                        watchRoom.joinRoom(WatchRoomClient.DEFAULT_RELAY_URL, codeInput)
                    }
                },
                submitLabel = "Join room",
            )
        }
        (statusNotice ?: state.error ?: state.status)?.takeIf { it.isNotBlank() }?.let { msg ->
            Spacer(Modifier.height(2.dp))
            Text(text = msg, style = MaterialTheme.typography.labelMedium, color = accent())
        }
    }
}

@Composable
private fun TvSettingsNavRow(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val fg by animateColorAsState(
        if (focused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        TvStyle.colorSpec(),
        label = "tvSetNavFg",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = if (value.isBlank()) label else "$label, $value" }
            .onFocusChanged { focused = it.isFocused }
            .tvCardSurface(shape = TvStyle.rowShape(), focused = focused, selected = false)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (value.isNotBlank()) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = if (focused) fg else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TvSettingsToggleRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    detail: String? = null,
    onToggle: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val fg = if (focused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = "$label, ${if (checked) "On" else "Off"}" }
            .onFocusChanged { focused = it.isFocused }
            .tvCardSurface(shape = TvStyle.rowShape(), focused = focused, selected = checked)
            .clickable(interactionSource = interaction, indication = TilePress, role = Role.Switch, onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (checked && !focused) accent() else fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = fg)
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (focused) fg else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            text = if (checked) "On" else "Off",
            style = MaterialTheme.typography.labelMedium,
            color = if (checked && !focused) accent() else fg,
            modifier = Modifier.tvChipSurface(shape = CircleShape, focused = false, selected = checked).padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

private tailrec fun Context.unwrapActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.unwrapActivity()
    else -> null
}
