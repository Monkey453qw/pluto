package app.pluto.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pluto.ui.glass.videoGlass

/** A small glass pill while a quality switch loads in the background; taps pass through it. */
@Composable
internal fun BoxScope.QualitySwitchNotice(switching: String?) {
    AnimatedVisibility(
        switching != null,
        enter = enterMotion(fadeIn(tween(120)) + scaleIn(initialScale = 0.92f)),
        exit = exitMotion(fadeOut(tween(220))),
        modifier = Modifier.align(Alignment.TopCenter).padding(top = 18.dp),
    ) {
        Text(
            text = "Switching to ${switching.orEmpty()}",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.W600),
            color = Color.White,
            modifier = Modifier.videoGlass(RoundedCornerShape(50), 0.6f).padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}
