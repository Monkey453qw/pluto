package app.pluto.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pluto.core.model.ChatMessage
import app.pluto.ui.AppState
import app.pluto.ui.components.Avatar
import app.pluto.ui.components.NoticeBanner
import app.pluto.ui.components.SHEET_GUTTER
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accent
import kotlinx.coroutines.launch

/**
 * Newest messages sit at the bottom, as in YouTube's live-chat column.
 * The session exists only while this panel's content is composed.
 */
@Composable
internal fun LiveChat(
    app: AppState,
    videoId: String,
    token: String,
    list: LazyListState,
) {
    val model = app.watch.chat
    val chat by model.state.collectAsState()

    DisposableEffect(model, videoId, token) {
        model.start(videoId, token)
        onDispose {
            model.stop()
        }
    }

    val scope = rememberCoroutineScope()
    var keepsUp by remember(videoId, token) { mutableStateOf(true) }

    LaunchedEffect(list) {
        snapshotFlow { list.isScrollInProgress }.collect { moving ->
            if (!moving) keepsUp = !list.canScrollBackward
        }
    }

    val newest = chat.messages.firstOrNull()?.id
    LaunchedEffect(newest) {
        if (keepsUp && newest != null && !list.isScrollInProgress) {
            list.animateScrollToItem(0)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            val status = chatStatus(chat)
            if (status != null) {
                ChatStatus(
                    text = status,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                LiveChatList(app, chat, list)
            }

            if (!keepsUp && chat.messages.isNotEmpty()) {
                JumpPill(
                    text = "Newest",
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp),
                ) {
                    keepsUp = true
                    scope.launch {
                        list.animateScrollToItem(0)
                    }
                }
            }
        }

        ChatFooter(chat, model)
    }
}

private fun chatStatus(chat: LiveChatState): String? = when {
    chat.messages.isNotEmpty() -> null
    chat.loading -> "Connecting to live chat…"
    chat.failed -> "Couldn't load the live chat."
    chat.over -> "This live chat has ended."
    else -> "No messages yet."
}

@Composable
private fun LiveChatList(
    app: AppState,
    chat: LiveChatState,
    list: LazyListState,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = list,
        reverseLayout = true,
        contentPadding = PaddingValues(
            top = 12.dp,
            bottom = 14.dp,
        ),
    ) {
        items(
            items = chat.messages,
            key = ChatMessage::id,
        ) { message ->
            ChatLine(message) { channelId ->
                app.openChannel(channelId)
            }
        }
    }
}

@Composable
private fun ChatFooter(chat: LiveChatState, model: LiveChatModel) {
    if (chat.failed && chat.messages.isNotEmpty()) {
        NoticeBanner(
            text = "Live chat stopped loading.",
            action = "Try again",
            onAction = model::retry,
            modifier = Modifier.padding(bottom = 8.dp),
        )
    } else if (chat.over && chat.messages.isNotEmpty()) {
        Text(
            "The chat has ended.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(
                horizontal = SHEET_GUTTER,
                vertical = 12.dp,
            ),
        )
    } else if (chat.failed) {
        NoticeBanner(
            text = "Couldn't load the live chat.",
            action = "Try again",
            onAction = model::retry,
            modifier = Modifier.padding(bottom = 8.dp),
        )
    }
}

@Composable
private fun ChatStatus(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(24.dp),
    )
}

@Composable
private fun JumpPill(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .heightIn(min = 44.dp)
            .clickable(
                interactionSource = null,
                indication = TilePress,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .background(
                    MaterialTheme.colorScheme.onSurface,
                    CircleShape,
                )
                .padding(horizontal = 18.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun ChatLine(
    message: ChatMessage,
    onAuthor: (String) -> Unit,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val channelId = message.channelId

    val paidBackground = if (message.paid != null) {
        Modifier.background(
            accent().copy(alpha = 0.16f),
            RoundedCornerShape(16.dp),
        )
    } else {
        Modifier
    }

    Row(
        Modifier
            .padding(
                horizontal = SHEET_GUTTER - 8.dp,
                vertical = 1.dp,
            )
            .fillMaxWidth()
            .then(paidBackground)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Avatar(
            url = message.avatar,
            size = 26.dp,
            name = message.author.removePrefix("@"),
            modifier = Modifier
                .padding(top = 1.dp)
                .clickable(
                    interactionSource = null,
                    indication = TilePress,
                    enabled = channelId != null,
                    onClickLabel = "Open the channel",
                ) {
                    channelId?.let(onAuthor)
                },
        )

        Column(
            Modifier
                .padding(start = 10.dp)
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = message.author,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (message.isOwner) accent() else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )

                val role = when {
                    message.isModerator -> "Moderator"
                    message.isMember -> "Member"
                    else -> null
                }

                role?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent(),
                        modifier = Modifier.padding(start = 7.dp),
                    )
                }

                message.paid?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelLarge,
                        color = ink,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }

            if (message.text.isNotEmpty()) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = ink,
                )
            }
        }
    }
}
