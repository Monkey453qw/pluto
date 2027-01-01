package app.pluto.ui.tv

import app.pluto.AppGraph
import app.pluto.core.model.ShortInfo
import app.pluto.core.model.Video

/** The queue a Shorts shelf opens into: its shorts, each once, in shelf order. */
fun shortQueue(items: List<Video>): List<String> = items.filter { it.isShort }.map { it.id }.distinct()

/**
 * Marks a Short as shown the way the phone does: kept in the short cache, then into history
 * unless history is paused. Without a title, an entry that already has one is left as it is.
 */
fun recordTvShortShown(graph: AppGraph, id: String, info: ShortInfo?) {
    graph.caches.markShortShown(id)
    if (graph.settings.current.pauseHistory) return
    val title = info?.title
    if (title == null && graph.library.state.value.history.any { it.video.id == id }) return
    graph.library.addHistory(Video(id, title.orEmpty(), channel = info?.channel, isShort = true))
}
