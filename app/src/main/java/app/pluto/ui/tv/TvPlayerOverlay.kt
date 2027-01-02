package app.pluto.ui.tv

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pluto.core.model.Video
import app.pluto.ui.components.ActivityIndicator
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.i18n.Text
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accent
import app.pluto.ui.theme.fade

private val FullscreenMarginH = 48.dp
private val FullscreenMarginV = 27.dp
private val InlineMarginH = 16.dp
private val InlineMarginV = 12.dp
private val SeekBarTrackHeight = 6.dp
private val SeekBarThumbSize = 14.dp
private val CenterBadgeSize = 68.dp

internal data class TvOverlayState(
    val video: Video,
    val progress: TvPlayerProgress,
    val isLive: Boolean,
    val playWhenReady: Boolean,
    val buffering: Boolean,
    val ended: Boolean,
    val error: String?,
    val controlsVisible: Boolean,
    val speedText: String? = null,
    val qualityText: String? = null,
    val captionsOn: Boolean = false,
    val fullscreen: Boolean = true,
    val showTopTitle: Boolean = true,
    val repeatOn: Boolean = false,
    val locked: Boolean = false,
    val adaptingText: String? = null,
)

internal data class TvOverlayChipActions(
    val onOpenSpeed: (() -> Unit)? = null,
    val onOpenQuality: (() -> Unit)? = null,
    val onOpenCaptions: (() -> Unit)? = null,
    val onToggleFullscreen: (() -> Unit)? = null,
    val onOpenSettings: (() -> Unit)? = null,
    val onOpenComments: (() -> Unit)? = null,
    val onOpenChat: (() -> Unit)? = null,
    val onPrevious: (() -> Unit)? = null,
    val onNext: (() -> Unit)? = null,
    val onToggleRepeat: (() -> Unit)? = null,
    val onPip: (() -> Unit)? = null,
    val onToggleLock: (() -> Unit)? = null,
)

@Composable
internal fun TvPlayerOverlay(
    state: TvOverlayState,
    onTogglePlay: () -> Unit,
    onRetry: () -> Unit,
    chipActions: TvOverlayChipActions = TvOverlayChipActions(),
) {
    val error = state.error
    val showChrome = state.controlsVisible || error != null || state.locked
    val fadeMs = TvStyle.overlayFadeMs()

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(fade(fadeMs)),
            exit = fadeOut(fade(fadeMs)),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (state.locked && error == null) {
                TvLockedOverlay(onUnlock = chipActions.onToggleLock ?: {})
            } else {
                TvPlayerScrims(state = state, onTogglePlay = onTogglePlay, chipActions = chipActions)
            }
        }
        if (!state.locked || error != null) {
            TvPlayerCenterState(
                state = state,
                onTogglePlay = onTogglePlay,
                onRetry = onRetry,
                chipActions = chipActions,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

@Composable
private fun TvLockedOverlay(onUnlock: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().padding(FullscreenMarginH, FullscreenMarginV)) {
        TvOverlayChip(
            label = "Unlock",
            icon = Icons.Rounded.LockOpen,
            contentDesc = "Unlock",
            selected = true,
            onClick = onUnlock,
            modifier = Modifier.align(Alignment.TopEnd),
        )
    }
}

@Composable
private fun TvPlayerCenterState(
    state: TvOverlayState,
    onTogglePlay: () -> Unit,
    onRetry: () -> Unit,
    chipActions: TvOverlayChipActions,
    modifier: Modifier = Modifier,
) {
    val error = state.error
    when {
        error != null -> TvPlayerErrorCard(message = error, onRetry = onRetry, modifier = modifier)
        state.buffering -> TvBufferingState(showLabel = state.controlsVisible, modifier = modifier)
        state.controlsVisible && state.fullscreen -> TvFullscreenTransport(state, onTogglePlay, chipActions, modifier)
        state.controlsVisible -> TvCenterPlayBadge(state.playWhenReady, state.ended, onTogglePlay, modifier)
    }
}

@Composable
private fun TvFullscreenTransport(
    state: TvOverlayState,
    onTogglePlay: () -> Unit,
    chipActions: TvOverlayChipActions,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        if (chipActions.onPrevious != null) {
            TvOverlayChip(label = null, icon = OrielIcons.Previous, contentDesc = "Previous", selected = false, onClick = chipActions.onPrevious)
        }
        TvCenterPlayBadge(playWhenReady = state.playWhenReady, ended = state.ended, onClick = onTogglePlay)
        if (chipActions.onNext != null) {
            TvOverlayChip(label = null, icon = OrielIcons.Next, contentDesc = "Next", selected = false, onClick = chipActions.onNext)
        }
    }
}

@Composable
private fun TvBufferingState(showLabel: Boolean, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ActivityIndicator(size = 36.dp)
        if (showLabel) {
            Text("Buffering…", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
        }
    }
}

@Composable
private fun TvPlayerScrims(
    state: TvOverlayState,
    onTogglePlay: () -> Unit,
    chipActions: TvOverlayChipActions,
) {
    val scrim = MaterialTheme.colorScheme.scrim
    val padH = if (state.fullscreen) FullscreenMarginH else InlineMarginH
    val padV = if (state.fullscreen) FullscreenMarginV else InlineMarginV
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to scrim.copy(alpha = if (state.showTopTitle) 0.72f else 0.16f),
                    0.35f to scrim.copy(alpha = 0f),
                    0.58f to scrim.copy(alpha = 0f),
                    1f to scrim.copy(alpha = 0.84f),
                ),
            )
            .padding(horizontal = padH, vertical = padV),
        verticalArrangement = if (state.showTopTitle) Arrangement.SpaceBetween else Arrangement.Bottom,
    ) {
        if (state.showTopTitle) {
            TvPlayerTopBar(video = state.video, state = state, chipActions = chipActions)
        }
        TvPlayerBottomBar(state = state, onTogglePlay = onTogglePlay, chipActions = chipActions)
    }
}

@Composable
private fun TvPlayerTopBar(video: Video, state: TvOverlayState, chipActions: TvOverlayChipActions) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            video.channel?.name?.takeIf { it.isNotBlank() }?.let { channelName ->
                Spacer(Modifier.height(4.dp))
                Text(
                    text = channelName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (state.fullscreen) {
            TvFullscreenTopActions(repeatOn = state.repeatOn, chipActions = chipActions)
        }
    }
}

@Composable
private fun TvFullscreenTopActions(repeatOn: Boolean, chipActions: TvOverlayChipActions) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        chipActions.onToggleRepeat?.let {
            TvOverlayChip(null, if (repeatOn) OrielIcons.Loop else OrielIcons.Repeat, "Repeat", repeatOn, it)
        }
        chipActions.onPip?.let {
            TvOverlayChip(null, OrielIcons.Pip, "Picture-in-picture", false, it)
        }
        chipActions.onToggleLock?.let {
            TvOverlayChip(null, Icons.Rounded.Lock, "Lock", false, it)
        }
        chipActions.onOpenSettings?.let {
            TvOverlayChip(null, OrielIcons.Settings, "Settings", false, it)
        }
    }
}

private data class TvOverlayChipSpec(
    val key: String,
    val label: String,
    val icon: ImageVector?,
    val selected: Boolean,
    val onClick: () -> Unit,
)

private fun buildOverlayChips(
    state: TvOverlayState,
    onTogglePlay: () -> Unit,
    chipActions: TvOverlayChipActions,
): List<TvOverlayChipSpec> = buildList {
    add(TvOverlayChipSpec("bar-time", timeChipLabel(state.progress, state.isLive), null, state.isLive, onTogglePlay))
    val quality = state.qualityText
    if (quality != null && chipActions.onOpenQuality != null) {
        add(TvOverlayChipSpec("bar-quality", quality, OrielIcons.Quality, false, chipActions.onOpenQuality))
    }
    val speed = state.speedText
    if (speed != null && chipActions.onOpenSpeed != null) {
        add(TvOverlayChipSpec("bar-speed", speed, OrielIcons.Speed, false, chipActions.onOpenSpeed))
    }
    val statusLabel = statusLabelFor(state)
    if (statusLabel != null && !state.isLive) {
        add(TvOverlayChipSpec("bar-status", statusLabel, null, false, onTogglePlay))
    }
    if (chipActions.onOpenCaptions != null) {
        val capIcon = if (state.captionsOn) OrielIcons.Captions else OrielIcons.CaptionsOff
        add(TvOverlayChipSpec("bar-captions", "Captions", capIcon, state.captionsOn, chipActions.onOpenCaptions))
    }
    if (chipActions.onOpenChat != null) {
        add(TvOverlayChipSpec("bar-chat", "Live chat", OrielIcons.LiveChat, false, chipActions.onOpenChat))
    }
    if (chipActions.onOpenComments != null) {
        add(TvOverlayChipSpec("bar-comments", "Comments", OrielIcons.Comments, false, chipActions.onOpenComments))
    }
    if (!state.fullscreen && chipActions.onOpenSettings != null) {
        add(TvOverlayChipSpec("bar-settings", "Settings", OrielIcons.Settings, false, chipActions.onOpenSettings))
    }
}

@Composable
private fun TvPlayerBottomBar(
    state: TvOverlayState,
    onTogglePlay: () -> Unit,
    chipActions: TvOverlayChipActions,
) {
    val chips = buildOverlayChips(state, onTogglePlay, chipActions)
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TvPlayerSeekBar(progress = state.progress)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
            ) {
                chips.forEach { spec ->
                    item(key = spec.key) {
                        TvOverlayChip(spec.label, spec.icon, spec.label, spec.selected, spec.onClick)
                    }
                }
            }
            if (chipActions.onToggleFullscreen != null) {
                val fsLabel = if (state.fullscreen) "Exit fullscreen" else "Fullscreen"
                TvOverlayChip(
                    label = null,
                    icon = if (state.fullscreen) OrielIcons.FullscreenExit else OrielIcons.Fullscreen,
                    contentDesc = fsLabel,
                    selected = false,
                    onClick = chipActions.onToggleFullscreen,
                )
            }
        }
        if (state.fullscreen && !state.adaptingText.isNullOrBlank()) {
            Text(
                text = state.adaptingText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TvOverlayChip(
    label: String?,
    icon: ImageVector?,
    contentDesc: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val targetTint = when {
        focused -> MaterialTheme.colorScheme.onPrimary
        selected -> accent()
        else -> MaterialTheme.colorScheme.onSurface
    }
    val tint by animateColorAsState(targetTint, TvStyle.colorSpec(), label = "tvOverlayChipFg")
    Row(
        modifier = modifier
            .semantics { contentDescription = contentDesc }
            .onFocusChanged { focused = it.isFocused }
            .tvOverlayPillSurface(shape = CircleShape, focused = focused || selected, alpha = if (focused) 0.92f else 0.68f)
            .clickable(interactionSource = interaction, indication = TilePress, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (label == null) 10.dp else 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        if (!label.isNullOrBlank()) Text(label, style = MaterialTheme.typography.labelMedium, color = tint, maxLines = 1)
    }
}

@Composable
private fun TvPlayerSeekBar(progress: TvPlayerProgress) {
    val accentColor = accent()
    val trackInk = MaterialTheme.colorScheme.onBackground
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(SeekBarThumbSize), contentAlignment = Alignment.CenterStart) {
        Box(modifier = Modifier.fillMaxWidth().height(SeekBarTrackHeight).clip(CircleShape).background(trackInk.copy(alpha = 0.25f))) {
            Box(modifier = Modifier.fillMaxWidth(progress.bufferedFraction).height(SeekBarTrackHeight).clip(CircleShape).background(trackInk.copy(alpha = 0.55f)))
            Box(modifier = Modifier.fillMaxWidth(progress.playedFraction).height(SeekBarTrackHeight).clip(CircleShape).background(accentColor))
        }
        val thumbOffset = (maxWidth - SeekBarThumbSize).coerceAtLeast(0.dp) * progress.playedFraction
        Box(modifier = Modifier.offset(x = thumbOffset).size(SeekBarThumbSize).clip(CircleShape).background(accentColor))
    }
}

@Composable
private fun TvCenterPlayBadge(
    playWhenReady: Boolean,
    ended: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val icon = when {
        ended -> OrielIcons.Replay
        playWhenReady -> OrielIcons.Pause
        else -> OrielIcons.Play
    }
    val label = when {
        ended -> "Replay"
        playWhenReady -> "Pause"
        else -> "Play"
    }
    Box(
        modifier = modifier
            .size(CenterBadgeSize)
            .tvOverlayPillSurface(shape = CircleShape, focused = true, alpha = 0.62f)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = TilePress, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(34.dp))
    }
}

@Composable
private fun TvPlayerErrorCard(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val shape = TvStyle.panelShape()
    Column(
        modifier = modifier.tvPanelArrival().tvPanelSurface(shape = shape, overVideo = true).padding(horizontal = 36.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(if (isOfflineError(message)) OrielIcons.Offline else OrielIcons.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
        Text(message.ifBlank { "Playback failed." }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
        Row(
            modifier = Modifier
                .tvChipSurface(shape = CircleShape, focused = true, selected = false)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = TilePress, role = Role.Button, onClick = onRetry)
                .padding(horizontal = 24.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Spacer(Modifier.width(2.dp))
            Text("Try again", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary)
            Spacer(Modifier.width(2.dp))
        }
    }
}

private fun timeChipLabel(progress: TvPlayerProgress, isLive: Boolean): String = when {
    isLive -> "Live"
    progress.durationMs > 0L -> "${TvPlayerLogic.formatTime(progress.positionMs)} / ${TvPlayerLogic.formatTime(progress.durationMs)}"
    else -> TvPlayerLogic.formatTime(progress.positionMs)
}

private fun statusLabelFor(state: TvOverlayState): String? = when {
    state.ended -> "Ended"
    state.buffering -> "Buffering…"
    !state.playWhenReady -> "Paused"
    else -> null
}
