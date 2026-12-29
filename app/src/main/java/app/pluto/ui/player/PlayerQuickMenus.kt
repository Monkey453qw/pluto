package app.pluto.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.pluto.data.PLAYBACK_SPEEDS
import app.pluto.data.PlayerButton
import app.pluto.playback.PlayerConnection
import app.pluto.ui.AppState
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.veil
import app.pluto.ui.glass.glassSurface
import app.pluto.ui.haptics.Haptic
import app.pluto.ui.haptics.rememberHaptics
import kotlin.math.abs

/** The height now playing on Auto, read off the picture; null when a fixed height is chosen. */
@Composable
internal fun rememberPlayingHeight(connection: PlayerConnection, chosen: Int?): Int? {
    val size by connection.videoSize.collectAsState()
    if (chosen != null || !connection.currentAdaptive()) return null
    return if (size.width > 0 && size.height > 0) minOf(size.width, size.height) else null
}

private fun heightLabel(height: Int): String = if (height >= 2160) "4K" else "${height}p"

/** The label shown on the quality button and in its quick list. On Auto it names the height now playing. */
internal fun qualityButtonLabel(chosen: Int?, audioOnly: Boolean, isLive: Boolean, playing: Int? = null): String = when {
    audioOnly -> "Audio"
    isLive -> "Auto"
    chosen != null -> heightLabel(chosen)
    playing != null && playing > 0 -> "Auto · ${heightLabel(playing)}"
    else -> "Auto"
}

/** The pill's text: on Auto the height is a smaller note after it, so the pill keeps its size. */
internal fun qualityButtonText(label: String): AnnotatedString {
    val head = "Auto · "
    if (!label.startsWith(head)) return AnnotatedString(label)
    return buildAnnotatedString {
        append("Auto")
        withStyle(SpanStyle(fontSize = 10.sp, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.82f))) { append(" " + label.removePrefix(head)) }
    }
}

/** A compact list for the player's speed and quality buttons. In fullscreen it sits at the right, beside its button. */
@Composable
internal fun PlayerQuickMenu(app: AppState, menu: PlayerButton, alignEnd: Boolean = false, onDismiss: () -> Unit) {
    val connection = app.connection
    val picture = rememberPicture(app)
    val speed by connection.speed.collectAsState()
    val chosen by connection.heightOverride.collectAsState()
    val audioOnly by connection.audioOnly.collectAsState()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize()
                .clickable(remember { MutableInteractionSource() }, null, onClick = onDismiss)
                .padding(horizontal = 30.dp)
                .padding(bottom = if (alignEnd) 76.dp else 0.dp),
            contentAlignment = if (alignEnd) Alignment.BottomEnd else Alignment.Center,
        ) {
            val shape = RoundedCornerShape(26.dp)
            Column(
                Modifier.widthIn(max = 300.dp).fillMaxWidth().heightIn(max = 440.dp)
                    .glassSurface(shape, panel = true).background(veil(), shape)
                    .clickable(remember { MutableInteractionSource() }, null, onClick = {})
                    .verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            ) {
                if (menu == PlayerButton.SPEED) {
                    PLAYBACK_SPEEDS.forEach { s ->
                        QuickRow(speedNumber(s), on = abs(speed - s) < 0.01f) {
                            connection.setUserSpeed(s)
                            onDismiss()
                        }
                    }
                } else {
                    QuickRow("Auto", on = chosen == null && !audioOnly) {
                        connection.setAudioOnly(false)
                        connection.setHeight(null)
                        onDismiss()
                    }
                    picture.heights.forEach { h ->
                        QuickRow(if (h >= 2160) "4K" else "${h}p", on = chosen == h && !audioOnly) {
                            connection.setAudioOnly(false)
                            connection.setHeight(h)
                            onDismiss()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickRow(label: String, on: Boolean, onPick: () -> Unit) {
    val haptics = rememberHaptics()
    val ink = MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .selectable(on, null, null, role = Role.RadioButton) { haptics.play(Haptic.Select); onPick() }
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = ink, modifier = Modifier.weight(1f))
        if (on) {
            Spacer(Modifier.width(10.dp))
            Icon(OrielIcons.Check, "Selected", tint = ink, modifier = Modifier.size(18.dp))
        }
    }
}
