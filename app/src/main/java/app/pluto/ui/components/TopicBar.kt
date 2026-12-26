package app.pluto.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import app.pluto.core.model.Chip
import app.pluto.ui.glass.glassContentColor
import app.pluto.ui.glass.glassSurface
import app.pluto.ui.haptics.Haptic
import app.pluto.ui.haptics.rememberHaptics
import app.pluto.ui.theme.LocalLiquidMotion
import app.pluto.ui.theme.LocalReduceAnimation
import app.pluto.ui.theme.Sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

private val BAR_HEIGHT = 44.dp

/**
 * Home's category: one small glass box with the chosen topic's name. Tapping it drops down
 * the full list in a glass menu; choosing one loads that feed.
 */
@Composable
fun TopicBar(chips: List<Chip>, onSelect: (Chip) -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val ink = glassContentColor()
    val selected = chips.firstOrNull { it.selected } ?: chips.firstOrNull()
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(50)
    val menuShape = RoundedCornerShape(18.dp)
    val gap = with(LocalDensity.current) { 6.dp.roundToPx() }
    val barPx = with(LocalDensity.current) { BAR_HEIGHT.roundToPx() }
    val liquid = LocalLiquidMotion.current && !LocalReduceAnimation.current
    val menuState = remember { MutableTransitionState(false) }
    menuState.targetState = open
    val chevronRotation by animateFloatAsState(
        targetValue = if (open) 180f else 90f,
        animationSpec = if (liquid) Sp.Bouncy.unit else snap(),
        label = "topicChevron",
    )

    Box(modifier) {
        Box(
            Modifier.heightIn(min = BAR_HEIGHT).glassSurface(shape).clip(shape)
                .clickable(remember { MutableInteractionSource() }, indication = null, enabled = chips.isNotEmpty()) {
                    haptics.play(Haptic.Select)
                    open = true
                }
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    selected?.title ?: "Home", maxLines = 1, color = ink,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    OrielIcons.Chevron, null, tint = ink.copy(alpha = 0.85f),
                    modifier = Modifier.size(13.dp).rotate(chevronRotation),
                )
            }
        }
        if (menuState.currentState || menuState.targetState) {
            TopicMenu(
                menuState = menuState,
                liquid = liquid,
                chips = chips,
                ink = ink,
                menuShape = menuShape,
                barPx = barPx,
                gap = gap,
                onDismiss = { open = false },
                onPick = { chip ->
                    open = false
                    if (!chip.selected) {
                        haptics.play(Haptic.Select)
                        onSelect(chip)
                    }
                },
            )
        }
    }
}

@Composable
private fun TopicMenu(
    menuState: MutableTransitionState<Boolean>,
    liquid: Boolean,
    chips: List<Chip>,
    ink: androidx.compose.ui.graphics.Color,
    menuShape: RoundedCornerShape,
    barPx: Int,
    gap: Int,
    onDismiss: () -> Unit,
    onPick: (Chip) -> Unit,
) {
    val menuMotion = if (liquid) Sp.Bouncy.unit else snap()
    Popup(
        alignment = Alignment.TopEnd,
        offset = IntOffset(0, barPx + gap),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        AnimatedVisibility(
            visibleState = menuState,
            enter = fadeIn(menuMotion) + scaleIn(
                initialScale = 0.88f, transformOrigin = TransformOrigin(1f, 0f), animationSpec = menuMotion,
            ),
            exit = fadeOut(menuMotion) + scaleOut(
                targetScale = 0.88f, transformOrigin = TransformOrigin(1f, 0f), animationSpec = menuMotion,
            ),
        ) {
            Column(
                Modifier.widthIn(min = 180.dp, max = 280.dp).glassSurface(menuShape, panel = true).clip(menuShape)
                    .padding(vertical = 6.dp),
            ) {
                chips.forEach { chip ->
                    TopicRow(chip, ink, onPick)
                }
            }
        }
    }
}

@Composable
private fun TopicRow(chip: Chip, ink: androidx.compose.ui.graphics.Color, onPick: (Chip) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 46.dp)
            .clickable(remember { MutableInteractionSource() }, indication = null) { onPick(chip) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            chip.title, color = ink.copy(alpha = if (chip.selected) 1f else 0.82f),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (chip.selected) FontWeight.SemiBold else FontWeight.Medium),
            maxLines = 1, modifier = Modifier.weight(1f),
        )
        if (chip.selected) {
            Spacer(Modifier.width(10.dp))
            Icon(OrielIcons.Check, "Selected", tint = ink, modifier = Modifier.size(16.dp))
        }
    }
}

/** How far the feed gives under two fingers before it turns into the next layout. */
private const val GIVE = 0.10f
private const val TURN_OUT = 1.28f
private const val TURN_IN = 0.80f

/**
 * A pinch on a grid: it swells or draws in under the fingers, and past a point turns into the
 * next size, arriving from the size the fingers left it at.
 */
@Stable
class FeedPinch(private val scope: CoroutineScope) {
    internal val scale = Animatable(1f)
    internal val alpha = Animatable(1f)

    fun arrive(direction: Int, reduce: Boolean) {
        if (reduce) return
        scope.launch(start = CoroutineStart.UNDISPATCHED) { scale.snapTo(1f - 0.06f * direction); scale.animateTo(1f, Sp.Bouncy.unit) }
        scope.launch(start = CoroutineStart.UNDISPATCHED) { alpha.snapTo(0.35f); alpha.animateTo(1f, androidx.compose.animation.core.tween(180)) }
    }

    internal fun follow(zoom: Float) {
        val out = (zoom - 1f) / (if (zoom > 1f) TURN_OUT - 1f else 1f - TURN_IN)
        scope.launch(start = CoroutineStart.UNDISPATCHED) { scale.snapTo(1f + out.coerceIn(-1f, 1f) * GIVE) }
    }

    internal fun release() {
        scope.launch { scale.animateTo(1f, Sp.Bouncy.unit) }
    }
}

@Composable
fun rememberFeedPinch(): FeedPinch {
    val scope = rememberCoroutineScope()
    return remember { FeedPinch(scope) }
}

/** [onTurn] gets 1 for bigger cards, -1 for more of them, and says whether there was a layout to turn to. */
@Composable
fun Modifier.feedPinch(pinch: FeedPinch, onTurn: (Int) -> Boolean): Modifier {
    val turn = rememberUpdatedState(onTurn)
    return this
        .pointerInput(pinch) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var zoom = 1f
                var pinching = false
                do {
                    // Before the list sees them: two fingers are a pinch, not a scroll.
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.count { it.pressed } >= 2) {
                        zoom *= event.calculateZoom()
                        pinching = true
                        event.changes.forEach { it.consume() }
                        val way = if (zoom > TURN_OUT) 1 else if (zoom < TURN_IN) -1 else 0
                        if (way != 0) {
                            zoom = 1f
                            if (!turn.value(way)) pinch.release()
                        } else if (!pinch.alpha.isRunning) pinch.follow(zoom)
                    } else if (pinching) event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
                if (pinching) pinch.release()
            }
        }
        .graphicsLayer {
            scaleX = pinch.scale.value
            scaleY = pinch.scale.value
            alpha = pinch.alpha.value
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }
}
