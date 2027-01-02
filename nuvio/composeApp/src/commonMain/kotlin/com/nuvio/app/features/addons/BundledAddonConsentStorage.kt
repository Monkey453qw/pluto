package com.nuvio.app.features.addons

/** Saves the first-run answer for the pre-installed plugins, once per installation. */
internal expect object BundledAddonConsentStorage {
    fun load(): String?
    fun save(value: String)
}
