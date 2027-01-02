package app.pluto.ui.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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

private val OverlayHorizontalMargin = 48.dp
private val OverlayVerticalMargin = 27.dp
private val ShortInfoMaxWidth = 640.dp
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
)

@Composable
internal fun TvShortsOverlay(
    state: TvShortDisplayState,
    panelOpen: Boolean,
    onRetry: () -> Unit,
    onOpenPanel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrim = MaterialTheme.colorScheme.scrim
    val positionText = TvShortsLogic.positionLabel(state.index, state.total)
    val title = state.info?.title?.takeIf { it.isNotBlank() } ?: state.video.title
    val channelName = state.info?.channel?.name ?: state.video.channel?.name

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to scrim.copy(alpha = 0.55f),
                    0.28f to scrim.copy(alpha = 0f),
                    0.62f to scrim.copy(alpha = 0f),
                    1f to scrim.copy(alpha = 0.85f),
                ),
            )
            .padding(horizontal = OverlayHorizontalMargin, vertical = OverlayVerticalMargin),
    ) {
        Row(
            modifier = Modifier.align(Alignment.TopStart).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Shorts",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (positionText.isNotEmpty()) {
                    TvShortChip(label = positionText)
                }
                if (!panelOpen) {
                    TvShortChip(
                        label = "Options",
                        onClick = onOpenPanel,
                    )
                }
            }
        }
        TvShortsCenterStatus(state = state, onRetry = onRetry, modifier = Modifier.align(Alignment.Center))
        TvShortsBottomInfo(
            title = title,
            channelName = channelName,
            info = state.info,
            positionMs = state.positionMs,
            durationMs = state.durationMs,
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth(),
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
            modifier = modifier
                .size(68.dp)
                .tvOverlayPillSurface(shape = CircleShape, focused = true, alpha = 0.62f),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = OrielIcons.Pause,
                contentDescription = "Paused",
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(34.dp),
            )
        }
    }
}

@Composable
private fun TvShortsBottomInfo(
    title: String,
    channelName: String?,
    info: ShortInfo?,
    positionMs: Long,
    durationMs: Long,
    modifier: Modifier = Modifier,
) {
    val fraction = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(modifier = Modifier.widthIn(max = ShortInfoMaxWidth), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (title.isNotBlank()) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!channelName.isNullOrBlank()) {
                Text(
                    text = channelName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                info?.likeCount?.takeIf { it.isNotBlank() }?.let { likes ->
                    TvShortMetricBadge(icon = OrielIcons.Like, label = likes, contentLabel = "Like")
                }
                info?.commentsCount?.takeIf { it.isNotBlank() }?.let { comments ->
                    TvShortMetricBadge(icon = OrielIcons.Comments, label = comments, contentLabel = "Comments")
                }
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
                    .fillMaxWidth(fraction)
                    .height(ShortProgressHeight)
                    .clip(CircleShape)
                    .background(accent()),
            )
        }
        Text(
            text = "Up/Down switch, OK play/pause, Left/Right seek",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f),
            maxLines = 1,
        )
    }
}

@Composable
private fun TvShortMetricBadge(
    icon: ImageVector,
    label: String,
    contentLabel: String,
) {
    Row(
        modifier = Modifier
            .semantics { contentDescription = "$contentLabel, $label" }
            .tvOverlayPillSurface(shape = CircleShape, focused = false, alpha = 0.56f)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(16.dp))
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
private fun TvShortChip(
    label: String,
    onClick: (() -> Unit)? = null,
) {
    val textColor by animateColorAsState(MaterialTheme.colorScheme.onBackground, TvStyle.colorSpec(), label = "tvShortChipInk")
    val interactionSource = remember { MutableInteractionSource() }
    val base = Modifier
        .tvOverlayPillSurface(shape = CircleShape, focused = false, alpha = 0.58f)
        .let { mod ->
            if (onClick != null) {
                mod
                    .semantics { contentDescription = label }
                    .clickable(
                        interactionSource = interactionSource,
                        indication = TilePress,
                        role = Role.Button,
                        onClick = onClick,
                    )
            } else {
                mod
            }
        }
        .padding(horizontal = 14.dp, vertical = 6.dp)
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = textColor,
        modifier = base,
    )
}
