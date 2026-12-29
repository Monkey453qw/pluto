package app.pluto.playback

import app.pluto.core.model.Video
import app.pluto.data.SettingsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** Reloads SponsorBlock segments for the current video when the skip switch or category chips change. */
fun CoroutineScope.watchSponsorSettings(
    settings: Flow<SettingsState>,
    currentVideo: () -> Video?,
    reload: (Video) -> Unit,
) {
    launch {
        var last: Pair<Boolean, Set<String>>? = null
        settings.collect { s ->
            val now = s.sponsorBlock to s.sponsorCategories
            if (last != null && last != now) currentVideo()?.let(reload)
            last = now
        }
    }
}
