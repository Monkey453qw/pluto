package app.pluto.data

import androidx.compose.ui.graphics.Color
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Caption font size. Medium reproduces Pluto's existing default.
 */
@Serializable
enum class CaptionSize(val label: String, val sp: Float) {
    @SerialName("SMALL")
    SMALL("Small", 14f),

    @SerialName("MEDIUM")
    MEDIUM("Medium", 19f),

    @SerialName("LARGE")
    LARGE("Large", 23f),
}

/**
 * The backing treatment behind caption text.
 */
@Serializable
enum class CaptionLook(val label: String) {
    @SerialName("CLASSIC")
    CLASSIC("Classic"),

    @SerialName("SOFT")
    SOFT("Soft glass"),

    @SerialName("OUTLINE")
    OUTLINE("Outline"),
}

/**
 * Text color, independent of the app accent.
 */
@Serializable
enum class CaptionColor(
    val label: String,
    val argb: Long,
) {
    @SerialName("WHITE")
    WHITE("White", 0xFFFFFFFF),

    @SerialName("YELLOW")
    YELLOW("Yellow", 0xFFFFE66D),

    @SerialName("GREEN")
    GREEN("Green", 0xFF9FE8A0),

    @SerialName("CYAN")
    CYAN("Cyan", 0xFF8BE9F5);

    val color: Color
        get() = Color(argb)
}

/**
 * Resolves the caption font size for portrait and fullscreen.
 *
 * Fullscreen captions remain slightly larger, as before.
 */
internal fun CaptionSize.resolvedSp(large: Boolean): Float =
    when (this) {
        CaptionSize.SMALL -> if (large) 17f else 13f
        CaptionSize.MEDIUM -> if (large) 19f else 14f
        CaptionSize.LARGE -> if (large) 23f else 18f
    }

/**
 * Pure presentation values used by the renderer and its Settings preview.
 */
internal data class CaptionAppearance(
    val textColor: Color,
    val backgroundColor: Color,
    val backgroundAlpha: Float,
    val outlined: Boolean,
)

internal fun captionAppearance(
    look: CaptionLook,
    color: CaptionColor,
): CaptionAppearance = when (look) {
    CaptionLook.CLASSIC -> CaptionAppearance(
        textColor = color.color,
        backgroundColor = Color.Black,
        backgroundAlpha = 0.66f,
        outlined = false,
    )

    CaptionLook.SOFT -> CaptionAppearance(
        textColor = color.color,
        backgroundColor = Color(0xFF202024),
        backgroundAlpha = 0.82f,
        outlined = false,
    )

    CaptionLook.OUTLINE -> CaptionAppearance(
        textColor = color.color,
        backgroundColor = Color.Transparent,
        backgroundAlpha = 0f,
        outlined = true,
    )
}
