package app.pluto.ui.tv

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pluto.core.model.Comment
import app.pluto.ui.components.ActivityIndicator
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.RemoteImage
import app.pluto.ui.i18n.Text
import app.pluto.ui.player.CommentsState
import app.pluto.ui.player.WatchModel
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accent

private val CommentAvatarSize = 28.dp
private val ReplyAvatarSize = 22.dp

@Composable
internal fun TvCommentsPanel(
    watchModel: WatchModel,
    videoId: String,
    firstRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val state by watchModel.talk.state.collectAsState()
    val watchState by watchModel.state.collectAsState()

    LaunchedEffect(watchModel, videoId, watchState.page?.commentsToken) {
        watchModel.openComments()
    }

    val onRetry: () -> Unit = {
        if (state.failed) watchModel.talk.retry() else watchModel.openComments()
    }
    val emptyState = commentsStateFor(state, watchState.loading, onRetry)
    if (emptyState != null) {
        TvStateView(
            state = emptyState,
            focusRequester = firstRequester,
            fillMaxSize = false,
            modifier = modifier.fillMaxWidth().padding(top = 12.dp),
        )
        return
    }

    TvCommentsList(
        state = state,
        watchModel = watchModel,
        firstRequester = firstRequester,
        modifier = modifier,
    )
}

private fun commentsStateFor(
    state: CommentsState,
    pageLoading: Boolean,
    onRetry: () -> Unit,
): TvContentState? = when {
    state.comments.isNotEmpty() -> null
    state.loading || (pageLoading && state.error == null) -> TvContentState.Loading
    state.failed -> errorToTvContentState(state.error ?: "Couldn't load comments", onRetry)
    state.error != null -> TvContentState.Empty(state.error.orEmpty())
    else -> TvContentState.Empty("No comments yet")
}

@Composable
private fun TvCommentsList(
    state: CommentsState,
    watchModel: WatchModel,
    firstRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(state.comments, key = { _, c -> c.id }) { index, comment ->
            val repliesOpen = state.thread?.id == comment.id
            val mod = if (index == 0) Modifier.focusRequester(firstRequester) else Modifier
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TvCommentCard(
                    comment = comment,
                    repliesOpen = repliesOpen,
                    onToggleReplies = {
                        if (repliesOpen) watchModel.talk.closeReplies() else watchModel.talk.openReplies(comment)
                    },
                    onToggleLike = { watchModel.talk.toggleLike(comment) },
                    modifier = mod,
                )
                if (repliesOpen) {
                    TvCommentRepliesBlock(
                        state = state,
                        onToggleLike = { watchModel.talk.toggleLike(it) },
                        onLoadMore = { watchModel.talk.loadMoreReplies() },
                        onRetry = { watchModel.talk.openReplies(comment) },
                    )
                }
            }
        }
        if (state.continuation != null || state.loadingMore || state.moreFailed) {
            item(key = "comments-footer") {
                TvCommentsFooter(
                    loading = state.loadingMore,
                    failed = state.moreFailed,
                    onLoadMore = { watchModel.talk.loadMore() },
                )
            }
        }
    }
}

@Composable
private fun TvCommentCard(
    comment: Comment,
    repliesOpen: Boolean,
    onToggleReplies: () -> Unit,
    onToggleLike: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val primaryAction = TvCommentsLogic.resolveOkAction(comment)
    val canLike = TvCommentsLogic.canToggleLike(comment)
    val canReply = TvCommentsLogic.canExpandReplies(comment)
    val onCardClick: () -> Unit = {
        when (primaryAction) {
            TvCommentRowAction.TOGGLE_REPLIES -> onToggleReplies()
            TvCommentRowAction.TOGGLE_LIKE -> onToggleLike()
            TvCommentRowAction.NONE -> Unit
        }
    }
    val shape = TvStyle.rowShape()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .tvCardSurface(shape = shape, focused = focused, selected = repliesOpen)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onCardClick,
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TvCommentHeader(comment = comment, avatarSize = CommentAvatarSize)
        Text(
            text = comment.text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        TvCommentActionsRow(
            comment = comment,
            canLike = canLike,
            canReply = canReply,
            repliesOpen = repliesOpen,
            onToggleLike = onToggleLike,
            onToggleReplies = onToggleReplies,
        )
    }
}

@Composable
private fun TvCommentHeader(
    comment: Comment,
    avatarSize: Dp,
) {
    val badge = TvCommentsLogic.badgeLabel(comment)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RemoteImage(
            url = comment.authorAvatar,
            modifier = Modifier.size(avatarSize),
            shape = CircleShape,
            border = false,
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = comment.author,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (badge != null) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent(),
                        maxLines = 1,
                    )
                }
            }
            comment.published?.takeIf { it.isNotBlank() }?.let { whenText ->
                Text(
                    text = whenText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun TvCommentActionsRow(
    comment: Comment,
    canLike: Boolean,
    canReply: Boolean,
    repliesOpen: Boolean,
    onToggleLike: () -> Unit,
    onToggleReplies: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (canLike || !comment.likes.isNullOrBlank()) {
            TvCommentLikeChip(
                likes = comment.likes,
                liked = comment.liked,
                enabled = canLike,
                onClick = onToggleLike,
            )
        }
        if (canReply) {
            TvCommentActionChip(
                label = if (repliesOpen) "Hide replies" else "Show replies",
                count = if (repliesOpen) null else comment.replyCount.toString(),
                onClick = onToggleReplies,
            )
        }
    }
}

@Composable
private fun TvCommentLikeChip(
    likes: String?,
    liked: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val desc = if (liked) "Liked" else "Like"
    Row(
        modifier = Modifier
            .semantics { contentDescription = if (likes.isNullOrBlank()) desc else "$desc, $likes" }
            .onFocusChanged { focused = it.isFocused }
            .tvChipSurface(shape = CircleShape, focused = focused, selected = liked)
            .let { mod ->
                if (enabled) {
                    mod.clickable(
                        interactionSource = interaction,
                        indication = TilePress,
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else {
                    mod
                }
            }
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val tint = when {
            focused -> MaterialTheme.colorScheme.onPrimary
            liked -> accent()
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        Icon(
            imageVector = if (liked) OrielIcons.Liked else OrielIcons.Like,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(14.dp),
        )
        if (!likes.isNullOrBlank()) {
            Text(text = likes, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
        }
    }
}

@Composable
private fun TvCommentActionChip(
    label: String,
    count: String? = null,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val fg = if (focused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .onFocusChanged { focused = it.isFocused }
            .tvChipSurface(shape = CircleShape, focused = focused, selected = false)
            .clickable(interactionSource = interaction, indication = TilePress, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1)
        if (!count.isNullOrBlank()) {
            Spacer(Modifier.width(4.dp))
            Text(text = count, style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1)
        }
    }
}

@Composable
private fun TvCommentRepliesBlock(
    state: CommentsState,
    onToggleLike: (Comment) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        state.replies.forEach { reply ->
            TvReplyCard(reply = reply, onToggleLike = { onToggleLike(reply) })
        }
        when {
            state.loadingReplies -> Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                ActivityIndicator(size = 18.dp)
            }
            state.repliesFailed -> TvCommentActionChip(label = "Couldn't load replies", onClick = onRetry)
            state.replies.isEmpty() -> Text(
                text = "No replies",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.repliesContinuation != null -> TvCommentActionChip(label = "Load more", onClick = onLoadMore)
        }
    }
}

@Composable
private fun TvReplyCard(
    reply: Comment,
    onToggleLike: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val canLike = TvCommentsLogic.canToggleLike(reply)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .tvCardSurface(shape = TvStyle.rowShape(), focused = focused, selected = false)
            .let { mod ->
                if (canLike) {
                    mod.clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onToggleLike,
                    )
                } else {
                    mod
                }
            }
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TvCommentHeader(comment = reply, avatarSize = ReplyAvatarSize)
        Text(
            text = reply.text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (canLike || !reply.likes.isNullOrBlank()) {
            TvCommentLikeChip(likes = reply.likes, liked = reply.liked, enabled = canLike, onClick = onToggleLike)
        }
    }
}

@Composable
private fun TvCommentsFooter(
    loading: Boolean,
    failed: Boolean,
    onLoadMore: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        if (loading) {
            ActivityIndicator(size = 20.dp)
        } else {
            TvCommentActionChip(
                label = if (failed) "Try again" else "Load more",
                onClick = onLoadMore,
            )
        }
    }
}
