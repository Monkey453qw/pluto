package app.pluto.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.Player
import app.pluto.ui.AppState

/**
 * Whether the Shorts page is really on screen (resumed). The page can be composed off-screen, so
 * play, history and the main-player pause all wait for this. Pausing the main player and the
 * telemetry event happen here once the page is resumed.
 */
@Composable
internal fun rememberShortsResumed(app: AppState, player: Player, onResume: () -> Unit): Boolean {
    val graph = app.graph
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var resumed by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var reportedOpen by remember { mutableStateOf(false) }
    DisposableEffect(lifecycle, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    resumed = false
                    if (!graph.settings.current.backgroundPlay || !graph.settings.current.shortsBackgroundPlay) player.pause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    resumed = true
                    onResume()
                }
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(resumed) {
        if (!resumed) return@LaunchedEffect
        app.connection.pause()
        if (!reportedOpen) {
            graph.telemetry.track("shorts_open")
            reportedOpen = true
        }
    }
    return resumed
}
