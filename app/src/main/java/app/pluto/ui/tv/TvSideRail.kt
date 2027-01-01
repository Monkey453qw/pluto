package app.pluto.ui.tv

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FiniteAnimationSpec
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.i18n.Text
import app.pluto.ui.theme.LocalLiquidMotion
import app.pluto.ui.theme.LocalReduceAnimation
import app.pluto.ui.theme.Sp
import app.pluto.ui.theme.accent
import app.pluto.ui.theme.fade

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
    val openUtility = LocalTvUtilityOpener.current
    val utilityRequesters = LocalTvUtilityRequesters.current
    val lastTab = TvTab.entries.last()
    val firstUtility = TvUtilityScreen.entries.first()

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
            val model = TvRailItemModel(
                label = tab.label,
                icon = tab.icon(),
                selected = tab == selectedTab,
                focusRequester = requester,
                onClick = { onSelect(tab) },
                onMoveVertical = { direction ->
                    if (direction == TvFocusDirection.DOWN && tab == lastTab && openUtility != null) {
                        utilityRequesters[firstUtility]?.requestFocus()
                    } else {
                        val target = TvFocusOrder.nextRailTab(tab, direction)
                        if (target != tab) focusRequesters[target]?.requestFocus()
                    }
                },
                onMoveRight = {
                    onSelect(tab)
                    onEnterContent(tab)
                },
            )
            TvRailItemView(model = model)
        }
        if (openUtility != null) {
            Spacer(Modifier.heightIn(min = 12.dp))
            TvUtilityScreen.entries.forEachIndexed { index, utility ->
                val req = utilityRequesters[utility] ?: return@forEachIndexed
                val model = TvRailItemModel(
                    label = utility.railLabel(),
                    icon = utility.icon(),
                    selected = false,
                    focusRequester = req,
                    onClick = { openUtility(utility) },
                    onMoveVertical = { direction ->
                        val prev = TvUtilityScreen.entries.getOrNull(index - 1)
                        val next = TvUtilityScreen.entries.getOrNull(index + 1)
                        when {
                            direction == TvFocusDirection.UP && prev != null -> utilityRequesters[prev]?.requestFocus()
                            direction == TvFocusDirection.UP -> focusRequesters[lastTab]?.requestFocus()
                            direction == TvFocusDirection.DOWN && next != null -> utilityRequesters[next]?.requestFocus()
                        }
                    },
                    onMoveRight = { openUtility(utility) },
                )
                TvRailItemView(model = model)
            }
        }
    }
}

private data class TvRailItemModel(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val focusRequester: FocusRequester,
    val onClick: () -> Unit,
    val onMoveVertical: (TvFocusDirection) -> Unit,
    val onMoveRight: () -> Unit,
)

@Composable
private fun TvRailItemView(
    model: TvRailItemModel,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    var isFocused by remember { mutableStateOf(false) }
    val focusRing = accent()
    val container = when {
        isFocused -> MaterialTheme.colorScheme.surfaceContainerHigh
        model.selected -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.background
    }
    val tint = when {
        isFocused -> MaterialTheme.colorScheme.onBackground
        model.selected -> focusRing
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = if (isFocused) focusRing else container
    val borderWidth = if (isFocused) 2.dp else 1.dp

    Row(
        modifier = modifier
            .focusRequester(model.focusRequester)
            .onFocusChanged { isFocused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionUp -> {
                        model.onMoveVertical(TvFocusDirection.UP)
                        true
                    }
                    Key.DirectionDown -> {
                        model.onMoveVertical(TvFocusDirection.DOWN)
                        true
                    }
                    Key.DirectionRight -> {
                        model.onMoveRight()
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
                onClick = model.onClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = model.icon,
            contentDescription = model.label,
            tint = tint,
            modifier = Modifier.size(RailIconSize),
        )
        val reduceMotion = LocalReduceAnimation.current
        val expandSpec = tvRailExpandSpec()
        AnimatedVisibility(
            visible = isFocused,
            enter = if (reduceMotion) fadeIn(fade(180)) else fadeIn(fade(180)) + expandHorizontally(expandSpec),
            exit = if (reduceMotion) fadeOut(fade(160)) else fadeOut(fade(160)) + shrinkHorizontally(expandSpec),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(12.dp))
                Text(
                    text = model.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun tvRailExpandSpec(): FiniteAnimationSpec<IntSize> =
    if (LocalLiquidMotion.current) Sp.Snappy.spec() else Sp.Page.spec()

private fun TvTab.icon(): ImageVector = when (this) {
    TvTab.Home -> OrielIcons.Home
    TvTab.Subscriptions -> OrielIcons.Subscriptions
    TvTab.You -> OrielIcons.You
    TvTab.Movies -> OrielIcons.Videos
}

private fun TvUtilityScreen.railLabel(): String = when (this) {
    TvUtilityScreen.SEARCH -> "Search"
    TvUtilityScreen.SETTINGS -> "Settings"
}

private fun TvUtilityScreen.icon(): ImageVector = when (this) {
    TvUtilityScreen.SEARCH -> OrielIcons.Search
    TvUtilityScreen.SETTINGS -> OrielIcons.Settings
}
