package app.pluto.ui.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.pluto.AppGraph
import app.pluto.core.extras.Segment
import app.pluto.core.extras.SponsorBlock
import app.pluto.core.model.Video
import app.pluto.playback.PlayerConnection
import app.pluto.ui.i18n.Text
import app.pluto.ui.player.WatchModel
import app.pluto.ui.player.segmentColor
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accent

private val PanelWidth = 380.dp
private val CaptionPillShape = RoundedCornerShape(10.dp)

@Composable
internal fun TvSidePanel(
    panels: List<TvPlayerPanel>,
    activePanel: TvPlayerPanel,
    focusFirstItem: Boolean,
    onFirstItemFocused: () -> Unit,
    onSelectPanel: (TvPlayerPanel) -> Unit,
    onClose: () -> Unit,
    onUserActivity: () -> Unit,
    graph: AppGraph,
    connection: PlayerConnection,
    watchModel: WatchModel,
    currentVideo: Video,
    positionMs: Long,
    onPlayRelated: (Video) -> Unit,
    modifier: Modifier = Modifier,
) {
    val firstItemRequester = remember { FocusRequester() }
    val firstTabRequester = remember { FocusRequester() }

    LaunchedEffect(activePanel, focusFirstItem) {
        withFrameNanos { }
        val target = if (focusFirstItem) firstItemRequester else firstTabRequester
        runCatching { target.requestFocus() }
        if (focusFirstItem) onFirstItemFocused()
    }

    Column(
        modifier = modifier
            .width(PanelWidth)
            .fillMaxHeight()
            .tvPanelArrival()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    onUserActivity()
                    if (event.key == Key.Menu) {
                        onClose()
                        return@onPreviewKeyEvent true
                    }
                }
                false
            }
            .tvPanelSurface(shape = TvStyle.panelShape(), overVideo = true)
            .padding(16.dp),
    ) {
        TvPanelHeader(title = activePanel.label, onClose = onClose)
        Spacer(Modifier.height(10.dp))
        TvPanelTabRow(
            panels = panels,
            activePanel = activePanel,
            firstTabRequester = firstTabRequester,
            onSelectPanel = onSelectPanel,
        )
        Spacer(Modifier.height(12.dp))
        TvPanelBody(
            activePanel = activePanel,
            firstItemRequester = firstItemRequester,
            graph = graph,
            connection = connection,
            watchModel = watchModel,
            currentVideo = currentVideo,
            positionMs = positionMs,
            onClose = onClose,
            onPlayRelated = onPlayRelated,
        )
    }
}

@Composable
private fun TvPanelHeader(title: String, onClose: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        TvPanelChip(
            label = "Close",
            selected = false,
            onClick = onClose,
        )
    }
}

@Composable
private fun TvPanelTabRow(
    panels: List<TvPlayerPanel>,
    activePanel: TvPlayerPanel,
    firstTabRequester: FocusRequester,
    onSelectPanel: (TvPlayerPanel) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 2.dp),
    ) {
        itemsIndexed(panels, key = { _, p -> p.name }) { _, panel ->
            val mod = if (panel == activePanel) Modifier.focusRequester(firstTabRequester) else Modifier
            TvPanelChip(
                label = panel.label,
                selected = panel == activePanel,
                onClick = { onSelectPanel(panel) },
                modifier = mod,
            )
        }
    }
}

@Composable
private fun TvPanelBody(
    activePanel: TvPlayerPanel,
    firstItemRequester: FocusRequester,
    graph: AppGraph,
    connection: PlayerConnection,
    watchModel: WatchModel,
    currentVideo: Video,
    positionMs: Long,
    onClose: () -> Unit,
    onPlayRelated: (Video) -> Unit,
) {
    val captions by watchModel.captions.collectAsState()
    val watchState by watchModel.state.collectAsState()
    val speed by connection.speed.collectAsState()
    val audioTracks by connection.audioTracks.collectAsState()
    val ended by connection.ended.collectAsState()
    val chapters = remember(watchState.page?.chapters) {
        watchState.page?.chapters.orEmpty().distinctBy { it.startMs }
    }
    val related = remember(watchState.related) {
        TvPlayerExtrasLogic.filterRelatedVideos(watchState.related)
    }

    when (activePanel) {
        TvPlayerPanel.QUALITY -> TvQualityList(graph, connection, currentVideo, firstItemRequester, onClose)
        TvPlayerPanel.CAPTIONS -> TvCaptionsList(graph, watchModel, captions, firstItemRequester, onClose)
        TvPlayerPanel.SPEED -> TvSpeedList(connection, speed, firstItemRequester, onClose)
        TvPlayerPanel.AUDIO -> TvAudioList(connection, audioTracks, firstItemRequester, onClose)
        TvPlayerPanel.CHAPTERS -> TvChaptersList(chapters, positionMs, firstItemRequester) { ms ->
            connection.seekTo(ms)
            onClose()
        }
        TvPlayerPanel.RELATED -> TvRelatedList(related, firstItemRequester) { selected ->
            onPlayRelated(selected)
        }
        TvPlayerPanel.COMMENTS -> TvCommentsPanel(
            watchModel = watchModel,
            videoId = currentVideo.id,
            firstRequester = firstItemRequester,
        )
        TvPlayerPanel.CHAT -> TvLiveChatPanel(
            watchModel = watchModel,
            videoId = currentVideo.id,
            isLive = currentVideo.isLive || watchState.page?.chatToken != null,
            chatToken = watchState.page?.chatToken,
            firstRequester = firstItemRequester,
            ended = ended,
        )
    }
}

@Composable
private fun TvPanelChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val targetText = if (focused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val textColor by animateColorAsState(targetText, TvStyle.colorSpec(), label = "tvPanelChipFg")

    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = textColor,
        maxLines = 1,
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .tvChipSurface(shape = CircleShape, focused = focused, selected = selected)
            .clickable(interactionSource = interaction, indication = TilePress, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
internal fun TvCaptionLine(
    text: String?,
    modifier: Modifier = Modifier,
) {
    if (text.isNullOrBlank()) return
    Box(
        modifier = modifier
            .tvOverlayPillSurface(shape = CaptionPillShape, focused = false, alpha = 0.72f)
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun TvSponsorSkippedPill(
    segment: Segment,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .tvOverlayPillSurface(shape = CircleShape, focused = focused, alpha = 0.78f)
            .clickable(interactionSource = interaction, indication = TilePress, role = Role.Button, onClick = onUndo)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(segmentColor(segment.category)),
        )
        Text(
            text = "Skipped",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = SponsorBlock.label(segment.category),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "Undo",
            style = MaterialTheme.typography.labelMedium,
            color = accent(),
        )
    }
}
