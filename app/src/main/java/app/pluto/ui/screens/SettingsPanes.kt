package app.pluto.ui.screens

import android.app.Activity
import android.content.ContextWrapper
import android.text.format.DateUtils
import app.pluto.ui.i18n.AppLanguage
import app.pluto.ui.i18n.AppLocale
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import app.pluto.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pluto.core.extras.SponsorBlock
import app.pluto.data.Accent
import app.pluto.data.CaptionColor
import app.pluto.data.CaptionLook
import app.pluto.data.CaptionSize
import app.pluto.data.AudioQuality
import app.pluto.data.HomeLayout
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.remember
import app.pluto.data.PLAYBACK_SPEEDS
import app.pluto.data.MaterialAccent
import app.pluto.data.MiniPlayer
import app.pluto.data.ThemeMode
import app.pluto.data.VisualStyle
import app.pluto.data.Transport
import app.pluto.data.VideoQuality
import app.pluto.data.Wash
import app.pluto.ui.AlertAction
import app.pluto.ui.AlertSpec
import app.pluto.ui.components.ChipFlow
import app.pluto.ui.components.ChoiceChip
import app.pluto.ui.components.OrielIcons
import app.pluto.ui.components.SHEET_GUTTER
import app.pluto.ui.components.SheetActions
import app.pluto.ui.components.SheetChoice
import app.pluto.ui.components.SheetNote
import app.pluto.ui.components.SheetRow
import app.pluto.ui.components.SheetSwitch
import app.pluto.ui.components.drawWash
import app.pluto.ui.components.quietInk
import app.pluto.ui.components.rowLine
import app.pluto.ui.haptics.Haptic
import app.pluto.ui.haptics.rememberHaptics
import app.pluto.ui.player.CaptionText
import app.pluto.ui.theme.LocalAccent
import app.pluto.ui.theme.LocalIsDark
import app.pluto.ui.theme.LocalReduceAnimation
import app.pluto.ui.theme.LocalWash
import app.pluto.ui.theme.Sp
import app.pluto.ui.theme.accent
import app.pluto.ui.theme.accentColor
import app.pluto.update.Updates
import app.pluto.util.Format
import coil3.SingletonImageLoader
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private fun speedText(v: Float): String = if (v == 1f) "1×" else v.toString().removeSuffix(".0") + "×"

/** The tap-and-hold speed, from 1.25x to 4x in quarter steps. */
@Composable
private fun HoldSpeedRow(p: SettingsPage) {
    val s = p.s
    Column(Modifier.fillMaxWidth().padding(horizontal = SHEET_GUTTER).padding(top = 4.dp, bottom = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Hold to speed up",
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.W500),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(speedText(s.holdSpeed), style = MaterialTheme.typography.bodyLarge, color = quietInk())
        }
        Slider(
            value = s.holdSpeed,
            onValueChange = { v -> p.set { it.copy(holdSpeed = ((v * 4f).roundToInt() / 4f).coerceIn(1.25f, 4f)) } },
            valueRange = 1.25f..4f,
            steps = 10,
            colors = SliderDefaults.colors(thumbColor = accent(), activeTrackColor = accent(), inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)),
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        )
        Row(Modifier.fillMaxWidth()) {
            Text("1.25×", style = MaterialTheme.typography.labelSmall, color = quietInk())
            Spacer(Modifier.weight(1f))
            Text("4×", style = MaterialTheme.typography.labelSmall, color = quietInk())
        }
    }
}

@Composable
internal fun QualitySettings(p: SettingsPage) {
    val s = p.s
    val signedIn by p.graph.account.signedIn.collectAsState()
    val profile by p.graph.account.active.collectAsState()
    SheetChoice("On Wi-Fi", VideoQuality.entries, s.videoWifi, { it.label }, line = false) { v -> p.set { it.copy(videoWifi = v) } }
    SheetChoice("On mobile data", VideoQuality.entries, s.videoCellular, { it.label }) { v -> p.set { it.copy(videoCellular = v) } }
    SheetSwitch("Data saver", s.dataSaver, { v -> p.set { it.copy(dataSaver = v) } }, detail = "Uses less, looks softer")
    SheetChoice("Sound", AudioQuality.entries, s.audioQuality, { it.label }, detail = s.audioQuality.detail) { v -> p.set { it.copy(audioQuality = v) } }
    if (signedIn) SheetSwitch("Premium sound", profile.premiumFormats, { v -> p.graph.account.setPremium(profile.id, v) }, detail = "256 kbps, on Premium accounts")
}

@Composable
private fun SideSwipesRow(p: SettingsPage) {
    val selected = p.s.sideSwipes

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = SHEET_GUTTER)
            .padding(top = 8.dp, bottom = 12.dp),
    ) {
        Text(
            "Side swipes",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = androidx.compose.ui.text.font.FontWeight.W500,
            ),
            color = MaterialTheme.colorScheme.onSurface,
        )

        Text(
            "Fullscreen left: brightness · right: volume",
            style = MaterialTheme.typography.bodySmall,
            color = quietInk(),
            modifier = Modifier.padding(top = 2.dp),
        )

        ChipFlow(Modifier.padding(top = 8.dp)) {
            ChoiceChip("On", selected) {
                if (!selected) p.set { it.copy(sideSwipes = true) }
            }

            ChoiceChip("Off", !selected) {
                if (selected) p.set { it.copy(sideSwipes = false) }
            }
        }
    }
}

@Composable
internal fun PlaybackSettings(p: SettingsPage) {
    val s = p.s
    SheetSwitch("Autoplay next", s.autoplay, { v -> p.set { it.copy(autoplay = v) } }, line = false)
    SheetSwitch("Resume where I left off", s.resumePlayback, { v -> p.set { it.copy(resumePlayback = v) } })
    val lastSpeedNote = s.lastSpeed?.let { "Last used speed ${speedText(it)} is kept until you pick a new normal speed" }
    SheetChoice("Normal speed is", PLAYBACK_SPEEDS, s.defaultSpeed, { speedText(it) }, detail = lastSpeedNote) { v ->
        p.set { it.copy(defaultSpeed = v, lastSpeed = null) }
    }
    HoldSpeedRow(p)
    SideSwipesRow(p)
    SheetChoice("Double tap skips", listOf(5, 10, 15, 20, 30), s.doubleTapSeekSec, { "$it s" }) { v -> p.set { it.copy(doubleTapSeekSec = v) } }
    SheetSwitch("Show skip button", s.showSkipButton, { v -> p.set { it.copy(showSkipButton = v) } }, detail = "The 10-second arrows beside play. Double tap still seeks when hidden")
    // Changing it outranks a track picked in the player earlier this session.
    SheetSwitch("Original sound over dubs", s.preferOriginalAudio, { v -> p.graph.sessionAudio = null; p.set { it.copy(preferOriginalAudio = v) } })
    SheetSwitch("Captions", s.captions, { v -> p.set { it.copy(captions = v) } })
    CaptionAppearanceSettings(p)
    SheetSwitch("Keep playing in background", s.backgroundPlay, { v -> p.set { it.copy(backgroundPlay = v) } })
    SheetSwitch("Shorts keep playing in background", s.shortsBackgroundPlay, { v -> p.set { it.copy(shortsBackgroundPlay = v) } }, detail = "Uses the background play setting")
    SheetSwitch("Copy link with timestamp", s.shareWithTimestamp, { v -> p.set { it.copy(shareWithTimestamp = v) } }, detail = "Shows a copy button in the player and item menus")
    SheetSwitch("Float when I leave Pluto", s.autoPip, { v -> p.set { it.copy(autoPip = v) } })
    SheetSwitch(
        "Float inside Pluto", s.miniPlayer == MiniPlayer.WINDOW, { v -> p.set { it.copy(miniPlayer = if (v) MiniPlayer.WINDOW else MiniPlayer.BAR) } },
        detail = "A small window instead of a bar on the dock",
    )
    SheetSwitch("Ready the next video", s.prefetchNext, { v -> p.set { it.copy(prefetchNext = v) } }, detail = "It starts at once, for a little more data")
}

@Composable
private fun CaptionAppearanceSettings(p: SettingsPage) {
    val s = p.s

    Column(
        Modifier
            .fillMaxWidth()
            .padding(
                horizontal = SHEET_GUTTER,
                vertical = 12.dp,
            ),
    ) {
        Text(
            "Caption appearance",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )

        Text(
            "Changes apply to the player and fullscreen captions.",
            style = MaterialTheme.typography.labelMedium,
            color = quietInk(),
            modifier = Modifier.padding(top = 3.dp, bottom = 12.dp),
        )

        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF171719))
                .height(112.dp)
                .padding(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            CaptionText(
                text = "This is how your captions will look.",
                size = s.captionSize,
                look = s.captionLook,
                color = s.captionColor,
                large = false,
            )
        }

        Text(
            "Size",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
        )

        ChipFlow {
            CaptionSize.entries.forEach { option ->
                ChoiceChip(
                    option.label,
                    selected = s.captionSize == option,
                ) {
                    p.set { it.copy(captionSize = option) }
                }
            }
        }

        Text(
            "Look",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
        )

        ChipFlow {
            CaptionLook.entries.forEach { option ->
                ChoiceChip(
                    option.label,
                    selected = s.captionLook == option,
                ) {
                    p.set { it.copy(captionLook = option) }
                }
            }
        }

        Text(
            "Color",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
        )

        ChipFlow {
            CaptionColor.entries.forEach { option ->
                ChoiceChip(
                    option.label,
                    selected = s.captionColor == option,
                ) {
                    p.set { it.copy(captionColor = option) }
                }
            }
        }
    }
}

@Composable
internal fun CommunitySettings(p: SettingsPage) {
    val s = p.s
    SheetSwitch("Skip parts of videos", s.sponsorBlock, { v -> p.set { it.copy(sponsorBlock = v) } }, detail = "Marked by the SponsorBlock community", line = false)
    val reduce = LocalReduceAnimation.current
    AnimatedVisibility(
        s.sponsorBlock,
        enter = if (reduce) fadeIn() else expandVertically(Sp.Page.spec()) + fadeIn(),
        exit = if (reduce) fadeOut() else shrinkVertically(Sp.Page.spec()) + fadeOut(),
    ) {
        ChipFlow(Modifier.padding(horizontal = SHEET_GUTTER).padding(top = 2.dp, bottom = 14.dp)) {
            SponsorBlock.DEFAULT_CATEGORIES.plus(listOf("preview", "filler")).forEach { c ->
                val on = c in s.sponsorCategories
                ChoiceChip(SponsorBlock.label(c), on, multi = true) { p.set { st -> st.copy(sponsorCategories = if (on) st.sponsorCategories - c else st.sponsorCategories + c) } }
            }
        }
    }
    SheetSwitch("Show dislike counts", s.returnDislike, { v -> p.set { it.copy(returnDislike = v) } }, detail = "Estimated by Return YouTube Dislike")
    SheetNote("SponsorBlock is asked by the first 4 characters of a hash of the video's id. Return YouTube Dislike receives the id.")
}


@Composable
internal fun LanguageSettings(p: SettingsPage) {
    val context = LocalContext.current
    val current = AppLanguage.entries.firstOrNull { it.code == p.s.appLanguage } ?: AppLanguage.ENGLISH
    SheetChoice("Language", AppLanguage.entries, current, { it.nativeName }, detail = "Changes Pluto's menus and labels. Video titles stay in their original language.") { chosen ->
        AppLocale.remember(context, chosen)
        p.set { it.copy(appLanguage = chosen.code) }
        generateSequence(context as android.content.Context?) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>().firstOrNull()?.recreate()
    }
}

@Composable
internal fun AppearanceSettings(p: SettingsPage) {
    val s = p.s
    SheetChoice("Style", VisualStyle.entries, s.visualStyle, { it.label }) { v -> p.set { it.copy(visualStyle = v) } }
    Row(Modifier.fillMaxWidth().padding(horizontal = SHEET_GUTTER).padding(top = 4.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(ThemeMode.DARK, ThemeMode.LIGHT, ThemeMode.SYSTEM).forEach { mode -> ThemeCard(mode, selected = s.theme == mode, modifier = Modifier.weight(1f)) { p.set { it.copy(theme = mode) } } }
    }
    if (s.visualStyle == VisualStyle.MATERIAL_YOU) {
        MaterialAccentRow(p)
    } else {
        Row(Modifier.fillMaxWidth().padding(horizontal = SHEET_GUTTER - 6.dp).padding(bottom = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Accent.entries.forEach { a -> AccentSwatch(a, selected = s.accent == a) { p.set { it.copy(accent = a) } } }
        }
    }
    SheetSwitch("True black", s.trueBlack, { v -> p.set { it.copy(trueBlack = v) } })
    SheetChoice("Light behind pages", Wash.entries, s.wash, { it.label }) { v -> p.set { it.copy(wash = v) } }
    SheetSwitch("Solid surfaces", s.reduceBlur, { v -> p.set { it.copy(reduceBlur = v) } }, detail = "Turns the glass off")
    SheetSwitch(
        "Liquid glass", s.liquidGlass && !s.reduceBlur, { v -> p.set { it.copy(liquidGlass = v) } },
        detail = if (s.reduceBlur) "Off with solid surfaces" else "Bends what's behind it; off, it only blurs", enabled = !s.reduceBlur,
    )
    SheetSwitch("Reduce motion", s.reduceAnimation, { v -> p.set { it.copy(reduceAnimation = v) } })
    SheetSwitch(
        "Liquid motion", s.liquidMotion && !s.reduceAnimation, { v -> p.set { it.copy(liquidMotion = v) } },
        detail = if (s.reduceAnimation) "Off with reduced motion" else "Controls stretch and settle like drops", enabled = !s.reduceAnimation,
    )
    SheetSwitch("Highest refresh rate", s.highRefreshRate, { v -> p.set { it.copy(highRefreshRate = v) } })
    SheetChoice(
        "Home layout", HomeLayout.entries, s.homeLayout, { it.label },
        detail = "Pluto keeps its mixed feed. YouTube shows one large card per row in the same Pluto style.",
    ) { v -> p.set { it.copy(homeLayout = v) } }
    SheetSwitch("Playlists in Home", s.homePlaylists, { v -> p.set { it.copy(homePlaylists = v) } }, detail = "Off hides them from Home suggestions. Search still shows them")
    SheetSwitch("Shorts on Home", s.homeShorts, { v -> p.set { it.copy(homeShorts = v) } }, detail = "Off hides the Shorts shelf on Home. Search and subscriptions still show them")
}

/** A theme as a small picture of the app in it: a page, a card and a bar; System is Modifier.weight(1f) of each. */
@Composable
private fun ThemeCard(mode: ThemeMode, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    val ring = accent()
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).selectable(selected, role = Role.RadioButton) { haptics.play(Haptic.Select); onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.56f)
                .border(if (selected) 2.5.dp else 1.dp, if (selected) ring else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                .padding(if (selected) 5.dp else 1.dp).clip(RoundedCornerShape(if (selected) 11.dp else 15.dp)),
        ) {
            when (mode) {
                ThemeMode.DARK -> MiniApp(dark = true)
                ThemeMode.LIGHT -> MiniApp(dark = false)
                ThemeMode.SYSTEM -> Row(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f)) { MiniApp(dark = false) }
                    Box(Modifier.weight(1f)) { MiniApp(dark = true) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(mode.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (selected) 1f else 0.58f))
        Spacer(Modifier.height(2.dp))
    }
}

/** The app in miniature, in the accent and backdrop chosen now: its wash, two tiles, a pane and the tab bar. */
@Composable
private fun MiniApp(dark: Boolean) {
    val page = if (dark) Color.Black else Color(0xFFEDEDF2)
    val glass = if (dark) Color.White.copy(alpha = 0.13f) else Color.White.copy(alpha = 0.85f)
    val ink = if (dark) Color.White else Color.Black
    val accent = accentColor(LocalAccent.current, dark)
    val wash = LocalWash.current
    Column(Modifier.fillMaxSize().background(page).drawBehind { drawWash(accent, dark, wash) }.padding(7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.padding(top = 2.dp, bottom = 1.dp).fillMaxWidth(0.5f).height(5.dp).clip(CircleShape).background(ink.copy(alpha = 0.85f)))
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(2) { i ->
                Box(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(6.dp)).background(glass).padding(4.dp), contentAlignment = Alignment.TopEnd) {
                    Box(Modifier.size(11.dp, 6.dp).clip(CircleShape).background(if (i == 0) accent else ink.copy(alpha = 0.18f)))
                }
            }
        }
        Box(Modifier.fillMaxWidth().weight(1.3f).clip(RoundedCornerShape(6.dp)).background(glass))
        Box(Modifier.padding(top = 1.dp).fillMaxWidth().height(10.dp).clip(CircleShape).background(glass))
    }
}

@Composable
private fun MaterialAccentRow(p: SettingsPage) {
    val s = p.s
    Row(Modifier.fillMaxWidth().padding(horizontal = SHEET_GUTTER - 6.dp).padding(bottom = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        MaterialAccent.entries.forEach { a ->
            val colour = when (a) {
                MaterialAccent.CUSTOM -> Color(s.materialCustomArgb)
                MaterialAccent.ADAPTIVE -> MaterialTheme.colorScheme.primary
                else -> accentColor(Accent.valueOf(a.name), LocalIsDark.current)
            }
            AccentSwatch(a.label, colour, selected = s.materialAccent == a) { p.set { it.copy(materialAccent = a) } }
        }
    }
    if (s.materialAccent == MaterialAccent.CUSTOM) {
        app.pluto.ui.theme.ColorWheelPicker(
            color = Color(s.materialCustomArgb),
            onColorChange = { c -> p.set { it.copy(materialAccent = MaterialAccent.CUSTOM, materialCustomArgb = c.toArgbInt()) } },
            modifier = Modifier.padding(horizontal = SHEET_GUTTER).padding(bottom = 8.dp),
        )
    }
    if (s.materialAccent == MaterialAccent.ADAPTIVE) {
        SheetNote("Uses your wallpaper colours on Android 12 and later. Older versions use the Coral colour.")
    }
}

private fun Color.toArgbInt(): Int = android.graphics.Color.rgb((red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt())

@Composable
private fun AccentSwatch(option: Accent, selected: Boolean, onClick: () -> Unit) = AccentSwatch(option.label, accentColor(option, LocalIsDark.current), selected, onClick)

@Composable
private fun AccentSwatch(label: String, colour: Color, selected: Boolean, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    Box(
        Modifier.size(44.dp).clip(CircleShape)
            .selectable(selected, role = Role.RadioButton) { haptics.play(Haptic.Select); onClick() }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(40.dp).border(2.5.dp, colour, CircleShape))
        Box(Modifier.size(if (selected) 28.dp else 32.dp).clip(CircleShape).background(colour).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape))
    }
}

@Composable
internal fun PrivacySettings(p: SettingsPage) {
    val s = p.s
    val app = p.app
    val graph = p.graph
    val signedIn by graph.account.signedIn.collectAsState()
    val syncing by graph.account.syncing.collectAsState()
    SheetSwitch("Pause watch history", s.pauseHistory, { v -> p.set { it.copy(pauseHistory = v) } }, line = false)
    SheetSwitch("Pause search history", s.pauseSearchHistory, { v -> p.set { it.copy(pauseSearchHistory = v) } })
    if (graph.telemetry.available) SheetSwitch(
        "Share anonymous usage", s.telemetry == true, { v -> p.set { it.copy(telemetry = v) } },
        detail = "Counts like app opens and crashes. Never what you watch or search",
    )
    if (signedIn) SheetRow("Sync library now", { syncLibrary(app) }, value = if (syncing) "Syncing…" else null, enabled = !syncing)
    val clear = listOf<Pair<String, () -> Unit>>(
        "Clear history" to {
            app.alert = AlertSpec("Clear watch history?", "This clears history and resume positions on this device.", listOf(
                AlertAction("Cancel"),
                AlertAction("Clear", destructive = true) { graph.library.clearHistory(); app.notice("History cleared") },
            ))
        },
        "Clear searches" to {
            app.alert = AlertSpec("Clear search history?", "This clears the searches Pluto remembers on this device.", listOf(
                AlertAction("Cancel"),
                AlertAction("Clear", destructive = true) { graph.library.clearSearches(); app.notice("Search history cleared") },
            ))
        },
    )
    var sure by remember { mutableStateOf(false) }
    LaunchedEffect(sure) { if (sure) { delay(3000); sure = false } }
    val out = if (sure) "Tap again to sign out" else "Sign out"
    Row(Modifier.fillMaxWidth().rowLine()) {
        val leave = { if (sure) app.scope.launch { graph.account.signOut(keepLibrary = true) } else sure = true }
        SheetActions(if (signedIn) clear + (out to { leave() }) else clear)
    }
}

/** What's kept on the phone, and where and in what language it says it is. [country] opens the list of countries. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun PhoneSettings(p: SettingsPage, news: () -> Unit, country: () -> Unit) {
    val s = p.s
    val graph = p.graph
    val context = LocalContext.current
    var held by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) { held = withContext(Dispatchers.IO) { runCatching { graph.caches.stream.cacheSpace }.getOrNull() } }
    val langs = listOf<String?>(null, "en", "es", "pt", "fr", "de", "it", "nl", "pl", "tr", "ru", "uk", "ar", "hi", "bn", "id", "vi", "th", "ja", "ko", "zh-Hans", "zh-Hant")
    SheetChoice(
        "Video cache", listOf(256, 512, 1024, 2048, 4096), s.streamCacheMb, ::cacheLabel, detail = held?.let { "${Format.bytes(it)} in use. A new size starts with the next launch" },
        line = false,
    ) { v -> p.set { it.copy(streamCacheMb = v) } }
    SheetSwitch("Keep queue between visits", s.persistQueue, { v -> p.set { it.copy(persistQueue = v) } })
    SheetRow("Popular in", country, value = s.country?.let(::countryName) ?: "Automatic", trailing = { Icon(OrielIcons.Chevron, null, tint = quietInk(), modifier = Modifier.size(13.dp)) })
    SheetChoice("Language", langs, s.language, { it?.let { l -> Locale.forLanguageTag(l).displayName } ?: "Automatic" }) { v -> p.set { it.copy(language = v) }; graph.applyLocale() }
    SheetChoice("Video delivery", Transport.entries, s.transport, { it.label }, detail = s.transport.detail) { v -> p.set { it.copy(transport = v) } }
    SheetRow("What's new", news)
    SheetRow("Quick tour", { p.app.quickTour = true })
    UpdateRows()
    Row(Modifier.fillMaxWidth().rowLine()) {
        SheetActions(listOf("Clear caches" to {
            p.app.alert = AlertSpec("Clear caches?", "Played videos, pages and images are fetched again as they're needed. Your library and history stay.", listOf(
                AlertAction("Cancel"),
                AlertAction("Clear", destructive = true) {
                    p.app.scope.launch {
                        withContext(Dispatchers.IO) {
                            graph.caches.clearStreamCache()
                            graph.pages.clear()
                            SingletonImageLoader.get(context).let { it.memoryCache?.clear(); it.diskCache?.clear() }
                        }
                        graph.yt.clearCache()
                        held = 0
                        p.app.notice("Caches cleared")
                    }
                },
            ))
        }))
    }
}

internal fun cacheLabel(mb: Int): String = if (mb >= 1024) "${mb / 1024} GB" else "$mb MB"

/** Updates, where this build has them: a check goes to Pluto's GitHub page with the app's version alone. */
@Composable
private fun UpdateRows() {
    val context = LocalContext.current
    val updates = remember(context) { Updates.get(context) }
    val update by updates.state.collectAsState()
    if (!update.supported) return
    update.available?.let { r -> SheetRow("Update to ${r.version}", updates::open) }
    SheetRow(
        "Check for updates", updates::checkNow,
        detail = if (update.lastChecked > 0) "Checked ${DateUtils.getRelativeTimeSpanString(update.lastChecked, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)}" else null,
        value = if (update.checking) "Checking…" else null, enabled = !update.checking,
    )
    SheetSwitch("Check once a day", update.autoCheck, updates::setAutoCheck)
    SheetSwitch("Beta updates", update.betaUpdates, updates::setBetaUpdates)
}
