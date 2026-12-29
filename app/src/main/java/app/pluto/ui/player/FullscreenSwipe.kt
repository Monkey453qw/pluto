package app.pluto.ui.player

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlin.math.abs

/**
 * One finger's vertical drag on the fullscreen picture that is not brightness, volume or seeking.
 * It follows the finger and decides on release whether to leave fullscreen or open the next shelf.
 */
internal class FullscreenSwipe(start: Offset, private val density: Float) {
    private val from = start
    private val tracker = VelocityTracker()
    private var dy = 0f
    var active = false
        private set

    /** Called while no slider or seek has started: begins tracking an up or down drag. */
    fun detect(dx: Float, d: Float): Boolean {
        if (!active && abs(d) > ACTIVATION_DP * density && abs(d) > abs(dx) * AXIS_DOMINANCE) active = true
        return active
    }

    fun add(time: Long, at: Offset) {
        dy = at.y - from.y
        tracker.addPosition(time, at)
    }

    /** The action for the lift, or null when it is short of any. */
    fun release(shelfOpen: Boolean): FullscreenSwipeAction? = fullscreenSwipeAction(
        dy, tracker.calculateVelocity().y, from.x, 0f,
        sideSwipes = false, shelfOpen = shelfOpen, distanceThreshold = 72f * density,
    ).takeIf { it != FullscreenSwipeAction.NONE }
}

/** What the fullscreen controls need to leave fullscreen or open the next shelf on a swipe. */
internal class FullscreenSwipeHost(val shelfOpen: Boolean, val onAction: (FullscreenSwipeAction) -> Unit)

internal val LocalFullscreenSwipe = compositionLocalOf<FullscreenSwipeHost?> { null }
