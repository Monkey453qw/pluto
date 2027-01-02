package app.pluto.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pluto.AppGraph
import app.pluto.BuildConfig
import app.pluto.data.AudioQuality
import app.pluto.data.CaptionSize
import app.pluto.data.PLAYBACK_SPEEDS
import app.pluto.data.VideoQuality
import app.pluto.data.VisualStyle
import app.pluto.graph
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.cardShape
import app.pluto.ui.i18n.Text
import app.pluto.ui.theme.accent

private val SettingsHorizontalMargin = 48.dp
private val SettingsVerticalMargin = 27.dp
private val SettingsPanelWidth = 420.dp
private val RowShape = RoundedCornerShape(12.dp)

@Composable
fun TvSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val graph = LocalContext.current.graph
    val settings by graph.settings.state.collectAsState()
    val signedIn by graph.account.signedIn.collectAsState()
    val account by graph.account.account.collectAsState()
    val accountSummary = if (signedIn) account?.name ?: account?.email ?: "Signed in" else "Signed out"
    val items = remember(settings, accountSummary) {
        TvSettingsLogic.buildItems(settings, accountSummary, BuildConfig.VERSION_NAME)
    }
    var activeItem by remember { mutableStateOf<TvSettingsItem?>(null) }
    var lastFocusedKey by rememberSaveable {
        mutableStateOf(items.firstOrNull { it !is TvSettingsItem.Info }?.key.orEmpty())
    }
    val rowRequesters = remember { HashMap<String, FocusRequester>() }
    val listState = rememberLazyListState()

    val closePanel: () -> Unit = {
        val restoreKey = activeItem?.key ?: lastFocusedKey
        activeItem = null
        lastFocusedKey = restoreKey
    }
    LaunchedEffect(activeItem == null) {
        if (activeItem != null) return@LaunchedEffect
        val idx = items.indexOfFirst { it.key == lastFocusedKey }.coerceAtLeast(0)
        listState.scrollToItem(idx)
        withFrameNanos { }
        rowRequesters[lastFocusedKey]?.let { runCatching { it.requestFocus() } }
    }
    BackHandler(enabled = true) {
        when (TvSettingsLogic.resolveBack(activeItem != null)) {
            TvSettingsBackAction.CLOSE_PANEL -> closePanel()
            TvSettingsBackAction.EXIT -> onBack()
        }
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = SettingsHorizontalMargin, vertical = SettingsVerticalMargin),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(14.dp))
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
                    val showSection = index == 0 || items[index - 1].section != item.section
                    if (showSection) {
                        Text(
                            text = item.section,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = if (index == 0) 0.dp else 10.dp, bottom = 4.dp, start = 4.dp),
                        )
                    }
                    val requester = remember(item.key) { rowRequesters.getOrPut(item.key) { FocusRequester() } }
                    TvSettingsRowView(
                        item = item,
                        onFocused = { lastFocusedKey = item.key },
                        onActivate = {
                            if (item is TvSettingsItem.Toggle) applyToggle(graph, item)
                            else if (item !is TvSettingsItem.Info) activeItem = item
                        },
                        modifier = Modifier.focusRequester(requester),
                    )
                }
            }
        }
        val opened = activeItem
        if (opened != null) {
            TvSettingsSidePanel(
                item = opened,
                graph = graph,
                onClose = closePanel,
            )
        }
    }
}

@Composable
private fun TvSettingsRowView(
    item: TvSettingsItem,
    onFocused: () -> Unit,
    onActivate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val bg = if (focused) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceVariant
    val border = if (focused) accent() else MaterialTheme.colorScheme.outline
    val enabled = item !is TvSettingsItem.Info
    val rowDescription = "${item.label}, ${item.value}"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = rowDescription }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .clip(RowShape)
            .background(bg)
            .border(if (focused) 2.dp else 1.dp, border, RowShape)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onActivate)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item !is TvSettingsItem.Toggle) {
                Text(
                    text = item.value,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (item is TvSettingsItem.Toggle) {
            Switch(checked = item.checked, onCheckedChange = null)
        } else if (enabled) {
            Icon(
                imageVector = OrielIcons.Chevron,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun TvSettingsSidePanel(
    item: TvSettingsItem,
    graph: AppGraph,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val firstRequester = remember(item.key) { FocusRequester() }
    LaunchedEffect(item.key) {
        withFrameNanos { }
        runCatching { firstRequester.requestFocus() }
    }
    Column(
        modifier = modifier
            .width(SettingsPanelWidth)
            .fillMaxHeight()
            .clip(cardShape())
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, cardShape())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = item.label,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        when (item) {
            is TvSettingsItem.Choice -> TvSettingsChoiceList(
                options = item.options,
                firstRequester = firstRequester,
                onPick = { optionId ->
                    applyChoice(graph, item.key, optionId)
                    onClose()
                },
            )
            is TvSettingsItem.TextEntry -> TvSettingsTextPanel(
                initial = item.rawValue,
                firstRequester = firstRequester,
                onSave = { text ->
                    graph.settings.update { it.copy(captionLanguage = text.trim().ifBlank { null }) }
                    onClose()
                },
            )
            else -> Unit
        }
    }
}

@Composable
private fun TvSettingsChoiceList(
    options: List<TvSettingOption>,
    firstRequester: FocusRequester,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        itemsIndexed(options, key = { _, o -> o.id }) { idx, option ->
            val interaction = remember { MutableInteractionSource() }
            var focused by remember { mutableStateOf(false) }
            val bg = when {
                focused -> MaterialTheme.colorScheme.surfaceContainerHigh
                option.selected -> MaterialTheme.colorScheme.surfaceVariant
                else -> Color.Transparent
            }
            val border = if (focused) accent() else if (option.selected) MaterialTheme.colorScheme.outline else Color.Transparent
            val rowMod = if (idx == 0) Modifier.focusRequester(firstRequester) else Modifier
            Row(
                modifier = rowMod
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused }
                    .clip(RowShape)
                    .background(bg)
                    .border(if (focused) 2.dp else 1.dp, border, RowShape)
                    .clickable(interactionSource = interaction, indication = null, role = Role.RadioButton) { onPick(option.id) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (option.selected) {
                    Icon(OrielIcons.Check, contentDescription = null, tint = accent(), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun TvSettingsTextPanel(
    initial: String,
    firstRequester: FocusRequester,
    onSave: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var draft by remember(initial) { mutableStateOf(initial) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RowShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outline, RowShape)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(
                text = draft.ifBlank { "Auto" },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
        TvOnScreenKeyboard(
            onKey = { key -> draft = TvKeyboardLogic.applyKey(draft, key) },
            onSubmit = { onSave(draft) },
            submitLabel = "Done",
            firstKeyRequester = firstRequester,
        )
    }
}

private fun applyToggle(graph: AppGraph, item: TvSettingsItem.Toggle) {
    val next = !item.checked
    when (item.key) {
        "autoplay" -> graph.settings.update { it.copy(autoplay = next) }
        "resume" -> graph.settings.update { it.copy(resumePlayback = next) }
        "original-audio" -> {
            graph.sessionAudio = null
            graph.settings.update { it.copy(preferOriginalAudio = next) }
        }
        "captions" -> graph.settings.update { it.copy(captions = next) }
        "sponsorblock" -> graph.settings.update { it.copy(sponsorBlock = next) }
        "return-dislike" -> graph.settings.update { it.copy(returnDislike = next) }
        "pause-history" -> graph.settings.update { it.copy(pauseHistory = next) }
        "pause-search" -> graph.settings.update { it.copy(pauseSearchHistory = next) }
    }
}

private fun applyChoice(graph: AppGraph, key: String, optionId: String) {
    when (key) {
        "default-speed" -> PLAYBACK_SPEEDS.firstOrNull { it.toString() == optionId }?.let { speed ->
            graph.settings.update { it.copy(defaultSpeed = speed, lastSpeed = null) }
        }
        "video-quality" -> VideoQuality.entries.firstOrNull { it.name == optionId }?.let { q ->
            graph.settings.update { it.copy(videoWifi = q) }
        }
        "audio-quality" -> AudioQuality.entries.firstOrNull { it.name == optionId }?.let { q ->
            graph.settings.update { it.copy(audioQuality = q) }
        }
        "caption-size" -> CaptionSize.entries.firstOrNull { it.name == optionId }?.let { c ->
            graph.settings.update { it.copy(captionSize = c) }
        }
        "visual-style" -> VisualStyle.entries.firstOrNull { it.name == optionId }?.let { v ->
            graph.settings.update { it.copy(visualStyle = v) }
        }
    }
}
