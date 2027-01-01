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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pluto.core.model.Channel
import app.pluto.core.model.Post
import app.pluto.core.model.Video
import app.pluto.ui.components.Avatar
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.VerifiedBadge
import app.pluto.ui.i18n.Text
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accent

private const val VIDEO_GRID_COLUMNS = 3
private const val SHORT_GRID_COLUMNS = 5
private const val POST_GRID_COLUMNS = 2

internal data class TvChannelTopBarActions(
    val onBack: () -> Unit,
    val onToggleGrid: () -> Unit,
    val onToggleSearch: () -> Unit,
    val onShare: () -> Unit,
)

@Composable
internal fun TvChannelTopBar(
    gridMode: Boolean,
    searchOpen: Boolean,
    shareNotice: String?,
    actions: TvChannelTopBarActions,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TvChannelIconButton(
            icon = OrielIcons.Back,
            contentDesc = "Back",
            selected = false,
            onClick = actions.onBack,
        )
        Spacer(Modifier.weight(1f))
        if (!shareNotice.isNullOrBlank()) {
            Text(
                text = shareNotice,
                style = MaterialTheme.typography.labelMedium,
                color = accent(),
                modifier = Modifier.padding(end = 6.dp),
            )
        }
        TvChannelIconButton(
            icon = Icons.Rounded.GridView,
            contentDesc = "Grid",
            selected = gridMode,
            onClick = actions.onToggleGrid,
        )
        TvChannelIconButton(
            icon = OrielIcons.Search,
            contentDesc = "Search this channel",
            selected = searchOpen,
            onClick = actions.onToggleSearch,
        )
        TvChannelIconButton(
            icon = OrielIcons.Share,
            contentDesc = "Share",
            selected = false,
            onClick = actions.onShare,
        )
    }
}

@Composable
private fun TvChannelIconButton(
    icon: ImageVector,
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
    val tint by animateColorAsState(targetTint, TvStyle.colorSpec(), label = "tvChIconFg")
    Row(
        modifier = Modifier
            .semantics { contentDescription = contentDesc }
            .onFocusChanged { focused = it.isFocused }
            .tvChipSurface(shape = CircleShape, focused = focused, selected = selected)
            .clickable(interactionSource = interaction, indication = TilePress, role = Role.Button, onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
internal fun TvChannelIdentityHeader(
    channel: Channel,
    statsLine: String?,
    description: String?,
    following: Boolean,
    onToggleFollow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var descExpanded by remember(channel.id) { mutableStateOf(false) }
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Avatar(url = channel.avatar, size = 72.dp, name = channel.title)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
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
                if (!statsLine.isNullOrBlank()) {
                    Text(
                        text = statsLine,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            TvChannelFollowPill(following = following, onClick = onToggleFollow)
        }
        if (!description.isNullOrBlank()) {
            TvChannelDescription(
                text = description,
                expanded = descExpanded,
                onToggle = { descExpanded = !descExpanded },
            )
        }
    }
}

@Composable
private fun TvChannelFollowPill(
    following: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val label = if (following) "Following" else "Follow"
    val targetFg = when {
        focused -> MaterialTheme.colorScheme.onPrimary
        following -> accent()
        else -> MaterialTheme.colorScheme.onSurface
    }
    val fg by animateColorAsState(targetFg, TvStyle.colorSpec(), label = "tvChFollowFg")
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = fg,
        maxLines = 1,
        modifier = Modifier
            .semantics { contentDescription = label }
            .onFocusChanged { focused = it.isFocused }
            .tvChipSurface(shape = CircleShape, focused = focused, selected = following)
            .clickable(interactionSource = interaction, indication = TilePress, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 9.dp),
    )
}

@Composable
private fun TvChannelDescription(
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
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if (expanded) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun TvChannelTabsAndSort(
    activeTab: TvChannelTabKind,
    sortLabel: String,
    canSort: Boolean,
    firstTabRequester: FocusRequester,
    onSelectTab: (TvChannelTabKind) -> Unit,
    onToggleSort: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
        ) {
            itemsIndexed(TvChannelTabKind.entries, key = { _, t -> t.name }) { _, kind ->
                val mod = if (kind == activeTab) Modifier.focusRequester(firstTabRequester) else Modifier
                TvWatchTabChip(
                    label = kind.label,
                    selected = kind == activeTab,
                    onClick = { onSelectTab(kind) },
                    modifier = mod,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TvWatchTabChip(
                label = sortLabel,
                selected = false,
                onClick = { if (canSort) onToggleSort() },
            )
        }
    }
}

@Composable
internal fun TvChannelSearchPanel(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = query.ifBlank { "Search this channel" },
                style = MaterialTheme.typography.titleSmall,
                color = if (query.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .tvCardSurface(shape = TvStyle.rowShape(), focused = false, selected = true)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (query.isNotEmpty()) {
                TvWatchTabChip(label = "Clear", selected = false, onClick = onClear)
            }
        }
        TvOnScreenKeyboard(
            onKey = { key -> onQueryChange(TvKeyboardLogic.applyKey(query, key)) },
            onSubmit = onSubmit,
            submitLabel = "Search",
        )
    }
}

@Composable
internal fun TvChannelGrid(
    rows: List<TvFeedRow>,
    onVideoClick: (Video) -> Unit,
    onShortClick: (Video, List<Video>) -> Unit,
    onPlaylistClick: (TvPlaylistItem) -> Unit,
    onPostClick: (Post) -> Unit,
    onMoveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        rows.forEach { row ->
            when (row) {
                is TvFeedRow.Videos -> {
                    val cols = if (row.isShorts) SHORT_GRID_COLUMNS else VIDEO_GRID_COLUMNS
                    val chunks = row.items.chunked(cols)
                    itemsIndexed(chunks, key = { i, _ -> "${row.key}-g-$i" }) { _, chunk ->
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            chunk.forEachIndexed { colIndex, video ->
                                val left = if (colIndex == 0) onMoveLeft else null
                                if (row.isShorts || video.isShort) {
                                    TvShortCard(
                                        video = video,
                                        onClick = { onShortClick(video, row.items) },
                                        onMoveLeft = left,
                                    )
                                } else {
                                    TvVideoCard(
                                        video = video,
                                        onClick = { onVideoClick(video) },
                                        onMoveLeft = left,
                                    )
                                }
                            }
                        }
                    }
                }
                is TvFeedRow.Shorts -> {
                    val chunks = row.items.chunked(SHORT_GRID_COLUMNS)
                    itemsIndexed(chunks, key = { i, _ -> "${row.key}-sg-$i" }) { _, chunk ->
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            chunk.forEachIndexed { colIndex, video ->
                                TvShortCard(
                                    video = video,
                                    onClick = { onShortClick(video, row.items) },
                                    onMoveLeft = if (colIndex == 0) onMoveLeft else null,
                                )
                            }
                        }
                    }
                }
                is TvFeedRow.Playlists -> {
                    val chunks = row.items.chunked(VIDEO_GRID_COLUMNS)
                    itemsIndexed(chunks, key = { i, _ -> "${row.key}-pg-$i" }) { _, chunk ->
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            chunk.forEachIndexed { colIndex, item ->
                                TvPlaylistCard(
                                    item = item,
                                    onClick = { onPlaylistClick(item) },
                                    onMoveLeft = if (colIndex == 0) onMoveLeft else null,
                                )
                            }
                        }
                    }
                }
                is TvFeedRow.Posts -> {
                    val chunks = row.items.chunked(POST_GRID_COLUMNS)
                    itemsIndexed(chunks, key = { i, _ -> "${row.key}-postg-$i" }) { _, chunk ->
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            chunk.forEachIndexed { colIndex, post ->
                                TvPostCard(
                                    post = post,
                                    onClick = { onPostClick(post) },
                                    onMoveLeft = if (colIndex == 0) onMoveLeft else null,
                                )
                            }
                        }
                    }
                }
                is TvFeedRow.Channels -> Unit
            }
        }
        item(key = "ch-grid-spacer") { Spacer(Modifier.height(12.dp)) }
    }
}
