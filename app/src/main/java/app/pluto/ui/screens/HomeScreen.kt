package app.pluto.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import app.pluto.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.pluto.R
import app.pluto.core.YouTube
import app.pluto.core.model.AccountInfo
import app.pluto.core.model.Chip
import app.pluto.core.model.Feed
import app.pluto.data.FeedLayout
import app.pluto.data.HomeComposer
import app.pluto.data.HomeLayout
import app.pluto.data.IncognitoMode
import app.pluto.ui.LocalAppState
import app.pluto.ui.LocalWindowLayout
import app.pluto.ui.PageWidth
import app.pluto.ui.components.ActionPill
import app.pluto.ui.components.AppSwitcher
import app.pluto.ui.icons.PlutoCuteAppIcon
import app.pluto.ui.components.cardShape
import app.pluto.ui.components.FEED_GAP
import app.pluto.ui.components.LocalAmbient
import app.pluto.ui.components.MessageState
import app.pluto.ui.components.Mosaic
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.PAGE_GUTTER
import app.pluto.ui.components.PillSize
import app.pluto.ui.components.PlutoApp
import app.pluto.ui.components.TopicBar
import app.pluto.ui.components.cardSkeletons
import app.pluto.ui.components.feedShelves
import app.pluto.ui.components.glassPane
import app.pluto.ui.components.lead
import app.pluto.ui.components.tabletHome
import app.pluto.ui.navigation.Tab
import app.pluto.ui.haptics.Haptic
import app.pluto.ui.haptics.rememberHaptics
import app.pluto.ui.theme.accent
import app.pluto.util.Thumbnails
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map

/**
 * Home. Signed in, it's YouTube's own recommendations with its topic chips.
 * Signed out YouTube sends an empty page, so Oriel composes one on the
 * device from what you watched and the channels you follow, plus trending
 * topics, and offers the same kind of chips.
 */
@Composable
fun HomeScreen() {
    val app = LocalAppState.current
    val graph = app.graph
    val incognito by IncognitoMode.enabled.collectAsState()
    val signedIn by graph.account.signedIn.collectAsState()
    val account by graph.account.account.collectAsState()
    val profile by graph.account.active.collectAsState()
    val context = LocalContext.current
    val homeSeen = remember(profile.id, signedIn) { HomeSeen(context, "${profile.id}_$signedIn") }
    val model: FeedModel = viewModel(key = "home:${profile.id}:$signedIn") {
        FeedModel(graph, cacheKey = "home-$signedIn", load = { fresh ->
            if (signedIn) {
                if (fresh) freshHome(graph, homeSeen.snapshot()) else graph.yt.browse(YouTube.HOME, fresh = false)
            } else graph.homeComposer.compose(fresh)
        }, more = { token -> if (token.startsWith(HomeComposer.MORE)) graph.homeComposer.more(token) else graph.yt.more(token) }, hideWatched = true)
    }
    val state by model.state.collectAsState()
    LaunchedEffect(state.feed, homeSeen) { state.feed?.let(homeSeen::record) }
    val listState = rememberPageState()
    LaunchedEffect(model, listState) {
        model.state.map { it.refreshVersion }.distinctUntilChanged().drop(1).collect {
            // Stable row keys otherwise keep an old video anchored when the new ranking moves it down.
            listState.requestScrollToItem(0)
        }
    }
    // Another account signing in to this profile reuses its model: its feed goes.
    val owner = accountOwner(account)
    LaunchedEffect(model, owner) {
        if (owner == null || model.owner == owner) return@LaunchedEffect
        val before = model.owner
        model.owner = owner
        if (before != null) { model.selectedChip = null; model.reload(fresh = true) }
    }
    var selected by model::selectedChip
    val baseChips = model.baseChips.ifEmpty { state.feed?.takeIf { selected == null }?.chips.orEmpty() }
    val bannerDismissed by graph.settings.state.collectSlice { it.signInBannerDismissed }
    val homeShorts by graph.settings.state.collectSlice { it.homeShorts }
    val homeLayout by graph.settings.state.collectSlice { it.homeLayout }
    val shownFeed = homeShownFeed(state.feed, homeShorts)
    val layout = LocalWindowLayout.current
    val columns = layout.masonryColumns(PageWidth.Feed)
    // On a tablet the whole feed is one masonry item, so its footer coming into view is the near-end signal.
    LaunchedEffect(listState, layout.wide, model) {
        if (!layout.wide) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            info.totalItemsCount > 0 && last?.index == info.totalItemsCount - 1 && last.offset + last.size <= info.viewportEndOffset + 600
        }.distinctUntilChanged().collectLatest { near ->
            while (near) {
                model.loadMore()
                delay(1_000)
            }
        }
    }

    fun loaderFor(chip: Chip?): (suspend (Boolean) -> Feed)? {
        if (chip == null) return null
        if (!signedIn) {
            val topic = HomeComposer.topicOf(chip) ?: return null
            return { fresh -> graph.homeComposer.topic(topic, fresh) }
        }
        return { fresh -> graph.homeComposer.filter(chip, fresh) }
    }
    val chips = remember(signedIn, baseChips, selected) {
        if (signedIn) {
            baseChips.mapIndexed { i, c -> c.copy(selected = if (selected == null) i == 0 else c.title == selected) }
        } else HomeComposer.chips(selected?.let { s -> HomeComposer.chips().firstOrNull { it.title == s }?.token })
    }

    val feedLayout by graph.settings.state.collectSlice { it.feedLayout }
    val mosaic = remember(model, homeLayout, feedLayout) { Mosaic(if (homeLayout == HomeLayout.YOUTUBE) FeedLayout.LARGE else feedLayout) }

    fun retry() {
        val chip = chips.firstOrNull { it.selected && it.title == selected }
        model.reload(true, loaderFor(chip), key = chip?.title)
    }

    // The header hides while the feed scrolls down and comes back on the way up.
    var headerShown by remember { mutableStateOf(true) }
    LaunchedEffect(listState) {
        var lastIndex = listState.firstVisibleItemIndex
        var lastOffset = listState.firstVisibleItemScrollOffset
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }.collect { (index, offset) ->
            when {
                index > lastIndex || (index == lastIndex && offset > lastOffset + 10) -> headerShown = false
                index < lastIndex || (index == lastIndex && offset < lastOffset - 10) -> headerShown = true
            }
            if (index == 0 && offset < 8) headerShown = true
            lastIndex = index
            lastOffset = offset
        }
    }
    val pinned = PinnedBar(
        {
            AnimatedVisibility(
                visible = headerShown,
                enter = fadeIn(tween(160)) + slideInVertically(tween(180)) { -it },
                exit = fadeOut(tween(140)) + slideOutVertically(tween(160)) { -it },
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
            ) {
                HomeHeader(chips, incognito) { chip ->
                    // Another feed starts at its top.
                    if (listState.firstVisibleItemIndex > 0) listState.requestScrollToItem(0)
                    val first = chips.firstOrNull()
                    if (chip.title == first?.title || chip.title == selected) {
                        selected = null
                        model.reload(false)
                    } else {
                        model.reload(false, loaderFor(chip) ?: return@HomeHeader, key = chip.title)
                        selected = chip.title
                    }
                }
            }
        },
    )
    CompositionLocalProvider(LocalPinnedBar provides pinned, LocalAmbient provides shownFeed?.lead()?.let { Thumbnails.of(it, 320) }) {
        PageScaffold(
            title = null,
            state = listState,
            tab = Tab.HOME,
            refreshing = state.refreshing,
            onRefresh = ::retry,
            onNearEnd = if (layout.wide) null else model::loadMore,
            onShown = model::refreshIfStale,
            onAtTop = model::readerAt,
        ) {
            refreshNotice(state, onRetry = ::retry)
            if (!signedIn && !bannerDismissed) item(key = "signin", contentType = "banner") {
                SignInCard(onSignIn = { app.signIn() }, onDismiss = { graph.settings.update { it.copy(signInBannerDismissed = true) } })
            }
            when {
                shownFeed == null && state.loading -> cardSkeletons(5, columns, feedLayout)
                // A chip's page that failed is tried again as that chip, not as the whole feed under it.
                shownFeed == null && state.error != null -> item(key = "error", contentType = "message") { MessageState(state.error!!, action = "Try again", onAction = ::retry) }
                shownFeed != null && shownFeed.isEmpty && !state.loading -> item(key = "empty", contentType = "message") {
                    MessageState(shownFeed.message ?: "Nothing here yet. Watch something or follow a few channels and Home fills in.", icon = OrielIcons.Home)
                }
                shownFeed != null -> {
                    if (state.loading) cardSkeletons(5, columns, if (homeLayout == HomeLayout.YOUTUBE) FeedLayout.LARGE else feedLayout)
                    else if (layout.wide && homeLayout == HomeLayout.PLUTO) {
                        // A wide tablet, portrait or landscape: an irregular masonry of videos and posts,
                        // with Shorts kept in their own shelf at the same place as the phone's.
                        tabletHome(shownFeed, keyPrefix = "home", columns = columns.coerceAtLeast(2))
                    } else {
                        // YouTube's Home is one card after another; Pluto's own keeps its mixed rows.
                        feedShelves(
                            shownFeed, keyPrefix = "home", columns = if (homeLayout == HomeLayout.YOUTUBE) 1 else columns,
                            shortColumns = layout.shortColumns(PageWidth.Feed), mosaic = mosaic,
                        )
                    }
                }
            }
            feedFooter(state, onRetry = model::retryMore)
        }
    }
}

@Composable
private fun HomeHeader(chips: List<Chip>, incognito: Boolean, onSelect: (Chip) -> Unit) {
    val app = LocalAppState.current
    val haptics = rememberHaptics()
    val settings by app.graph.settings.state.collectAsState()
    val iconTouch = Modifier.pointerInput(Unit) {
        detectTapGestures(onLongPress = {
            val enabled = IncognitoMode.toggle()
            haptics.play(if (enabled) Haptic.ToggleOn else Haptic.ToggleOff)
            app.notice(if (enabled) "Incognito is on" else "Incognito is off")
        })
    }
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = FEED_GAP, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The chosen icon, transparent, then the wordmark in SK Pupok.
        if (settings.cuteIconStyle() == null) {
            Image(
                painterResource(R.drawable.pluto_sphere),
                null,
                iconTouch.size(32.dp),
            )
        } else {
            PlutoCuteAppIcon(
                config = settings.cuteIconConfig(),
                modifier = iconTouch,
                size = 32.dp,
                shape = RoundedCornerShape(9.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        AppSwitcher(PlutoApp.YouTube, onPick = {})
        if (incognito) IncognitoBadge()
        Spacer(Modifier.weight(1f))
        TopicBar(chips, onSelect = onSelect)
    }
}

@Composable
fun SignInCard(
    onSignIn: () -> Unit,
    onDismiss: (() -> Unit)?,
    text: String = "Sign in to get your recommendations, subscriptions feed, playlists and history from YouTube. Everything else works without an account.",
    /** On a page of glass panes, it's one of them. */
    glass: Boolean = false,
) {
    val glow = accent()
    Column(
        Modifier.padding(horizontal = if (glass) PAGE_GUTTER else FEED_GAP, vertical = 4.dp).widthIn(max = 640.dp).fillMaxWidth()
            .then(if (glass) Modifier.glassPane() else Modifier.clip(cardShape()).background(MaterialTheme.colorScheme.surfaceVariant))
            // The accent, faintly, from the corner the icon sits in: the one card on the page that asks for something.
            .drawBehind { drawRect(Brush.radialGradient(listOf(glow.copy(alpha = 0.22f), Color.Transparent), center = Offset.Zero, radius = size.width * 0.8f)) }
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(OrielIcons.Person, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text("Make it yours", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (onDismiss != null) Icon(OrielIcons.Close, "Dismiss", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onDismiss).padding(12.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        ActionPill("Sign in with Google", OrielIcons.SignIn, onSignIn, filled = true, size = PillSize.Medium)
    }
}

/** Who's signed in, to tell one account's feeds from another's. */
fun accountOwner(account: AccountInfo?): String? = account?.let { it.email ?: it.handle ?: it.name }

@Composable
private fun IncognitoBadge() {
    Spacer(Modifier.width(8.dp))
    Text(
        "Incognito",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
            .padding(horizontal = 9.dp, vertical = 5.dp),
    )
}

/** Home's feed without playlists when the setting is off; the setting changes it at once. */
@Composable
private fun homeShownFeed(feed: Feed?, showShorts: Boolean): Feed? {
    val showPlaylists by LocalAppState.current.graph.settings.state.collectSlice { it.homePlaylists }
    return remember(feed, showPlaylists, showShorts) {
        if (feed == null) return@remember feed
        var shown = if (showPlaylists) feed else HomeComposer.dropPlaylists(feed)
        if (!showShorts) shown = HomeComposer.dropShorts(shown)
        shown
    }
}
