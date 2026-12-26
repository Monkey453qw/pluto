package app.pluto.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.pluto.core.model.Channel
import app.pluto.data.Bell
import app.pluto.data.NotificationRules
import app.pluto.data.SettingsState
import app.pluto.data.ThemeMode
import app.pluto.ui.components.LocalPillBell
import app.pluto.ui.components.OrielSheet
import app.pluto.ui.components.PillSize
import app.pluto.ui.components.SheetTitle
import app.pluto.ui.components.SubscribePill
import app.pluto.ui.screens.BellButton
import app.pluto.ui.screens.ChannelBellSheet
import app.pluto.ui.screens.NotificationSettings
import app.pluto.ui.screens.SettingsHub
import app.pluto.ui.screens.WhatsNew
import app.pluto.ui.screens.bellSummary
import app.pluto.ui.theme.OrielTheme
import app.pluto.update.Release
import app.pluto.update.ReleaseHistory
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Notification settings, a channel's bell and What's new. Channels and releases are invented. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = app.pluto.TestApp::class, sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
class NotificationSettingsScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private val roof = Channel("UC1", "Roof Garden")
    private var rules by mutableStateOf(NotificationRules().with(roof, Bell.LIVE).with(Channel("UC2", "Kite Club"), Bell.OFF))
    private fun change(to: (NotificationRules) -> NotificationRules) { rules = to(rules) }

    private fun shoot(name: String, theme: ThemeMode, content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            OrielTheme(theme, reduceAnimation = true) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { WithSheets { content() } }
            }
        }
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        captureScreenRoboImage("build/screenshots/c_$name.png")
    }

    private fun settings(name: String, theme: ThemeMode) = shoot(name, theme) {
        OrielSheet({}) { SheetTitle("Notifications"); NotificationSettings(rules, english = true, ::change) }
    }

    private val history = ReleaseHistory(
        listOf(
            Release("v9.1.0", "9.1.0", false, "## What's new\n- **Shorts** remember where you left off\n- Search suggestions appear as you type\n\n## Known issues\n- Captions can lag on slow phones", emptyList(), "2026-11-20T09:00:00Z"),
            Release("v9.0.1", "9.0.1", false, "- A calmer seek bar", emptyList(), "2026-11-02T09:00:00Z"),
            Release("v9.0.0", "9.0.0", false, "- The first one", emptyList(), "2026-10-01T09:00:00Z"),
        ),
        from = "9.0.0",
    )

    @Test fun settingsDark() = settings("notifications_dark", ThemeMode.DARK)
    @Test fun settingsLight() = settings("notifications_light", ThemeMode.LIGHT)
    @Test fun channelBell() = shoot("channel_bell_dark", ThemeMode.DARK) { ChannelBellSheet(roof, rules, ::change) {} }
    @Test fun hub() = shoot("settings_hub_dark", ThemeMode.DARK) { SettingsHub(SettingsState(), emptyList(), bellSummary(rules)) {} }
    @Test fun bells() = shoot("bells_dark", ThemeMode.DARK) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            listOf(Bell.ALL, Bell.LIVE, Bell.OFF).forEach { bell ->
                Row { BellButton(bell) {}; CompositionLocalProvider(LocalPillBell provides false) { SubscribePill(true, {}, size = PillSize.Medium) } }
            }
        }
    }
    @Test fun whatsNew() = shoot("whats_new_dark", ThemeMode.DARK) {
        OrielSheet({}) { SheetTitle("What's new"); WhatsNew(history, "9.1.0", betas = false, {}, {}) }
    }

    @Test fun choosingABellChangesThatChannelAlone() {
        channelBell()
        rule.mainClock.autoAdvance = true
        rule.onNode(hasText("Uploads only")).performClick()
        rule.waitForIdle()
        assertEquals(listOf(Bell.UPLOADS, Bell.OFF), rules.channels.map { it.bell })
    }

    @Test fun resetForgetsEveryChannel() {
        settings("notifications_dark", ThemeMode.DARK)
        rule.mainClock.autoAdvance = true
        rule.onNode(hasText("Reset all")).performClick()
        rule.waitForIdle()
        assertEquals(NotificationRules(), rules)
    }
}
