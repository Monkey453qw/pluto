package app.pluto.ui.player

import androidx.compose.ui.graphics.vector.ImageVector
import app.pluto.data.PlayerButton
import app.pluto.ui.components.Glyphs
import app.pluto.ui.components.OrielIcons

/** The glyph a configurable player button shows. */
internal fun buttonIcon(button: PlayerButton): ImageVector = when (button) {
    PlayerButton.SPEED -> OrielIcons.Speed
    PlayerButton.QUALITY -> OrielIcons.Quality
    PlayerButton.CAPTIONS -> OrielIcons.Captions
    PlayerButton.LOOP -> Glyphs.LoopOne
    PlayerButton.PIP -> OrielIcons.Pip
    PlayerButton.AUDIO_ONLY -> OrielIcons.AudioOnly
    PlayerButton.LOCK -> Glyphs.LineLock
    PlayerButton.CHAPTERS -> OrielIcons.Chapters
    PlayerButton.COPY_LINK -> OrielIcons.Link
    PlayerButton.SETTINGS -> OrielIcons.Settings
}

/** "1.25×", "2×": the labels used for hold speed and the compact speed pill. */
internal fun speedNumber(speed: Float): String = if (speed % 1f == 0f) "${speed.toInt()}×" else "${speed}×"
