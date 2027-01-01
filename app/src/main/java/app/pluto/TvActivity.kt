package app.pluto

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import app.pluto.data.ThemeMode
import app.pluto.playback.PlaybackService
import app.pluto.ui.i18n.AppLocale
import app.pluto.ui.theme.OrielTheme
import app.pluto.ui.tv.TvRootHost

class TvActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val settings by graph.settings.state.collectAsState()
            // The style the app started in: a new choice waits for a restart to apply.
            val activeStyle = remember { settings.visualStyle }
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
                visualStyle = activeStyle,
                materialAccent = settings.materialAccent,
                materialCustomArgb = settings.materialCustomArgb,
            ) {
                TvRootHost()
            }
        }
    }

    override fun onStop() {
        super.onStop()
        PlaybackService.instance.value?.exoPlayer?.pause()
    }
}
