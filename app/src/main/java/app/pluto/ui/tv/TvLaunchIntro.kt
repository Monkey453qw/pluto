package app.pluto.ui.tv

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pluto.ui.i18n.AppLocale
import kotlinx.coroutines.delay

private val IntroCoral = Color(0xFFFF7A59)
private val INTRO_RISE = 72.dp
private val INTRO_RISE_PX = 80.dp
private val INTRO_ICON_SIZE = 96.dp
private val INTRO_BLUR_MAX = 24.dp
private const val INTRO_REVEAL_MS = 900
private const val INTRO_HOLD_MS = 1500
private const val INTRO_EXIT_MS = 900

/**
 * Plays the TV launch greeting once on a fresh start: the line fades in from a blur,
 * holds, then rises to its header place while the shelves rise with it. Any D-pad key skips.
 */
@Composable
internal fun TvLaunchIntroHost(
    reduceMotion: Boolean,
    content: @Composable () -> Unit,
) {
    var finished by rememberSaveable { mutableStateOf(false) }
    val reveal = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        if (reduceMotion) {
            finished = true
            return@LaunchedEffect
        }
        reveal.animateTo(1f, tween(INTRO_REVEAL_MS, easing = FastOutSlowInEasing))
        delay(INTRO_HOLD_MS.toLong())
        exit.animateTo(1f, tween(INTRO_EXIT_MS, easing = FastOutSlowInEasing))
        finished = true
    }

    val active = !finished
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (active && event.type == KeyEventType.KeyDown) {
                    finished = true
                    true
                } else {
                    false
                }
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = if (active) INTRO_RISE.toPx() * (1f - exit.value) else 0f
                },
        ) {
            content()
        }
        if (active) TvIntroOverlay(reveal = reveal.value, exit = exit.value)
    }
}

@Composable
private fun TvIntroOverlay(reveal: Float, exit: Float) {
    val background = MaterialTheme.colorScheme.background
    val textColor = MaterialTheme.colorScheme.onBackground
    Box(
        modifier = Modifier.fillMaxSize().background(background),
        contentAlignment = Alignment.Center,
    ) {
        TvIntroGreeting(reveal = reveal, exit = exit, textColor = textColor)
    }
}

@Composable
private fun TvIntroGreeting(reveal: Float, exit: Float, textColor: Color) {
    val brush = Brush.horizontalGradient(listOf(textColor, textColor, IntroCoral))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        modifier = Modifier
            .graphicsLayer {
                alpha = (0.12f + 0.88f * reveal) * (1f - exit)
                val shrink = 1f - 0.55f * exit
                scaleX = shrink
                scaleY = shrink
                translationY = -INTRO_RISE_PX.toPx() * exit
            }
            .blur((1f - reveal) * INTRO_BLUR_MAX),
    ) {
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = IntroCoral,
            modifier = Modifier.size(INTRO_ICON_SIZE),
        )
        Text(
            text = AppLocale.text(TV_HOME_GREETING),
            style = MaterialTheme.typography.displaySmall.copy(
                fontSize = 68.sp,
                fontWeight = FontWeight.ExtraBold,
                brush = brush,
            ),
            maxLines = 1,
        )
    }
}
