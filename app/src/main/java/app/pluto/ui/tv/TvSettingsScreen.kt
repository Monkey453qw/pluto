package app.pluto.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pluto.BuildConfig
import app.pluto.data.MaterialAccent
import app.pluto.graph
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.glass.LocalAppBackdrop
import app.pluto.ui.glass.backdrop.backdrops.rememberLayerBackdrop
import app.pluto.ui.glass.backdropWanted
import app.pluto.ui.i18n.Text
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accent

private val SettingsHorizontalMargin = 48.dp
private val SettingsVerticalMargin = 27.dp
private const val PLUTO_SOURCE_URL = "https://github.com/Monkey453qw/pluto"

@Composable
fun TvSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val graph = LocalContext.current.graph
    val clipboard = LocalClipboardManager.current
    val settings by graph.settings.state.collectAsState()
    val signedIn by graph.account.signedIn.collectAsState()
    val account by graph.account.account.collectAsState()
    val displayName = account?.name?.ifBlank { null } ?: if (signedIn) account?.email ?: "Signed in" else "Signed out"
    val handle = account?.handle?.ifBlank { null } ?: account?.email

    val allRows = remember(settings) { TvSettingsLogic.buildHubRows(settings) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeSheet by remember { mutableStateOf<TvSettingsSheetTarget?>(null) }
    var showColorPicker by rememberSaveable { mutableStateOf(false) }
    var footerNotice by remember { mutableStateOf<String?>(null) }
    val shownRows = remember(allRows, searchQuery) { TvSettingsLogic.filterHubRows(allRows, searchQuery) }

    BackHandler(enabled = true) {
        settingsBack(
            pickerOpen = showColorPicker,
            sheetOpen = activeSheet != null,
            searchOpen = searchOpen,
            actions = TvSettingsBackActions(
                onClosePicker = { showColorPicker = false },
                onCloseSheet = { activeSheet = null },
                onCloseSearch = { searchOpen = false; searchQuery = "" },
                onBack = onBack,
            ),
        )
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
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .tvRecordBackdrop(glass && !showColorPicker, backdrop),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TvSettingsHeaderBar(
                    searchOpen = searchOpen,
                    onBack = onBack,
                    onToggleSearch = { settingsToggleSearch(searchOpen, { searchOpen = it }, { searchQuery = it }) },
                )
                if (searchOpen) {
                    TvSettingsSearchBox(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        onClose = { searchOpen = false },
                    )
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "settings-profile") {
                        TvSettingsProfileHeader(
                            avatar = account?.avatar,
                            displayName = displayName,
                            handle = handle,
                            onSwitch = { activeSheet = TvSettingsSheetTarget.ProfileSwitch },
                        )
                    }
                    if (shownRows.isEmpty()) {
                        item(key = "settings-empty") {
                            Text(
                                text = "No settings found",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    } else {
                        itemsIndexed(shownRows, key = { _, r -> r.id.name }) { _, row ->
                            TvSettingsHubRowView(
                                row = row,
                                onClick = { activeSheet = TvSettingsSheetTarget.Hub(row.id) },
                            )
                        }
                    }
                    item(key = "settings-footer") {
                        TvSettingsFooter(
                            version = BuildConfig.VERSION_NAME,
                            notice = footerNotice,
                            onWhatsNew = { activeSheet = TvSettingsSheetTarget.WhatsNew },
                            onQuickTour = { activeSheet = TvSettingsSheetTarget.QuickTour },
                            onSourceCode = {
                                clipboard.setText(AnnotatedString(PLUTO_SOURCE_URL))
                                footerNotice = "Link copied"
                            },
                        )
                    }
                }
            }
            activeSheet?.let { target ->
                CompositionLocalProvider(LocalAppBackdrop provides if (glass && !showColorPicker) backdrop else null) {
                    TvSettingsSheetPanel(
                        target = target,
                        graph = graph,
                        pickerOpen = showColorPicker,
                        onOpenCustomColor = { showColorPicker = true },
                        onClose = { activeSheet = null },
                    )
                }
            }
        }
        if (showColorPicker) {
            CompositionLocalProvider(LocalAppBackdrop provides if (glass) backdrop else null) {
                TvColorWheelPicker(
                    initialArgb = settings.materialCustomArgb,
                    onSave = { pickedArgb ->
                        graph.settings.update {
                            it.copy(materialAccent = MaterialAccent.CUSTOM, materialCustomArgb = pickedArgb)
                        }
                        showColorPicker = false
                    },
                    onCancel = { showColorPicker = false },
                )
            }
        }
    }
}

@Composable
private fun TvSettingsHeaderBar(
    searchOpen: Boolean,
    onBack: () -> Unit,
    onToggleSearch: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TvSettingsIconAction(icon = OrielIcons.Back, contentDesc = "Back", selected = false, onClick = onBack)
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        TvSettingsIconAction(icon = OrielIcons.Search, contentDesc = "Search", selected = searchOpen, onClick = onToggleSearch)
    }
}

@Composable
private fun TvSettingsIconAction(
    icon: ImageVector,
    contentDesc: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val fg by animateColorAsState(
        when {
            focused -> MaterialTheme.colorScheme.onPrimary
            selected -> accent()
            else -> MaterialTheme.colorScheme.onSurface
        },
        TvStyle.colorSpec(),
        label = "tvSetHdrFg",
    )
    Row(
        modifier = Modifier
            .semantics { contentDescription = contentDesc }
            .onFocusChanged { focused = it.isFocused }
            .tvChipSurface(shape = CircleShape, focused = focused, selected = selected)
            .clickable(interactionSource = interaction, indication = TilePress, role = Role.Button, onClick = onClick)
            .padding(10.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun TvSettingsSearchBox(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = query.ifBlank { "Search settings" },
            style = MaterialTheme.typography.titleSmall,
            color = if (query.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .tvCardSurface(shape = TvStyle.rowShape(), focused = false, selected = true)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        )
        TvOnScreenKeyboard(
            onKey = { key -> onQueryChange(TvKeyboardLogic.applyKey(query, key)) },
            onSubmit = onClose,
            submitLabel = "Done",
        )
    }
}

@Composable
private fun TvSettingsHubRowView(
    row: TvSettingsHubRow,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val desc = if (row.value.isBlank()) row.title else "${row.title}, ${row.value}"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = desc }
            .onFocusChanged { focused = it.isFocused }
            .tvCardSurface(shape = TvStyle.rowShape(), focused = focused)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = settingsHubIcon(row.id),
            contentDescription = null,
            tint = if (focused) accent() else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = row.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (row.value.isNotBlank()) {
            Text(
                text = row.value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = OrielIcons.Chevron,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun TvSettingsFooter(
    version: String,
    notice: String?,
    onWhatsNew: () -> Unit,
    onQuickTour: () -> Unit,
    onSourceCode: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp, start = 4.dp, end = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Pluto. Made by Vishesh", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
        Text(version, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            "Free software under the GNU GPL v3. Not affiliated with YouTube.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "ft-news") { TvWatchTabChip("What's new", selected = false, onClick = onWhatsNew) }
            item(key = "ft-tour") { TvWatchTabChip("Quick tour", selected = false, onClick = onQuickTour) }
            item(key = "ft-src") { TvWatchTabChip("Source code", selected = false, onClick = onSourceCode) }
        }
        if (!notice.isNullOrBlank()) {
            Text(notice, style = MaterialTheme.typography.labelMedium, color = accent())
        }
    }
}

private fun settingsHubIcon(id: TvSettingsHubId): ImageVector = when (id) {
    TvSettingsHubId.APPEARANCE -> OrielIcons.Liquid
    TvSettingsHubId.QUALITY -> OrielIcons.Quality
    TvSettingsHubId.PLAYBACK -> OrielIcons.Play
    TvSettingsHubId.AUTOPLAY -> OrielIcons.Autoplay
    TvSettingsHubId.DOUBLE_TAP -> OrielIcons.FastForward
    TvSettingsHubId.SKIPPING -> OrielIcons.Chapters
    TvSettingsHubId.PRIVACY -> OrielIcons.Info
    TvSettingsHubId.WATCH_TOGETHER -> OrielIcons.WatchTogether
    TvSettingsHubId.LANGUAGE -> OrielIcons.Language
    TvSettingsHubId.DEVICE -> OrielIcons.Videos
    TvSettingsHubId.PHONE_REMOTE -> OrielIcons.Tune
    TvSettingsHubId.REPORT -> OrielIcons.Report
    TvSettingsHubId.LICENCES -> OrielIcons.Info
}

private class TvSettingsBackActions(
    val onClosePicker: () -> Unit,
    val onCloseSheet: () -> Unit,
    val onCloseSearch: () -> Unit,
    val onBack: () -> Unit,
)

/** Resolves Back in settings: close the picker, sheet or search first, else leave. */
private fun settingsBack(pickerOpen: Boolean, sheetOpen: Boolean, searchOpen: Boolean, actions: TvSettingsBackActions) {
    when {
        pickerOpen -> actions.onClosePicker()
        sheetOpen -> actions.onCloseSheet()
        searchOpen -> actions.onCloseSearch()
        else -> actions.onBack()
    }
}

/** Opens or closes the settings search, clearing the query on close. */
private fun settingsToggleSearch(open: Boolean, onOpen: (Boolean) -> Unit, onQuery: (String) -> Unit) {
    onOpen(!open)
    if (open) onQuery("")
}
