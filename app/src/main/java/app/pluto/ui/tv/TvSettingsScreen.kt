package app.pluto.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.LocalIndication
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pluto.AppGraph
import app.pluto.BuildConfig
import app.pluto.data.Accent
import app.pluto.data.AudioQuality
import app.pluto.data.CaptionSize
import app.pluto.data.MaterialAccent
import app.pluto.data.PLAYBACK_SPEEDS
import app.pluto.data.ThemeMode
import app.pluto.data.VideoQuality
import app.pluto.data.VisualStyle
import app.pluto.data.Wash
import app.pluto.graph
import app.pluto.ui.components.IosSwitch
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.glass.LocalAppBackdrop
import app.pluto.ui.glass.backdrop.backdrops.LayerBackdrop
import app.pluto.ui.glass.backdrop.backdrops.rememberLayerBackdrop
import app.pluto.ui.glass.backdropWanted
import app.pluto.ui.i18n.Text
import app.pluto.ui.theme.accent

private val SettingsHorizontalMargin = 48.dp
private val SettingsVerticalMargin = 27.dp
private val SettingsPanelWidth = 420.dp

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
    var activeItemKey by rememberSaveable { mutableStateOf<String?>(null) }
    var showColorPicker by rememberSaveable { mutableStateOf(false) }
    val opened = activeItemKey?.let { key -> items.firstOrNull { it.key == key } }
    var lastFocusedKey by rememberSaveable {
        mutableStateOf(items.firstOrNull { it !is TvSettingsItem.Info }?.key.orEmpty())
    }
    val rowRequesters = remember { HashMap<String, FocusRequester>() }
    val listState = rememberLazyListState()

    val closePanel: () -> Unit = {
        val restoreKey = activeItemKey ?: lastFocusedKey
        activeItemKey = null
        lastFocusedKey = restoreKey
    }
    LaunchedEffect(opened == null) {
        if (opened != null) return@LaunchedEffect
        val idx = items.indexOfFirst { it.key == lastFocusedKey }.coerceAtLeast(0)
        listState.scrollToItem(idx)
        withFrameNanos { }
        rowRequesters[lastFocusedKey]?.let { runCatching { it.requestFocus() } }
    }
    BackHandler(enabled = true) {
        when {
            showColorPicker -> showColorPicker = false
            TvSettingsLogic.resolveBack(opened != null) == TvSettingsBackAction.CLOSE_PANEL -> closePanel()
            else -> onBack()
        }
    }

    val glass = backdropWanted()
    val backdrop = rememberLayerBackdrop()
    Box(
        modifier = modifier
            .fillMaxSize()
            .tvPageBackdrop(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .focusProperties { canFocus = !showColorPicker }
                .tvRecordBackdrop(glass && showColorPicker, backdrop)
                .padding(horizontal = SettingsHorizontalMargin, vertical = SettingsVerticalMargin),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            TvSettingsListColumn(
                items = items,
                listState = listState,
                rowRequesters = rowRequesters,
                onItemFocused = { lastFocusedKey = it },
                onItemActivated = { item -> activateSettingsItem(graph, item) { activeItemKey = it } },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .tvRecordBackdrop(glass && !showColorPicker, backdrop),
            )
            TvSettingsSidePanelSlot(
                opened = opened,
                graph = graph,
                glass = glass,
                backdrop = backdrop,
                pickerOpen = showColorPicker,
                onOpenCustomColor = { showColorPicker = true },
                onClose = closePanel,
            )
        }
        TvSettingsPickerSlot(
            visible = showColorPicker,
            initialArgb = settings.materialCustomArgb,
            glass = glass,
            backdrop = backdrop,
            onSave = { pickedArgb ->
                graph.settings.update {
                    it.copy(
                        materialAccent = MaterialAccent.CUSTOM,
                        materialCustomArgb = pickedArgb,
                    )
                }
                showColorPicker = false
                closePanel()
            },
            onCancel = { showColorPicker = false },
        )
    }
}

@Composable
private fun TvSettingsSidePanelSlot(
    opened: TvSettingsItem?,
    graph: AppGraph,
    glass: Boolean,
    backdrop: LayerBackdrop,
    pickerOpen: Boolean,
    onOpenCustomColor: () -> Unit,
    onClose: () -> Unit,
) {
    if (opened == null) return
    CompositionLocalProvider(LocalAppBackdrop provides if (glass && !pickerOpen) backdrop else null) {
        TvSettingsSidePanel(
            item = opened,
            graph = graph,
            pickerOpen = pickerOpen,
            onOpenCustomColor = onOpenCustomColor,
            onClose = onClose,
        )
    }
}

@Composable
private fun TvSettingsPickerSlot(
    visible: Boolean,
    initialArgb: Int,
    glass: Boolean,
    backdrop: LayerBackdrop,
    onSave: (Int) -> Unit,
    onCancel: () -> Unit,
) {
    if (!visible) return
    TvSettingsColorPickerOverlay(
        initialArgb = initialArgb,
        glass = glass,
        backdrop = backdrop,
        onSave = onSave,
        onCancel = onCancel,
    )
}

@Composable
private fun TvSettingsColorPickerOverlay(
    initialArgb: Int,
    glass: Boolean,
    backdrop: LayerBackdrop,
    onSave: (Int) -> Unit,
    onCancel: () -> Unit,
) {
    CompositionLocalProvider(LocalAppBackdrop provides if (glass) backdrop else null) {
        TvColorWheelPicker(
            initialArgb = initialArgb,
            onSave = onSave,
            onCancel = onCancel,
        )
    }
}

@Composable
private fun TvSettingsListColumn(
    items: List<TvSettingsItem>,
    listState: LazyListState,
    rowRequesters: MutableMap<String, FocusRequester>,
    onItemFocused: (String) -> Unit,
    onItemActivated: (TvSettingsItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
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
                    onFocused = { onItemFocused(item.key) },
                    onActivate = { onItemActivated(item) },
                    modifier = Modifier.focusRequester(requester),
                )
            }
        }
    }
}

private fun activateSettingsItem(
    graph: AppGraph,
    item: TvSettingsItem,
    onOpen: (String) -> Unit,
) {
    when {
        item is TvSettingsItem.Toggle -> applyToggle(graph, item)
        item is TvSettingsItem.Info -> Unit
        else -> onOpen(item.key)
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
    val enabled = item !is TvSettingsItem.Info && (item !is TvSettingsItem.Toggle || item.enabled)
    val rowAlpha = if (enabled || item is TvSettingsItem.Info) 1f else 0.45f
    val rowDescription = "${item.label}, ${item.value}"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = rowAlpha }
            .semantics { contentDescription = rowDescription }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .tvCardSurface(shape = TvStyle.rowShape(), focused = focused)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onActivate)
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
            IosSwitch(checked = item.checked, enabled = item.enabled)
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
    pickerOpen: Boolean,
    onOpenCustomColor: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val firstRequester = remember(item.key) { FocusRequester() }
    LaunchedEffect(item.key, pickerOpen) {
        if (pickerOpen) return@LaunchedEffect
        withFrameNanos { }
        runCatching { firstRequester.requestFocus() }
    }
    Column(
        modifier = modifier
            .width(SettingsPanelWidth)
            .fillMaxHeight()
            .tvPanelArrival()
            .tvPanelSurface(shape = TvStyle.panelShape(), overVideo = false)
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
                    if (item.key == "material-accent" && optionId == MaterialAccent.CUSTOM.name) {
                        onOpenCustomColor()
                    } else {
                        applyChoice(graph, item.key, optionId)
                        onClose()
                    }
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
            val rowMod = if (idx == 0) Modifier.focusRequester(firstRequester) else Modifier
            Row(
                modifier = rowMod
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused }
                    .tvCardSurface(shape = TvStyle.rowShape(), focused = focused, selected = option.selected)
                    .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.RadioButton) { onPick(option.id) }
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
                .tvCardSurface(shape = TvStyle.rowShape(), focused = false)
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
        "true-black" -> graph.settings.update { it.copy(trueBlack = next) }
        "reduce-blur" -> graph.settings.update { it.copy(reduceBlur = next) }
        "liquid-glass" -> graph.settings.update { it.copy(liquidGlass = next) }
        "reduce-motion" -> graph.settings.update { it.copy(reduceAnimation = next) }
        "liquid-motion" -> graph.settings.update { it.copy(liquidMotion = next) }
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
        "theme-mode" -> ThemeMode.entries.firstOrNull { it.name == optionId }?.let { m ->
            graph.settings.update { it.copy(theme = m) }
        }
        "accent" -> Accent.entries.firstOrNull { it.name == optionId }?.let { a ->
            graph.settings.update { it.copy(accent = a) }
        }
        "material-accent" -> MaterialAccent.entries.firstOrNull { it.name == optionId }?.let { a ->
            graph.settings.update { it.copy(materialAccent = a) }
        }
        "wash" -> Wash.entries.firstOrNull { it.name == optionId }?.let { w ->
            graph.settings.update { it.copy(wash = w) }
        }
    }
}
