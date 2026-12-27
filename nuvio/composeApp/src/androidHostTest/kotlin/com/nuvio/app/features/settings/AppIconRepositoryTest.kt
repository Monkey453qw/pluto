package com.nuvio.app.features.settings

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 34], application = Application::class)
class AppIconRepositoryTest {
    @BeforeTest
    fun initialize() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("app_icon_settings", Context.MODE_PRIVATE).edit().clear().commit()
        AppIconPlatform.initialize(context)
        AppIconRepository.ensureLoaded()
    }

    @Test
    fun existingAlternateIconFallsBackToOriginalOnInitialize() {
        val context = RuntimeEnvironment.getApplication()
        val alternate = ComponentName(context.packageName, "com.nuvio.app.launcher.AppIconCopper")
        val original = ComponentName(context.packageName, "com.nuvio.app.launcher.AppIconDefault")
        context.packageManager.setComponentEnabledSetting(alternate, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        context.packageManager.setComponentEnabledSetting(original, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        AppIconPlatform.initialize(context)
        assertNull(AppIconPlatform.currentIconName())
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, context.packageManager.getComponentEnabledSetting(original))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, context.packageManager.getComponentEnabledSetting(alternate))
        AppIconRepository.ensureLoaded()
        assertEquals(AppIconOption.ORIGINAL, AppIconRepository.state.value.selected)
    }

    @Test
    fun savedAndPlatformAlternateIconsAreIgnored() = runTest {
        val context = RuntimeEnvironment.getApplication()
        AppIconPlatform.saveSelectedIconKey(AppIconOption.COPPER.key)
        assertTrue(AppIconPlatform.activateIcon(AppIconOption.COPPER.platformName))
        AppIconPlatform.initialize(context)
        AppIconRepository.ensureLoaded()
        assertNull(AppIconPlatform.currentIconName())
        assertEquals(AppIconOption.ORIGINAL, AppIconRepository.state.value.selected)
    }
}
