package app.pluto.ui.screens

/** One thing a person can look for in Settings: its words, and the sheet that holds it. */
internal data class SettingHit(val title: String, val section: SettingsSection, val words: String)

/** Everything Settings holds, in plain words, so the search bar finds it from the first screen. */
internal object SettingsIndex {
    private val entries = listOf(
        SettingHit("Video quality", SettingsSection.QUALITY, "quality 1080p 720p resolution wifi mobile data codec avc vp9 hdr"),
        SettingHit("Playback speed", SettingsSection.PLAYBACK, "speed 2x hold autoplay captions subtitles seek double tap gestures"),
        SettingHit("Player buttons", SettingsSection.PLAYER_BUTTONS, "buttons player screen portrait fullscreen loop pip captions quality"),
        SettingHit("SponsorBlock", SettingsSection.COMMUNITY, "sponsor skip kind category skipping"),
        SettingHit("Shortcuts", SettingsSection.COMMUNITY, "skip timeline button"),
        SettingHit("Appearance", SettingsSection.APPEARANCE, "theme dark light accent colour color liquid glass material you simple layout home shorts feed"),
        SettingHit("Language", SettingsSection.LANGUAGE, "language english spanish french german italian dutch portuguese indonesian"),
        SettingHit("Downloads", SettingsSection.DOWNLOADS, "download folder video audio storage mode quality"),
        SettingHit("Privacy", SettingsSection.PRIVACY, "history pause private cache data"),
        SettingHit("Notifications", SettingsSection.NOTIFICATIONS, "notifications bells bell uploads subscriptions"),
        SettingHit("AI assistant", SettingsSection.AI, "ai assistant api key model provider groq openai gemini anthropic"),
        SettingHit("This phone", SettingsSection.PHONE, "cache storage account popular country device phone"),
        SettingHit("Popular in", SettingsSection.COUNTRY, "country region popular"),
        SettingHit("What's new", SettingsSection.NEWS, "what's new update release notes changelog"),
        SettingHit("About Pluto", SettingsSection.ABOUT, "about version quick tour source code licence license gpl"),
        SettingHit("Licences", SettingsSection.LICENCES, "licences license credits open source"),
    )

    fun search(query: String): List<SettingHit> {
        val terms = query.trim().lowercase().split(' ').filter { it.isNotBlank() }
        if (terms.isEmpty()) return emptyList()
        return entries.filter { hit ->
            val hay = "${hit.title} ${hit.section.title} ${hit.words}".lowercase()
            terms.all { it in hay }
        }
    }
}
