package app.pluto.ui.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.pluto.ui.components.ActivityIndicator
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.cardShape
import app.pluto.ui.components.shimmer
import app.pluto.data.VisualStyle
import app.pluto.ui.i18n.Text
import app.pluto.ui.theme.LocalVisualStyle
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accent

private data class TvStatePresentation(
    val message: String,
    val actionLabel: String?,
    val onAction: (() -> Unit)?,
)

private fun TvContentState.presentation(): TvStatePresentation = when (this) {
    TvContentState.Loading -> TvStatePresentation("Loading…", null, null)
    is TvContentState.Empty -> TvStatePresentation(message, actionLabel, onAction)
    is TvContentState.Error -> TvStatePresentation(message, "Try again", onRetry)
    is TvContentState.Offline -> TvStatePresentation(message, "Try again", onRetry)
}

@Composable
fun TvStateView(
    state: TvContentState,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    onFocused: () -> Unit = {},
    onMoveLeft: (() -> Unit)? = null,
    fillMaxSize: Boolean = true,
) {
    val presentation = state.presentation()
    val hasButton = presentation.actionLabel != null && presentation.onAction != null
    val shape = cardShape()
    var containerFocused by remember { mutableStateOf(false) }
    val containerFocusModifier = if (hasButton) {
        Modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                containerFocused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .leftMove(onMoveLeft)
            .focusable()
    } else {
        Modifier
    }
    val boxModifier = if (fillMaxSize) {
        modifier.fillMaxSize()
    } else {
        modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp)
    }
    val useShimmer = state is TvContentState.Loading && LocalVisualStyle.current != VisualStyle.SIMPLE

    Box(
        modifier = boxModifier,
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .then(containerFocusModifier)
                .tvCardSurface(shape = shape, focused = containerFocused)
                .then(if (useShimmer) Modifier.clip(shape).shimmer() else Modifier)
                .padding(horizontal = 36.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            TvStateIcon(state)
            if (state !is TvContentState.Empty) Spacer(Modifier.height(14.dp))
            Text(
                text = presentation.message,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            if (hasButton) {
                Spacer(Modifier.height(18.dp))
                TvStateButton(
                    label = presentation.actionLabel.orEmpty(),
                    onClick = presentation.onAction ?: {},
                    focusRequester = focusRequester,
                    onFocused = onFocused,
                    onMoveLeft = onMoveLeft,
                )
            }
        }
    }
}

@Composable
private fun TvStateIcon(state: TvContentState) {
    when (state) {
        TvContentState.Loading -> ActivityIndicator(size = 28.dp, color = accent())
        is TvContentState.Offline -> TvStateGlyph(OrielIcons.Offline)
        is TvContentState.Error -> TvStateGlyph(OrielIcons.Info)
        is TvContentState.Empty -> Unit
    }
}

@Composable
private fun TvStateGlyph(icon: ImageVector) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(32.dp),
    )
}

private fun Modifier.leftMove(onMoveLeft: (() -> Unit)?): Modifier = onPreviewKeyEvent { event ->
    if (onMoveLeft != null && event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft) {
        onMoveLeft()
        true
    } else {
        false
    }
}

@Composable
private fun TvStateButton(
    label: String,
    onClick: () -> Unit,
    focusRequester: FocusRequester?,
    onFocused: () -> Unit,
    onMoveLeft: (() -> Unit)?,
) {
    val interactionSource = remember { MutableInteractionSource() }
    var isFocused by remember { mutableStateOf(false) }
    val targetContent = if (isFocused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val content by animateColorAsState(targetContent, TvStyle.colorSpec(), label = "tvStateBtnInk")

    Box(
        modifier = Modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .leftMove(onMoveLeft)
            .tvChipSurface(shape = CircleShape, focused = isFocused, selected = false)
            .clickable(
                interactionSource = interactionSource,
                indication = TilePress,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 24.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = content,
        )
    }
}
