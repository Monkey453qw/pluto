package app.pluto.ui.assistant

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Motion curves (60fps, zero bounce)
private val OpenPanelEasing = CubicBezierEasing(0.05f, 0.70f, 0.10f, 1.00f)
private val ClosePanelEasing = CubicBezierEasing(0.30f, 0.00f, 0.80f, 0.15f)
private val ContentFadeEasing = CubicBezierEasing(0.0f, 0.0f, 0.2f, 1.0f)

// Pluto Assistant palette tokens
private val SphereGradientTop = Color(0xFF8EA2FF)
private val SphereGradientBottom = Color(0xFF7C6CF6)
private val DarkRestCore = Color(0xFFF2F4F8).copy(alpha = 0.92f)
private val DarkRestMoon = Color(0xFFF2F4F8).copy(alpha = 0.80f)
private val DarkActiveMoon = Color(0xFFEAEFFF)
private val LightRestCore = Color(0xFF11131A).copy(alpha = 0.88f)
private val LightRestMoon = Color(0xFF11131A).copy(alpha = 0.74f)
private val LightActiveMoon = Color(0xFF4F46E5)

/**
 * Static 24x24 ImageVector for Glyphs.kt or standard Icon(...) slots.
 * Pure solid fills — zero thin strokes for crisp rendering at 24dp.
 */
val PlutoAssistantGlyph: ImageVector by lazy {
    ImageVector.Builder(
        name = "PlutoAssistantGravitationalTrio",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // Primary Pluto sphere: cx=9.5, cy=13.5, r=5.0
        path(fill = SolidColor(Color.White)) {
            moveTo(14.5f, 13.5f)
            arcTo(5.0f, 5.0f, 0f, true, true, 4.5f, 13.5f)
            arcTo(5.0f, 5.0f, 0f, true, true, 14.5f, 13.5f)
            close()
        }
        // Upper-right moon: cx=17.8, cy=7.2, r=2.5
        path(fill = SolidColor(Color.White)) {
            moveTo(20.3f, 7.2f)
            arcTo(2.5f, 2.5f, 0f, true, true, 15.3f, 7.2f)
            arcTo(2.5f, 2.5f, 0f, true, true, 20.3f, 7.2f)
            close()
        }
        // Lower-right moon: cx=17.2, cy=16.4, r=1.5
        path(fill = SolidColor(Color.White), fillAlpha = 0.78f) {
            moveTo(18.7f, 16.4f)
            arcTo(1.5f, 1.5f, 0f, true, true, 15.7f, 16.4f)
            arcTo(1.5f, 1.5f, 0f, true, true, 18.7f, 16.4f)
            close()
        }
    }.build()
}

/**
 * Animated Gravitational Trio icon on an exact 24x24 virtual grid.
 */
@Composable
fun PlutoAssistantIcon(
    isActive: Boolean,
    modifier: Modifier = Modifier,
    isThinking: Boolean = false,
    isDark: Boolean = true,
    reduceMotion: Boolean = false,
    size: Dp = 24.dp
) {
    val activeOrbitAngle by animateFloatAsState(
        targetValue = if (isActive && !reduceMotion) 18f else 0f,
        animationSpec = tween(durationMillis = 260, easing = OpenPanelEasing),
        label = "activeOrbitAngle"
    )

    val moonColor by animateColorAsState(
        targetValue = when {
            isActive && isDark -> DarkActiveMoon
            isActive && !isDark -> LightActiveMoon
            isDark -> DarkRestMoon
            else -> LightRestMoon
        },
        animationSpec = tween(durationMillis = 160),
        label = "moonColor"
    )

    val infinite = rememberInfiniteTransition(label = "plutoThinking")
    val thinkingAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "thinkingAngle"
    )
    val thinkingBreath by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "thinkingBreath"
    )
    val reducedMotionAlpha by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "reducedMotionAlpha"
    )

    val totalRotation = when {
        isThinking && !reduceMotion -> activeOrbitAngle + thinkingAngle
        else -> activeOrbitAngle
    }
    val coreScale = if (isThinking && !reduceMotion) thinkingBreath else 1f
    val coreAlpha = if (isThinking && reduceMotion) reducedMotionAlpha else 1f

    Canvas(modifier = modifier.size(size)) {
        val sx = this.size.width / 24f
        val sy = this.size.height / 24f
        val pivot = Offset(12f * sx, 12f * sy)

        // Primary Pluto sphere
        val coreCenter = Offset(9.5f * sx, 13.5f * sy)
        val coreRadius = 5.0f * sx
        scale(scale = coreScale, pivot = coreCenter) {
            if (isActive) {
                drawCircle(
                    brush = Brush.verticalGradient(
                        colors = listOf(SphereGradientTop, SphereGradientBottom),
                        startY = coreCenter.y - coreRadius,
                        endY = coreCenter.y + coreRadius
                    ),
                    radius = coreRadius,
                    center = coreCenter,
                    alpha = coreAlpha
                )
            } else {
                drawCircle(
                    color = if (isDark) DarkRestCore else LightRestCore,
                    radius = coreRadius,
                    center = coreCenter,
                    alpha = coreAlpha
                )
            }
        }

        // Two satellite moons orbiting calmly around the icon center
        rotate(degrees = totalRotation, pivot = pivot) {
            drawCircle(
                color = moonColor,
                radius = 2.5f * sx,
                center = Offset(17.8f * sx, 7.2f * sy)
            )
            drawCircle(
                color = moonColor.copy(alpha = moonColor.alpha * 0.78f),
                radius = 1.5f * sx,
                center = Offset(17.2f * sx, 16.4f * sy)
            )
        }
    }
}

/**
 * Liquid-glass dock button (44dp touch target, 40dp active inner well).
 */
@Composable
fun PlutoAssistantDockButton(
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isThinking: Boolean = false,
    isDark: Boolean = true,
    reduceMotion: Boolean = false
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) 0.90f else 1f,
        animationSpec = if (isPressed) {
            tween(durationMillis = 60, easing = LinearEasing)
        } else {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 700f)
        },
        label = "dockPressScale"
    )

    val wellFill by animateColorAsState(
        targetValue = when {
            !isActive -> Color.Transparent
            isDark -> Color(0xFF7C6CF6).copy(alpha = 0.20f)
            else -> Color(0xFF7C6CF6).copy(alpha = 0.13f)
        },
        animationSpec = tween(durationMillis = 140),
        label = "wellFill"
    )

    val wellStroke by animateColorAsState(
        targetValue = when {
            !isActive -> Color.Transparent
            isDark -> Color(0xFFA5B4FC).copy(alpha = 0.36f)
            else -> Color(0xFF7C6CF6).copy(alpha = 0.34f)
        },
        animationSpec = tween(durationMillis = 140),
        label = "wellStroke"
    )

    Box(
        modifier = modifier
            .size(44.dp)
            .semantics { contentDescription = "Pluto Assistant" }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .clip(CircleShape)
                .background(wellFill)
                .border(width = 0.75.dp, color = wellStroke, shape = CircleShape),
            contentAlignment = Alignment.Center
        ) {
            PlutoAssistantIcon(
                isActive = isActive,
                isThinking = isThinking,
                isDark = isDark,
                reduceMotion = reduceMotion,
                size = 24.dp
            )
        }
    }
}

private fun panelScaleSpec(open: Boolean, reduceMotion: Boolean): FiniteAnimationSpec<Float> = when {
    reduceMotion -> tween(durationMillis = 180, easing = LinearEasing)
    open -> tween(durationMillis = 340, delayMillis = 60, easing = OpenPanelEasing)
    else -> tween(durationMillis = 240, delayMillis = 40, easing = ClosePanelEasing)
}

private fun panelShellAlphaSpec(open: Boolean, reduceMotion: Boolean): FiniteAnimationSpec<Float> = when {
    reduceMotion -> tween(durationMillis = 180, easing = LinearEasing)
    open -> tween(durationMillis = 90, delayMillis = 60, easing = LinearEasing)
    else -> tween(durationMillis = 100, delayMillis = 180, easing = LinearEasing)
}

private fun panelContentAlphaSpec(open: Boolean, reduceMotion: Boolean): FiniteAnimationSpec<Float> = when {
    reduceMotion -> tween(durationMillis = 160, easing = LinearEasing)
    open -> tween(durationMillis = 180, delayMillis = 180, easing = ContentFadeEasing)
    else -> tween(durationMillis = 110, delayMillis = 0, easing = LinearEasing)
}

private fun panelContentOffsetSpec(open: Boolean, reduceMotion: Boolean): FiniteAnimationSpec<Dp> = when {
    reduceMotion -> tween(durationMillis = 1)
    open -> tween(durationMillis = 180, delayMillis = 180, easing = OpenPanelEasing)
    else -> tween(durationMillis = 110, delayMillis = 0, easing = ClosePanelEasing)
}

/**
 * 400ms open / 280ms close liquid-glass panel container anchored to the dock icon.
 * Apply Pluto's constant-radius liquid-glass modifier to [panelSurfaceModifier]
 * (never animate the blur radius per frame).
 */
@Composable
fun PlutoAssistantPanelHost(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    panelSurfaceModifier: Modifier = Modifier,
    anchorPivot: TransformOrigin = TransformOrigin(0.88f, 1.0f),
    cornerRadius: Dp = 28.dp,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit
) {
    val transition = updateTransition(targetState = expanded, label = "PlutoAssistantPanel")

    val shellScale by transition.animateFloat(
        transitionSpec = { panelScaleSpec(targetState, reduceMotion) },
        label = "shellScale"
    ) { isOpen ->
        when {
            isOpen -> 1f
            reduceMotion -> 0.96f
            else -> 0.18f
        }
    }

    val shellAlpha by transition.animateFloat(
        transitionSpec = { panelShellAlphaSpec(targetState, reduceMotion) },
        label = "shellAlpha"
    ) { isOpen -> if (isOpen) 1f else 0f }

    val contentAlpha by transition.animateFloat(
        transitionSpec = { panelContentAlphaSpec(targetState, reduceMotion) },
        label = "contentAlpha"
    ) { isOpen -> if (isOpen) 1f else 0f }

    val contentOffset by transition.animateDp(
        transitionSpec = { panelContentOffsetSpec(targetState, reduceMotion) },
        label = "contentOffset"
    ) { isOpen -> if (isOpen || reduceMotion) 0.dp else 10.dp }

    if (expanded || shellAlpha > 0.01f) {
        Box(
            modifier = modifier
                .graphicsLayer {
                    transformOrigin = anchorPivot
                    scaleX = shellScale
                    scaleY = shellScale
                    alpha = shellAlpha
                    shape = RoundedCornerShape(cornerRadius)
                    clip = true
                }
                .then(panelSurfaceModifier)
        ) {
            Box(
                modifier = Modifier.graphicsLayer {
                    alpha = contentAlpha
                    translationY = contentOffset.toPx()
                }
            ) {
                content()
            }
        }
    }
}
