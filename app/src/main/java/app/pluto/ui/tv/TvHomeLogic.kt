package app.pluto.ui.tv

import app.pluto.core.model.Chip
import app.pluto.core.model.Feed
import app.pluto.data.HomeComposer
import app.pluto.data.WatchEntry
import app.pluto.ui.screens.resumed

const val TV_HOME_GREETING = "Have a look, I picked these for you"
const val TV_HOME_ALL_CATEGORY = "All"
private const val MAX_CONTINUE_WATCHING = 12

object TvHomeLogic {
    /**
     * Orders Home shelves to match the TV layout:
     * 1. Feed videos for the active category / Home feed
     * 2. Shorts shelf (horizontal tall tiles)
     * 3. Continue Watching from local history
     * 4. Remaining feed rows (channels, posts, playlists)
     */
    fun composeHomeRows(
        feed: Feed?,
        history: List<WatchEntry>,
        positions: Map<String, Long>,
        keyPrefix: String = "home",
    ): List<TvFeedRow> {
        val rawRows = feed?.let { feedToTvRows(it, keyPrefix) }.orEmpty()
        val videoRows = ArrayList<TvFeedRow>()
        val shortsRows = ArrayList<TvFeedRow>()
        val otherRows = ArrayList<TvFeedRow>()
        for (row in rawRows) {
            when {
                row is TvFeedRow.Shorts || (row is TvFeedRow.Videos && row.isShorts) -> shortsRows += row
                row is TvFeedRow.Videos -> videoRows += row
                else -> otherRows += row
            }
        }
        val continueItems = history
            .asSequence()
            .map { it.video.resumed(positions[it.video.id]) }
            .filter { it.id.isNotBlank() && !it.isShort }
            .distinctBy { it.id }
            .take(MAX_CONTINUE_WATCHING)
            .toList()
        val continueRow = if (continueItems.isNotEmpty()) {
            listOf(TvFeedRow.Videos(key = "$keyPrefix-continue", title = "Continue watching", items = continueItems))
        } else {
            emptyList()
        }
        return videoRows + shortsRows + continueRow + otherRows
    }

    fun categoryChips(
        signedIn: Boolean,
        baseChips: List<Chip>,
        selected: String?,
    ): List<Chip> {
        val source = if (signedIn && baseChips.isNotEmpty()) baseChips else HomeComposer.chips()
        return source.mapIndexed { index, chip ->
            val isSelected = if (selected == null) index == 0 else chip.title == selected
            chip.copy(selected = isSelected)
        }
    }

    fun activeCategoryLabel(chips: List<Chip>, selected: String?): String =
        selected?.takeIf { it.isNotBlank() }
            ?: chips.firstOrNull { it.selected }?.title
            ?: TV_HOME_ALL_CATEGORY

    fun resolveCategorySelection(
        chip: Chip,
        firstChip: Chip?,
        currentSelected: String?,
    ): String? =
        if (chip.title == firstChip?.title || chip.title == currentSelected || chip.title == TV_HOME_ALL_CATEGORY) {
            null
        } else {
            chip.title
        }
}
