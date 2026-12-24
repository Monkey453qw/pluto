package app.pluto.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pluto.core.model.Chapter
import app.pluto.ui.AppState
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.PAGE_GUTTER
import app.pluto.ui.components.RemoteImage
import app.pluto.ui.haptics.Haptic
import app.pluto.ui.haptics.rememberHaptics
import app.pluto.ui.theme.ArtworkPalette
import app.pluto.ui.theme.LocalReduceAnimation
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accentOnMedia
import app.pluto.util.Format

private val Frame = RoundedCornerShape(14.dp)
private val Badge = RoundedCornerShape(8.dp)

/** The video's parts in order, each a picture to jump to. The one playing shows how far along it is, and the strip keeps up with it. */
@Composable
internal fun ChapterStrip(app: AppState, chapters: List<Chapter>, palette: ArtworkPalette, onAsk: () -> Unit = {}) {
    val parts = remember(chapters) { chapters.distinctBy { it.startMs } }
    val position = rememberPosition(app.connection, 500)
    val playing by remember(parts) { derivedStateOf { parts.indexOfLast { it.startMs <= position.longValue } } }
    val list = rememberLazyListState((playing - 1).coerceAtLeast(0))
    val haptics = rememberHaptics()
    val reduce = LocalReduceAnimation.current
    val accent = accentOnMedia()
    LaunchedEffect(playing) {
        if (playing < 0 || list.isScrollInProgress) return@LaunchedEffect
        val to = (playing - 1).coerceAtLeast(0)
        if (reduce) list.scrollToItem(to) else list.animateScrollToItem(to)
    }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = PAGE_GUTTER).padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Chapters", style = MaterialTheme.typography.titleLarge, color = palette.onBackground,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(palette.onBackground.copy(alpha = 0.08f))
                    .border(0.75.dp, palette.onBackground.copy(alpha = 0.12f), RoundedCornerShape(50))
                    .clickable(null, TilePress, role = Role.Button, onClickLabel = "Open Chapters & Ask") { haptics.play(Haptic.Tap); onAsk() }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(OrielIcons.Chapters, null, tint = palette.onBackground, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Chapters & Ask", style = MaterialTheme.typography.labelMedium, color = palette.onBackground)
            }
        }
        LazyRow(
            Modifier.fillMaxWidth(), list, PaddingValues(horizontal = PAGE_GUTTER, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), flingBehavior = rememberSnapFlingBehavior(list),
        ) {
        itemsIndexed(parts, key = { _, part -> part.startMs }) { i, part ->
            val on = i == playing
            Column(
                Modifier.width(136.dp).clickable(null, TilePress, role = Role.Button, onClickLabel = "Play from here") {
                    haptics.play(Haptic.Select)
                    app.connection.seekTo(part.startMs)
                }.semantics { selected = on },
            ) {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(Frame).background(palette.onBackground.copy(alpha = 0.09f))) {
                    part.thumbnail?.let { RemoteImage(it, Modifier.fillMaxSize(), Frame) }
                    Text(
                        Format.durationMs(part.startMs), style = MaterialTheme.typography.labelMedium, color = Color.White,
                        modifier = Modifier.align(Alignment.BottomStart).padding(7.dp).clip(Badge).drawBehind {
                            drawRect(Color.Black.copy(alpha = 0.62f))
                            if (!on) return@drawBehind
                            val end = parts.getOrNull(i + 1)?.startMs ?: app.connection.duration.value
                            val along = if (end > part.startMs) (position.longValue - part.startMs).toFloat() / (end - part.startMs) else 0f
                            val inset = 7.dp.toPx()
                            val thick = 2.dp.toPx()
                            val y = size.height - 4.dp.toPx() - thick
                            val whole = size.width - inset * 2
                            drawRect(Color.White.copy(alpha = 0.35f), Offset(inset, y), Size(whole, thick))
                            drawRect(accent, Offset(inset, y), Size(whole * along.coerceIn(0.05f, 1f), thick))
                        }.padding(start = 7.dp, end = 7.dp, top = 2.5.dp, bottom = if (on) 8.dp else 2.5.dp),
                    )
                    if (on) Box(Modifier.fillMaxSize().border(2.dp, palette.onBackground, Frame))
                }
                Text(
                    part.title, style = MaterialTheme.typography.labelMedium, color = palette.onBackground.copy(alpha = if (on) 1f else QUIET),
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
                )
            }
        }
    }
    }
}
