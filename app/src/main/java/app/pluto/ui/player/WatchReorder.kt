package app.pluto.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.pluto.core.model.Item
import app.pluto.core.model.Playlist
import app.pluto.core.model.Video
import app.pluto.ui.AppState
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.veil
import app.pluto.ui.glass.glassSurface
import app.pluto.ui.haptics.Haptic
import app.pluto.ui.haptics.Haptics
import app.pluto.ui.haptics.rememberHaptics
import kotlin.math.pow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal fun relatedRowKey(id: String): String = "rel:$id"

internal fun reorderableItems(related: List<Item>): List<Item> = related.filter {
    (it is Video && !it.isShort && !it.isUpcoming && it.id.isNotBlank()) ||
        (it is Playlist && it.id.isNotBlank())
}.distinctBy { it.id }

/**
 * Reorders the Next list in place while a handle is held. The order is written as rows pass
 * each other, and the list scrolls near its top or bottom edge, faster with a faster drag.
 */
@Stable
internal class RelatedReorder(
    private val scope: CoroutineScope,
    private val haptics: Haptics,
    private val list: LazyListState,
    var density: Float,
    var onReorder: (List<Item>) -> Unit,
) {
    private var saved: List<Item> = emptyList()
    private var working: List<Item> = emptyList()
    private var autoJob: Job? = null
    private var velocity = 0f
    private var lastDragAt = 0L
    private var offsetY by mutableFloatStateOf(0f)
    var held: String? by mutableStateOf(null)
        private set

    fun sync(items: List<Item>) {
        if (held == null) saved = items
    }

    val hasRows: Boolean get() = saved.isNotEmpty()

    fun rowModifier(id: String): Modifier =
        if (held != id) Modifier
        else Modifier.zIndex(1f).graphicsLayer {
            translationY = offsetY
            scaleX = 1.025f
            scaleY = 1.025f
            shadowElevation = 14f * density
        }

    fun handle(id: String): Modifier = Modifier.pointerInput(id) {
        detectDragGesturesAfterLongPress(
            onDragStart = { start(id) },
            onDragEnd = { release() },
            onDragCancel = { release() },
        ) { change, dragAmount ->
            change.consume()
            val now = System.nanoTime()
            if (lastDragAt != 0L) {
                val dt = ((now - lastDragAt) / 1e9f).coerceIn(0.001f, 0.05f)
                velocity = velocity * 0.55f + (kotlin.math.abs(dragAmount.y) / dt) * 0.45f
            }
            lastDragAt = now
            if (held == id) {
                offsetY += dragAmount.y
                val direction = if (dragAmount.y > 0f) 1 else if (dragAmount.y < 0f) -1 else 0
                if (direction != 0) settle(id, direction)
            }
        }
    }

    private fun start(id: String) {
        autoJob?.cancel()
        working = saved.toList()
        if (working.none { it.id == id }) return
        held = id
        offsetY = 0f
        velocity = 0f
        lastDragAt = System.nanoTime()
        haptics.play(Haptic.Tick)
        autoScroll(id)
    }

    private fun release() {
        val id = held ?: return
        autoJob?.cancel()
        autoJob = null
        velocity = 0f
        lastDragAt = 0L
        val from = offsetY
        scope.launch {
            Animatable(from).animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 620f)) { offsetY = value }
            if (held == id) {
                held = null
                offsetY = 0f
            }
        }
        haptics.play(Haptic.Select)
    }

    fun cancel() {
        autoJob?.cancel()
        autoJob = null
        held = null
        offsetY = 0f
        velocity = 0f
        lastDragAt = 0L
    }

    private fun autoScroll(id: String) {
        autoJob = scope.launch {
            var last = 0L
            while (held == id) {
                val now = withFrameNanos { it }
                val dt = if (last == 0L) 1f / 60f else ((now - last) / 1e9f).coerceIn(0.001f, 0.05f)
                last = now
                velocity *= 0.93f
                val layout = list.layoutInfo
                val info = layout.visibleItemsInfo.firstOrNull { it.key == relatedRowKey(id) }
                if (info == null) continue
                val visualTop = info.offset + offsetY
                val visualBottom = visualTop + info.size
                val start = layout.viewportStartOffset.toFloat()
                val end = layout.viewportEndOffset.toFloat()
                val edge = 76f * density
                val bottom = ((visualBottom - (end - edge)) / edge).coerceIn(0f, 1f)
                val top = (((start + edge) - visualTop) / edge).coerceIn(0f, 1f)
                val distance = maxOf(bottom, top)
                if (distance <= 0f) continue
                val direction = if (bottom >= top) 1f else -1f
                val speed = 0.35f + 0.65f * (velocity / (1500f * density)).coerceIn(0f, 1f)
                val delta = direction * distance.pow(1.6f) * 1600f * density * speed * dt
                val canScroll = if (direction > 0f) list.canScrollForward else list.canScrollBackward
                if (!canScroll || kotlin.math.abs(delta) < 0.2f) continue
                val moved = list.scrollBy(delta)
                if (moved != 0f) {
                    offsetY += moved
                    settle(id, if (moved > 0f) 1 else -1)
                }
            }
        }
    }

    /** Moves [id] one row past its neighbour once its visual middle crosses the neighbour's. */
    private fun settle(id: String, direction: Int) {
        val at = working.indexOfFirst { it.id == id }
        if (at < 0) return
        val target = at + direction
        if (target !in working.indices) return
        val neighbor = working[target]
        val layout = list.layoutInfo
        val info = layout.visibleItemsInfo.firstOrNull { it.key == relatedRowKey(id) } ?: return
        val neighborInfo = layout.visibleItemsInfo.firstOrNull { it.key == relatedRowKey(neighbor.id) } ?: return
        val center = info.offset + offsetY + info.size / 2f
        val neighborCenter = neighborInfo.offset + neighborInfo.size / 2f
        val crossed = if (direction > 0) center > neighborCenter else center < neighborCenter
        if (!crossed) return
        val shift = neighborInfo.offset - info.offset
        working = working.toMutableList().apply { add(target, removeAt(at)) }
        offsetY -= shift
        onReorder(working)
        haptics.play(Haptic.Tick)
    }
}

@Composable
internal fun rememberRelatedReorder(
    app: AppState,
    list: LazyListState,
    videoId: String,
    related: List<Item>,
): RelatedReorder {
    val rows = remember(related) { reorderableItems(related) }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val density = LocalDensity.current.density
    val controller = remember(list, videoId) {
        RelatedReorder(scope, haptics, list, density) { order -> app.watch.setRelatedOrder(order) }
    }
    controller.density = density
    controller.onReorder = { order -> app.watch.setRelatedOrder(order) }
    controller.sync(rows)
    DisposableEffect(controller) { onDispose { controller.cancel() } }
    return controller
}

@Composable
internal fun RelatedReorderPill(done: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val shape = RoundedCornerShape(percent = 50)
    val ink = MaterialTheme.colorScheme.onSurface
    Row(
        modifier
            .heightIn(min = 40.dp)
            .glassSurface(shape)
            .background(veil(), shape)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) {
                haptics.play(Haptic.Tap)
                onClick()
            }
            .padding(horizontal = 15.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (done) OrielIcons.Check else OrielIcons.Reorder, null, tint = ink, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(if (done) "Done" else "Reorder", style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1)
    }
}
