package app.pluto.ui.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pluto.core.model.Chip
import app.pluto.graph
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.i18n.Text
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accent

private val DropdownPanelWidth = 300.dp

internal val TvHomeCoral = Color(0xFFFF7A59)

@Composable
internal fun TvHomeTopBar(
    searchRequester: FocusRequester,
    onOpenSearch: () -> Unit,
    onMoveLeftToRail: () -> Unit,
    onMoveDown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val fg by animateColorAsState(
        if (focused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        TvStyle.colorSpec(),
        label = "tvHomeSearchFg",
    )

    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(accent()),
            )
            Text(
                text = "Pluto",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
            )
        }
        Row(
            modifier = Modifier
                .focusRequester(searchRequester)
                .semantics { contentDescription = "Search" }
                .onFocusChanged { focused = it.isFocused }
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionLeft -> { onMoveLeftToRail(); true }
                        Key.DirectionDown -> { onMoveDown(); true }
                        else -> false
                    }
                }
                .tvChipSurface(shape = CircleShape, focused = focused, selected = false)
                .clickable(interactionSource = interaction, indication = TilePress, role = Role.Button, onClick = onOpenSearch)
                .padding(horizontal = 18.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = OrielIcons.Search,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "Search",
                style = MaterialTheme.typography.labelLarge,
                color = fg,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun TvHomeGreetingAndCategory(
    categoryLabel: String,
    expanded: Boolean,
    dropdownRequester: FocusRequester,
    onToggleDropdown: () -> Unit,
    onMoveLeftToRail: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenProfile: () -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = TvHomeCoral,
                modifier = Modifier.size(24.dp),
            )
            Text(
                text = TV_HOME_GREETING,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = TvHomeCoral,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TvHomeCategoryPill(
                categoryLabel = categoryLabel,
                expanded = expanded,
                dropdownRequester = dropdownRequester,
                onToggleDropdown = onToggleDropdown,
                onMoveLeftToRail = onMoveLeftToRail,
                onMoveUp = onMoveUp,
                onMoveDown = onMoveDown,
            )
            TvHomeProfileButton(onClick = onOpenProfile, onMoveUp = onMoveUp)
        }
    }
}

@Composable
private fun TvHomeCategoryPill(
    categoryLabel: String,
    expanded: Boolean,
    dropdownRequester: FocusRequester,
    onToggleDropdown: () -> Unit,
    onMoveLeftToRail: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val fg by animateColorAsState(
        if (focused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        TvStyle.colorSpec(),
        label = "tvHomeCategoryFg",
    )
    Row(
            modifier = Modifier
                .focusRequester(dropdownRequester)
                .semantics { contentDescription = "$categoryLabel, Categories" }
                .onFocusChanged { focused = it.isFocused }
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionLeft -> { onMoveLeftToRail(); true }
                        Key.DirectionUp -> { onMoveUp(); true }
                        Key.DirectionDown -> { onMoveDown(); true }
                        else -> false
                    }
                }
                .tvChipSurface(shape = CircleShape, focused = focused, selected = expanded)
                .clickable(interactionSource = interaction, indication = TilePress, role = Role.Button, onClick = onToggleDropdown)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = categoryLabel,
                style = MaterialTheme.typography.labelLarge,
                color = fg,
                maxLines = 1,
            )
            Icon(
                imageVector = OrielIcons.Chevron,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp).rotate(if (expanded) -90f else 90f),
            )
        }
}

@Composable
private fun TvHomeProfileButton(
    onClick: () -> Unit,
    onMoveUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val account by context.graph.account.account.collectAsState()
    val label = account?.name?.trim()?.firstOrNull()?.uppercaseChar()?.toString() ?: "P"
    val fg by animateColorAsState(
        if (focused) MaterialTheme.colorScheme.onPrimary else TvHomeCoral,
        TvStyle.colorSpec(),
        label = "tvHomeProfileFg",
    )
    Box(
        modifier = modifier
            .size(40.dp)
            .semantics { contentDescription = "Account" }
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                    onMoveUp()
                    true
                } else {
                    false
                }
            }
            .tvChipSurface(shape = CircleShape, focused = focused, selected = false)
            .clickable(interactionSource = interaction, indication = TilePress, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
internal fun TvCategoryDropdownPanel(
    chips: List<Chip>,
    onSelect: (Chip) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val firstRequester = remember { FocusRequester() }
    LaunchedEffect(chips.size) {
        withFrameNanos { }
        runCatching { firstRequester.requestFocus() }
    }
    Column(
        modifier = modifier
            .widthIn(min = DropdownPanelWidth, max = DropdownPanelWidth)
            .heightIn(max = 360.dp)
            .tvPanelArrival()
            .tvPanelSurface(shape = TvStyle.panelShape(), overVideo = false)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Categories",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(8.dp))
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(chips, key = { i, c -> "${c.title}:$i" }) { index, chip ->
                val mod = if (chip.selected || (index == 0 && chips.none { it.selected })) {
                    Modifier.focusRequester(firstRequester)
                } else {
                    Modifier
                }
                TvCategoryOptionRow(
                    chip = chip,
                    onClick = { onSelect(chip) },
                    onMoveLeft = onClose,
                    modifier = mod,
                )
            }
        }
    }
}

@Composable
private fun TvCategoryOptionRow(
    chip: Chip,
    onClick: () -> Unit,
    onMoveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val fg by animateColorAsState(
        if (chip.selected) accent() else MaterialTheme.colorScheme.onSurface,
        TvStyle.colorSpec(),
        label = "tvCatRowFg",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft) {
                    onMoveLeft()
                    true
                } else {
                    false
                }
            }
            .tvCardSurface(shape = TvStyle.rowShape(), focused = focused, selected = chip.selected)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = chip.title,
            style = MaterialTheme.typography.bodyMedium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (chip.selected) {
            Icon(
                imageVector = OrielIcons.Check,
                contentDescription = null,
                tint = accent(),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
