package app.pluto.ui.tv

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.pluto.core.YouTube
import app.pluto.core.model.Channel
import app.pluto.core.model.Video
import app.pluto.graph
import app.pluto.ui.components.Avatar
import app.pluto.ui.i18n.Text
import app.pluto.ui.screens.FeedModel
import app.pluto.ui.screens.collectSlice
import app.pluto.ui.screens.localSubscriptionFeed
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accent

private const val SUBS_GRID_COLUMNS = 3

@Composable
internal fun TvSubscriptionsPane(
    shouldEnterContent: Boolean,
    onEnterConsumed: () -> Unit,
    emptyFocusRequester: FocusRequester,
    onItemFocused: (String) -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
    onChannelClick: (Channel) -> Unit,
    onShortClick: ((Video, List<Video>) -> Unit)? = null,
) {
    val graph = LocalContext.current.graph
    val signedIn by graph.account.signedIn.collectAsState()
    val channels by graph.library.state.collectSlice { it.subscriptions }
    val profile by graph.account.active.collectAsState()
    val model: FeedModel = viewModel(key = "tv-subs:${profile.id}:$signedIn") {
        FeedModel(
            graph = graph,
            cacheKey = "subs-$signedIn",
            load = { fresh ->
                if (signedIn) graph.yt.browse(YouTube.SUBSCRIPTIONS, fresh = fresh) else localSubscriptionFeed(graph, fresh = fresh)
            },
            maxAgeMs = 5 * 60_000L,
        )
    }
    val state by model.state.collectAsState()
    val followedIds = remember(channels) { channels.map { it.id }.toSet() }
    var activeFilter by rememberSaveable { mutableStateOf(TvSubsFilter.ALL) }

    LaunchedEffect(followedIds) {
        val before = model.builtFrom
        model.builtFrom = followedIds
        if (!signedIn && before != null && before != followedIds) model.reload(fresh = false, quiet = true)
    }
    LaunchedEffect(shouldEnterContent) {
        if (shouldEnterContent) {
            runCatching { emptyFocusRequester.requestFocus() }
            onEnterConsumed()
        }
    }

    if (!signedIn && channels.isEmpty()) {
        TvStateView(
            state = TvContentState.Empty("Follow channels and their new videos gather here."),
            focusRequester = emptyFocusRequester,
            onFocused = { onItemFocused("subs-empty") },
            onMoveLeft = onMoveLeftToRail,
        )
        return
    }

    val shownFeed = state.feed
    val orderedChannels = remember(channels, shownFeed) { sortSubscriptionsByFeed(channels, shownFeed) }
    val videos = remember(shownFeed, activeFilter) { TvSubscriptionsLogic.filterVideos(shownFeed, activeFilter) }
    val onRetry: () -> Unit = { model.reload(fresh = true) }
    val contentState = when {
        state.loading -> TvContentState.Loading
        state.error != null -> errorToTvContentState(state.error.orEmpty(), onRetry)
        else -> TvContentState.Empty(
            shownFeed?.message ?: "No new videos from your channels.",
            actionLabel = "Try again",
            onAction = onRetry,
        )
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TvPageTitle(title = "Subscriptions")
        if (orderedChannels.isNotEmpty()) {
            TvFollowingChipsRow(
                channels = orderedChannels,
                onChannelClick = onChannelClick,
                onMoveLeft = onMoveLeftToRail,
            )
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 4.dp),
        ) {
            itemsIndexed(TvSubsFilter.entries, key = { _, f -> f.name }) { _, filter ->
                TvWatchTabChip(
                    label = filter.label,
                    selected = filter == activeFilter,
                    onClick = { activeFilter = filter },
                )
            }
        }
        if (videos.isEmpty()) {
            TvStateView(
                state = contentState,
                focusRequester = emptyFocusRequester,
                onFocused = { onItemFocused("subs-state") },
                onMoveLeft = onMoveLeftToRail,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        } else {
            TvSubscriptionsFeedList(
                videos = videos,
                onItemFocused = onItemFocused,
                onMoveLeft = onMoveLeftToRail,
                onVideoClick = { video ->
                    if (video.isShort && onShortClick != null) onShortClick(video, videos)
                    else onVideoClick(video)
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun TvFollowingChipsRow(
    channels: List<Channel>,
    onChannelClick: (Channel) -> Unit,
    onMoveLeft: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Following",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 4.dp),
        ) {
            itemsIndexed(channels, key = { _, c -> "sub-ch-${c.id}" }) { idx, channel ->
                TvFollowingChannelChip(
                    channel = channel,
                    onClick = { onChannelClick(channel) },
                    onMoveLeft = if (idx == 0) onMoveLeft else null,
                )
            }
        }
    }
}

@Composable
private fun TvFollowingChannelChip(
    channel: Channel,
    onClick: () -> Unit,
    onMoveLeft: (() -> Unit)?,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val fg = if (focused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .semantics { contentDescription = channel.title }
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (onMoveLeft != null && event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft) {
                    onMoveLeft()
                    true
                } else {
                    false
                }
            }
            .tvChipSurface(shape = CircleShape, focused = focused, selected = false)
            .clickable(interactionSource = interaction, indication = TilePress, role = Role.Button, onClick = onClick)
            .padding(start = 6.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Avatar(url = channel.avatar, size = 26.dp, name = channel.title)
        Text(
            text = channel.title,
            style = MaterialTheme.typography.labelLarge,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TvSubscriptionsFeedList(
    videos: List<Video>,
    onItemFocused: (String) -> Unit,
    onMoveLeft: () -> Unit,
    onVideoClick: (Video) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chunks = remember(videos) { videos.chunked(SUBS_GRID_COLUMNS) }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        itemsIndexed(chunks, key = { i, _ -> "subs-row-$i" }) { _, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEachIndexed { col, video ->
                    val badge = TvSubscriptionsLogic.badgeKind(video)
                    val meta = TvSubscriptionsLogic.statusMeta(video)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TvVideoCard(
                            video = video,
                            onClick = { onVideoClick(video) },
                            onFocused = { onItemFocused("subs-${video.id}") },
                            onMoveLeft = if (col == 0) onMoveLeft else null,
                        )
                        if (badge != TvSubBadgeKind.NORMAL || !meta.isNullOrBlank()) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (badge == TvSubBadgeKind.LIVE) {
                                    Text("Live", style = MaterialTheme.typography.labelSmall, color = accent())
                                } else if (badge == TvSubBadgeKind.SOON) {
                                    Text("Soon", style = MaterialTheme.typography.labelSmall, color = accent())
                                }
                                if (!meta.isNullOrBlank()) {
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
