package app.pluto.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.pluto.core.model.Post
import app.pluto.core.postComments
import app.pluto.ui.LocalAppState
import app.pluto.ui.LocalWindowLayout
import app.pluto.ui.components.Avatar
import app.pluto.ui.components.ExpandableText
import app.pluto.ui.components.FloatingTopBar
import app.pluto.ui.components.MessageState
import app.pluto.ui.components.PAGE_GUTTER
import app.pluto.ui.components.PostActions
import app.pluto.ui.components.PostPoll
import app.pluto.ui.components.RemoteImage
import app.pluto.ui.components.VideoThumbnail
import app.pluto.ui.i18n.Text
import app.pluto.ui.player.CommentList
import app.pluto.ui.player.CommentsModel
import app.pluto.util.AppJson

/**
 * A community post's own page: the post, its picture, poll and likes, then its comments, kept
 * in the app instead of handing it to YouTube. [payload] is the tapped post, encoded.
 */
@Composable
fun PostScreen(postId: String, payload: String) {
    val app = LocalAppState.current
    val post = remember(postId, payload) { decodePost(payload) }
    Column(Modifier.fillMaxSize()) {
        FloatingTopBar(onBack = app::back, title = post?.author?.name, showTitle = true)
        if (post == null) MessageState("Couldn't open this post.") else PostBody(post)
    }
}

/** The tapped post, or null when what came through the page's arguments can't be read. */
internal fun decodePost(payload: String): Post? =
    runCatching { AppJson.decodeFromString(Post.serializer(), payload) }.getOrNull()

@Composable
private fun PostBody(post: Post) {
    val app = LocalAppState.current
    val scope = rememberCoroutineScope()
    // A post's comments carry no token of their own: the model is given the post to load them from.
    val model = remember(post.id) { CommentsModel(app.graph.yt, scope) { app.graph.yt.postComments(post) } }
    val list = rememberPageState()
    LaunchedEffect(post.id) { model.reload() }
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = LocalWindowLayout.current.height * POST_HEAD_SHARE)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
        ) {
            PostHead(post)
        }
        CommentsHeading(post)
        CommentList(app, model, list, post.author?.name)
    }
}

@Composable
private fun PostHead(post: Post) {
    val app = LocalAppState.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Avatar(post.author?.avatar, 38.dp, name = post.author?.name)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(post.author?.name ?: "", style = MaterialTheme.typography.titleSmall)
            post.publishedText?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    ExpandableText(post.title, Modifier.fillMaxWidth(), collapsedLines = 6)
    post.images.firstOrNull()?.let { url ->
        Spacer(Modifier.height(10.dp))
        RemoteImage(url, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(12.dp))
    }
    post.video?.let { video ->
        Spacer(Modifier.height(10.dp))
        VideoThumbnail(
            video,
            Modifier.fillMaxWidth().clickable(role = Role.Button) { app.openVideo(video) },
            corner = 12.dp,
        )
    }
    if (post.poll != null || post.pollChoices.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        PostPoll(post)
    }
    Spacer(Modifier.height(10.dp))
    PostActions(post)
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun CommentsHeading(post: Post) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = PAGE_GUTTER).padding(top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Comments", style = MaterialTheme.typography.titleSmall)
        post.commentsText?.takeIf { it.isNotBlank() }?.let { count ->
            Text(
                count,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

/** How much of the page the post itself may take before its own part scrolls: the comments keep the rest. */
private const val POST_HEAD_SHARE = 0.55f
