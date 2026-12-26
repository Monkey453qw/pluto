package app.pluto.ui.player

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** Behind the controls: darkest where the glyphs are, the picture clearest between them. */
internal val CONTROLS_SHADE = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.55f), 0.32f to Color.Black.copy(alpha = 0.26f),
    0.6f to Color.Black.copy(alpha = 0.3f), 1f to Color.Black.copy(alpha = 0.68f),
)
