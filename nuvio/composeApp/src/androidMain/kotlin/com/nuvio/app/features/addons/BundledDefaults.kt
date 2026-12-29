package com.nuvio.app.features.addons

import android.content.Context
import android.content.SharedPreferences
import com.nuvio.app.features.plugins.AddPluginRepositoryResult
import com.nuvio.app.features.plugins.PluginRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The addons and provider repositories a fresh install starts with, enabled, so the Movies side
 * can play at once. Links tied to one account or token are left out on purpose. Every one of them
 * can still be switched off, removed or added to on the add-ons and plugins screens.
 */
internal object BundledDefaults {
    private const val prefsName = "nuvio_bundled_defaults"
    private const val seededAddonsKey = "addons_seeded"
    private const val seededRepositoriesKey = "repositories_seeded"
    private const val firstProfileId = 1
    private const val addonPrefsName = "nuvio_addons"
    private const val addonUrlsKey = "installed_manifest_urls"
    private const val addonEnabledStatesKey = "installed_manifest_enabled_states"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val addonUrls: List<String> = listOf(
        "https://catalog.nuvio.tv/manifest.json",
        "https://opensubtitles-v3.strem.io/manifest.json",
        "https://v3-cinemeta.strem.io/manifest.json",
        "https://nuviosports.xyz/eyJ0ZWFtcyI6IkluZGlhLCBNdW1iYWkgaW5kaWFucyIsInRpbWV6b25lIjoiQXNpYS9DYWxjdXR0YSIsImxhbmd1YWdlcyI6IkhpbmRpLCBlbmdsaXNoIiwicmVwbGF5RmlsdGVyIjoibWFpbnN0cmVhbSIsInNwb3J0cyI6ImNyaWNrZXQiLCJyZXBsYXlTb3VyY2VzIjoibm9uZSJ9/manifest.json",
        "https://87d6a6ef6b58-webstreamrmbg.baby-beamup.club/%7B%22multi%22%3A%22on%22%7D/manifest.json",
        "https://horror.debrid.in/manifest.json",
        "https://aio.pantelx.com/manifest.json",
        "https://7a82163c306e-stremio-netflix-catalog-addon.baby-beamup.club/manifest.json",
        "https://hdhub.thevolecitor.qzz.io/eyJ0b3Jib3giOiJ1bnNldCIsInF1YWxpdGllcyI6IjIxNjBwLDEwODBwLDcyMHAiLCJzb3J0IjoiZGVzYyJ9/manifest.json",
        "https://scplus.duckdns.org/manifest.json",
        "https://flixnest.app/flix-streams/manifest.json",
        "https://yastream.tamthai.de/manifest.json",
        "https://cncverse.dpdns.org/manifest.json",
        "https://bharat-binge.semi-column.workers.dev/manifest.json",
        "https://showbox.codiv.dpdns.org/manifest.json",
        "https://hd.plavio.site/manifest.json",
        "https://cinnn.vercel.app/manifest.json",
        "https://addon.translucent.top/global/manifest.json",
        "https://comet.elfhosted.com/manifest.json",
        "https://mediafusion.elfhosted.com/manifest.json",
        "https://addon.notorrent2.workers.dev/manifest.json",
        "https://fun.lnpx.workers.dev/manifest.json",
        "https://hyper.stravo.site/local/manifest.json",
        "https://muvibox.znzcloud.my.id/manifest.json",
        "https://addon.plavio.site/manifest.json",
    )

    val repositoryUrls: List<String> = listOf(
        "https://raw.githubusercontent.com/yoruix/nuvio-providers/refs/heads/main/manifest.json",
        "https://raw.githubusercontent.com/D3adlyRocket/All-in-One-Nuvio/refs/heads/main/manifest.json",
        "https://raw.githubusercontent.com/michat88/nuvio-providers/refs/heads/main/manifest.json",
        "https://raw.githubusercontent.com/PirateZoro9/asura-providers/refs/heads/main/manifest.json",
        "https://raw.githubusercontent.com/niakw/NiakVIO/refs/heads/main/manifest.json",
    )

    /** Call after the add-on and plugin storage have been given the application context. */
    fun seed(context: Context) {
        val app = context.applicationContext
        val flags = app.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        seedAddons(app, flags)
        seedRepositories(flags)
    }

    private fun seedAddons(app: Context, flags: SharedPreferences) {
        if (flags.getBoolean(seededAddonsKey, false)) return
        val addons = app.getSharedPreferences(addonPrefsName, Context.MODE_PRIVATE)
        val urlsKey = "${addonUrlsKey}_$firstProfileId"
        if (addons.getString(urlsKey, null).orEmpty().isBlank()) {
            val states = addonUrls.joinToString(separator = "\n") { "${it}\ttrue" }
            addons.edit()
                .putString(urlsKey, addonUrls.joinToString(separator = "\n"))
                .putString("${addonEnabledStatesKey}_$firstProfileId", states)
                .apply()
        }
        flags.edit().putBoolean(seededAddonsKey, true).apply()
    }

    private fun seedRepositories(flags: SharedPreferences) {
        if (flags.getBoolean(seededRepositoriesKey, false)) return
        scope.launch {
            if (flags.getBoolean(seededRepositoriesKey, false)) return@launch
            val added = repositoryUrls.all { url -> addRepository(url) }
            if (added) flags.edit().putBoolean(seededRepositoriesKey, true).apply()
        }
    }

    private suspend fun addRepository(url: String): Boolean {
        val installed = PluginRepository.uiState.value.repositories.any { it.manifestUrl == url }
        if (installed) return true
        return when (PluginRepository.addRepository(url)) {
            is AddPluginRepositoryResult.Success -> true
            is AddPluginRepositoryResult.Error -> false
        }
    }
}
