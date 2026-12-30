package app.pluto.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.pluto.R
import app.pluto.data.SettingsState
import app.pluto.ui.components.ActionPill
import app.pluto.ui.components.PillSize
import app.pluto.ui.components.SHEET_GUTTER
import app.pluto.ui.components.SheetChoice
import app.pluto.ui.components.SheetNote
import app.pluto.ui.components.SheetSwitch
import app.pluto.ui.components.quietInk
import app.pluto.ui.i18n.Text
import app.pluto.ui.icons.AppIconSwitcher
import app.pluto.ui.icons.PlutoCuratedMoods
import app.pluto.ui.icons.PlutoCuteAppIcon
import app.pluto.ui.icons.PlutoCuteIconConfig
import app.pluto.ui.icons.PlutoCuteIconStyle
import app.pluto.ui.icons.PlutoIconBackdrop
import app.pluto.ui.theme.accent
import kotlin.math.roundToInt

/** The cute icon config held in settings, or null while the classic sphere is chosen. */
internal fun SettingsState.cuteIconStyle(): PlutoCuteIconStyle? =
    PlutoCuteIconStyle.entries.firstOrNull { it.name == appIconStyle }

internal fun SettingsState.cuteIconConfig(): PlutoCuteIconConfig {
    val style = cuteIconStyle() ?: PlutoCuteIconStyle.SLEEPY_PLUTO
    val backdrop = PlutoIconBackdrop.entries.firstOrNull { it.name == appIconBackdrop } ?: PlutoIconBackdrop.OBSIDIAN
    return PlutoCuteIconConfig(style, appIconHue, appIconSaturation, backdrop, appIconFace, appIconMood)
}

/** A short name for the chosen icon, for the Settings hub tile. */
internal fun SettingsState.appIconLabel(): String =
    cuteIconStyle()?.displayName ?: "Classic sphere"

/** Settings > App icon: pick one of the four cute styles, a colour mood, custom hue and backdrop. */
@Composable
internal fun AppIconSettings(page: SettingsPage) {
    val s = page.s
    val style = s.cuteIconStyle()
    val config = s.cuteIconConfig()
    val context = LocalContext.current
    Box(
        Modifier.fillMaxWidth().padding(horizontal = SHEET_GUTTER, vertical = 14.dp)
            .clip(RoundedCornerShape(26.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)).padding(vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (style == null) {
                Image(painterResource(R.drawable.pluto_sphere), null, Modifier.size(96.dp))
                Text("Classic sphere", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            } else {
                PlutoCuteAppIcon(config, size = 96.dp, shape = RoundedCornerShape(26.dp))
                Text(style.displayName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                Text(
                    "${s.appIconMood} · ${config.backdrop.label}",
                    style = MaterialTheme.typography.bodySmall, color = quietInk(),
                )
            }
        }
    }
    SheetChoice(
        "Icon style",
        listOf<PlutoCuteIconStyle?>(null) + PlutoCuteIconStyle.entries,
        style,
        { it?.displayName ?: "Classic sphere" },
        detail = "Changes the home screen header now. Tap Apply app icon to change the launcher icon.",
    ) { picked ->
        page.set {
            if (picked == null) it.copy(appIconStyle = "DEFAULT")
            else it.copy(appIconStyle = picked.name)
        }
    }
    if (style != null) {
        SheetChoice(
            "Colour mood",
            PlutoCuratedMoods.map { it.name },
            s.appIconMood,
            { it },
            detail = "Launcher icons come in these six moods. Custom colour shows in the header only.",
        ) { name ->
            val mood = PlutoCuratedMoods.firstOrNull { it.name == name } ?: return@SheetChoice
            page.set { it.copy(appIconMood = mood.name, appIconHue = mood.hue, appIconSaturation = mood.saturation) }
        }
        Sliders(page, s)
        SheetChoice(
            "Backdrop",
            PlutoIconBackdrop.entries,
            config.backdrop,
            { it.label },
            detail = "Shown in the in-app header icon.",
        ) { backdrop -> page.set { it.copy(appIconBackdrop = backdrop.name) } }
        SheetSwitch(
            "Cute expression",
            s.appIconFace,
            { on -> page.set { it.copy(appIconFace = on) } },
            detail = "Tiny eyes and rosy blush on the header icon.",
        )
    }
    ActionPill(
        text = "Apply app icon",
        icon = null,
        onClick = {
            val moodIndex = PlutoCuratedMoods.indexOfFirst { it.name == s.appIconMood }.let {
                if (it >= 0) it else nearestMood(s.appIconHue, s.appIconSaturation)
            }
            AppIconSwitcher.apply(context, style, moodIndex)
            page.app.notice("App icon updated")
        },
        modifier = Modifier.fillMaxWidth().padding(horizontal = SHEET_GUTTER, vertical = 10.dp),
        filled = true,
        size = PillSize.Large,
    )
    SheetNote(
        "The launcher icon uses the selected style and colour mood. Backdrop, expression and custom hue show in the app header. " +
            "When you switch the launcher icon, Android can take a moment to refresh the home screen.",
    )
}

/** The curated mood closest to a custom hue and softness, for the launcher icon. */
private fun nearestMood(hue: Float, saturation: Float): Int =
    PlutoCuratedMoods.indices.minByOrNull { i ->
        val mood = PlutoCuratedMoods[i]
        val raw = kotlin.math.abs(mood.hue - hue).let { if (it > 180f) 360f - it else it }
        raw + kotlin.math.abs(mood.saturation - saturation) * 100f
    } ?: 0

@Composable
private fun Sliders(page: SettingsPage, s: SettingsState) {
    val tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    Column(Modifier.fillMaxWidth().padding(horizontal = SHEET_GUTTER).padding(top = 6.dp, bottom = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Custom hue", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text("${s.appIconHue.roundToInt()}", style = MaterialTheme.typography.bodyLarge, color = quietInk())
        }
        Slider(
            value = s.appIconHue,
            onValueChange = { v -> page.set { it.copy(appIconHue = v, appIconMood = "Custom") } },
            valueRange = 0f..360f,
            colors = SliderDefaults.colors(thumbColor = accent(), activeTrackColor = accent(), inactiveTrackColor = tint),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Softness (pastel to rich)", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text("${(s.appIconSaturation * 100).roundToInt()}%", style = MaterialTheme.typography.bodyLarge, color = quietInk())
        }
        Slider(
            value = s.appIconSaturation,
            onValueChange = { v -> page.set { it.copy(appIconSaturation = v, appIconMood = "Custom") } },
            valueRange = 0.38f..0.78f,
            colors = SliderDefaults.colors(thumbColor = accent(), activeTrackColor = accent(), inactiveTrackColor = tint),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.size(2.dp))
    }
}
