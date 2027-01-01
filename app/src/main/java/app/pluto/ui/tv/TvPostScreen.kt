package app.pluto.ui.tv

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pluto.core.likePost
import app.pluto.core.model.Poll
import app.pluto.core.model.PollChoice
import app.pluto.core.model.Post
import app.pluto.core.model.Video
import app.pluto.core.postComments
import app.pluto.core.votePoll
import app.pluto.graph
import app.pluto.ui.components.Avatar
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.RemoteImage
import app.pluto.ui.i18n.Text
import app.pluto.ui.player.CommentsModel
import app.pluto.ui.player.CommentsState
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val PostCommentsWidth = 380.dp
private val PollChoiceShape = RoundedCornerShape(10.dp)

@Composable
fun TvPostPane(
    post: Post,
    shouldEnterContent: Boolean,
    onEnterConsumed: () -> Unit,
    onContentFocused: () -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
    modifier: Modifier = Modifier,
) {
    val graph = LocalContext.current.graph
    val scope = rememberCoroutineScope()
    val firstRequester = remember { FocusRequester() }
    val commentsRequester = remember { FocusRequester() }
    val talk = remember(post.id) { CommentsModel(graph.yt, scope) }
    var commentsState by remember(post.id) { mutableStateOf(CommentsState(loading = true)) }
    val talkState by talk.state.collectAsState()
    var reloadKey by remember(post.id) { mutableStateOf(0) }

    LaunchedEffect(post.id, reloadKey) {
        commentsState = CommentsState(loading = true)
        val page = withContext(Dispatchers.IO) { runCatching { graph.yt.postComments(post) }.getOrNull() }
        if (page == null) {
            commentsState = CommentsState(loading = false, failed = true, error = "Couldn't load comments")
            talk.clear(commentsState)
        } else {
            val loaded = CommentsState(
                page = page,
                comments = page.comments,
                continuation = page.continuation,
                sort = page.sort,
                error = page.disabledReason,
            )
            commentsState = loaded
            talk.clear(loaded)
        }
    }
    LaunchedEffect(shouldEnterContent) {
        if (!shouldEnterContent) return@LaunchedEffect
        withFrameNanos { }
        runCatching { firstRequester.requestFocus() }
        onEnterConsumed()
    }

    val talkHasContent = talkState.page != null || talkState.comments.isNotEmpty() || talkState.failed
    val shownComments = if (talkHasContent || talkState.error != null) talkState else commentsState
    Row(
        modifier = modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        TvPostBodyColumn(
            post = post,
            firstRequester = firstRequester,
            onContentFocused = onContentFocused,
            onMoveLeftToRail = onMoveLeftToRail,
            onVideoClick = onVideoClick,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        Column(
            modifier = Modifier
                .width(PostCommentsWidth)
                .fillMaxHeight()
                .tvPanelSurface(shape = TvStyle.panelShape(), overVideo = false)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Comments",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            val empty = commentsStateFor(shownComments, pageLoading = shownComments.loading) { reloadKey++ }
            if (empty != null) {
                TvStateView(
                    state = empty,
                    focusRequester = commentsRequester,
                    onFocused = onContentFocused,
                    fillMaxSize = false,
                )
            } else {
                TvCommentsList(
                    state = shownComments,
                    talk = talk,
                    firstRequester = commentsRequester,
                )
            }
        }
    }
}

@Composable
private fun TvPostBodyColumn(
    post: Post,
    firstRequester: FocusRequester,
    onContentFocused: () -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
    modifier: Modifier = Modifier,
) {
    val graph = LocalContext.current.graph
    val signedIn by graph.account.signedIn.collectAsState()
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var liked by remember(post.id, post.liked) { mutableStateOf(post.liked) }
    var statusMessage by remember(post.id) { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "post-header") {
            TvPostAuthorHeader(post = post)
        }
        if (post.title.isNotBlank()) {
            item(key = "post-text") {
                Text(
                    text = post.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
        post.images.firstOrNull()?.let { url ->
            item(key = "post-image") {
                RemoteImage(
                    url = url,
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                    shape = TvStyle.panelShape(),
                )
            }
        }
        post.video?.let { video ->
            item(key = "post-video") {
                TvVideoCard(
                    video = video,
                    onClick = { onVideoClick(video) },
                    modifier = Modifier.focusRequester(firstRequester),
                    onFocused = onContentFocused,
                    onMoveLeft = onMoveLeftToRail,
                )
            }
        }
        val poll = post.poll
        if (poll != null || post.pollChoices.isNotEmpty()) {
            item(key = "post-poll") {
                TvPostPollSection(
                    postId = post.id,
                    initialPoll = poll,
                    fallbackChoices = post.pollChoices,
                    signedIn = signedIn,
                    firstRequester = if (post.video == null) firstRequester else null,
                    onFocused = onContentFocused,
                    onMoveLeft = onMoveLeftToRail,
                    onVote = { current, index -> withContext(Dispatchers.IO) { graph.yt.votePoll(current, index) } },
                )
            }
        }
        item(key = "post-actions") {
            val actionsRequester = if (post.video == null && poll == null && post.pollChoices.isEmpty()) firstRequester else null
            TvPostActionsRow(
                post = post,
                liked = liked,
                statusMessage = statusMessage,
                firstRequester = actionsRequester,
                onFocused = onContentFocused,
                onMoveLeft = onMoveLeftToRail,
                onLike = {
                    if (!signedIn) {
                        statusMessage = "Sign in to like posts."
                    } else if (TvPostLogic.canLikePost(post, !liked)) {
                        val next = !liked
                        liked = next
                        statusMessage = null
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { runCatching { graph.yt.likePost(post.copy(liked = !next), next) }.isSuccess }
                            if (!ok) {
                                liked = !next
                                statusMessage = "Couldn't update like."
                            }
                        }
                    }
                },
                onShare = {
                    clipboard.setText(AnnotatedString(TvPostLogic.postUrl(post.id)))
                    statusMessage = "Link copied"
                },
            )
        }
    }
}

@Composable
private fun TvPostAuthorHeader(post: Post) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Avatar(post.author?.avatar, 40.dp, name = post.author?.name)
        Column {
            Text(
                text = post.author?.name.orEmpty(),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            post.publishedText?.takeIf { it.isNotBlank() }?.let { whenText ->
                Text(
                    text = whenText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun TvPostPollSection(
    postId: String,
    initialPoll: Poll?,
    fallbackChoices: List<String>,
    signedIn: Boolean,
    firstRequester: FocusRequester?,
    onFocused: () -> Unit,
    onMoveLeft: () -> Unit,
    onVote: suspend (Poll, Int) -> Poll,
) {
    val scope = rememberCoroutineScope()
    var poll by remember(postId, initialPoll) { mutableStateOf(initialPoll) }
    var voting by remember(postId) { mutableStateOf(false) }
    var message by remember(postId) { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val currentPoll = poll
        if (currentPoll == null) {
            fallbackChoices.forEachIndexed { index, text ->
                TvPollChoiceRow(
                    choice = PollChoice(text = text),
                    showResults = false,
                    modifier = if (index == 0 && firstRequester != null) Modifier.focusRequester(firstRequester) else Modifier,
                    onFocused = onFocused,
                    onMoveLeft = onMoveLeft,
                    onClick = { message = "Sign in to vote in polls." },
                )
            }
        } else {
            currentPoll.choices.forEachIndexed { index, choice ->
                TvPollChoiceRow(
                    choice = choice,
                    showResults = currentPoll.hasVoted,
                    modifier = if (index == 0 && firstRequester != null) Modifier.focusRequester(firstRequester) else Modifier,
                    onFocused = onFocused,
                    onMoveLeft = onMoveLeft,
                    onClick = {
                        if (voting) return@TvPollChoiceRow
                        val problem = TvPostLogic.votePreconditionMessage(signedIn, choice)
                        if (problem != null) {
                            message = problem
                            return@TvPollChoiceRow
                        }
                        val before = currentPoll
                        poll = TvPostLogic.applyVoteOptimistic(before, index)
                        voting = true
                        message = null
                        scope.launch {
                            val result = runCatching { onVote(before, index) }
                            voting = false
                            result.onSuccess { poll = it }
                            result.onFailure {
                                poll = before
                                message = "Couldn't save your vote."
                            }
                        }
                    },
                )
            }
            currentPoll.totalVotesText?.takeIf { it.isNotBlank() }?.let { total ->
                Text(
                    text = total,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        message?.let { hint ->
            Text(
                text = hint,
                style = MaterialTheme.typography.labelMedium,
                color = accent(),
            )
        }
    }
}

@Composable
private fun TvPollChoiceRow(
    choice: PollChoice,
    showResults: Boolean,
    onFocused: () -> Unit,
    onMoveLeft: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val fillFraction = if (showResults) TvPostLogic.pollBarFraction(choice) else 0f
    val desc = if (showResults && !choice.votePercentage.isNullOrBlank()) {
        "${choice.text}, ${choice.votePercentage}"
    } else {
        choice.text
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = desc }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft) {
                    onMoveLeft()
                    true
                } else {
                    false
                }
            }
            .tvCardSurface(shape = PollChoiceShape, focused = focused, selected = choice.selected)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = onClick),
    ) {
        if (fillFraction > 0f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(PollChoiceShape),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fillFraction)
                        .fillMaxHeight()
                        .background(
                            if (choice.selected) accent().copy(alpha = 0.28f)
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                        ),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = choice.text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (showResults && !choice.votePercentage.isNullOrBlank()) {
                Spacer(Modifier.width(12.dp))
                Text(
                    text = choice.votePercentage.orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (choice.selected) accent() else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TvPostActionsRow(
    post: Post,
    liked: Boolean,
    statusMessage: String?,
    firstRequester: FocusRequester?,
    onFocused: () -> Unit,
    onMoveLeft: () -> Unit,
    onLike: () -> Unit,
    onShare: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            TvPostActionPill(
                icon = if (liked) OrielIcons.Liked else OrielIcons.Like,
                label = post.likesText ?: if (liked) "Liked" else "Like",
                selected = liked,
                onFocused = onFocused,
                onMoveLeft = onMoveLeft,
                onClick = onLike,
                modifier = if (firstRequester != null) Modifier.focusRequester(firstRequester) else Modifier,
            )
            TvPostActionPill(
                icon = OrielIcons.Share,
                label = "Share",
                selected = false,
                onFocused = onFocused,
                onMoveLeft = null,
                onClick = onShare,
            )
        }
        statusMessage?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.labelMedium,
                color = accent(),
            )
        }
    }
}

@Composable
private fun TvPostActionPill(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onFocused: () -> Unit,
    onMoveLeft: (() -> Unit)?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val fg = when {
        focused -> MaterialTheme.colorScheme.onPrimary
        selected -> accent()
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = modifier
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
            .tvChipSurface(shape = CircleShape, focused = focused, selected = selected)
            .clickable(interactionSource = interaction, indication = TilePress, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
    }
}
