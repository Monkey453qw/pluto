package app.pluto.ui.components

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import app.pluto.R
import app.pluto.ui.glass.glassContentColor
import app.pluto.ui.glass.glassSurface
import app.pluto.ui.haptics.Haptic
import app.pluto.ui.haptics.rememberHaptics
import app.pluto.ui.theme.LocalLiquidMotion
import app.pluto.ui.theme.LocalReduceAnimation
import app.pluto.ui.theme.Sp

/** The two apps that live in Pluto: YouTube (Pluto itself) and Movies (the bundled player). */
enum class PlutoApp { YouTube, Movies }

/**
 * The app wordmark in the Home header. Its arrow opens a small glass menu that switches
 * between YouTube (Pluto) and Movies, the same way the topic box drops its list down.
 */
@Composable
fun AppSwitcher(current: PlutoApp, onPick: (PlutoApp) -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val ink = glassContentColor()
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(50)
    val menuShape = RoundedCornerShape(18.dp)
    val barPx = with(LocalDensity.current) { 44.dp.roundToPx() }
    val gap = with(LocalDensity.current) { 4.dp.roundToPx() }
    val liquid = LocalLiquidMotion.current && !LocalReduceAnimation.current
    val menuState = remember { MutableTransitionState(false) }
    menuState.targetState = open
    val chevronRotation by animateFloatAsState(
        targetValue = if (open) 180f else 90f,
        animationSpec = if (liquid) Sp.Bouncy.unit else snap(),
        label = "appSwitcherChevron",
    )

    Box(modifier) {
        Row(
            Modifier.heightIn(min = 36.dp).clip(shape)
                .clickable(remember { MutableInteractionSource() }, indication = null) {
                    haptics.play(Haptic.Select)
                    open = true
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Pluto",
                fontFamily = FontFamily(Font(R.font.sk_pupok)),
                fontSize = 25.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Spacer(Modifier.width(2.dp))
            Icon(
                OrielIcons.Chevron, "Switch app", tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                modifier = Modifier.size(13.dp).rotate(chevronRotation),
            )
        }
        if (menuState.currentState || menuState.targetState) {
            val menuMotion = if (liquid) Sp.Bouncy.unit else snap()
            Popup(
                alignment = Alignment.TopStart,
                offset = IntOffset(0, barPx + gap),
                onDismissRequest = { open = false },
                properties = PopupProperties(focusable = true),
            ) {
                AnimatedVisibility(
                    visibleState = menuState,
                    enter = fadeIn(menuMotion) + scaleIn(
                        initialScale = 0.88f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f), animationSpec = menuMotion,
                    ),
                    exit = fadeOut(menuMotion) + scaleOut(
                        targetScale = 0.88f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f), animationSpec = menuMotion,
                    ),
                ) {
                    Column(
                        Modifier.widthIn(min = 180.dp, max = 280.dp).glassSurface(menuShape, panel = true).clip(menuShape)
                            .padding(vertical = 6.dp),
                    ) {
                        SwitchRow("YouTube", current == PlutoApp.YouTube, ink) {
                            open = false
                            haptics.play(Haptic.Select)
                            onPick(PlutoApp.YouTube)
                        }
                        SwitchRow("Movies", current == PlutoApp.Movies, ink) {
                            open = false
                            haptics.play(Haptic.Select)
                            onPick(PlutoApp.Movies)
                            context.startActivity(Intent(context, com.nuvio.app.MainActivity::class.java))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, selected: Boolean, ink: androidx.compose.ui.graphics.Color, onPick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 46.dp)
            .clickable(remember { MutableInteractionSource() }, indication = null) { onPick() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title, color = ink.copy(alpha = if (selected) 1f else 0.82f),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            maxLines = 1, modifier = Modifier.weight(1f),
        )
        if (selected) {
            Spacer(Modifier.width(10.dp))
            Icon(OrielIcons.Check, "Selected", tint = ink, modifier = Modifier.size(16.dp))
        }
    }
}
