package app.pluto.ui.player

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** The kind of swipe the player's picture gesture starts. */
internal enum class PlayerSwipe { SEEK, BRIGHTNESS, VOLUME }

/**
 * Screen-edge zones kept free for Android's own gestures in fullscreen: the top for the status
 * bar, the bottom for the navigation bar, and a narrow strip at the sides for back.
 */
internal const val SYSTEM_TOP_ZONE = 0.15f
internal const val SYSTEM_BOTTOM_ZONE = 0.15f
internal const val SYSTEM_EDGE_DP = 24f

/** The outer share of the width on each side that controls brightness and volume. */
internal const val SIDE_SWIPE_ZONE = 0.30f

/** Gesture tuning: deliberate activation, dominant axis, and full-range vertical travel. */
internal const val ACTIVATION_DP = 16f
internal const val AXIS_DOMINANCE = 1.5f
internal const val VERTICAL_RANGE_DP = 240f
internal const val SEEK_SECONDS_PER_DP = 0.20f

/** True where a fullscreen video swipe must leave the touch to the system. */
internal fun inSystemSafeArea(
    x: Float,
    y: Float,
    width: Float,
    height: Float,
    density: Float,
): Boolean {
    if (width <= 0f || height <= 0f || density <= 0f) return false
    val edge = SYSTEM_EDGE_DP * density
    return y < height * SYSTEM_TOP_ZONE ||
        y > height * (1f - SYSTEM_BOTTOM_ZONE) ||
        x < edge ||
        x > width - edge
}

/** Which side's slider a touch position may start, or null when it is outside the side zones. */
internal fun sideSwipeAt(
    x: Float,
    y: Float,
    width: Float,
    height: Float,
    density: Float,
): PlayerSwipe? {
    if (inSystemSafeArea(x, y, width, height, density)) return null
    return when {
        x <= width * SIDE_SWIPE_ZONE -> PlayerSwipe.BRIGHTNESS
        x >= width * (1f - SIDE_SWIPE_ZONE) -> PlayerSwipe.VOLUME
        else -> null
    }
}

/**
 * Decide which gesture a moved touch is, only after it passes the activation distance and
 * clearly leads on one axis. Null means keep waiting; it also covers touches that belong to the
 * system edge zones, the middle of the picture, a live stream, or side swipes that are off.
 */
@Suppress("LongParameterList")
internal fun detectPlayerSwipe(
    dx: Float,
    dy: Float,
    startX: Float,
    startY: Float,
    width: Float,
    height: Float,
    density: Float,
    fullscreen: Boolean,
    sideSwipes: Boolean,
    canSeek: Boolean,
): PlayerSwipe? {
    val ax = abs(dx)
    val ay = abs(dy)
    if (maxOf(ax, ay) < ACTIVATION_DP * density) return null
    if (fullscreen && inSystemSafeArea(startX, startY, width, height, density)) return null
    val horizontal = ax >= ay * AXIS_DOMINANCE
    val vertical = ay >= ax * AXIS_DOMINANCE
    return when {
        horizontal && canSeek -> PlayerSwipe.SEEK
        vertical && fullscreen && sideSwipes -> sideSwipeAt(startX, startY, width, height, density)
        else -> null
    }
}

/** How far a horizontal move seeks, independent of screen size and video length. */
internal fun seekDeltaMs(dxPx: Float, density: Float): Long =
    (dxPx / density * SEEK_SECONDS_PER_DP * 1000f).roundToLong()

/** Linear brightness change over 240dp of travel, so the same swipe feels alike on every device. */
internal fun brightnessAfter(initial: Float, dyPx: Float, density: Float): Float =
    (initial - dyPx / (VERTICAL_RANGE_DP * density)).coerceIn(0.01f, 1f)

/** Linear volume change over 240dp, rounded to the device's own integer steps. */
internal fun volumeAfter(initial: Int, dyPx: Float, density: Float, maxVolume: Int): Int {
    if (maxVolume <= 0) return 0
    val raw = initial - dyPx / (VERTICAL_RANGE_DP * density) * maxVolume
    return raw.roundToInt().coerceIn(0, maxVolume)
}

internal fun volumeFraction(value: Int, maxVolume: Int): Float =
    value.toFloat() / maxVolume.coerceAtLeast(1)
