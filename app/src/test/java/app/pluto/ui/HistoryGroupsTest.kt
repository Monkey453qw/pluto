package app.pluto.ui

import app.pluto.core.model.Video
import app.pluto.data.WatchEntry
import app.pluto.ui.screens.HistoryModel
import app.pluto.ui.screens.splitHistory
import java.util.Calendar
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import app.pluto.ui.Fixtures

class HistoryGroupsTest {
    private val zone = TimeZone.getDefault()

    @Before fun newYork() = TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))

    @After fun restore() = TimeZone.setDefault(zone)

    private fun at(month: Int, day: Int, hour: Int) = Calendar.getInstance().apply { clear(); set(2026, month - 1, day, hour, 0) }.timeInMillis

    /** New York's clocks went forward on 8 March 2026, a 23-hour day. */
    @Test fun shortsAreSplitBeforeNormalHistoryGroupingAndUseTheSameSearch() {
        val entries = listOf(
            WatchEntry(Fixtures.short(0), at(3, 9, 8)),
            WatchEntry(Fixtures.video(0), at(3, 9, 7)),
            WatchEntry(Fixtures.short(1), at(3, 8, 8)),
        )
        val all = splitHistory(entries, "")
        assertEquals(listOf("sho0000000", "sho0000001"), all.shorts.map { it.video.id })
        assertEquals(listOf("vid0000000"), all.videos.map { it.video.id })

        val filtered = splitHistory(entries, "wood")
        assertEquals(listOf("sho0000001"), filtered.shorts.map { it.video.id })
        assertEquals(emptyList<String>(), filtered.videos.map { it.video.id })
    }

    @Test fun daysAreCountedAcrossAClockChange() {
        val history = listOf(WatchEntry(Video("a", "A"), at(3, 8, 20)), WatchEntry(Video("b", "B"), at(3, 7, 20)))
        assertEquals(listOf("Yesterday", "This week"), HistoryModel.group(history, "", now = at(3, 9, 10)).map { it.first })
    }
}
