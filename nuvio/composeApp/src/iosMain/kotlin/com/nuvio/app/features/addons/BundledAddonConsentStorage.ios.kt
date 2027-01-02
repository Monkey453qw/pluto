package com.nuvio.app.features.addons

import platform.Foundation.NSUserDefaults

internal actual object BundledAddonConsentStorage {
    private const val stateKey = "nuvio_bundled_addon_consent_state"

    actual fun load(): String? = NSUserDefaults.standardUserDefaults.stringForKey(stateKey)

    actual fun save(value: String) {
        NSUserDefaults.standardUserDefaults.setObject(value, forKey = stateKey)
    }
}
