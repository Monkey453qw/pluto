package app.pluto.ui.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pluto.AppGraph
import app.pluto.core.model.ShortInfo
import app.pluto.core.model.SortOption
import app.pluto.core.model.Video
import app.pluto.ui.i18n.Text
import app.pluto.ui.player.WatchModel
import app.pluto.ui.theme.accent

private val ShortsSidePanelWidth = 390.dp

@Composable
internal fun TvShortsCommentsPanel(
    graph: AppGraph,
    watchModel: WatchModel,
    shortId: String,
    info: ShortInfo?,
    keyboardOpen: Boolean,
    onKeyboardOpen: (Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by watchModel.talk.state.collectAsState()
    val account by graph.account.account.collectAsState()
    val firstRequester = remember { FocusRequester() }
    val keyboardFirst = remember { FocusRequester() }
    var draft by remember(shortId) { mutableStateOf("") }
    var sendNotice by remember(shortId) { mutableStateOf<String?>(null) }

    LaunchedEffect(watchModel, shortId, info?.commentsToken) {
        val token = info?.commentsToken ?: return@LaunchedEffect
        val cur = watchModel.talk.state.value
        if (cur.page == null && !cur.loading && !cur.failed) {
            watchModel.talk.load(token)
        } else {
            watchModel.openComments()
        }
    }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { firstRequester.requestFocus() }
    }
    LaunchedEffect(keyboardOpen) {
        if (keyboardOpen) {
            withFrameNanos { }
            runCatching { keyboardFirst.requestFocus() }
        }
    }

    val topOption = state.sort.firstOrNull { it.title.startsWith("Top", ignoreCase = true) }
    val commentsCount = info?.commentsCount ?: state.comments.size.takeIf { it > 0 }?.toString()
    val emptyState = commentsStateFor(state, pageLoading = info == null && state.comments.isEmpty()) {
        val token = info?.commentsToken
        if (token != null) watchModel.talk.load(token) else watchModel.talk.retry()
    }

    Column(
        modifier = modifier
            .width(ShortsSidePanelWidth)
            .fillMaxHeight()
            .tvPanelArrival()
            .tvPanelSurface(shape = TvStyle.panelShape(), overVideo = true)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ShortsCommentsHeader(
            commentsCount = commentsCount,
            topOption = topOption,
            onSort = watchModel.talk::sort,
            onClose = onClose,
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (emptyState != null) {
                TvStateView(state = emptyState, focusRequester = firstRequester, fillMaxSize = false)
            } else {
                TvCommentsList(
                    state = state,
                    talk = watchModel.talk,
                    firstRequester = firstRequester,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        TvShortsCommentComposer(
            draft = draft,
            sending = state.sending,
            notice = sendNotice,
            keyboardOpen = keyboardOpen,
            keyboardFirst = keyboardFirst,
            onToggleKeyboard = { onKeyboardOpen(!keyboardOpen) },
            onDraftChange = { draft = it },
            onSend = {
                val trimmed = draft.trim()
                if (trimmed.isEmpty()) return@TvShortsCommentComposer
                watchModel.talk.draft = TextFieldValue(trimmed)
                watchModel.talk.send(account) { error ->
                    if (error == null) {
                        draft = ""
                        onKeyboardOpen(false)
                    }
                    sendNotice = error
                }
            },
        )
    }
}

@Composable
private fun TvShortsCommentComposer(
    draft: String,
    sending: Boolean,
    notice: String?,
    keyboardOpen: Boolean,
    keyboardFirst: FocusRequester,
    onToggleKeyboard: () -> Unit,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = draft.ifBlank { "Write a comment" },
                style = MaterialTheme.typography.bodySmall,
                color = if (draft.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .tvCardSurface(shape = TvStyle.rowShape(), focused = false, selected = keyboardOpen)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
            TvWatchTabChip(
                label = if (keyboardOpen) "Done" else "Edit",
                selected = keyboardOpen,
                onClick = onToggleKeyboard,
            )
            TvWatchTabChip(
                label = "Send",
                selected = !sending && draft.isNotBlank(),
                onClick = onSend,
            )
        }
        if (keyboardOpen) {
            TvOnScreenKeyboard(
                onKey = { key -> onDraftChange(TvKeyboardLogic.applyKey(draft, key)) },
                onSubmit = onSend,
                submitLabel = "Send",
                firstKeyRequester = keyboardFirst,
            )
        }
        if (!notice.isNullOrBlank()) {
            Text(notice, style = MaterialTheme.typography.labelSmall, color = accent())
        }
    }
}

@Composable
internal fun TvShortsUpNextPanel(
    items: List<Video>,
    onSelectShort: (Video) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val firstRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { firstRequester.requestFocus() }
    }
    Column(
        modifier = modifier
            .width(ShortsSidePanelWidth)
            .fillMaxHeight()
            .tvPanelArrival()
            .tvPanelSurface(shape = TvStyle.panelShape(), overVideo = true)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Up next", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            TvWatchTabChip(label = "Close", selected = false, onClick = onClose)
        }
        if (items.isEmpty()) {
            TvStateView(state = TvContentState.Empty("Nothing here yet."), fillMaxSize = false)
        } else {
            TvRelatedList(
                videos = items,
                firstRequester = firstRequester,
                onPlay = onSelectShort,
            )
        }
    }
}

@Composable
private fun ShortsCommentsHeader(
    commentsCount: String?,
    topOption: SortOption?,
    onSort: (SortOption) -> Unit,
    onClose: () -> Unit,
) {
    val sortable = topOption?.selected ?: true
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Comments", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            if (!commentsCount.isNullOrBlank()) {
                Text(commentsCount, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TvWatchTabChip(
                label = "Top",
                selected = sortable,
                onClick = { topOption?.let(onSort) },
            )
            TvWatchTabChip(label = "Close", selected = false, onClick = onClose)
        }
    }
}
