package app.pluto.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import app.pluto.data.VisualStyle
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** The style the running UI was started with. */
val LocalVisualStyle = staticCompositionLocalOf { VisualStyle.LIQUID_GLASS }

/** One colour at a given lightness in the seed's hue, with a chosen chroma amount. */
private fun tone(argb: Int, lightness: Float, chroma: Float = 1f): Color {
    val r = ((argb shr 16) and 0xFF) / 255f
    val g = ((argb shr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val high = max(r, max(g, b))
    val low = min(r, min(g, b))
    val delta = high - low
    val l = (high + low) / 2f
    val hue = hueOf(r, g, b, high, delta)
    val saturation = saturationOf(delta, high, low, l) * chroma
    val c = (1f - abs(2f * lightness - 1f)) * saturation
    val x = c * (1f - abs(((hue / 60f) % 2f) - 1f))
    val m = lightness - c / 2f
    val (rr, gg, bb) = sector(hue, c, x)
    return Color(rr + m, gg + m, bb + m)
}

private fun hueOf(r: Float, g: Float, b: Float, high: Float, delta: Float): Float {
    if (delta == 0f) return 0f
    val raw = when (high) {
        r -> 60f * (((g - b) / delta) % 6f)
        g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }
    return if (raw < 0f) raw + 360f else raw
}

private fun saturationOf(delta: Float, high: Float, low: Float, l: Float): Float {
    if (delta == 0f) return 0f
    return if (l < 0.5f) delta / (high + low) else delta / (2f - high - low)
}

private fun sector(hue: Float, c: Float, x: Float): Triple<Float, Float, Float> = when {
    hue < 60f -> Triple(c, x, 0f)
    hue < 120f -> Triple(x, c, 0f)
    hue < 180f -> Triple(0f, c, x)
    hue < 240f -> Triple(0f, x, c)
    hue < 300f -> Triple(x, 0f, c)
    else -> Triple(c, 0f, x)
}

/** A full tonal scheme from one seed, for Material You in light or dark. */
fun materialYouColors(seedArgb: Int, dark: Boolean, trueBlack: Boolean = false): ColorScheme {
    fun t(l: Float, chroma: Float = 1f) = tone(seedArgb, l, chroma)
    fun n(l: Float) = tone(seedArgb, l, 0.12f)
    return if (dark) {
        darkColorScheme(
            primary = t(0.80f), onPrimary = t(0.18f), primaryContainer = t(0.32f), onPrimaryContainer = t(0.92f),
            secondary = t(0.72f, 0.55f), onSecondary = t(0.20f), secondaryContainer = n(0.26f), onSecondaryContainer = n(0.92f),
            background = if (trueBlack) Color.Black else n(0.06f), onBackground = n(0.92f),
            surface = n(0.10f), onSurface = n(0.92f),
            surfaceVariant = n(0.22f), onSurfaceVariant = n(0.72f),
            outline = n(0.40f), outlineVariant = n(0.30f),
            surfaceContainerHigh = n(0.18f),
        )
    } else {
        lightColorScheme(
            primary = t(0.40f), onPrimary = Color.White, primaryContainer = t(0.88f), onPrimaryContainer = t(0.20f),
            secondary = t(0.48f, 0.55f), onSecondary = Color.White, secondaryContainer = n(0.90f), onSecondaryContainer = n(0.18f),
            background = n(0.98f), onBackground = n(0.10f),
            surface = n(0.96f), onSurface = n(0.10f),
            surfaceVariant = n(0.90f), onSurfaceVariant = n(0.32f),
            outline = n(0.60f), outlineVariant = n(0.82f),
            surfaceContainerHigh = n(1.0f),
        )
    }
}
