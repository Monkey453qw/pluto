package app.pluto.ui.tv

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.pluto.core.model.Channel
import app.pluto.core.model.Video
import app.pluto.graph
import app.pluto.ui.i18n.Text
import app.pluto.ui.screens.collectSlice
import app.pluto.ui.theme.TilePress

data class TvLibraryPaneConfig(
    val rememberedKey: String?,
    val shouldEnterContent: Boolean,
    val onEnterConsumed: () -> Unit,
    val emptyFocusRequester: FocusRequester,
    val onItemFocused: (String) -> Unit,
    val onMoveLeftToRail: () -> Unit,
    val onVideoClick: (Video) -> Unit,
    val onChannelClick: (Channel) -> Unit,
    val onPlaylistClick: (TvPlaylistItem) -> Unit,
)

@Composable
fun TvLibraryPane(
    config: TvLibraryPaneConfig,
    modifier: Modifier = Modifier,
) {
    val graph = LocalContext.current.graph
    val library by graph.library.state.collectSlice { it }
    var sectionName by rememberSaveable { mutableStateOf(TvLibrarySection.HISTORY.name) }
    val section = TvLibrarySection.entries.firstOrNull { it.name == sectionName } ?: TvLibrarySection.HISTORY
    var sectionFocusKeys by remember { mutableStateOf(emptyMap<TvLibrarySection, String>()) }
    val activeTabRequester = remember { FocusRequester() }
    val transition = TvStyle.pageTransition()
    val rowsForSection = remember(library, section) { TvLibraryLogic.rowsFor(library, section) }

    LaunchedEffect(config.shouldEnterContent, rowsForSection.isEmpty()) {
        if (config.shouldEnterContent && rowsForSection.isEmpty()) {
            withFrameNanos { }
            runCatching { config.emptyFocusRequester.requestFocus() }
            config.onEnterConsumed()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Text(
            text = "Library",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(10.dp))
        TvLibraryTabStrip(
            selected = section,
            activeRequester = activeTabRequester,
            onSelect = { next ->
                sectionName = next.name
                config.onItemFocused("lib-tab-${next.name}")
            },
            onMoveLeft = config.onMoveLeftToRail,
        )
        Spacer(Modifier.height(14.dp))
        AnimatedContent(
            targetState = section,
            transitionSpec = { transition },
            label = "tvLibrarySection",
            modifier = Modifier.fillMaxSize(),
        ) { activeSection ->
            val sectionRows = remember(library, activeSection) { TvLibraryLogic.rowsFor(library, activeSection) }
            val rememberedForSection = sectionFocusKeys[activeSection] ?: config.rememberedKey
            if (sectionRows.isEmpty()) {
                TvStateView(
                    state = TvContentState.Empty(TvLibraryLogic.emptyMessageFor(activeSection)),
                    focusRequester = config.emptyFocusRequester,
                    onFocused = { config.onItemFocused("lib-empty-${activeSection.name}") },
                    onMoveLeft = config.onMoveLeftToRail,
                )
            } else {
                TvRowsPane(
                    rows = sectionRows,
                    rememberedKey = rememberedForSection,
                    shouldEnterContent = config.shouldEnterContent,
                    onEnterConsumed = config.onEnterConsumed,
                    onItemFocused = { key ->
                        sectionFocusKeys = sectionFocusKeys + (activeSection to key)
                        config.onItemFocused(key)
                    },
                    onMoveLeftToRail = config.onMoveLeftToRail,
                    onVideoClick = config.onVideoClick,
                    onPlaylistClick = config.onPlaylistClick,
                    onChannelClick = config.onChannelClick,
                )
            }
        }
    }
}

@Composable
private fun TvLibraryTabStrip(
    selected: TvLibrarySection,
    activeRequester: FocusRequester,
    onSelect: (TvLibrarySection) -> Unit,
    onMoveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(TvLibrarySection.entries, key = { _, s -> s.name }) { index, item ->
            val mod = if (item == selected) Modifier.focusRequester(activeRequester) else Modifier
            TvLibraryTabChip(
                label = item.label,
                selected = item == selected,
                onClick = { onSelect(item) },
                onMoveLeft = if (index == 0) onMoveLeft else null,
                modifier = mod,
            )
        }
    }
}

@Composable
private fun TvLibraryTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onMoveLeft: (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val targetFg = if (focused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val fg by animateColorAsState(targetFg, TvStyle.colorSpec(), label = "tvLibChipFg")

    Text(
        text = label,
        style = MaterialTheme.typography.titleSmall,
        color = fg,
        maxLines = 1,
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (onMoveLeft != null && event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft) {
                    onMoveLeft()
                    true
                } else {
                    false
                }
            }
            .tvChipSurface(shape = CircleShape, focused = focused, selected = selected)
            .clickable(interactionSource = interaction, indication = TilePress, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
