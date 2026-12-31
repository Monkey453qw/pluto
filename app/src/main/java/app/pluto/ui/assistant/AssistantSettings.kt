package app.pluto.ui.assistant

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.OrielSheet
import app.pluto.ui.components.SHEET_GUTTER
import app.pluto.ui.components.SheetChoice
import app.pluto.ui.components.SheetLabel
import app.pluto.ui.components.SheetNote
import app.pluto.ui.components.SheetRow
import app.pluto.ui.components.SheetSwitch
import app.pluto.ui.components.SheetTitle
import app.pluto.ui.components.quietInk
import app.pluto.ui.i18n.AppLocale
import app.pluto.ui.i18n.Text
import app.pluto.ui.screens.SettingsPage
import kotlinx.coroutines.delay

/**
 * Settings > AI assistant. Off by default; the key is sealed in the Android Keystore and only ever
 * sent to the provider picked here, never to YouTube or anywhere else. The fastest model is picked
 * when the key is saved, and any model the key can use can be chosen from a sheet.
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
        detail = "Ask questions about the video. It only answers with text.",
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
        var key by remember { mutableStateOf(keys.load().orEmpty()) }
        var routing by remember { mutableStateOf<String?>(null) }
        var reroute by remember { mutableIntStateOf(0) }
        var picking by remember { mutableStateOf(false) }
        LaunchedEffect(provider.label, key, reroute) {
            if (key.trim().length < 16) {
                routing = null
                return@LaunchedEffect
            }
            delay(700)
            routing = "Choosing the fastest model…"
            val picked = AssistantRouter.fastest(provider, key.trim())
            if (picked != null) {
                page.set { it.copy(aiModel = picked) }
                routing = AppLocale.format("Fastest model: {model}", "model" to picked)
            } else {
                routing = AppLocale.format("Could not check models. Using {model}.", "model" to provider.defaultModel)
            }
        }
        Field(
            "API key",
            key,
            { value -> key = value; keys.save(value) },
            placeholder = if (keys.hasKey()) "Saved. Paste a new key to replace it." else "Paste your API key",
            secret = true,
        )
        val currentModel = s.aiModel.trim().ifBlank { provider.defaultModel }
        SheetRow(
            "Model",
            { picking = true },
            detail = currentModel,
        )
        routing?.let { SheetNote(it) }
        if (picking) {
            ModelPickerSheet(
                provider = provider,
                key = key.trim(),
                current = currentModel,
                onDismiss = { picking = false },
                onPick = { model ->
                    page.set { it.copy(aiModel = model) }
                    routing = AppLocale.format("Model: {model}", "model" to model)
                    picking = false
                },
                onFastest = {
                    picking = false
                    reroute++
                },
            )
        }
        SheetNote(
            AppLocale.format("The key is stored encrypted on this device and sent only to {provider}, never to YouTube.", "provider" to provider.label) +
                " " + AppLocale.text("The assistant reads this video's title, description and transcript to answer."),
        )
    }
}

/** A sheet in Pluto's own style with the provider's live model list, fastest-looking first. */
@Composable
private fun ModelPickerSheet(
    provider: AssistantProvider,
    key: String,
    current: String,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
    onFastest: () -> Unit,
) {
    var loading by remember { mutableStateOf(true) }
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(provider.label, key) {
        val list = if (key.length < 16) emptyList() else AssistantRouter.models(provider, key)
        models = list
        failed = list.isEmpty()
        loading = false
    }
    OrielSheet(onDismiss) {
        SheetTitle("Choose model")
        if (key.length < 16) {
            SheetNote(AppLocale.format("Add your API key first to see the models {provider} offers.", "provider" to provider.label))
        } else {
            SheetRow("Fastest for me", onFastest, detail = "Test the quick models and pick the fastest")
            when {
                loading -> SheetNote("Loading models…")
                failed -> SheetNote(AppLocale.format("Could not load the {provider} model list. Check your key and connection.", "provider" to provider.label))
                else -> models.forEach { model ->
                    SheetRow(
                        model,
                        { onPick(model) },
                        line = model != models.last(),
                        trailing = if (model == current) {
                            ({ Icon(OrielIcons.Check, "Chosen", Modifier.size(18.dp)) })
                        } else {
                            null
                        },
                    )
                }
            }
        }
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
