package app.pluto.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import app.pluto.playback.PlayerConnection
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/** The playing position, refreshed every [intervalMs] while composed. Read it in draw/layout lambdas where possible. */
@Composable
fun rememberPosition(connection: PlayerConnection, intervalMs: Long = 200): MutableLongState {
    val state = remember { mutableLongStateOf(connection.position()) }
    LaunchedEffect(connection, intervalMs) {
        while (isActive) {
            state.longValue = connection.position()
            delay(intervalMs)
        }
    }
    return state
}
