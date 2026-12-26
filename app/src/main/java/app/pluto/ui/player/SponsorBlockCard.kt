package app.pluto.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pluto.core.extras.Segment
import app.pluto.core.extras.SponsorBlock
import app.pluto.ui.AppState
import app.pluto.ui.components.PAGE_GUTTER
import app.pluto.ui.haptics.Haptic
import app.pluto.ui.haptics.rememberHaptics
import app.pluto.ui.theme.ArtworkPalette
import app.pluto.ui.theme.TilePress
import app.pluto.util.Format

/** The parts SponsorBlock knows in this video: real segments from the player, each a tap to jump there. */
@Composable
internal fun SponsorBlockCard(app: AppState, segments: List<Segment>, palette: ArtworkPalette) {
    val shape = RoundedCornerShape(16.dp)
    val quiet = palette.onBackground.copy(alpha = QUIET)
    Column(
        Modifier.padding(horizontal = PAGE_GUTTER).padding(vertical = 8.dp).fillMaxWidth().clip(shape)
            .background(palette.onBackground.copy(alpha = 0.07f))
            .border(0.75.dp, palette.onBackground.copy(alpha = 0.10f), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "SponsorBlock", style = MaterialTheme.typography.titleSmall, color = palette.onBackground,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            Text(
                if (segments.size == 1) "1 segment" else "${segments.size} segments",
                style = MaterialTheme.typography.labelMedium, color = quiet,
            )
        }
        segments.forEach { segment -> SponsorSegmentRow(app, segment, palette) }
    }
}

@Composable
private fun SponsorSegmentRow(app: AppState, segment: Segment, palette: ArtworkPalette) {
    val haptics = rememberHaptics()
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp)
            .clickable(null, TilePress, role = Role.Button, onClickLabel = "Play from here") {
                haptics.play(Haptic.Select)
                app.connection.seekTo(segment.startMs)
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(segmentColor(segment.category)))
        Spacer(Modifier.width(8.dp))
        Text(
            SponsorBlock.label(segment.category), style = MaterialTheme.typography.bodyMedium, color = palette.onBackground,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Text(
            "${Format.durationMs(segment.startMs)}–${Format.durationMs(segment.endMs)}",
            style = MaterialTheme.typography.labelMedium, color = quieter(palette),
        )
    }
}

@Composable
private fun quieter(palette: ArtworkPalette) = palette.onBackground.copy(alpha = QUIET)
