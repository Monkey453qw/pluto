package app.pluto

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.pluto.data.VisualStyle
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
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            OrielTheme(
                forceDark = true,
                liquidGlass = false,
                reduceBlur = true,
                visualStyle = VisualStyle.SIMPLE,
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
