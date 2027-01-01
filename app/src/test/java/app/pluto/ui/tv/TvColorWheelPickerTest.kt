package app.pluto.ui.tv

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.hypot

class TvColorWheelPickerTest {
    @Test fun pointFromHsvMapsAnglesAndRadius() {
        val right = TvColorWheelPickerLogic.pointFromHsv(0f, 1f)
        assertEquals(1f, right.x, 0.001f)
        assertEquals(0f, right.y, 0.001f)

        val bottom = TvColorWheelPickerLogic.pointFromHsv(90f, 0.5f)
        assertEquals(0f, bottom.x, 0.001f)
        assertEquals(0.5f, bottom.y, 0.001f)

        val center = TvColorWheelPickerLogic.pointFromHsv(210f, 0f)
        assertEquals(0f, center.x, 0.001f)
        assertEquals(0f, center.y, 0.001f)
    }

    @Test fun moveOnWheelClampsToUnitCircleAndCoversAllQuadrants() {
        val clamped = TvColorWheelPickerLogic.moveOnWheel(0.9f, 0.9f, 0.5f, 0.5f)
        assertEquals(1f, hypot(clamped.x, clamped.y), 0.001f)
        assertEquals(1f, clamped.saturation, 0.001f)
        assertEquals(45f, clamped.hue, 0.5f)

        val up = TvColorWheelPickerLogic.moveOnWheel(0f, 0f, 0f, -0.5f)
        assertEquals(270f, up.hue, 0.5f)
        assertEquals(0.5f, up.saturation, 0.001f)

        val left = TvColorWheelPickerLogic.moveOnWheel(0f, 0f, -0.5f, 0f)
        assertEquals(180f, left.hue, 0.5f)
    }

    @Test fun brightnessStepsClampBetweenZeroAndOne() {
        assertEquals(0f, TvColorWheelPickerLogic.stepBrightness(0.02f, -TV_BRIGHTNESS_STEP), 0.001f)
        assertEquals(1f, TvColorWheelPickerLogic.stepBrightness(0.98f, TV_BRIGHTNESS_STEP), 0.001f)
        assertEquals(0.55f, TvColorWheelPickerLogic.stepBrightness(0.5f, TV_BRIGHTNESS_STEP), 0.001f)
        assertEquals("0%", TvColorWheelPickerLogic.percentLabel(0f))
        assertEquals("100%", TvColorWheelPickerLogic.percentLabel(1f))
        assertEquals("50%", TvColorWheelPickerLogic.percentLabel(0.5f))
    }

    @Test fun hsvArgbAndFormatHexProduceExpectedValues() {
        val red = TvColorWheelPickerLogic.argbFromHsv(0f, 1f, 1f)
        assertEquals("#FF0000", TvColorWheelPickerLogic.formatHex(red))
        val black = TvColorWheelPickerLogic.argbFromHsv(120f, 1f, 0f)
        assertEquals("#000000", TvColorWheelPickerLogic.formatHex(black))
        val white = TvColorWheelPickerLogic.argbFromHsv(240f, 0f, 1f)
        assertEquals("#FFFFFF", TvColorWheelPickerLogic.formatHex(white))
        assertEquals("#FF0000", TvColorWheelPickerLogic.formatHex(TvColorWheelPickerLogic.argbFromHsv(360f, 1f, 1f)))
        assertEquals("#00FF00", TvColorWheelPickerLogic.formatHex(TvColorWheelPickerLogic.argbFromHsv(120f, 1f, 1f)))
        assertEquals("#0000FF", TvColorWheelPickerLogic.formatHex(TvColorWheelPickerLogic.argbFromHsv(240f, 1f, 1f)))
    }
}
