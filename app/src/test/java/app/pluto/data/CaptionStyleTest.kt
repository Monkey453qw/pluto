package app.pluto.data

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptionStyleTest {

    @Test
    fun existingInstallDefaultsPreserveOriginalCaptionAppearance() {
        val settings = SettingsState()

        assertEquals(CaptionSize.MEDIUM, settings.captionSize)
        assertEquals(CaptionLook.CLASSIC, settings.captionLook)
        assertEquals(CaptionColor.WHITE, settings.captionColor)
    }

    @Test
    fun mediumSizePreservesExistingPortraitAndFullscreenSizes() {
        assertEquals(14f, CaptionSize.MEDIUM.resolvedSp(false))
        assertEquals(19f, CaptionSize.MEDIUM.resolvedSp(true))
    }

    @Test
    fun smallAndLargeSizesAreOrdered() {
        assertTrue(
            CaptionSize.SMALL.resolvedSp(false) <
                CaptionSize.MEDIUM.resolvedSp(false),
        )

        assertTrue(
            CaptionSize.MEDIUM.resolvedSp(false) <
                CaptionSize.LARGE.resolvedSp(false),
        )
    }

    @Test
    fun classicPreservesExistingBlackPlate() {
        val appearance = captionAppearance(
            CaptionLook.CLASSIC,
            CaptionColor.WHITE,
        )

        assertEquals(Color.White, appearance.textColor)
        assertEquals(Color.Black, appearance.backgroundColor)
        assertEquals(0.66f, appearance.backgroundAlpha)
        assertFalse(appearance.outlined)
    }

    @Test
    fun softLookUsesTranslucentRaisedSurface() {
        val appearance = captionAppearance(
            CaptionLook.SOFT,
            CaptionColor.WHITE,
        )

        assertTrue(appearance.backgroundAlpha > 0f)
        assertFalse(appearance.outlined)
    }

    @Test
    fun outlineLookHasNoBackgroundPlate() {
        val appearance = captionAppearance(
            CaptionLook.OUTLINE,
            CaptionColor.WHITE,
        )

        assertEquals(0f, appearance.backgroundAlpha)
        assertTrue(appearance.outlined)
    }

    @Test
    fun selectedCaptionColorIsIndependentOfLook() {
        CaptionLook.entries.forEach { look ->
            val appearance = captionAppearance(
                look,
                CaptionColor.YELLOW,
            )

            assertEquals(
                CaptionColor.YELLOW.color,
                appearance.textColor,
            )
        }
    }

    @Test
    fun settingsCopiesRetainIndependentCaptionChoices() {
        val original = SettingsState()

        val changed = original.copy(
            captionSize = CaptionSize.LARGE,
            captionLook = CaptionLook.SOFT,
            captionColor = CaptionColor.CYAN,
        )

        assertEquals(CaptionSize.MEDIUM, original.captionSize)
        assertEquals(CaptionLook.CLASSIC, original.captionLook)
        assertEquals(CaptionColor.WHITE, original.captionColor)

        assertEquals(CaptionSize.LARGE, changed.captionSize)
        assertEquals(CaptionLook.SOFT, changed.captionLook)
        assertEquals(CaptionColor.CYAN, changed.captionColor)
    }
}
