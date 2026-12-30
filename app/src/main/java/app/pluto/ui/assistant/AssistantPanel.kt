package app.pluto.ui.assistant

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.pluto.core.model.Video
import app.pluto.ui.AppState
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.PAGE_GUTTER
import app.pluto.ui.components.quietInk
import app.pluto.ui.components.veil
import app.pluto.ui.i18n.AppLocale
import app.pluto.ui.i18n.Text
import app.pluto.ui.player.PagePanel
import app.pluto.ui.player.PanelMorph
import app.pluto.ui.player.TextTaps
import app.pluto.ui.player.LinkedText
import app.pluto.ui.screens.rememberPageState
import app.pluto.ui.theme.LocalReduceAnimation

/**
 * The assistant's page over a video. It shares the dock's live-chat slot: live videos keep their
 * live chat, everything else gets this panel when the assistant is turned on in Settings.
 */
@Composable
internal fun AssistantPanel(
    app: AppState,
    video: Video,
    open: Boolean,
    morph: PanelMorph,
    onClose: () -> Unit,
) {
    val list = rememberPageState()
    val model = remember(app) { AssistantModel(app) }
    val chat by model.state.collectAsState()
    LaunchedEffect(video.id) { model.reset(video.id) }
    LaunchedEffect(open) { if (open) app.watch.wantTranscript() }
    PagePanel("Pluto assistant", null, open, morph, list, onBack = onClose, onClose = onClose) {
        AssistantChat(app, video, model, chat, list)
    }
}

@Composable
private fun AssistantChat(app: AppState, video: Video, model: AssistantModel, chat: AssistantChatState, list: LazyListState) {
    var draft by remember(video.id) { mutableStateOf("") }
    val reduce = LocalReduceAnimation.current
    val send = {
        val text = draft.trim()
        if (text.isNotEmpty() && !chat.busy) {
            model.send(text)
            draft = ""
        }
    }
    val messages = chat.messages
    LaunchedEffect(messages.size, chat.busy) {
        if (messages.isNotEmpty()) list.animateScrollToItem(messages.lastIndex)
    }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))) {
        if (messages.isEmpty()) EmptyAssistant(video, chat.busy)
        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = PAGE_GUTTER, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(messages.size, key = { it }) { i -> Bubble(app, messages[i]) }
            if (chat.busy) item(key = "thinking") { Thinking(reduce) }
            chat.error?.let { item(key = "error") { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp)) } }
        }
        InputBar(draft, { draft = it }, send, chat.busy)
    }
}

@Composable
private fun EmptyAssistant(video: Video, busy: Boolean) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = PAGE_GUTTER).padding(top = 34.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PlutoAssistantIcon(isActive = true, isThinking = busy, size = 42.dp)
        Text(
            AppLocale.format("Ask about {title}", "title" to video.title.ifBlank { AppLocale.text("this video") }),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 14.dp),
        )
        Text(
            "I can answer questions about this video.",
            style = MaterialTheme.typography.bodyMedium, color = quietInk(),
            modifier = Modifier.padding(top = 6.dp).widthIn(max = 300.dp),
        )
    }
}

@Composable
private fun Bubble(app: AppState, message: AssistantMessage) {
    val mine = message.fromUser
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Box(
            Modifier.widthIn(max = 320.dp).clip(
                if (mine) RoundedCornerShape(18.dp, 18.dp, 5.dp, 18.dp) else RoundedCornerShape(18.dp, 18.dp, 18.dp, 5.dp),
            ).background(if (mine) MaterialTheme.colorScheme.primary else veil()).padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            if (mine) {
                Text(message.text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.surface)
            } else {
                LinkedText(
                    message.text,
                    TextTaps(
                        onTime = { app.connection.seekTo(it) },
                        onLink = { app.openExternally(it) },
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

@Composable
private fun Thinking(reduce: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        PlutoAssistantIcon(isActive = true, isThinking = !reduce, size = 22.dp)
        Text("Thinking…", style = MaterialTheme.typography.bodyMedium, color = quietInk(), modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun InputBar(draft: String, onChange: (String) -> Unit, send: () -> Unit, busy: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)
            .background(veil(), RoundedCornerShape(24.dp)).padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Box(Modifier.weight(1f).heightIn(min = 46.dp).padding(vertical = 12.dp), contentAlignment = Alignment.CenterStart) {
            if (draft.isEmpty()) Text("Ask Pluto…", style = MaterialTheme.typography.bodyLarge, color = quietInk())
            BasicTextField(
                value = draft,
                onValueChange = { onChange(it.take(600)) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                maxLines = 4,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Box(
            Modifier.size(44.dp).clip(CircleShape)
                .background(if (draft.isNotBlank() && !busy) MaterialTheme.colorScheme.primary else veil())
                .clickable(enabled = draft.isNotBlank() && !busy, role = Role.Button) { send() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                OrielIcons.Send, "Send",
                tint = if (draft.isNotBlank() && !busy) MaterialTheme.colorScheme.surface else quietInk(),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
