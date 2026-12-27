package app.pluto.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.pluto.playback.QualitySwitchStatus
import app.pluto.ui.components.ActivityIndicator

/** Buffering stays visible over the picture even when the controls are hidden. */
@Composable
internal fun HiddenBufferingSpinner(visible: Boolean, modifier: Modifier = Modifier) {
    val switching by QualitySwitchStatus.switchingTo.collectAsState()
    if (!visible && switching == null) return
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (visible) ActivityIndicator(size = 40.dp, color = Color.White)
        QualitySwitchNotice(switching)
    }
}
