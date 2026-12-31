package app.pluto.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pluto.ui.LocalAppState
import app.pluto.ui.components.quietInk
import app.pluto.ui.i18n.Text
import kotlinx.coroutines.launch

/**
 * A comment's words, with a quiet Translate beneath them. The translation is fetched only when
 * asked for, kept for this comment while the panel is open, and can be swapped back for the original.
 */
@Composable
internal fun CommentText(text: String, taps: TextTaps, modifier: Modifier = Modifier) {
    val app = LocalAppState.current
    val scope = rememberCoroutineScope()
    var translated by rememberSaveable(text) { mutableStateOf<String?>(null) }
    var showOriginal by rememberSaveable(text) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 23.sp)

    LinkedText(if (!showOriginal && translated != null) translated.orEmpty() else text, taps, modifier, style = style, foldAt = 8)
    Row(Modifier.padding(top = 3.dp)) {
        val label = when {
            busy -> "Translating…"
            translated == null -> if (failed) "Try translating again" else "Translate"
            showOriginal -> "Translate"
            else -> "Show original"
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = quietInk(),
            modifier = Modifier.clickable(enabled = !busy, role = Role.Button, indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) {
                if (translated != null) {
                    showOriginal = !showOriginal
                } else {
                    busy = true
                    failed = false
                    scope.launch {
                        val target = app.graph.settings.current.appLanguage.ifBlank { "en" }
                        val result = runCatching { app.graph.translate.text(text, target) }.getOrDefault("")
                        if (result.isBlank()) failed = true else translated = result
                        busy = false
                    }
                }
            }.padding(top = 4.dp, bottom = 4.dp, end = 10.dp),
        )
    }
}
