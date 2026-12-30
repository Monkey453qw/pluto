package app.pluto.ui.assistant

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.pluto.ui.components.SHEET_GUTTER
import app.pluto.ui.components.SheetChoice
import app.pluto.ui.components.SheetLabel
import app.pluto.ui.components.SheetNote
import app.pluto.ui.components.SheetSwitch
import app.pluto.ui.components.quietInk
import app.pluto.ui.i18n.Text
import app.pluto.ui.screens.SettingsPage

/**
 * Settings > Pluto's AI card. Off by default; the key is sealed in the Android Keystore and only
 * ever sent to the provider picked here, never to YouTube or anywhere else.
 */
@Composable
internal fun AssistantSettings(page: SettingsPage) {
    val s = page.s
    val keys = page.graph.assistantKeys
    SheetLabel("AI assistant")
    SheetSwitch(
        "Enable AI assistant",
        s.aiEnabled,
        { on -> page.set { it.copy(aiEnabled = on) } },
        detail = "Ask about the video, search Pluto and control playback from the player.",
    )
    if (s.aiEnabled) {
        val provider = AssistantProviders.find(s.aiProvider)
        SheetChoice(
            "Provider",
            AssistantProviders.all,
            provider,
            { it.label },
            detail = "The service that answers. Bring your own key.",
        ) { picked ->
            page.set { it.copy(aiProvider = picked.label, aiModel = picked.defaultModel) }
        }
        Field(
            "Model",
            s.aiModel.ifBlank { provider.defaultModel },
            { value -> page.set { it.copy(aiModel = value) } },
            placeholder = provider.defaultModel,
        )
        var key by remember { mutableStateOf(keys.load().orEmpty()) }
        Field(
            "API key",
            key,
            { value -> key = value; keys.save(value) },
            placeholder = if (keys.hasKey()) "Saved. Paste a new key to replace it." else "Paste your API key",
            secret = true,
        )
        SheetNote("Stored encrypted on this device. It is sent only to ${provider.label}, never to YouTube. The assistant reads this video's title, description and transcript to answer.")
    }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit, placeholder: String = "", secret: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(horizontal = SHEET_GUTTER).padding(top = 8.dp, bottom = 6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = quietInk(), modifier = Modifier.padding(bottom = 5.dp))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            singleLine = true,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else KeyboardType.Text),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = quietInk())
                    inner()
                }
            },
        )
    }
}
