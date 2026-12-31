package app.pluto.ui.tv

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.i18n.Text
import app.pluto.ui.theme.accent

private val RailItemShape = RoundedCornerShape(14.dp)
private val RailMinItemWidth = 52.dp
private val RailMinItemHeight = 52.dp
private val RailIconSize = 24.dp

@Composable
fun TvSideRail(
    selectedTab: TvTab,
    focusRequesters: Map<TvTab, FocusRequester>,
    onSelect: (TvTab) -> Unit,
    onEnterContent: (TvTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .widthIn(min = RailMinItemWidth)
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.Start,
    ) {
        TvTab.entries.forEach { tab ->
            val requester = focusRequesters.getValue(tab)
            TvRailItem(
                tab = tab,
                icon = tab.icon(),
                selected = tab == selectedTab,
                focusRequester = requester,
                onClick = { onSelect(tab) },
                onMoveVertical = { direction ->
                    val target = TvFocusOrder.nextRailTab(tab, direction)
                    if (target != tab) {
                        focusRequesters[target]?.requestFocus()
                    }
                },
                onMoveRight = {
                    onSelect(tab)
                    onEnterContent(tab)
                },
            )
        }
    }
}

@Composable
private fun TvRailItem(
    tab: TvTab,
    icon: ImageVector,
    selected: Boolean,
    focusRequester: FocusRequester,
    onClick: () -> Unit,
    onMoveVertical: (TvFocusDirection) -> Unit,
    onMoveRight: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    var isFocused by remember { mutableStateOf(false) }
    val focusRing = accent()
    val container = when {
        isFocused -> MaterialTheme.colorScheme.surfaceContainerHigh
        selected -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.background
    }
    val tint = when {
        isFocused -> MaterialTheme.colorScheme.onBackground
        selected -> focusRing
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = if (isFocused) focusRing else container
    val borderWidth = if (isFocused) 2.dp else 1.dp

    Row(
        modifier = Modifier
            .focusRequester(focusRequester)
            .onFocusChanged { isFocused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionUp -> {
                        onMoveVertical(TvFocusDirection.UP)
                        true
                    }
                    Key.DirectionDown -> {
                        onMoveVertical(TvFocusDirection.DOWN)
                        true
                    }
                    Key.DirectionRight -> {
                        onMoveRight()
                        true
                    }
                    Key.DirectionLeft -> true
                    else -> false
                }
            }
            .widthIn(min = RailMinItemWidth)
            .heightIn(min = RailMinItemHeight)
            .clip(RailItemShape)
            .background(container)
            .border(borderWidth, borderColor, RailItemShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = tab.label,
            tint = tint,
            modifier = Modifier.size(RailIconSize),
        )
        AnimatedVisibility(
            visible = isFocused,
            enter = fadeIn() + expandHorizontally(),
            exit = fadeOut() + shrinkHorizontally(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(12.dp))
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun TvTab.icon(): ImageVector = when (this) {
    TvTab.Home -> OrielIcons.Home
    TvTab.Subscriptions -> OrielIcons.Subscriptions
    TvTab.You -> OrielIcons.You
    TvTab.Movies -> OrielIcons.Videos
}
