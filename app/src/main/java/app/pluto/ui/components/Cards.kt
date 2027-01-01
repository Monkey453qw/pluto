/*
 * Rows, cards and shelves in the manner of BitChord's Common.kt (GPL-3.0):
 * SongRow → VideoRow, ShelfCard → VideoCard/ShortCard, ShelfRow.
 */
package app.pluto.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import app.pluto.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.pluto.core.model.Channel
import app.pluto.core.model.Playlist
import app.pluto.core.model.Post
import app.pluto.core.model.Video
import app.pluto.core.likePost
import app.pluto.core.parse.Items
import app.pluto.core.votePoll
import app.pluto.ui.LocalAppState
import app.pluto.ui.haptics.Haptic
import app.pluto.ui.haptics.rememberHaptics
import app.pluto.ui.theme.CardPress
import app.pluto.ui.theme.EaseOutCubic
import app.pluto.ui.theme.GlyphPress
import app.pluto.ui.theme.LocalReduceAnimation
import app.pluto.ui.theme.OriginCapture
import app.pluto.ui.theme.TilePress
import app.pluto.util.Thumbnails
import kotlinx.coroutines.launch

/**
 * The cards' quieter line: who and when, "Channel · 2 days ago". The view count waits for
 * the watch page, except on a live stream, where how many are watching is the news.
 */
fun Video.calmLine(withChannel: Boolean = true): String = listOfNotNull(
    channel?.name?.takeIf { withChannel },
    if (isLive || publishedText == null) viewsText else publishedText,
).joinToString(" · ")

/** "Owner · Playlist · 12 videos". A mix's count text is just "Mix" again, so it's left out. */
fun playlistMeta(p: Playlist): String {
    val kind = if (p.isMix) "Mix" else "Playlist"
    return listOfNotNull(p.owner?.name, kind, p.countText?.takeUnless { it.equals(kind, ignoreCase = true) }).joinToString(" · ")
}

/** Artwork corners on cards: rounder than YouTube's, as Apple's apps round theirs. */
val CARD_CORNER = 18.dp

/** Card corner shape: Material 3 Expressive uses rounder cards. */
@Composable
fun cardShape(): androidx.compose.ui.graphics.Shape =
    RoundedCornerShape(if (app.pluto.ui.theme.LocalVisualStyle.current == app.pluto.data.VisualStyle.MATERIAL_YOU) 26.dp else CARD_CORNER)
val ROW_CORNER = 12.dp

/** The ⋮ button: a 44dp target (it sits on a card, which would take a near miss), hung into the gutter so its glyph lines up with the page edge. */
@Composable
fun MoreButton(onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    val haptics = rememberHaptics()
    Box(
        modifier.offset(x = 6.dp).size(44.dp).sheetOrigin(22.dp, MaterialTheme.colorScheme.surfaceVariant).clickable(null, GlyphPress, role = Role.Button) {
            haptics.play(Haptic.Tap)
            onClick()
        },
        contentAlignment = Alignment.Center,
    ) { Icon(OrielIcons.More, "More", tint = tint, modifier = Modifier.size(20.dp)) }
}

/** The shorts of the list a card sits in, in order: tapping one carries on through them rather than the general feed. */
val LocalShortsFeed = compositionLocalOf<List<String>> { emptyList() }

// ---- videos ------------------------------------------------------------------------------

/** The full card, in the feed's gutters. */
@Composable
fun VideoCard(video: Video, modifier: Modifier = Modifier) = FeedCard(video, CardSize.LARGE, modifier.fillMaxWidth().feedGutter())

/** A compact row: a 160dp frame beside two lines of title, channel and meta. Search results, related, playlists. */
@Composable
fun VideoRow(
    video: Video,
    modifier: Modifier = Modifier,
    index: Int? = null,
    active: Boolean = false,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    metaColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    activeTint: Color = MaterialTheme.colorScheme.primary,
    thumbWidth: Dp = 160.dp,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    longPressEnabled: Boolean = true,
) {
    val app = LocalAppState.current
    val shortsFeed = LocalShortsFeed.current
    val origin = remember { OriginCapture() }
    Row(
        modifier
            .fillMaxWidth()
            .background(if (active) activeTint.copy(alpha = 0.14f) else Color.Transparent)
            .longPressMenuClickable(
                onClick = { origin.record(); onClick?.invoke() ?: app.openVideo(video, shortsFeed = shortsFeed) },
                onLongClick = if (longPressEnabled) { { app.showMenu(video) } } else null,
                onPress = { app.press(video) },
            )
            .padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (index != null) {
            Text("$index", style = MaterialTheme.typography.labelMedium, color = metaColor, textAlign = TextAlign.Center, modifier = Modifier.width(24.dp))
            Spacer(Modifier.width(8.dp))
        }
        VideoThumbnail(video, Modifier.width(thumbWidth), corner = ROW_CORNER, widthHint = thumbWidth, origin = origin)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(video.title, style = MaterialTheme.typography.titleMedium, color = if (active) activeTint else titleColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            val meta = video.calmLine()
            if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.bodyMedium, color = metaColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) trailing() else MoreButton({ app.showMenu(video) }, tint = metaColor)
    }
}

/** A carousel card. */
@Composable
fun VideoShelfCard(video: Video, width: Dp = 220.dp) = FeedCard(video, CardSize.HALF, Modifier.width(width))

/** A Short: a poster with its title over its foot. [corner] is 0 where posters touch, in a strip or a grid. */
@Composable
fun ShortCard(video: Video, modifier: Modifier = Modifier, width: Dp? = 150.dp, corner: Dp = CARD_CORNER, aspectRatio: Float = 9f / 16f) {
    val app = LocalAppState.current
    val shortsFeed = LocalShortsFeed.current
    val origin = remember { OriginCapture() }
    origin.corner = with(androidx.compose.ui.platform.LocalDensity.current) { corner.toPx() }
    CompositionLocalProvider(LocalIndication provides TilePress) {
        Box(
            modifier
                .then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
                .longPressMenuClickable(onClick = { origin.record(); app.openShort(video, feed = shortsFeed) }, onLongClick = { app.showMenu(video) })
                .clip(RoundedCornerShape(corner)),
        ) {
            RemoteImage(Thumbnails.short(video), Modifier.fillMaxWidth().aspectRatio(aspectRatio).then(origin.modifier), RectangleShape, border = false)
            ShortCaption(video)
            HistoryRemoveBadge(video, Modifier.align(Alignment.TopEnd))
        }
    }
}

// ---- playlists, channels, posts --------------------------------------------------------

@Composable
private fun PlaylistFrame(playlist: Playlist, modifier: Modifier, corner: Dp, widthHint: Dp) {
    val video = Video(id = playlist.firstVideoId ?: "", title = "", thumbnail = playlist.thumbnail)
    Column(modifier) {
        // Two sleeves peeking above: the stack that says "more than one".
        Box(Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(3.dp).clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)))
        Spacer(Modifier.height(2.dp))
        VideoThumbnail(video.copy(durationSec = null), Modifier.fillMaxWidth(), corner = corner, widthHint = widthHint, badge = false) {
            Row(
                Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (playlist.isMix) OrielIcons.Shuffle else OrielIcons.Playlist, null, tint = Color.White, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (playlist.isMix) "Mix" else playlist.countText?.substringBefore(' ') ?: "", style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
        }
    }
}

@Composable
fun PlaylistShelfCard(playlist: Playlist, width: Dp = 220.dp) {
    val app = LocalAppState.current
    CompositionLocalProvider(LocalIndication provides TilePress) {
        Column(Modifier.width(width).longPressMenuClickable(onClick = { app.openItem(playlist) }, onLongClick = { app.showMenu(playlist) })) {
            PlaylistFrame(playlist, Modifier.fillMaxWidth(), CARD_CORNER - 2.dp, width)
            Spacer(Modifier.height(10.dp))
            Text(playlist.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(playlist.owner?.name, playlist.countText).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun PlaylistRow(
    playlist: Playlist,
    modifier: Modifier = Modifier,
    longPressEnabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    val app = LocalAppState.current
    Row(
        modifier.fillMaxWidth().longPressMenuClickable(
            onClick = { app.openItem(playlist) },
            onLongClick = if (longPressEnabled) { { app.showMenu(playlist) } } else null,
        ).padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlaylistFrame(playlist, Modifier.width(160.dp), ROW_CORNER, 160.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(playlist.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(playlistMeta(playlist), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) trailing() else MoreButton({ app.showMenu(playlist) })
    }
}

@Composable
fun ChannelRow(channel: Channel, modifier: Modifier = Modifier) {
    val app = LocalAppState.current
    val subscribed by app.graph.library.subscribedIds.collectAsState()
    Row(
        modifier.fillMaxWidth().longPressMenuClickable(onClick = { app.openChannel(channel.id) }, onLongClick = { app.showMenu(channel) })
            .padding(start = PAGE_GUTTER, end = 6.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(channel.avatar, 52.dp, name = channel.title)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(channel.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (channel.verified) VerifiedBadge()
            }
            (channel.subscribersText ?: channel.handle)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = quietInk(), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        FollowText(channel.id in subscribed) { app.toggleSubscribe(channel) }
    }
}

/** Following or not, as one word to tap. */
@Composable
fun FollowText(following: Boolean, ink: Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    Box(
        Modifier.heightIn(min = 44.dp).clickable(null, TilePress, role = Role.Button) { haptics.play(if (following) Haptic.ToggleOff else Haptic.ToggleOn); onClick() }.padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(if (following) "Following" else "Follow", style = MaterialTheme.typography.titleSmall, color = ink.copy(alpha = if (following) 0.6f else 1f)) }
}

@Composable
fun ChannelShelfCard(channel: Channel) {
    val app = LocalAppState.current
    val haptics = rememberHaptics()
    Column(Modifier.width(110.dp).clickable(null, TilePress, role = Role.Button) { haptics.play(Haptic.Tap); app.openChannel(channel.id) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Avatar(channel.avatar, 88.dp, name = channel.title)
        Spacer(Modifier.height(8.dp))
        Text(channel.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
        channel.subscribersText?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
    }
}

@Composable
fun VerifiedBadge(tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Icon(OrielIcons.Verified, "Verified", tint = tint, modifier = Modifier.padding(start = 4.dp).size(14.dp))
}

/** A community post's card. [inset] keeps it in the page's gutters; a carousel, which has its own, passes false. */
@Composable
fun PostCard(post: Post, modifier: Modifier = Modifier, inset: Boolean = true) {
    val app = LocalAppState.current
    Column(
        modifier.padding(horizontal = if (inset) PAGE_GUTTER else 0.dp, vertical = 8.dp).fillMaxWidth().clip(cardShape()).background(MaterialTheme.colorScheme.surfaceVariant).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(post.author?.avatar, 32.dp, name = post.author?.name)
            Spacer(Modifier.width(10.dp))
            Text(post.author?.name ?: "", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            post.publishedText?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Spacer(Modifier.height(10.dp))
        PostText(post.title)
        post.images.firstOrNull()?.let { url ->
            Spacer(Modifier.height(10.dp))
            RemoteImage(url, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(12.dp))
        }
        post.video?.let { v ->
            Spacer(Modifier.height(10.dp))
            val origin = remember { OriginCapture() }
            VideoThumbnail(v, Modifier.fillMaxWidth().clickable(null, CardPress) { origin.record(); app.openVideo(v) }, corner = 12.dp, origin = origin)
        }
        if (post.poll != null || post.pollChoices.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            PostPoll(post)
        }
        Spacer(Modifier.height(10.dp))
        PostActions(post)
    }
}

/** Why a poll choice cannot be voted on right now, or null when it can. */
private fun pollVoteBlocker(signedIn: Boolean, hasToken: Boolean): String? = when {
    !signedIn -> "Sign in to vote in polls."
    !hasToken -> "Couldn't vote right now."
    else -> null
}

@Composable
private fun PostPoll(post: Post) {
    val app = LocalAppState.current
    val signedIn by app.graph.account.signedIn.collectAsState()
    val scope = rememberCoroutineScope()
    var poll by remember(post.id, post.poll) { mutableStateOf(post.poll) }
    var voting by remember(post.id) { mutableStateOf(false) }
    var message by remember(post.id) { mutableStateOf<String?>(null) }

    val currentPoll = poll
    if (currentPoll == null) {
        post.pollChoices.forEach { choice ->
            Text(choice, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 3.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)).padding(horizontal = 12.dp, vertical = 9.dp))
        }
        return
    }
    val showResults = currentPoll.hasVoted
    currentPoll.choices.forEachIndexed { index, choice ->
        val ratio = if (showResults) choice.voteRatio?.coerceIn(0f, 1f) ?: 0f else 0f
        val hasToken = (if (choice.selected) choice.deselectToken else choice.selectToken) != null
        Box(
            modifier = Modifier
                .padding(vertical = 3.dp)
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                .clickable(enabled = !voting, role = Role.Button) {
                    val blocker = pollVoteBlocker(signedIn, hasToken)
                    if (blocker != null) {
                        message = blocker
                        return@clickable
                    }
                    val before = currentPoll
                    poll = Items.applyLocalPollVote(before, index)
                    voting = true
                    message = null
                    scope.launch {
                        val result = runCatching { app.graph.yt.votePoll(before, index) }
                        voting = false
                        result.onSuccess { poll = it }
                        result.onFailure {
                            poll = before
                            message = "Couldn't save your vote."
                        }
                    }
                },
        ) {
            if (ratio > 0f) {
                Box(
                    Modifier
                        .fillMaxWidth(ratio)
                        .fillMaxHeight()
                        .background(
                            if (choice.selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                        ),
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(choice.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                if (showResults && !choice.votePercentage.isNullOrBlank()) {
                    Text(
                        choice.votePercentage.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (choice.selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
    }
    currentPoll.totalVotesText?.takeIf { it.isNotBlank() }?.let { total ->
        Text(total, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    }
    message?.let { hint ->
        Text(hint, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Likes, comments and sharing on a community post; the like goes to YouTube, the rest open or share. */
@Composable
private fun PostActions(post: Post) {
    val app = LocalAppState.current
    val scope = rememberCoroutineScope()
    var liked by remember(post.id, post.liked) { mutableStateOf(post.liked) }
    val canLike = post.likeAction != null || post.unlikeAction != null
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(18.dp)) {
        Row(
            Modifier.clickable(enabled = canLike, role = Role.Button) {
                val next = !liked
                liked = next
                scope.launch {
                    val ok = runCatching { app.graph.yt.likePost(post.copy(liked = liked), next) }.isSuccess
                    if (!ok) liked = !next
                }
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (liked) OrielIcons.Liked else OrielIcons.Like, if (liked) "Unlike" else "Like",
                tint = if (liked) MaterialTheme.colorScheme.primary else quietInk(), modifier = Modifier.size(18.dp),
            )
            post.likesText?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = quietInk(), modifier = Modifier.padding(start = 5.dp)) }
        }
        Row(
            Modifier.clickable(role = Role.Button) { app.openExternally("https://www.youtube.com/post/${post.id}") },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(OrielIcons.Comments, "Comments", tint = quietInk(), modifier = Modifier.size(18.dp))
            post.commentsText?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = quietInk(), modifier = Modifier.padding(start = 5.dp)) }
        }
        Row(Modifier.clickable(role = Role.Button) { app.share(post) }, verticalAlignment = Alignment.CenterVertically) {
            Icon(OrielIcons.Share, "Share", tint = quietInk(), modifier = Modifier.size(18.dp))
            Text("Share", style = MaterialTheme.typography.labelMedium, color = quietInk(), modifier = Modifier.padding(start = 5.dp))
        }
    }
}

/**
 * A feed row's arrival and moves: new pages and fresh content fade in over the skeletons
 * rather than popping, and rows shifted by an insert glide on a spring. Removals just go.
 */
@Composable
fun LazyItemScope.feedItem(): Modifier =
    if (LocalReduceAnimation.current) Modifier
    else Modifier.animateItem(
        fadeInSpec = tween(260, easing = EaseOutCubic),
        placementSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset.VisibilityThreshold),
        fadeOutSpec = null,
    ).arrives()
