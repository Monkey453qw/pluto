package com.nuvio.app.features.addons

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.window.DialogProperties
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtonStyle
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.nuvio

@Composable
internal fun BundledAddonsConsentDialog() {
    val tokens = MaterialTheme.nuvio
    DialogSurface(
        onDismissRequest = {},
        title = "Use pre-installed plugins?",
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Text(
            text = "These are the Movies and TV plugins that come with the app. They are third parties. You can change this later in Movies addons.",
            style = MaterialTheme.typography.bodyLarge,
            color = tokens.colors.textMuted,
        )
        DialogButtons {
            DialogButton(
                text = "No",
                onClick = { BundledAddonConsent.answer(false) },
            )
            DialogButton(
                text = "Yes",
                onClick = { BundledAddonConsent.answer(true) },
                style = DialogButtonStyle.Primary,
            )
        }
    }
}
