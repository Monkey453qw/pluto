package app.pluto.ui.tv

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.i18n.Text
import app.pluto.ui.theme.LocalReduceAnimation
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accent
import app.pluto.ui.theme.fade

private val RailMinItemWidth = 52.dp
private val RailMinItemHeight = 52.dp
private val RailIconSize = 24.dp
private val RailOrbSize = 28.dp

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
    val firstTab = TvTab.entries.first()
    val firstUtility = TvUtilityScreen.entries.first()
    val searchRequester = remember { FocusRequester() }
    val env = TvRailEnv(
        focusRequesters = focusRequesters,
        onSelect = onSelect,
        onEnterContent = onEnterContent,
        openUtility = openUtility,
        firstTab = firstTab,
        lastTab = lastTab,
        searchRequester = searchRequester,
        utilityRequesters = utilityRequesters,
        firstUtility = firstUtility,
    )

    Column(
        modifier = modifier
            .fillMaxHeight()
            .widthIn(min = RailMinItemWidth)
            .tvRailContainerSurface(TvStyle.railShape())
            .padding(vertical = 10.dp, horizontal = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        TvRailBrandHeader()
        if (openUtility != null) {
            TvRailSearchItem(
                focusRequester = searchRequester,
                onOpenSearch = { openUtility(TvUtilityScreen.SEARCH) },
                onMoveDown = { focusRequesters[firstTab]?.requestFocus() },
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            TvTab.entries.forEach { tab -> TvRailTabItem(tab, selectedTab, env) }
        }
        Spacer(Modifier.weight(1f))
        if (openUtility != null) {
            val settings = TvUtilityScreen.SETTINGS
            val req = utilityRequesters[settings]
            if (req != null) {
                val model = TvRailItemModel(
                    label = settings.railLabel(),
                    icon = settings.icon(),
                    selected = false,
                    focusRequester = req,
                    onClick = { openUtility(settings) },
                    onMoveVertical = { direction ->
                        if (direction == TvFocusDirection.UP) focusRequesters[lastTab]?.requestFocus()
                    },
                    onMoveRight = { openUtility(settings) },
                )
                TvRailItemView(model = model)
            }
        }
    }
}

@Composable
private fun TvRailBrandHeader(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(RailOrbSize)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color(0xFF8B5CF6), Color(0xFF3B82F6), Color(0xFF0F172A)))),
        )
        Text(
            text = "PLUTO",
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.2.sp,
            ),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
        )
    }
}

private data class TvRailEnv(
    val focusRequesters: Map<TvTab, FocusRequester>,
    val onSelect: (TvTab) -> Unit,
    val onEnterContent: (TvTab) -> Unit,
    val openUtility: ((TvUtilityScreen) -> Unit)?,
    val firstTab: TvTab,
    val lastTab: TvTab,
    val searchRequester: FocusRequester,
    val utilityRequesters: Map<TvUtilityScreen, FocusRequester>,
    val firstUtility: TvUtilityScreen,
)

@Composable
private fun TvRailTabItem(
    tab: TvTab,
    selectedTab: TvTab,
    env: TvRailEnv,
) {
    val requester = env.focusRequesters.getValue(tab)
    val model = TvRailItemModel(
        label = tab.label,
        icon = tab.icon(),
        selected = tab == selectedTab,
        focusRequester = requester,
        onClick = { env.onSelect(tab) },
        onMoveVertical = { direction -> env.moveVertical(tab, direction) },
        onMoveRight = {
            env.onSelect(tab)
            env.onEnterContent(tab)
        },
    )
    TvRailItemView(model = model)
}

private fun TvRailEnv.moveVertical(tab: TvTab, direction: TvFocusDirection) {
    when {
        direction == TvFocusDirection.UP && tab == firstTab && openUtility != null -> searchRequester.requestFocus()
        direction == TvFocusDirection.DOWN && tab == lastTab && openUtility != null -> {
            utilityRequesters[firstUtility]?.requestFocus()
        }
        else -> {
            val target = TvFocusOrder.nextRailTab(tab, direction)
            if (target != tab) focusRequesters[target]?.requestFocus()
        }
    }
}

@Composable
private fun TvRailSearchItem(
    focusRequester: FocusRequester,
    onOpenSearch: () -> Unit,
    onMoveDown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val model = TvRailItemModel(
        label = "Search",
        icon = OrielIcons.Search,
        selected = false,
        focusRequester = focusRequester,
        onClick = onOpenSearch,
        onMoveVertical = { direction -> if (direction == TvFocusDirection.DOWN) onMoveDown() },
        onMoveRight = onOpenSearch,
    )
    TvRailItemView(model = model, modifier = modifier)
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
    val itemShape = TvStyle.rowShape()
    val focusRing = accent()
    val targetTint = when {
        isFocused -> MaterialTheme.colorScheme.onBackground
        model.selected -> focusRing
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val tint by animateColorAsState(targetTint, TvStyle.colorSpec(), label = "tvRailTint")
    val fadeMs = TvStyle.overlayFadeMs()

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
            .tvRailItemSurface(itemShape, focused = isFocused, selected = model.selected)
            .clickable(
                interactionSource = interactionSource,
                indication = TilePress,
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
        val expandSpec = TvStyle.railExpandSpec()
        AnimatedVisibility(
            visible = isFocused,
            enter = if (reduceMotion) fadeIn(fade(fadeMs)) else fadeIn(fade(fadeMs)) + expandHorizontally(expandSpec),
            exit = if (reduceMotion) fadeOut(fade(fadeMs)) else fadeOut(fade(fadeMs)) + shrinkHorizontally(expandSpec),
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

private fun TvTab.icon(): ImageVector = when (this) {
    TvTab.Home -> OrielIcons.Home
    TvTab.Shorts -> OrielIcons.Shorts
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
