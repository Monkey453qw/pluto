package app.pluto.ui.tv

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pluto.core.model.Channel
import app.pluto.core.model.Video
import app.pluto.data.VisualStyle
import app.pluto.ui.components.Avatar
import app.pluto.ui.components.DurationBadge
import app.pluto.ui.components.RemoteImage
import app.pluto.ui.components.cardShape
import app.pluto.ui.i18n.Text
import app.pluto.ui.theme.ExpressiveSpring
import app.pluto.ui.theme.GlassSpring
import app.pluto.ui.theme.LocalLiquidMotion
import app.pluto.ui.theme.LocalVisualStyle
import app.pluto.ui.theme.Sp
import app.pluto.ui.theme.accent
import app.pluto.ui.theme.motion
import app.pluto.util.Thumbnails

val TvCardWidth = 260.dp
val TvChannelCardWidth = 148.dp
private const val TV_CARD_FOCUS_SCALE = 1.04f
private val TvCardBorderFocused = 2.dp
private val TvCardBorderUnfocused = 1.dp
private val TvThumbShape = RoundedCornerShape(10.dp)

@Composable
fun TvVideoCard(
    video: Video,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = TvCardWidth,
    onFocused: () -> Unit = {},
    onMoveLeft: (() -> Unit)? = null,
) {
    val px = with(LocalDensity.current) { width.roundToPx() }
    val thumbUrl = remember(video.id, video.thumbnail, px) { Thumbnails.of(video, px) }
    TvCardFrame(
        title = video.title,
        subtitle = video.channel?.name,
        thumbnailUrl = thumbUrl,
        onClick = onClick,
        modifier = modifier,
        width = width,
        onFocused = onFocused,
        onMoveLeft = onMoveLeft,
        thumbOverlay = {
            DurationBadge(
                video = video,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 8.dp, bottom = 8.dp),
            )
        },
    )
}

@Composable
fun TvPlaylistCard(
    item: TvPlaylistItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = TvCardWidth,
    onFocused: () -> Unit = {},
    onMoveLeft: (() -> Unit)? = null,
) {
    val px = with(LocalDensity.current) { width.roundToPx() }
    val thumbUrl = remember(item.thumbnail, px) { Thumbnails.sized(item.thumbnail, px) }
    TvCardFrame(
        title = item.title,
        subtitle = item.subtitle,
        thumbnailUrl = thumbUrl,
        onClick = onClick,
        modifier = modifier,
        width = width,
        onFocused = onFocused,
        onMoveLeft = onMoveLeft,
    )
}

@Composable
private fun TvCardFrame(
    title: String,
    subtitle: String?,
    thumbnailUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier,
    width: Dp,
    onFocused: () -> Unit,
    onMoveLeft: (() -> Unit)?,
    thumbOverlay: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {},
) {
    val interactionSource = remember { MutableInteractionSource() }
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) TV_CARD_FOCUS_SCALE else 1f,
        animationSpec = tvFocusScaleSpec(),
        label = "tvCardScale",
    )
    val shape = cardShape()
    val focusRing = accent()
    val container = if (isFocused) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val borderColor = if (isFocused) focusRing else MaterialTheme.colorScheme.outline
    val borderWidth = if (isFocused) TvCardBorderFocused else TvCardBorderUnfocused
    val titleColor = if (isFocused) {
        MaterialTheme.colorScheme.onBackground
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val cardDescription = listOfNotNull(title, subtitle?.takeIf(String::isNotBlank)).joinToString(", ")

    Column(
        modifier = modifier
            .width(width)
            .semantics { contentDescription = cardDescription }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { state ->
                isFocused = state.isFocused
                if (state.isFocused) onFocused()
            }
            .onPreviewKeyEvent { event ->
                if (onMoveLeft != null && event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft) {
                    onMoveLeft()
                    true
                } else {
                    false
                }
            }
            .clip(shape)
            .background(container)
            .border(borderWidth, borderColor, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
        ) {
            RemoteImage(
                url = thumbnailUrl,
                modifier = Modifier.fillMaxSize(),
                shape = TvThumbShape,
                border = false,
            )
            thumbOverlay()
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = titleColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun TvChannelCard(
    channel: Channel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = TvChannelCardWidth,
    onFocused: () -> Unit = {},
    onMoveLeft: (() -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) TV_CARD_FOCUS_SCALE else 1f,
        animationSpec = tvFocusScaleSpec(),
        label = "tvChannelCardScale",
    )
    val shape = cardShape()
    val focusRing = accent()
    val container = if (isFocused) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val borderColor = if (isFocused) focusRing else MaterialTheme.colorScheme.outline
    val borderWidth = if (isFocused) TvCardBorderFocused else TvCardBorderUnfocused
    val titleColor = if (isFocused) {
        MaterialTheme.colorScheme.onBackground
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val channelMeta = (channel.subscribersText ?: channel.handle)?.takeIf(String::isNotBlank)
    val cardDescription = listOfNotNull(channel.title, channelMeta).joinToString(", ")

    Column(
        modifier = modifier
            .width(width)
            .semantics { contentDescription = cardDescription }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { state ->
                isFocused = state.isFocused
                if (state.isFocused) onFocused()
            }
            .onPreviewKeyEvent { event ->
                if (onMoveLeft != null && event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft) {
                    onMoveLeft()
                    true
                } else {
                    false
                }
            }
            .clip(shape)
            .background(container)
            .border(borderWidth, borderColor, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Avatar(
            url = channel.avatar,
            size = 64.dp,
            name = channel.title,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = channel.title,
            style = MaterialTheme.typography.titleSmall,
            color = titleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        val meta = channel.subscribersText ?: channel.handle
        if (!meta.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun tvFocusScaleSpec(): FiniteAnimationSpec<Float> {
    val style = LocalVisualStyle.current
    val liquid = LocalLiquidMotion.current
    val spec: FiniteAnimationSpec<Float> = when {
        style == VisualStyle.MATERIAL_YOU -> ExpressiveSpring
        liquid -> Sp.Snappy.unit
        else -> GlassSpring
    }
    return motion(spec)
}
