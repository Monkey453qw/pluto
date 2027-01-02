package app.pluto.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.pluto.core.YouTube
import app.pluto.core.model.Chip
import app.pluto.core.model.Feed
import app.pluto.core.model.Video
import app.pluto.data.HomeComposer
import app.pluto.graph
import app.pluto.ui.screens.FeedModel
import app.pluto.ui.screens.HomeSeen
import app.pluto.ui.screens.accountOwner
import app.pluto.ui.screens.collectSlice
import app.pluto.ui.screens.freshHome

@Composable
internal fun TvHomeScreen(
    rememberedKey: String?,
    shouldEnterContent: Boolean,
    onEnterConsumed: () -> Unit,
    emptyFocusRequester: FocusRequester,
    onItemFocused: (String) -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
    modifier: Modifier = Modifier,
    onShortClick: ((Video, List<Video>) -> Unit)? = null,
) {
    val context = LocalContext.current
    val graph = context.graph
    val signedIn by graph.account.signedIn.collectAsState()
    val account by graph.account.account.collectAsState()
    val profile by graph.account.active.collectAsState()
    val showPlaylists by graph.settings.state.collectSlice { it.homePlaylists }
    val library by graph.library.state.collectAsState()
    val openUtility = LocalTvUtilityOpener.current
    val homeSeen = remember(profile.id, signedIn) { HomeSeen(context, "${profile.id}_$signedIn") }
    val model = rememberTvHomeModel(graph, profile.id, signedIn, homeSeen)
    val state by model.state.collectAsState()
    LaunchedEffect(state.feed, homeSeen) { state.feed?.let(homeSeen::record) }
    val owner = accountOwner(account)
    LaunchedEffect(model, owner) {
        if (owner == null || model.owner == owner) return@LaunchedEffect
        val before = model.owner
        model.owner = owner
        if (before != null) { model.selectedChip = null; model.reload(fresh = true) }
    }

    var selected by model::selectedChip
    val baseChips = model.baseChips.ifEmpty { state.feed?.takeIf { selected == null }?.chips.orEmpty() }
    val chips = remember(signedIn, baseChips, selected) { TvHomeLogic.categoryChips(signedIn, baseChips, selected) }
    val categoryLabel = TvHomeLogic.activeCategoryLabel(chips, selected)
    var dropdownOpen by remember { mutableStateOf(false) }
    var enterShelvesSignal by remember { mutableIntStateOf(0) }
    val searchRequester = remember { FocusRequester() }
    val dropdownRequester = remember { FocusRequester() }

    LaunchedEffect(shouldEnterContent) {
        if (!shouldEnterContent) return@LaunchedEffect
        withFrameNanos { }
        if (rememberedKey != null) enterShelvesSignal++ else runCatching { searchRequester.requestFocus() }
        onEnterConsumed()
    }
    BackHandler(enabled = dropdownOpen) {
        dropdownOpen = false
        runCatching { dropdownRequester.requestFocus() }
    }

    val shownFeed = remember(state.feed, showPlaylists) {
        state.feed?.let { raw -> if (showPlaylists) raw else HomeComposer.dropPlaylists(raw) }
    }
    val rows = remember(shownFeed, library.history, library.positions) {
        TvHomeLogic.composeHomeRows(shownFeed, library.history, library.positions, keyPrefix = "home")
    }
    val onRetry: () -> Unit = {
        val activeChip = chips.firstOrNull { it.selected && it.title == selected }
        model.reload(true, tvHomeCategoryLoader(graph, signedIn, activeChip), key = activeChip?.title)
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .let { if (dropdownOpen) it.focusProperties { canFocus = false } else it },
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TvHomeTopBar(
                searchRequester = searchRequester,
                onOpenSearch = { openUtility?.invoke(TvUtilityScreen.SEARCH) },
                onMoveLeftToRail = onMoveLeftToRail,
                onMoveDown = { runCatching { dropdownRequester.requestFocus() } },
            )
            TvHomeGreetingAndCategory(
                categoryLabel = categoryLabel,
                expanded = dropdownOpen,
                dropdownRequester = dropdownRequester,
                onToggleDropdown = { dropdownOpen = !dropdownOpen },
                onMoveLeftToRail = onMoveLeftToRail,
                onMoveUp = { runCatching { searchRequester.requestFocus() } },
                onMoveDown = { enterShelvesSignal++ },
            )
            TvHomeShelves(
                rows = rows,
                loading = state.loading,
                error = state.error,
                onRetry = onRetry,
                rememberedKey = rememberedKey,
                enterShelvesSignal = enterShelvesSignal,
                emptyFocusRequester = emptyFocusRequester,
                onItemFocused = onItemFocused,
                onMoveLeftToRail = onMoveLeftToRail,
                onMoveUpFromFirstRow = { runCatching { dropdownRequester.requestFocus() } },
                onVideoClick = onVideoClick,
                onShortClick = onShortClick,
                modifier = Modifier.weight(1f),
            )
        }
        if (dropdownOpen) {
            TvCategoryDropdownPanel(
                chips = chips,
                onSelect = { chip ->
                    dropdownOpen = false
                    val next = TvHomeLogic.resolveCategorySelection(chip, chips.firstOrNull(), selected)
                    selected = next
                    if (next == null) {
                        model.reload(false)
                    } else {
                        tvHomeCategoryLoader(graph, signedIn, chip)?.let { model.reload(false, it, key = chip.title) }
                    }
                    runCatching { dropdownRequester.requestFocus() }
                },
                onClose = {
                    dropdownOpen = false
                    runCatching { dropdownRequester.requestFocus() }
                },
                modifier = Modifier.padding(top = 116.dp, start = 4.dp),
            )
        }
    }
}

@Composable
private fun rememberTvHomeModel(
    graph: app.pluto.AppGraph,
    profileId: String,
    signedIn: Boolean,
    homeSeen: HomeSeen,
): FeedModel = viewModel(key = "tv-home:$profileId:$signedIn") {
    FeedModel(
        graph = graph,
        cacheKey = "home-$signedIn",
        load = { fresh ->
            if (signedIn) {
                if (fresh) freshHome(graph, homeSeen.snapshot()) else graph.yt.browse(YouTube.HOME, fresh = false)
            } else {
                graph.homeComposer.compose(fresh)
            }
        },
        more = { token ->
            if (token.startsWith(HomeComposer.MORE)) graph.homeComposer.more(token) else graph.yt.more(token)
        },
        hideWatched = true,
    )
}

private fun tvHomeCategoryLoader(
    graph: app.pluto.AppGraph,
    signedIn: Boolean,
    chip: Chip?,
): (suspend (Boolean) -> Feed)? {
    if (chip == null) return null
    if (!signedIn) {
        val topic = HomeComposer.topicOf(chip) ?: return null
        return { fresh -> graph.homeComposer.topic(topic, fresh) }
    }
    return { fresh -> graph.homeComposer.filter(chip, fresh) }
}

@Composable
private fun TvHomeShelves(
    rows: List<TvFeedRow>,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    rememberedKey: String?,
    enterShelvesSignal: Int,
    emptyFocusRequester: FocusRequester,
    onItemFocused: (String) -> Unit,
    onMoveLeftToRail: () -> Unit,
    onMoveUpFromFirstRow: () -> Unit,
    onVideoClick: (Video) -> Unit,
    onShortClick: ((Video, List<Video>) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (rows.isNotEmpty()) {
        TvRowsPane(
            rows = rows,
            rememberedKey = rememberedKey,
            shouldEnterContent = enterShelvesSignal > 0,
            onEnterConsumed = {},
            onItemFocused = onItemFocused,
            onMoveLeftToRail = onMoveLeftToRail,
            onVideoClick = onVideoClick,
            onShortClick = onShortClick,
            onMoveUpFromFirstRow = onMoveUpFromFirstRow,
            modifier = modifier,
        )
        return
    }
    LaunchedEffect(enterShelvesSignal) {
        if (enterShelvesSignal > 0) runCatching { emptyFocusRequester.requestFocus() }
    }
    val contentState = when {
        loading -> TvContentState.Loading
        error != null -> errorToTvContentState(error, onRetry)
        else -> TvContentState.Empty("Nothing here yet.", actionLabel = "Try again", onAction = onRetry)
    }
    TvStateView(
        state = contentState,
        focusRequester = emptyFocusRequester,
        onFocused = { onItemFocused("home-state") },
        onMoveLeft = onMoveLeftToRail,
        modifier = modifier,
    )
}
