package app.pluto.ui.tv

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pluto.AppGraph
import app.pluto.data.Accent
import app.pluto.data.AudioQuality
import app.pluto.data.CaptionSize
import app.pluto.data.MaterialAccent
import app.pluto.data.PLAYBACK_SPEEDS
import app.pluto.data.SettingsState
import app.pluto.data.ThemeMode
import app.pluto.data.VideoQuality
import app.pluto.data.VisualStyle
import app.pluto.data.Wash
import app.pluto.ui.components.Avatar
import app.pluto.ui.components.IosSwitch
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.i18n.AppLanguage
import app.pluto.ui.i18n.AppLocale
import app.pluto.ui.i18n.Text
import app.pluto.ui.player.speedLabel
import app.pluto.ui.theme.accent
import kotlinx.coroutines.launch

private val SettingsPanelWidth = 420.dp

internal sealed interface TvSettingsSheetTarget {
    data class Hub(val id: TvSettingsHubId) : TvSettingsSheetTarget
    data object ProfileSwitch : TvSettingsSheetTarget
    data object WhatsNew : TvSettingsSheetTarget
    data object QuickTour : TvSettingsSheetTarget
}

@Composable
internal fun TvSettingsSheetPanel(
    target: TvSettingsSheetTarget,
    graph: AppGraph,
    pickerOpen: Boolean,
    onOpenCustomColor: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val firstRequester = remember(target) { FocusRequester() }
    val settings by graph.settings.state.collectAsState()
    LaunchedEffect(target, pickerOpen) {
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = sheetTitle(target),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            TvWatchTabChip(label = "Close", selected = false, onClick = onClose)
        }
        when (target) {
            is TvSettingsSheetTarget.Hub -> TvSettingsHubSheetBody(
                id = target.id,
                settings = settings,
                graph = graph,
                firstRequester = firstRequester,
                onOpenCustomColor = onOpenCustomColor,
                onClose = onClose,
            )
            TvSettingsSheetTarget.ProfileSwitch -> TvProfileSwitchSheet(graph, firstRequester, onClose)
            TvSettingsSheetTarget.WhatsNew -> TvInfoNoteSheet("What's new", "Pluto TV includes Home, Shorts, Watch, Channel, Search, Settings, You, and Subscriptions.")
            TvSettingsSheetTarget.QuickTour -> TvInfoNoteSheet("Quick tour", "Use D-pad arrows to move, OK to select, and Back to return.")
        }
    }
}

private fun sheetTitle(target: TvSettingsSheetTarget): String = when (target) {
    is TvSettingsSheetTarget.Hub -> target.id.title
    TvSettingsSheetTarget.ProfileSwitch -> "Switch"
    TvSettingsSheetTarget.WhatsNew -> "What's new"
    TvSettingsSheetTarget.QuickTour -> "Quick tour"
}

@Composable
private fun TvSettingsHubSheetBody(
    id: TvSettingsHubId,
    settings: SettingsState,
    graph: AppGraph,
    firstRequester: FocusRequester,
    onOpenCustomColor: () -> Unit,
    onClose: () -> Unit,
) {
    when (id) {
        TvSettingsHubId.APPEARANCE -> TvAppearanceSheet(settings, graph, firstRequester, onOpenCustomColor)
        TvSettingsHubId.QUALITY -> TvQualitySheet(settings, graph, firstRequester)
        TvSettingsHubId.PLAYBACK -> TvPlaybackSheet(settings, graph, firstRequester)
        TvSettingsHubId.AUTOPLAY -> TvSimpleToggleSheet(
            label = "Autoplay",
            checked = settings.autoplay,
            firstRequester = firstRequester,
            onToggle = { graph.settings.update { it.copy(autoplay = !it.autoplay) } },
        )
        TvSettingsHubId.DOUBLE_TAP -> TvDoubleTapSheet(settings, graph, firstRequester, onClose)
        TvSettingsHubId.SKIPPING -> TvSkippingSheet(settings, graph, firstRequester)
        TvSettingsHubId.PRIVACY -> TvPrivacySheet(settings, graph, firstRequester)
        TvSettingsHubId.WATCH_TOGETHER -> TvInfoNoteSheet("Watch together", "Host or join")
        TvSettingsHubId.LANGUAGE -> TvLanguageSheet(settings, graph, firstRequester, onClose)
        TvSettingsHubId.DEVICE -> TvDeviceCacheSheet(settings, graph, firstRequester, onClose)
        TvSettingsHubId.PHONE_REMOTE -> TvPhoneRemoteSheet()
        TvSettingsHubId.REPORT -> TvInfoNoteSheet("Report a problem", "https://github.com/Monkey453qw/pluto/issues")
        TvSettingsHubId.LICENCES -> TvLicencesSheet()
    }
}

@Composable
private fun TvAppearanceSheet(
    settings: SettingsState,
    graph: AppGraph,
    firstRequester: FocusRequester,
    onOpenCustomColor: () -> Unit,
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "app-styles-hdr") { TvSheetSectionLabel("Visual style") }
        itemsIndexed(VisualStyle.entries, key = { _, s -> "style-${s.name}" }) { idx, style ->
            TvSheetOptionRow(
                label = style.label,
                selected = settings.visualStyle == style,
                modifier = if (idx == 0) Modifier.focusRequester(firstRequester) else Modifier,
                onClick = { graph.settings.update { it.copy(visualStyle = style) } },
            )
        }
        item(key = "app-theme-hdr") { TvSheetSectionLabel("Background") }
        itemsIndexed(ThemeMode.entries, key = { _, m -> "theme-${m.name}" }) { _, mode ->
            TvSheetOptionRow(
                label = TvSettingsLogic.themeLabel(mode),
                selected = settings.theme == mode,
                onClick = { graph.settings.update { it.copy(theme = mode) } },
            )
        }
        item(key = "app-color-hdr") { TvSheetSectionLabel("Color") }
        if (settings.visualStyle == VisualStyle.MATERIAL_YOU) {
            itemsIndexed(MaterialAccent.entries, key = { _, a -> "mat-${a.name}" }) { _, choice ->
                TvSheetOptionRow(
                    label = choice.label,
                    selected = settings.materialAccent == choice,
                    onClick = {
                        if (choice == MaterialAccent.CUSTOM) onOpenCustomColor()
                        else graph.settings.update { it.copy(materialAccent = choice) }
                    },
                )
            }
        } else {
            itemsIndexed(Accent.entries, key = { _, a -> "acc-${a.name}" }) { _, choice ->
                TvSheetOptionRow(
                    label = choice.label,
                    selected = settings.accent == choice,
                    onClick = { graph.settings.update { it.copy(accent = choice) } },
                )
            }
        }
        item(key = "app-wash-hdr") { TvSheetSectionLabel("Light behind pages") }
        itemsIndexed(Wash.entries, key = { _, w -> "wash-${w.name}" }) { _, wash ->
            TvSheetOptionRow(
                label = wash.label,
                selected = settings.wash == wash,
                onClick = { graph.settings.update { it.copy(wash = wash) } },
            )
        }
        item(key = "app-true-black") {
            TvSheetToggleRow("True black", settings.trueBlack) {
                graph.settings.update { it.copy(trueBlack = !it.trueBlack) }
            }
        }
        item(key = "app-reduce-blur") {
            TvSheetToggleRow("Solid surfaces", settings.reduceBlur) {
                graph.settings.update { it.copy(reduceBlur = !it.reduceBlur) }
            }
        }
        item(key = "app-glass") {
            TvSheetToggleRow("Liquid glass", settings.liquidGlass && !settings.reduceBlur, enabled = !settings.reduceBlur) {
                graph.settings.update { it.copy(liquidGlass = !it.liquidGlass) }
            }
        }
        item(key = "app-reduce-motion") {
            TvSheetToggleRow("Reduce motion", settings.reduceAnimation) {
                graph.settings.update { it.copy(reduceAnimation = !it.reduceAnimation) }
            }
        }
        item(key = "app-liquid-motion") {
            TvSheetToggleRow("Liquid motion", settings.liquidMotion && !settings.reduceAnimation, enabled = !settings.reduceAnimation) {
                graph.settings.update { it.copy(liquidMotion = !it.liquidMotion) }
            }
        }
    }
}

@Composable
private fun TvQualitySheet(settings: SettingsState, graph: AppGraph, firstRequester: FocusRequester) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "q-wifi-hdr") { TvSheetSectionLabel("Wi-Fi") }
        itemsIndexed(VideoQuality.entries, key = { _, q -> "wifi-${q.name}" }) { idx, q ->
            TvSheetOptionRow(
                label = q.label,
                selected = settings.videoWifi == q,
                modifier = if (idx == 0) Modifier.focusRequester(firstRequester) else Modifier,
                onClick = { graph.settings.update { it.copy(videoWifi = q) } },
            )
        }
        item(key = "q-cell-hdr") { TvSheetSectionLabel("Mobile") }
        itemsIndexed(VideoQuality.entries, key = { _, q -> "cell-${q.name}" }) { _, q ->
            TvSheetOptionRow(
                label = q.label,
                selected = settings.videoCellular == q,
                onClick = { graph.settings.update { it.copy(videoCellular = q) } },
            )
        }
        item(key = "q-aud-hdr") { TvSheetSectionLabel("Audio quality") }
        itemsIndexed(AudioQuality.entries, key = { _, q -> "aud-${q.name}" }) { _, q ->
            TvSheetOptionRow(
                label = q.label,
                selected = settings.audioQuality == q,
                onClick = { graph.settings.update { it.copy(audioQuality = q) } },
            )
        }
    }
}

@Composable
private fun TvPlaybackSheet(settings: SettingsState, graph: AppGraph, firstRequester: FocusRequester) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "pb-resume") {
            TvSheetToggleRow("Resume playback", settings.resumePlayback, modifier = Modifier.focusRequester(firstRequester)) {
                graph.settings.update { it.copy(resumePlayback = !it.resumePlayback) }
            }
        }
        item(key = "pb-orig") {
            TvSheetToggleRow("Original audio", settings.preferOriginalAudio) {
                graph.sessionAudio = null
                graph.settings.update { it.copy(preferOriginalAudio = !it.preferOriginalAudio) }
            }
        }
        item(key = "pb-cap") {
            TvSheetToggleRow("Captions", settings.captions) {
                graph.settings.update { it.copy(captions = !it.captions) }
            }
        }
        item(key = "pb-spd-hdr") { TvSheetSectionLabel("Default speed") }
        itemsIndexed(PLAYBACK_SPEEDS, key = { _, s -> "spd-$s" }) { _, speed ->
            TvSheetOptionRow(
                label = speedLabel(speed),
                selected = settings.defaultSpeed == speed,
                onClick = { graph.settings.update { it.copy(defaultSpeed = speed, lastSpeed = null) } },
            )
        }
        item(key = "pb-size-hdr") { TvSheetSectionLabel("Caption size") }
        itemsIndexed(CaptionSize.entries, key = { _, c -> "cs-${c.name}" }) { _, c ->
            TvSheetOptionRow(
                label = c.label,
                selected = settings.captionSize == c,
                onClick = { graph.settings.update { it.copy(captionSize = c) } },
            )
        }
    }
}

@Composable
private fun TvDoubleTapSheet(
    settings: SettingsState,
    graph: AppGraph,
    firstRequester: FocusRequester,
    onClose: () -> Unit,
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(TvSettingsLogic.doubleTapChoicesSec, key = { _, s -> "dt-$s" }) { idx, sec ->
            TvSheetOptionRow(
                label = "${sec}s",
                selected = settings.doubleTapSeekSec == sec,
                modifier = if (idx == 0) Modifier.focusRequester(firstRequester) else Modifier,
                onClick = { graph.settings.update { it.copy(doubleTapSeekSec = sec) }; onClose() },
            )
        }
    }
}

@Composable
private fun TvSkippingSheet(settings: SettingsState, graph: AppGraph, firstRequester: FocusRequester) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TvSheetToggleRow("SponsorBlock", settings.sponsorBlock, modifier = Modifier.focusRequester(firstRequester)) {
            graph.settings.update { it.copy(sponsorBlock = !it.sponsorBlock) }
        }
        TvSheetToggleRow("Return YouTube Dislike", settings.returnDislike) {
            graph.settings.update { it.copy(returnDislike = !it.returnDislike) }
        }
    }
}

@Composable
private fun TvPrivacySheet(settings: SettingsState, graph: AppGraph, firstRequester: FocusRequester) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TvSheetToggleRow("Pause watch history", settings.pauseHistory, modifier = Modifier.focusRequester(firstRequester)) {
            graph.settings.update { it.copy(pauseHistory = !it.pauseHistory) }
        }
        TvSheetToggleRow("Pause search history", settings.pauseSearchHistory) {
            graph.settings.update { it.copy(pauseSearchHistory = !it.pauseSearchHistory) }
        }
    }
}

@Composable
private fun TvLanguageSheet(
    settings: SettingsState,
    graph: AppGraph,
    firstRequester: FocusRequester,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(AppLanguage.entries, key = { _, l -> l.code }) { idx, lang ->
            TvSheetOptionRow(
                label = lang.nativeName,
                selected = settings.appLanguage == lang.code,
                modifier = if (idx == 0) Modifier.focusRequester(firstRequester) else Modifier,
                onClick = {
                    AppLocale.remember(context, lang)
                    graph.settings.update { it.copy(appLanguage = lang.code) }
                    onClose()
                    generateSequence(context as Context?, { (it as? ContextWrapper)?.baseContext })
                        .filterIsInstance<Activity>().firstOrNull()?.recreate()
                },
            )
        }
    }
}

@Composable
private fun TvDeviceCacheSheet(
    settings: SettingsState,
    graph: AppGraph,
    firstRequester: FocusRequester,
    onClose: () -> Unit,
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(TvSettingsLogic.cacheStepsMb, key = { _, mb -> "mb-$mb" }) { idx, mb ->
            TvSheetOptionRow(
                label = TvSettingsLogic.cacheSizeLabel(mb),
                selected = settings.streamCacheMb == mb,
                modifier = if (idx == 0) Modifier.focusRequester(firstRequester) else Modifier,
                onClick = { graph.settings.update { it.copy(streamCacheMb = mb) }; onClose() },
            )
        }
    }
}

@Composable
private fun TvProfileSwitchSheet(
    graph: AppGraph,
    firstRequester: FocusRequester,
    onClose: () -> Unit,
) {
    val profiles by graph.account.profiles.collectAsState()
    val active by graph.account.active.collectAsState()
    val scope = rememberCoroutineScope()
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(profiles, key = { _, p -> p.id }) { idx, profile ->
            val label = profile.info?.name?.ifBlank { null } ?: profile.info?.email ?: "Guest"
            val mod = if (idx == 0) Modifier.focusRequester(firstRequester) else Modifier
            TvSheetOptionRow(
                label = label,
                selected = profile.id == active.id,
                modifier = mod,
                onClick = {
                    scope.launch { graph.account.switchTo(profile.id); onClose() }
                },
            )
        }
    }
}

@Composable
private fun TvLicencesSheet() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Pluto · GPL-3.0", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Text("Oriel © 2026 khush2003 · GPL-3.0", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("BitChord · GPL-3.0", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("InnerTubeX · GPL-3.0", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Echo-Music, Convx · GPL-3.0", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TvSimpleToggleSheet(
    label: String,
    checked: Boolean,
    firstRequester: FocusRequester,
    onToggle: () -> Unit,
) {
    TvSheetToggleRow(label, checked, modifier = Modifier.focusRequester(firstRequester), onToggle = onToggle)
}

@Composable
private fun TvPhoneRemoteSheet() {
    val code by TvRemoteServer.code.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Pairing code", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = code.ifEmpty { "----" },
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = "Enter this code in the Pluto Remote app on your phone.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TvInfoNoteSheet(title: String, detail: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TvSheetSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp, start = 4.dp),
    )
}

@Composable
private fun TvSheetOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .tvCardSurface(shape = TvStyle.rowShape(), focused = focused, selected = selected)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        if (selected) Icon(OrielIcons.Check, contentDescription = null, tint = accent(), modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun TvSheetToggleRow(
    label: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onToggle: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .tvCardSurface(shape = TvStyle.rowShape(), focused = focused, selected = checked)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, enabled = enabled, role = Role.Switch, onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        IosSwitch(checked = checked, enabled = enabled)
    }
}

@Composable
internal fun TvSettingsProfileHeader(
    avatar: String?,
    displayName: String,
    handle: String?,
    onSwitch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .tvCardSurface(shape = TvStyle.rowShape(), focused = false)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Avatar(url = avatar, size = 48.dp, name = displayName)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!handle.isNullOrBlank()) {
                Text(
                    text = handle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(4.dp))
        TvWatchTabChip(label = "Switch", selected = false, onClick = onSwitch)
        Spacer(Modifier.height(1.dp))
    }
}
