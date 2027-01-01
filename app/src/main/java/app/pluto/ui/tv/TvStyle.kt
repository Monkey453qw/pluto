package app.pluto.ui.tv

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.pluto.data.VisualStyle
import app.pluto.ui.components.drawWash
import app.pluto.ui.components.glassPane
import app.pluto.ui.glass.GLASS_EDGE_WIDTH
import app.pluto.ui.glass.LocalAppBackdrop
import app.pluto.ui.glass.backdrop.backdrops.LayerBackdrop
import app.pluto.ui.glass.backdrop.backdrops.layerBackdrop
import app.pluto.ui.glass.glassEdgeColor
import app.pluto.ui.glass.glassSurface
import app.pluto.ui.glass.videoGlass
import app.pluto.ui.theme.ExpressiveSpring
import app.pluto.ui.theme.GlassSpring
import app.pluto.ui.theme.LocalIsDark
import app.pluto.ui.theme.LocalLiquidMotion
import app.pluto.ui.theme.LocalReduceAnimation
import app.pluto.ui.theme.LocalReduceBlur
import app.pluto.ui.theme.LocalVisualStyle
import app.pluto.ui.theme.LocalWash
import app.pluto.ui.theme.Sp
import app.pluto.ui.theme.accent
import app.pluto.ui.theme.animatedBackground
import app.pluto.ui.theme.fade
import app.pluto.ui.theme.motion

private const val SIMPLE_FADE_MS = 100
private const val SIMPLE_EXIT_MS = 80
private const val GLASS_FADE_MS = 200
private const val GLASS_EXIT_MS = 140
private const val EXPRESSIVE_FADE_MS = 180
private const val EXPRESSIVE_EXIT_MS = 120
private const val COLOR_FADE_MS = 160
private const val SIMPLE_COLOR_FADE_MS = 90

object TvStyle {
    @Composable
    fun panelShape(): CornerBasedShape = when (LocalVisualStyle.current) {
        VisualStyle.MATERIAL_YOU -> RoundedCornerShape(28.dp)
        VisualStyle.LIQUID_GLASS -> RoundedCornerShape(22.dp)
        VisualStyle.SIMPLE -> RoundedCornerShape(14.dp)
    }

    @Composable
    fun rowShape(): CornerBasedShape = when (LocalVisualStyle.current) {
        VisualStyle.MATERIAL_YOU -> RoundedCornerShape(18.dp)
        VisualStyle.LIQUID_GLASS -> RoundedCornerShape(14.dp)
        VisualStyle.SIMPLE -> RoundedCornerShape(10.dp)
    }

    @Composable
    fun keyShape(): CornerBasedShape = when (LocalVisualStyle.current) {
        VisualStyle.MATERIAL_YOU -> RoundedCornerShape(12.dp)
        VisualStyle.LIQUID_GLASS -> RoundedCornerShape(10.dp)
        VisualStyle.SIMPLE -> RoundedCornerShape(6.dp)
    }

    @Composable
    fun railShape(): CornerBasedShape = when (LocalVisualStyle.current) {
        VisualStyle.MATERIAL_YOU -> RoundedCornerShape(24.dp)
        VisualStyle.LIQUID_GLASS -> RoundedCornerShape(20.dp)
        VisualStyle.SIMPLE -> RoundedCornerShape(12.dp)
    }

    @Composable
    fun focusBorderWidth(focused: Boolean): Dp = when {
        !focused -> 1.dp
        LocalVisualStyle.current == VisualStyle.MATERIAL_YOU -> 2.5.dp
        else -> 2.dp
    }

    @Composable
    fun focusScaleSpec(): FiniteAnimationSpec<Float> {
        val style = LocalVisualStyle.current
        val liquid = LocalLiquidMotion.current
        val spec: FiniteAnimationSpec<Float> = when {
            style == VisualStyle.MATERIAL_YOU -> ExpressiveSpring
            style == VisualStyle.SIMPLE -> fade(SIMPLE_FADE_MS)
            liquid -> Sp.Snappy.unit
            else -> GlassSpring
        }
        return motion(spec)
    }

    @Composable
    fun colorSpec(): FiniteAnimationSpec<Color> {
        val style = LocalVisualStyle.current
        val liquid = LocalLiquidMotion.current
        val spec: FiniteAnimationSpec<Color> = when {
            style == VisualStyle.MATERIAL_YOU -> Sp.Snappy.spec()
            style == VisualStyle.SIMPLE -> fade(SIMPLE_COLOR_FADE_MS)
            liquid -> Sp.Fade.spec()
            else -> fade(COLOR_FADE_MS)
        }
        return motion(spec)
    }

    @Composable
    fun railExpandSpec(): FiniteAnimationSpec<IntSize> {
        val style = LocalVisualStyle.current
        val liquid = LocalLiquidMotion.current
        val spec: FiniteAnimationSpec<IntSize> = when {
            style == VisualStyle.SIMPLE -> fade(SIMPLE_FADE_MS)
            liquid -> Sp.Snappy.spec()
            else -> Sp.Page.spec()
        }
        return motion(spec)
    }

    @Composable
    fun overlayFadeMs(): Int =
        if (LocalVisualStyle.current == VisualStyle.SIMPLE) SIMPLE_FADE_MS else GLASS_FADE_MS

    @Composable
    fun pageTransition(): ContentTransform {
        val style = LocalVisualStyle.current
        val reduce = LocalReduceAnimation.current
        if (reduce) {
            return fadeIn(fade(0)) togetherWith fadeOut(fade(0))
        }
        return when (style) {
            VisualStyle.MATERIAL_YOU -> {
                val enter = fadeIn(fade(EXPRESSIVE_FADE_MS)) +
                    scaleIn(motion(ExpressiveSpring), initialScale = 0.98f)
                enter togetherWith fadeOut(fade(EXPRESSIVE_EXIT_MS))
            }
            VisualStyle.SIMPLE -> fadeIn(fade(SIMPLE_FADE_MS)) togetherWith fadeOut(fade(SIMPLE_EXIT_MS))
            VisualStyle.LIQUID_GLASS -> fadeIn(fade(GLASS_FADE_MS)) togetherWith fadeOut(fade(GLASS_EXIT_MS))
        }
    }

    @Composable
    fun overlayTransitionSpec(liquid: Boolean): FiniteAnimationSpec<Float> = when {
        LocalVisualStyle.current == VisualStyle.MATERIAL_YOU -> motion(ExpressiveSpring)
        LocalVisualStyle.current == VisualStyle.SIMPLE -> fade(SIMPLE_FADE_MS)
        liquid -> motion(Sp.Push.unit)
        else -> motion(Sp.Sheet.unit)
    }
}

/** Animated page background plus accent wash in Liquid glass, matching phone Scaffold. */
fun Modifier.tvPageBackdrop(): Modifier = composed {
    val background = MaterialTheme.colorScheme.background
    val washColor = accent()
    val dark = LocalIsDark.current
    val washStrength = if (LocalVisualStyle.current == VisualStyle.LIQUID_GLASS) LocalWash.current else 0f
    animatedBackground(background)
        .drawBehind { drawWash(washColor, dark, washStrength) }
}

/** Records this layer into [backdrop] when [enabled] (Liquid glass active). */
fun Modifier.tvRecordBackdrop(enabled: Boolean, backdrop: LayerBackdrop): Modifier =
    if (enabled) layerBackdrop(backdrop) else this

/** Animated entry slide/scale/fade for side panels and dialogs without delaying FocusRequester. */
fun Modifier.tvPanelArrival(): Modifier = composed {
    val reduce = LocalReduceAnimation.current
    val style = LocalVisualStyle.current
    val liquid = LocalLiquidMotion.current
    val progress = remember { Animatable(if (reduce) 1f else 0f) }
    val spec = TvStyle.overlayTransitionSpec(liquid)
    LaunchedEffect(reduce) {
        if (reduce) progress.snapTo(1f) else progress.animateTo(1f, spec)
    }
    graphicsLayer {
        val p = progress.value.coerceIn(0f, 1.15f)
        alpha = p.coerceIn(0f, 1f)
        if (!reduce) {
            when (style) {
                VisualStyle.LIQUID_GLASS -> translationX = (1f - p) * size.width * 0.14f
                VisualStyle.MATERIAL_YOU -> {
                    val scale = 0.96f + 0.04f * p
                    scaleX = scale
                    scaleY = scale
                }
                VisualStyle.SIMPLE -> Unit
            }
        }
    }
}

/** Style-aware surface for video cards, channel cards, playlist cards, rows, and state cards. */
fun Modifier.tvCardSurface(
    shape: Shape,
    focused: Boolean,
    selected: Boolean = false,
): Modifier = composed {
    val style = LocalVisualStyle.current
    val scheme = MaterialTheme.colorScheme
    val colorSpec = TvStyle.colorSpec()
    val targetBorder = when {
        focused -> accent()
        selected -> scheme.outline
        style == VisualStyle.MATERIAL_YOU -> scheme.outlineVariant
        else -> scheme.outline
    }
    val borderColor by animateColorAsState(targetBorder, colorSpec, label = "tvCardBorder")
    val borderWidth = TvStyle.focusBorderWidth(focused)
    val baseFill = tvCardFillColor(style, focused, selected)
    val animatedFill by animateColorAsState(baseFill, colorSpec, label = "tvCardFill")
    val useGlassPane = style == VisualStyle.LIQUID_GLASS && !focused && !selected
    if (useGlassPane) {
        glassPane(shape).border(borderWidth, borderColor, shape)
    } else {
        clip(shape)
            .background(animatedFill, shape)
            .border(borderWidth, borderColor, shape)
    }
}

@Composable
private fun tvCardFillColor(
    style: VisualStyle,
    focused: Boolean,
    selected: Boolean,
): Color {
    val scheme = MaterialTheme.colorScheme
    return when (style) {
        VisualStyle.MATERIAL_YOU -> when {
            focused -> scheme.secondaryContainer
            selected -> scheme.surfaceContainerHigh
            else -> scheme.surfaceContainerLow
        }
        VisualStyle.LIQUID_GLASS -> when {
            focused -> scheme.surfaceContainerHigh
            selected -> scheme.surfaceVariant.copy(alpha = 0.85f)
            else -> scheme.surfaceVariant
        }
        VisualStyle.SIMPLE -> when {
            focused -> scheme.surfaceContainerHigh
            selected -> scheme.surfaceVariant
            else -> scheme.surfaceVariant
        }
    }
}

/** Style-aware container surface for the TV side rail. */
fun Modifier.tvRailContainerSurface(shape: CornerBasedShape): Modifier = composed {
    val style = LocalVisualStyle.current
    val scheme = MaterialTheme.colorScheme
    when (style) {
        VisualStyle.LIQUID_GLASS -> glassSurface(shape)
        VisualStyle.MATERIAL_YOU -> clip(shape)
            .background(scheme.surfaceContainerLow, shape)
            .border(1.dp, scheme.outlineVariant, shape)
        VisualStyle.SIMPLE -> this
    }
}

/** Style-aware surface for an individual rail item. */
fun Modifier.tvRailItemSurface(
    shape: Shape,
    focused: Boolean,
    selected: Boolean,
): Modifier = composed {
    val style = LocalVisualStyle.current
    val scheme = MaterialTheme.colorScheme
    val colorSpec = TvStyle.colorSpec()
    val targetFill = when {
        focused && style == VisualStyle.MATERIAL_YOU -> scheme.secondaryContainer
        focused -> scheme.surfaceContainerHigh
        selected && style == VisualStyle.LIQUID_GLASS -> scheme.surface.copy(alpha = if (LocalIsDark.current) 0.36f else 0.72f)
        selected -> scheme.surfaceVariant
        else -> scheme.surface.copy(alpha = 0f)
    }
    val targetBorder = when {
        focused -> accent()
        selected && style == VisualStyle.LIQUID_GLASS -> glassEdgeColor()
        else -> scheme.surface.copy(alpha = 0f)
    }
    val fill by animateColorAsState(targetFill, colorSpec, label = "tvRailFill")
    val borderColor by animateColorAsState(targetBorder, colorSpec, label = "tvRailBorder")
    val borderWidth = if (focused) TvStyle.focusBorderWidth(true) else GLASS_EDGE_WIDTH
    clip(shape)
        .background(fill, shape)
        .border(borderWidth, borderColor, shape)
}

/** Style-aware surface for side panels and modal source panels. */
fun Modifier.tvPanelSurface(
    shape: CornerBasedShape,
    overVideo: Boolean = false,
): Modifier = composed {
    val style = LocalVisualStyle.current
    val scheme = MaterialTheme.colorScheme
    val solid = LocalReduceBlur.current
    val hasBackdrop = LocalAppBackdrop.current != null
    when {
        overVideo && style == VisualStyle.LIQUID_GLASS && !solid -> videoGlass(shape, alpha = 0.72f)
        overVideo && style == VisualStyle.LIQUID_GLASS -> clip(shape)
            .background(scheme.surface.copy(alpha = 0.94f), shape)
            .border(1.dp, scheme.outline, shape)
        !overVideo && style == VisualStyle.LIQUID_GLASS && hasBackdrop -> glassSurface(shape, panel = true)
        !overVideo && style == VisualStyle.LIQUID_GLASS -> glassPane(shape)
            .border(GLASS_EDGE_WIDTH, glassEdgeColor(), shape)
        style == VisualStyle.MATERIAL_YOU -> clip(shape)
            .background(scheme.surfaceContainerHigh, shape)
            .border(1.dp, scheme.outlineVariant, shape)
        else -> clip(shape)
            .background(scheme.surface, shape)
            .border(1.dp, scheme.outline, shape)
    }
}

/** Style-aware surface for translucent pills, badges, and captions over video frames. */
fun Modifier.tvOverlayPillSurface(
    shape: CornerBasedShape,
    focused: Boolean = false,
    alpha: Float = 0.58f,
): Modifier = composed {
    val style = LocalVisualStyle.current
    val scheme = MaterialTheme.colorScheme
    val solid = LocalReduceBlur.current
    val borderWidth = TvStyle.focusBorderWidth(focused)
    val borderColor by animateColorAsState(
        if (focused) accent() else scheme.outline.copy(alpha = 0.45f),
        TvStyle.colorSpec(),
        label = "tvOverlayBorder",
    )
    if (style == VisualStyle.LIQUID_GLASS && !solid) {
        videoGlass(shape, alpha = alpha)
            .then(if (focused) Modifier.border(borderWidth, borderColor, shape) else Modifier)
    } else {
        val fill = if (style == VisualStyle.MATERIAL_YOU) {
            scheme.surfaceContainerHigh.copy(alpha = alpha.coerceAtLeast(0.84f))
        } else {
            scheme.surfaceVariant.copy(alpha = alpha.coerceAtLeast(0.86f))
        }
        clip(shape)
            .background(fill, shape)
            .border(borderWidth, borderColor, shape)
    }
}

/** Style-aware surface for chips, section tabs, action buttons, and dialog options. */
fun Modifier.tvChipSurface(
    shape: Shape,
    focused: Boolean,
    selected: Boolean,
): Modifier = composed {
    val style = LocalVisualStyle.current
    val scheme = MaterialTheme.colorScheme
    val colorSpec = TvStyle.colorSpec()
    val targetFill = when {
        focused -> scheme.primary
        selected && style == VisualStyle.MATERIAL_YOU -> scheme.secondaryContainer
        selected -> scheme.surfaceContainerHigh
        else -> scheme.surfaceVariant
    }
    val targetBorder = when {
        focused || selected -> accent()
        style == VisualStyle.MATERIAL_YOU -> scheme.outlineVariant
        else -> scheme.outline
    }
    val fill by animateColorAsState(targetFill, colorSpec, label = "tvChipFill")
    val borderColor by animateColorAsState(targetBorder, colorSpec, label = "tvChipBorder")
    val useGlass = style == VisualStyle.LIQUID_GLASS && !focused && !selected && shape is CornerBasedShape
    val borderWidth = TvStyle.focusBorderWidth(focused)
    if (useGlass) {
        glassPane(shape).border(borderWidth, borderColor, shape)
    } else {
        clip(shape)
            .background(fill, shape)
            .border(borderWidth, borderColor, shape)
    }
}

/** Style-aware surface for TV on-screen keyboard keys. */
fun Modifier.tvKeySurface(
    shape: Shape,
    focused: Boolean,
    isAction: Boolean,
): Modifier = tvChipSurface(shape = shape, focused = focused, selected = isAction)
