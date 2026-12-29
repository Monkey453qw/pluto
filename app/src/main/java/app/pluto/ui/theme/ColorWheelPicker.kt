package app.pluto.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** Hue in degrees (0..360) for a point on the wheel, measured clockwise from the right edge. */
fun hueFromPosition(x: Float, y: Float, centerX: Float, centerY: Float): Float {
    val deg = Math.toDegrees(atan2(y - centerY, x - centerX).toDouble()).toFloat()
    return if (deg < 0f) deg + 360f else deg
}

/** Saturation 0..1 for a point on the wheel: centre is 0, the rim is 1. */
fun saturationFromPosition(x: Float, y: Float, centerX: Float, centerY: Float, radius: Float): Float {
    if (radius <= 0f) return 0f
    return (hypot(x - centerX, y - centerY) / radius).coerceIn(0f, 1f)
}

/** HSV to an opaque ARGB int, with hue wrapped and saturation and value clamped. */
fun hsvArgb(hue: Float, saturation: Float, value: Float): Int {
    val color = Color.hsv(((hue % 360f) + 360f) % 360f, saturation.coerceIn(0f, 1f), value.coerceIn(0f, 1f))
    return color.toArgb()
}

/** A rainbow hue and saturation wheel with a brightness slider under it. */
@Composable
fun ColorWheelPicker(color: Color, onColorChange: (Color) -> Unit, modifier: Modifier = Modifier) {
    val hsv = remember(color) { FloatArray(3).also { android.graphics.Color.colorToHSV(color.toArgb(), it) } }
    var hue by remember(color) { mutableStateOf(hsv[0]) }
    var saturation by remember(color) { mutableStateOf(hsv[1]) }
    var value by remember(color) { mutableStateOf(hsv[2]) }
    fun emit(h: Float, s: Float, v: Float) {
        val argb = hsvArgb(h, s, v)
        onColorChange(Color(argb))
    }
    Column(modifier.fillMaxWidth()) {
        Wheel(hue, saturation, value) { h, s ->
            hue = h
            saturation = s
            emit(h, s, value)
        }
        Slider(
            value = value,
            onValueChange = {
                value = it
                emit(hue, saturation, it)
            },
            modifier = Modifier.fillMaxWidth().height(40.dp),
            colors = SliderDefaults.colors(
                thumbColor = Color(hsvArgb(hue, saturation, value)),
                activeTrackColor = Color(hsvArgb(hue, saturation, value)),
                inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
            ),
        )
    }
}

@Composable
private fun Wheel(hue: Float, saturation: Float, value: Float, onPick: (Float, Float) -> Unit) {
    Canvas(
        Modifier.fillMaxWidth().height(220.dp).pointerInput(Unit) {
            detectTapGestures { offset -> pick(offset, size.width.toFloat(), size.height.toFloat(), onPick) }
        }.pointerInput(Unit) {
            detectDragGestures { change, _ -> pick(change.position, size.width.toFloat(), size.height.toFloat(), onPick) }
        },
    ) {
        val radius = min(size.width, size.height) / 2f - 6.dp.toPx()
        val center = Offset(size.width / 2f, size.height / 2f)
        val hueColors = (0..360 step 60).map { Color.hsv(it.toFloat() % 360f, 1f, 1f) }
        drawCircle(Brush.sweepGradient(hueColors, center), radius, center)
        drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent), center, radius), radius, center)
        if (value < 1f) drawCircle(Color.Black.copy(alpha = 1f - value), radius, center)
        drawCircle(Color.White.copy(alpha = 0.35f), radius, center, style = Stroke(1.dp.toPx()))
        val angle = Math.toRadians(hue.toDouble())
        val marker = Offset(center.x + (cos(angle) * saturation * radius).toFloat(), center.y + (sin(angle) * saturation * radius).toFloat())
        drawCircle(Color.White, 8.dp.toPx(), marker)
        drawCircle(Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, value))), 6.dp.toPx(), marker)
    }
}

private fun pick(offset: Offset, width: Float, height: Float, onPick: (Float, Float) -> Unit) {
    val radius = min(width, height) / 2f
    val cx = width / 2f
    val cy = height / 2f
    onPick(
        hueFromPosition(offset.x, offset.y, cx, cy),
        saturationFromPosition(offset.x, offset.y, cx, cy, radius),
    )
}
