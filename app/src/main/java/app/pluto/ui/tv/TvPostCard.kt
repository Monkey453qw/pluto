package app.pluto.ui.tv

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pluto.core.model.Post
import app.pluto.ui.components.Avatar
import app.pluto.ui.components.RemoteImage
import app.pluto.ui.i18n.Text
import app.pluto.ui.theme.accent

private val PostCardWidth = 300.dp

@Composable
internal fun TvPostCard(
    post: Post,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit = {},
    onMoveLeft: (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val desc = listOfNotNull(post.author?.name, post.title.takeIf { it.isNotBlank() }).joinToString(", ")
    Column(
        modifier = modifier
            .width(PostCardWidth)
            .semantics { if (desc.isNotBlank()) contentDescription = desc }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .onPreviewKeyEvent { event ->
                if (onMoveLeft != null && event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft) {
                    onMoveLeft()
                    true
                } else {
                    false
                }
            }
            .tvCardSurface(shape = TvStyle.panelShape(), focused = focused, selected = false)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Avatar(post.author?.avatar, 24.dp, name = post.author?.name)
            Text(
                text = post.author?.name.orEmpty(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            post.publishedText?.let { whenText ->
                Text(text = whenText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        Text(
            text = post.title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        post.images.firstOrNull()?.let { url ->
            RemoteImage(url = url, modifier = Modifier.fillMaxWidth().height(92.dp), shape = RoundedCornerShape(10.dp), border = false)
        }
        val pollCount = post.poll?.choices?.size ?: post.pollChoices.size
        if (pollCount > 0) {
            Text(text = "Poll", style = MaterialTheme.typography.labelSmall, color = accent())
        }
    }
}
