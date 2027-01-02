package app.pluto.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.pluto.core.model.Video
import app.pluto.graph

enum class TvUtilityScreen {
    SEARCH,
    SETTINGS,
}

internal val LocalTvUtilityOpener = staticCompositionLocalOf<((TvUtilityScreen) -> Unit)?> { null }
internal val LocalTvUtilityRequesters = staticCompositionLocalOf<Map<TvUtilityScreen, FocusRequester>> { emptyMap() }

private val DetailHorizontalMargin = 48.dp
private val DetailVerticalMargin = 27.dp

@Composable
fun TvRootHost(modifier: Modifier = Modifier) {
    var utilityName by rememberSaveable { mutableStateOf<String?>(null) }
    var lastUtilityName by rememberSaveable { mutableStateOf<String?>(null) }
    val utility = utilityName?.let { name -> TvUtilityScreen.entries.firstOrNull { it.name == name } }
    val lastUtility = lastUtilityName?.let { name -> TvUtilityScreen.entries.firstOrNull { it.name == name } }
    var searchDetail by remember { mutableStateOf<TvDetailPage?>(null) }
    var searchVideo by remember { mutableStateOf<Video?>(null) }
    var searchShort by remember { mutableStateOf<Pair<Video, List<Video>>?>(null) }
    var restoreSearch by remember { mutableIntStateOf(0) }
    var restoreRail by remember { mutableIntStateOf(0) }
    val utilityRequesters = remember { TvUtilityScreen.entries.associateWith { FocusRequester() } }
    val context = LocalContext.current
    val settings by context.graph.settings.state.collectAsState()
    val reduceMotion = settings.reduceAnimation

    LaunchedEffect(restoreRail) {
        if (restoreRail == 0) return@LaunchedEffect
        withFrameNanos { }
        lastUtility?.let { utilityRequesters[it]?.let { req -> runCatching { req.requestFocus() } } }
    }

    val openUtility: (TvUtilityScreen) -> Unit = { target ->
        lastUtilityName = target.name
        utilityName = target.name
    }
    val closeUtility: () -> Unit = {
        utilityName = null
        searchDetail = null
        searchVideo = null
        searchShort = null
        restoreRail++
    }
    val searchCallbacks = remember {
        TvSearchCallbacks(
            onBack = closeUtility,
            onVideoClick = { video ->
                if (video.isShort) searchShort = video to listOf(video) else searchVideo = video
            },
            onChannelClick = { ch -> searchDetail = TvDetailPage.ChannelDetail(ch, TvTab.Home) },
            onPlaylistClick = { pl -> searchDetail = TvDetailPage.PlaylistDetail(pl, TvTab.Home) },
        )
    }

    CompositionLocalProvider(
        LocalTvUtilityOpener provides openUtility,
        LocalTvUtilityRequesters provides utilityRequesters,
    ) {
        TvLaunchIntroHost(reduceMotion = reduceMotion) {
        Box(modifier = modifier.fillMaxSize()) {
            Box(
                modifier = if (utility != null) Modifier.fillMaxSize().focusProperties { canFocus = false }
                else Modifier.fillMaxSize(),
            ) {
                TvRoot()
            }
            when (utility) {
                TvUtilityScreen.SEARCH -> TvSearchHost(
                    state = TvSearchHostState(
                        detailPage = searchDetail,
                        activeVideo = searchVideo,
                        activeShort = searchShort,
                        restoreSearch = restoreSearch,
                    ),
                    callbacks = searchCallbacks,
                    onCloseDetail = { searchDetail = null; restoreSearch++ },
                    onCloseVideo = {
                        searchVideo = null
                        searchShort = null
                        if (searchDetail == null) restoreSearch++
                    },
                )
                TvUtilityScreen.SETTINGS -> TvSettingsScreen(onBack = closeUtility)
                null -> Unit
            }
        }
        }
    }
}

private data class TvSearchHostState(
    val detailPage: TvDetailPage?,
    val activeVideo: Video?,
    val activeShort: Pair<Video, List<Video>>?,
    val restoreSearch: Int,
)

@Composable
private fun TvSearchHost(
    state: TvSearchHostState,
    callbacks: TvSearchCallbacks,
    onCloseDetail: () -> Unit,
    onCloseVideo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val detailPage = state.detailPage
    val activeVideo = state.activeVideo
    val activeShort = state.activeShort
    val playerOpen = activeVideo != null || activeShort != null
    var enterDetail by remember(detailPage) { mutableStateOf(detailPage != null) }
    val covered = detailPage != null || playerOpen
    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = if (covered) Modifier.fillMaxSize().focusProperties { canFocus = false }
            else Modifier.fillMaxSize(),
        ) {
            TvSearchScreen(callbacks = callbacks, restoreFocus = state.restoreSearch)
        }
        if (detailPage != null) {
            if (!playerOpen) {
                BackHandler(enabled = true, onBack = onCloseDetail)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .tvPageBackdrop()
                    .padding(horizontal = DetailHorizontalMargin, vertical = DetailVerticalMargin)
                    .let { if (playerOpen) it.focusProperties { canFocus = false } else it },
            ) {
                TvSearchDetailBody(
                    detailPage = detailPage,
                    shouldEnterContent = enterDetail,
                    onEnterConsumed = { enterDetail = false },
                    onClose = onCloseDetail,
                    onVideoClick = callbacks.onVideoClick,
                )
            }
        }
        if (activeVideo != null) {
            TvWatchScreen(
                video = activeVideo,
                onBack = {
                    if (detailPage != null) enterDetail = true
                    onCloseVideo()
                },
            )
        }
        if (activeShort != null) {
            TvShortsPlayerScreen(
                queue = TvShortsLogic.buildQueueFromStart(activeShort.first, activeShort.second),
                startId = activeShort.first.id,
                onBack = {
                    if (detailPage != null) enterDetail = true
                    onCloseVideo()
                },
            )
        }
    }
}

@Composable
private fun TvSearchDetailBody(
    detailPage: TvDetailPage,
    shouldEnterContent: Boolean,
    onEnterConsumed: () -> Unit,
    onClose: () -> Unit,
    onVideoClick: (Video) -> Unit,
) {
    when (detailPage) {
        is TvDetailPage.ChannelDetail -> TvChannelPane(
            initialChannel = detailPage.channel,
            shouldEnterContent = shouldEnterContent,
            onRequestEnter = {},
            onEnterConsumed = onEnterConsumed,
            onContentFocused = {},
            onMoveLeftToRail = onClose,
            onVideoClick = onVideoClick,
        )
        is TvDetailPage.PostDetail -> TvPostPane(
            post = detailPage.post,
            shouldEnterContent = shouldEnterContent,
            onEnterConsumed = onEnterConsumed,
            onContentFocused = {},
            onMoveLeftToRail = onClose,
            onVideoClick = onVideoClick,
        )
        is TvDetailPage.PlaylistDetail -> TvPlaylistPane(
            item = detailPage.item,
            shouldEnterContent = shouldEnterContent,
            onRequestEnter = {},
            onEnterConsumed = onEnterConsumed,
            onContentFocused = {},
            onMoveLeftToRail = onClose,
            onVideoClick = onVideoClick,
        )
    }
}
