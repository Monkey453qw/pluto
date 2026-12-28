package app.pluto.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pluto.ui.theme.LocalReduceAnimation
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Feather-light Pluto orbital spinner: a whisper-thin track, a tapered luminous
 * comet arc with a glowing leading satellite dot, and a subtle breathing core.
 * Scales cleanly from 16.dp inline pills up to 48.dp player overlays without
 * looking bulky.
 *
 * Usage:
 * - Feed footer / pull-to-refresh: `PlutoSpinner(size = 22.dp)`
 * - Inline action pill: `PlutoSpinner(size = 16.dp, strokeWidth = 1.5.dp)`
 * - Video player buffering: `PlutoSpinner(size = 32.dp, color = Color.White)`
 */
@Composable
fun PlutoSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    strokeWidth: Dp = 1.8.dp,
    color: Color = MaterialTheme.colorScheme.onSurface,
    showCore: Boolean = size >= 20.dp,
) {
    val reduceMotion = LocalReduceAnimation.current
    val transition = rememberInfiniteTransition(label = "plutoSpinner")

    val cycle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbitCycle",
    )

    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "corePulse",
    )

    Canvas(modifier = modifier.size(size)) {
        val strokePx = strokeWidth.toPx()
        val headRadius = (strokePx * 0.9f).coerceAtLeast(1.6.dp.toPx())
        val radius = (this.size.minDimension / 2f) - headRadius - 1.dp.toPx()
        if (radius <= 0f) return@Canvas

        val center = Offset(this.size.width / 2f, this.size.height / 2f)

        // 1. Hairline orbital track
        drawCircle(
            color = color.copy(alpha = 0.12f),
            radius = radius,
            center = center,
            style = Stroke(width = (strokePx * 0.72f).coerceAtLeast(1.dp.toPx())),
        )

        // Subtle orbital acceleration (freezes cleanly under Reduce motion)
        val t = if (reduceMotion) 0.18f else cycle
        val angleRad = (t * 2.0 * PI) + sin(t * 2.0 * PI) * 0.28
        val headDeg = Math.toDegrees(angleRad).toFloat()
        val sweepDeg = 135f + (sin(t * 2.0 * PI).toFloat() * 28f)

        // 2. Tapered luminous comet arc using sweep gradient
        val arcTopLeft = Offset(center.x - radius, center.y - radius)
        val arcSize = Size(radius * 2f, radius * 2f)
        val startDeg = headDeg - sweepDeg
        val sweepFraction = (sweepDeg / 360f).coerceIn(0.05f, 0.9f)

        rotate(degrees = startDeg, pivot = center) {
            drawArc(
                brush = Brush.sweepGradient(
                    0.0f to Color.Transparent,
                    (sweepFraction * 0.55f) to color.copy(alpha = 0.32f),
                    sweepFraction to color.copy(alpha = 0.96f),
                    1.0f to Color.Transparent,
                    center = center,
                ),
                startAngle = 0f,
                sweepAngle = sweepDeg,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }

        // 3. Glowing leading satellite dot
        val headOffset = Offset(
            x = center.x + cos(angleRad).toFloat() * radius,
            y = center.y + sin(angleRad).toFloat() * radius,
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(color.copy(alpha = 0.52f), Color.Transparent),
                center = headOffset,
                radius = headRadius * 2.4f,
            ),
            radius = headRadius * 2.4f,
            center = headOffset,
        )
        drawCircle(
            color = color,
            radius = headRadius * 0.78f,
            center = headOffset,
        )

        // 4. Delicate breathing center micro-core
        if (showCore) {
            val p = if (reduceMotion) 0.5f else pulse
            val coreRadius = (this.size.minDimension * 0.062f) * (0.85f + 0.25f * p)
            drawCircle(
                color = color.copy(alpha = 0.28f + 0.34f * p),
                radius = coreRadius.coerceAtLeast(1.3.dp.toPx()),
                center = center,
            )
        }
    }
}
