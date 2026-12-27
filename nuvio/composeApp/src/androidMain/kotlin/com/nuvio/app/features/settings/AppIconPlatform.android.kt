package com.nuvio.app.features.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

internal actual object AppIconPlatform {
    actual val requiresCloseConfirmation: Boolean = true

    private const val launcherPackage = "com.nuvio.app.launcher"
    private const val defaultLauncherClass = "$launcherPackage.AppIconDefault"
    private val launcherComponents = AppIconOption.entries.map { option ->
        option.platformName to "$launcherPackage.${option.platformName ?: "AppIconDefault"}"
    }

    private var context: Context? = null

    actual fun loadSelectedIconKey(): String? =
        context?.getSharedPreferences("app_icon_settings", Context.MODE_PRIVATE)
            ?.getString("selected_app_icon", null)

    actual fun saveSelectedIconKey(key: String) {
        context?.getSharedPreferences("app_icon_settings", Context.MODE_PRIVATE)
            ?.edit()
            ?.putString("selected_app_icon", key)
            ?.apply()
    }

    fun initialize(context: Context) {
        val appContext = context.applicationContext
        this.context = appContext
        runCatching { applyIcon(appContext, defaultLauncherClass) }
    }

    actual fun currentIconName(): String? = null

    fun currentLauncherIconResource(context: Context): Int = com.nuvio.app.R.mipmap.ic_launcher

    fun currentLauncherComponent(context: Context): ComponentName = component(context, defaultLauncherClass)

    /** The original icon is always the active one; the setting was removed in 1.4.1. */
    actual suspend fun activateIcon(name: String?): Boolean {
        val appContext = context ?: return false
        return runCatching { applyIcon(appContext, defaultLauncherClass) }.isSuccess
    }

    private fun applyIcon(appContext: Context, selectedClass: String) {
        val packageManager = appContext.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.setComponentEnabledSettings(
                launcherComponents.map { (_, className) ->
                    PackageManager.ComponentEnabledSetting(
                        component(appContext, className),
                        if (className == selectedClass) {
                            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                        } else {
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                        },
                        PackageManager.DONT_KILL_APP,
                    )
                },
            )
        } else {
            launcherComponents.forEach { (_, className) ->
                packageManager.setComponentEnabledSetting(
                    component(appContext, className),
                    if (className == selectedClass) {
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    } else {
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    },
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }

    private fun component(context: Context, className: String): ComponentName =
        ComponentName(context.packageName, className)
}
