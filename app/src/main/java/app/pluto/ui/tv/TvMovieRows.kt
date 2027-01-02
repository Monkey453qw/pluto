package app.pluto.ui.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import app.pluto.ui.i18n.Text
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.HomeUiState
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.PosterShape
import com.nuvio.app.features.streams.AddonStreamGroup
import com.nuvio.app.features.streams.StreamAutoPlayMode
import com.nuvio.app.features.streams.StreamAutoPlaySelector
import com.nuvio.app.features.streams.StreamAutoPlaySource
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.watchprogress.WatchProgressEntry

data class TvMovieCardItem(
    val id: String,
    val type: String,
    val title: String,
    val poster: String? = null,
    val backdrop: String? = null,
    val year: String? = null,
    val runtime: String? = null,
    val rating: String? = null,
    val overview: String? = null,
    val progress: Float? = null,
    val isLandscape: Boolean = false,
) {
    val subtitle: String?
        get() = TvMovieCatalogLogic.formatMetaSubtitle(year = year, runtime = null, rating = rating)
}

data class TvMovieRow(
    val key: String,
    val title: String,
    val items: List<TvMovieCardItem>,
)

data class TvMovieRowsConfig(
    val rows: List<TvMovieRow>,
    val rememberedKey: String?,
    val shouldEnterContent: Boolean,
    val onEnterConsumed: () -> Unit,
    val onItemFocused: (String) -> Unit,
    val onMoveLeftToRail: () -> Unit,
    val onItemClick: (TvMovieCardItem) -> Unit,
)

data class TvStreamSelectionConfig(
    val mode: StreamAutoPlayMode,
    val regexPattern: String,
    val source: StreamAutoPlaySource,
    val installedAddonNames: Set<String>,
    val selectedAddons: Set<String>,
    val selectedPlugins: Set<String>,
    val debridEnabled: Boolean,
    val activeResolverProviderId: String?,
)

private data class MovieItemRef(
    val rowIndex: Int,
    val itemIndex: Int,
    val key: String,
)

private const val MAX_CONTINUE_WATCHING = 20
private const val MAX_SECTION_ITEMS = 30
const val TV_MOVIES_MISSING_PROVIDERS =
    "No movie providers configured yet. Open Movies on your phone once to set them up, then try again."
const val TV_MOVIES_EMPTY = "No movies available right now."
const val TV_MOVIES_SIGN_IN = "Sign in to load your movie catalog."

object TvMovieCatalogLogic {
    fun buildRows(
        continueWatching: List<WatchProgressEntry>,
        sections: List<HomeCatalogSection>,
    ): List<TvMovieRow> = buildList {
        val cwItems = continueWatching
            .asSequence()
            .filter { !it.isEffectivelyCompleted && it.parentMetaId.isNotBlank() }
            .distinctBy { "${it.parentMetaType}:${it.parentMetaId}" }
            .take(MAX_CONTINUE_WATCHING)
            .map { entry ->
                TvMovieCardItem(
                    id = entry.parentMetaId,
                    type = entry.parentMetaType,
                    title = entry.title,
                    poster = entry.poster,
                    backdrop = entry.background ?: entry.episodeThumbnail,
                    progress = entry.progressFraction.takeIf { it > 0f },
                    isLandscape = true,
                )
            }
            .toList()
        if (cwItems.isNotEmpty()) {
            add(TvMovieRow(key = "movies-continue", title = "Continue watching", items = cwItems))
        }
        sections.forEach { section ->
            val items = section.items
                .asSequence()
                .filter { it.id.isNotBlank() }
                .distinctBy { "${it.type}:${it.id}" }
                .take(MAX_SECTION_ITEMS)
                .map { preview -> preview.toCardItem() }
                .toList()
            if (items.isNotEmpty()) {
                add(TvMovieRow(key = "movies-${section.key}", title = section.title, items = items))
            }
        }
    }

    fun resolveCatalogState(
        hasEnabledAddons: Boolean,
        authRequired: Boolean,
        homeState: HomeUiState,
        onRetry: () -> Unit,
    ): TvContentState = when {
        authRequired -> TvContentState.Error(TV_MOVIES_SIGN_IN, onRetry)
        !hasEnabledAddons -> TvContentState.Empty(TV_MOVIES_MISSING_PROVIDERS, actionLabel = "Try again", onAction = onRetry)
        homeState.isLoading -> TvContentState.Loading
        homeState.errorMessage != null -> errorToTvContentState(homeState.errorMessage.orEmpty(), onRetry)
        else -> TvContentState.Empty(TV_MOVIES_EMPTY, actionLabel = "Try again", onAction = onRetry)
    }

    fun formatMetaSubtitle(
        year: String?,
        runtime: String?,
        rating: String?,
    ): String? {
        val ratingLabel = rating?.trim()?.takeIf { it.isNotEmpty() }?.let { "★ $it" }
        val parts = listOfNotNull(
            year?.trim()?.takeIf { it.isNotEmpty() },
            runtime?.trim()?.takeIf { it.isNotEmpty() },
            ratingLabel,
        )
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    fun resolvePlayLabel(progress: WatchProgressEntry?): String {
        val resumable = progress != null && !progress.isEffectivelyCompleted && progress.lastPositionMs > 0L
        return if (resumable) "Resume" else "Play"
    }

    fun orderAndFilterPlayable(
        groups: List<AddonStreamGroup>,
        installedOrder: List<String>,
    ): List<StreamItem> = StreamAutoPlaySelector
        .orderAddonStreams(groups = groups, installedOrder = installedOrder)
        .flatMap { it.streams }
        .filter { it.playableDirectUrl != null || it.youTubeIdToResolve != null }

    fun pickPlayableStream(
        groups: List<AddonStreamGroup>,
        addons: List<ManagedAddon>,
        config: TvStreamSelectionConfig,
    ): StreamItem? {
        val installedOrder = addons.mapNotNull { it.manifest?.name?.takeIf(String::isNotBlank) }
        val playable = orderAndFilterPlayable(groups, installedOrder)
        if (playable.isEmpty()) return null
        val selected = if (config.mode != StreamAutoPlayMode.MANUAL) {
            StreamAutoPlaySelector.selectAutoPlayStream(
                streams = playable,
                mode = config.mode,
                regexPattern = config.regexPattern,
                source = config.source,
                installedAddonNames = config.installedAddonNames,
                selectedAddons = config.selectedAddons,
                selectedPlugins = config.selectedPlugins,
                debridEnabled = config.debridEnabled,
                activeResolverProviderId = config.activeResolverProviderId,
            )
        } else {
            null
        }
        return selected ?: playable.firstOrNull { it.playableDirectUrl != null } ?: playable.first()
    }
}

private fun MetaPreview.toCardItem(): TvMovieCardItem = TvMovieCardItem(
    id = id,
    type = type,
    title = name,
    poster = poster,
    backdrop = landscapePoster ?: banner,
    year = releaseInfo,
    runtime = runtime,
    rating = imdbRating,
    overview = description,
    isLandscape = posterShape == PosterShape.Landscape,
)

@Composable
fun TvMovieRows(
    config: TvMovieRowsConfig,
    modifier: Modifier = Modifier,
) {
    val columnState = rememberLazyListState()
    val rowStates = remember { HashMap<String, LazyListState>() }
    val itemRequesters = remember { HashMap<String, FocusRequester>() }
    val allRefs = remember(config.rows) {
        buildList {
            config.rows.forEachIndexed { rowIndex, row ->
                row.items.forEachIndexed { itemIndex, item ->
                    add(MovieItemRef(rowIndex, itemIndex, "${row.key}:${item.type}:${item.id}"))
                }
            }
        }
    }

    LaunchedEffect(config.shouldEnterContent, allRefs, config.rememberedKey) {
        if (!config.shouldEnterContent || allRefs.isEmpty()) return@LaunchedEffect
        val target = allRefs.firstOrNull { it.key == config.rememberedKey } ?: allRefs.first()
        val rowKey = config.rows[target.rowIndex].key
        columnState.scrollToItem(target.rowIndex)
        rowStates.getOrPut(rowKey) { LazyListState() }.scrollToItem(target.itemIndex)
        withFrameNanos { }
        itemRequesters[target.key]?.let { runCatching { it.requestFocus() } }
        config.onEnterConsumed()
    }

    LazyColumn(
        state = columnState,
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(22.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        itemsIndexed(config.rows, key = { _, row -> row.key }) { _, row ->
            val rowState = remember(row.key) { rowStates.getOrPut(row.key) { LazyListState() } }
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = row.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Spacer(Modifier.height(10.dp))
                LazyRow(
                    state = rowState,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    itemsIndexed(row.items, key = { _, item -> "${row.key}:${item.type}:${item.id}" }) { idx, item ->
                        val itemKey = "${row.key}:${item.type}:${item.id}"
                        val req = remember(itemKey) { itemRequesters.getOrPut(itemKey) { FocusRequester() } }
                        TvMovieCard(
                            item = item,
                            onClick = { config.onItemClick(item) },
                            focusRequester = req,
                            onFocused = { config.onItemFocused(itemKey) },
                            onMoveLeft = if (idx == 0) config.onMoveLeftToRail else null,
                        )
                    }
                }
            }
        }
    }
}
