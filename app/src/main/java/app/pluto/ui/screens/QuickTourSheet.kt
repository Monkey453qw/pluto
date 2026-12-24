/*
 * Flagship 7-chapter Liquid Glass Quick Tour for Pluto.
 * Path: app/src/main/java/app/pluto/ui/screens/QuickTourSheet.kt
 */
package app.pluto.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.pluto.R
import app.pluto.data.Accent
import app.pluto.data.FeedLayout
import app.pluto.data.MiniPlayer
import app.pluto.data.SettingsState
import app.pluto.data.ThemeMode
import app.pluto.data.Wash
import app.pluto.ui.AppState
import app.pluto.ui.components.ChipFlow
import app.pluto.ui.components.ChoiceChip
import app.pluto.ui.components.IosSwitch
import app.pluto.ui.components.LocalSheetClose
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.OrielSheet
import app.pluto.ui.components.SHEET_GUTTER
import app.pluto.ui.components.SheetCircle
import app.pluto.ui.components.quietInk
import app.pluto.ui.components.veil
import app.pluto.ui.glass.paneGlass
import app.pluto.ui.haptics.Haptic
import app.pluto.ui.haptics.rememberHaptics
import app.pluto.ui.theme.DarkIsland
import app.pluto.ui.theme.LocalIsDark
import app.pluto.ui.theme.LocalReduceAnimation
import app.pluto.ui.theme.Sp
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accent
import app.pluto.ui.theme.accentColor
import app.pluto.ui.theme.motion
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class TourChapter(
    val tag: String,
    val titleLead: String,
    val titleAccent: String,
    val titleTail: String,
    val body: String,
)

private val TOUR_CHAPTERS = listOf(
    TourChapter(
        tag = "Liquid Glass",
        titleLead = "Fluid by ",
        titleAccent = "nature.",
        titleTail = "",
        body = "Watch YouTube through optical liquid glass with zero ad breaks. Works signed out from the first tap—or add multiple accounts anytime for your feed and library.",
    ),
    TourChapter(
        tag = "Feed & Tint",
        titleLead = "Cards that ",
        titleAccent = "breathe",
        titleTail = " colour.",
        body = "Every card pulls a quiet tint from its artwork. Pick Large, Mixed, or Compact in Settings › Appearance; " +
            "on tablets the feed becomes an irregular masonry grid of videos, Shorts and posts.",
    ),
    TourChapter(
        tag = "Dock & Search",
        titleLead = "Drag straight into ",
        titleAccent = "Search.",
        titleTail = "",
        body = "Your floating glass dock folds cleanly as you scroll. " +
            "Drag the Search circle left to glide straight into upward-reading suggestions and YouTube filters.",
    ),
    TourChapter(
        tag = "Audio & Background",
        titleLead = "Keep listening, ",
        titleAccent = "screen off.",
        titleTail = "",
        body = "Switch any video to audio-only to save data, and keep playback running even after exiting Pluto or locking your phone—with Bluetooth and Android Auto controls.",
    ),
    TourChapter(
        tag = "Shorts Stack",
        titleLead = "Shorts with ",
        titleAccent = "zero",
        titleTail = " black bars.",
        body = "Drag up through a tactile stack where the next Short rises underneath, framed by mirrored soft spill, instant scrubbing, comments, and sounds.",
    ),
    TourChapter(
        tag = "Quality & Extras",
        titleLead = "Skip the ",
        titleAccent = "noise.",
        titleTail = "",
        body = "Collapse videos into the dock bar or a floating window. Set 144p–4K per network, " +
            "prefer original audio tracks, customise your player buttons, and toggle SponsorBlock or Return YouTube Dislike.",
    ),
    TourChapter(
        tag = "Make It Yours",
        titleLead = "Sculpt your ",
        titleAccent = "Pluto.",
        titleTail = "",
        body = "Pick True Black, Dark, or Light, choose your state accent, and tune ambient wash or glass optics right now—everything else lives as visual tiles in Settings.",
    ),
)

@Composable
fun QuickTourSheet(app: AppState) {
    val settings by app.graph.settings.state.collectAsState()
    val finish = {
        app.graph.settings.update { it.copy(quickTourSeen = true) }
        app.quickTour = false
    }
    // scrollable = true ensures large accessibility font sizes never clip the footer controls.
    OrielSheet(onDismiss = finish, scrollable = true, maxHeight = 680.dp) {
        QuickTourContent(
            settings = settings,
            onUpdateSettings = { transform -> app.graph.settings.update(transform) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickTourContent(
    settings: SettingsState,
    onUpdateSettings: ((SettingsState) -> SettingsState) -> Unit,
) {
    val pager = rememberPagerState(pageCount = { TOUR_CHAPTERS.size })
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val close = LocalSheetClose.current
    val reduce = LocalReduceAnimation.current
    val page = pager.currentPage
    val isLast = page == TOUR_CHAPTERS.lastIndex
    val chapter = TOUR_CHAPTERS[page]

    // Header: chapter badge + standard SheetCircle close.
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = SHEET_GUTTER, end = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.clip(CircleShape).background(veil())
                .border(0.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f), CircleShape)
                .padding(horizontal = 11.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(accent()))
            Text(
                text = "%02d / %02d · %s".format(page + 1, TOUR_CHAPTERS.size, chapter.tag.uppercase()),
                style = MaterialTheme.typography.labelSmall,
                color = quietInk(),
            )
        }
        Spacer(Modifier.weight(1f))
        SheetCircle(OrielIcons.Close, "Close quick tour", 13.dp) { close {} }
    }

    // Interactive playgrounds.
    HorizontalPager(
        state = pager,
        modifier = Modifier.fillMaxWidth().padding(horizontal = SHEET_GUTTER),
        pageSpacing = 12.dp,
    ) { index ->
        when (index) {
            0 -> TourStageShell { LiquidOrbStage() }
            1 -> FeedTintStage(
                selected = settings.feedLayout,
                onSelect = { layout -> onUpdateSettings { it.copy(feedLayout = layout) } },
            )
            2 -> TourStageShell { DockSearchPullStage() }
            3 -> TourStageShell { AudioBackgroundStage(backgroundPlay = settings.backgroundPlay, onToggleBackground = { on -> onUpdateSettings { it.copy(backgroundPlay = on) } }) }
            4 -> TourStageShell { ShortsStackStage() }
            5 -> TourStageShell { BackgroundExtrasStage(settings = settings, onUpdateSettings = onUpdateSettings) }
            else -> TourStageShell { LiveAppearanceStage(settings = settings, onUpdateSettings = onUpdateSettings) }
        }
    }

    Spacer(Modifier.height(14.dp))

    // Title + body, cross-sliding between chapters.
    AnimatedContent(
        targetState = page,
        transitionSpec = {
            if (reduce) fadeIn(tween(1)) togetherWith fadeOut(tween(1))
            else {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(240)) { it / 7 * dir } + fadeIn(tween(180)))
                    .togetherWith(slideOutHorizontally(tween(200)) { -it / 7 * dir } + fadeOut(tween(130)))
            }
        },
        modifier = Modifier.fillMaxWidth().padding(horizontal = SHEET_GUTTER),
        label = "tour_chapter_copy",
    ) { idx ->
        val ch = TOUR_CHAPTERS[idx]
        val acc = accent()
        val styledTitle = buildAnnotatedString {
            append(ch.titleLead)
            withStyle(SpanStyle(color = acc)) { append(ch.titleAccent) }
            append(ch.titleTail)
        }
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = styledTitle,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(6.dp))
            Text(text = ch.body, style = MaterialTheme.typography.bodyMedium, color = quietInk())
        }
    }

    // Spring-animated liquid progress dots.
    Row(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val activeColor = accent()
        val idleColor = veil()
        repeat(TOUR_CHAPTERS.size) { idx ->
            val current = idx == page
            val pillWidth by animateDpAsState(
                targetValue = if (current) 24.dp else 6.dp,
                animationSpec = motion(Sp.Bouncy.spec()),
                label = "tour_pill",
            )
            Box(
                Modifier.height(6.dp).width(pillWidth).clip(CircleShape).background(if (current) activeColor else idleColor)
                    .clickable(null, TilePress, role = Role.Tab) {
                        haptics.play(Haptic.Select)
                        scope.launch { if (reduce) pager.scrollToPage(idx) else pager.animateScrollToPage(idx) }
                    }
                    .semantics {
                        selected = current
                        contentDescription = "Chapter ${idx + 1} of ${TOUR_CHAPTERS.size}"
                    },
            )
        }
    }

    // Monochrome primary and quiet secondary controls.
    Row(
        Modifier.fillMaxWidth().padding(start = SHEET_GUTTER, end = SHEET_GUTTER, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.heightIn(min = 48.dp).clip(CircleShape).background(veil())
                .clickable(null, TilePress, role = Role.Button) {
                    haptics.play(Haptic.Tap)
                    if (page == 0) close {}
                    else scope.launch {
                        if (reduce) pager.scrollToPage(page - 1) else pager.animateScrollToPage(page - 1)
                    }
                }
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (page == 0) "Skip" else "Back", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        }
        Box(
            Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)
                .clickable(null, TilePress, role = Role.Button) {
                    haptics.play(if (isLast) Haptic.Select else Haptic.Tap)
                    if (isLast) close {}
                    else scope.launch {
                        if (reduce) pager.scrollToPage(page + 1) else pager.animateScrollToPage(page + 1)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(if (isLast) "Start watching" else "Continue", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

@Composable
private fun TourStageShell(tintOverride: Color? = null, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val glow = (tintOverride ?: accent()).copy(alpha = if (LocalIsDark.current) 0.24f else 0.15f)
    val pane = Modifier.paneGlass(shape, MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.74f))
    Box(
        Modifier.fillMaxWidth().height(246.dp).then(
            pane ?: Modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)
                .border(0.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f), shape),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                Brush.radialGradient(
                    colors = listOf(glow, Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.1f),
                    radius = size.width * 0.78f,
                ),
            )
        }
        Box(Modifier.fillMaxSize().padding(14.dp), contentAlignment = Alignment.Center) { content() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiquidOrbStage() {
    val reduce = LocalReduceAnimation.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val tapBurst = remember { Animatable(0f) }
    val inf = rememberInfiniteTransition(label = "orb")
    val orbit = if (reduce) 0f else inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(6800, easing = LinearEasing), RepeatMode.Restart),
        label = "orb_angle",
    ).value
    val breathPhase = if (reduce) 0f else inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(3400, easing = LinearEasing), RepeatMode.Restart),
        label = "orb_breath",
    ).value
    val floatY = if (reduce) 0f else sin(Math.toRadians(breathPhase.toDouble())).toFloat() * 4.5f
    val breathScale = if (reduce) 1f else 1f + sin(Math.toRadians(breathPhase.toDouble())).toFloat() * 0.03f + tapBurst.value * 0.07f
    val acc = accent()

    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(
            Modifier.size(124.dp).clickable(null, TilePress, role = Role.Button) {
                haptics.play(Haptic.Select)
                if (!reduce) scope.launch {
                    tapBurst.snapTo(1f)
                    tapBurst.animateTo(0f, Sp.Bouncy.unit)
                }
            },
            contentAlignment = Alignment.Center,
        ) {
            // Back halves of the dual 3D tilted gyroscopic rings.
            Canvas(Modifier.fillMaxSize()) {
                val rx1 = size.minDimension * 0.48f
                val ry1 = size.minDimension * 0.16f
                val rx2 = size.minDimension * 0.43f
                val ry2 = size.minDimension * 0.14f
                val cy = center.y + floatY * 0.6f
                rotate(-25f, Offset(center.x, cy)) {
                    drawArc(Color(0x369CEEFF), 180f, 180f, false, Offset(center.x - rx1, cy - ry1), Size(rx1 * 2, ry1 * 2), style = Stroke(width = 1.2.dp.toPx()))
                }
                rotate(32f, Offset(center.x, cy)) {
                    drawArc(Color(0x30DA80FF), 180f, 180f, false, Offset(center.x - rx2, cy - ry2), Size(rx2 * 2, ry2 * 2), style = Stroke(width = 1.dp.toPx()))
                }
            }

            // Levitating, breathing, rotating Pluto sphere icon.
            Image(
                painter = painterResource(R.drawable.ic_pluto_orb),
                contentDescription = "Pluto",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(76.dp).graphicsLayer {
                    translationY = floatY.dp.toPx()
                    scaleX = breathScale
                    scaleY = breathScale
                    rotationZ = orbit + tapBurst.value * 90f
                }.clip(CircleShape).border(
                    width = 1.dp,
                    brush = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.56f), Color(0x269CEEFF), Color(0x7AEB82FF))),
                    shape = CircleShape,
                ),
            )

            // Front halves of the gyroscopic rings and glowing satellites.
            Canvas(Modifier.fillMaxSize()) {
                val rx1 = size.minDimension * 0.48f
                val ry1 = size.minDimension * 0.16f
                val rx2 = size.minDimension * 0.43f
                val ry2 = size.minDimension * 0.14f
                val cy = center.y + floatY * 0.6f
                val rad1 = Math.toRadians(orbit.toDouble())
                val rad2 = Math.toRadians((-orbit * 0.8 + 140.0))

                if (tapBurst.value > 0.02f) {
                    drawCircle(
                        color = Color(0xFFA8ECFF).copy(alpha = tapBurst.value * 0.65f),
                        radius = size.minDimension * (0.34f + (1f - tapBurst.value) * 0.22f),
                        center = Offset(center.x, center.y + floatY),
                        style = Stroke(width = 1.6.dp.toPx()),
                    )
                }
                rotate(-25f, Offset(center.x, cy)) {
                    drawArc(Color(0x70B0F4FF), 0f, 180f, false, Offset(center.x - rx1, cy - ry1), Size(rx1 * 2, ry1 * 2), style = Stroke(width = 1.4.dp.toPx()))
                    val sx = center.x + (rx1 * cos(rad1)).toFloat()
                    val sy = cy + (ry1 * sin(rad1)).toFloat()
                    drawCircle(acc, radius = 3.8.dp.toPx(), center = Offset(sx, sy))
                    drawCircle(Color.White, radius = 1.6.dp.toPx(), center = Offset(sx, sy))
                }
                rotate(32f, Offset(center.x, cy)) {
                    drawArc(Color(0x5CE894FF), 0f, 180f, false, Offset(center.x - rx2, cy - ry2), Size(rx2 * 2, ry2 * 2), style = Stroke(width = 1.1.dp.toPx()))
                    val sx2 = center.x + (rx2 * cos(rad2)).toFloat()
                    val sy2 = cy + (ry2 * sin(rad2)).toFloat()
                    drawCircle(Color(0xFF7CEEFF), radius = 3.dp.toPx(), center = Offset(sx2, sy2))
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            listOf("No ad breaks", "Works signed out", "Liquid optics", "Multi-account").forEach { label ->
                Row(
                    Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.82f))
                        .border(0.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(Modifier.size(5.dp).clip(CircleShape).background(acc))
                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedTintStage(selected: FeedLayout, onSelect: (FeedLayout) -> Unit) {
    val tones = listOf(Color(0xFF2B6CB0), Color(0xFF40916C), Color(0xFFA4133C))
    val titles = listOf("Optical Glass", "Kyoto 4K", "Crimson Dusk")
    val columns = when (selected) { FeedLayout.LARGE -> 1; FeedLayout.MIXED -> 2; FeedLayout.COMPACT -> 3 }
    var pickedCard by remember { mutableIntStateOf(0) }
    val safePicked = pickedCard.coerceAtMost(columns - 1)
    val haptics = rememberHaptics()

    TourStageShell(tintOverride = tones[safePicked]) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ChipFlow {
                FeedLayout.entries.forEach { layout -> ChoiceChip(layout.label, layout == selected) { onSelect(layout) } }
            }
            Row(Modifier.fillMaxWidth(0.92f).height(116.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(columns) { i ->
                    val tone = tones[i % tones.size]
                    val isPicked = i == safePicked
                    Column(
                        Modifier.weight(if (selected == FeedLayout.MIXED && i == 0) 1.38f else 1f).fillMaxSize()
                            .clip(RoundedCornerShape(15.dp)).background(tone.copy(alpha = 0.25f))
                            .border(if (isPicked) 1.5.dp else 0.5.dp, if (isPicked) accent() else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), RoundedCornerShape(15.dp))
                            .clickable(null, TilePress, role = Role.Button) {
                                haptics.play(Haptic.Select)
                                pickedCard = i
                            },
                    ) {
                        Box(Modifier.weight(1f).fillMaxWidth().background(Brush.linearGradient(listOf(tone.copy(alpha = 0.88f), tone.copy(alpha = 0.45f)))))
                        Box(Modifier.fillMaxWidth().background(tone.copy(alpha = 0.88f)).padding(horizontal = 8.dp, vertical = 6.dp)) {
                            Text(titles[i], style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
                        }
                    }
                }
            }
            Text("Tap a card to sample its artwork tint", style = MaterialTheme.typography.labelSmall, color = quietInk())
        }
    }
}

@Suppress("CyclomaticComplexMethod")
@Composable
private fun DockSearchPullStage() {
    val pull = remember { Animatable(0f) }
    var selectedTab by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val density = LocalDensity.current
    val p = pull.value
    val dockTabs = remember {
        listOf("Home" to OrielIcons.Home, "Shorts" to OrielIcons.Shorts, "Following" to OrielIcons.Subscriptions, "You" to OrielIcons.You)
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.fillMaxWidth(0.94f).height(92.dp).clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(0.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f), RoundedCornerShape(18.dp))
                .padding(12.dp),
            contentAlignment = Alignment.BottomStart,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (p > 0.45f) "Search reads upward from your thumb" else "Tap tabs or drag the Search circle left",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (p > 0.45f) accent() else quietInk(),
                )
                Text("4K HDR cinematography · liquid glass craft", style = MaterialTheme.typography.labelSmall, color = quietInk())
            }
        }

        BoxWithConstraints(Modifier.fillMaxWidth(0.94f).height(48.dp)) {
            val totalW = maxWidth
            val minCircle = 48.dp
            val gap = 10.dp
            val maxExpand = (totalW - minCircle - gap).coerceAtLeast(minCircle)
            val searchW = minCircle + (maxExpand - minCircle) * p
            val dockW = (totalW - searchW - gap).coerceAtLeast(minCircle)
            val dragPx = with(density) { (maxExpand - minCircle).toPx().coerceAtLeast(1f) }
            val extraWeight = (1f - p * 2.1f).coerceIn(0f, 1f)
            val extraAlpha = (1f - p * 2.8f).coerceIn(0f, 1f)

            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.width(dockW).height(48.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                        .border(0.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f), CircleShape)
                        .padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    dockTabs.forEachIndexed { idx, (label, icon) ->
                        val active = idx == selectedTab
                        val slotWeight = if (active) 1f else extraWeight
                        if (slotWeight > 0.01f) {
                            Box(
                                Modifier.weight(slotWeight).fillMaxHeight().clip(CircleShape)
                                    .background(if (active) veil() else Color.Transparent)
                                    .graphicsLayer { alpha = if (active) 1f else extraAlpha }
                                    .clickable(null, TilePress, role = Role.Tab) {
                                        haptics.play(Haptic.Select)
                                        if (p > 0.4f) scope.launch { pull.animateTo(0f, Sp.Bouncy.unit) }
                                        else selectedTab = idx
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(icon, contentDescription = label, tint = if (active) MaterialTheme.colorScheme.onSurface else quietInk(), modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
                Box(
                    Modifier.width(searchW).height(48.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
                        .border(if (p > 0.35f) 1.dp else 0.5.dp, if (p > 0.35f) accent() else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f), CircleShape)
                        .draggable(
                            orientation = Orientation.Horizontal,
                            state = rememberDraggableState { delta -> scope.launch { pull.snapTo((pull.value - delta / dragPx).coerceIn(0f, 1f)) } },
                            onDragStopped = {
                                haptics.play(Haptic.Select)
                                scope.launch { pull.animateTo(if (pull.value > 0.38f) 1f else 0f, Sp.Bouncy.unit) }
                            },
                        )
                        .clickable(null, TilePress, role = Role.Button) {
                            haptics.play(Haptic.Select)
                            scope.launch { pull.animateTo(if (pull.value > 0.5f) 0f else 1f, Sp.Bouncy.unit) }
                        }
                        .padding(horizontal = 14.dp),
                    contentAlignment = if (p > 0.35f) Alignment.CenterStart else Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(OrielIcons.Search, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(17.dp))
                        if (p > 0.42f) Text("Search YouTube…", style = MaterialTheme.typography.labelMedium, color = quietInk(), maxLines = 1)
                    }
                }
            }
        }
    }
}

@Suppress("CyclomaticComplexMethod")
@Composable
private fun AudioBackgroundStage(backgroundPlay: Boolean, onToggleBackground: (Boolean) -> Unit) {
    var audioOnly by remember { mutableStateOf(true) }
    var appExited by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(true) }
    var progress by remember { mutableFloatStateOf(0.38f) }
    val haptics = rememberHaptics()
    val reduce = LocalReduceAnimation.current

    LaunchedEffect(playing, reduce) {
        if (reduce || !playing) return@LaunchedEffect
        while (true) {
            delay(250)
            progress = if (progress >= 0.99f) 0.04f else progress + 0.006f
        }
    }

    Column(Modifier.fillMaxWidth(0.96f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DarkIsland {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(
                            if (appExited) listOf(Color(0xFF06080E), Color(0xFF0D1322), Color(0xFF050508))
                            else listOf(Color(0xFF101829), Color(0xFF181524), Color(0xFF0C0C10)),
                        ),
                    )
                    .border(0.5.dp, Color.White.copy(alpha = if (appExited) 0.24f else 0.16f), RoundedCornerShape(20.dp))
                    .padding(13.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (appExited) "Lockscreen · Pluto exited" else "Pluto · In-app", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.68f))
                    Text(
                        if (audioOnly) "Audio only · Low data" else "Video + Audio",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (audioOnly) accent() else Color.White,
                    )
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    Box(
                        Modifier.size(46.dp).clip(if (audioOnly) CircleShape else RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(
                                    if (audioOnly) listOf(Color(0xFF58B4FF), Color(0xFF2366FF), Color(0xFF4A1D96))
                                    else listOf(Color(0xFF1E4D8C), Color(0xFF7B438A)),
                                ),
                            ),
                        contentAlignment = Alignment.Center,
                    ) { Icon(if (audioOnly) OrielIcons.AudioOnly else OrielIcons.Play, null, tint = Color.White, modifier = Modifier.size(20.dp)) }
                    Column(Modifier.weight(1f)) {
                        Text("Deep Focus: Rainy Kyoto", style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1)
                        Text(
                            if (appExited) "Playing on Bluetooth · Screen off" else "Keeps playing after you exit Pluto",
                            style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.62f), maxLines = 1,
                        )
                    }
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(Color.White)
                            .clickable(null, TilePress, role = Role.Button) { haptics.play(Haptic.Tap); playing = !playing },
                        contentAlignment = Alignment.Center,
                    ) { Icon(if (playing) OrielIcons.Pause else OrielIcons.Play, null, tint = Color.Black, modifier = Modifier.size(16.dp)) }
                }
                Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f))) {
                    Box(Modifier.fillMaxWidth(progress).height(4.dp).background(Color.White))
                }
            }
        }
        ChipFlow {
            ChoiceChip("Audio only", audioOnly) { audioOnly = !audioOnly }
            ChoiceChip(if (appExited) "Back to Pluto" else "Exit app", appExited) { appExited = !appExited }
            ChoiceChip("Background", backgroundPlay, multi = true) { onToggleBackground(!backgroundPlay) }
        }
    }
}

@Composable
private fun ShortsStackStage() {
    var idx by remember { mutableIntStateOf(0) }
    val dragY = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val palettes = listOf(
        listOf(Color(0xFF102542), Color(0xFF784BA0)),
        listOf(Color(0xFF1F3B2C), Color(0xFFC47D4E)),
        listOf(Color(0xFF3D1A22), Color(0xFFD97B48)),
    )
    val titles = listOf("Titanium Bezel in 60s", "120Hz Liquid Springs", "Macro Espresso Pour")
    val front = idx % titles.size
    val back = (idx + 1) % titles.size
    val prog = (-dragY.value / 150f).coerceIn(0f, 1f)

    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier.size(164.dp, 186.dp).draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { dy -> scope.launch { dragY.snapTo((dragY.value + dy).coerceAtMost(16f)) } },
                onDragStopped = {
                    scope.launch {
                        if (dragY.value < -52f) {
                            haptics.play(Haptic.Select)
                            dragY.animateTo(-220f, Sp.Snappy.px)
                            idx++
                            dragY.snapTo(0f)
                        } else dragY.animateTo(0f, Sp.Bouncy.px)
                    }
                },
            ).clickable(null, TilePress, role = Role.Button) { haptics.play(Haptic.Select); idx++ },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val s = 0.9f + 0.1f * prog
                    scaleX = s; scaleY = s
                    translationY = 14f * (1f - prog)
                    alpha = 0.56f + 0.44f * prog
                }.clip(RoundedCornerShape(20.dp)).background(Brush.verticalGradient(palettes[back])),
            )
            Column(
                Modifier.fillMaxSize().graphicsLayer { translationY = dragY.value; alpha = 1f - prog * 0.35f }
                    .clip(RoundedCornerShape(20.dp)).background(Brush.verticalGradient(palettes[front]))
                    .border(0.5.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(20.dp)).padding(12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Mirrored soft spill", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
                Column {
                    Text(titles[front], style = MaterialTheme.typography.titleSmall, color = Color.White)
                    Text("Drag up to flick next", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.72f))
                }
            }
        }
    }
}

@Composable
private fun BackgroundExtrasStage(
    settings: SettingsState,
    onUpdateSettings: ((SettingsState) -> SettingsState) -> Unit,
) {
    val haptics = rememberHaptics()
    Column(Modifier.fillMaxWidth(0.96f), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        ChipFlow {
            ChoiceChip("Dock bar", settings.miniPlayer == MiniPlayer.BAR) { onUpdateSettings { it.copy(miniPlayer = MiniPlayer.BAR) } }
            ChoiceChip("Floating window", settings.miniPlayer == MiniPlayer.WINDOW) { onUpdateSettings { it.copy(miniPlayer = MiniPlayer.WINDOW) } }
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface)
                .border(0.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f), RoundedCornerShape(16.dp)),
        ) {
            TourToggleRow("SponsorBlock", settings.sponsorBlock) { on ->
                haptics.play(if (on) Haptic.ToggleOn else Haptic.ToggleOff)
                onUpdateSettings { it.copy(sponsorBlock = on) }
            }
            TourToggleRow("Original audio (no auto-dubs)", settings.preferOriginalAudio) { on ->
                haptics.play(if (on) Haptic.ToggleOn else Haptic.ToggleOff)
                onUpdateSettings { it.copy(preferOriginalAudio = on) }
            }
            TourToggleRow("Background play", settings.backgroundPlay) { on ->
                haptics.play(if (on) Haptic.ToggleOn else Haptic.ToggleOff)
                onUpdateSettings { it.copy(backgroundPlay = on) }
            }
        }
    }
}

@Composable
private fun TourToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        IosSwitch(checked = checked, enabled = true, onChange = onChange)
    }
}

@Composable
private fun LiveAppearanceStage(
    settings: SettingsState,
    onUpdateSettings: ((SettingsState) -> SettingsState) -> Unit,
) {
    val dark = LocalIsDark.current
    val haptics = rememberHaptics()
    Column(Modifier.fillMaxWidth(0.96f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Accent.entries.forEach { acc ->
                val isSelected = settings.accent == acc
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(accentColor(acc, dark))
                        .then(
                            if (isSelected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            else Modifier.border(0.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f), CircleShape),
                        )
                        .clickable(null, TilePress, role = Role.RadioButton) {
                            haptics.play(Haptic.Select)
                            onUpdateSettings { it.copy(accent = acc) }
                        }
                        .semantics { selected = isSelected; contentDescription = acc.label },
                )
            }
        }
        ChipFlow {
            ThemeMode.entries.forEach { mode -> ChoiceChip(mode.label, settings.theme == mode) { onUpdateSettings { it.copy(theme = mode) } } }
        }
        ChipFlow {
            Wash.entries.forEach { w -> ChoiceChip(w.label, settings.wash == w) { onUpdateSettings { it.copy(wash = w) } } }
        }
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface)
                .border(0.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f), RoundedCornerShape(14.dp)),
        ) {
            TourToggleRow("Liquid glass optics", settings.liquidGlass) { on ->
                haptics.play(if (on) Haptic.ToggleOn else Haptic.ToggleOff)
                onUpdateSettings { it.copy(liquidGlass = on) }
            }
        }
    }
}
