package app.pluto.ui.tv

import app.pluto.data.Accent
import app.pluto.data.AudioQuality
import app.pluto.data.CaptionSize
import app.pluto.data.MaterialAccent
import app.pluto.data.PLAYBACK_SPEEDS
import app.pluto.data.SettingsState
import app.pluto.data.ThemeMode
import app.pluto.data.VideoQuality
import app.pluto.data.VisualStyle
import app.pluto.data.Wash
import app.pluto.ui.player.speedLabel

enum class TvSettingsBackAction {
    CLOSE_PANEL,
    EXIT,
}

sealed interface TvSettingsItem {
    val key: String
    val section: String
    val label: String
    val value: String

    data class Info(
        override val key: String,
        override val section: String,
        override val label: String,
        override val value: String,
    ) : TvSettingsItem

    data class Toggle(
        override val key: String,
        override val section: String,
        override val label: String,
        val checked: Boolean,
        override val value: String = if (checked) "On" else "Off",
        val enabled: Boolean = true,
    ) : TvSettingsItem

    data class Choice(
        override val key: String,
        override val section: String,
        override val label: String,
        override val value: String,
        val options: List<TvSettingOption>,
    ) : TvSettingsItem

    data class TextEntry(
        override val key: String,
        override val section: String,
        override val label: String,
        override val value: String,
        val rawValue: String,
    ) : TvSettingsItem
}

data class TvSettingOption(
    val id: String,
    val label: String,
    val selected: Boolean,
)

object TvSettingsLogic {
    fun resolveBack(hasOpenPanel: Boolean): TvSettingsBackAction =
        if (hasOpenPanel) TvSettingsBackAction.CLOSE_PANEL else TvSettingsBackAction.EXIT

    fun formatCaptionLanguage(language: String?): String =
        language?.trim()?.takeIf { it.isNotEmpty() } ?: "Auto"

    fun buildItems(
        settings: SettingsState,
        accountSummary: String,
        versionName: String,
    ): List<TvSettingsItem> = buildList {
        add(TvSettingsItem.Info("account", "Account", "Account", accountSummary))
        add(
            TvSettingsItem.Choice(
                key = "default-speed",
                section = "Playback",
                label = "Default speed",
                value = speedLabel(settings.defaultSpeed),
                options = PLAYBACK_SPEEDS.map { s -> TvSettingOption(s.toString(), speedLabel(s), s == settings.defaultSpeed) },
            ),
        )
        add(TvSettingsItem.Toggle("autoplay", "Playback", "Autoplay", settings.autoplay))
        add(TvSettingsItem.Toggle("resume", "Playback", "Resume playback", settings.resumePlayback))
        add(
            TvSettingsItem.Choice(
                key = "video-quality",
                section = "Playback",
                label = "Video quality",
                value = settings.videoWifi.label,
                options = VideoQuality.entries.map { q -> TvSettingOption(q.name, q.label, q == settings.videoWifi) },
            ),
        )
        add(
            TvSettingsItem.Choice(
                key = "audio-quality",
                section = "Playback",
                label = "Audio quality",
                value = settings.audioQuality.label,
                options = AudioQuality.entries.map { q -> TvSettingOption(q.name, q.label, q == settings.audioQuality) },
            ),
        )
        add(TvSettingsItem.Toggle("original-audio", "Playback", "Original audio", settings.preferOriginalAudio))
        add(TvSettingsItem.Toggle("captions", "Captions", "Captions", settings.captions))
        add(
            TvSettingsItem.TextEntry(
                key = "caption-language",
                section = "Captions",
                label = "Caption language",
                value = formatCaptionLanguage(settings.captionLanguage),
                rawValue = settings.captionLanguage.orEmpty(),
            ),
        )
        add(
            TvSettingsItem.Choice(
                key = "caption-size",
                section = "Captions",
                label = "Caption size",
                value = settings.captionSize.label,
                options = CaptionSize.entries.map { c -> TvSettingOption(c.name, c.label, c == settings.captionSize) },
            ),
        )
        add(TvSettingsItem.Toggle("sponsorblock", "SponsorBlock", "SponsorBlock", settings.sponsorBlock))
        add(TvSettingsItem.Toggle("return-dislike", "SponsorBlock", "Return YouTube Dislike", settings.returnDislike))
        add(TvSettingsItem.Toggle("pause-history", "History", "Pause watch history", settings.pauseHistory))
        add(TvSettingsItem.Toggle("pause-search", "History", "Pause search history", settings.pauseSearchHistory))
        addAll(appearanceItems(settings))
        add(TvSettingsItem.Info("version", "About", "Version", versionName))
    }

    private fun appearanceItems(settings: SettingsState): List<TvSettingsItem> = buildList {
        add(
            TvSettingsItem.Choice(
                key = "visual-style",
                section = "Appearance",
                label = "Visual style",
                value = settings.visualStyle.label,
                options = VisualStyle.entries.map { v -> TvSettingOption(v.name, v.label, v == settings.visualStyle) },
            ),
        )
        add(
            TvSettingsItem.Choice(
                key = "theme-mode",
                section = "Appearance",
                label = "Background",
                value = settings.theme.label,
                options = ThemeMode.entries.map { m -> TvSettingOption(m.name, m.label, m == settings.theme) },
            ),
        )
        if (settings.visualStyle == VisualStyle.MATERIAL_YOU) {
            add(
                TvSettingsItem.Choice(
                    key = "material-accent",
                    section = "Appearance",
                    label = "Color",
                    value = settings.materialAccent.label,
                    options = MaterialAccent.entries.map { a -> TvSettingOption(a.name, a.label, a == settings.materialAccent) },
                ),
            )
        } else {
            add(
                TvSettingsItem.Choice(
                    key = "accent",
                    section = "Appearance",
                    label = "Color",
                    value = settings.accent.label,
                    options = Accent.entries.map { a -> TvSettingOption(a.name, a.label, a == settings.accent) },
                ),
            )
        }
        add(TvSettingsItem.Toggle("true-black", "Appearance", "True black", settings.trueBlack))
        add(
            TvSettingsItem.Choice(
                key = "wash",
                section = "Appearance",
                label = "Light behind pages",
                value = settings.wash.label,
                options = Wash.entries.map { w -> TvSettingOption(w.name, w.label, w == settings.wash) },
            ),
        )
        add(TvSettingsItem.Toggle("reduce-blur", "Appearance", "Solid surfaces", settings.reduceBlur))
        add(
            TvSettingsItem.Toggle(
                key = "liquid-glass",
                section = "Appearance",
                label = "Liquid glass",
                checked = settings.liquidGlass && !settings.reduceBlur,
                enabled = !settings.reduceBlur,
            ),
        )
        add(TvSettingsItem.Toggle("reduce-motion", "Appearance", "Reduce motion", settings.reduceAnimation))
        add(
            TvSettingsItem.Toggle(
                key = "liquid-motion",
                section = "Appearance",
                label = "Liquid motion",
                checked = settings.liquidMotion && !settings.reduceAnimation,
                enabled = !settings.reduceAnimation,
            ),
        )
    }
}
