package app.pluto.ui.tv

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pluto.core.model.ChatMessage
import app.pluto.ui.components.RemoteImage
import app.pluto.ui.i18n.Text
import app.pluto.ui.player.WatchModel
import app.pluto.ui.theme.LocalReduceAnimation
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accent

private val ChatAvatarSize = 24.dp

@Composable
internal fun TvLiveChatPanel(
    watchModel: WatchModel,
    videoId: String,
    isLive: Boolean,
    chatToken: String?,
    firstRequester: FocusRequester,
    modifier: Modifier = Modifier,
    ended: Boolean = false,
) {
    val chatState by watchModel.chat.state.collectAsState()
    val polling = TvLiveChatLogic.shouldPoll(
        panelOpen = true,
        isLive = isLive,
        chatToken = chatToken,
        ended = ended,
    )

    DisposableEffect(watchModel, videoId, isLive, chatToken, ended) {
        if (polling && chatToken != null) {
            watchModel.chat.start(videoId, chatToken)
        } else {
            watchModel.chat.stop()
        }
        onDispose { watchModel.chat.stop() }
    }

    val statusState = TvLiveChatLogic.statusState(
        isLive = isLive,
        chatToken = chatToken,
        state = chatState,
        onRetry = { watchModel.chat.retry() },
        ended = ended,
    )
    if (statusState != null) {
        TvStateView(
            state = statusState,
            focusRequester = firstRequester,
            fillMaxSize = false,
            modifier = modifier.fillMaxWidth().padding(top = 12.dp),
        )
        return
    }

    val ordered = remember(chatState.messages) { TvLiveChatLogic.displayMessages(chatState.messages) }
    val listState = rememberLazyListState()
    val reduceMotion = LocalReduceAnimation.current
    var lastSeenId by remember(videoId) { mutableStateOf<String?>(null) }
    val atBottom by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total == 0 || lastVisible >= total - 2
        }
    }

    LaunchedEffect(ordered.lastOrNull()?.id) {
        val newestId = ordered.lastOrNull()?.id
        if (TvLiveChatLogic.shouldAutoScrollBottom(atBottom, lastSeenId, newestId)) {
            val target = ordered.lastIndex
            if (target >= 0) {
                if (reduceMotion) listState.scrollToItem(target) else listState.animateScrollToItem(target)
            }
        }
        lastSeenId = newestId
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(ordered, key = { _, msg -> msg.id }) { index, msg ->
                val mod = if (index == ordered.lastIndex) Modifier.focusRequester(firstRequester) else Modifier
                TvChatMessageRow(message = msg, modifier = mod)
            }
        }
        if (chatState.failed || chatState.over) {
            TvChatFooterBanner(
                failed = chatState.failed,
                onRetry = { watchModel.chat.retry() },
            )
        }
    }
}

@Composable
private fun TvChatMessageRow(
    message: ChatMessage,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val role = TvLiveChatLogic.roleLabel(message)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .tvCardSurface(shape = TvStyle.rowShape(), focused = focused, selected = message.paid != null)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = {})
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RemoteImage(
                url = message.avatar,
                modifier = Modifier.size(ChatAvatarSize),
                shape = CircleShape,
                border = false,
            )
            Text(
                text = message.author,
                style = MaterialTheme.typography.labelLarge,
                color = if (message.isOwner || message.isModerator) accent() else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (role != null) {
                Text(
                    text = role,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent(),
                    maxLines = 1,
                )
            }
            message.paid?.takeIf { it.isNotBlank() }?.let { amount ->
                Text(
                    text = amount,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
            }
        }
        if (message.text.isNotBlank()) {
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun TvChatFooterBanner(
    failed: Boolean,
    onRetry: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = if (failed) "Couldn't load the live chat." else "This live chat has ended.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (failed) {
            Text(
                text = "Try again",
                style = MaterialTheme.typography.labelSmall,
                color = if (focused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .onFocusChanged { focused = it.isFocused }
                    .tvChipSurface(shape = CircleShape, focused = focused, selected = false)
                    .clickable(interactionSource = interaction, indication = TilePress, role = Role.Button, onClick = onRetry)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
    }
}
