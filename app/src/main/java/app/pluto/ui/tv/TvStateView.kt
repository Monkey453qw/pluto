package app.pluto.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import app.pluto.ui.i18n.Text
import app.pluto.ui.theme.accent

sealed interface TvContentState {
    data object Loading : TvContentState
    data class Empty(
        val message: String,
        val actionLabel: String? = null,
        val onAction: (() -> Unit)? = null,
    ) : TvContentState

    data class Error(
        val message: String,
        val onRetry: () -> Unit,
    ) : TvContentState

    data class Offline(
        val message: String,
        val onRetry: () -> Unit,
    ) : TvContentState
}

@Composable
fun TvStateView(
    state: TvContentState,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    onFocused: () -> Unit = {},
    onMoveLeft: (() -> Unit)? = null,
) {
    val message = when (state) {
        is TvContentState.Loading -> "Loading…"
        is TvContentState.Empty -> state.message
        is TvContentState.Error -> state.message
        is TvContentState.Offline -> state.message
    }
    val actionLabel = when (state) {
        is TvContentState.Loading -> null
        is TvContentState.Empty -> state.actionLabel
        is TvContentState.Error -> "Try again"
        is TvContentState.Offline -> "Try again"
    }
    val onAction = when (state) {
        is TvContentState.Loading -> null
        is TvContentState.Empty -> state.onAction
        is TvContentState.Error -> state.onRetry
        is TvContentState.Offline -> state.onRetry
    }
    val hasButton = actionLabel != null && onAction != null

    val focusRing = accent()
    var containerFocused by remember { mutableStateOf(false) }
    val handleLeft = Modifier.onPreviewKeyEvent { event ->
        if (onMoveLeft != null && event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft) {
            onMoveLeft()
            true
        } else {
            false
        }
    }
    val containerFocusModifier = if (!hasButton) {
        Modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                containerFocused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .then(handleLeft)
            .border(
                width = if (containerFocused) 2.dp else 1.dp,
                color = if (containerFocused) focusRing else MaterialTheme.colorScheme.outline,
                shape = cardShape(),
            )
            .focusable()
    } else {
        Modifier.border(1.dp, MaterialTheme.colorScheme.outline, cardShape())
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .clip(cardShape())
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .then(containerFocusModifier)
                .padding(horizontal = 36.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            when (state) {
                is TvContentState.Loading -> ActivityIndicator(size = 28.dp)
                is TvContentState.Offline -> Icon(
                    imageVector = OrielIcons.Offline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp),
                )
                is TvContentState.Error -> Icon(
                    imageVector = OrielIcons.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp),
                )
                is TvContentState.Empty -> Unit
            }
            if (state !is TvContentState.Empty) Spacer(Modifier.height(14.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(18.dp))
                TvStateButton(
                    label = actionLabel,
                    onClick = onAction,
                    focusRequester = focusRequester,
                    onFocused = onFocused,
                    onMoveLeft = onMoveLeft,
                )
            }
        }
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
    val focusRing = accent()
    val fill = if (isFocused) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val content = if (isFocused) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val borderColor = if (isFocused) focusRing else MaterialTheme.colorScheme.outline

    Box(
        modifier = Modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .onPreviewKeyEvent { event ->
                if (onMoveLeft != null && event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft) {
                    onMoveLeft()
                    true
                } else {
                    false
                }
            }
            .clip(CircleShape)
            .background(fill)
            .border(if (isFocused) 2.dp else 1.dp, borderColor, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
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
