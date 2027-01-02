package app.pluto.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pluto.AppGraph
import app.pluto.core.model.Chapter
import app.pluto.core.model.Video
import app.pluto.core.stream.StreamRequest
import app.pluto.data.PLAYBACK_SPEEDS
import app.pluto.playback.AudioTrackOption
import app.pluto.playback.PlayerConnection
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.RemoteImage
import app.pluto.ui.i18n.Text
import app.pluto.ui.player.CaptionsState
import app.pluto.ui.player.WatchModel
import app.pluto.ui.player.speedLabel
import app.pluto.ui.theme.accent
import app.pluto.util.Thumbnails
import kotlin.math.abs

private val PanelRowShape = RoundedCornerShape(12.dp)
private val RelatedThumbWidth = 104.dp

@Composable
internal fun TvQualityList(
    graph: AppGraph,
    connection: PlayerConnection,
    currentVideo: Video,
    firstRequester: FocusRequester,
    onDone: () -> Unit,
) {
    val chosen by connection.heightOverride.collectAsState()
    val audioOnly by connection.audioOnly.collectAsState()
    val metered by graph.network.metered.collectAsState()
    val stream = remember(currentVideo.id, metered, chosen) {
        graph.resolver.cached(StreamRequest(currentVideo.id, graph.settings.streamQuality(metered), connection.currentHeight()))
    }
    val heights = remember(stream) { TvPlayerExtrasLogic.qualityHeights(stream?.availableHeights) }
    val size by connection.videoSize.collectAsState()
    val adaptiveHeight = if (connection.currentAdaptive() && size.width > 0 && size.height > 0) {
        minOf(size.width, size.height)
    } else {
        stream?.video?.height
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item(key = "q-auto") {
            TvPanelOptionRow(
                title = "Auto",
                subtitle = adaptiveHeight?.let { "${it}p" },
                selected = chosen == null && !audioOnly,
                modifier = Modifier.focusRequester(firstRequester),
                onClick = {
                    connection.setAudioOnly(false)
                    connection.setHeight(null)
                    onDone()
                },
            )
        }
        itemsIndexed(heights, key = { _, h -> "q-$h" }) { _, h ->
            TvPanelOptionRow(
                title = TvPlayerExtrasLogic.qualityLabel(h),
                selected = chosen == h && !audioOnly,
                onClick = {
                    connection.setAudioOnly(false)
                    connection.setHeight(h)
                    onDone()
                },
            )
        }
    }
}

@Composable
internal fun TvCaptionsList(
    graph: AppGraph,
    watchModel: WatchModel,
    captions: CaptionsState,
    firstRequester: FocusRequester,
    onDone: () -> Unit,
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item(key = "cap-off") {
            TvPanelOptionRow(
                title = "Off",
                selected = captions.selected == null,
                modifier = Modifier.focusRequester(firstRequester),
                onClick = {
                    watchModel.selectCaptions(null)
                    graph.settings.update { it.copy(captions = false) }
                    onDone()
                },
            )
        }
        itemsIndexed(captions.tracks, key = { idx, t -> "cap-$idx-${t.languageCode}-${t.isAuto}" }) { _, track ->
            TvPanelOptionRow(
                title = track.name,
                selected = captions.selected == track && captions.translateTo == null,
                onClick = {
                    watchModel.selectCaptions(track)
                    graph.settings.update { it.copy(captions = true, captionLanguage = track.languageCode) }
                    onDone()
                },
            )
        }
        if (captions.tracks.isEmpty()) {
            item(key = "cap-none") {
                val emptyText = if (captions.tracksLoading) "Loading…" else "None"
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
    }
}

@Composable
internal fun TvSpeedList(
    connection: PlayerConnection,
    currentSpeed: Float,
    firstRequester: FocusRequester,
    onDone: () -> Unit,
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(PLAYBACK_SPEEDS, key = { _, s -> "spd-$s" }) { idx, speed ->
            val mod = if (idx == 0) Modifier.focusRequester(firstRequester) else Modifier
            TvPanelOptionRow(
                title = speedLabel(speed),
                selected = abs(speed - currentSpeed) < 0.01f,
                modifier = mod,
                onClick = {
                    connection.setUserSpeed(speed)
                    onDone()
                },
            )
        }
    }
}

@Composable
internal fun TvAudioList(
    connection: PlayerConnection,
    tracks: List<AudioTrackOption>,
    firstRequester: FocusRequester,
    onDone: () -> Unit,
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(tracks, key = { idx, t -> "aud-$idx-${t.language}-${t.name}" }) { idx, track ->
            val mod = if (idx == 0) Modifier.focusRequester(firstRequester) else Modifier
            TvPanelOptionRow(
                title = track.name,
                subtitle = if (track.isOriginal) "Original" else null,
                selected = track.selected,
                modifier = mod,
                onClick = {
                    connection.selectAudioTrack(track)
                    onDone()
                },
            )
        }
    }
}

@Composable
internal fun TvChaptersList(
    chapters: List<Chapter>,
    positionMs: Long,
    firstRequester: FocusRequester,
    onSeek: (Long) -> Unit,
) {
    val activeIdx = chapters.indexOfLast { it.startMs <= positionMs }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(chapters, key = { _, ch -> "ch-${ch.startMs}-${ch.title}" }) { idx, chapter ->
            val mod = if (idx == 0) Modifier.focusRequester(firstRequester) else Modifier
            TvPanelOptionRow(
                title = chapter.title,
                subtitle = TvPlayerLogic.formatTime(chapter.startMs),
                selected = idx == activeIdx,
                modifier = mod,
                onClick = { onSeek(chapter.startMs) },
            )
        }
    }
}

@Composable
internal fun TvRelatedList(
    videos: List<Video>,
    firstRequester: FocusRequester,
    onPlay: (Video) -> Unit,
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(videos, key = { _, v -> "rel-${v.id}" }) { idx, video ->
            val mod = if (idx == 0) Modifier.focusRequester(firstRequester) else Modifier
            TvRelatedVideoRow(
                video = video,
                modifier = mod,
                onClick = { onPlay(video) },
            )
        }
    }
}

@Composable
private fun TvRelatedVideoRow(
    video: Video,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val bg = if (focused) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceVariant
    val borderColor = if (focused) accent() else MaterialTheme.colorScheme.outline

    Row(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clip(PanelRowShape)
            .background(bg)
            .border(if (focused) 2.dp else 1.dp, borderColor, PanelRowShape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        RemoteImage(
            url = Thumbnails.of(video, 240),
            modifier = Modifier
                .width(RelatedThumbWidth)
                .aspectRatio(16f / 9f),
            shape = RoundedCornerShape(6.dp),
            border = false,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            video.channel?.name?.takeIf { it.isNotBlank() }?.let { channelName ->
                Spacer(Modifier.height(2.dp))
                Text(
                    text = channelName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TvPanelOptionRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> MaterialTheme.colorScheme.surfaceContainerHigh
        selected -> MaterialTheme.colorScheme.surfaceVariant
        else -> Color.Transparent
    }
    val borderColor = if (focused) accent() else if (selected) MaterialTheme.colorScheme.outline else Color.Transparent

    Row(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clip(PanelRowShape)
            .background(bg)
            .border(if (focused) 2.dp else 1.dp, borderColor, PanelRowShape)
            .clickable(interactionSource = interaction, indication = null, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        if (selected) {
            Icon(
                imageVector = OrielIcons.Check,
                contentDescription = null,
                tint = accent(),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
