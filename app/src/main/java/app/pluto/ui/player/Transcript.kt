package app.pluto.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pluto.core.model.Video
import app.pluto.ui.AppState
import app.pluto.ui.components.LoadingRow
import app.pluto.ui.components.MessageState
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.SHEET_GUTTER
import app.pluto.ui.components.quietInk
import app.pluto.ui.components.veil
import app.pluto.ui.haptics.Haptic
import app.pluto.ui.haptics.rememberHaptics
import app.pluto.ui.theme.LocalReduceAnimation
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accent
import app.pluto.util.Format
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * The transcript inside the watch page's existing liquid panel.
 * It consumes WatchModel's caption state and never fetches captions itself.
 */
@Composable
internal fun TranscriptPanel(
    app: AppState,
    video: Video,
    list: LazyListState,
) {
    val captions by app.watch.captions.collectAsState()

    var query by rememberSaveable(video.id) {
        mutableStateOf("")
    }

    LaunchedEffect(video.id) {
        app.watch.wantTranscript()
    }

    val lines = remember(captions.transcriptCues) {
        captions.transcriptCues?.let(::transcriptLines)
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(bottom = 8.dp)
            .windowInsetsPadding(WindowInsets.ime),
    ) {
        when (captions.transcriptAvailability()) {
            TranscriptAvailability.LOADING -> {
                LoadingRow()
            }

            TranscriptAvailability.NO_CAPTIONS -> {
                MessageState("This video has no captions to read.")
            }

            TranscriptAvailability.FAILED -> {
                MessageState(
                    "Couldn't load the transcript.",
                    action = "Try again",
                    onAction = app.watch::retryTranscript,
                )
            }

            TranscriptAvailability.READY -> {
                val all = lines.orEmpty()

                if (all.isEmpty()) {
                    MessageState("No readable transcript text is available.")
                } else {
                    TranscriptSearch(
                        query = query,
                        onQuery = { query = it },
                    )

                    TranscriptLines(
                        app = app,
                        all = all,
                        query = query,
                        list = list,
                    )
                }
            }
        }
    }
}

@Composable
private fun TranscriptSearch(
    query: String,
    onQuery: (String) -> Unit,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val shape = RoundedCornerShape(50.dp)

    Row(
        Modifier
            .fillMaxWidth()
            .padding(
                horizontal = SHEET_GUTTER - 4.dp,
                vertical = 6.dp,
            )
            .clip(shape)
            .background(veil())
            .heightIn(min = 46.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            OrielIcons.Search,
            null,
            tint = quietInk(),
            modifier = Modifier.size(18.dp),
        )

        Box(
            Modifier
                .weight(1f)
                .padding(horizontal = 11.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (query.isEmpty()) {
                Text(
                    "Find in the transcript",
                    style = MaterialTheme.typography.bodyMedium,
                    color = quietInk(),
                    maxLines = 1,
                )
            }

            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = ink,
                ),
                cursorBrush = SolidColor(accent()),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (query.isNotEmpty()) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Clear transcript search",
                    ) {
                        onQuery("")
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    OrielIcons.Close,
                    "Clear search",
                    tint = quietInk(),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun TranscriptLines(
    app: AppState,
    all: List<TranscriptLine>,
    query: String,
    list: LazyListState,
) {
    val shown = remember(all, query) {
        filterTranscriptLines(all, query)
    }

    if (shown.isEmpty()) {
        MessageState("No transcript lines match your search.")
        return
    }

    val position = rememberPosition(app.connection, 300)

    val playing by remember(all) {
        derivedStateOf {
            all.indexOfLast { it.startMs <= position.longValue }
        }
    }
    val currentPlaying by rememberUpdatedState(playing)

    val follows = remember(all, query) {
        mutableStateOf(true)
    }

    val scope = rememberCoroutineScope()
    val reduce = LocalReduceAnimation.current
    val haptics = rememberHaptics()

    // Start around the current spoken line when the transcript opens.
    LaunchedEffect(all, query) {
        if (query.isEmpty()) {
            list.scrollToItem((playing - 1).coerceAtLeast(0))
        } else {
            list.scrollToItem(0)
        }
        follows.value = query.isEmpty()
    }

    // Scrolling away from the playing line suspends automatic following.
    LaunchedEffect(list, all, query) {
        snapshotFlow { list.isScrollInProgress }
            .drop(1)
            .collect { moving ->
                if (!moving && query.isEmpty()) {
                    val visible = list.layoutInfo.visibleItemsInfo
                        .any { it.index == currentPlaying - 1 || it.index == currentPlaying }

                    follows.value = visible
                }
            }
    }

    // Follow playback only while the current line remains in view.
    LaunchedEffect(playing, query) {
        if (query.isNotEmpty() || playing < 0) return@LaunchedEffect
        if (list.isScrollInProgress) return@LaunchedEffect

        val visible = list.layoutInfo.visibleItemsInfo
            .any { it.index == playing - 1 || it.index == playing }

        if (visible) {
            follows.value = true
        }

        if (follows.value) {
            val target = (playing - 1).coerceAtLeast(0)
            list.goToPlaying(target, reduce)
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = list,
            contentPadding = PaddingValues(
                top = 4.dp,
                bottom = 54.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(
                items = shown,
                key = {
                    "${it.startMs}:${it.text.hashCode()}"
                },
                contentType = { "transcript-line" },
            ) { line ->
                TranscriptLineRow(
                    line = line,
                    playing = all.getOrNull(playing)?.startMs == line.startMs,
                    query = query,
                ) {
                    haptics.play(Haptic.Select)
                    app.connection.seekTo(line.startMs)
                }
            }
        }

        if (query.isEmpty() && !follows.value) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(50))
                    .background(veil())
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Return to the playing line",
                    ) {
                        follows.value = true
                        scope.launch {
                            val target = (playing - 1).coerceAtLeast(0)
                            list.goToPlaying(target, reduce)
                        }
                    }
                    .padding(horizontal = 17.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Now playing",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

private suspend fun LazyListState.goToPlaying(target: Int, instant: Boolean) {
    if (instant) scrollToItem(target) else animateScrollToItem(target)
}

@Composable
private fun TranscriptLineRow(
    line: TranscriptLine,
    playing: Boolean,
    query: String,
    onClick: () -> Unit,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val mark = accent()

    val words = remember(line.text, query) {
        markedTranscript(line.text, query, mark)
    }

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(
                if (playing) mark.copy(alpha = 0.105f)
                else Color.Transparent,
            )
            .clickable(
                null,
                TilePress,
                role = Role.Button,
                onClickLabel = "Play from this transcript line",
                onClick = onClick,
            )
            .semantics {
                selected = playing
            }
            .heightIn(min = 48.dp)
            .padding(
                horizontal = SHEET_GUTTER,
                vertical = 10.dp,
            ),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            Format.durationMs(line.startMs),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (playing) FontWeight.SemiBold
                else FontWeight.Normal,
                fontFeatureSettings = "tnum",
            ),
            color = if (playing) ink else quietInk(),
            modifier = Modifier
                .widthIn(min = 48.dp)
                .padding(top = 3.dp, end = 10.dp),
        )

        Text(
            words,
            style = MaterialTheme.typography.bodyLarge.copy(
                lineHeight = 23.sp,
                fontWeight = if (playing) FontWeight.Medium
                else FontWeight.Normal,
            ),
            color = if (playing) ink
            else ink.copy(alpha = 0.82f),
            modifier = Modifier.weight(1f),
        )
    }
}

private fun markedTranscript(
    text: String,
    query: String,
    mark: androidx.compose.ui.graphics.Color,
) = buildAnnotatedString {
    append(text)

    val term = query.trim()
    if (term.isEmpty()) return@buildAnnotatedString

    var at = text.indexOf(term, ignoreCase = true)

    while (at >= 0) {
        addStyle(
            SpanStyle(
                background = mark.copy(alpha = 0.32f),
                fontWeight = FontWeight.SemiBold,
            ),
            at,
            at + term.length,
        )

        at = text.indexOf(
            term,
            at + term.length,
            ignoreCase = true,
        )
    }
}
