package app.pluto.ui

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pluto.R
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val Night = Color(0xFF08061A)

// Timeline in milliseconds. One clock drives everything, so nothing drifts.
private const val HOLD = 2350
private const val END = 3100
private const val SPEED = 0.75f // 75% of the original animation speed

// Long, soft acceleration and deceleration curves: no phase starts or ends at a different speed.
private val Glide = CubicBezierEasing(0.45f, 0f, 0.25f, 1f)
private val Fly = CubicBezierEasing(0.28f, 0.62f, 0.16f, 1f)        // gentle lift, long landing
private val Dissolve = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

private fun phase(t: Float, from: Int, to: Int, easing: Easing = Glide) =
    easing.transform(((t - from) / (to - from)).coerceIn(0f, 1f))

/** Plain holder so saving the clock every frame does not recompose the splash. */
private class SplashClock(var value: Float)

private val SplashClockSaver = Saver<SplashClock, Float>(save = { it.value }, restore = { SplashClock(it) })

/** Wrap the app with this. The splash plays once per launch, not on rotation. */
@Composable
fun PlutoSplashHost(isReady: Boolean = true, content: @Composable () -> Unit) {
    var done by rememberSaveable { mutableStateOf(false) }
    val saved = rememberSaveable(saver = SplashClockSaver) { SplashClock(if (done) END.toFloat() else 0f) }
    val clock = remember { Animatable(if (done) END.toFloat() else saved.value) }
    val ready by rememberUpdatedState(isReady)

    // Keep the timeline across recreation so a rotation resumes where it was.
    LaunchedEffect(clock) { snapshotFlow { clock.value }.collect { saved.value = it } }

    LaunchedEffect(Unit) {
        if (done) return@LaunchedEffect
        if (clock.value < HOLD) {
            val left = ((HOLD - clock.value) / SPEED).roundToInt().coerceAtLeast(1)
            clock.animateTo(HOLD.toFloat(), tween(left, easing = LinearEasing))
        }
        snapshotFlow { ready }.first { it } // rests at the landing pose if the app is still loading
        if (clock.value < END) {
            val left = ((END - clock.value) / SPEED).roundToInt().coerceAtLeast(1)
            clock.animateTo(END.toFloat(), tween(left, easing = LinearEasing))
        }
        saved.value = END.toFloat()
        done = true
    }

    Box(Modifier.fillMaxSize().background(Night)) {
        // The app comes into focus as the splash dissolves: zoom and blur ease together.
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val t = clock.value
                if (t >= HOLD && t < END) {
                    val out = phase(t, HOLD, END, Dissolve)
                    scaleX = 1.05f - 0.05f * out
                    scaleY = scaleX
                    renderEffect = blurOf(26.dp.toPx() * (1f - out))
                } else {
                    scaleX = 1f
                    scaleY = 1f
                    renderEffect = null
                }
            },
        ) { content() }
        if (!done) PlutoSplash(clock)
    }
}

// Real blur needs Android 12+. Older phones get the same zoom and fade without it.
private fun blurOf(px: Float): RenderEffect? =
    if (Build.VERSION.SDK_INT >= 31 && px > 0.5f) BlurEffect(px, px, TileMode.Clamp) else null

@Composable
private fun PlutoSplash(clock: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>) {
    val sphere = ImageBitmap.imageResource(R.drawable.pluto_sphere)
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val t = clock.value
                val exit = phase(t, HOLD, END, Dissolve)
                alpha = 1f - phase(t, 2420, END, Dissolve)
                scaleX = 1f + 0.08f * exit
                scaleY = scaleX
                renderEffect = blurOf(42.dp.toPx() * exit)
            }
            .pointerInput(Unit) { // block touches to the UI underneath
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val radius = min(96f, min(maxWidth.value, maxHeight.value) * 0.22f).dp

        Spacer(
            Modifier.fillMaxSize().drawWithCache {
                val r = radius.toPx()
                val halo = Brush.radialGradient(
                    0f to Color(0x664A3CF0), 0.42f to Color(0x383C22C8),
                    0.7f to Color(0x14401098), 1f to Color(0x00401098),
                    center = Offset.Zero, radius = r * 2.4f,
                )
                val ambient = Brush.radialGradient(
                    0f to Color(0x59430E9A), 1f to Color(0x00430E9A),
                    center = Offset.Zero, radius = size.maxDimension * 0.7f,
                )
                val moonGlow = Brush.radialGradient(
                    0f to Color(0xAA9FE8FF), 1f to Color(0x009FE8FF),
                    center = Offset.Zero, radius = 10.dp.toPx(),
                )

                onDrawBehind {
                    val t = clock.value
                    val appear = phase(t, 40, 520, Glide)
                    // One smooth curve for the whole flight: slow lift-off, soft landing, no jump at the end.
                    val fly = phase(t, 70, 1780, Fly)
                    val exit = phase(t, HOLD, END, Dissolve)
                    val breathe = sin(phase(t, 1500, HOLD, Glide) * PI).toFloat()
                    val zoom = 0.46f + 0.54f * fly + 0.012f * breathe + 1.25f * exit

                    // Curved path from beyond the bottom-left corner to the centre.
                    val u = 1f - fly
                    val x = u * u * -r + 2 * u * fly * (size.width * 0.16f) + fly * fly * center.x
                    val y = u * u * (size.height + r) + 2 * u * fly * (size.height * 0.46f) + fly * fly * center.y

                    drawRect(Night)
                    translate(size.width, size.height) {
                        drawCircle(ambient, size.maxDimension * 0.7f, Offset.Zero, alpha = appear)
                    }

                    translate(x, y) {
                        drawCircle(
                            halo, r * 2.4f, Offset.Zero,
                            alpha = phase(t, 130, 980, Glide) * (0.85f + 0.15f * breathe),
                        )

                        // A single thin ripple as the sphere settles.
                        val ripple = phase(t, 1320, 2350, Glide)
                        if (ripple > 0f && ripple < 1f) drawCircle(
                            Color(0xFF8FB8FF), r * (1.02f + 0.85f * ripple), Offset.Zero,
                            alpha = 0.28f * (1f - ripple) * sin(ripple * PI.toFloat()), style = Stroke(1.dp.toPx()),
                        )

                        // Charon, Pluto's moon: one orbit, behind the sphere and then in front.
                        val orbit = phase(t, 1120, 2450, Glide)
                        val head = PI.toFloat() + orbit * 1.9f * PI.toFloat()
                        val visible = sin(orbit * PI).toFloat()
                        fun point(a: Float): Offset {
                            val px = cos(a) * r * 1.52f
                            val py = sin(a) * r * 0.42f
                            val c = 0.951f // cos(18°)
                            val s = 0.309f // sin(18°)
                            return Offset(px * c + py * s, -px * s + py * c)
                        }
                        fun moon(front: Boolean) {
                            val steps = 32
                            for (i in 0 until steps) {
                                val a = head - i * 0.035f
                                if ((sin(a) > 0f) != front || a < PI.toFloat()) continue
                                val fade = 1f - i / steps.toFloat()
                                drawLine(
                                    Color(0xFFA9DDFF), point(a), point(a - 0.035f),
                                    strokeWidth = 2.2.dp.toPx() * fade,
                                    alpha = 0.7f * fade * fade * visible,
                                )
                            }
                            if ((sin(head) > 0f) == front) {
                                val p = point(head)
                                translate(p.x, p.y) {
                                    drawCircle(moonGlow, 10.dp.toPx(), Offset.Zero, alpha = visible)
                                    drawCircle(Color(0xFFF0FDFF), 2.6.dp.toPx(), Offset.Zero, alpha = visible)
                                }
                            }
                        }

                        moon(front = false)

                        // The supplied transparent sphere artwork.
                        scale(zoom, pivot = Offset.Zero) {
                            val diameter = (r * 2f).roundToInt()
                            drawImage(
                                image = sphere,
                                dstOffset = IntOffset(-diameter / 2, -diameter / 2),
                                dstSize = IntSize(diameter, diameter),
                                alpha = appear,
                            )
                        }

                        moon(front = true)
                    }
                }
            },
        )

        BasicText(
            "Pluto",
            Modifier
                .offset(y = radius + 56.dp)
                .graphicsLayer {
                    val p = phase(clock.value, 1380, 2160, Glide)
                    alpha = p
                    translationY = (1f - p) * 14.dp.toPx()
                },
            style = TextStyle(
                color = Color(0xFFEAF2FF),
                fontSize = 30.sp,
                fontFamily = FontFamily(Font(R.font.sk_pupok)),
                fontWeight = FontWeight.Normal,
                letterSpacing = 4.sp,
            ),
        )
    }
}
