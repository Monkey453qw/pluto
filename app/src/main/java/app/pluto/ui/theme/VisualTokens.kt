package app.pluto.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import app.pluto.data.VisualStyle
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** The style the running UI was started with. */
val LocalVisualStyle = staticCompositionLocalOf { VisualStyle.LIQUID_GLASS }

private data class Oklch(val lightness: Float, val chroma: Float, val hue: Float)

private fun srgbToLinear(c: Float): Float = if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)

private fun linearToSrgb(c: Float): Float = if (c <= 0.0031308f) c * 12.92f else 1.055f * c.pow(1f / 2.4f) - 0.055f

private fun colorToOklch(argb: Int): Oklch {
    val r = srgbToLinear(((argb shr 16) and 0xFF) / 255f)
    val g = srgbToLinear(((argb shr 8) and 0xFF) / 255f)
    val b = srgbToLinear((argb and 0xFF) / 255f)
    val l = Math.cbrt((0.4122214708f * r + 0.5363325363f * g + 0.0514459929f * b).toDouble()).toFloat()
    val m = Math.cbrt((0.2119034982f * r + 0.6806995451f * g + 0.1073969566f * b).toDouble()).toFloat()
    val s = Math.cbrt((0.0883024619f * r + 0.2817188376f * g + 0.6299787005f * b).toDouble()).toFloat()
    val lightness = 0.2104542553f * l + 0.7936177850f * m - 0.0040720468f * s
    val a = 1.9779984951f * l - 2.4285922050f * m + 0.4505937099f * s
    val bb = 0.0259040371f * l + 0.7827717662f * m - 0.8086757660f * s
    return Oklch(lightness, sqrt(a * a + bb * bb), atan2(bb, a))
}

private fun isInGamut(r: Float, g: Float, b: Float): Boolean = r in -0.001f..1.001f && g in -0.001f..1.001f && b in -0.001f..1.001f

private fun oklchToLinearRgb(lightness: Float, chroma: Float, hue: Float): Triple<Float, Float, Float> {
    val a = chroma * cos(hue)
    val b = chroma * sin(hue)
    val l = (lightness + 0.3963377774f * a + 0.2158037573f * b).toDouble()
    val m = (lightness - 0.1055613458f * a - 0.0638541728f * b).toDouble()
    val s = (lightness - 0.0894841775f * a - 1.2914855480f * b).toDouble()
    val ll = (l * l * l).toFloat()
    val mm = (m * m * m).toFloat()
    val ss = (s * s * s).toFloat()
    return Triple(
        4.0767416621f * ll - 3.3077115913f * mm + 0.2309699292f * ss,
        -1.2684380046f * ll + 2.6097574011f * mm - 0.3413193965f * ss,
        -0.0041960863f * ll - 0.7034186147f * mm + 1.7076147010f * ss,
    )
}

private fun tone(hue: Float, chroma: Float, tone: Int): Color {
    val lightness = (tone / 100f).coerceIn(0f, 1f)
    var c = chroma.coerceAtLeast(0f)
    var rgb = oklchToLinearRgb(lightness, c, hue)
    if (!isInGamut(rgb.first, rgb.second, rgb.third)) {
        var low = 0f
        var high = c
        repeat(12) {
            val mid = (low + high) / 2f
            val test = oklchToLinearRgb(lightness, mid, hue)
            if (isInGamut(test.first, test.second, test.third)) low = mid else high = mid
        }
        c = low
        rgb = oklchToLinearRgb(lightness, c, hue)
    }
    return Color(
        linearToSrgb(rgb.first.coerceIn(0f, 1f)),
        linearToSrgb(rgb.second.coerceIn(0f, 1f)),
        linearToSrgb(rgb.third.coerceIn(0f, 1f)),
    )
}

private fun materialScheme(seedArgb: Int, dark: Boolean, trueBlack: Boolean): ColorScheme {
    val seed = colorToOklch(seedArgb)
    val hue = seed.hue
    val primaryChroma = max(seed.chroma, 0.12f).coerceAtMost(0.20f)
    val secondaryChroma = primaryChroma * 0.42f
    val tertiaryChroma = primaryChroma * 0.85f
    val neutralChroma = 0.008f
    val variantChroma = 0.022f
    val errorHue = 0.48f
    val errorChroma = 0.16f
    fun p(t: Int) = tone(hue, primaryChroma, t)
    fun s(t: Int) = tone(hue + 0.12f, secondaryChroma, t)
    fun tt(t: Int) = tone(hue + 1.05f, tertiaryChroma, t)
    fun n(t: Int) = tone(hue, neutralChroma, t)
    fun nv(t: Int) = tone(hue, variantChroma, t)
    fun e(t: Int) = tone(errorHue, errorChroma, t)
    if (dark) {
        val base = darkColorScheme(
            primary = p(80), onPrimary = p(20), primaryContainer = p(30), onPrimaryContainer = p(90), inversePrimary = p(40),
            secondary = s(80), onSecondary = s(20), secondaryContainer = s(30), onSecondaryContainer = s(90),
            tertiary = tt(80), onTertiary = tt(20), tertiaryContainer = tt(30), onTertiaryContainer = tt(90),
            error = e(80), onError = e(20), errorContainer = e(30), onErrorContainer = e(90),
            background = n(6), onBackground = n(90),
            surface = n(6), onSurface = n(90), surfaceVariant = nv(30), onSurfaceVariant = nv(80),
            surfaceTint = p(80), inverseSurface = n(90), inverseOnSurface = n(20),
            outline = nv(60), outlineVariant = nv(30), scrim = n(0),
            surfaceBright = n(24), surfaceDim = n(6),
            surfaceContainerLowest = n(4), surfaceContainerLow = n(10), surfaceContainer = n(12),
            surfaceContainerHigh = n(17), surfaceContainerHighest = n(22),
        )
        if (!trueBlack) return base
        return base.copy(
            background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color.Black, surfaceDim = Color.Black,
            surfaceContainerLow = n(4), surfaceContainer = n(10), surfaceContainerHigh = n(17), surfaceContainerHighest = n(22),
            surfaceBright = n(24),
        )
    }
    return lightColorScheme(
        primary = p(40), onPrimary = p(100), primaryContainer = p(90), onPrimaryContainer = p(10), inversePrimary = p(80),
        secondary = s(40), onSecondary = s(100), secondaryContainer = s(90), onSecondaryContainer = s(10),
        tertiary = tt(40), onTertiary = tt(100), tertiaryContainer = tt(90), onTertiaryContainer = tt(10),
        error = e(40), onError = e(100), errorContainer = e(90), onErrorContainer = e(10),
        background = n(98), onBackground = n(10),
        surface = n(98), onSurface = n(10), surfaceVariant = nv(90), onSurfaceVariant = nv(30),
        surfaceTint = p(40), inverseSurface = n(20), inverseOnSurface = n(95),
        outline = nv(50), outlineVariant = nv(80), scrim = n(0),
        surfaceBright = n(98), surfaceDim = n(87),
        surfaceContainerLowest = n(100), surfaceContainerLow = n(96), surfaceContainer = n(94),
        surfaceContainerHigh = n(92), surfaceContainerHighest = n(90),
    )
}

/** A full Material 3 tonal scheme from one seed, for Material 3 Expressive in light or dark. */
fun materialYouColors(seedArgb: Int, dark: Boolean, trueBlack: Boolean = false): ColorScheme =
    materialScheme(seedArgb, dark, trueBlack)
