package app.pluto.ui.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.VolumeOff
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pluto.core.model.ShortInfo
import app.pluto.core.model.Video
import app.pluto.ui.components.ActivityIndicator
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.i18n.Text
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accent

private val OverlayHorizontalMargin = 28.dp
private val OverlayVerticalMargin = 22.dp
private val ShortInfoMaxWidth = 560.dp
private val ShortProgressHeight = 5.dp

internal data class TvShortDisplayState(
    val video: Video,
    val info: ShortInfo?,
    val index: Int,
    val total: Int,
    val positionMs: Long,
    val durationMs: Long,
    val playWhenReady: Boolean,
    val buffering: Boolean,
    val error: String?,
    val muted: Boolean = false,
    val liked: Boolean = false,
    val disliked: Boolean = false,
    val saved: Boolean = false,
    val following: Boolean = false,
    val notice: String? = null,
)

internal data class TvShortsOverlayActions(
    val onRetry: () -> Unit,
    val onPrev: () -> Unit,
    val onNext: () -> Unit,
    val onTogglePlay: () -> Unit,
    val onToggleMute: () -> Unit,
    val onOpenMore: () -> Unit,
    val onOpenUpNext: () -> Unit,
    val onLike: () -> Unit,
    val onDislike: () -> Unit,
    val onSave: () -> Unit,
    val onShare: () -> Unit,
    val onOpenComments: () -> Unit,
    val onToggleFollow: () -> Unit,
)

@Composable
internal fun TvShortsOverlay(
    state: TvShortDisplayState,
    panelOpen: Boolean,
    actions: TvShortsOverlayActions,
    modifier: Modifier = Modifier,
) {
    val scrim = MaterialTheme.colorScheme.scrim
    val positionText = TvShortsLogic.positionLabel(state.index, state.total)
    val caption = state.info?.title?.takeIf { it.isNotBlank() } ?: state.video.title
    val channelName = state.info?.channel?.name ?: state.video.channel?.name
    val audioLine = TvShortsLogic.shortAudioLine(state.info, state.video)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to scrim.copy(alpha = 0.52f),
                    0.26f to scrim.copy(alpha = 0f),
                    0.62f to scrim.copy(alpha = 0f),
                    1f to scrim.copy(alpha = 0.85f),
                ),
            )
            .padding(horizontal = OverlayHorizontalMargin, vertical = OverlayVerticalMargin),
    ) {
        if (!panelOpen) {
            TvShortsTopBar(
                positionText = positionText,
                playWhenReady = state.playWhenReady,
                muted = state.muted,
                actions = actions,
                modifier = Modifier.align(Alignment.TopStart).fillMaxWidth(),
            )
            TvShortsActionColumn(
                state = state,
                actions = actions,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
        TvShortsCenterStatus(state = state, onRetry = actions.onRetry, modifier = Modifier.align(Alignment.Center))
        TvShortsBottomInfo(
            caption = caption,
            channelName = channelName,
            audioLine = audioLine,
            following = state.following,
            canFollow = (state.info?.channel?.id ?: state.video.channel?.id) != null,
            notice = state.notice,
            progressFraction = if (state.durationMs > 0L) (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
            onToggleFollow = actions.onToggleFollow,
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(end = if (panelOpen) 0.dp else 96.dp),
        )
    }
}

@Composable
internal fun TvShortsSideRailIndicator(
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .tvRailContainerSurface(TvStyle.railShape())
            .padding(vertical = 18.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = OrielIcons.Shorts,
            contentDescription = "Shorts",
            tint = accent(),
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = "Shorts",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun TvShortsTopBar(
    positionText: String,
    playWhenReady: Boolean,
    muted: Boolean,
    actions: TvShortsOverlayActions,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TvShortIconPill(Icons.Rounded.KeyboardArrowUp, "Previous", onClick = actions.onPrev)
            TvShortIconPill(Icons.Rounded.KeyboardArrowDown, "Next", onClick = actions.onNext)
            if (positionText.isNotEmpty()) {
                TvShortLabelPill(label = positionText, onClick = actions.onOpenUpNext)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TvShortIconPill(
                icon = if (playWhenReady) OrielIcons.Pause else OrielIcons.Play,
                contentDesc = if (playWhenReady) "Pause" else "Play",
                onClick = actions.onTogglePlay,
            )
            TvShortIconPill(
                icon = if (muted) Icons.Rounded.VolumeOff else OrielIcons.Volume,
                contentDesc = if (muted) "Unmute" else "Mute",
                selected = muted,
                onClick = actions.onToggleMute,
            )
            TvShortIconPill(OrielIcons.More, "More", onClick = actions.onOpenMore)
        }
    }
}

@Composable
private fun TvShortsActionColumn(
    state: TvShortDisplayState,
    actions: TvShortsOverlayActions,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TvShortSideAction(
            icon = if (state.liked) OrielIcons.Liked else OrielIcons.Like,
            label = state.info?.likeCount?.takeIf { it.isNotBlank() } ?: "Like",
            contentDesc = "Like",
            selected = state.liked,
            onClick = actions.onLike,
        )
        TvShortSideAction(
            icon = if (state.disliked) OrielIcons.Disliked else OrielIcons.Dislike,
            label = "Dislike",
            contentDesc = "Dislike",
            selected = state.disliked,
            onClick = actions.onDislike,
        )
        TvShortSideAction(
            icon = OrielIcons.Save,
            label = if (state.saved) "Watch later" else "Save",
            contentDesc = "Save",
            selected = state.saved,
            onClick = actions.onSave,
        )
        TvShortSideAction(
            icon = OrielIcons.Share,
            label = "Share",
            contentDesc = "Share",
            selected = false,
            onClick = actions.onShare,
        )
        TvShortSideAction(
            icon = OrielIcons.Comments,
            label = state.info?.commentsCount?.takeIf { it.isNotBlank() } ?: "Comments",
            contentDesc = "Comments",
            selected = false,
            onClick = actions.onOpenComments,
        )
    }
}

@Composable
private fun TvShortsCenterStatus(
    state: TvShortDisplayState,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val err = state.error
    when {
        err != null -> Box(modifier = modifier) {
            TvStateView(state = TvContentState.Error(err, onRetry = onRetry), fillMaxSize = false)
        }
        state.buffering -> ActivityIndicator(size = 34.dp, color = accent(), modifier = modifier)
        !state.playWhenReady -> Box(
            modifier = modifier.size(64.dp).tvOverlayPillSurface(shape = CircleShape, focused = true, alpha = 0.62f),
            contentAlignment = Alignment.Center,
        ) {
            Icon(OrielIcons.Pause, contentDescription = "Paused", tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(32.dp))
        }
    }
}

@Composable
private fun TvShortsBottomInfo(
    caption: String,
    channelName: String?,
    audioLine: String?,
    following: Boolean,
    canFollow: Boolean,
    notice: String?,
    progressFraction: Float,
    onToggleFollow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(modifier = Modifier.widthIn(max = ShortInfoMaxWidth), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!channelName.isNullOrBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = channelName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (canFollow) {
                        TvShortLabelPill(
                            label = if (following) "Following" else "Follow",
                            selected = following,
                            onClick = onToggleFollow,
                        )
                    }
                }
            }
            if (caption.isNotBlank()) {
                Text(
                    text = caption,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!audioLine.isNullOrBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(OrielIcons.Sound, contentDescription = null, tint = accent(), modifier = Modifier.size(16.dp))
                    Text(
                        text = audioLine,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!notice.isNullOrBlank()) {
                Text(notice, style = MaterialTheme.typography.labelMedium, color = accent())
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(ShortProgressHeight)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.25f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progressFraction)
                    .height(ShortProgressHeight)
                    .clip(CircleShape)
                    .background(accent()),
            )
        }
    }
}

@Composable
private fun TvShortSideAction(
    icon: ImageVector,
    label: String,
    contentDesc: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val tint by animateColorAsState(
        when {
            focused -> MaterialTheme.colorScheme.onPrimary
            selected -> accent()
            else -> MaterialTheme.colorScheme.onBackground
        },
        TvStyle.colorSpec(),
        label = "tvShortSideFg",
    )
    Column(
        modifier = Modifier
            .semantics { contentDescription = contentDesc }
            .onFocusChanged { focused = it.isFocused }
            .tvOverlayPillSurface(shape = TvStyle.rowShape(), focused = focused || selected, alpha = if (focused) 0.9f else 0.56f)
            .clickable(interactionSource = interaction, indication = TilePress, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
    }
}

@Composable
private fun TvShortIconPill(
    icon: ImageVector,
    contentDesc: String,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val tint by animateColorAsState(
        when {
            focused -> MaterialTheme.colorScheme.onPrimary
            selected -> accent()
            else -> MaterialTheme.colorScheme.onBackground
        },
        TvStyle.colorSpec(),
        label = "tvShortIconFg",
    )
    Box(
        modifier = Modifier
            .semantics { contentDescription = contentDesc }
            .onFocusChanged { focused = it.isFocused }
            .tvOverlayPillSurface(shape = CircleShape, focused = focused || selected, alpha = if (focused) 0.9f else 0.56f)
            .clickable(interactionSource = interaction, indication = TilePress, role = Role.Button, onClick = onClick)
            .padding(9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun TvShortLabelPill(
    label: String,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val tint by animateColorAsState(
        when {
            focused -> MaterialTheme.colorScheme.onPrimary
            selected -> accent()
            else -> MaterialTheme.colorScheme.onBackground
        },
        TvStyle.colorSpec(),
        label = "tvShortLblFg",
    )
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = tint,
        maxLines = 1,
        modifier = Modifier
            .semantics { contentDescription = label }
            .onFocusChanged { focused = it.isFocused }
            .tvOverlayPillSurface(shape = CircleShape, focused = focused || selected, alpha = if (focused) 0.9f else 0.56f)
            .clickable(interactionSource = interaction, indication = TilePress, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}
