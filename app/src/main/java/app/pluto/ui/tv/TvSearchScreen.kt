package app.pluto.ui.tv

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.pluto.core.model.Channel
import app.pluto.core.model.Feed
import app.pluto.core.model.Post
import app.pluto.core.model.Video
import app.pluto.graph
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.i18n.Text
import app.pluto.ui.screens.SearchModel
import app.pluto.ui.screens.SearchState
import app.pluto.ui.screens.collectSlice
import app.pluto.ui.theme.LocalReduceAnimation
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val SearchHorizontalMargin = 48.dp
private val SearchVerticalMargin = 27.dp
private val SearchPaneWidth = 420.dp
private const val CURSOR_BLINK_MS = 530L

data class TvSearchCallbacks(
    val onBack: () -> Unit,
    val onVideoClick: (Video) -> Unit,
    val onChannelClick: (Channel) -> Unit,
    val onPlaylistClick: (TvPlaylistItem) -> Unit,
    val onPostClick: (Post) -> Unit = {},
    val onShortClick: ((Video, List<Video>) -> Unit)? = null,
)

@Composable
fun TvSearchScreen(
    callbacks: TvSearchCallbacks,
    modifier: Modifier = Modifier,
    restoreFocus: Int = 0,
) {
    val context = LocalContext.current
    val graph = context.graph
    val model: SearchModel = viewModel(key = "tv-search") { SearchModel(graph, null, createSavedStateHandle()) }
    val state by model.state.collectAsState()
    val history by graph.library.state.collectSlice { it.searchHistory.take(8) }
    val firstKeyRequester = remember { FocusRequester() }
    val queryRequester = remember { FocusRequester() }
    var lastResultKey by rememberSaveable { mutableStateOf<String?>(null) }
    var shouldEnterResults by remember { mutableStateOf(false) }
    var activeFilter by rememberSaveable { mutableStateOf(TvSearchFilter.ALL) }
    var trendingFeed by remember { mutableStateOf<Feed?>(null) }
    var trendingLoading by remember { mutableStateOf(true) }
    var trendingError by remember { mutableStateOf<String?>(null) }
    var trendingRetry by remember { mutableStateOf(0) }

    LaunchedEffect(trendingRetry) {
        trendingLoading = true
        trendingError = null
        val loaded = withContext(Dispatchers.IO) { runCatching { graph.yt.home() } }
        loaded.onSuccess { feed ->
            trendingFeed = feed
            trendingLoading = false
        }.onFailure { err ->
            trendingError = err.message ?: "Couldn't load feed."
            trendingLoading = false
        }
    }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { firstKeyRequester.requestFocus() }
    }
    LaunchedEffect(restoreFocus) {
        if (restoreFocus > 0 && lastResultKey != null) shouldEnterResults = true
        else if (restoreFocus > 0) runCatching { firstKeyRequester.requestFocus() }
    }
    BackHandler(enabled = true, onBack = callbacks.onBack)

    val voiceIntent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Search")
    }
    val canListen = remember(context) { voiceIntent.resolveActivity(context.packageManager) != null }
    val listenLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val heard = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
        if (!heard.isNullOrEmpty()) {
            model.type(heard)
            model.submit(heard, voice = true)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .tvPageBackdrop()
            .padding(horizontal = SearchHorizontalMargin, vertical = SearchVerticalMargin),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TvPageTitle(title = "Search")
        TvSearchTopRow(
            query = state.query,
            canListen = canListen,
            queryRequester = queryRequester,
            onQueryChange = { model.type(it) },
            onSubmit = { model.submit(state.query) },
            onClear = { model.type("") },
            onVoiceClick = { runCatching { listenLauncher.launch(voiceIntent) } },
            onOpenKeyboard = { runCatching { firstKeyRequester.requestFocus() } },
        )
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            TvSearchKeyboardColumn(
                query = state.query,
                suggestions = state.suggestions,
                history = history,
                model = model,
                firstKeyRequester = firstKeyRequester,
            )
            TvSearchResultsPane(
                state = state,
                trending = trendingFeed,
                trendingLoading = trendingLoading,
                trendingError = trendingError,
                activeFilter = activeFilter,
                onSelectFilter = { activeFilter = it },
                rememberedKey = lastResultKey,
                shouldEnterContent = shouldEnterResults,
                callbacks = callbacks,
                onAction = { action ->
                    when (action) {
                        is SearchPaneAction.Focused -> lastResultKey = action.key
                        SearchPaneAction.Consumed -> shouldEnterResults = false
                        SearchPaneAction.Retry -> if (state.submitted != null) model.retry() else trendingRetry++
                        SearchPaneAction.MoveLeft -> runCatching { firstKeyRequester.requestFocus() }
                    }
                },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

private sealed interface SearchPaneAction {
    data class Focused(val key: String) : SearchPaneAction
    data object Consumed : SearchPaneAction
    data object Retry : SearchPaneAction
    data object MoveLeft : SearchPaneAction
}

@Composable
private fun TvSearchTopRow(
    query: String,
    canListen: Boolean,
    queryRequester: FocusRequester,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    onVoiceClick: () -> Unit,
    onOpenKeyboard: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Search",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        TvSearchQueryBox(
            query = query,
            onQueryChange = onQueryChange,
            onSubmit = onSubmit,
            onClick = onOpenKeyboard,
            modifier = Modifier.weight(1f).focusRequester(queryRequester),
        )
        if (query.isNotEmpty()) {
            TvWatchTabChip(label = "Clear", selected = false, onClick = onClear)
        }
        if (canListen) {
            TvVoiceMicButton(onClick = onVoiceClick)
        }
    }
}

@Composable
private fun TvVoiceMicButton(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val fg by animateColorAsState(
        if (focused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        TvStyle.colorSpec(),
        label = "tvVoiceMicFg",
    )
    Row(
        modifier = Modifier
            .semantics { contentDescription = "Search by voice" }
            .onFocusChanged { focused = it.isFocused }
            .tvChipSurface(shape = CircleShape, focused = focused, selected = false)
            .clickable(interactionSource = interaction, indication = TilePress, role = Role.Button, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = OrielIcons.Mic, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun TvSearchKeyboardColumn(
    query: String,
    suggestions: List<String>,
    history: List<String>,
    model: SearchModel,
    firstKeyRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.width(SearchPaneWidth).fillMaxHeight(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TvOnScreenKeyboard(
            onKey = { key -> model.type(TvKeyboardLogic.applyKey(query, key)) },
            onSubmit = { model.submit(query) },
            submitLabel = "Search",
            firstKeyRequester = firstKeyRequester,
        )
        if (suggestions.isNotEmpty()) {
            Text(
                text = "Suggestions",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TvSearchTermsRow(terms = suggestions.take(8), onSelect = { model.submit(it) })
        }
        if (history.isNotEmpty()) {
            Text(
                text = "Recent searches",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TvSearchTermsRow(terms = history, onSelect = { model.submit(it) })
        }
    }
}

@Composable
private fun TvSearchQueryBox(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val reduce = LocalReduceAnimation.current
    var cursorVisible by remember { mutableStateOf(true) }
    LaunchedEffect(focused, reduce) {
        cursorVisible = true
        if (!focused || reduce) return@LaunchedEffect
        while (true) {
            delay(CURSOR_BLINK_MS)
            cursorVisible = !cursorVisible
        }
    }
    Box(
        modifier = modifier
            .semantics { contentDescription = "Search" }
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event -> handleSearchQueryKey(event, query, onQueryChange, onSubmit) }
            .tvCardSurface(shape = TvStyle.rowShape(), focused = focused)
            .clickable(interactionSource = interaction, indication = TilePress, role = Role.Button, onClick = onClick)
            .focusable()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = OrielIcons.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            if (query.isEmpty() && focused && cursorVisible) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(18.dp)
                        .background(accent()),
                )
                Spacer(Modifier.width(2.dp))
            }
            Text(
                text = query.ifEmpty { "Search" },
                style = MaterialTheme.typography.titleMedium,
                color = if (query.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (query.isNotEmpty() && focused && cursorVisible) {
                Spacer(Modifier.width(2.dp))
                Box(modifier = Modifier.width(2.dp).height(18.dp).background(accent()))
            }
        }
    }
}

private fun handleSearchQueryKey(
    event: androidx.compose.ui.input.key.KeyEvent,
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    return when (event.key) {
        Key.Backspace -> { onQueryChange(TvKeyboardLogic.applyKey(query, TV_KEY_BACKSPACE)); true }
        Key.Enter, Key.NumPadEnter -> { onSubmit(); true }
        else -> {
            val code = event.nativeKeyEvent.unicodeChar
            if (code in 32..126) { onQueryChange(query + code.toChar()); true } else false
        }
    }
}

@Composable
private fun TvSearchTermsRow(
    terms: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(terms, key = { i, term -> "$i-$term" }) { _, term ->
            val interaction = remember { MutableInteractionSource() }
            var focused by remember { mutableStateOf(false) }
            val targetFg = if (focused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            val fg by animateColorAsState(targetFg, TvStyle.colorSpec(), label = "tvTermChipFg")
            Text(
                text = term,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                maxLines = 1,
                modifier = Modifier
                    .onFocusChanged { focused = it.isFocused }
                    .tvChipSurface(shape = CircleShape, focused = focused, selected = false)
                    .clickable(interactionSource = interaction, indication = TilePress, role = Role.Button) { onSelect(term) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun TvSearchResultsPane(
    state: SearchState,
    trending: Feed?,
    trendingLoading: Boolean,
    trendingError: String?,
    activeFilter: TvSearchFilter,
    onSelectFilter: (TvSearchFilter) -> Unit,
    rememberedKey: String?,
    shouldEnterContent: Boolean,
    callbacks: TvSearchCallbacks,
    onAction: (SearchPaneAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasSubmitted = state.submitted != null
    val baseSections = remember(hasSubmitted, state.page, trending) {
        if (hasSubmitted) splitSearchSections(state.page) else feedToSearchSections(trending)
    }
    val filtered = remember(baseSections, activeFilter) {
        filterSearchSections(baseSections, activeFilter)
    }
    val rows = remember(filtered) { filtered.toRows() }
    val loading = if (hasSubmitted) state.loading else trendingLoading
    val error = if (hasSubmitted) state.error else trendingError
    val emptyRequester = remember { FocusRequester() }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!hasSubmitted) {
            Text(
                text = "Trending on Pluto",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = filtered.totalCount.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = if (filtered.totalCount == 1) "result" else "results",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 2.dp),
        ) {
            itemsIndexed(TvSearchFilter.entries, key = { _, f -> f.name }) { _, filter ->
                TvWatchTabChip(
                    label = filter.label,
                    selected = filter == activeFilter,
                    onClick = { onSelectFilter(filter) },
                )
            }
        }
        val contentState = when {
            loading -> TvContentState.Loading
            error != null -> errorToTvContentState(error) { onAction(SearchPaneAction.Retry) }
            else -> TvContentState.Empty("No results")
        }
        if (rows.isNotEmpty() && !loading) {
            TvRowsPane(
                rows = rows,
                rememberedKey = rememberedKey,
                shouldEnterContent = shouldEnterContent,
                onEnterConsumed = { onAction(SearchPaneAction.Consumed) },
                onItemFocused = { key -> onAction(SearchPaneAction.Focused(key)) },
                onMoveLeftToRail = { onAction(SearchPaneAction.MoveLeft) },
                onVideoClick = callbacks.onVideoClick,
                onPlaylistClick = callbacks.onPlaylistClick,
                onChannelClick = callbacks.onChannelClick,
                onShortClick = callbacks.onShortClick,
                onPostClick = callbacks.onPostClick,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        } else {
            TvStateView(
                state = contentState,
                focusRequester = emptyRequester,
                onMoveLeft = { onAction(SearchPaneAction.MoveLeft) },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
    }
}
