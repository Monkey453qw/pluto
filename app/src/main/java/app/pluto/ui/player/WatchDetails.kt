package app.pluto.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import app.pluto.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import app.pluto.download.DownloadStatus
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pluto.ui.LocalAppState
import app.pluto.core.model.Channel
import app.pluto.core.model.Video
import app.pluto.core.model.WatchPage
import app.pluto.ui.AppState
import app.pluto.ui.components.ActionsDock
import app.pluto.ui.components.Avatar
import app.pluto.ui.components.DockAction
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.PAGE_GUTTER
import app.pluto.ui.components.SkeletonLine
import app.pluto.ui.components.SubscribePill
import app.pluto.ui.components.VerifiedBadge
import app.pluto.ui.assistant.PlutoAssistantGlyph
import app.pluto.ui.theme.ArtworkPalette
import app.pluto.ui.theme.CardPress
import app.pluto.util.Format

@Composable
internal fun TitleBlock(video: Video, palette: ArtworkPalette) {
    val app = LocalAppState.current
    Row(Modifier.fillMaxWidth().padding(horizontal = PAGE_GUTTER).padding(top = 16.dp, bottom = 6.dp)) {
        if (video.title.isNotEmpty()) {
            Text(
                video.title, style = MaterialTheme.typography.headlineMedium.copy(lineBreak = LineBreak.Heading), color = palette.onBackground, maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
        } else {
            Box(Modifier.weight(1f)) { SkeletonLine(0.8f, height = 22.dp) }
        }
        Spacer(Modifier.width(10.dp))
        WatchDownloadButton(app, video, palette)
    }
}

/** The download control on the watch page: a ring shows progress, a tap pauses or resumes a running download. */
@Composable
private fun WatchDownloadButton(app: AppState, video: Video, palette: ArtworkPalette) {
    val status = app.graph.downloads.statuses.collectAsState().value[video.id]
    val state = status?.state
    val busy = state == DownloadStatus.State.QUEUED || state == DownloadStatus.State.RUNNING || state == DownloadStatus.State.PAUSED || state == DownloadStatus.State.SAVING
    val progress = (status?.progress ?: 0).coerceIn(0, 100)
    val ringColor = palette.onBackground
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(palette.onBackground.copy(alpha = 0.08f))
            .clickable {
                when (state) {
                    DownloadStatus.State.RUNNING, DownloadStatus.State.QUEUED -> app.graph.downloads.pause(video.id)
                    DownloadStatus.State.PAUSED -> app.graph.downloads.resume(video.id)
                    else -> app.downloadTarget = video
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (busy) {
            Canvas(Modifier.size(44.dp)) {
                val stroke = 2.5.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(ringColor.copy(alpha = 0.18f), 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                drawArc(ringColor, -90f, 360f * (progress / 100f), false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            }
        }
        Icon(
            if (state == DownloadStatus.State.RUNNING || state == DownloadStatus.State.QUEUED) OrielIcons.Pause else OrielIcons.Download,
            if (state == DownloadStatus.State.PAUSED) "Resume download" else if (busy) "Pause download" else "Download",
            tint = palette.onBackground,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** The second ink on the watch page: over the picture's light a plain grey turns muddy, the page's own ink thinned doesn't. */
internal const val QUIET = 0.66f

@Composable
internal fun ChannelLine(app: AppState, video: Video, subscribers: String?, palette: ArtworkPalette, inset: androidx.compose.ui.unit.Dp = PAGE_GUTTER) {
    val channel = video.channel ?: return
    val subscribed by app.graph.library.subscribedIds.collectAsState()
    Row(
        Modifier.padding(horizontal = inset, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(palette.onBackground.copy(alpha = 0.06f))
            .border(0.5.dp, palette.onBackground.copy(alpha = 0.09f), RoundedCornerShape(20.dp))
            .clickable(enabled = channel.id != null) { app.openChannel(channel.id!!) }.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(channel.avatar, 38.dp, name = channel.name)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(channel.name, style = MaterialTheme.typography.titleMedium, color = palette.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (channel.verified) VerifiedBadge(palette.onBackgroundVariant)
            }
            subscribers?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = palette.onBackground.copy(alpha = QUIET), maxLines = 1) }
        }
        channel.id?.let { id -> SubscribePill(id in subscribed, onClick = { app.toggleSubscribe(Channel(id, channel.name, channel.avatar, verified = channel.verified)) }) }
    }
}

/** What can be done with the video playing, and its comments. */
@Composable
internal fun WatchDock(
    app: AppState,
    video: Video,
    state: WatchState,
    modifier: Modifier,
    onComments: () -> Unit,
    onChat: () -> Unit = {},
) {
    val liked = video.id in app.graph.library.likedIds.collectAsState().value
    val disliked = video.id in app.graph.library.dislikedIds.collectAsState().value
    val settings by app.graph.settings.state.collectAsState()
    val actions = app.graph.actions
    val dock = mutableListOf(
        DockAction(OrielIcons.Like, "Like", state.page?.likeCount ?: state.votes?.likes?.let(Format::compact), liked, OrielIcons.Liked) { actions.toggleLike(video) },
        DockAction(OrielIcons.Dislike, "Dislike", state.votes?.dislikes?.let(Format::compact), disliked, OrielIcons.Disliked) { actions.toggleDislike(video) },
    )
    when {
        // Live videos keep only their live chat; the assistant never sits beside a live stream.
        video.isLive -> dock += DockAction(OrielIcons.LiveChat, "Live chat", enabled = state.page?.chatToken != null, onClick = onChat)
        settings.aiEnabled -> dock += DockAction(PlutoAssistantGlyph, "AI assistant", onClick = onChat)
    }
    dock += DockAction(OrielIcons.Save, "Save") { app.saveTarget = video }
    dock += DockAction(OrielIcons.Share, "Share") { app.share(video) }
    ActionsDock(
        dock,
        DockAction(OrielIcons.Comments, "Comments", state.page?.commentsCount, enabled = state.page?.hasComments == true, onClick = onComments),
        modifier,
    )
}

internal val WatchPage.hasComments: Boolean get() = commentsToken != null || commentsCount != null

/** What someone said of it, as they'd say it: their picture and a bubble. Tap for all of it. */
@Composable
internal fun CommentsTeaser(page: WatchPage, palette: ArtworkPalette, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val teaser = page.commentTeaser ?: return
    Row(
        Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp).fillMaxWidth().clickable(null, CardPress, onClickLabel = "Open the comments", onClick = onClick),
        verticalAlignment = Alignment.Bottom,
    ) {
        Avatar(page.commentTeaserAvatar, 30.dp)
        Spacer(Modifier.width(8.dp))
        Column(modifier.clip(Bubble).background(palette.onBackground.copy(alpha = 0.09f)).padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(teaser, style = MaterialTheme.typography.bodyMedium, color = palette.onBackground, maxLines = 3, overflow = TextOverflow.Ellipsis)
            page.commentsCount?.let {
                Text("$it comments", style = MaterialTheme.typography.labelMedium, color = palette.onBackground.copy(alpha = QUIET), modifier = Modifier.padding(top = 5.dp))
            }
        }
    }
}

private val Bubble = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 5.dp)
