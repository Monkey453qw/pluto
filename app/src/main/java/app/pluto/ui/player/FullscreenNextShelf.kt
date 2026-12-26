package app.pluto.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pluto.core.model.Video
import app.pluto.playback.QueueEntry
import app.pluto.ui.AppState
import app.pluto.ui.components.LoadingRow
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.VideoRow
import app.pluto.ui.glass.videoGlass
import app.pluto.ui.theme.DarkIsland

/**
 * A shelf over the fullscreen picture.
 *
 * Queue entries are played by seeking the existing player timeline, preserving
 * the current queue. Suggested videos use AppState.openVideo(), the same
 * handoff and connection path as the rest of Pluto.
 */
@Composable
internal fun FullscreenNextShelf(
    app: AppState,
    currentVideo: Video,
    open: Boolean,
    onDismiss: () -> Unit,
) {
    val queue by app.connection.queue.collectAsState()
    val currentIndex by app.connection.currentIndex.collectAsState()
    val watch by app.watch.state.collectAsState()

    val dismissNow = rememberUpdatedState(onDismiss)
    val density = LocalDensity.current

    val queued = remember(queue, currentIndex, currentVideo.id) {
        val currentPosition = queue.indexOfFirst { it.index == currentIndex }
        if (currentPosition < 0) {
            emptyList()
        } else {
            queue.drop(currentPosition + 1)
                .filter { it.video.id != currentVideo.id }
        }
    }

    val queuedIds = remember(queued) {
        queued.mapTo(HashSet()) { it.video.id }
    }

    val suggestions = remember(watch.related, queuedIds, currentVideo.id) {
        watch.related
            .filterIsInstance<Video>()
            .filterNot { it.isShort }
            .filterNot { it.id == currentVideo.id || it.id in queuedIds }
            .distinctBy(Video::id)
    }

    DarkIsland {
        AnimatedVisibility(
            visible = open,
            enter = enterMotion(
                slideInVertically { it } + fadeIn(),
            ),
            exit = exitMotion(
                slideOutVertically { it } + fadeOut(),
            ),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.38f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    onDismiss()
                },
        ) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(0.68f)
                    .videoGlass(
                        RoundedCornerShape(
                            topStart = 26.dp,
                            topEnd = 26.dp,
                        ),
                        0.9f,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {},
            ) {
                // Pulling down on the handle dismisses the shelf without stealing
                // vertical scrolling from the video rows.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .pointerInput(Unit) {
                            var pulled = 0f
                            detectVerticalDragGestures(
                                onVerticalDrag = { change, amount ->
                                    if (amount > 0f) {
                                        pulled += amount
                                        change.consume()
                                    }
                                },
                                onDragEnd = {
                                    if (pulled >= with(density) { 64.dp.toPx() }) {
                                        dismissNow.value()
                                    }
                                },
                                onDragCancel = {
                                    pulled = 0f
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.32f),
                            )
                            .fillMaxWidth(0.1f)
                            .height(4.dp),
                    )
                }

                ShelfHeader(onDismiss)
                ShelfBody(
                    app = app,
                    watch = watch,
                    queued = queued,
                    suggestions = suggestions,
                    onDismiss = onDismiss,
                )
            }
        }
        }
    }
}

@Composable
private fun ShelfHeader(onDismiss: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(
                start = 20.dp,
                end = 20.dp,
                top = 2.dp,
                bottom = 12.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            OrielIcons.Next,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(19.dp),
        )

        Text(
            "What's next",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .padding(start = 9.dp),
        )

        Text(
            "×",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    onDismiss()
                }
                .padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun ShelfBody(
    app: AppState,
    watch: WatchState,
    queued: List<QueueEntry>,
    suggestions: List<Video>,
    onDismiss: () -> Unit,
) {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    item(key = "next-queue-heading") {
                        ShelfHeading("In queue")
                    }

                    if (queued.isEmpty()) {
                        item(key = "next-queue-empty") {
                            ShelfNote("No queued videos.")
                        }
                    } else {
                        items(
                            items = queued,
                            key = { entry -> "queued-${entry.index}" },
                        ) { entry ->
                            QueuedVideoRow(
                                entry = entry,
                                onClick = {
                                    val player = app.connection.player
                                    if (player != null) {
                                        player.seekTo(entry.index, 0L)
                                        player.play()
                                    } else {
                                        app.openVideo(entry.video, expand = false)
                                    }
                                    onDismiss()
                                },
                            )
                        }
                    }

                    item(key = "next-suggested-heading") {
                        ShelfHeading("Suggested")
                    }

                    if (suggestions.isEmpty()) {
                        if (watch.loading || watch.loadingMore) {
                            item(key = "next-suggested-loading") {
                                LoadingRow()
                            }
                        } else {
                            item(key = "next-suggested-empty") {
                                ShelfNote("No suggestions yet.")
                            }
                        }
                    } else {
                        items(
                            items = suggestions,
                            key = { video -> "suggested-${video.id}" },
                        ) { video ->
                            VideoRow(
                                video = video,
                                thumbWidth = 116.dp,
                                onClick = {
                                    app.openVideo(video, expand = false)
                                    onDismiss()
                                },
                            )
                        }
                    }

                    if (watch.loadingMore) {
                        item(key = "next-suggested-more") {
                            LoadingRow()
                        }
                    }
                }
}

@Composable
private fun ShelfHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(
            start = 20.dp,
            end = 20.dp,
            top = 12.dp,
            bottom = 6.dp,
        ),
    )
}

@Composable
private fun ShelfNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(
            horizontal = 20.dp,
            vertical = 12.dp,
        ),
    )
}

@Composable
private fun QueuedVideoRow(
    entry: QueueEntry,
    onClick: () -> Unit,
) {
    VideoRow(
        video = entry.video,
        thumbWidth = 116.dp,
        onClick = onClick,
    )
}
