package app.pluto.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.pluto.ui.components.ActivityIndicator

/** Buffering stays visible over the picture even when the controls are hidden. */
@Composable
internal fun HiddenBufferingSpinner(visible: Boolean, modifier: Modifier = Modifier) {
    if (!visible) return
    Box(modifier, contentAlignment = Alignment.Center) {
        ActivityIndicator(size = 40.dp, color = Color.White)
    }
}
