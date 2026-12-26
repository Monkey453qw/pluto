package app.pluto.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.core.content.edit
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import app.pluto.data.Settings
import java.io.File

/**
 * [stream] is an LRU of everything played: replays and backward seeks never
 * touch the network, and an evicted track simply streams again.
 *
 * It also remembers which videos and Shorts should leave the cache when the
 * app is closed or removed from recents, and finishes a missed cleanup on the
 * next launch after Android kills the process in the background.
 */
@OptIn(UnstableApi::class)
class MediaCaches(context: Context, settings: Settings) {
    private val context = context.applicationContext
    private val prefs = this.context.getSharedPreferences("media_cache_cleanup", Context.MODE_PRIVATE)
    val database = StandaloneDatabaseProvider(this.context)

    val stream = SimpleCache(
        File(this.context.cacheDir, "media"),
        LeastRecentlyUsedCacheEvictor(settings.current.streamCacheMb.coerceAtLeast(128) * 1024L * 1024L),
        database,
    )

    fun clearStreamCache() {
        stream.keys.toList().forEach { runCatching { stream.removeResource(it) } }
    }

    /** A long video reached 95% or ended: clear its cached pieces on the next full close. */
    @Synchronized
    fun markLongFinished(videoId: String) {
        val pending = pendingLong()
        if (videoId in pending) return
        prefs.edit { putStringSet(KEY_LONG, pending + videoId) }
    }

    /**
     * A Short was shown: keep only the last five. A new id evicts the oldest at once;
     * a Short already in the five keeps its old place.
     */
    @Synchronized
    fun markShortShown(videoId: String) {
        val order = shortOrder()
        if (videoId in order) return
        val kept = order.toMutableList()
        while (kept.size >= SHORTS_KEPT) {
            val oldest = kept.removeAt(0)
            removeVideoCache(oldest)
        }
        kept.add(videoId)
        prefs.edit { putString(KEY_SHORTS, kept.joinToString(",")) }
    }

    /** App removed from recents or closed: clear finished long videos and the remaining Shorts. */
    @Synchronized
    fun onAppClosed() {
        pendingLong().forEach(::removeVideoCache)
        shortOrder().forEach(::removeVideoCache)
        prefs.edit { remove(KEY_LONG); remove(KEY_SHORTS) }
    }

    /** If a process was killed in the background, finish its pending cleanup now. */
    @Synchronized
    fun cleanupAfterKill() = onAppClosed()

    private fun pendingLong(): Set<String> = prefs.getStringSet(KEY_LONG, emptySet()).orEmpty().toSet()

    private fun shortOrder(): List<String> = prefs.getString(KEY_SHORTS, null).orEmpty().split(',').filter { it.isNotEmpty() }

    private fun removeVideoCache(videoId: String) {
        val prefixes = listOf("v:$videoId:", "a:$videoId:", "h:$videoId:")
        stream.keys.filter { key -> prefixes.any { key.startsWith(it) } }.forEach { key ->
            runCatching { stream.removeResource(key) }
        }
    }

    private companion object {
        const val KEY_LONG = "pending_long"
        const val KEY_SHORTS = "shorts_order"
        const val SHORTS_KEPT = 5
    }
}
