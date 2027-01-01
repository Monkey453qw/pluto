package app.pluto.ui.tv

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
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

private val PlayerHorizontalMargin = 48.dp
private val PlayerVerticalMargin = 27.dp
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
)

@Composable
internal fun TvPlayerOverlay(
    state: TvOverlayState,
    onTogglePlay: () -> Unit,
    onRetry: () -> Unit,
    onOpenOptions: (() -> Unit)? = null,
    onOpenComments: (() -> Unit)? = null,
    onOpenChat: (() -> Unit)? = null,
) {
    val error = state.error
    val showChrome = state.controlsVisible || error != null
    val fadeMs = TvStyle.overlayFadeMs()

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(fade(fadeMs)),
            exit = fadeOut(fade(fadeMs)),
            modifier = Modifier.fillMaxSize(),
        ) {
            TvPlayerScrims(
                state = state,
                onTogglePlay = onTogglePlay,
                onOpenOptions = onOpenOptions,
                onOpenComments = onOpenComments,
                onOpenChat = onOpenChat,
            )
        }
        TvPlayerCenterState(
            state = state,
            onTogglePlay = onTogglePlay,
            onRetry = onRetry,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@Composable
private fun TvPlayerCenterState(
    state: TvOverlayState,
    onTogglePlay: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val error = state.error
    when {
        error != null -> TvPlayerErrorCard(
            message = error,
            onRetry = onRetry,
            modifier = modifier,
        )
        state.buffering -> TvBufferingState(
            showLabel = state.controlsVisible,
            modifier = modifier,
        )
        state.controlsVisible -> TvCenterPlayBadge(
            playWhenReady = state.playWhenReady,
            ended = state.ended,
            onClick = onTogglePlay,
            modifier = modifier,
        )
    }
}

@Composable
private fun TvBufferingState(
    showLabel: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ActivityIndicator(size = 36.dp)
        if (showLabel) {
            Text(
                text = "Buffering…",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

@Composable
private fun TvPlayerScrims(
    state: TvOverlayState,
    onTogglePlay: () -> Unit,
    onOpenOptions: (() -> Unit)?,
    onOpenComments: (() -> Unit)?,
    onOpenChat: (() -> Unit)?,
) {
    val scrim = MaterialTheme.colorScheme.scrim
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to scrim.copy(alpha = 0.72f),
                    0.35f to scrim.copy(alpha = 0f),
                    0.62f to scrim.copy(alpha = 0f),
                    1f to scrim.copy(alpha = 0.82f),
                ),
            )
            .padding(horizontal = PlayerHorizontalMargin, vertical = PlayerVerticalMargin),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        TvPlayerTopBar(video = state.video)
        TvPlayerBottomBar(
            state = state,
            onTogglePlay = onTogglePlay,
            onOpenOptions = onOpenOptions,
            onOpenComments = onOpenComments,
            onOpenChat = onOpenChat,
        )
    }
}

@Composable
private fun TvPlayerTopBar(video: Video) {
    Column(modifier = Modifier.fillMaxWidth()) {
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
}

@Composable
private fun TvPlayerBottomBar(
    state: TvOverlayState,
    onTogglePlay: () -> Unit,
    onOpenOptions: (() -> Unit)?,
    onOpenComments: (() -> Unit)?,
    onOpenChat: (() -> Unit)?,
) {
    val statusLabel = statusLabelFor(state)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TvTimeReadout(
                positionMs = state.progress.positionMs,
                durationMs = state.progress.durationMs,
                isLive = state.isLive,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (statusLabel != null) {
                    TvOverlayPill(
                        label = statusLabel,
                        highlighted = state.isLive,
                        onClick = onTogglePlay,
                    )
                }
                if (onOpenChat != null) {
                    TvOverlayPill(
                        label = "Live chat",
                        highlighted = false,
                        onClick = onOpenChat,
                    )
                }
                if (onOpenComments != null) {
                    TvOverlayPill(
                        label = "Comments",
                        highlighted = false,
                        onClick = onOpenComments,
                    )
                }
                if (onOpenOptions != null) {
                    TvOverlayPill(
                        label = "Options",
                        highlighted = false,
                        onClick = onOpenOptions,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        TvPlayerSeekBar(progress = state.progress)
    }
}

@Composable
private fun TvOverlayPill(
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = if (highlighted) accent() else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
        modifier = Modifier
            .tvOverlayPillSurface(shape = CircleShape, focused = highlighted, alpha = 0.6f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = TilePress,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

@Composable
private fun TvTimeReadout(
    positionMs: Long,
    durationMs: Long,
    isLive: Boolean,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = TvPlayerLogic.formatTime(positionMs),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (!isLive && durationMs > 0L) {
            Text(
                text = "/ ${TvPlayerLogic.formatTime(durationMs)}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f),
            )
        }
    }
}

@Composable
private fun TvPlayerSeekBar(progress: TvPlayerProgress) {
    val accentColor = accent()
    val trackInk = MaterialTheme.colorScheme.onBackground
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(SeekBarThumbSize),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(SeekBarTrackHeight)
                .clip(CircleShape)
                .background(trackInk.copy(alpha = 0.25f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.bufferedFraction)
                    .height(SeekBarTrackHeight)
                    .clip(CircleShape)
                    .background(trackInk.copy(alpha = 0.55f)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.playedFraction)
                    .height(SeekBarTrackHeight)
                    .clip(CircleShape)
                    .background(accentColor),
            )
        }
        val thumbOffset = (maxWidth - SeekBarThumbSize).coerceAtLeast(0.dp) * progress.playedFraction
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(SeekBarThumbSize)
                .clip(CircleShape)
                .background(accentColor),
        )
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
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = TilePress,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(34.dp),
        )
    }
}

@Composable
private fun TvPlayerErrorCard(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = TvStyle.panelShape()
    Column(
        modifier = modifier
            .tvPanelArrival()
            .tvPanelSurface(shape = shape, overVideo = true)
            .padding(horizontal = 36.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = if (isOfflineError(message)) OrielIcons.Offline else OrielIcons.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(32.dp),
        )
        Text(
            text = message.ifBlank { "Playback failed." },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Row(
            modifier = Modifier
                .tvChipSurface(shape = CircleShape, focused = true, selected = false)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = TilePress,
                    role = Role.Button,
                    onClick = onRetry,
                )
                .padding(horizontal = 24.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Spacer(Modifier.width(2.dp))
            Text(
                text = "Try again",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(Modifier.width(2.dp))
        }
    }
}

private fun statusLabelFor(state: TvOverlayState): String? = when {
    state.isLive -> "Live"
    state.ended -> "Ended"
    state.buffering -> "Buffering…"
    !state.playWhenReady -> "Paused"
    else -> null
}
