package app.pluto.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import app.pluto.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import app.pluto.ui.assistant.AssistantPanel
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.pluto.core.model.Item
import app.pluto.core.model.Playlist
import app.pluto.ui.components.ChoiceChip
import app.pluto.core.model.Video
import app.pluto.ui.AppState
import app.pluto.ui.LocalAppState
import app.pluto.ui.components.AmbientLight
import app.pluto.ui.components.CARD_CORNER
import app.pluto.ui.components.ItemRow
import app.pluto.ui.components.LoadingRow
import app.pluto.ui.components.MessageState
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.PAGE_GUTTER
import app.pluto.ui.components.PlaylistRow
import app.pluto.ui.components.ScrollMeter
import app.pluto.ui.components.SectionHeader
import app.pluto.ui.components.ShortsStrip
import app.pluto.ui.components.TAB_BAR_HEIGHT
import app.pluto.ui.components.VideoCardSkeleton
import app.pluto.ui.components.VideoRow
import app.pluto.ui.components.feedGutter
import app.pluto.ui.components.feedItem
import app.pluto.ui.components.floatingBarInsets
import app.pluto.ui.components.toPx
import app.pluto.ui.glass.LocalAppBackdrop
import app.pluto.ui.glass.backdrop.backdrops.layerBackdrop
import app.pluto.ui.glass.backdrop.backdrops.rememberLayerBackdrop
import app.pluto.ui.glass.backdropWanted
import app.pluto.ui.screens.rememberPageState
import app.pluto.ui.theme.ArtworkPalette
import app.pluto.ui.theme.LocalLiquidMotion
import app.pluto.ui.theme.LocalReduceAnimation
import app.pluto.ui.theme.Sp
import app.pluto.ui.theme.smoothstep
import app.pluto.util.Thumbnails
import kotlinx.coroutines.delay

/** Lets the watch page open the player's Chapters & Ask sheet. */
internal val LocalOpenChapters = androidx.compose.runtime.staticCompositionLocalOf<() -> Unit> { {} }

/** The watch page's up-next queue filters: everything, more from this creator, or Shorts. */
enum class WatchQueueFilter(val label: String) { ALL("All"), CREATOR("From creator"), SHORTS("Shorts") }

private fun filterRelated(related: List<Item>, filter: WatchQueueFilter, creatorId: String?): List<Item> = when (filter) {
    WatchQueueFilter.ALL -> related
    WatchQueueFilter.CREATOR -> related.filter { it is Video && creatorId != null && it.channel?.id == creatorId }
    WatchQueueFilter.SHORTS -> related.filter { it is Video && it.isShort }
}

/**
 * The watch page under the video, in the light of its picture: its title, who made it, what it's about,
 * what someone said of it, the playlist being played, and what to watch next, with what can be
 * done with it on a dock over them. What it's about and the comments open as panels, the video playing on above.
 */
@Composable
fun WatchContent(app: AppState, palette: ArtworkPalette, modifier: Modifier = Modifier, split: WatchSplit? = null) {
    val onOpenChapters = LocalOpenChapters.current
    val state by app.watch.state.collectAsState()
    val settings by app.graph.settings.state.collectAsState()
    val video = state.video ?: return
    // Built over a few frames, top first: all at once, it would hold up the flight it arrives in.
    var built by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (built < BUILD_STEPS) { withFrameNanos { }; built++ } }
    if (built == 0) return
    var commentsOpen by rememberSaveable(video.id) { mutableStateOf(false) }
    var aboutOpen by rememberSaveable(video.id) { mutableStateOf(false) }
    var transcriptOpen by rememberSaveable(video.id) { mutableStateOf(false) }
    var chatOpen by rememberSaveable(video.id) { mutableStateOf(false) }
    var queueFilter by rememberSaveable(video.id) { mutableStateOf(WatchQueueFilter.ALL) }
    var reorder by rememberSaveable(video.id) { mutableStateOf(false) }
    val listState = rememberPageState()
    val relatedState = rememberPageState()
    LaunchedEffect(video.id) { listState.scrollToItem(0); relatedState.scrollToItem(0) }
    // The page outlives its visit; the panels over it don't.
    LaunchedEffect(app.sheet) {
        snapshotFlow { app.sheet.progress.value < 0.01f }.collect {
            if (it) {
                commentsOpen = false
                aboutOpen = false
                transcriptOpen = false
                chatOpen = false
                app.watch.chat.stop()
            }
        }
    }
    // The list that ends in what to watch next: the page's own, or the second pane's.
    val endList = if (split != null) relatedState else listState
    val nearEnd by remember(endList) { derivedStateOf { endList.layoutInfo.visibleItemsInfo.lastOrNull()?.index?.let { it >= endList.layoutInfo.totalItemsCount - 4 } == true } }
    val relatedDrag = rememberRelatedReorder(app, endList, video.id, state.related)
    LaunchedEffect(reorder, video.id) { if (!reorder) relatedDrag.cancel() }
    LaunchedEffect(nearEnd, state.relatedContinuation) { if (nearEnd) app.watch.loadMoreRelated() }
    // Liquid, a panel grows out of the card or the button that opened it and shrinks back into it.
    val morph = remember { PanelMorph() }
    val about = remember { PanelMorph() }
    val transcriptMorph = remember { PanelMorph() }
    val transcriptList = rememberPageState()
    val chatMorph = remember { PanelMorph() }
    val density = LocalDensity.current
    fun PanelMorph.leave(from: String) {
        this.from = boundsOf(from)
        fromCorner = with(density) { (if (from == "dock") TAB_BAR_HEIGHT / 2 else CARD_CORNER).toPx() }
    }
    val openFrom = { from: String -> morph.leave(from); app.watch.openComments(); commentsOpen = true }
    // The dock and the panel are glass over the page: the page records itself for them, and they stay outside it.
    val backdrop = rememberLayerBackdrop()
    val glass = backdropWanted()
    val primaryModifier = if (split != null) {
        Modifier.padding(top = split.videoHeight).width(split.primaryWidth).fillMaxHeight()
    } else {
        Modifier.fillMaxSize()
    }
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .then(if (glass) Modifier.layerBackdrop(backdrop) else Modifier)
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(palette.wash, palette.background, palette.background))),
        ) {
            // The picture's own light, running smoothly across both panes in split view.
            val meter = remember(listState) { ScrollMeter(listState) }
            AmbientLight(
                url = remember(video.id) { Thumbnails.of(video, 320) },
                page = palette.background,
                scrolled = meter::px,
                fadeRight = split != null,
            )
            Box(primaryModifier) {
                WatchList(
                    app, video, state, palette, listState, related = split == null && built >= BUILD_STEPS,
                    filter = queueFilter, onFilter = { queueFilter = it; if (reorder) reorder = false }, onOpenChapters = onOpenChapters,
                    reorder = reorder, drag = relatedDrag,
                    onCard = { key, at -> (if (key == "about") about else morph).cards[key] = at },
                    onOpen = { key -> if (key == "about") { about.leave(key); aboutOpen = true } else openFrom(key) },
                )
            }
            if (split != null && !commentsOpen && !morph.shown) {
                Box(Modifier.fillMaxSize().padding(start = split.primaryWidth)) {
                    SplitRelatedPane(
                        app, state, palette, video, relatedState, queueFilter,
                        onFilter = { queueFilter = it; if (reorder) reorder = false },
                        reorder = reorder, drag = relatedDrag,
                    )
                }
            }
        }
        CompositionLocalProvider(LocalAppBackdrop provides if (glass) backdrop else null) {
            Box(
                primaryModifier.onPlaced {
                    if (split == null) {
                        morph.box = it
                        chatMorph.box = it
                    }
                    about.box = it
                },
            ) {
                WatchPrimaryPanels(
                    app, video, state, built, split, morph, about, transcriptMorph, transcriptList, chatMorph,
                    commentsOpen, aboutOpen, transcriptOpen, chatOpen, openFrom,
                    onCommentsClose = { commentsOpen = false },
                    onAboutClose = { aboutOpen = false },
                    onTranscriptOpen = { transcriptOpen = true },
                    onTranscriptClose = { transcriptOpen = false },
                    onChatOpen = { chatMorph.leave("dock"); chatOpen = true },
                    onChatClose = { chatOpen = false },
                )
            }
            if (split != null) {
                Box(Modifier.fillMaxSize().padding(start = split.primaryWidth).onPlaced { morph.box = it; chatMorph.box = it }) {
                    if (commentsOpen || morph.shown) {
                        CommentsPanel(app, video, commentsOpen, morph) { commentsOpen = false }
                    }
                    // On a wide landscape screen the assistant shares the comments' pane beside the video.
                    if (!video.isLive && settings.aiEnabled && (chatOpen || chatMorph.shown)) {
                        AssistantPanel(app, video, chatOpen, chatMorph) { chatOpen = false }
                    }
                }
            }
        }
        ReorderOverlay(relatedDrag.hasRows, !commentsOpen && !morph.shown, split, nearEnd, reorder) {
            if (!reorder) queueFilter = WatchQueueFilter.ALL
            reorder = !reorder
        }
        BackHandler(enabled = reorder && !app.sheet.fullscreen) { reorder = false }
    }
}

@Composable
private fun BoxScope.WatchPrimaryPanels(
    app: AppState, video: Video, state: WatchState, built: Int, split: WatchSplit?,
    morph: PanelMorph, about: PanelMorph, transcriptMorph: PanelMorph, transcriptList: LazyListState, chatMorph: PanelMorph,
    commentsOpen: Boolean, aboutOpen: Boolean, transcriptOpen: Boolean, chatOpen: Boolean, openFrom: (String) -> Unit,
    onCommentsClose: () -> Unit, onAboutClose: () -> Unit, onTranscriptOpen: () -> Unit, onTranscriptClose: () -> Unit,
    onChatOpen: () -> Unit, onChatClose: () -> Unit,
) {
    val settings by app.graph.settings.state.collectAsState()
    if (built > 1) WatchDock(
        app,
        video,
        state,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .onPlaced {
                morph.cards["dock"] = it
                chatMorph.cards["dock"] = it
            }
            .graphicsLayer {
                alpha = 1f - smoothstep(
                    0.1f,
                    0.6f,
                    maxOf(
                        morph.progress(),
                        about.progress(),
                        chatMorph.progress(),
                    ),
                )
            },
        onComments = { openFrom("dock") },
        onChat = onChatOpen,
    )
    state.page?.let { page ->
        val list = rememberPageState()
        LaunchedEffect(video.id) { list.scrollToItem(0) }
        PagePanel(
            "About",
            null,
            aboutOpen,
            about,
            list,
            onBack = onAboutClose,
            onClose = onAboutClose,
        ) {
            AboutPanel(
                app,
                video,
                page,
                list,
            ) {
                app.watch.wantTranscript()
                onTranscriptOpen()
            }
        }
    }
    PagePanel(
        title = "Transcript",
        count = null,
        open = transcriptOpen,
        morph = transcriptMorph,
        list = transcriptList,
        onBack = onTranscriptClose,
        onClose = onTranscriptClose,
    ) {
        TranscriptPanel(
            app = app,
            video = video,
            list = transcriptList,
        )
    }
    if (video.isLive) {
        state.page?.chatToken?.let { token ->
            ChatPanel(app, video, token, chatOpen, chatMorph, onChatClose)
        }
    } else if (settings.aiEnabled && split == null) {
        AssistantPanel(app, video, chatOpen, chatMorph, onChatClose)
    }
    if (split == null) CommentsPanel(app, video, commentsOpen, morph, onCommentsClose)
}

@Composable
private fun BoxScope.ReorderOverlay(
    hasRows: Boolean, pageClear: Boolean, split: WatchSplit?, nearEnd: Boolean, reorder: Boolean, onToggle: () -> Unit,
) {
    if (!hasRows || !pageClear) return
    if (split == null && !nearEnd) return
    RelatedReorderPill(
        done = reorder,
        onClick = onToggle,
        modifier = Modifier.align(Alignment.BottomEnd).padding(end = PAGE_GUTTER, bottom = if (split != null) 20.dp else 86.dp),
    )
}

@Composable
private fun ChatPanel(
    app: AppState,
    video: Video,
    token: String,
    open: Boolean,
    morph: PanelMorph,
    onClose: () -> Unit,
) {
    val chatList = rememberPageState()

    LaunchedEffect(video.id) {
        chatList.scrollToItem(0)
    }

    val closeChat = {
        app.watch.chat.stop()
        onClose()
    }

    PagePanel(
        "Live chat",
        null,
        open,
        morph,
        chatList,
        onBack = closeChat,
        onClose = closeChat,
    ) {
        LiveChat(
            app = app,
            videoId = video.id,
            token = token,
            list = chatList,
        )
    }
}

@Composable
private fun SplitRelatedPane(
    app: AppState, state: WatchState, palette: ArtworkPalette, video: Video,
    relatedState: LazyListState, queueFilter: WatchQueueFilter, onFilter: (WatchQueueFilter) -> Unit,
    reorder: Boolean, drag: RelatedReorder,
) {
    val groups = remember(state.related, queueFilter) { groupRelated(filterRelated(state.related, queueFilter, video.channel?.id), true) }
    LazyColumn(state = relatedState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)) {
        upNext(app, state, palette, rows = true, filter = queueFilter, onFilter = onFilter) {
            relatedItems(groups, palette, reorder, drag)
        }
    }
}

/** Whether to have the page made before it's asked for: ready under the finger, and coming back up builds nothing. */
@Composable
internal fun rememberWarm(): Boolean {
    var warm by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(1_200); warm = true }
    return warm
}

/** Another video in place of the one shown: its page comes up from below rather than changing under the eye. */
@Composable
private fun Modifier.newPage(id: String): Modifier {
    val reduce = LocalReduceAnimation.current
    val at = remember { Animatable(1f) }
    val shown = remember { arrayOf(id) }
    LaunchedEffect(id) {
        if (shown[0] == id) return@LaunchedEffect
        shown[0] = id
        if (!reduce) { at.snapTo(0f); at.animateTo(1f, Sp.Page.unit) }
    }
    return graphicsLayer {
        alpha = at.value.coerceIn(0f, 1f)
        translationY = (1f - at.value) * 40.dp.toPx()
    }
}

/** The title and what it is; the dock over them; then what to watch next. */
private const val BUILD_STEPS = 3

/** The page itself; [related] when what to watch next follows on it rather than in its own pane. */
@Composable
private fun WatchList(
    app: AppState, video: Video, state: WatchState, palette: ArtworkPalette, list: LazyListState, related: Boolean,
    filter: WatchQueueFilter, onFilter: (WatchQueueFilter) -> Unit,
    onCard: (String, LayoutCoordinates) -> Unit, onOpen: (String) -> Unit,
    onOpenChapters: () -> Unit, reorder: Boolean, drag: RelatedReorder,
) {
    val page = state.page
    val playlist = page?.playlist
    var playlistOpen by rememberSaveable(playlist?.id) { mutableStateOf(false) }
    val current by app.connection.current.collectAsState()
    val segments by app.connection.segments.collectAsState()
    // What to watch next is a list of rows, as the revamped watch page asks.
    val groups = remember(state.related, filter, video.channel?.id) { groupRelated(filterRelated(state.related, filter, video.channel?.id), true) }
    val clear = TAB_BAR_HEIGHT + floatingBarInsets.asPaddingValues().calculateBottomPadding() + 24.dp
    LazyColumn(state = list, modifier = Modifier.fillMaxSize().newPage(video.id), contentPadding = PaddingValues(bottom = clear)) {
        item(key = "title") { TitleBlock(video, palette) }
        item(key = "channel") { ChannelLine(app, video, page?.subscribersText, palette) }
        item(key = "about") { AboutLines(video, page, palette, Modifier.onPlaced { onCard("about", it) }) { onOpen("about") } }
        if (page != null && page.chapters.size > 1) item(key = "chapters") { ChapterStrip(app, page.chapters, palette, onAsk = onOpenChapters) }
        if (page?.commentTeaser != null) item(key = "comments") { CommentsTeaser(page, palette, Modifier.onPlaced { onCard("comments", it) }) { onOpen("comments") } }
        if (playlist != null) playlistPanelItems(app, playlist, current?.id, playlistOpen, { playlistOpen = !playlistOpen }, palette)
        if (segments.isNotEmpty()) item(key = "sponsorblock") { SponsorBlockCard(app, segments, palette) }
        if (related) upNext(app, state, palette, rows = true, filter, onFilter) { relatedItems(groups, palette, reorder, drag) }
    }
}

/**
 * The watch page's two panes on a wide landscape screen: the page lays out as the video's
 * column ([primaryWidth] wide, the picture [videoHeight] tall above its details) beside a column
 * of what to watch next.
 */
class WatchSplit(val videoHeight: androidx.compose.ui.unit.Dp, val primaryWidth: androidx.compose.ui.unit.Dp)

private fun LazyListScope.upNext(
    app: AppState, state: WatchState, palette: ArtworkPalette, rows: Boolean,
    filter: WatchQueueFilter = WatchQueueFilter.ALL, onFilter: (WatchQueueFilter) -> Unit = {},
    items: LazyListScope.() -> Unit,
) {
    when {
        state.loading -> items(4, key = { "rsk$it" }, contentType = { "skeleton" }) { RelatedSkeleton(rows) }
        state.error != null && state.page == null -> item(key = "error") { MessageState(state.error, action = "Try again", onAction = { app.watch.retry() }) }
        else -> {
            if (state.related.isNotEmpty()) item(key = "next") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = PAGE_GUTTER).padding(top = 14.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Next", style = MaterialTheme.typography.titleLarge, color = palette.onBackground,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WatchQueueFilter.entries.forEach { f -> ChoiceChip(f.label, f == filter) { onFilter(f) } }
                    }
                }
            }
            items()
        }
    }
    if (state.loadingMore) item(key = "more") { LoadingRow() }
}

@Composable
private fun CommentsPanel(app: AppState, video: Video, open: Boolean, morph: PanelMorph, onClose: () -> Unit) {
    val talk = app.watch.talk
    val list = rememberPageState()
    LaunchedEffect(video.id) { list.scrollToItem(0) }
    val position = if (open) rememberPosition(app.connection, 500) else null
    val clock = remember(video.id, video.durationSec, position) {
        val length = (video.durationSec ?: 0) * 1000L
        if (length <= 0 || position == null) null else CommentClock(length, position) { app.connection.seekTo(it) }
    }
    val page = app.watch.state.collectAsState().value.page
    // Back steps out one level at a time: the replies, then the panel, and only then (PlayerHost's handler) the watch page.
    val back = { if (talk.state.value.thread != null) talk.closeReplies() else onClose() }
    PagePanel("Comments", page?.commentsCount, open, morph, list, back, onClose) { CommentList(app, talk, list, video.channel?.name, clock) }
}

/** A panel over the page: liquid, out of the card [morph] says and back into it; otherwise up from below. */
@Composable
internal fun PagePanel(
    title: String, count: String?, open: Boolean, morph: PanelMorph, list: LazyListState, onBack: () -> Unit, onClose: () -> Unit, content: @Composable () -> Unit,
) {
    // Not in fullscreen, where the panel is hidden and Back leaves it.
    BackHandler(enabled = open && !LocalAppState.current.sheet.fullscreen, onBack)
    val body: @Composable (PanelMorph?) -> Unit = { m -> Panel(title, count, scrolled = { list.canScrollBackward }, onClose = onClose, morph = m, content = content) }
    if (LocalLiquidMotion.current && !LocalReduceAnimation.current) {
        LaunchedEffect(open) { morph.run(open) }
        if (morph.shown) {
            val tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.065f).compositeOver(MaterialTheme.colorScheme.background)
            Box(Modifier.fillMaxSize().liquidPanel(morph, PANEL_INSET, PANEL_CORNER, tint)) { body(morph) }
        }
    } else {
        val slide = spring(dampingRatio = 1f, stiffness = 420f, visibilityThreshold = IntOffset.VisibilityThreshold)
        AnimatedVisibility(open, enter = enterMotion(slideInVertically(slide) { it }), exit = exitMotion(slideOutVertically(slide) { it }), modifier = Modifier.fillMaxSize()) { body(null) }
    }
}

/** Consecutive Shorts gathered into a shelf and, unless [rows], consecutive videos into a run; the rest one by one. Keys are ids: a video YouTube lists twice must render once, not crash the list. */
private fun groupRelated(related: List<Item>, rows: Boolean): List<List<Item>> {
    val groups = ArrayList<List<Item>>()
    related.distinctBy { it.id }.forEach { item ->
        val last = groups.lastOrNull()?.first() as? Video
        val joins = item is Video && last != null && last.isShort == item.isShort && (item.isShort || !rows)
        if (joins) groups[groups.lastIndex] = groups.last() + item else groups += listOf(item)
    }
    return groups
}

private fun Item.reorderableInNext(): Boolean = when (this) {
    is Video -> !isShort && !isUpcoming && id.isNotBlank()
    is Playlist -> id.isNotBlank()
    else -> false
}

private fun androidx.compose.foundation.lazy.LazyListScope.relatedItems(
    groups: List<List<Item>>, palette: ArtworkPalette, reorder: Boolean, drag: RelatedReorder?,
) {
    groups.forEachIndexed { i, group ->
        val first = group.first()
        if (first is Video && first.isShort) {
            item(key = "shorts$i:${first.id}", contentType = "shorts") {
                Column(feedItem().padding(vertical = 8.dp)) {
                    SectionHeader("Shorts", icon = OrielIcons.Shorts, color = palette.onBackground)
                    ShortsStrip(group.filterIsInstance<Video>())
                }
            }
        } else {
            item(key = "rel:${first.id}", contentType = first::class.simpleName) {
                val video = first as? Video
                val playlist = first as? Playlist
                val id = first.id
                val canReorder = reorder && drag != null && first.reorderableInNext()
                val rowModifier = if (canReorder) with(drag) { Modifier.rowModifier(id) } else Modifier
                val handleModifier = if (canReorder) with(drag) { Modifier.handle(id) }.size(44.dp).padding(10.dp) else Modifier
                val dragHandle: (@Composable () -> Unit)? = if (canReorder) {
                    { Icon(OrielIcons.DragHandle, "Move", tint = palette.onBackgroundVariant, modifier = handleModifier) }
                } else null
                Box(feedItem().then(rowModifier)) {
                    when {
                        video != null -> VideoRow(
                            video,
                            titleColor = palette.onBackground,
                            metaColor = palette.onBackgroundVariant,
                            thumbWidth = 150.dp,
                            trailing = dragHandle,
                            longPressEnabled = !reorder,
                        )
                        playlist != null -> PlaylistRow(playlist, longPressEnabled = !reorder, trailing = dragHandle)
                        else -> ItemRow(first)
                    }
                }
            }
        }
    }
}

@Composable
private fun RelatedSkeleton(rows: Boolean) = if (rows) app.pluto.ui.components.VideoRowSkeleton(0) else VideoCardSkeleton(0, modifier = Modifier.feedGutter())
