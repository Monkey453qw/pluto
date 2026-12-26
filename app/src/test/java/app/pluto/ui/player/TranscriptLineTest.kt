package app.pluto.ui.player

import app.pluto.core.Cue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptLineTest {

    @Test
    fun joinsCuesIntoReadableParagraphs() {
        val result = transcriptLines(
            listOf(
                Cue(0, 900, "Hello"),
                Cue(1_000, 1_800, "there."),
                Cue(6_000, 7_000, "Next part"),
            ),
        )

        assertEquals(
            listOf(
                TranscriptLine(0, "Hello there."),
                TranscriptLine(6_000, "Next part"),
            ),
            result,
        )
    }

    @Test
    fun ignoresRepeatedRollingAutomaticCaption() {
        val result = transcriptLines(
            listOf(
                Cue(0, 1_000, "Rolling words"),
                Cue(500, 1_200, "Rolling words"),
                Cue(1_300, 2_000, "are finished"),
            ),
        )

        assertEquals(
            listOf(
                TranscriptLine(
                    0,
                    "Rolling words are finished",
                ),
            ),
            result,
        )
    }

    @Test
    fun separatesSpeakers() {
        val result = transcriptLines(
            listOf(
                Cue(0, 1_000, "First speaker"),
                Cue(1_100, 2_000, ">>Second speaker"),
            ),
        )

        assertEquals(2, result.size)
        assertEquals("First speaker", result[0].text)
        assertEquals(">>Second speaker", result[1].text)
    }

    @Test
    fun separatesLongSentencesAtPunctuation() {
        val first = "A".repeat(70) + "."

        val result = transcriptLines(
            listOf(
                Cue(0, 1_000, first),
                Cue(1_100, 2_000, "Next sentence"),
            ),
        )

        assertEquals(2, result.size)
        assertEquals(first, result[0].text)
        assertEquals("Next sentence", result[1].text)
    }

    @Test
    fun separatesParagraphsThatWouldBecomeTooLong() {
        val first = "A".repeat(100)
        val second = "B".repeat(100)

        val result = transcriptLines(
            listOf(
                Cue(0, 1_000, first),
                Cue(1_100, 2_000, second),
            ),
        )

        assertEquals(2, result.size)
    }

    @Test
    fun normalizesWhitespace() {
        val result = transcriptLines(
            listOf(
                Cue(0, 1_000, "  Hello   "),
                Cue(1_100, 2_000, "  world  "),
            ),
        )

        assertEquals(
            listOf(TranscriptLine(0, "Hello world")),
            result,
        )
    }

    @Test
    fun emptyCuesProduceNoLines() {
        assertTrue(transcriptLines(emptyList()).isEmpty())
    }

    @Test
    fun searchIsCaseInsensitive() {
        val lines = listOf(
            TranscriptLine(0, "The Pluto project"),
            TranscriptLine(1_000, "A different subject"),
            TranscriptLine(2_000, "Building PLUTO"),
        )

        assertEquals(
            listOf(lines[0], lines[2]),
            filterTranscriptLines(lines, "pluto"),
        )
    }

    @Test
    fun emptySearchReturnsEveryLine() {
        val lines = listOf(
            TranscriptLine(0, "First"),
            TranscriptLine(1_000, "Second"),
        )

        assertEquals(lines, filterTranscriptLines(lines, ""))
        assertEquals(lines, filterTranscriptLines(lines, "   "))
    }

    @Test
    fun missingSearchResultsReturnEmptyList() {
        val lines = listOf(
            TranscriptLine(0, "First"),
            TranscriptLine(1_000, "Second"),
        )

        assertTrue(
            filterTranscriptLines(lines, "missing").isEmpty(),
        )
    }

    @Test
    fun distinguishesUnloadedCaptionsFromNoCaptions() {
        assertEquals(
            TranscriptAvailability.LOADING,
            CaptionsState().transcriptAvailability(),
        )

        assertEquals(
            TranscriptAvailability.NO_CAPTIONS,
            CaptionsState(
                tracksLoaded = true,
            ).transcriptAvailability(),
        )
    }

    @Test
    fun distinguishesTrackFailure() {
        assertEquals(
            TranscriptAvailability.FAILED,
            CaptionsState(
                tracksFailed = true,
            ).transcriptAvailability(),
        )
    }

    @Test
    fun distinguishesCueFailure() {
        assertEquals(
            TranscriptAvailability.FAILED,
            CaptionsState(
                tracksLoaded = true,
                tracks = listOf(
                    app.pluto.core.CaptionTrack(
                        languageCode = "en",
                        name = "English",
                        isAuto = false,
                        url = "https://www.youtube.com/api/timedtext?v=test",
                    ),
                ),
                transcriptFailed = true,
            ).transcriptAvailability(),
        )
    }

    @Test
    fun loadedTranscriptIsReadyEvenWhenItContainsNoText() {
        assertEquals(
            TranscriptAvailability.READY,
            CaptionsState(
                tracksLoaded = true,
                tracks = listOf(
                    app.pluto.core.CaptionTrack(
                        languageCode = "en",
                        name = "English",
                        isAuto = false,
                        url = "https://www.youtube.com/api/timedtext?v=test",
                    ),
                ),
                transcriptCues = emptyList(),
            ).transcriptAvailability(),
        )
    }

    @Test
    fun loadingCueRequestTakesPrecedenceOverLoadedTracks() {
        assertEquals(
            TranscriptAvailability.LOADING,
            CaptionsState(
                tracksLoaded = true,
                tracks = listOf(
                    app.pluto.core.CaptionTrack(
                        languageCode = "en",
                        name = "English",
                        isAuto = false,
                        url = "https://www.youtube.com/api/timedtext?v=test",
                    ),
                ),
                transcriptLoading = true,
            ).transcriptAvailability(),
        )
    }
}
