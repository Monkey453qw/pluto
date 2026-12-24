package app.pluto.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer

/**
 * The launch screen below Android 12, where the system splash can't play the animated
 * Pluto sphere. The same short swell and highlight as ic_pluto_splash_animated, over the
 * icon's black-to-purple background.
 */
@Composable
fun PlutoSplash(onDone: () -> Unit) {
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        grow.animateTo(1f, tween(750, easing = FastOutSlowInEasing))
        onDone()
    }
    Box(
        Modifier.fillMaxSize().background(
            Brush.linearGradient(
                listOf(Color(0xFF06040F), Color(0xFF12002E), Color(0xFF2A0A6A)),
                start = Offset.Zero,
                end = Offset.Infinite,
            ),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            val p = grow.value
            val s = 0.82f + 0.18f * p
            scaleX = s
            scaleY = s
        }.drawBehind { drawSphere(highlight = grow.value) })
    }
}

private fun DrawScope.drawSphere(highlight: Float) {
    val r = size.minDimension * 0.30f
    val c = center
    drawCircle(
        brush = Brush.radialGradient(
            0f to Color(0xFF9CEEFF), 0.35f to Color(0xFF2366FF), 0.72f to Color(0xFF0B2EDB), 1f to Color(0xFF6C1CFF),
            center = Offset(c.x + r * 0.4f, c.y - r * 0.4f), radius = r * 1.7f,
        ),
        radius = r, center = c,
    )
    drawCircle(
        brush = Brush.radialGradient(
            0f to Color.White.copy(alpha = 0.85f * highlight),
            0.38f to Color(0xFFB8F4FF).copy(alpha = 0.6f * highlight),
            1f to Color.Transparent,
            center = Offset(c.x + r * 0.4f, c.y - r * 0.47f), radius = r * 1.0f,
        ),
        radius = r, center = c,
    )
}
