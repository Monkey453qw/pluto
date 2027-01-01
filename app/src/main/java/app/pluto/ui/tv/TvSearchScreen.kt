package app.pluto.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.pluto.core.model.Channel
import app.pluto.core.model.Video
import app.pluto.graph
import app.pluto.ui.i18n.Text
import app.pluto.ui.screens.SearchModel
import app.pluto.ui.screens.SearchState
import app.pluto.ui.screens.collectSlice
import app.pluto.ui.theme.LocalReduceAnimation
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accent
import kotlinx.coroutines.delay

private val SearchHorizontalMargin = 48.dp
private val SearchVerticalMargin = 27.dp
private val SearchPaneWidth = 420.dp
private const val CURSOR_BLINK_MS = 530L

data class TvSearchCallbacks(
    val onBack: () -> Unit,
    val onVideoClick: (Video) -> Unit,
    val onChannelClick: (Channel) -> Unit,
    val onPlaylistClick: (TvPlaylistItem) -> Unit,
)

@Composable
fun TvSearchScreen(
    callbacks: TvSearchCallbacks,
    modifier: Modifier = Modifier,
    restoreFocus: Int = 0,
) {
    val graph = LocalContext.current.graph
    val model: SearchModel = viewModel(key = "tv-search") { SearchModel(graph, null, createSavedStateHandle()) }
    val state by model.state.collectAsState()
    val history by graph.library.state.collectSlice { it.searchHistory.take(8) }
    val firstKeyRequester = remember { FocusRequester() }
    val queryRequester = remember { FocusRequester() }
    var lastResultKey by rememberSaveable { mutableStateOf<String?>(null) }
    var shouldEnterResults by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { firstKeyRequester.requestFocus() }
    }
    LaunchedEffect(restoreFocus) {
        if (restoreFocus > 0 && lastResultKey != null) shouldEnterResults = true
        else if (restoreFocus > 0) runCatching { firstKeyRequester.requestFocus() }
    }
    BackHandler(enabled = true, onBack = callbacks.onBack)

    Row(
        modifier = modifier
            .fillMaxSize()
            .tvPageBackdrop()
            .padding(horizontal = SearchHorizontalMargin, vertical = SearchVerticalMargin),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        TvSearchInputColumn(
            query = state.query,
            history = history,
            model = model,
            queryRequester = queryRequester,
            firstKeyRequester = firstKeyRequester,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            TvSearchResultsPane(
                state = state,
                rememberedKey = lastResultKey,
                shouldEnterContent = shouldEnterResults,
                callbacks = callbacks,
                onAction = { action ->
                    when (action) {
                        is SearchPaneAction.Focused -> lastResultKey = action.key
                        SearchPaneAction.Consumed -> shouldEnterResults = false
                        SearchPaneAction.Retry -> model.retry()
                        SearchPaneAction.MoveLeft -> runCatching { firstKeyRequester.requestFocus() }
                    }
                },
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
private fun TvSearchInputColumn(
    query: String,
    history: List<String>,
    model: SearchModel,
    queryRequester: FocusRequester,
    firstKeyRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .width(SearchPaneWidth)
            .fillMaxHeight(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "Search",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        TvSearchQueryBox(
            query = query,
            onQueryChange = { model.type(it) },
            onSubmit = { model.submit(query) },
            modifier = Modifier.focusRequester(queryRequester),
        )
        TvOnScreenKeyboard(
            onKey = { key -> model.type(TvKeyboardLogic.applyKey(query, key)) },
            onSubmit = { model.submit(query) },
            submitLabel = "Search",
            firstKeyRequester = firstKeyRequester,
        )
        if (history.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Recent searches",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TvRecentSearchesRow(history = history, onSelect = { term -> model.submit(term) })
        }
    }
}

private fun handleTvSearchKey(
    event: KeyEvent,
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    return when (event.key) {
        Key.Backspace -> {
            onQueryChange(TvKeyboardLogic.applyKey(query, TV_KEY_BACKSPACE))
            true
        }
        Key.Enter, Key.NumPadEnter -> {
            onSubmit()
            true
        }
        else -> {
            val code = event.nativeKeyEvent.unicodeChar
            if (code in 32..126) {
                onQueryChange(query + code.toChar())
                true
            } else {
                false
            }
        }
    }
}

@Composable
private fun TvSearchQueryBox(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event -> handleTvSearchKey(event, query, onQueryChange, onSubmit) }
            .tvCardSurface(shape = TvStyle.rowShape(), focused = focused)
            .focusable()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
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
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(18.dp)
                        .background(accent()),
                )
            }
        }
    }
}

@Composable
private fun TvRecentSearchesRow(
    history: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(history, key = { i, term -> "$i-$term" }) { _, term ->
            val interaction = remember { MutableInteractionSource() }
            var focused by remember { mutableStateOf(false) }
            val targetFg = if (focused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            val fg by animateColorAsState(targetFg, TvStyle.colorSpec(), label = "tvRecentChipFg")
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
    rememberedKey: String?,
    shouldEnterContent: Boolean,
    callbacks: TvSearchCallbacks,
    onAction: (SearchPaneAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = remember(state.page) { splitSearchSections(state.page).toRows() }
    val error = state.error
    val emptyRequester = remember { FocusRequester() }
    val contentState = when {
        state.loading -> TvContentState.Loading
        error != null -> errorToTvContentState(error) { onAction(SearchPaneAction.Retry) }
        state.submitted != null && rows.isEmpty() -> TvContentState.Empty("No results")
        else -> TvContentState.Empty("Search")
    }
    if (rows.isNotEmpty() && !state.loading) {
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
            modifier = modifier,
        )
    } else {
        TvStateView(
            state = contentState,
            focusRequester = emptyRequester,
            onMoveLeft = { onAction(SearchPaneAction.MoveLeft) },
            modifier = modifier,
        )
    }
}
