package app.pluto.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import app.pluto.ui.i18n.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pluto.core.model.Video
import app.pluto.ui.i18n.AppLanguage
import app.pluto.data.Accent
import app.pluto.data.FeedLayout
import app.pluto.data.SettingsState
import app.pluto.data.ThemeMode
import app.pluto.ui.components.cardShape
import app.pluto.ui.components.FEED_GAP
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.SearchField
import app.pluto.ui.components.PictureFan
import app.pluto.ui.components.RemoteImage
import app.pluto.ui.components.quietInk
import app.pluto.ui.haptics.Haptic
import app.pluto.ui.haptics.rememberHaptics
import app.pluto.ui.theme.LocalIsDark
import app.pluto.ui.theme.TilePress
import app.pluto.ui.theme.accent
import app.pluto.ui.theme.accentColor
import app.pluto.ui.theme.pressHighlight
import app.pluto.util.Thumbnails

// Settings' first page. Each tile shows what it's set to as the thing itself: the feed in
// miniature, the qualities, the parts of a video skipped, the videos remembered.

private val TILE = 126.dp
private val WIDE_TILE = 148.dp

@Composable
private fun quiet(): Color = quietInk()

@Composable
private fun track(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)

@Composable
private fun HubTile(name: String, height: Dp, modifier: Modifier = Modifier, onClick: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    val haptics = rememberHaptics()
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.pressHighlight(source, TilePress).heightIn(min = height).clip(cardShape())
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (LocalIsDark.current) 0.1f else 0.05f))
            .clickable(source, indication = null, role = Role.Button) { haptics.play(Haptic.Tap); onClick() },
    ) {
        content()
        Text(name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 14.dp, top = 13.dp))
    }
}

@Composable
private fun BoxScope.Foot(content: @Composable () -> Unit) =
    Box(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 14.dp, top = 46.dp, bottom = 13.dp).fillMaxWidth()) { content() }

/** A value and what it's of: "720p" over "Mobile". */
@Composable
private fun Value(value: String, of: String) = Column {
    Text(value, style = MaterialTheme.typography.titleLarge.copy(fontSize = 23.sp, fontWeight = FontWeight.SemiBold), maxLines = 1)
    Text(of, style = MaterialTheme.typography.bodySmall, color = quiet(), maxLines = 1)
}

@Composable
private fun Quiet(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = quiet(), maxLines = 1, overflow = TextOverflow.Ellipsis)

/** Every page of settings, as tiles; [recent] are the last videos watched, to draw them with, and [bells] what notifies, signed in. */
@Composable
internal fun SettingsHub(
    s: SettingsState,
    recent: List<Video>,
    bells: String?,
    onWatchTogether: () -> Unit = {},
    open: (SettingsSection) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    Column(Modifier.padding(horizontal = FEED_GAP), verticalArrangement = Arrangement.spacedBy(FEED_GAP)) {
        SearchField(
            query,
            { query = it },
            { },
            Modifier,
            placeholder = "Search settings",
            shape = CircleShape,
            fill = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f),
        )
        if (query.isNotBlank()) {
            val hits = SettingsIndex.search(query)
            if (hits.isEmpty()) Quiet("No settings found for \"${query.trim()}\"")
            hits.forEach { hit ->
                HubSearchHit(hit) { open(hit.section) }
            }
        } else {
        HubTile("Appearance", WIDE_TILE, Modifier.fillMaxWidth(), { open(SettingsSection.APPEARANCE) }) {
            MiniFeed(s.feedLayout, recent, Modifier.align(Alignment.TopEnd).padding(top = 13.dp, end = 13.dp))
            Foot {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Quiet(if (s.theme == ThemeMode.SYSTEM) "Light and dark with the phone" else s.theme.label)
                    AccentDots(s.accent)
                }
            }
        }
        TilePair {
            HubTile("Quality", TILE, Modifier.weight(1f), { open(SettingsSection.QUALITY) }) {
                Foot { Ends({ Value(s.videoWifi.label.substringBefore(' '), "Wi-Fi") }, { Value(s.videoCellular.label.substringBefore(' '), "Mobile") }) }
            }
            HubTile("Playback", TILE, Modifier.weight(1f), { open(SettingsSection.PLAYBACK) }) {
                Foot { Ends({ Value(if (s.autoplay) "On" else "Off", "Autoplay") }, { Value("${s.doubleTapSeekSec}s", "Double tap") }) }
            }
        }
        HubTile("App icon", 48.dp, Modifier.fillMaxWidth(), { open(SettingsSection.APP_ICON) }) {
            Box(Modifier.align(Alignment.TopEnd).padding(horizontal = 14.dp).height(48.dp), contentAlignment = Alignment.Center) {
                Quiet(s.appIconLabel())
            }
        }
        HubTile("Player buttons", 48.dp, Modifier.fillMaxWidth(), { open(SettingsSection.PLAYER_BUTTONS) }) {
            Box(Modifier.align(Alignment.TopEnd).padding(horizontal = 14.dp).height(48.dp), contentAlignment = Alignment.Center) {
                Quiet("${s.playerButtonsPortrait.size + s.playerButtonsPortraitBottom.size} portrait · ${s.playerButtonsFullscreen.size + s.playerButtonsFullscreenBottom.size} fullscreen")
            }
        }
        TilePair {
            HubTile("Skipping", TILE, Modifier.weight(1f), { open(SettingsSection.COMMUNITY) }) {
                Foot {
                    Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
                        SkipTimeline(if (s.sponsorBlock) s.sponsorCategories.size else 0)
                        Quiet(if (s.sponsorBlock) "${s.sponsorCategories.size} kinds skipped" else "Nothing skipped")
                    }
                }
            }
            HubTile("Privacy", TILE, Modifier.weight(1f), { open(SettingsSection.PRIVACY) }) {
                PictureFan(recent.map { Thumbnails.of(it, 240) }, Modifier.padding(start = 14.dp, top = 40.dp), faded = s.pauseHistory)
                Foot { Quiet(if (s.pauseHistory) "History paused" else "Keeping history") }
            }
        }
        bells?.let {
            HubTile("Notifications", 48.dp, Modifier.fillMaxWidth(), { open(SettingsSection.NOTIFICATIONS) }) {
                Box(Modifier.align(Alignment.TopEnd).padding(horizontal = 14.dp).height(48.dp), contentAlignment = Alignment.Center) { Quiet(it) }
            }
        }
        HubTile("Language", 48.dp, Modifier.fillMaxWidth(), { open(SettingsSection.LANGUAGE) }) {
            Box(Modifier.align(Alignment.TopEnd).padding(horizontal = 14.dp).height(48.dp), contentAlignment = Alignment.Center) {
                Quiet(AppLanguage.entries.firstOrNull { it.code == s.appLanguage }?.nativeName ?: "English")
            }
        }
        HubTile("Downloads", 48.dp, Modifier.fillMaxWidth(), { open(SettingsSection.DOWNLOADS) }) {
            Box(Modifier.align(Alignment.TopEnd).padding(horizontal = 14.dp).height(48.dp), contentAlignment = Alignment.Center) {
                Quiet(s.downloadFolderName.ifBlank { "Downloads/Pluto" })
            }
        }
        HubTile("Watch together", 48.dp, Modifier.fillMaxWidth(), { onWatchTogether() }) {
            Box(Modifier.align(Alignment.TopEnd).padding(horizontal = 14.dp).height(48.dp), contentAlignment = Alignment.Center) {
                Quiet("Host or join")
            }
        }
        HubTile("AI assistant", 48.dp, Modifier.fillMaxWidth(), { open(SettingsSection.AI) }) {
            Box(Modifier.align(Alignment.TopEnd).padding(horizontal = 14.dp).height(48.dp), contentAlignment = Alignment.Center) {
                Quiet(if (s.aiEnabled) s.aiProvider else "Off")
            }
        }
        HubTile("This phone", 48.dp, Modifier.fillMaxWidth(), { open(SettingsSection.PHONE) }) {
            Row(Modifier.align(Alignment.TopEnd).padding(horizontal = 14.dp).height(48.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Quiet("${cacheLabel(s.streamCacheMb)} kept ready")
                Level(CACHE_STEPS.count { it <= s.streamCacheMb })
            }
        }
        }
    }
}

/** One search result in the tile list: the setting, then the section it lives in. */
@Composable
private fun HubSearchHit(hit: SettingHit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            .clickable(role = Role.Button) { onClick() }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(hit.title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(hit.section.title, style = MaterialTheme.typography.bodySmall, color = quiet(), maxLines = 1)
        }
        Icon(OrielIcons.Back, null, tint = quiet(), modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun TilePair(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FEED_GAP), content = content)

@Composable
private fun Ends(first: @Composable () -> Unit, second: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { first(); second() }

@Composable
private fun AccentDots(chosen: Accent) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
    val dark = LocalIsDark.current
    val ink = MaterialTheme.colorScheme.onSurface
    Accent.entries.forEach { a ->
        val on = a == chosen
        Box(Modifier.size(if (on) 22.dp else 14.dp).then(if (on) Modifier.border(2.dp, ink, CircleShape).padding(4.dp) else Modifier).clip(CircleShape).background(accentColor(a, dark)))
    }
}

/** The feed as it's laid out now, in a phone cropped by the tile's edge. */
@Composable
private fun MiniFeed(layout: FeedLayout, recent: List<Video>, modifier: Modifier) {
    val frame = MaterialTheme.colorScheme.outlineVariant
    Box(modifier.width(140.dp).height(WIDE_TILE - 13.dp).clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)).background(MaterialTheme.colorScheme.background)) {
        Column(
            Modifier.border(1.dp, frame, RoundedCornerShape(16.dp)).padding(6.dp).requiredHeight(WIDE_TILE + 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            when (layout) {
                FeedLayout.LARGE -> repeat(2) { MiniCard(recent.getOrNull(it), it, Modifier.fillMaxWidth()) }
                FeedLayout.MIXED -> { MiniCard(recent.getOrNull(0), 0, Modifier.fillMaxWidth()); MiniPair(recent, 1) }
                FeedLayout.COMPACT -> repeat(3) { MiniPair(recent, it * 2) }
            }
        }
    }
}

@Composable
private fun MiniPair(recent: List<Video>, from: Int) = Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    repeat(2) { MiniCard(recent.getOrNull(from + it), from + it, Modifier.weight(1f)) }
}

@Composable
private fun MiniCard(video: Video?, index: Int, modifier: Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    Column(modifier.clip(RoundedCornerShape(7.dp)).background(ink.copy(alpha = 0.09f))) {
        Still(video, index, Modifier.fillMaxWidth().aspectRatio(2.1f))
        Box(Modifier.padding(start = 5.dp, top = 4.dp, bottom = 5.dp).size(38.dp, 3.dp).background(ink.copy(alpha = 0.75f), CircleShape))
    }
}

/** A video's picture, or a shade of the accent where nothing has been watched yet. */
@Composable
private fun Still(video: Video?, index: Int, modifier: Modifier) {
    if (video == null) Box(modifier.background(accent().copy(alpha = 0.75f - 0.13f * (index % 4))))
    else RemoteImage(Thumbnails.of(video, 320), modifier, RoundedCornerShape(0.dp), border = false)
}

/** Where in a video the skipped parts tend to fall, as starts and widths along it. */
private val SKIPS = listOf(0.16f to 0.12f, 0.37f to 0.075f, 0.52f to 0.05f, 0.03f to 0.055f, 0.64f to 0.06f, 0.77f to 0.06f, 0.9f to 0.08f)

/** A video's length with [kinds] of its parts taken out. */
@Composable
private fun SkipTimeline(kinds: Int) {
    val rest = track()
    val on = accent()
    Box(
        Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(rest).drawBehind {
            SKIPS.forEachIndexed { i, (from, width) -> drawRect(if (i < kinds) on else rest, Offset(size.width * from, 0f), Size(size.width * width, size.height)) }
        },
    )
}

private val CACHE_STEPS = listOf(512, 1024, 2048, 4096)

/** How many of four steps are filled. */
@Composable
private fun Level(filled: Int) = Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
    val ink = MaterialTheme.colorScheme.onSurface
    val rest = track()
    repeat(4) { Box(Modifier.size(18.dp, 8.dp).background(if (it < filled) ink else rest, CircleShape)) }
}

/** Who's signed in, straight on the page; it opens the accounts to switch between. */
@Composable
internal fun HubAccount(name: String, detail: String?, action: String?, modifier: Modifier = Modifier, onClick: () -> Unit, picture: @Composable () -> Unit) {
    val haptics = rememberHaptics()
    val source = remember { MutableInteractionSource() }
    Row(
        modifier.padding(horizontal = FEED_GAP).fillMaxWidth().pressHighlight(source, TilePress).clip(cardShape())
            .clickable(source, indication = null, role = Role.Button) { haptics.play(Haptic.Tap); onClick() }.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        picture()
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = quiet(), maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        action?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = quiet(), modifier = Modifier.padding(start = 10.dp, end = 6.dp)) }
        Icon(OrielIcons.Chevron, null, tint = quiet(), modifier = Modifier.size(16.dp))
    }
}

/** What the app itself offers, as words under the tiles; [news] marks the first one. */
@Composable
internal fun HubFooter(links: List<Pair<String, () -> Unit>>, news: Boolean) {
    val haptics = rememberHaptics()
    val dot = accent()
    Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
        links.forEachIndexed { i, (label, onClick) ->
            Row(
                Modifier.heightIn(min = 44.dp).clip(CircleShape).clickable(role = Role.Button) { haptics.play(Haptic.Tap); onClick() }.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (i == 0 && news) Box(Modifier.padding(end = 6.dp).size(7.dp).background(dot, CircleShape))
                Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = quiet())
            }
        }
    }
}
