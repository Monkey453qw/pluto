package app.pluto.ui.tv

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import app.pluto.core.model.Channel
import app.pluto.core.model.Post
import app.pluto.core.model.Video

internal val LocalTvPostOpener = staticCompositionLocalOf<((Post) -> Unit)?> { null }

/** Opens the TV Shorts player from any card; set by [TvRoot] while the shell is shown. */
internal val LocalTvShortOpener = staticCompositionLocalOf<((Video, List<Video>) -> Unit)?> { null }

@Composable
fun TvRoot(
    onVideoClick: ((Video) -> Unit)? = null,
    onChannelClick: ((Channel) -> Unit)? = null,
    onPlaylistClick: ((TvPlaylistItem) -> Unit)? = null,
) {
    var watching by remember { mutableStateOf<Video?>(null) }
    var watchingShort by remember { mutableStateOf<Pair<Video, List<Video>>?>(null) }
    var restoreFocus by remember { mutableIntStateOf(0) }
    val activeVideo = watching
    val activeShort = watchingShort
    val handleVideoClick: (Video) -> Unit = onVideoClick ?: { video ->
        if (video.isShort) watchingShort = video to listOf(video) else watching = video
    }
    val handleShortClick: (Video, List<Video>) -> Unit = { video, queue -> watchingShort = video to queue }
    val covered = activeVideo != null || activeShort != null
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize().let { if (covered) it.focusProperties { canFocus = false } else it },
        ) {
            CompositionLocalProvider(LocalTvShortOpener provides handleShortClick) {
                TvShell(
                    onVideoClick = handleVideoClick,
                    onChannelClick = onChannelClick,
                    onPlaylistClick = onPlaylistClick,
                    restoreFocus = restoreFocus,
                    onShortClick = handleShortClick,
                )
            }
        }
        if (activeVideo != null) {
            TvWatchScreen(
                video = activeVideo,
                onBack = { watching = null; restoreFocus++ },
            )
        }
        if (activeShort != null) {
            TvShortsPlayerScreen(
                queue = TvShortsLogic.buildQueueFromStart(activeShort.first, activeShort.second),
                startId = activeShort.first.id,
                onBack = { watchingShort = null; restoreFocus++ },
            )
        }
    }
}

@Composable
internal fun TvTabContent(
    tab: TvTab,
    focusState: TvFocusState,
    pendingEnterTab: TvTab?,
    onEnterConsumed: (TvTab) -> Unit,
    emptyFocusRequester: FocusRequester,
    onItemFocused: (TvTab, String) -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
    onChannelClick: (Channel) -> Unit,
    onPlaylistClick: (TvPlaylistItem) -> Unit,
    onShortClick: ((Video, List<Video>) -> Unit)? = null,
    onOpenYou: () -> Unit = {},
) {
    when (tab) {
        TvTab.Home -> TvHomeScreen(
            rememberedKey = focusState.lastFocusFor(TvTab.Home),
            shouldEnterContent = pendingEnterTab == TvTab.Home,
            onEnterConsumed = { onEnterConsumed(TvTab.Home) },
            emptyFocusRequester = emptyFocusRequester,
            onItemFocused = { onItemFocused(TvTab.Home, it) },
            onMoveLeftToRail = onMoveLeftToRail,
            onVideoClick = onVideoClick,
            onShortClick = onShortClick,
            onOpenYou = onOpenYou,
        )
        TvTab.Shorts -> TvShortsFeedPane(
            rememberedKey = focusState.lastFocusFor(TvTab.Shorts),
            shouldEnterContent = pendingEnterTab == TvTab.Shorts,
            onEnterConsumed = { onEnterConsumed(TvTab.Shorts) },
            emptyFocusRequester = emptyFocusRequester,
            onItemFocused = { onItemFocused(TvTab.Shorts, it) },
            onMoveLeftToRail = onMoveLeftToRail,
            onShortClick = onShortClick ?: { video, queue -> onVideoClick(queue.firstOrNull { it.id == video.id } ?: video) },
        )
        TvTab.Subscriptions -> TvSubscriptionsPane(
            shouldEnterContent = pendingEnterTab == TvTab.Subscriptions,
            onEnterConsumed = { onEnterConsumed(TvTab.Subscriptions) },
            emptyFocusRequester = emptyFocusRequester,
            onItemFocused = { onItemFocused(TvTab.Subscriptions, it) },
            onMoveLeftToRail = onMoveLeftToRail,
            onVideoClick = onVideoClick,
            onChannelClick = onChannelClick,
            onShortClick = onShortClick,
        )
        TvTab.You -> TvLibraryPane(
            config = TvLibraryPaneConfig(
                rememberedKey = focusState.lastFocusFor(TvTab.You),
                shouldEnterContent = pendingEnterTab == TvTab.You,
                onEnterConsumed = { onEnterConsumed(TvTab.You) },
                emptyFocusRequester = emptyFocusRequester,
                onItemFocused = { onItemFocused(TvTab.You, it) },
                onMoveLeftToRail = onMoveLeftToRail,
                onVideoClick = onVideoClick,
                onChannelClick = onChannelClick,
                onPlaylistClick = onPlaylistClick,
            ),
        )
        TvTab.Movies -> TvMoviesPane(
            config = TvMoviesPaneConfig(
                rememberedKey = focusState.lastFocusFor(TvTab.Movies),
                shouldEnterContent = pendingEnterTab == TvTab.Movies,
                onEnterConsumed = { onEnterConsumed(TvTab.Movies) },
                emptyFocusRequester = emptyFocusRequester,
                onItemFocused = { onItemFocused(TvTab.Movies, it) },
                onMoveLeftToRail = onMoveLeftToRail,
            ),
        )
    }
}
