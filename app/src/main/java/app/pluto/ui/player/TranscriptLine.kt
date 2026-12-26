package app.pluto.ui.player

import app.pluto.core.Cue

/** A readable paragraph beginning at the first cue's timestamp. */
internal data class TranscriptLine(
    val startMs: Long,
    val text: String,
)

private const val PAUSE_MS = 2_500L
private const val ENOUGH = 70
private const val PLENTY = 190

private val SPACES = Regex("\\s+")

/**
 * Combines rolling YouTube caption cues into readable transcript paragraphs.
 *
 * Handles repeated automatic-caption updates, long pauses, speaker changes
 * and sentence boundaries.
 */
internal fun transcriptLines(cues: List<Cue>): List<TranscriptLine> {
    if (cues.isEmpty()) return emptyList()

    val lines = ArrayList<TranscriptLine>()
    val words = StringBuilder()

    var start = 0L
    var end = 0L
    var last = ""

    fun finish() {
        if (words.isNotEmpty()) {
            lines += TranscriptLine(start, words.toString())
        }
        words.clear()
    }

    for (cue in cues) {
        val text = cue.text.replace(SPACES, " ").trim()

        // Ignore empty cues and repeated rolling auto-caption text.
        if (text.isEmpty() || (text == last && cue.startMs < end)) {
            continue
        }

        if (cue.startMs - end > PAUSE_MS || breaks(words, text)) {
            finish()
        }

        if (words.isEmpty()) {
            start = cue.startMs
        } else {
            words.append(' ')
        }

        words.append(text)

        end = cue.endMs
        last = text
    }

    finish()
    return lines
}

private fun breaks(words: CharSequence, next: String): Boolean {
    val sentence =
        words.length >= ENOUGH && words.last() in ".?!…。？！"

    val speaker =
        next.startsWith(">>") || next.startsWith("- ")

    return sentence || speaker || words.length + next.length > PLENTY
}

/** Case-insensitive filtering, preserving the original chronological order. */
internal fun filterTranscriptLines(
    lines: List<TranscriptLine>,
    query: String,
): List<TranscriptLine> {
    val term = query.trim()
    return if (term.isEmpty()) {
        lines
    } else {
        lines.filter { it.text.contains(term, ignoreCase = true) }
    }
}

internal enum class TranscriptAvailability {
    LOADING,
    NO_CAPTIONS,
    FAILED,
    READY,
}

internal fun CaptionsState.transcriptAvailability(): TranscriptAvailability =
    when {
        tracksLoading || transcriptLoading ||
            (!tracksLoaded && !tracksFailed) ->
            TranscriptAvailability.LOADING

        tracksFailed || transcriptFailed ->
            TranscriptAvailability.FAILED

        tracks.isEmpty() ->
            TranscriptAvailability.NO_CAPTIONS

        transcriptCues == null ->
            TranscriptAvailability.LOADING

        else ->
            TranscriptAvailability.READY
    }
