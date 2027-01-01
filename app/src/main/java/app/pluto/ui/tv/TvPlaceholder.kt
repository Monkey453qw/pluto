package app.pluto.ui.tv

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.pluto.ui.i18n.AppLocale
import app.pluto.ui.i18n.Text
import app.pluto.ui.theme.TilePress

private val TvSideMargin = 48.dp
private val TvVerticalMargin = 27.dp

@Composable
fun TvPlaceholder() {
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }
    val interactionSource = remember { MutableInteractionSource() }
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    val targetLabelColor = if (isFocused) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val buttonLabelColor by animateColorAsState(targetLabelColor, TvStyle.colorSpec(), label = "tvPlaceholderInk")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .tvPageBackdrop()
            .padding(horizontal = TvSideMargin, vertical = TvVerticalMargin),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Pluto",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(24.dp))
        Box(
            modifier = Modifier
                .focusRequester(focusRequester)
                .onFocusChanged { isFocused = it.isFocused }
                .tvChipSurface(shape = CircleShape, focused = isFocused, selected = false)
                .clickable(
                    interactionSource = interactionSource,
                    indication = TilePress,
                    role = Role.Button,
                    onClick = {
                        Toast.makeText(
                            context,
                            AppLocale.text("TV mode is not ready yet"),
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                )
                .padding(horizontal = 32.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "TV mode",
                style = MaterialTheme.typography.titleMedium,
                color = buttonLabelColor,
            )
        }
    }
}
