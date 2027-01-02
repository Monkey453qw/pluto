package com.nuvio.app.features.addons

import android.content.Context
import android.content.SharedPreferences

internal actual object BundledAddonConsentStorage {
    private const val preferencesName = "nuvio_bundled_addon_consent"
    private const val stateKey = "consent_state"

    private var preferences: SharedPreferences? = null

    fun initialize(context: Context) {
        preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
    }

    actual fun load(): String? = preferences?.getString(stateKey, null)

    actual fun save(value: String) {
        preferences?.edit()?.putString(stateKey, value)?.apply()
    }
}
