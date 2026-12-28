package app.pluto.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.pluto.BuildConfig
import app.pluto.data.VisualStyle
import app.pluto.ui.AppState
import app.pluto.ui.components.LocalSheetClose
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.OrielSheet
import app.pluto.ui.components.SheetActions
import app.pluto.ui.components.SheetNote
import app.pluto.ui.components.SheetRow
import app.pluto.ui.components.SheetTitle

/** The version that introduced effect styles: the picker shows once for anyone on an older install. */
object VisualStylePrompt {
    const val INTRODUCED_VERSION_CODE = 38
}

/** The one-time picker shown after the quick tour, and once for people updating to this version. */
@Composable
internal fun VisualStyleSheet(app: AppState) {
    val finish = {
        app.graph.settings.update { it.copy(stylePromptVersionCode = BuildConfig.VERSION_CODE) }
        app.stylePick = false
    }
    OrielSheet(finish) {
        val close = LocalSheetClose.current
        val s = app.graph.settings.current
        SheetTitle("How should Pluto look?")
        VisualStyle.entries.forEachIndexed { i, style ->
            SheetRow(
                style.label,
                {
                    app.graph.settings.update { it.copy(visualStyle = style) }
                    app.restartDismissed = null
                },
                detail = style.detail,
                line = i > 0,
                trailing = if (style == s.visualStyle) ({ Icon(OrielIcons.Check, "Chosen", Modifier.size(18.dp)) }) else null,
            )
        }
        SheetActions(listOf("Done" to { close { finish() } }))
        SheetNote("Layout and type stay the same. You can change this later in Settings \u203a Appearance.", Modifier.padding(bottom = 6.dp))
    }
}

/** One line on what each effect does, so the choice is clear without previews. */
internal val VisualStyle.detail: String
    get() = when (this) {
        VisualStyle.LIQUID_GLASS -> "Glass that blurs what is behind it"
        VisualStyle.MATERIAL_YOU -> "Flat colour surfaces, from a colour you pick"
        VisualStyle.SIMPLE -> "Plain solid surfaces, no blur or glow"
    }
