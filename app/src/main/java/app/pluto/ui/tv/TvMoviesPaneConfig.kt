package app.pluto.ui.tv

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import app.pluto.ui.i18n.Text
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.home.HomeRepository
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.watchprogress.WatchProgressRepository

data class TvMoviesPaneConfig(
    val rememberedKey: String?,
    val shouldEnterContent: Boolean,
    val onEnterConsumed: () -> Unit,
    val emptyFocusRequester: FocusRequester,
    val onItemFocused: (String) -> Unit,
    val onMoveLeftToRail: () -> Unit,
)

@Composable
fun TvMoviesPane(
    config: TvMoviesPaneConfig,
    modifier: Modifier = Modifier,
) {
    var retryTick by remember { mutableIntStateOf(0) }
    var selectedMovie by remember { mutableStateOf<TvMovieCardItem?>(null) }
    var playback by remember { mutableStateOf<TvMoviePlaybackRequest?>(null) }
    var enterRows by remember { mutableStateOf(false) }

    val addonsState by AddonRepository.uiState.collectAsState()
    val homeState by HomeRepository.uiState.collectAsState()
    val progressState by WatchProgressRepository.uiState.collectAsState()
    val authState by AuthRepository.state.collectAsState()
    val enabledAddons = remember(addonsState.addons) { addonsState.addons.filter { it.enabled } }

    LaunchedEffect(retryTick) {
        initNuvioRepositories()
        val current = AddonRepository.uiState.value.addons.filter { it.enabled }
        if (current.isNotEmpty()) {
            runCatching { HomeRepository.refresh(addons = current, force = retryTick > 0) }
        }
    }
    LaunchedEffect(enabledAddons) {
        if (enabledAddons.isNotEmpty()) {
            runCatching { HomeRepository.refresh(addons = enabledAddons, force = false) }
        }
    }

    val continueWatching = remember(progressState) {
        runCatching { WatchProgressRepository.continueWatching() }.getOrDefault(emptyList())
    }
    val rows = remember(continueWatching, homeState.sections) {
        TvMovieCatalogLogic.buildRows(continueWatching, homeState.sections)
    }
    val authRequired = authState is AuthState.Unauthenticated && enabledAddons.isEmpty() && rows.isEmpty()
    val contentState = TvMovieCatalogLogic.resolveCatalogState(
        hasEnabledAddons = enabledAddons.isNotEmpty(),
        authRequired = authRequired,
        homeState = homeState,
        onRetry = { retryTick++ },
    )
    val covered = selectedMovie != null || playback != null

    LaunchedEffect(config.shouldEnterContent, rows.isEmpty(), covered) {
        if (config.shouldEnterContent && rows.isEmpty() && !covered) {
            withFrameNanos { }
            runCatching { config.emptyFocusRequester.requestFocus() }
            config.onEnterConsumed()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        TvMoviesContentColumn(
            rows = rows,
            contentState = contentState,
            config = config.copy(shouldEnterContent = config.shouldEnterContent || enterRows),
            onEnterRowsConsumed = { enterRows = false; config.onEnterConsumed() },
            onSelectMovie = { selectedMovie = it },
            modifier = if (covered) Modifier.fillMaxSize().focusProperties { canFocus = false } else Modifier.fillMaxSize(),
        )
        selectedMovie?.let { activeMovie ->
            TvMovieDetailsScreen(
                preview = activeMovie,
                onPlayStream = { stream, meta, startMs ->
                    playback = TvMoviePlaybackRequest(activeMovie, meta, stream, startMs)
                },
                onBack = {
                    selectedMovie = null
                    enterRows = true
                },
                modifier = if (playback != null) Modifier.focusProperties { canFocus = false } else Modifier,
            )
        }
        playback?.let { activePlayback ->
            TvMoviePlayerScreen(request = activePlayback, onBack = { playback = null })
        }
    }
}

@Composable
private fun TvMoviesContentColumn(
    rows: List<TvMovieRow>,
    contentState: TvContentState,
    config: TvMoviesPaneConfig,
    onEnterRowsConsumed: () -> Unit,
    onSelectMovie: (TvMovieCardItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = "Movies",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(12.dp))
        if (rows.isEmpty()) {
            TvStateView(
                state = contentState,
                focusRequester = config.emptyFocusRequester,
                onFocused = { config.onItemFocused("movies-empty") },
                onMoveLeft = config.onMoveLeftToRail,
            )
        } else {
            TvMovieRows(
                config = TvMovieRowsConfig(
                    rows = rows,
                    rememberedKey = config.rememberedKey,
                    shouldEnterContent = config.shouldEnterContent,
                    onEnterConsumed = onEnterRowsConsumed,
                    onItemFocused = config.onItemFocused,
                    onMoveLeftToRail = config.onMoveLeftToRail,
                    onItemClick = onSelectMovie,
                ),
            )
        }
    }
}

private fun initNuvioRepositories() {
    runCatching { AuthRepository.initialize() }
    runCatching { AddonRepository.initialize() }
    runCatching { LibraryRepository.ensureLoaded() }
    runCatching { WatchProgressRepository.ensureLoaded() }
    runCatching { PlayerSettingsRepository.ensureLoaded() }
    runCatching { DebridSettingsRepository.ensureLoaded() }
}
