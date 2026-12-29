@file:Suppress("MatchingDeclarationName")
package app.pluto.ui.player
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import android.media.AudioManager
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import app.pluto.core.extras.SponsorBlock
import app.pluto.data.PlayerButton
import app.pluto.ui.AppState
import app.pluto.ui.components.PlutoSpinner
import app.pluto.ui.components.Glyphs
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.glass.videoGlass
import app.pluto.ui.haptics.Haptic
import app.pluto.ui.haptics.rememberHaptics
import app.pluto.ui.theme.EaseOutCubic
import app.pluto.ui.theme.LocalReduceAnimation
import app.pluto.ui.theme.motion
import app.pluto.util.ReportKind
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
enum class ControlsMode { Expanded, Fullscreen }
/**
 * The glass controls over the video: tap to show or hide, double-tap either
 * side to seek, transport in the middle, the scrubber with chapters and
 * SponsorBlock segments along the bottom, captions above it.
 */
@Composable
fun VideoControls(
    app: AppState,
    mode: ControlsMode,
    onCollapse: () -> Unit,
    onFullscreen: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onChapters: () -> Unit = {},
    /** A sheet the controls opened (chapters, settings) is up: they stay while it is, and hide again after. */
    sheetOpen: Boolean = false,
    /** The fullscreen next-videos shelf is open, for the swipe that closes it. */
    shelfOpen: Boolean = false,
    /** A vertical swipe in fullscreen that is not brightness or volume: leave, or open the shelf. */
    onFullscreenSwipe: (FullscreenSwipeAction) -> Unit = {},
) {
    val connection = app.connection
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val playing by connection.playWhenReady.collectAsState()
    val buffering by connection.buffering.collectAsState()
    val ended by connection.ended.collectAsState()
    val duration by connection.duration.collectAsState()
    val hasNext by connection.hasNext.collectAsState()
    val hasPrevious by connection.hasPrevious.collectAsState()
    val isLive by connection.isLive.collectAsState()
    val error by connection.error.collectAsState()
    val segments by connection.segments.collectAsState()
    val skipped by connection.skipped.collectAsState()
    val captions by app.watch.captions.collectAsState()
    val watch by app.watch.state.collectAsState()
    val storyboard by app.watch.storyboard.collectAsState()
    val chapters = watch.page?.chapters.orEmpty()
    val settings by app.graph.settings.state.collectAsState()
    val holdNow = rememberUpdatedState(settings.holdSpeed)
    val sideSwipesNow = rememberUpdatedState(settings.sideSwipes)
    val modeNow = rememberUpdatedState(mode)
    val densityNow = rememberUpdatedState(LocalDensity.current.density)
    val shelfOpenNow = rememberUpdatedState(shelfOpen)
    val fullscreenSwipeNow = rememberUpdatedState(onFullscreenSwipe)
    val topButtons = if (mode == ControlsMode.Fullscreen) settings.playerButtonsFullscreen else settings.playerButtonsPortrait
    val bottomButtons = if (mode == ControlsMode.Fullscreen) settings.playerButtonsFullscreenBottom else settings.playerButtonsPortraitBottom
    val canPip = remember { supportsPip(app.activity) }
    val accessibility = remember { app.activity.getSystemService(android.view.accessibility.AccessibilityManager::class.java) }
    var visible by remember { mutableStateOf(true) }
    // Built the frame after the page lands, not in it, and faded in.
    var landed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { landed = true }
    var scrubbing by remember { mutableStateOf(false) }
    // Fullscreen only; leaving it any other way (a rotation) unlocks.
    var locked by remember(mode) { mutableStateOf(false) }
    LaunchedEffect(scrubbing) { if (scrubbing) app.watch.wantExtras() }
    var scrubValue by remember { mutableFloatStateOf(0f) }
    var hideJob by remember { mutableStateOf<Job?>(null) }
    var quickMenu by remember { mutableStateOf<PlayerButton?>(null) }
    // Hidden, only captions need the position, and with none showing nothing does: polled at a walk.
    val position = rememberPosition(connection, if (visible) 200 else if (captions.selected != null) 250 else 1_000)
    fun scheduleHide() {
        hideJob?.cancel()
        // TalkBack users find the controls by touch; ones that vanish under the finger can't be found.
        if (accessibility?.isTouchExplorationEnabled == true) return
        hideJob = scope.launch {
            delay(3_200)
            if (playing && !scrubbing) visible = false
        }
    }
    LaunchedEffect(playing) { if (playing) scheduleHide() else visible = true }
    // Opening the chapters cancels the hide; closing them starts it again.
    LaunchedEffect(sheetOpen) { if (sheetOpen) hideJob?.cancel() else if (playing && visible) scheduleHide() }
    LaunchedEffect(quickMenu) { if (quickMenu != null) hideJob?.cancel() else if (playing && visible) scheduleHide() }
    // Double-tap seeking: each tap on a side adds the step and restarts the label.
    val step = app.graph.settings.current.doubleTapSeekSec
    var seekSide by remember { mutableIntStateOf(0) }
    var seekAmount by remember { mutableIntStateOf(0) }
    var seekJob by remember { mutableStateOf<Job?>(null) }
    val seekPulse = remember { Animatable(0f) }
    // Read when a gesture runs, which outlives the composition that set it up.
    val reduceMotion by rememberUpdatedState(LocalReduceAnimation.current)
    var seekAt by remember { mutableStateOf(Offset.Zero) }
    // Press and hold plays at 2x until the finger lifts, as YouTube's player does.
    var boosting by remember { mutableStateOf(false) }
    var speedBefore by remember { mutableFloatStateOf(1f) }
    // Vertical liquid-glass slider for the fullscreen brightness / volume swipe.
    var gestureKind by remember { mutableIntStateOf(0) } // -1 brightness, 1 volume
    var gestureLevel by remember { mutableFloatStateOf(0.5f) }
    var gestureShown by remember { mutableStateOf(false) }
    var gestureHideJob by remember { mutableStateOf<Job?>(null) }
    // The fullscreen brightness swipe overrides only this window; put the original back when fullscreen ends.
    val brightness = remember { WindowBrightness() }
    DisposableEffect(mode) {
        if (mode == ControlsMode.Fullscreen) {
            app.graph.settings.current.lastBrightness?.let { brightness.set(app.activity.window, it.coerceIn(0.01f, 1f)) }
            onDispose { brightness.restore(app.activity.window) }
        } else onDispose {}
    }
    DisposableEffect(Unit) { onDispose { if (boosting) connection.setSpeed(speedBefore); gestureHideJob?.cancel() } }
    Box(
        modifier
            .fillMaxSize()
            .semantics {
                onClick(label = "Show controls") { visible = true; scheduleHide(); true }
                // The double-tap seeks, for TalkBack, where a double tap is the activation.
                if (!isLive) customActions = listOf(
                    CustomAccessibilityAction("Back $step seconds") { connection.seekBy(-step * 1000L); true },
                    CustomAccessibilityAction("Forward $step seconds") { connection.seekBy(step * 1000L); true },
                )
            }
            // Not keyed on anything that changes mid-video: a restart would cancel a hold at the hold speed.
            .pointerInput(step) {
                fun seek(side: Int, at: Offset) {
                    haptics.play(Haptic.Tick)
                    if (seekSide != side) seekAmount = 0
                    seekSide = side
                    seekAt = at
                    seekAmount += step
                    connection.seekBy(side * step * 1000L)
                    seekJob?.cancel()
                    seekJob = scope.launch {
                        seekPulse.snapTo(0f)
                        if (reduceMotion) { delay(650); seekPulse.snapTo(1f) }
                        else seekPulse.animateTo(1f, tween(650, easing = EaseOutCubic))
                        delay(250)
                        seekSide = 0
                        seekAmount = 0
                    }
                }
                fun sideOf(x: Float) = when {
                    x < size.width * 0.38f -> -1
                    x > size.width * 0.62f -> 1
                    else -> 0
                }
                fun toggleControls() {
                    visible = !visible
                    if (visible) scheduleHide()
                }
                // Hand-rolled rather than detectTapGestures, which holds every single tap back by
                // the double-tap timeout: here a tap in the middle toggles the controls at once,
                // and while a seek streak is running each further tap on a side seeks again at once,
                // as YouTube's player does. Only a first tap on a side waits to see if a second follows.
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var movedTo: Offset? = null
                    var up: PointerInputChange? = null
                    var other = false
                    // Waits for a lift, a move past slop, or the long-press timeout that starts a hold.
                    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || event.changes.any { it.id != down.id && it.pressed }) { other = true; break }
                            if (change.isConsumed) { other = true; break }
                            if (change.changedToUp()) { up = change; break }
                            if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) { movedTo = change.position; break }
                            if (awaitPointerEvent(PointerEventPass.Final).changes.any { it.isConsumed }) { other = true; break }
                        }
                    }
                    if (other) return@awaitEachGesture
                    if (up == null && movedTo == null) {
                        // Held: plays at the hold speed while the finger stays down. The speed goes
                        // back however the hold ends, even if the gesture itself is cancelled.
                        try {
                            if (playing && !isLive && !ended) {
                                speedBefore = connection.speed.value
                                boosting = true
                                visible = false
                                hideJob?.cancel()
                                haptics.play(Haptic.Tick)
                                connection.setSpeed(holdNow.value)
                            }
                            // The hold owns the finger until it lifts: moving it must not start the
                            // swipes into or out of fullscreen, or the sheet's drag, underneath.
                            do {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                        } finally {
                            if (boosting) {
                                boosting = false
                                connection.setSpeed(speedBefore)
                                haptics.play(Haptic.Tap)
                            }
                        }
                        return@awaitEachGesture
                    }
                    if (movedTo != null) {
                        // Slide on the picture: sideways seeks; in fullscreen a vertical swipe in
                        // the side areas sets brightness or volume. System edge zones stay free.
                        val start = down.position
                        val fullscreen = modeNow.value == ControlsMode.Fullscreen
                        val density = densityNow.value
                        val widthPx = size.width.toFloat()
                        val heightPx = size.height.toFloat()
                        if (fullscreen && inSystemSafeArea(start.x, start.y, widthPx, heightPx, density)) return@awaitEachGesture
                        val audio = app.activity.getSystemService(AudioManager::class.java)
                        val window = app.activity.window
                        val maxVolume = (audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
                        val volumeAt = audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
                        val brightnessAt = window.attributes.screenBrightness.takeIf { it >= 0f } ?: 0.5f
                        val durationAt = connection.duration.value
                        val base = connection.position()
                        var target = base
                        var swipe: PlayerSwipe? = null
                        var activation = movedTo!!
                        var pointer = movedTo!!
                        var lastAppliedVolume = volumeAt
                        var lastAppliedBrightness: Float? = null
                        var released = false
                        // A fullscreen vertical swipe with no slider to move: exit fullscreen, or the shelf.
                        var fsSwipe = false
                        var fsDy = 0f
                        val fsTracker = VelocityTracker()
                        try {
                            while (true) {
                                if (swipe == null) {
                                    val kind = detectPlayerSwipe(
                                        dx = pointer.x - start.x, dy = pointer.y - start.y,
                                        startX = start.x, startY = start.y, width = widthPx, height = heightPx,
                                        density = density, fullscreen = fullscreen, sideSwipes = sideSwipesNow.value,
                                        canSeek = !isLive && durationAt > 0,
                                    )
                                    if (kind != null) {
                                        swipe = kind
                                        activation = pointer
                                        if (kind == PlayerSwipe.SEEK) { visible = true; hideJob?.cancel(); scrubbing = true }
                                    } else if (fullscreen && !fsSwipe) {
                                        val fdx = pointer.x - start.x
                                        val fdy = pointer.y - start.y
                                        if (abs(fdy) > ACTIVATION_DP * density && abs(fdy) > abs(fdx) * AXIS_DOMINANCE) fsSwipe = true
                                    }
                                }
                                val active = swipe
                                if (active != null) {
                                    val dx = pointer.x - activation.x
                                    val dy = pointer.y - activation.y
                                    when (active) {
                                        PlayerSwipe.SEEK -> {
                                            target = (base + seekDeltaMs(dx, density)).coerceIn(0L, durationAt)
                                            scrubValue = target.toFloat() / durationAt
                                        }
                                        PlayerSwipe.BRIGHTNESS -> {
                                            val value = brightnessAfter(brightnessAt, dy, density)
                                            brightness.set(window, value)
                                            lastAppliedBrightness = value
                                            gestureKind = -1
                                            gestureLevel = value
                                            gestureShown = true
                                            gestureHideJob?.cancel()
                                        }
                                        PlayerSwipe.VOLUME -> {
                                            val value = volumeAfter(volumeAt, dy, density, maxVolume)
                                            if (value != lastAppliedVolume) {
                                                audio?.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0)
                                                lastAppliedVolume = value
                                            }
                                            gestureKind = 1
                                            gestureLevel = volumeFraction(value, maxVolume)
                                            gestureShown = true
                                            gestureHideJob?.cancel()
                                        }
                                    }
                                }
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                val at = change.position
                                if (fsSwipe) {
                                    fsDy = at.y - start.y
                                    fsTracker.addPosition(change.uptimeMillis, Offset(at.x, at.y))
                                }
                                if (swipe != null || fsSwipe) change.consume()
                                if (!change.pressed) { released = true; break }
                                pointer = at
                            }
                        } finally {
                            if (fsSwipe && released) {
                                val action = fullscreenSwipeAction(
                                    fsDy, fsTracker.calculateVelocity().y, start.x, widthPx,
                                    sideSwipes = false, shelfOpen = shelfOpenNow.value, distanceThreshold = 72f * density,
                                )
                                if (action != FullscreenSwipeAction.NONE) fullscreenSwipeNow.value(action)
                            }
                            if (swipe == PlayerSwipe.SEEK) {
                                scrubbing = false
                                if (released && durationAt > 0) connection.seekTo(target)
                                if (released) haptics.play(Haptic.Select)
                                scheduleHide()
                            }
                            if (swipe == PlayerSwipe.BRIGHTNESS || swipe == PlayerSwipe.VOLUME) {
                                lastAppliedBrightness?.let { v ->
                                    app.graph.settings.update { if (it.lastBrightness == v) it else it.copy(lastBrightness = v) }
                                }
                                gestureHideJob?.cancel()
                                gestureHideJob = scope.launch { delay(700); gestureShown = false }
                            }
                        }
                        return@awaitEachGesture
                    }
                    up!!.consume()
                    val side = sideOf(down.position.x)
                    when {
                        side != 0 && seekSide != 0 -> seek(side, down.position)
                        side == 0 -> toggleControls()
                        else -> {
                            val second = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) { awaitFirstDown() }
                            if (second == null) toggleControls()
                            else {
                                // A second touch that turns into a drag (down to the window, out
                                // of fullscreen) is that drag's, not a seek.
                                val secondUp = awaitTapUp(second)
                                if (secondUp != null) {
                                    secondUp.consume()
                                    seek(sideOf(second.position.x).takeIf { it != 0 } ?: side, second.position)
                                }
                            }
                        }
                    }
                }
            },
    ) {
        // Captions sit above the scrubber when the controls show, near the bottom when they don't.
        val cueBottom = if (visible) (if (mode == ControlsMode.Fullscreen) 92.dp else 54.dp) else 14.dp
        CaptionsOverlay(
            captions, position,
            Modifier.align(Alignment.BottomCenter).padding(bottom = cueBottom, start = 24.dp, end = 24.dp),
            mode == ControlsMode.Fullscreen, settings.captionSize, settings.captionLook, settings.captionColor,
        )
        var lastSide by remember { mutableIntStateOf(1) }
        if (seekSide != 0) lastSide = seekSide
        AnimatedVisibility(
            seekSide != 0,
            enter = enterMotion(fadeIn(tween(120))),
            exit = exitMotion(fadeOut(tween(220))),
            modifier = Modifier.align(if (lastSide < 0) Alignment.CenterStart else Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.38f),
        ) {
            SeekIndicator(lastSide, seekAmount, { seekPulse.value }, { seekAt }, Modifier.fillMaxSize())
        }
        // One renderer for both configurable rows: the top row and the bottom row.
        val renderButton: @Composable (PlayerButton) -> Unit = { b ->
            val looping by connection.repeat.collectAsState()
            val audioOnly by connection.audioOnly.collectAsState()
            val speedNow by connection.speed.collectAsState()
            val chosenHeight by connection.heightOverride.collectAsState()
            when (b) {
                PlayerButton.SPEED -> Box(
                    Modifier.heightIn(min = 44.dp).widthIn(min = 44.dp).pressClickable(role = Role.Button) { quickMenu = PlayerButton.SPEED },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        speedNumber(speedNow), color = Color.White, maxLines = 1,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                        modifier = Modifier.videoGlass(RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
                PlayerButton.QUALITY -> Box(
                    Modifier.heightIn(min = 44.dp).widthIn(min = 44.dp).pressClickable(role = Role.Button) { quickMenu = PlayerButton.QUALITY },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        Modifier.videoGlass(RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(OrielIcons.Quality, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text(
                            qualityButtonText(qualityButtonLabel(chosenHeight, audioOnly, isLive, rememberPlayingHeight(connection, chosenHeight))), color = Color.White, maxLines = 1,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
                PlayerButton.CAPTIONS -> if (captions.tracks.isNotEmpty()) {
                    OverlayButton(if (captions.selected != null) OrielIcons.Captions else OrielIcons.CaptionsOff, "Captions", onClick = { app.watch.toggleCaptions(); scheduleHide() })
                }
                PlayerButton.LOOP -> OverlayButton(
                    Glyphs.LoopOne, if (looping == Player.REPEAT_MODE_ONE) "Stop looping" else "Loop this video",
                    glass = looping == Player.REPEAT_MODE_ONE,
                    onClick = { haptics.play(Haptic.Select); connection.toggleLoop(); scheduleHide() },
                )
                PlayerButton.PIP -> if (canPip) OverlayButton(OrielIcons.Pip, "Picture in picture", onClick = { enterPip(app.activity, connection.videoSize.value) })
                PlayerButton.AUDIO_ONLY -> OverlayButton(
                    OrielIcons.AudioOnly, if (audioOnly) "Turn audio only off" else "Audio only",
                    glass = audioOnly,
                    onClick = { haptics.play(Haptic.Select); connection.setAudioOnly(!audioOnly); scheduleHide() },
                )
                PlayerButton.LOCK -> if (mode == ControlsMode.Fullscreen) {
                    OverlayButton(Glyphs.LineLock, "Lock the screen", onClick = { haptics.play(Haptic.Select); locked = true; visible = false })
                }
                PlayerButton.CHAPTERS -> OverlayButton(OrielIcons.Chapters, "Chapters and Ask", onClick = onChapters)
                PlayerButton.COPY_LINK -> if (settings.shareWithTimestamp) {
                    OverlayButton(OrielIcons.Link, "Copy link at current time", onClick = {
                        haptics.play(Haptic.Tap)
                        connection.current.value?.id?.let { id -> app.copyLinkWithTimestamp(id, connection.position()) }
                        scheduleHide()
                    })
                }
                PlayerButton.SETTINGS -> OverlayButton(OrielIcons.Settings, "Settings", onClick = onSettings)
            }
        }
        AnimatedVisibility(landed && (visible || error != null || ended), enter = enterMotion(fadeIn(spring(stiffness = 700f))), exit = exitMotion(fadeOut(spring(stiffness = 500f))), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(CONTROLS_SHADE)) {
                val insets = if (mode == ControlsMode.Fullscreen) Modifier.windowInsetsPadding(WindowInsets.safeDrawing) else Modifier
                Box(Modifier.fillMaxSize().then(insets)) {
                    // 8dp, not 10: the buttons' 44dp targets reach 2dp past their 40dp discs.
                    Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OverlayButton(OrielIcons.Collapse, if (mode == ControlsMode.Fullscreen) "Exit full screen" else "Minimise", onClick = { if (mode == ControlsMode.Fullscreen) onFullscreen() else onCollapse() })
                        if (mode == ControlsMode.Fullscreen) {
                            Spacer(Modifier.width(8.dp))
                            Text(watch.video?.title ?: "", style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        } else Spacer(Modifier.weight(1f))
                        Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            topButtons.forEach { b -> renderButton(b) }
                        }
                    }
                    // Centre transport, out of the way of the preview while scrubbing. Its fade is read in
                    // the layer, not here, so it doesn't recompose the overlay each frame; only whether
                    // it's there to touch is composition's. Gone under an error, which takes the centre.
                    val transport = animateFloatAsState(if (scrubbing) 0f else 1f, motion(spring(stiffness = 600f)), label = "transport")
                    val transportShown by remember { derivedStateOf { transport.value > 0.01f } }
                    val canGoBack by remember { derivedStateOf { position.longValue > 4000 } }
                    if (error == null) Row(
                        Modifier
                            .align(Alignment.Center)
                            .graphicsLayer { val t = transport.value; alpha = t; scaleX = 0.92f + 0.08f * t; scaleY = scaleX }
                            .then(if (transportShown) Modifier else Modifier.clearAndSetSemantics { }.pointerInput(Unit) {
                                awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } }
                            }),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (mode == ControlsMode.Fullscreen) 32.dp else 10.dp),
                    ) {
                        OverlayButton(OrielIcons.Previous, "Previous", size = 46.dp, iconSize = 28.dp, enabled = hasPrevious || canGoBack, onClick = {
                            haptics.play(Haptic.SkipPrevious); connection.previous(); scheduleHide()
                        })
                        if (!isLive && settings.showSkipButton) StepButton(-1, step) { connection.seekBy(-step * 1000L); scheduleHide() }
                        // Spinner, play, pause and replay cross-scale into each other rather than swapping.
                        val centre = when { buffering && error == null -> 0; ended -> 3; playing -> 2; else -> 1 }
                        val reduce = LocalReduceAnimation.current
                        AnimatedContent(
                            centre,
                            transitionSpec = {
                                if (reduce) EnterTransition.None togetherWith ExitTransition.None
                                else (fadeIn(tween(140)) + scaleIn(spring(dampingRatio = 0.7f, stiffness = 700f), initialScale = 0.6f))
                                    .togetherWith(fadeOut(tween(100)) + scaleOut(tween(120), targetScale = 0.6f))
                                    .using(SizeTransform(clip = false))
                            },
                            contentAlignment = Alignment.Center,
                            label = "centre",
                        ) { c ->
                            Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                                // Loading still answers a tap: it pauses (or plays) as the button it covers would.
                                if (c == 0) Box(
                                    Modifier
                                        .size(64.dp)
                                        .clearAndSetSemantics {
                                            contentDescription = if (playing) "Loading. Pause" else "Loading. Play"
                                            role = Role.Button
                                            onClick { connection.togglePlay(); scheduleHide(); true }
                                        }
                                        .pressClickable(haptic = if (playing) Haptic.Pause else Haptic.Resume) { connection.togglePlay(); scheduleHide() },
                                    contentAlignment = Alignment.Center,
                                ) { PlutoSpinner(size = 40.dp, color = Color.White) }
                                else OverlayButton(
                                    when (c) { 3 -> OrielIcons.Replay; 2 -> OrielIcons.Pause; else -> OrielIcons.Play },
                                    when (c) { 3 -> "Replay"; 2 -> "Pause"; else -> "Play" }, size = 64.dp, iconSize = 38.dp, glass = true,
                                    onClick = {
                                        haptics.play(if (playing) Haptic.Pause else Haptic.Resume)
                                        connection.togglePlay()
                                        scheduleHide()
                                    },
                                )
                            }
                        }
                        if (!isLive && settings.showSkipButton) StepButton(1, step) { connection.seekBy(step * 1000L); scheduleHide() }
                        OverlayButton(OrielIcons.Next, "Next", size = 46.dp, iconSize = 28.dp, enabled = hasNext, onClick = {
                            haptics.play(Haptic.SkipNext); connection.next(); scheduleHide()
                        })
                    }
                    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = if (mode == ControlsMode.Fullscreen) 10.dp else 0.dp)) {
                        if (scrubbing && !isLive) {
                            // The preview rides above the thumb, kept inside the frame at the ends. The
                            // scrub is read inside it and in layout, so a drag recomposes the preview alone.
                            val scrubMs = { (scrubValue * duration.coerceAtLeast(0)).toLong() }
                            val previewWidth = if (mode == ControlsMode.Fullscreen) 208.dp else 148.dp
                            ScrubPreview(
                                storyboard, scrubMs, { chapterAt(chapters, scrubMs())?.title }, previewWidth,
                                Modifier
                                    .fillMaxWidth()
                                    .layout { m, c ->
                                        val p = m.measure(c.copy(minWidth = 0))
                                        val x = (scrubValue * c.maxWidth - p.width / 2f).coerceIn(0f, (c.maxWidth - p.width).coerceAtLeast(0).toFloat())
                                        layout(c.maxWidth, p.height) { p.place(x.toInt(), 0) }
                                    }
                                    .padding(bottom = 8.dp),
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isLive) {
                                    LiveBadge(onClick = { connection.seekToLiveEdge() })
                                } else {
                                    TimeAndChapter(position, { if (scrubbing) (scrubValue * duration.coerceAtLeast(0)).toLong() else null }, duration, chapters) {
                                        haptics.play(Haptic.Tap); hideJob?.cancel(); onChapters()
                                    }
                                }
                            }
                            Row(
                                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
                            ) {
                                bottomButtons.forEach { b -> renderButton(b) }
                            }
                            OverlayButton(
                                if (mode == ControlsMode.Fullscreen) OrielIcons.FullscreenExit else OrielIcons.Fullscreen,
                                if (mode == ControlsMode.Fullscreen) "Exit full screen" else "Full screen",
                                size = 36.dp, iconSize = 24.dp, onClick = onFullscreen,
                            )
                        }
                        if (!isLive) {
                            Scrubber(
                                connection, position, duration, buffering, chapters, segments,
                                large = mode == ControlsMode.Fullscreen,
                                value = { if (scrubbing) scrubValue else null },
                                onValueChange = { scrubValue = it },
                                onDragStateChange = { dragging ->
                                    scrubbing = dragging
                                    if (dragging) hideJob?.cancel() else scheduleHide()
                                },
                                onValueChangeFinished = {
                                    if (duration > 0) connection.seekTo((scrubValue * duration).toLong())
                                    haptics.play(Haptic.Select)
                                },
                            )
                        } else Spacer(Modifier.height(12.dp))
                    }
                    if (error != null) ErrorOverlay(
                        error!!, Modifier.align(Alignment.Center),
                        onRetry = { haptics.play(Haptic.Tap); connection.retry() },
                        onReport = { haptics.play(Haptic.Tap); app.reportProblem(ReportKind.PLAYBACK, watch.video?.id ?: connection.current.value?.id) },
                    )
                }
            }
        }
        AnimatedVisibility(boosting, enter = enterMotion(fadeIn(tween(120)) + scaleIn(initialScale = 0.9f)), exit = exitMotion(fadeOut(tween(160))), modifier = Modifier.align(Alignment.TopCenter).padding(top = if (mode == ControlsMode.Fullscreen) 24.dp else 14.dp)) {
            Row(Modifier.videoGlass(RoundedCornerShape(50), 0.6f).padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(speedNumber(settings.holdSpeed), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.W700), color = Color.White)
                Spacer(Modifier.width(6.dp))
                Icon(OrielIcons.FastForward, null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
        AnimatedVisibility(
            gestureShown,
            enter = enterMotion(fadeIn(tween(120)) + scaleIn(initialScale = 0.94f)),
            exit = exitMotion(fadeOut(tween(260))),
            modifier = Modifier.align(if (gestureKind < 0) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 18.dp),
        ) {
            // Vertical liquid-glass slider: brightens or fills from the bottom with the swipe.
            Column(
                Modifier.videoGlass(RoundedCornerShape(50), 0.55f).padding(horizontal = 11.dp, vertical = 13.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    if (gestureKind < 0) OrielIcons.Brightness else OrielIcons.Volume,
                    if (gestureKind < 0) "Brightness" else "Volume",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
                Box(
                    Modifier.width(10.dp).height(168.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.18f)),
                ) {
                    val level = gestureLevel.coerceIn(0f, 1f)
                    Box(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(level.coerceAtLeast(0.02f)).clip(RoundedCornerShape(50))
                            .background(Brush.verticalGradient(listOf(Color.White, Color.White.copy(alpha = 0.72f)))),
                    )
                }
                Text(
                    "${(gestureLevel.coerceIn(0f, 1f) * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.W700, fontFeatureSettings = "tnum"),
                    color = Color.White,
                )
            }
        }
        // "Skipped sponsor · Undo", over everything, as SponsorBlock's own extension shows it.
        AnimatedVisibility(skipped != null, enter = enterMotion(fadeIn() + scaleIn(initialScale = 0.9f)), exit = exitMotion(fadeOut() + scaleOut(targetScale = 0.9f)), modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = if (visible) 57.dp else 9.dp)) {
            skipped?.let { s ->
                // A 44dp-tall target around the chip; the press shows on the chip itself.
                val interaction = remember { MutableInteractionSource() }
                Row(
                    Modifier
                        .heightIn(min = 44.dp)
                        .clickable(interaction, indication = null, onClickLabel = "Undo") { connection.undoSkip() }
                        .wrapContentHeight()
                        .videoGlass(RoundedCornerShape(50), 0.6f)
                        .indication(interaction, LocalIndication.current)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(segmentColor(s.category)))
                    Spacer(Modifier.width(8.dp))
                    Text("Skipped ${SponsorBlock.label(s.category).lowercase()}", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    Spacer(Modifier.width(10.dp))
                    Text("Undo", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.W700), color = Color.White)
                }
            }
        }
        if (locked) LockLayer { locked = false; visible = true; scheduleHide() }
        HiddenBufferingSpinner(buffering && error == null && !visible, Modifier.align(Alignment.Center))
        quickMenu?.let { PlayerQuickMenu(app, it, alignEnd = mode == ControlsMode.Fullscreen) { quickMenu = null } }
    }
}
