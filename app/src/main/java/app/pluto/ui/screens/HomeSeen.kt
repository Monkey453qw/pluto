package app.pluto.ui.screens

import android.content.Context
import androidx.core.content.edit
import app.pluto.AppGraph
import app.pluto.core.YouTube
import app.pluto.core.model.Feed
import app.pluto.core.model.Item
import app.pluto.core.model.Shelf
import app.pluto.core.model.ShelfKind
import app.pluto.core.model.Video

/** IDs recently shown on Home, kept across app restarts so a refresh does not repeat them. */
internal class HomeSeen(context: Context, key: String) {
    private val prefs = context.applicationContext.getSharedPreferences("home_seen", Context.MODE_PRIVATE)
    private val prefKey = "ids_$key"
    private val ids = LinkedHashSet<String>().apply {
        addAll(prefs.getStringSet(prefKey, emptySet()).orEmpty())
    }

    fun snapshot(): Set<String> = ids.toSet()

    fun record(feed: Feed) {
        var changed = false
        for (item in feed.items) if (ids.add(item.id)) changed = true
        while (ids.size > KEEP) {
            val first = ids.iterator()
            first.next()
            first.remove()
            changed = true
        }
        if (changed) prefs.edit { putStringSet(prefKey, HashSet(ids)) }
    }

    private companion object {
        const val KEEP = 300
    }
}

/** Videos and Shorts found beyond the first page, for shelves that lost their old items. */
private class FreshPools {
    val videos = LinkedHashSet<Video>()
    val shorts = LinkedHashSet<Video>()
    var lastToken: String? = null

    val wantsMore: Boolean get() = videos.size < 8 || shorts.size < 4
    val hasRoom: Boolean get() = videos.size < 10 || shorts.size < 5

    fun add(feed: Feed, skip: Set<String>) {
        for (item in feed.items) {
            if (item !is Video || item.id in skip) continue
            if (item.isShort) shorts.add(item) else videos.add(item)
        }
    }

    fun takeShort(): Video? = shorts.firstOrNull()?.also { shorts.remove(it) }

    fun takeVideo(): Video? = videos.firstOrNull()?.also { videos.remove(it) }
}

/**
 * YouTube's Home, refreshed for new similar content: what was already shown is dropped, and
 * further Home pages plus fresh topic pages fill the shelves with unseen videos and Shorts.
 */
internal suspend fun freshHome(graph: AppGraph, previous: Set<String>): Feed {
    val first = graph.yt.browse(YouTube.HOME, fresh = true)
    if (previous.isEmpty() || first.isEmpty) return first
    val firstIds = first.items.map { it.id }.toSet()
    val firstHasNew = firstIds.any { it !in previous }
    val exclude = previous + firstIds
    val pools = collectFresh(graph, first, exclude)
    if (!firstHasNew && pools.videos.isEmpty() && pools.shorts.isEmpty()) return first
    val shelves = rebuildShelves(first, previous, pools)
    if (shelves.isEmpty()) return first
    return first.copy(shelves = shelves, continuation = pools.lastToken ?: first.continuation)
}

private suspend fun collectFresh(graph: AppGraph, first: Feed, exclude: Set<String>): FreshPools {
    val pools = FreshPools()
    var token = first.continuation
    var pages = 0
    while (token != null && pages < 2 && pools.hasRoom) {
        val page = runCatching { graph.yt.more(token) }.getOrNull() ?: break
        pools.add(page, exclude)
        token = page.continuation
        if (token != null) pools.lastToken = token
        pages++
    }
    if (pools.wantsMore) {
        val skip = exclude + pools.videos.map { it.id } + pools.shorts.map { it.id }
        runCatching { graph.homeComposer.freshTopics(skip) }.getOrNull()?.let { pools.add(it, exclude) }
    }
    return pools
}

private fun rebuildShelves(first: Feed, previous: Set<String>, pools: FreshPools): List<Shelf> {
    val shelves = first.shelves.mapNotNull { fillShelf(it, previous, pools) }.toMutableList()
    addLeftoverVideos(shelves, pools)
    addLeftoverShorts(shelves, pools)
    return shelves
}

private fun fillShelf(shelf: Shelf, previous: Set<String>, pools: FreshPools): Shelf? =
    if (shelf.kind == ShelfKind.SHORTS || shelf.kind == ShelfKind.SHORTS_GRID) {
        fillShorts(shelf, previous, pools)
    } else {
        fillVideos(shelf, previous, pools)
    }

private fun fillShorts(shelf: Shelf, previous: Set<String>, pools: FreshPools): Shelf? {
    val kept = shelf.items.filter { it !is Video || it.id !in previous }
    val want = maxOf(shelf.items.count { it is Video }, 8)
    val items = ArrayList<Item>(kept)
    while (items.size < want) items.add(pools.takeShort() ?: break)
    return if (items.isEmpty()) null else shelf.copy(items = items)
}

private fun fillVideos(shelf: Shelf, previous: Set<String>, pools: FreshPools): Shelf? {
    val kept = shelf.items.filter { it !is Video || it.id !in previous }
    val want = maxOf(shelf.items.count { it is Video }, if (shelf.kind == ShelfKind.FEED) 4 else 1)
    val items = ArrayList<Item>(kept)
    while (items.count { it is Video } < want) items.add(pools.takeVideo() ?: break)
    return if (items.isEmpty()) null else shelf.copy(items = items)
}

private fun addLeftoverVideos(shelves: MutableList<Shelf>, pools: FreshPools) {
    if (pools.videos.isEmpty()) return
    val index = shelves.indexOfLast { it.kind == ShelfKind.FEED && it.title == null }
    if (index >= 0) shelves[index] = shelves[index].copy(items = shelves[index].items + pools.videos.toList())
    else shelves.add(Shelf(items = pools.videos.toList(), kind = ShelfKind.FEED))
}

private fun addLeftoverShorts(shelves: MutableList<Shelf>, pools: FreshPools) {
    if (pools.shorts.isEmpty()) return
    val hasShorts = shelves.any { it.kind == ShelfKind.SHORTS || it.kind == ShelfKind.SHORTS_GRID }
    if (hasShorts) return
    val after = shelves.indexOfFirst { it.kind == ShelfKind.FEED && it.items.isNotEmpty() }
    shelves.add(if (after >= 0) after + 1 else 0, Shelf(title = "Shorts", items = pools.shorts.toList(), kind = ShelfKind.SHORTS))
}
