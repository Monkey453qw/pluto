package app.pluto.ui.tv

import app.pluto.core.model.Feed
import app.pluto.core.model.Video
import app.pluto.util.Format

private const val SECONDS_PER_DAY = 86_400L

enum class TvSubsFilter(val label: String) {
    ALL("All"),
    TODAY("Today"),
    VIDEOS("Videos"),
    SHORTS("Shorts"),
    LIVE("Live"),
}

enum class TvSubBadgeKind {
    LIVE,
    SOON,
    NORMAL,
}

object TvSubscriptionsLogic {
    fun filterVideos(feed: Feed?, filter: TvSubsFilter): List<Video> {
        val videos = feed?.items
            ?.filterIsInstance<Video>()
            ?.filter { it.id.isNotBlank() }
            ?.distinctBy { it.id }
            .orEmpty()
        return when (filter) {
            TvSubsFilter.ALL -> videos
            TvSubsFilter.TODAY -> videos.filter { v ->
                v.isLive || (Format.ageSeconds(v.publishedText) ?: Long.MAX_VALUE) < SECONDS_PER_DAY
            }
            TvSubsFilter.VIDEOS -> videos.filter { !it.isShort }
            TvSubsFilter.SHORTS -> videos.filter { it.isShort }
            TvSubsFilter.LIVE -> videos.filter { it.isLive }
        }
    }

    fun badgeKind(video: Video): TvSubBadgeKind = when {
        video.isLive -> TvSubBadgeKind.LIVE
        video.isUpcoming -> TvSubBadgeKind.SOON
        else -> TvSubBadgeKind.NORMAL
    }

    fun statusMeta(video: Video): String? = when (badgeKind(video)) {
        TvSubBadgeKind.LIVE -> video.viewsText?.takeIf { it.isNotBlank() }
        TvSubBadgeKind.SOON -> video.publishedText?.takeIf { it.isNotBlank() }
        TvSubBadgeKind.NORMAL -> listOfNotNull(video.viewsText, video.publishedText)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
            .ifBlank { null }
    }
}
