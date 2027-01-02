package app.pluto.ui.tv

import app.pluto.data.AudioQuality
import app.pluto.data.CaptionSize
import app.pluto.data.PLAYBACK_SPEEDS
import app.pluto.data.SettingsState
import app.pluto.data.VideoQuality
import app.pluto.data.VisualStyle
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
    ): List<TvSettingsItem> = listOf(
        TvSettingsItem.Info("account", "Account", "Account", accountSummary),
        TvSettingsItem.Choice(
            key = "default-speed",
            section = "Playback",
            label = "Default speed",
            value = speedLabel(settings.defaultSpeed),
            options = PLAYBACK_SPEEDS.map { s -> TvSettingOption(s.toString(), speedLabel(s), s == settings.defaultSpeed) },
        ),
        TvSettingsItem.Toggle("autoplay", "Playback", "Autoplay", settings.autoplay),
        TvSettingsItem.Toggle("resume", "Playback", "Resume playback", settings.resumePlayback),
        TvSettingsItem.Choice(
            key = "video-quality",
            section = "Playback",
            label = "Video quality",
            value = settings.videoWifi.label,
            options = VideoQuality.entries.map { q -> TvSettingOption(q.name, q.label, q == settings.videoWifi) },
        ),
        TvSettingsItem.Choice(
            key = "audio-quality",
            section = "Playback",
            label = "Audio quality",
            value = settings.audioQuality.label,
            options = AudioQuality.entries.map { q -> TvSettingOption(q.name, q.label, q == settings.audioQuality) },
        ),
        TvSettingsItem.Toggle("original-audio", "Playback", "Original audio", settings.preferOriginalAudio),
        TvSettingsItem.Toggle("captions", "Captions", "Captions", settings.captions),
        TvSettingsItem.TextEntry(
            key = "caption-language",
            section = "Captions",
            label = "Caption language",
            value = formatCaptionLanguage(settings.captionLanguage),
            rawValue = settings.captionLanguage.orEmpty(),
        ),
        TvSettingsItem.Choice(
            key = "caption-size",
            section = "Captions",
            label = "Caption size",
            value = settings.captionSize.label,
            options = CaptionSize.entries.map { c -> TvSettingOption(c.name, c.label, c == settings.captionSize) },
        ),
        TvSettingsItem.Toggle("sponsorblock", "SponsorBlock", "SponsorBlock", settings.sponsorBlock),
        TvSettingsItem.Toggle("return-dislike", "SponsorBlock", "Return YouTube Dislike", settings.returnDislike),
        TvSettingsItem.Toggle("pause-history", "History", "Pause watch history", settings.pauseHistory),
        TvSettingsItem.Toggle("pause-search", "History", "Pause search history", settings.pauseSearchHistory),
        TvSettingsItem.Choice(
            key = "visual-style",
            section = "Appearance",
            label = "Visual style",
            value = settings.visualStyle.label,
            options = VisualStyle.entries.map { v -> TvSettingOption(v.name, v.label, v == settings.visualStyle) },
        ),
        TvSettingsItem.Info("version", "About", "Version", versionName),
    )
}
