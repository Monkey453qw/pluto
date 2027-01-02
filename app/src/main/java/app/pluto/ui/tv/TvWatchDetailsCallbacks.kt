package app.pluto.ui.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pluto.AppGraph
import app.pluto.core.model.Channel
import app.pluto.core.model.Video
import app.pluto.ui.components.Avatar
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.VerifiedBadge
import app.pluto.ui.i18n.Text
import app.pluto.ui.player.WatchState
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accent
import app.pluto.util.Format

internal data class TvWatchDetailsCallbacks(
    val onOpenComments: () -> Unit,
    val onOpenChat: (() -> Unit)?,
    val onOpenSettings: () -> Unit,
)

@Composable
internal fun TvWatchDetailsSection(
    graph: AppGraph,
    video: Video,
    watchState: WatchState,
    callbacks: TvWatchDetailsCallbacks,
    modifier: Modifier = Modifier,
) {
    val page = watchState.page
    val subscribedIds by graph.library.subscribedIds.collectAsState()
    val likedIds by graph.library.likedIds.collectAsState()
    val dislikedIds by graph.library.dislikedIds.collectAsState()
    val watchLaterIds by graph.library.watchLaterIds.collectAsState()
    val clipboard = LocalClipboardManager.current
    var descExpanded by remember(video.id) { mutableStateOf(false) }
    var statusMessage by remember(video.id) { mutableStateOf<String?>(null) }

    val channel = video.channel
    val isFollowing = channel?.id?.let { it in subscribedIds } == true
    val liked = video.id in likedIds
    val disliked = video.id in dislikedIds
    val saved = video.id in watchLaterIds
    val likeCount = page?.likeCount ?: watchState.votes?.likes?.let(Format::compact)
    val dislikeCount = watchState.votes?.dislikes?.let(Format::compact)
    val metaLine = remember(page, video) { TvWatchLogic.viewsAndDateLine(page, video) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = video.title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        if (channel != null) {
            TvWatchChannelRow(
                channelName = channel.name,
                avatar = channel.avatar,
                verified = channel.verified,
                subscribers = page?.subscribersText,
                following = isFollowing,
                canFollow = channel.id != null,
                onToggleFollow = {
                    val id = channel.id ?: return@TvWatchChannelRow
                    graph.actions.toggleSubscribed(
                        Channel(id = id, title = channel.name, avatar = channel.avatar, verified = channel.verified),
                    )
                },
            )
        }
        if (metaLine != null) {
            Text(
                text = metaLine,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        page?.description?.takeIf { it.isNotBlank() }?.let { desc ->
            TvWatchDescriptionBlock(
                text = desc,
                expanded = descExpanded,
                onToggle = { descExpanded = !descExpanded },
            )
        }
        TvWatchActionRow(
            liked = liked,
            likeCount = likeCount,
            disliked = disliked,
            dislikeCount = dislikeCount,
            saved = saved,
            commentsCount = page?.commentsCount,
            onLike = { graph.actions.toggleLike(video) },
            onDislike = { graph.actions.toggleDislike(video) },
            onSave = {
                val added = graph.actions.toggleWatchLater(video)
                statusMessage = if (added) "Saved to Watch later" else "Removed from Watch later"
            },
            onShare = {
                clipboard.setText(AnnotatedString(TvWatchLogic.watchUrl(video.id)))
                statusMessage = "Link copied"
            },
            onComments = callbacks.onOpenComments,
            onChat = callbacks.onOpenChat,
            onSettings = callbacks.onOpenSettings,
        )
        statusMessage?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.labelMedium,
                color = accent(),
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun TvWatchChannelRow(
    channelName: String,
    avatar: String?,
    verified: Boolean,
    subscribers: String?,
    following: Boolean,
    canFollow: Boolean,
    onToggleFollow: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tvCardSurface(shape = TvStyle.rowShape(), focused = false, selected = false)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Avatar(avatar, 40.dp, name = channelName)
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = channelName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (verified) VerifiedBadge(MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!subscribers.isNullOrBlank()) {
                Text(
                    text = subscribers,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        if (canFollow) {
            TvWatchFollowButton(following = following, onClick = onToggleFollow)
        }
    }
}

@Composable
private fun TvWatchFollowButton(
    following: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val label = if (following) "Following" else "Follow"
    val targetText = when {
        focused -> MaterialTheme.colorScheme.onPrimary
        following -> accent()
        else -> MaterialTheme.colorScheme.onSurface
    }
    val textColor by animateColorAsState(targetText, TvStyle.colorSpec(), label = "tvFollowFg")

    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = textColor,
        maxLines = 1,
        modifier = Modifier
            .semantics { contentDescription = label }
            .onFocusChanged { focused = it.isFocused }
            .tvChipSurface(shape = CircleShape, focused = focused, selected = following)
            .clickable(interactionSource = interaction, indication = TilePress, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp),
    )
}

@Composable
private fun TvWatchDescriptionBlock(
    text: String,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .tvCardSurface(shape = TvStyle.rowShape(), focused = focused, selected = expanded)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onToggle,
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = if (expanded) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = if (expanded) "Show less" else "Show more",
            style = MaterialTheme.typography.labelMedium,
            color = accent(),
        )
    }
}

@Composable
private fun TvWatchActionRow(
    liked: Boolean,
    likeCount: String?,
    disliked: Boolean,
    dislikeCount: String?,
    saved: Boolean,
    commentsCount: String?,
    onLike: () -> Unit,
    onDislike: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onComments: () -> Unit,
    onChat: (() -> Unit)?,
    onSettings: () -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 2.dp),
    ) {
        item(key = "act-like") {
            TvWatchActionChip(
                icon = if (liked) OrielIcons.Liked else OrielIcons.Like,
                label = likeCount ?: if (liked) "Liked" else "Like",
                contentDesc = if (liked) "Liked" else "Like",
                selected = liked,
                onClick = onLike,
            )
        }
        item(key = "act-dislike") {
            TvWatchActionChip(
                icon = if (disliked) OrielIcons.Disliked else OrielIcons.Dislike,
                label = dislikeCount ?: if (disliked) "Disliked" else "Dislike",
                contentDesc = if (disliked) "Disliked" else "Dislike",
                selected = disliked,
                onClick = onDislike,
            )
        }
        item(key = "act-save") {
            TvWatchActionChip(
                icon = OrielIcons.Save,
                label = if (saved) "Watch later" else "Save",
                contentDesc = if (saved) "Watch later" else "Save",
                selected = saved,
                onClick = onSave,
            )
        }
        item(key = "act-share") {
            TvWatchActionChip(
                icon = OrielIcons.Share,
                label = "Share",
                contentDesc = "Share",
                selected = false,
                onClick = onShare,
            )
        }
        item(key = "act-comments") {
            TvWatchActionChip(
                icon = OrielIcons.Comments,
                label = commentsCount ?: "Comments",
                contentDesc = "Comments",
                selected = false,
                onClick = onComments,
            )
        }
        if (onChat != null) {
            item(key = "act-chat") {
                TvWatchActionChip(
                    icon = OrielIcons.LiveChat,
                    label = "Live chat",
                    contentDesc = "Live chat",
                    selected = false,
                    onClick = onChat,
                )
            }
        }
        item(key = "act-settings") {
            TvWatchActionChip(
                icon = OrielIcons.Settings,
                label = "Settings",
                contentDesc = "Settings",
                selected = false,
                onClick = onSettings,
            )
        }
    }
}

@Composable
private fun TvWatchActionChip(
    icon: ImageVector,
    label: String,
    contentDesc: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val targetTint = when {
        focused -> MaterialTheme.colorScheme.onPrimary
        selected -> accent()
        else -> MaterialTheme.colorScheme.onSurface
    }
    val tint by animateColorAsState(targetTint, TvStyle.colorSpec(), label = "tvWatchActFg")

    Row(
        modifier = Modifier
            .semantics { contentDescription = contentDesc }
            .onFocusChanged { focused = it.isFocused }
            .tvChipSurface(shape = CircleShape, focused = focused, selected = selected)
            .clickable(interactionSource = interaction, indication = TilePress, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(7.dp))
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
    }
}
