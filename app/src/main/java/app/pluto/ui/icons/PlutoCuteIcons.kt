package app.pluto.ui.icons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min

enum class PlutoCuteIconStyle(
    val displayName: String,
    val subtitle: String,
    val aliasSuffix: String
) {
    SLEEPY_PLUTO("Sleepy Pluto", "Closed happy eyes & moon buddy", "IconSleepyPluto"),
    COSMIC_SPROUT("Cosmic Sprout", "Plump pebble with twin tuft", "IconCosmicSprout"),
    SCARF_PLANET("Scarf Planet", "Pillowy orb in a soft capsule ring", "IconScarfPlanet"),
    WINKING_MOCHI("Winking Mochi", "Gentle wink & companion beads", "IconWinkingMochi")
}

enum class PlutoIconBackdrop(val label: String) {
    OBSIDIAN("Obsidian"),
    DEEP_TINT("Deep Tint"),
    MILK_CREAM("Milk Cream"),
    SOFT_MATCH("Soft Match")
}

@Immutable
data class PlutoColorMood(
    val name: String,
    val hue: Float,
    val saturation: Float
)

val PlutoCuratedMoods = listOf(
    PlutoColorMood("Pluto Dusk", 242f, 0.66f),
    PlutoColorMood("Sakura Milk", 338f, 0.64f),
    PlutoColorMood("Matcha Dew", 146f, 0.48f),
    PlutoColorMood("Peach Cloud", 14f, 0.72f),
    PlutoColorMood("Sky Pebble", 204f, 0.68f),
    PlutoColorMood("Butter Star", 42f, 0.70f)
)

@Immutable
data class PlutoCuteIconConfig(
    val style: PlutoCuteIconStyle = PlutoCuteIconStyle.SLEEPY_PLUTO,
    val hue: Float = 242f,
    val saturation: Float = 0.66f,
    val backdrop: PlutoIconBackdrop = PlutoIconBackdrop.OBSIDIAN,
    val showFace: Boolean = true,
    val moodName: String = "Pluto Dusk"
)

@Immutable
private data class CuteIconTokens(
    val bg: Color,
    val coreLight: Color,
    val coreMid: Color,
    val coreDeep: Color,
    val accent: Color,
    val ink: Color,
    val blush: Color
)

private fun resolveCuteTokens(config: PlutoCuteIconConfig): CuteIconTokens {
    val h = ((config.hue % 360f) + 360f) % 360f
    val s = config.saturation.coerceIn(0.38f, 0.78f)
    val hShift = (h + 20f) % 360f
    val isLightBg = config.backdrop == PlutoIconBackdrop.MILK_CREAM ||
        config.backdrop == PlutoIconBackdrop.SOFT_MATCH

    val bg = when (config.backdrop) {
        PlutoIconBackdrop.OBSIDIAN -> Color(0xFF0A0B11)
        PlutoIconBackdrop.DEEP_TINT -> Color.hsl(h, min(0.34f, s * 0.55f), 0.11f)
        PlutoIconBackdrop.MILK_CREAM -> Color(0xFFF7F5F0)
        PlutoIconBackdrop.SOFT_MATCH -> Color.hsl(h, min(0.48f, s * 0.68f), 0.92f)
    }

    val coreLight = Color.hsl(h, s, if (isLightBg) 0.74f else 0.78f)
    val coreMid = Color.hsl(hShift, min(0.80f, s + 0.06f), if (isLightBg) 0.60f else 0.64f)
    val coreDeep = Color.hsl((h + 32f) % 360f, min(0.76f, s + 0.04f), if (isLightBg) 0.46f else 0.48f)
    val accent = Color.hsl((h + 38f) % 360f, min(0.78f, s + 0.04f), 0.88f)
    val blushHue = if (h > 300f || h < 45f) 350f else 345f

    return CuteIconTokens(
        bg = bg,
        coreLight = coreLight,
        coreMid = coreMid,
        coreDeep = coreDeep,
        accent = accent,
        ink = Color(0xFF171824),
        blush = Color.hsl(blushHue, 0.82f, 0.76f)
    )
}

/**
 * Renders any of the 4 cute Pluto icons strictly inside Android's 108x108 adaptive grid
 * (66dp circular safe zone) so Circle, Squircle, Rounded, and Teardrop masks never clip it.
 */
@Composable
fun PlutoCuteAppIcon(
    config: PlutoCuteIconConfig,
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    shape: Shape = RoundedCornerShape(22.dp)
) {
    val tokens = remember(config) { resolveCuteTokens(config) }

    Canvas(
        modifier = modifier
            .size(size)
            .clip(shape)
            .border(0.75.dp, Color.White.copy(alpha = 0.14f), shape)
    ) {
        val sx = this.size.width / 108f
        val sy = this.size.height / 108f

        drawRect(color = tokens.bg)

        when (config.style) {
            PlutoCuteIconStyle.SLEEPY_PLUTO -> drawSleepyPluto(tokens, config.showFace, sx, sy)
            PlutoCuteIconStyle.COSMIC_SPROUT -> drawCosmicSprout(tokens, config.showFace, sx, sy)
            PlutoCuteIconStyle.SCARF_PLANET -> drawScarfPlanet(tokens, config.showFace, sx, sy)
            PlutoCuteIconStyle.WINKING_MOCHI -> drawWinkingMochi(tokens, config.showFace, sx, sy)
        }
    }
}

private fun DrawScope.sphereBrush(
    center: Offset,
    radius: Float,
    tokens: CuteIconTokens
): Brush = Brush.radialGradient(
    colorStops = arrayOf(
        0.0f to tokens.coreLight,
        0.56f to tokens.coreMid,
        1.0f to tokens.coreDeep
    ),
    center = Offset(center.x - radius * 0.28f, center.y - radius * 0.36f),
    radius = radius * 1.48f
)

private fun DrawScope.drawSleepyPluto(
    tokens: CuteIconTokens,
    showFace: Boolean,
    sx: Float,
    sy: Float
) {
    val center = Offset(52f * sx, 56f * sy)
    val radius = 24f * sx

    drawCircle(
        brush = sphereBrush(center, radius, tokens),
        radius = radius,
        center = center
    )

    // Floating moon buddy inside 66dp safe circle
    drawCircle(
        color = tokens.accent,
        radius = 6.2f * sx,
        center = Offset(75.5f * sx, 36.5f * sy)
    )

    if (showFace) {
        val leftEye = Path().apply {
            moveTo(41.5f * sx, 55.5f * sy)
            quadraticTo(45f * sx, 59.5f * sy, 48.5f * sx, 55.5f * sy)
        }
        val rightEye = Path().apply {
            moveTo(55.5f * sx, 55.5f * sy)
            quadraticTo(59f * sx, 59.5f * sy, 62.5f * sx, 55.5f * sy)
        }
        val eyeStroke = Stroke(width = 2.7f * sx, cap = StrokeCap.Round)
        drawPath(leftEye, color = tokens.ink, style = eyeStroke)
        drawPath(rightEye, color = tokens.ink, style = eyeStroke)

        drawOval(
            color = tokens.blush.copy(alpha = 0.72f),
            topLeft = Offset(35.1f * sx, 57.8f * sy),
            size = Size(6.8f * sx, 4.0f * sy)
        )
        drawOval(
            color = tokens.blush.copy(alpha = 0.72f),
            topLeft = Offset(62.1f * sx, 57.8f * sy),
            size = Size(6.8f * sx, 4.0f * sy)
        )
    }
}

private fun DrawScope.drawCosmicSprout(
    tokens: CuteIconTokens,
    showFace: Boolean,
    sx: Float,
    sy: Float
) {
    // Twin sprout leaves
    val leftLeaf = Path().apply {
        moveTo(54f * sx, 36f * sy)
        cubicTo(54f * sx, 29f * sy, 45f * sx, 25f * sy, 43f * sx, 29f * sy)
        cubicTo(41f * sx, 33f * sy, 48f * sx, 37f * sy, 54f * sx, 36f * sy)
        close()
    }
    val rightLeaf = Path().apply {
        moveTo(54f * sx, 36f * sy)
        cubicTo(54f * sx, 28f * sy, 63f * sx, 23f * sy, 66f * sx, 28f * sy)
        cubicTo(68f * sx, 32f * sy, 60f * sx, 37f * sy, 54f * sx, 36f * sy)
        close()
    }
    drawPath(leftLeaf, color = tokens.accent)
    drawPath(rightLeaf, color = tokens.accent.copy(alpha = 0.88f))

    // Plump pebble body
    val bodyCenter = Offset(54f * sx, 58f * sy)
    drawRoundRect(
        brush = sphereBrush(bodyCenter, 24f * sx, tokens),
        topLeft = Offset(30f * sx, 36.5f * sy),
        size = Size(48f * sx, 43f * sy),
        cornerRadius = CornerRadius(21.5f * sx, 21.5f * sy)
    )

    if (showFace) {
        drawCircle(tokens.ink, radius = 2.7f * sx, center = Offset(47.5f * sx, 57.5f * sy))
        drawCircle(tokens.ink, radius = 2.7f * sx, center = Offset(62.5f * sx, 57.5f * sy))
        drawCircle(Color.White, radius = 0.9f * sx, center = Offset(48.4f * sx, 56.5f * sy))
        drawCircle(Color.White, radius = 0.9f * sx, center = Offset(63.4f * sx, 56.5f * sy))

        val smile = Path().apply {
            moveTo(52.8f * sx, 61.5f * sy)
            quadraticTo(55f * sx, 63.8f * sy, 57.2f * sx, 61.5f * sy)
        }
        drawPath(smile, color = tokens.ink, style = Stroke(2.2f * sx, cap = StrokeCap.Round))

        drawOval(
            color = tokens.blush.copy(alpha = 0.68f),
            topLeft = Offset(39.4f * sx, 59.7f * sy),
            size = Size(6.2f * sx, 3.6f * sy)
        )
        drawOval(
            color = tokens.blush.copy(alpha = 0.68f),
            topLeft = Offset(64.4f * sx, 59.7f * sy),
            size = Size(6.2f * sx, 3.6f * sy)
        )
    }
}

private fun DrawScope.drawScarfPlanet(
    tokens: CuteIconTokens,
    showFace: Boolean,
    sx: Float,
    sy: Float
) {
    val center = Offset(54f * sx, 54f * sy)
    val ringRect = Rect(
        left = 25.5f * sx,
        top = 44.5f * sy,
        right = 82.5f * sx,
        bottom = 63.5f * sy
    )

    // Back arc of ring
    rotate(degrees = -14f, pivot = center) {
        drawArc(
            color = tokens.accent.copy(alpha = 0.50f),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = ringRect.topLeft,
            size = ringRect.size,
            style = Stroke(width = 5.2f * sx, cap = StrokeCap.Round)
        )
    }

    // Pillowy Pluto sphere
    drawCircle(
        brush = sphereBrush(center, 22.5f * sx, tokens),
        radius = 22.5f * sx,
        center = center
    )

    if (showFace) {
        drawRoundRect(
            color = tokens.ink,
            topLeft = Offset(44.2f * sx, 46.5f * sy),
            size = Size(3.6f * sx, 6.2f * sy),
            cornerRadius = CornerRadius(1.8f * sx, 1.8f * sy)
        )
        drawRoundRect(
            color = tokens.ink,
            topLeft = Offset(57.8f * sx, 45.2f * sy),
            size = Size(3.6f * sx, 6.2f * sy),
            cornerRadius = CornerRadius(1.8f * sx, 1.8f * sy)
        )
        drawOval(
            color = tokens.blush.copy(alpha = 0.65f),
            topLeft = Offset(38.7f * sx, 52.6f * sy),
            size = Size(5.6f * sx, 3.2f * sy)
        )
        drawOval(
            color = tokens.blush.copy(alpha = 0.65f),
            topLeft = Offset(61.7f * sx, 50.9f * sy),
            size = Size(5.6f * sx, 3.2f * sy)
        )
    }

    // Front cozy scarf arc
    rotate(degrees = -14f, pivot = center) {
        drawArc(
            color = tokens.accent,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = ringRect.topLeft,
            size = ringRect.size,
            style = Stroke(width = 5.8f * sx, cap = StrokeCap.Round)
        )
    }
}

private fun DrawScope.drawWinkingMochi(
    tokens: CuteIconTokens,
    showFace: Boolean,
    sx: Float,
    sy: Float
) {
    val center = Offset(52.5f * sx, 55f * sy)
    drawCircle(
        brush = sphereBrush(center, 23.5f * sx, tokens),
        radius = 23.5f * sx,
        center = center
    )

    // Companion beads tucked inside 66dp safe zone
    drawCircle(tokens.accent, radius = 5.4f * sx, center = Offset(74.5f * sx, 68.5f * sy))
    drawCircle(tokens.accent.copy(alpha = 0.82f), radius = 3.2f * sx, center = Offset(33.5f * sx, 37.5f * sy))

    if (showFace) {
        drawCircle(tokens.ink, radius = 2.8f * sx, center = Offset(44.5f * sx, 53.5f * sy))
        drawCircle(Color.White, radius = 0.9f * sx, center = Offset(45.4f * sx, 52.4f * sy))

        val wink = Path().apply {
            moveTo(55.5f * sx, 53.5f * sy)
            quadraticTo(59f * sx, 50.2f * sy, 62.5f * sx, 53.5f * sy)
        }
        drawPath(wink, color = tokens.ink, style = Stroke(2.6f * sx, cap = StrokeCap.Round))

        drawOval(
            color = tokens.blush.copy(alpha = 0.72f),
            topLeft = Offset(37.0f * sx, 56.4f * sy),
            size = Size(6.4f * sx, 3.6f * sy)
        )
        drawOval(
            color = tokens.blush.copy(alpha = 0.72f),
            topLeft = Offset(61.3f * sx, 56.4f * sy),
            size = Size(6.4f * sx, 3.6f * sy)
        )
    }
}
