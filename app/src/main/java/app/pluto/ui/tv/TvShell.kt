package app.pluto.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import app.pluto.core.model.Channel
import app.pluto.core.model.Post
import app.pluto.core.model.Video
import app.pluto.ui.glass.LocalAppBackdrop
import app.pluto.ui.glass.backdrop.backdrops.rememberLayerBackdrop
import app.pluto.ui.glass.backdropWanted

private val TvHorizontalMargin = 48.dp
private val TvVerticalMargin = 27.dp
private val TvPaneGap = 24.dp

private val TvShellNavSaver = Saver<TvShellNavState, String>(
    save = { "${it.focus.encode()}\n@${it.contentFocused}" },
    restore = { raw ->
        val split = raw.lastIndexOf("\n@")
        TvShellNavState().apply {
            focus = TvFocusState.decode(if (split >= 0) raw.substring(0, split) else raw)
            contentFocused = split >= 0 && raw.substring(split + 2).toBoolean()
        }
    },
)

private class TvShellNavState {
    var focus by mutableStateOf(TvFocusState())
    var detail by mutableStateOf<TvDetailPage?>(null)
    var pendingTab by mutableStateOf<TvTab?>(null)
    var pendingDetail by mutableStateOf(false)
    var contentFocused by mutableStateOf(false)

    fun select(tab: TvTab) {
        contentFocused = false
        val keepDetail = detail != null && tab == focus.selectedTab
        if (!keepDetail) {
            detail = null
            pendingDetail = false
            pendingTab = null
        }
        focus = focus.selectTab(tab)
    }

    fun enter(tab: TvTab) {
        if (detail != null && tab == focus.selectedTab) {
            pendingDetail = true
            return
        }
        detail = null
        pendingDetail = false
        focus = focus.selectTab(tab)
        pendingTab = tab
    }

    fun openChannel(channel: Channel) {
        pendingTab = null
        pendingDetail = true
        contentFocused = true
        detail = TvDetailPage.ChannelDetail(channel, fromTab = focus.selectedTab)
    }

    fun openPlaylist(item: TvPlaylistItem) {
        pendingTab = null
        pendingDetail = true
        contentFocused = true
        detail = TvDetailPage.PlaylistDetail(item, fromTab = focus.selectedTab)
    }

    fun closeDetail() {
        val current = detail ?: return
        detail = null
        pendingDetail = false
        focus = focus.selectTab(current.fromTab)
        pendingTab = current.fromTab
    }

    fun backToRail() {
        pendingTab = null
        pendingDetail = false
        contentFocused = false
    }
}

@Composable
fun TvShell(
    onVideoClick: (Video) -> Unit,
    onChannelClick: ((Channel) -> Unit)? = null,
    onPlaylistClick: ((TvPlaylistItem) -> Unit)? = null,
    restoreFocus: Int = 0,
    onShortClick: ((Video, List<Video>) -> Unit)? = null,
) {
    val nav = rememberSaveable(saver = TvShellNavSaver) { TvShellNavState() }
    val railRequesters = remember {
        TvTab.entries.associateWith { FocusRequester() }
    }
    val emptyFocusRequester = remember { FocusRequester() }

    fun focusRail() {
        nav.backToRail()
        val target = nav.focus.selectedTab.takeIf { it in railRequesters } ?: TvTab.Home
        railRequesters[target]?.requestFocus()
    }

    LaunchedEffect(Unit) {
        railRequesters[nav.focus.selectedTab]?.requestFocus()
    }
    RestoreShellFocus(restoreFocus, nav, railRequesters)

    BackHandler(enabled = nav.detail != null || nav.contentFocused) {
        if (nav.detail != null) nav.closeDetail() else focusRail()
    }

    val glass = backdropWanted()
    val backdrop = rememberLayerBackdrop()
    val tabTransition = TvStyle.pageTransition()
    val openPost: (Post) -> Unit = { post ->
        nav.detail = TvDetailPage.PostDetail(post, nav.focus.selectedTab)
        nav.pendingDetail = true
        nav.pendingTab = null
        nav.contentFocused = true
    }
    CompositionLocalProvider(LocalTvPostOpener provides openPost) {
        Row(
        modifier = Modifier
            .fillMaxSize()
            .tvPageBackdrop()
            .padding(horizontal = TvHorizontalMargin, vertical = TvVerticalMargin),
        horizontalArrangement = Arrangement.spacedBy(TvPaneGap),
    ) {
        CompositionLocalProvider(LocalAppBackdrop provides if (glass) backdrop else null) {
            TvSideRail(
                selectedTab = nav.focus.selectedTab,
                focusRequesters = railRequesters,
                onSelect = nav::select,
                onEnterContent = nav::enter,
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .tvRecordBackdrop(glass, backdrop),
        ) {
            val detail = nav.detail
            if (detail != null) {
                TvDetailHost(
                    page = detail,
                    pendingEnter = nav.pendingDetail,
                    onRequestEnter = { nav.pendingDetail = true },
                    onEnterConsumed = { nav.pendingDetail = false },
                    onContentFocused = { nav.contentFocused = true },
                    onMoveLeftToRail = ::focusRail,
                    onVideoClick = onVideoClick,
                    onPlaylistClick = { item -> onPlaylistClick?.invoke(item) ?: nav.openPlaylist(item) },
                )
            } else {
                AnimatedContent(
                    targetState = nav.focus.selectedTab,
                    transitionSpec = { tabTransition },
                    label = "tvTabContent",
                ) { activeTab ->
                    TvTabContent(
                        tab = activeTab,
                        focusState = nav.focus,
                        pendingEnterTab = nav.pendingTab,
                        onEnterConsumed = { tab -> if (nav.pendingTab == tab) nav.pendingTab = null },
                        emptyFocusRequester = emptyFocusRequester,
                        onItemFocused = { tab, itemKey ->
                            nav.contentFocused = true
                            nav.focus = nav.focus.rememberFocus(tab, itemKey)
                        },
                        onMoveLeftToRail = ::focusRail,
                        onVideoClick = onVideoClick,
                        onChannelClick = { channel -> onChannelClick?.invoke(channel) ?: nav.openChannel(channel) },
                        onPlaylistClick = { item -> onPlaylistClick?.invoke(item) ?: nav.openPlaylist(item) },
                        onShortClick = onShortClick,
                        onOpenYou = {
                            nav.select(TvTab.You)
                            nav.pendingTab = TvTab.You
                        },
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun RestoreShellFocus(
    restoreFocus: Int,
    nav: TvShellNavState,
    railRequesters: Map<TvTab, FocusRequester>,
) {
    LaunchedEffect(restoreFocus, nav.detail, nav.contentFocused) {
        if (restoreFocus <= 0) return@LaunchedEffect
        when {
            nav.detail != null -> nav.pendingDetail = true
            nav.contentFocused -> nav.pendingTab = nav.focus.selectedTab
            else -> railRequesters[nav.focus.selectedTab]?.requestFocus()
        }
    }
}

@Composable
private fun TvDetailHost(
    page: TvDetailPage,
    pendingEnter: Boolean,
    onRequestEnter: () -> Unit,
    onEnterConsumed: () -> Unit,
    onContentFocused: () -> Unit,
    onMoveLeftToRail: () -> Unit,
    onVideoClick: (Video) -> Unit,
    onPlaylistClick: (TvPlaylistItem) -> Unit,
) {
    key(page) {
        when (page) {
            is TvDetailPage.ChannelDetail -> TvChannelPane(
                initialChannel = page.channel,
                shouldEnterContent = pendingEnter,
                onRequestEnter = onRequestEnter,
                onEnterConsumed = onEnterConsumed,
                onContentFocused = onContentFocused,
                onMoveLeftToRail = onMoveLeftToRail,
                onVideoClick = onVideoClick,
                onPlaylistClick = onPlaylistClick,
            )
            is TvDetailPage.PlaylistDetail -> TvPlaylistPane(
                item = page.item,
                shouldEnterContent = pendingEnter,
                onRequestEnter = onRequestEnter,
                onEnterConsumed = onEnterConsumed,
                onContentFocused = onContentFocused,
                onMoveLeftToRail = onMoveLeftToRail,
                onVideoClick = onVideoClick,
            )
            is TvDetailPage.PostDetail -> TvPostPane(
                post = page.post,
                shouldEnterContent = pendingEnter,
                onEnterConsumed = onEnterConsumed,
                onContentFocused = onContentFocused,
                onMoveLeftToRail = onMoveLeftToRail,
                onVideoClick = onVideoClick,
            )
        }
    }
}
