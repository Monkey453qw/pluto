package app.pluto.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pluto.ui.i18n.Text
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accent
import app.pluto.ui.theme.hueFromPosition
import app.pluto.ui.theme.saturationFromPosition
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

const val TV_WHEEL_STEP = 0.08f
const val TV_BRIGHTNESS_STEP = 0.05f
private val WheelSize = 260.dp
private val SliderTrackHeight = 20.dp
private val SliderThumbSize = 28.dp
private val PreviewHeight = 84.dp
private val PickerMaxWidth = 760.dp

data class TvWheelPoint(
    val x: Float,
    val y: Float,
    val hue: Float,
    val saturation: Float,
)

object TvColorWheelPickerLogic {
    fun pointFromHsv(hue: Float, saturation: Float): TvWheelPoint {
        val clampedSat = saturation.coerceIn(0f, 1f)
        val wrappedHue = ((hue % 360f) + 360f) % 360f
        val rad = Math.toRadians(wrappedHue.toDouble())
        val x = (cos(rad) * clampedSat).toFloat()
        val y = (sin(rad) * clampedSat).toFloat()
        return TvWheelPoint(x = x, y = y, hue = wrappedHue, saturation = clampedSat)
    }

    fun moveOnWheel(
        currentX: Float,
        currentY: Float,
        dx: Float,
        dy: Float,
    ): TvWheelPoint {
        var nx = currentX + dx
        var ny = currentY + dy
        val dist = hypot(nx, ny)
        if (dist > 1f) {
            nx /= dist
            ny /= dist
        }
        return TvWheelPoint(
            x = nx,
            y = ny,
            hue = hueFromPosition(nx, ny, 0f, 0f),
            saturation = saturationFromPosition(nx, ny, 0f, 0f, 1f),
        )
    }

    fun stepBrightness(current: Float, delta: Float): Float =
        (current + delta).coerceIn(0f, 1f)

    fun formatHex(argb: Int): String = String.format(
        Locale.US,
        "#%02X%02X%02X",
        (argb shr 16) and 0xFF,
        (argb shr 8) and 0xFF,
        argb and 0xFF,
    )

    /** HSV to an opaque ARGB int in plain Kotlin, so it can be tested without Android. */
    fun argbFromHsv(hue: Float, saturation: Float, value: Float): Int {
        val h = ((hue % 360f) + 360f) % 360f / 60f
        val s = saturation.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)
        val c = v * s
        val x = c * (1f - kotlin.math.abs(h % 2f - 1f))
        val m = v - c
        val rgb = when (h.toInt()) {
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            5 -> Triple(c, 0f, x)
            else -> Triple(c, x, 0f)
        }
        fun channel(offset: Float): Int = ((offset + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (channel(rgb.first) shl 16) or (channel(rgb.second) shl 8) or channel(rgb.third)
    }

    fun percentLabel(value: Float): String = "${(value.coerceIn(0f, 1f) * 100f).roundToInt()}%"
}

@Composable
fun TvColorWheelPicker(
    initialArgb: Int,
    onSave: (Int) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val initialHsv = remember(initialArgb) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initialArgb, it) }
    }
    var hue by rememberSaveable(initialArgb) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by rememberSaveable(initialArgb) { mutableFloatStateOf(initialHsv[1]) }
    var brightness by rememberSaveable(initialArgb) { mutableFloatStateOf(initialHsv[2]) }
    val point = remember(hue, saturation) { TvColorWheelPickerLogic.pointFromHsv(hue, saturation) }
    val currentArgb = TvColorWheelPickerLogic.argbFromHsv(hue, saturation, brightness)

    val wheelRequester = remember { FocusRequester() }
    val brightnessRequester = remember { FocusRequester() }
    val saveRequester = remember { FocusRequester() }
    val cancelRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { wheelRequester.requestFocus() }
    }
    BackHandler(enabled = true, onBack = onCancel)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.65f))
            .padding(horizontal = 48.dp, vertical = 27.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = PickerMaxWidth)
                .fillMaxWidth()
                .tvPanelArrival()
                .tvPanelSurface(shape = TvStyle.panelShape(), overVideo = false)
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Custom",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = TvColorWheelPickerLogic.formatHex(currentArgb),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(28.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TvColorWheel(
                    point = point,
                    value = brightness,
                    currentArgb = currentArgb,
                    onMove = { dx, dy ->
                        val next = TvColorWheelPickerLogic.moveOnWheel(point.x, point.y, dx, dy)
                        hue = next.hue
                        saturation = next.saturation
                    },
                    onConfirm = { runCatching { brightnessRequester.requestFocus() } },
                    modifier = Modifier.focusRequester(wheelRequester),
                )
                TvPickerControlsColumn(
                    hue = hue,
                    saturation = saturation,
                    brightness = brightness,
                    currentArgb = currentArgb,
                    onBrightnessStep = { delta ->
                        brightness = TvColorWheelPickerLogic.stepBrightness(brightness, delta)
                    },
                    onFocusWheel = { runCatching { wheelRequester.requestFocus() } },
                    onFocusSave = { runCatching { saveRequester.requestFocus() } },
                    onSave = { onSave(currentArgb) },
                    onCancel = onCancel,
                    requesters = TvPickerActionRequesters(brightnessRequester, saveRequester, cancelRequester),
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = "Arrows move color, OK adjusts brightness",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private data class TvPickerActionRequesters(
    val brightness: FocusRequester,
    val save: FocusRequester,
    val cancel: FocusRequester,
)

@Composable
private fun TvPickerControlsColumn(
    hue: Float,
    saturation: Float,
    brightness: Float,
    currentArgb: Int,
    onBrightnessStep: (Float) -> Unit,
    onFocusWheel: () -> Unit,
    onFocusSave: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    requesters: TvPickerActionRequesters,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        TvColorPreviewSwatch(currentArgb = currentArgb)
        TvBrightnessSlider(
            hue = hue,
            saturation = saturation,
            brightness = brightness,
            currentArgb = currentArgb,
            onStep = onBrightnessStep,
            onMoveToWheel = onFocusWheel,
            onMoveDown = onFocusSave,
            sliderRequester = requesters.brightness,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TvPickerButton(
                label = "Save",
                primary = true,
                onClick = onSave,
                onMoveUp = { runCatching { requesters.brightness.requestFocus() } },
                modifier = Modifier.weight(1f).focusRequester(requesters.save),
            )
            TvPickerButton(
                label = "Cancel",
                primary = false,
                onClick = onCancel,
                onMoveUp = { runCatching { requesters.brightness.requestFocus() } },
                modifier = Modifier.weight(1f).focusRequester(requesters.cancel),
            )
        }
    }
}

@Composable
private fun TvColorPreviewSwatch(
    currentArgb: Int,
    modifier: Modifier = Modifier,
) {
    val shape = TvStyle.rowShape()
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Preview",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(PreviewHeight)
                .clip(shape)
                .background(Color(currentArgb), shape)
                .border(1.dp, MaterialTheme.colorScheme.outline, shape)
                .semantics { contentDescription = TvColorWheelPickerLogic.formatHex(currentArgb) },
        )
    }
}

@Composable
private fun TvColorWheel(
    point: TvWheelPoint,
    value: Float,
    currentArgb: Int,
    onMove: (Float, Float) -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val borderColor by animateColorAsState(
        if (focused) accent() else MaterialTheme.colorScheme.outline,
        TvStyle.colorSpec(),
        label = "tvWheelBorder",
    )
    val borderWidth = TvStyle.focusBorderWidth(focused)
    val whiteWash = Color.hsv(0f, 0f, 1f)
    val blackWash = Color.hsv(0f, 0f, 0f)
    val hueColors = remember { (0..360 step 60).map { Color.hsv(it.toFloat() % 360f, 1f, 1f) } }

    Box(
        modifier = modifier
            .size(WheelSize + 16.dp)
            .semantics { contentDescription = TvColorWheelPickerLogic.formatHex(currentArgb) }
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionLeft -> { onMove(-TV_WHEEL_STEP, 0f); true }
                    Key.DirectionRight -> { onMove(TV_WHEEL_STEP, 0f); true }
                    Key.DirectionUp -> { onMove(0f, -TV_WHEEL_STEP); true }
                    Key.DirectionDown -> { onMove(0f, TV_WHEEL_STEP); true }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { onConfirm(); true }
                    else -> false
                }
            }
            .clip(CircleShape)
            .border(borderWidth, borderColor, CircleShape)
            .focusable()
            .padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = min(size.width, size.height) / 2f - 6.dp.toPx()
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(Brush.sweepGradient(hueColors, center), radius, center)
            drawCircle(Brush.radialGradient(listOf(whiteWash, whiteWash.copy(alpha = 0f)), center, radius), radius, center)
            if (value < 1f) drawCircle(blackWash.copy(alpha = 1f - value), radius, center)
            drawCircle(whiteWash.copy(alpha = 0.35f), radius, center, style = Stroke(1.dp.toPx()))
            val marker = Offset(center.x + point.x * radius, center.y + point.y * radius)
            drawCircle(blackWash.copy(alpha = 0.55f), 11.dp.toPx(), marker)
            drawCircle(whiteWash, 9.dp.toPx(), marker)
            drawCircle(Color(currentArgb), 6.5.dp.toPx(), marker)
        }
    }
}

@Composable
private fun TvBrightnessSlider(
    hue: Float,
    saturation: Float,
    brightness: Float,
    currentArgb: Int,
    onStep: (Float) -> Unit,
    onMoveToWheel: () -> Unit,
    onMoveDown: () -> Unit,
    sliderRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val animatedValue by animateFloatAsState(
        targetValue = brightness,
        animationSpec = TvStyle.focusScaleSpec(),
        label = "tvBrightnessPos",
    )
    val borderColor by animateColorAsState(
        if (focused) accent() else MaterialTheme.colorScheme.outline,
        TvStyle.colorSpec(),
        label = "tvBrightnessBorder",
    )
    val borderWidth = TvStyle.focusBorderWidth(focused)
    val darkEnd = Color(TvColorWheelPickerLogic.argbFromHsv(hue, saturation, 0f))
    val lightEnd = Color(TvColorWheelPickerLogic.argbFromHsv(hue, saturation, 1f))
    val ringColor = MaterialTheme.colorScheme.onBackground
    val percent = TvColorWheelPickerLogic.percentLabel(brightness)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = "Brightness", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text = percent, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(SliderThumbSize + 12.dp)
                .semantics { contentDescription = "Brightness, $percent" }
                .focusRequester(sliderRequester)
                .onFocusChanged { focused = it.isFocused }
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionLeft -> { onStep(-TV_BRIGHTNESS_STEP); true }
                        Key.DirectionRight -> { onStep(TV_BRIGHTNESS_STEP); true }
                        Key.DirectionUp, Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { onMoveToWheel(); true }
                        Key.DirectionDown -> { onMoveDown(); true }
                        else -> false
                    }
                }
                .clip(CircleShape)
                .border(borderWidth, borderColor, CircleShape)
                .focusable()
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SliderTrackHeight)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(darkEnd, lightEnd))),
            )
            val thumbOffset = (maxWidth - SliderThumbSize).coerceAtLeast(0.dp) * animatedValue.coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(SliderThumbSize)
                    .clip(CircleShape)
                    .background(Color(currentArgb), CircleShape)
                    .border(2.dp, ringColor, CircleShape),
            )
        }
    }
}

@Composable
private fun TvPickerButton(
    label: String,
    primary: Boolean,
    onClick: () -> Unit,
    onMoveUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val targetFg = if (focused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val fg by animateColorAsState(targetFg, TvStyle.colorSpec(), label = "tvPickerBtnFg")

    Box(
        modifier = modifier
            .semantics { contentDescription = label }
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                    onMoveUp()
                    true
                } else {
                    false
                }
            }
            .tvChipSurface(shape = CircleShape, focused = focused, selected = primary)
            .clickable(interactionSource = interaction, indication = TilePress, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, style = MaterialTheme.typography.titleSmall, color = fg, maxLines = 1)
    }
}
