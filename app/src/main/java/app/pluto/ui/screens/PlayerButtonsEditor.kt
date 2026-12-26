package app.pluto.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.pluto.data.DEFAULT_PLAYER_BUTTONS_FULLSCREEN
import app.pluto.data.DEFAULT_PLAYER_BUTTONS_FULLSCREEN_BOTTOM
import app.pluto.data.DEFAULT_PLAYER_BUTTONS_PORTRAIT
import app.pluto.data.DEFAULT_PLAYER_BUTTONS_PORTRAIT_BOTTOM
import app.pluto.data.PlayerButton
import app.pluto.ui.components.ChoiceChip
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.SHEET_GUTTER
import app.pluto.ui.components.SegmentedControl
import app.pluto.ui.components.SheetNote
import app.pluto.ui.components.quietInk
import app.pluto.ui.haptics.Haptic
import app.pluto.ui.haptics.rememberHaptics
import app.pluto.ui.player.buttonIcon
import app.pluto.ui.theme.DestructiveRedDark
import app.pluto.ui.theme.DestructiveRedLight
import app.pluto.ui.theme.LocalIsDark
import app.pluto.ui.theme.accent
import kotlin.math.roundToInt

private enum class EditorOrientation(val label: String) { PORTRAIT("Portrait"), LANDSCAPE("Landscape") }

private enum class EditorZone { TOP, BOTTOM, TRAY }

/**
 * Where a dragged button currently is, and where it would land. All rectangles are in root
 * coordinates, captured fresh on every layout pass, so stale slots from removed buttons are
 * never read.
 */
private class EditorDrag {
    var active by mutableStateOf<PlayerButton?>(null)
    var from by mutableStateOf<EditorZone?>(null)
    var pointer by mutableStateOf(Offset.Zero)
    var hoverZone by mutableStateOf<EditorZone?>(null)
    var hoverIndex by mutableIntStateOf(0)
    var rootOrigin by mutableStateOf(Offset.Zero)
    var topRowRect by mutableStateOf(Rect.Zero)
    var bottomRowRect by mutableStateOf(Rect.Zero)
    var trayRect by mutableStateOf(Rect.Zero)
    val slots = mutableStateMapOf<PlayerButton, Rect>()

    fun begin(button: PlayerButton, zone: EditorZone, at: Offset) {
        active = button
        from = zone
        pointer = at
        updateHover()
    }

    fun moveBy(delta: Offset) {
        pointer += delta
        updateHover()
    }

    fun updateHover() {
        val pad = 48f
        when {
            topRowRect.inflate(pad).contains(pointer) -> {
                hoverZone = EditorZone.TOP
                hoverIndex = slotIndex(topRowRect, pointer.x)
            }
            bottomRowRect.inflate(pad).contains(pointer) -> {
                hoverZone = EditorZone.BOTTOM
                hoverIndex = slotIndex(bottomRowRect, pointer.x)
            }
            trayRect.inflate(24f).contains(pointer) && from != EditorZone.TRAY -> {
                hoverZone = EditorZone.TRAY
                hoverIndex = 0
            }
            else -> {
                // Dragged out of the player and off the tray: no drop.
                hoverZone = null
                hoverIndex = 0
            }
        }
    }

    /** Number of slots before [x] in the row whose rect is [row], in left-to-right order. */
    private fun slotIndex(row: Rect, x: Float): Int {
        val inside = slots.values.filter { it.center.y >= row.top - 8f && it.center.y <= row.bottom + 8f }.sortedBy { it.left }
        inside.forEachIndexed { i, r -> if (x < r.center.x) return i }
        return inside.size
    }

    fun clear() {
        active = null
        from = null
        hoverZone = null
        hoverIndex = 0
    }
}

/**
 * Player buttons editor: Portrait and Landscape tabs, each with a top and a bottom row.
 * Drag to reorder, drag between rows, drag to the tray (or tap Remove) to take a button off
 * the player, and add unused buttons from the tray. Every change saves at once.
 */
@Suppress("CyclomaticComplexMethod")
@Composable
internal fun PlayerButtonsSettings(p: SettingsPage) {
    val haptics = rememberHaptics()
    val dark = LocalIsDark.current
    val danger = if (dark) DestructiveRedDark else DestructiveRedLight
    var orientation by remember { mutableStateOf(EditorOrientation.PORTRAIT) }
    var selected by remember { mutableStateOf<PlayerButton?>(null) }
    val drag = remember { EditorDrag() }
    val density = LocalDensity.current
    LaunchedEffect(orientation) {
        drag.clear()
        drag.slots.clear()
        selected = null
    }
    val landscape = orientation == EditorOrientation.LANDSCAPE
    val top = if (landscape) p.s.playerButtonsFullscreen else p.s.playerButtonsPortrait
    val bottom = if (landscape) p.s.playerButtonsFullscreenBottom else p.s.playerButtonsPortraitBottom

    fun saveLayout(nextTop: List<PlayerButton>, nextBottom: List<PlayerButton>) {
        haptics.play(Haptic.Select)
        p.set { s ->
            if (landscape) s.copy(playerButtonsFullscreen = nextTop, playerButtonsFullscreenBottom = nextBottom)
            else s.copy(playerButtonsPortrait = nextTop, playerButtonsPortraitBottom = nextBottom)
        }
    }

    fun commitDrop() {
        val btn = drag.active ?: return
        val target = drag.hoverZone
        val source = drag.from
        val rawIndex = drag.hoverIndex
        drag.clear()
        if (target == null || btn == null) return
        val nextTop = top.filterNot { it == btn }.toMutableList()
        val nextBottom = bottom.filterNot { it == btn }.toMutableList()
        when (target) {
            EditorZone.TRAY -> {
                if (selected == btn) selected = null
                saveLayout(nextTop, nextBottom)
            }
            EditorZone.TOP -> {
                var i = rawIndex
                if (source == EditorZone.TOP) {
                    val old = top.indexOf(btn)
                    if (old in 0 until i) i -= 1
                }
                nextTop.add(i.coerceIn(0, nextTop.size), btn)
                selected = btn
                saveLayout(nextTop, nextBottom)
            }
            EditorZone.BOTTOM -> {
                var i = rawIndex
                if (source == EditorZone.BOTTOM) {
                    val old = bottom.indexOf(btn)
                    if (old in 0 until i) i -= 1
                }
                nextBottom.add(i.coerceIn(0, nextBottom.size), btn)
                selected = btn
                saveLayout(nextTop, nextBottom)
            }
        }
    }

    fun remove(btn: PlayerButton) {
        if (selected == btn) selected = null
        saveLayout(top - btn, bottom - btn)
    }

    fun add(btn: PlayerButton) {
        if (btn in top || btn in bottom) return
        selected = btn
        saveLayout(top + btn, bottom)
    }

    fun nudge(btn: PlayerButton, delta: Int) {
        val inTop = btn in top
        val source = (if (inTop) top else bottom).toMutableList()
        val at = source.indexOf(btn)
        val to = at + delta
        if (at < 0 || to !in source.indices) return
        source.add(to, source.removeAt(at))
        if (inTop) saveLayout(source, bottom) else saveLayout(top, source)
    }

    fun moveBetweenRows(btn: PlayerButton) {
        if (btn in top) saveLayout(top - btn, bottom + btn)
        else if (btn in bottom) saveLayout(top + btn, bottom - btn)
    }

    Box(Modifier.fillMaxWidth().onGloballyPositioned { drag.rootOrigin = it.boundsInRoot().topLeft }) {
        Column(Modifier.fillMaxWidth().padding(horizontal = SHEET_GUTTER), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SheetNote("Drag buttons along a row, between the top and bottom rows, or down to the tray to remove them. Tap a button for quick controls. Changes save at once.")
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SegmentedControl(
                    options = EditorOrientation.entries,
                    selected = orientation,
                    label = { it.label },
                    onSelect = { orientation = it },
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier.heightIn(min = 40.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (dark) 0.10f else 0.06f))
                        .clickable(role = Role.Button) {
                            selected = null
                            saveLayout(
                                if (landscape) DEFAULT_PLAYER_BUTTONS_FULLSCREEN else DEFAULT_PLAYER_BUTTONS_PORTRAIT,
                                if (landscape) DEFAULT_PLAYER_BUTTONS_FULLSCREEN_BOTTOM else DEFAULT_PLAYER_BUTTONS_PORTRAIT_BOTTOM,
                            )
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Reset", style = MaterialTheme.typography.labelMedium, color = danger) }
            }

            PlayerPreview(
                landscape = landscape,
                top = top,
                bottom = bottom,
                selected = selected,
                drag = drag,
                onSelect = { btn -> selected = if (selected == btn) null else btn },
                onFlip = { orientation = if (landscape) EditorOrientation.PORTRAIT else EditorOrientation.LANDSCAPE },
                onCommitDrop = ::commitDrop,
            )

            val pick = selected?.takeIf { it in top || it in bottom }
            if (pick != null) {
                val inTop = pick in top
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (dark) 0.10f else 0.06f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(buttonIcon(pick), null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(17.dp))
                    Text(
                        pick.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    QuickPill("◀") { nudge(pick, -1) }
                    QuickPill("▶") { nudge(pick, 1) }
                    QuickPill(if (inTop) "Bottom ↓" else "Top ↑") { moveBetweenRows(pick) }
                    QuickPill("Remove", tint = danger) { remove(pick) }
                }
            }

            val used = remember(top, bottom) { (top + bottom).toSet() }
            val available = PlayerButton.entries.filter { it !in used }
            val overTray = drag.active != null && drag.from != EditorZone.TRAY && drag.hoverZone == EditorZone.TRAY
            val trayBorder by animateColorAsState(if (overTray) danger else Color.Transparent, label = "trayBorder")
            val trayBg by animateColorAsState(if (overTray) danger.copy(alpha = 0.12f) else MaterialTheme.colorScheme.onSurface.copy(alpha = if (dark) 0.05f else 0.03f), label = "trayBg")
            Column(
                Modifier.fillMaxWidth()
                    .onGloballyPositioned { drag.trayRect = it.boundsInRoot() }
                    .clip(RoundedCornerShape(16.dp))
                    .background(trayBg)
                    .border(1.dp, trayBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    if (available.isEmpty()) "Every button is on the player" else "Add a button · drag here to remove",
                    style = MaterialTheme.typography.labelMedium, color = if (overTray) danger else quietInk(),
                )
                if (available.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        available.forEach { btn -> ChoiceChip(btn.label, false) { add(btn) } }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        // The lifted copy that follows the finger.
        drag.active?.let { btn ->
            val ghostW = 112.dp
            Row(
                Modifier
                    .align(Alignment.TopStart)
                    .zIndex(10f)
                    .offset {
                        IntOffset(
                            (drag.pointer.x - drag.rootOrigin.x - with(density) { ghostW.toPx() } / 2).roundToInt(),
                            (drag.pointer.y - drag.rootOrigin.y - with(density) { 22.dp.toPx() }).roundToInt(),
                        )
                    }
                    .width(ghostW)
                    .height(44.dp)
                    .graphicsLayer { alpha = 0.92f; scaleX = 1.04f; scaleY = 1.04f }
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF23242B))
                    .border(1.dp, accent(), RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(buttonIcon(btn), null, tint = Color.White, modifier = Modifier.size(18.dp))
                Text(btn.label, style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickPill(label: String, tint: Color? = null, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    Box(
        Modifier.heightIn(min = 34.dp).clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f))
            .clickable(role = Role.Button) { haptics.play(Haptic.Tap); onClick() }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.labelMedium, color = tint ?: MaterialTheme.colorScheme.onSurface, maxLines = 1) }
}

@Composable
private fun PlayerPreview(
    landscape: Boolean,
    top: List<PlayerButton>,
    bottom: List<PlayerButton>,
    selected: PlayerButton?,
    drag: EditorDrag,
    onSelect: (PlayerButton) -> Unit,
    onFlip: () -> Unit,
    onCommitDrop: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    if (landscape) {
        // Fullscreen landscape preview, as the player looks in full screen.
        PlayerPreviewFrame(
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            landscape = true,
            top = top,
            bottom = bottom,
            selected = selected,
            drag = drag,
            onSelect = onSelect,
            onFlip = onFlip,
            onCommitDrop = onCommitDrop,
        )
    } else {
        // Portrait watch page: the small inline 16:9 player with the page below it.
        Column(Modifier.fillMaxWidth()) {
            PlayerPreviewFrame(
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                landscape = false,
                top = top,
                bottom = bottom,
                selected = selected,
                drag = drag,
                onSelect = onSelect,
                onFlip = onFlip,
                onCommitDrop = onCommitDrop,
            )
            PortraitWatchPageMock(shape)
        }
    }
}

@Composable
private fun PlayerPreviewFrame(
    modifier: Modifier,
    landscape: Boolean,
    top: List<PlayerButton>,
    bottom: List<PlayerButton>,
    selected: PlayerButton?,
    drag: EditorDrag,
    onSelect: (PlayerButton) -> Unit,
    onFlip: () -> Unit,
    onCommitDrop: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val topHover = drag.active != null && drag.hoverZone == EditorZone.TOP
    val bottomHover = drag.active != null && drag.hoverZone == EditorZone.BOTTOM
    Column(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF1A2030), Color(0xFF0B0D14), Color(0xFF15101E))))
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
            .padding(8.dp),
    ) {
        // Top row: minimise/exit at the start, the title beside it only in fullscreen, buttons at the end.
        Row(
            Modifier.fillMaxWidth().onGloballyPositioned { drag.topRowRect = it.boundsInRoot() }.padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OverlaySlot(
                icon = OrielIcons.Collapse,
                label = if (landscape) "Portrait preview" else null,
                onClick = if (landscape) onFlip else null,
            )
            if (landscape) {
                Spacer(Modifier.width(2.dp))
                Text(
                    "Video title", style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.86f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (top.isEmpty()) EmptyRowHint("Top row", topHover) else top.forEach { btn ->
                EditableSlot(btn, EditorZone.TOP, selected, drag, onSelect) { onCommitDrop() }
            }
        }
        Spacer(Modifier.weight(1f))
        // Bottom: time, the custom buttons and the fullscreen button on one line, then the scrub bar.
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                Modifier.fillMaxWidth().onGloballyPositioned { drag.bottomRowRect = it.boundsInRoot() }.padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "0:00 / 0:00", style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.70f),
                )
                Row(
                    Modifier.weight(1f).padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (bottom.isEmpty()) EmptyRowHint("Bottom row", bottomHover) else bottom.forEach { btn ->
                        EditableSlot(btn, EditorZone.BOTTOM, selected, drag, onSelect) { onCommitDrop() }
                    }
                }
                OverlaySlot(
                    icon = if (landscape) OrielIcons.FullscreenExit else OrielIcons.Fullscreen,
                    label = if (landscape) "Portrait preview" else "Landscape preview",
                    onClick = onFlip,
                    size = 30.dp,
                    iconSize = 18.dp,
                )
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 2.dp).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.26f)))
        }
    }
}

@Composable
private fun PortraitWatchPageMock(shape: RoundedCornerShape) {
    Column(
        Modifier.fillMaxWidth().padding(top = 10.dp).clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.fillMaxWidth(0.88f).height(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)))
            Box(Modifier.fillMaxWidth(0.58f).height(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.fillMaxWidth(0.48f).height(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)))
                Box(Modifier.fillMaxWidth(0.68f).height(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f)))
            }
            Box(Modifier.width(76.dp).height(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)))
        }
    }
}

@Composable
private fun EmptyRowHint(label: String, hover: Boolean) {
    Box(
        Modifier.height(38.dp).widthIn(min = 92.dp).clip(RoundedCornerShape(12.dp))
            .background(if (hover) accent().copy(alpha = 0.18f) else Color.White.copy(alpha = 0.05f))
            .border(1.dp, if (hover) accent() else Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.55f)) }
}

@Composable
private fun OverlaySlot(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String?,
    onClick: (() -> Unit)? = null,
    size: androidx.compose.ui.unit.Dp = 38.dp,
    iconSize: androidx.compose.ui.unit.Dp = 19.dp,
) {
    val base = Modifier.size(size).clip(CircleShape).background(Color.Black.copy(alpha = 0.32f))
    Box(
        if (onClick != null) base.clickable(role = Role.Button, onClick = onClick) else base,
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = Color.White, modifier = Modifier.size(iconSize)) }
}

@Composable
private fun EditableSlot(
    btn: PlayerButton,
    zone: EditorZone,
    selected: PlayerButton?,
    drag: EditorDrag,
    onSelect: (PlayerButton) -> Unit,
    onCommitDrop: () -> Unit,
) {
    val haptics = rememberHaptics()
    val isDragged = drag.active == btn
    val isSelected = selected == btn
    val ring = if (isSelected) accent() else Color.White.copy(alpha = 0.18f)
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(
        Modifier
            .onGloballyPositioned {
                val r = it.boundsInRoot()
                drag.slots[btn] = r
                origin = r.topLeft
            }
            .graphicsLayer { alpha = if (isDragged) 0.22f else 1f }
            .size(36.dp)
            .clip(CircleShape)
            .background(if (isSelected) accent().copy(alpha = 0.20f) else Color.Black.copy(alpha = 0.34f))
            .border(1.dp, ring, CircleShape)
            .pointerInput(btn, zone) {
                detectDragGestures(
                    onDragStart = { at ->
                        haptics.play(Haptic.Tap)
                        drag.begin(btn, zone, origin + at)
                    },
                    onDrag = { change, delta ->
                        change.consume()
                        drag.moveBy(delta)
                    },
                    onDragEnd = { onCommitDrop() },
                    onDragCancel = { drag.clear() },
                )
            }
            .clickable(role = Role.Button) { haptics.play(Haptic.Tap); onSelect(btn) },
        contentAlignment = Alignment.Center,
    ) {
        Icon(buttonIcon(btn), btn.label, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}
