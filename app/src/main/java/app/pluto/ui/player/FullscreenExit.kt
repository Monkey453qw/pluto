package app.pluto.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.pluto.ui.haptics.Haptic
import app.pluto.ui.haptics.Haptics
import app.pluto.ui.theme.EaseOutCubic
import app.pluto.ui.theme.PlayerSpring
import app.pluto.ui.theme.Sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val EXIT_TRAVEL_FRACTION = 0.45f
private const val RUBBER_BAND_START = 0.85f
private const val RUBBER_BAND_SLOPE = 0.25f
private const val MAX_SHRINK = 0.16f
private const val MAX_ALPHA_DROP = 0.14f
private const val MAX_SHIFT_FRACTION = 0.18f
private const val AMBIENT_CLEAR_PROGRESS = 0.55f
private const val AMBIENT_FADE_MS = 160
private const val MAX_THROW_VELOCITY = 8f

private val ReturnSpring = spring<Float>(dampingRatio = 0.82f, stiffness = 360f, visibilityThreshold = 0.0005f)

internal fun fullscreenExitProgress(dy: Float, heightPx: Float): Float {
    if (dy <= 0f || heightPx <= 0f) return 0f
    val raw = dy / (heightPx * EXIT_TRAVEL_FRACTION)
    val eased = if (raw <= RUBBER_BAND_START) raw else RUBBER_BAND_START + (raw - RUBBER_BAND_START) * RUBBER_BAND_SLOPE
    return eased.coerceIn(0f, 1f)
}

/**
 * Tracks a live downward swipe-out of fullscreen and coordinates the release spring so the
 * picture blends smoothly into the portrait watch layout without a snap or flash.
 */
internal class FullscreenExit(
    private val scope: CoroutineScope,
    private val haptics: Haptics,
    private val reduceMotion: () -> Boolean,
    private val liquid: () -> Boolean,
) {
    val progress = Animatable(0f)
    private val ambientFade = Animatable(1f)
    private var settleJob: Job? = null
    private var armed = false

    var exiting by mutableStateOf(false)
        private set

    fun scale(): Float = 1f - progress.value.coerceIn(0f, 1f) * MAX_SHRINK

    fun corner(maxCornerPx: Float): Float = progress.value.coerceIn(0f, 1f) * maxCornerPx

    fun alpha(): Float = 1f - progress.value.coerceIn(0f, 1f) * MAX_ALPHA_DROP

    fun translationY(heightPx: Float): Float = progress.value.coerceIn(0f, 1f) * heightPx * MAX_SHIFT_FRACTION

    fun ambientAlpha(): Float =
        if (exiting) ambientFade.value else 1f - (progress.value.coerceIn(0f, 1f) / AMBIENT_CLEAR_PROGRESS).coerceIn(0f, 1f)

    fun host(
        shelfOpen: Boolean,
        heightPx: Float,
        thresholdPx: Float,
        onShelfAction: (FullscreenSwipeAction) -> Unit,
        onExit: (throwVelocity: Float) -> Unit,
    ): FullscreenSwipeHost = FullscreenSwipeHost(
        shelfOpen = shelfOpen,
        onDrag = { dy -> onDrag(dy, heightPx, thresholdPx, shelfOpen) },
        onFinish = { action, velocityY -> finish(action, velocityY, heightPx, onShelfAction, onExit) },
    )

    fun onDrag(dy: Float, heightPx: Float, thresholdPx: Float, shelfOpen: Boolean) {
        settleJob?.cancel()
        if (exiting) exiting = false
        if (shelfOpen || dy <= 0f) {
            armed = false
            if (progress.value != 0f) scope.launch(start = CoroutineStart.UNDISPATCHED) { progress.snapTo(0f) }
            return
        }
        val next = fullscreenExitProgress(dy, heightPx)
        scope.launch(start = CoroutineStart.UNDISPATCHED) { progress.snapTo(next) }
        val past = dy > thresholdPx
        if (past && !armed) haptics.play(Haptic.Tick)
        armed = past
    }

    fun finish(
        action: FullscreenSwipeAction,
        velocityY: Float,
        heightPx: Float,
        onShelfAction: (FullscreenSwipeAction) -> Unit,
        onExit: (throwVelocity: Float) -> Unit,
    ) {
        val wasArmed = armed
        armed = false
        onShelfAction(action)
        if (action == FullscreenSwipeAction.EXIT_FULLSCREEN) {
            if (!wasArmed) haptics.play(Haptic.Tap)
            commitExit(velocityY, heightPx, onExit)
            return
        }
        if (action != FullscreenSwipeAction.NONE) {
            haptics.play(if (action == FullscreenSwipeAction.OPEN_NEXT) Haptic.Expand else Haptic.Tap)
        }
        settleBack(if (action == FullscreenSwipeAction.NONE) velocityY else 0f, heightPx)
    }

    fun reset() {
        settleJob?.cancel()
        armed = false
        exiting = false
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            progress.snapTo(0f)
            ambientFade.snapTo(1f)
        }
    }

    private fun commitExit(velocityY: Float, heightPx: Float, onExit: (Float) -> Unit) {
        settleJob?.cancel()
        if (reduceMotion()) {
            exiting = false
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                progress.snapTo(0f)
                ambientFade.snapTo(1f)
            }
            onExit(0f)
            return
        }
        val startAmbient = ambientAlpha()
        val travel = (heightPx * EXIT_TRAVEL_FRACTION).coerceAtLeast(1f)
        val throwV = -(velocityY / travel).coerceIn(0f, MAX_THROW_VELOCITY)
        exiting = true
        onExit(throwV)
        settleJob = scope.launch {
            try {
                launch {
                    ambientFade.snapTo(startAmbient)
                    ambientFade.animateTo(0f, tween(AMBIENT_FADE_MS, easing = EaseOutCubic))
                }
                progress.animateTo(0f, PlayerSpring)
            } finally {
                exiting = false
                ambientFade.snapTo(1f)
            }
        }
    }

    private fun settleBack(velocityY: Float, heightPx: Float) {
        settleJob?.cancel()
        if (progress.value == 0f && velocityY == 0f) return
        if (reduceMotion()) {
            scope.launch(start = CoroutineStart.UNDISPATCHED) { progress.snapTo(0f) }
            return
        }
        val travel = (heightPx * EXIT_TRAVEL_FRACTION).coerceAtLeast(1f)
        val v = (velocityY / travel).coerceIn(-MAX_THROW_VELOCITY, MAX_THROW_VELOCITY)
        settleJob = scope.launch {
            progress.animateTo(0f, if (liquid()) Sp.Bouncy.unit else ReturnSpring, initialVelocity = v)
        }
    }
}

@Composable
internal fun rememberFullscreenExit(
    fullscreen: Boolean,
    scope: CoroutineScope,
    haptics: Haptics,
    reduceMotion: () -> Boolean,
    liquid: () -> Boolean,
): FullscreenExit {
    val exit = remember(scope, haptics) { FullscreenExit(scope, haptics, reduceMotion, liquid) }
    LaunchedEffect(fullscreen) { if (fullscreen) exit.reset() }
    return exit
}
