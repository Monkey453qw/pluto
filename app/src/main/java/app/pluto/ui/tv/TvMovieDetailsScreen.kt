package app.pluto.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pluto.ui.components.RemoteImage
import app.pluto.ui.components.cardShape
import app.pluto.ui.i18n.Text
import app.pluto.ui.theme.accent
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.debrid.DebridSettings
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.library.toLibraryItem
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.player.PlayerSettingsUiState
import com.nuvio.app.features.streams.StreamAutoPlayMode
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamsEmptyStateReason
import com.nuvio.app.features.streams.StreamsRepository
import com.nuvio.app.features.streams.StreamsUiState
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.WatchProgressRepository

private val DetailsPosterWidth = 220.dp
private val SourceRowShape = RoundedCornerShape(10.dp)
private const val POSTER_RATIO = 2f / 3f

@Composable
fun TvMovieDetailsScreen(
    preview: TvMovieCardItem,
    onPlayStream: (StreamItem, MetaDetails?, Long) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val detailsState by MetaDetailsRepository.uiState.collectAsState()
    val libraryState by LibraryRepository.uiState.collectAsState()
    val streamsState by StreamsRepository.uiState.collectAsState()
    val addonsState by AddonRepository.uiState.collectAsState()
    val playerSettings by PlayerSettingsRepository.uiState.collectAsState()
    val debridSettings by DebridSettingsRepository.uiState.collectAsState()

    val meta = detailsState.meta?.takeIf { it.id == preview.id && it.type == preview.type }
    val videoId = meta?.defaultVideoId ?: preview.id
    val progress = remember(videoId, preview.id) {
        runCatching { WatchProgressRepository.progressForVideo(videoId = videoId, parentMetaId = preview.id) }.getOrNull()
    }
    val inLibrary = remember(libraryState.items, preview.id) {
        libraryState.items.any { it.id == preview.id }
    }
    val enabledAddons = remember(addonsState.addons) { addonsState.addons.filter { it.enabled } }
    val installedOrder = remember(enabledAddons) {
        enabledAddons.mapNotNull { it.manifest?.name?.takeIf(String::isNotBlank) }
    }
    val playableStreams = remember(streamsState.groups, installedOrder) {
        TvMovieCatalogLogic.orderAndFilterPlayable(streamsState.groups, installedOrder)
    }

    var resolvingPlay by remember(preview.id) { mutableStateOf(false) }
    var playStartMs by remember(preview.id) { mutableStateOf(0L) }
    var showSources by remember(preview.id) { mutableStateOf(false) }
    var statusMessage by remember(preview.id) { mutableStateOf<String?>(null) }
    val playRequester = remember { FocusRequester() }
    val firstSourceRequester = remember { FocusRequester() }
    val expectedToken = remember(preview.type, videoId) {
        StreamsRepository.requestToken(type = preview.type, videoId = videoId)
    }

    LaunchedEffect(preview.type, preview.id) {
        runCatching { MetaDetailsRepository.load(preview.type, preview.id) }
        withFrameNanos { }
        runCatching { playRequester.requestFocus() }
    }
    TvResolvePlayEffect(
        resolving = resolvingPlay,
        expectedToken = expectedToken,
        streamsState = streamsState,
        onResult = { picked ->
            resolvingPlay = false
            if (picked != null) {
                statusMessage = null
                onPlayStream(picked, meta, playStartMs)
            } else {
                statusMessage = streamEmptyMessage(streamsState.emptyStateReason)
            }
        },
        configBuilder = { buildSelectionConfig(playerSettings, debridSettings, enabledAddons, installedOrder) },
    )
    LaunchedEffect(showSources) {
        withFrameNanos { }
        runCatching { (if (showSources) firstSourceRequester else playRequester).requestFocus() }
    }
    BackHandler(enabled = true) { if (showSources) showSources = false else onBack() }

    val startResolve: (Long, Boolean) -> Unit = { startMs, openPicker ->
        playStartMs = startMs
        statusMessage = null
        if (openPicker) showSources = true else resolvingPlay = true
        runCatching { StreamsRepository.load(preview.type, videoId, parentMetaId = preview.id) }
    }
    val actionState = buildDetailsActionState(
        progress = progress,
        inLibrary = inLibrary,
        loading = resolvingPlay || (detailsState.isLoading && meta == null),
        statusMessage = statusMessage,
    )

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 27.dp),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            RemoteImage(
                url = meta?.poster ?: preview.poster ?: meta?.background ?: preview.backdrop,
                modifier = Modifier.width(DetailsPosterWidth).aspectRatio(POSTER_RATIO),
                shape = cardShape(),
                border = true,
                contentScale = ContentScale.Crop,
            )
            TvMovieDetailsInfo(
                preview = preview,
                meta = meta,
                state = actionState,
                playRequester = playRequester,
                onAction = { action ->
                    handleDetailsAction(action, preview.id, meta, inLibrary, startResolve)
                },
                modifier = Modifier.weight(1f),
            )
        }
        if (showSources) {
            TvMovieSourcesPanel(
                streams = playableStreams,
                loading = streamsState.isAnyLoading,
                emptyReason = streamsState.emptyStateReason,
                firstRequester = firstSourceRequester,
                onPick = { stream ->
                    showSources = false
                    onPlayStream(stream, meta, playStartMs)
                },
            )
        }
    }
}

@Composable
private fun TvResolvePlayEffect(
    resolving: Boolean,
    expectedToken: String,
    streamsState: StreamsUiState,
    configBuilder: () -> Pair<List<ManagedAddon>, TvStreamSelectionConfig>,
    onResult: (StreamItem?) -> Unit,
) {
    LaunchedEffect(streamsState.isAnyLoading, streamsState.requestToken, resolving) {
        if (!resolving || streamsState.requestToken != expectedToken || streamsState.isAnyLoading) return@LaunchedEffect
        val (addons, config) = configBuilder()
        onResult(TvMovieCatalogLogic.pickPlayableStream(streamsState.groups, addons, config))
    }
}

private fun buildSelectionConfig(
    playerSettings: PlayerSettingsUiState,
    debridSettings: DebridSettings,
    enabledAddons: List<ManagedAddon>,
    installedOrder: List<String>,
): Pair<List<ManagedAddon>, TvStreamSelectionConfig> {
    val mode = if (playerSettings.streamAutoPlayMode == StreamAutoPlayMode.MANUAL) {
        StreamAutoPlayMode.FIRST_STREAM
    } else {
        playerSettings.streamAutoPlayMode
    }
    val config = TvStreamSelectionConfig(
        mode = mode,
        regexPattern = playerSettings.streamAutoPlayRegex,
        source = playerSettings.streamAutoPlaySource,
        installedAddonNames = installedOrder.toSet(),
        selectedAddons = playerSettings.streamAutoPlaySelectedAddons,
        selectedPlugins = playerSettings.streamAutoPlaySelectedPlugins,
        debridEnabled = debridSettings.enabled,
        activeResolverProviderId = debridSettings.preferredResolverProviderId.ifBlank { null },
    )
    return enabledAddons to config
}

private fun handleDetailsAction(
    action: TvDetailsAction,
    previewId: String,
    meta: MetaDetails?,
    inLibrary: Boolean,
    startResolve: (Long, Boolean) -> Unit,
) {
    when (action) {
        is TvDetailsAction.Play -> startResolve(action.startMs, false)
        is TvDetailsAction.OpenSources -> startResolve(action.startMs, true)
        TvDetailsAction.ToggleLibrary -> runCatching {
            if (inLibrary) LibraryRepository.remove(previewId)
            else if (meta != null) LibraryRepository.save(meta.toLibraryItem(System.currentTimeMillis()))
        }
    }
}

private fun buildDetailsActionState(
    progress: WatchProgressEntry?,
    inLibrary: Boolean,
    loading: Boolean,
    statusMessage: String?,
): TvDetailsActionState {
    val hasResume = progress != null && !progress.isEffectivelyCompleted && progress.lastPositionMs > 0L
    return TvDetailsActionState(
        playLabel = TvMovieCatalogLogic.resolvePlayLabel(progress),
        hasResume = hasResume,
        inLibrary = inLibrary,
        loading = loading,
        statusMessage = statusMessage,
        resumePositionMs = if (hasResume) progress?.lastPositionMs ?: 0L else 0L,
    )
}

private data class TvDetailsActionState(
    val playLabel: String,
    val hasResume: Boolean,
    val inLibrary: Boolean,
    val loading: Boolean,
    val statusMessage: String?,
    val resumePositionMs: Long,
)

private sealed interface TvDetailsAction {
    data class Play(val startMs: Long) : TvDetailsAction
    data class OpenSources(val startMs: Long) : TvDetailsAction
    data object ToggleLibrary : TvDetailsAction
}

@Composable
private fun TvMovieDetailsInfo(
    preview: TvMovieCardItem,
    meta: MetaDetails?,
    state: TvDetailsActionState,
    playRequester: FocusRequester,
    onAction: (TvDetailsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = meta?.name ?: preview.title
    val subtitle = TvMovieCatalogLogic.formatMetaSubtitle(
        year = meta?.releaseInfo ?: preview.year,
        runtime = meta?.runtime ?: preview.runtime,
        rating = meta?.imdbRating ?: preview.rating,
    )
    val overview = meta?.description ?: preview.overview
    val genres = meta?.genres.orEmpty().take(4).joinToString(" · ")

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.titleMedium,
                color = accent(),
            )
        }
        if (genres.isNotBlank()) {
            Text(
                text = genres,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TvDetailsActionButton(
                label = if (state.loading) "Finding streams…" else state.playLabel,
                primary = true,
                onClick = { onAction(TvDetailsAction.Play(state.resumePositionMs)) },
                modifier = Modifier.focusRequester(playRequester),
            )
            if (state.hasResume) {
                TvDetailsActionButton(
                    label = "Play from start",
                    primary = false,
                    onClick = { onAction(TvDetailsAction.Play(0L)) },
                )
            }
            TvDetailsActionButton(
                label = if (state.inLibrary) "In library" else "Add to library",
                primary = false,
                onClick = { onAction(TvDetailsAction.ToggleLibrary) },
            )
            TvDetailsActionButton(
                label = "Sources",
                primary = false,
                onClick = { onAction(TvDetailsAction.OpenSources(state.resumePositionMs)) },
            )
        }
        state.statusMessage?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (!overview.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = overview,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

@Composable
private fun TvDetailsActionButton(
    label: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> accent()
        primary -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = if (focused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground
    val border = if (focused) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline
    Box(
        modifier = modifier
            .semantics { contentDescription = label }
            .onFocusChanged { focused = it.isFocused }
            .clip(CircleShape)
            .background(bg)
            .border(if (focused) 2.dp else 1.dp, border, CircleShape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, style = MaterialTheme.typography.titleSmall, color = fg, maxLines = 1)
    }
}

@Composable
private fun TvMovieSourcesPanel(
    streams: List<StreamItem>,
    loading: Boolean,
    emptyReason: StreamsEmptyStateReason?,
    firstRequester: FocusRequester,
    onPick: (StreamItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .padding(horizontal = 48.dp, vertical = 27.dp),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Column(
            modifier = Modifier
                .width(420.dp)
                .fillMaxHeight()
                .clip(cardShape())
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, cardShape())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(text = "Sources", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            when {
                loading && streams.isEmpty() -> TvStateView(state = TvContentState.Loading)
                streams.isEmpty() -> TvStateView(state = TvContentState.Empty(streamEmptyMessage(emptyReason)))
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(streams, key = { idx, s -> "$idx-${s.addonId}-${s.url ?: s.ytId.orEmpty()}" }) { idx, stream ->
                        TvSourceRow(
                            stream = stream,
                            onClick = { onPick(stream) },
                            modifier = if (idx == 0) Modifier.focusRequester(firstRequester) else Modifier,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TvSourceRow(
    stream: StreamItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val bg = if (focused) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceVariant
    val border = if (focused) accent() else MaterialTheme.colorScheme.outline
    val detail = stream.streamSubtitle ?: stream.addonName
    val rowDescription = "${stream.streamLabel}, $detail"
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = rowDescription }
            .onFocusChanged { focused = it.isFocused }
            .clip(SourceRowShape)
            .background(bg)
            .border(if (focused) 2.dp else 1.dp, border, SourceRowShape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            text = stream.streamLabel,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun streamEmptyMessage(reason: StreamsEmptyStateReason?): String = when (reason) {
    StreamsEmptyStateReason.NoAddonsInstalled,
    StreamsEmptyStateReason.NoCompatibleAddons -> TV_MOVIES_MISSING_PROVIDERS
    StreamsEmptyStateReason.NoStreamsFound,
    StreamsEmptyStateReason.StreamFetchFailed -> "No playable stream found for this title."
    null -> "No streams found."
}
