package app.pluto.ui.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.pluto.core.model.Channel
import app.pluto.core.model.Video
import app.pluto.data.HomeComposer
import app.pluto.graph
import app.pluto.ui.components.Avatar
import app.pluto.ui.components.VerifiedBadge
import app.pluto.ui.i18n.Text
import app.pluto.ui.screens.ChannelModel
import app.pluto.ui.screens.PlaylistModel
import app.pluto.ui.screens.Plurals
import app.pluto.ui.screens.collectSlice

@Composable
fun TvChannelPane(
    initialChannel: Channel,
    shouldEnterContent: Boolean,
    onRequestEnter: () -> Unit,
    onEnterConsumed: () -> Unit,
    onContentFocused: () -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
    params: String? = null,
) {
    val graph = LocalContext.current.graph
    val model: ChannelModel = viewModel(key = "tv-channel:${initialChannel.id}:$params") {
        ChannelModel(graph, initialChannel.id, params)
    }
    val state by model.state.collectAsState()
    val channel = state.page?.channel ?: initialChannel
    val subtitle = listOfNotNull(channel.subscribersText, channel.videosText)
        .ifEmpty { listOfNotNull(channel.handle) }
        .joinToString(" · ")
    val rows = remember(state.feed, initialChannel.id) {
        state.feed
            ?.let(HomeComposer::dropShorts)
            ?.let { feedToTvRows(it, "ch-${initialChannel.id}") }
            .orEmpty()
    }
    val onRetry: () -> Unit = {
        onRequestEnter()
        model.retry()
    }
    val emptyMessage = state.feed?.message ?: "Nothing here yet."
    val contentState = when {
        state.loading || state.loadingTab -> TvContentState.Loading
        state.error != null -> errorToTvContentState(state.error.orEmpty(), onRetry)
        else -> TvContentState.Empty(emptyMessage, actionLabel = "Try again", onAction = onRetry)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TvChannelHeader(channel = channel, subtitle = subtitle)
        Spacer(Modifier.height(16.dp))
        TvDetailContent(
            rows = rows,
            contentState = contentState,
            shouldEnterContent = shouldEnterContent,
            onEnterConsumed = onEnterConsumed,
            onContentFocused = onContentFocused,
            onMoveLeftToRail = onMoveLeftToRail,
            onVideoClick = onVideoClick,
        )
    }
}

@Composable
fun TvPlaylistPane(
    item: TvPlaylistItem,
    shouldEnterContent: Boolean,
    onRequestEnter: () -> Unit,
    onEnterConsumed: () -> Unit,
    onContentFocused: () -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
) {
    val localId = item.localId ?: item.id.takeIf { it.startsWith("local:") }?.removePrefix("local:")
    if (localId != null) {
        TvLocalPlaylistPane(
            localId = localId,
            fallbackTitle = item.title,
            fallbackSubtitle = item.subtitle,
            shouldEnterContent = shouldEnterContent,
            onEnterConsumed = onEnterConsumed,
            onContentFocused = onContentFocused,
            onMoveLeftToRail = onMoveLeftToRail,
            onVideoClick = onVideoClick,
        )
    } else {
        TvSavedPlaylistPane(
            playlistId = item.source?.id ?: item.id,
            fallbackItem = item,
            shouldEnterContent = shouldEnterContent,
            onRequestEnter = onRequestEnter,
            onEnterConsumed = onEnterConsumed,
            onContentFocused = onContentFocused,
            onMoveLeftToRail = onMoveLeftToRail,
            onVideoClick = onVideoClick,
        )
    }
}

@Composable
private fun TvLocalPlaylistPane(
    localId: String,
    fallbackTitle: String,
    fallbackSubtitle: String?,
    shouldEnterContent: Boolean,
    onEnterConsumed: () -> Unit,
    onContentFocused: () -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
) {
    val graph = LocalContext.current.graph
    val found by graph.library.state.collectSlice { s -> s.localPlaylists.firstOrNull { it.id == localId } }
    val title = found?.name ?: fallbackTitle
    val videos = remember(found?.videos) {
        found?.videos.orEmpty().filter { !it.isShort }.distinctBy { it.id }
    }
    val subtitle = if (found != null) Plurals.count(videos.size, "video") else fallbackSubtitle
    val rows = remember(videos, localId) { videosToTvRows(videos, "local-$localId") }
    val contentState = if (found == null) {
        TvContentState.Empty("This playlist was deleted.")
    } else {
        TvContentState.Empty("This playlist is empty.")
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TvPlaylistHeader(title = title, subtitle = subtitle)
        Spacer(Modifier.height(16.dp))
        TvDetailContent(
            rows = rows,
            contentState = contentState,
            shouldEnterContent = shouldEnterContent,
            onEnterConsumed = onEnterConsumed,
            onContentFocused = onContentFocused,
            onMoveLeftToRail = onMoveLeftToRail,
            onVideoClick = onVideoClick,
        )
    }
}

@Composable
private fun TvSavedPlaylistPane(
    playlistId: String,
    fallbackItem: TvPlaylistItem,
    shouldEnterContent: Boolean,
    onRequestEnter: () -> Unit,
    onEnterConsumed: () -> Unit,
    onContentFocused: () -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
) {
    val graph = LocalContext.current.graph
    val model: PlaylistModel = viewModel(key = "tv-playlist:$playlistId") {
        PlaylistModel(graph, playlistId)
    }
    val state by model.state.collectAsState()
    val page = state.page
    val playlist = page?.playlist ?: fallbackItem.source
    val title = playlist?.title ?: fallbackItem.title
    val subtitle = listOfNotNull(
        playlist?.owner?.name,
        page?.metadata?.firstOrNull() ?: playlist?.countText,
    ).joinToString(" · ").ifBlank { fallbackItem.subtitle.orEmpty() }
    val rows = remember(page?.videos, playlistId) {
        page?.videos?.let { videosToTvRows(it, "pl-$playlistId") }.orEmpty()
    }
    val onRetry: () -> Unit = {
        onRequestEnter()
        model.load(true)
    }
    val contentState = when {
        state.loading -> TvContentState.Loading
        state.error != null -> errorToTvContentState(state.error.orEmpty(), onRetry)
        else -> TvContentState.Empty("This playlist is empty.")
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TvPlaylistHeader(title = title, subtitle = subtitle.ifBlank { null })
        Spacer(Modifier.height(16.dp))
        TvDetailContent(
            rows = rows,
            contentState = contentState,
            shouldEnterContent = shouldEnterContent,
            onEnterConsumed = onEnterConsumed,
            onContentFocused = onContentFocused,
            onMoveLeftToRail = onMoveLeftToRail,
            onVideoClick = onVideoClick,
        )
    }
}

@Composable
private fun TvDetailContent(
    rows: List<TvFeedRow>,
    contentState: TvContentState,
    shouldEnterContent: Boolean,
    onEnterConsumed: () -> Unit,
    onContentFocused: () -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
) {
    val stateFocusRequester = remember { FocusRequester() }
    var lastFocusedKey by remember { mutableStateOf<String?>(null) }
    if (rows.isNotEmpty()) {
        TvRowsPane(
            rows = rows,
            rememberedKey = lastFocusedKey,
            shouldEnterContent = shouldEnterContent,
            onEnterConsumed = onEnterConsumed,
            onItemFocused = { itemKey ->
                lastFocusedKey = itemKey
                onContentFocused()
            },
            onMoveLeftToRail = onMoveLeftToRail,
            onVideoClick = onVideoClick,
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    val stateKey = when (contentState) {
        is TvContentState.Loading -> "loading"
        is TvContentState.Offline -> "offline"
        is TvContentState.Error -> "error"
        is TvContentState.Empty -> "empty"
    }
    LaunchedEffect(shouldEnterContent, stateKey) {
        if (!shouldEnterContent) return@LaunchedEffect
        withFrameNanos { }
        runCatching { stateFocusRequester.requestFocus() }
        if (contentState !is TvContentState.Loading) onEnterConsumed()
    }
    TvStateView(
        state = contentState,
        focusRequester = stateFocusRequester,
        onFocused = onContentFocused,
        onMoveLeft = onMoveLeftToRail,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun TvChannelHeader(channel: Channel, subtitle: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Avatar(
            url = channel.avatar,
            size = 72.dp,
            name = channel.title,
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = channel.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (channel.verified) VerifiedBadge()
            }
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TvPlaylistHeader(title: String, subtitle: String?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
