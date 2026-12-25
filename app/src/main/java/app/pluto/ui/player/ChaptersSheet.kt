package app.pluto.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pluto.core.Cue
import app.pluto.core.model.Chapter
import app.pluto.ui.AppState
import app.pluto.ui.components.ActivityIndicator
import app.pluto.ui.components.LocalSheetClose
import app.pluto.ui.components.MessageState
import app.pluto.ui.components.OrielSheet
import app.pluto.ui.components.RemoteImage
import app.pluto.ui.components.SHEET_GUTTER
import app.pluto.ui.components.SheetNote
import app.pluto.ui.components.SheetTitle
import app.pluto.ui.components.quietInk
import app.pluto.ui.haptics.Haptic
import app.pluto.ui.haptics.rememberHaptics
import app.pluto.ui.theme.TilePress
import app.pluto.util.Format
import app.pluto.util.Thumbnails

/**
 * Chapters & Ask: the list of places to jump to in this video. YouTube's own chapters first;
 * without them, timestamped lines from the description; without those, topic sections made
 * from YouTube's transcript, even when captions are off. No key and no outside service.
 */
@Composable
fun ChaptersSheet(app: AppState, onDismiss: () -> Unit) {
    val watch by app.watch.state.collectAsState()
    val videoId = watch.video?.id.orEmpty()
    val page = watch.page
    val pageChapters = page?.chapters.orEmpty()
    val description = page?.description.orEmpty()
    val captions by app.watch.captions.collectAsState()

    val given = remember(videoId, pageChapters, description) {
        when {
            pageChapters.isNotEmpty() ->
                pageChapters.distinctBy { it.startMs }
                    .sortedBy { it.startMs }

            else ->
                parseChapterLines(description)
                    .takeIf { it.isNotEmpty() }
        }
    }

    LaunchedEffect(videoId, given) {
        if (given == null && videoId.isNotBlank()) {
            app.watch.wantTranscript()
        }
    }

    val transcript = remember(captions.transcriptCues) {
        captions.transcriptCues?.let(::topicChapters)
    }

    val reading = given == null && (
        captions.tracksLoading ||
            captions.transcriptLoading ||
            (!captions.tracksLoaded && !captions.tracksFailed)
        )

    val failed = given == null && (
        captions.tracksFailed ||
            captions.transcriptFailed
        )

    val chapters = given ?: transcript.orEmpty()

    val source = chapterSource(given, pageChapters, reading, failed, transcript)
    val position = rememberPosition(app.connection, 500)
    val currentIndex by remember(chapters) { derivedStateOf { chapters.indexOfLast { it.startMs <= position.longValue } } }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (currentIndex - 1).coerceAtLeast(0))
    val haptics = rememberHaptics()

    OrielSheet(onDismiss, scrollable = false, maxHeight = 620.dp) {
        val close = LocalSheetClose.current
        SheetTitle("Chapters & Ask")
        if (source.isNotEmpty()) SheetNote(source)
        when {
            reading -> Box(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 40.dp),
                contentAlignment = Alignment.Center,
            ) {
                ActivityIndicator(size = 26.dp)
            }

            failed -> MessageState(
                "Couldn't load the transcript.",
                action = "Try again",
                onAction = app.watch::retryTranscript,
            )

            chapters.isEmpty() -> SheetNote(
                "This video has no chapters, no timestamped description and no transcript yet.",
            )

            else -> LazyColumn(
                state = list,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(
                    top = 4.dp,
                    bottom = 16.dp,
                ),
            ) {
                itemsIndexed(
                    chapters,
                    key = { _, chapter -> chapter.startMs },
                ) { i, chapter ->
                    AskRow(
                        chapter,
                        playing = i == currentIndex,
                    ) {
                        haptics.play(Haptic.Select)
                        app.connection.seekTo(chapter.startMs)
                        close {}
                    }
                }
            }
        }
    }
}

private fun chapterSource(
    given: List<Chapter>?,
    pageChapters: List<Chapter>,
    reading: Boolean,
    failed: Boolean,
    transcript: List<Chapter>?,
): String = when {
    given != null && pageChapters.isNotEmpty() -> "Chapters"
    given != null -> "Timestamps from the description"
    reading -> "Reading the transcript…"
    failed -> "Couldn't load the transcript"
    transcript != null && transcript.isNotEmpty() -> "Topics from the transcript"
    transcript != null -> "No chapters or transcript found"
    else -> ""
}

@Composable
private fun AskRow(chapter: Chapter, playing: Boolean, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(null, TilePress, role = Role.Button, onClick = onClick)
            .padding(horizontal = SHEET_GUTTER, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.clip(RoundedCornerShape(9.dp)).background(ink.copy(alpha = if (playing) 0.92f else 0.08f)).padding(horizontal = 9.dp, vertical = 5.dp),
        ) {
            Text(
                Format.durationMs(chapter.startMs),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.W600, fontFeatureSettings = "tnum"),
                color = if (playing) MaterialTheme.colorScheme.surface else ink,
            )
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                chapter.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = if (playing) FontWeight.SemiBold else FontWeight.Medium),
                color = ink.copy(alpha = if (playing) 1f else 0.86f), maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (playing) Text("Playing", style = MaterialTheme.typography.labelSmall, color = quietInk(), modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** "1:02" or "1:02:03" at the start of a line, with its title: a description's own chapters. */
private val CHAPTER_LINE = Regex("""^[\s•►▶\-–—]*((?:\d{1,2}:)?\d{1,2}:\d{2})\s*[-–—:·|]?\s*(\S.*)$""")

internal fun parseChapterLines(description: String): List<Chapter> = description.lineSequence().mapNotNull { raw ->
    val m = CHAPTER_LINE.matchEntire(raw.trim()) ?: return@mapNotNull null
    val title = m.groupValues[2].trim().trim('-', '–', '—', '|').trim()
    if (title.isEmpty() || title.length > 140) return@mapNotNull null
    Chapter(title, parseStamp(m.groupValues[1]))
}.distinctBy { it.startMs }.sortedBy { it.startMs }.toList()

internal fun parseStamp(text: String): Long {
    val parts = text.split(':').mapNotNull { it.toLongOrNull() }
    return when (parts.size) {
        2 -> (parts[0] * 60 + parts[1]) * 1000
        3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000
        else -> 0
    }
}

/** Groups cues into roughly minute-and-a-half sections, each named after its most used words. */
internal fun topicChapters(cues: List<Cue>): List<Chapter> {
    if (cues.isEmpty()) return emptyList()
    val window = 80_000L
    val maxChars = 720
    val sections = ArrayList<Pair<Long, String>>()
    var start = cues.first().startMs
    var text = StringBuilder()
    for (cue in cues) {
        if (text.isNotEmpty() && (cue.startMs - start >= window || text.length >= maxChars)) {
            sections += start to text.toString()
            start = cue.startMs
            text = StringBuilder()
        }
        text.append(cue.text).append(' ')
    }
    if (text.isNotEmpty()) sections += start to text.toString()
    return sections.mapIndexed { i, (at, body) ->
        Chapter(if (i == 0) keywordTitle(body, "Introduction") else keywordTitle(body, "Part ${i + 1}"), at)
    }
}

private val WORDS = Regex("""[A-Za-z][A-Za-z'-]{3,}""")

private val STOP = setOf(
    "about", "after", "again", "all", "also", "and", "any", "are", "because", "been", "but", "can", "could",
    "did", "does", "don't", "for", "from", "get", "going", "got", "had", "has", "have", "here", "him", "his",
    "how", "into", "it's", "just", "know", "like", "look", "make", "more", "much", "need", "now", "okay",
    "one", "only", "our", "out", "over", "really", "right", "said", "say", "see", "should", "some", "something",
    "that", "the", "their", "them", "then", "there", "these", "they", "thing", "things", "this", "those", "through",
    "time", "very", "want", "was", "way", "well", "were", "what", "when", "where", "which", "who", "why", "will",
    "with", "would", "yeah", "your", "you're", "you", "actually", "let", "lets", "let's", "take", "will", "been",
)

internal fun keywordTitle(body: String, fallback: String): String {
    val counts = WORDS.findAll(body).map { it.value.lowercase() }.filter { it.length >= 4 && it !in STOP }
        .groupingBy { it }.eachCount()
    val top = counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key.length }.thenBy { it.key })
        .take(3).map { it.key.replaceFirstChar { c -> c.uppercase() } }
    return if (top.isEmpty()) fallback else top.joinToString(" · ")
}

/** A chapter with its picture, as the watch page's description lists them. */
@Composable
internal fun ChapterRow(chapter: Chapter, videoId: String, playing: Boolean, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().clickable(null, TilePress, role = Role.Button, onClick = onClick).semantics { selected = playing }.padding(horizontal = SHEET_GUTTER, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val picture = RoundedCornerShape(12.dp)
        RemoteImage(
            chapter.thumbnail ?: Thumbnails.frame(videoId, 320),
            Modifier.width(118.dp).aspectRatio(16f / 9f).then(if (playing) Modifier.border(2.dp, ink, picture) else Modifier), picture,
        )
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(chapter.title, style = MaterialTheme.typography.titleSmall, color = if (playing) ink else ink.copy(alpha = 0.82f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(Format.durationMs(chapter.startMs) + if (playing) " · playing" else "", style = MaterialTheme.typography.labelMedium, color = quietInk(), modifier = Modifier.padding(top = 2.dp))
        }
    }
}
