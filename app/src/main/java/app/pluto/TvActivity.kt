package app.pluto

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.pluto.data.ThemeMode
import app.pluto.playback.PlaybackService
import app.pluto.ui.i18n.AppLocale
import app.pluto.ui.theme.OrielTheme
import app.pluto.ui.tv.TvRemoteServer
import app.pluto.ui.tv.TvRootHost

class TvActivity : ComponentActivity() {
    private var remote: TvRemoteServer? = null

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val server = TvRemoteServer(applicationContext)
        remote = server
        remoteKeyHandler = { key -> handleRemoteKey(key) }
        setContent {
            val settings by graph.settings.state.collectAsState()
            val dark = when (settings.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            OrielTheme(
                mode = settings.theme,
                reduceAnimation = settings.reduceAnimation,
                reduceBlur = settings.reduceBlur,
                liquidGlass = settings.liquidGlass,
                liquidMotion = settings.liquidMotion,
                accent = settings.accent,
                wash = settings.wash.strength,
                trueBlack = settings.trueBlack,
                visualStyle = settings.visualStyle,
                materialAccent = settings.materialAccent,
                materialCustomArgb = settings.materialCustomArgb,
            ) {
                TvRootHost()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val handler = remoteKeyHandler
        if (handler != null) remote?.start(handler)
    }

    override fun onStop() {
        super.onStop()
        remote?.stop()
        PlaybackService.instance.value?.exoPlayer?.pause()
    }

    private fun handleRemoteKey(key: String) {
        val code = REMOTE_KEYS[key] ?: return
        runOnUiThread {
            val view = window.decorView
            view.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            view.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        }
    }

    companion object {
        private var remoteKeyHandler: ((String) -> Unit)? = null

        private val REMOTE_KEYS = mapOf(
            "up" to KeyEvent.KEYCODE_DPAD_UP,
            "down" to KeyEvent.KEYCODE_DPAD_DOWN,
            "left" to KeyEvent.KEYCODE_DPAD_LEFT,
            "right" to KeyEvent.KEYCODE_DPAD_RIGHT,
            "ok" to KeyEvent.KEYCODE_DPAD_CENTER,
            "back" to KeyEvent.KEYCODE_BACK,
            "home" to KeyEvent.KEYCODE_HOME,
            "settings" to KeyEvent.KEYCODE_MENU,
            "play_pause" to KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            "volume_up" to KeyEvent.KEYCODE_VOLUME_UP,
            "volume_down" to KeyEvent.KEYCODE_VOLUME_DOWN,
            "mute" to KeyEvent.KEYCODE_VOLUME_MUTE,
        )
    }
}
