package app.pluto.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pluto.ui.components.RemoteImage
import app.pluto.ui.i18n.Text
import app.pluto.ui.theme.accent

private val MovieCardWidth = 176.dp
private val MovieWideCardWidth = 280.dp
private val MovieCardShape = RoundedCornerShape(12.dp)
private const val POSTER_ASPECT = 2f / 3f
private const val LANDSCAPE_ASPECT = 16f / 9f

@Composable
fun TvMovieCard(
    item: TvMovieCardItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    onFocused: () -> Unit = {},
    onMoveLeft: (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val width = if (item.isLandscape) MovieWideCardWidth else MovieCardWidth
    val aspect = if (item.isLandscape) LANDSCAPE_ASPECT else POSTER_ASPECT
    val imageUrl = if (item.isLandscape) item.backdrop ?: item.poster else item.poster ?: item.backdrop
    val cardDescription = listOfNotNull(item.title, item.subtitle?.takeIf(String::isNotBlank)).joinToString(", ")
    val baseModifier = if (focusRequester != null) modifier.focusRequester(focusRequester) else modifier

    Column(
        modifier = baseModifier
            .width(width)
            .semantics { contentDescription = cardDescription }
            .movieCardSurface(
                focused = focused,
                interaction = interaction,
                onFocusedChange = { isFocused -> focused = isFocused },
                onFocused = onFocused,
                onMoveLeft = onMoveLeft,
                onClick = onClick,
            ),
    ) {
        TvMovieCardArtwork(imageUrl = imageUrl, aspect = aspect, progress = item.progress)
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        TvMovieCardSubtitle(item.subtitle)
    }
}

@Composable
private fun Modifier.movieCardSurface(
    focused: Boolean,
    interaction: MutableInteractionSource,
    onFocusedChange: (Boolean) -> Unit,
    onFocused: () -> Unit,
    onMoveLeft: (() -> Unit)?,
    onClick: () -> Unit,
): Modifier {
    val borderColor = if (focused) accent() else Color.Transparent
    val bgColor = if (focused) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent
    return this
        .onFocusChanged { state ->
            onFocusedChange(state.isFocused)
            if (state.isFocused) onFocused()
        }
        .onPreviewKeyEvent { event ->
            if (onMoveLeft != null && event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft) {
                onMoveLeft()
                true
            } else {
                false
            }
        }
        .clip(MovieCardShape)
        .background(bgColor)
        .border(width = if (focused) 2.5.dp else 1.dp, color = borderColor, shape = MovieCardShape)
        .clickable(
            interactionSource = interaction,
            indication = null,
            role = Role.Button,
            onClick = onClick,
        )
        .padding(6.dp)
}

@Composable
private fun TvMovieCardSubtitle(subtitle: String?) {
    val text = subtitle?.takeIf(String::isNotBlank) ?: return
    Spacer(Modifier.height(2.dp))
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun TvMovieCardArtwork(
    imageUrl: String?,
    aspect: Float,
    progress: Float?,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        RemoteImage(
            url = imageUrl,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspect),
            shape = RoundedCornerShape(8.dp),
            border = false,
            contentScale = ContentScale.Crop,
        )
        if (progress != null && progress > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .height(4.dp)
                        .background(accent()),
                )
            }
        }
    }
}
