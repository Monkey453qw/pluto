package com.nuvio.app.features.addons

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class BundledAddonConsentState {
    Unanswered,
    Enabled,
    Disabled,
}

/**
 * The first-run choice for the plugins that ship with Pluto's Movies screen. Until the user
 * answers, no add-on or plugin provider request is allowed. Once answered, the normal enabled
 * state of each add-on and plugin controls requests.
 */
internal object BundledAddonConsent {
    private val _state = MutableStateFlow(BundledAddonConsentState.Unanswered)
    val state: StateFlow<BundledAddonConsentState> = _state.asStateFlow()

    private var applyHandler: ((Boolean) -> Unit)? = null
    private var afterHandler: ((Boolean) -> Unit)? = null

    fun isAnswered(): Boolean = _state.value != BundledAddonConsentState.Unanswered

    fun allowsProviderRequests(): Boolean = isAnswered()

    internal fun setHandlers(
        apply: (Boolean) -> Unit,
        after: (Boolean) -> Unit,
    ) {
        applyHandler = apply
        afterHandler = after
    }

    internal fun restore(state: BundledAddonConsentState) {
        _state.value = state
    }

    /** Restores the answer saved on this installation so the dialog shows only once. */
    fun restoreSaved() {
        val saved = BundledAddonConsentStorage.load() ?: return
        _state.value = if (saved == BundledAddonConsentState.Enabled.name) {
            BundledAddonConsentState.Enabled
        } else {
            BundledAddonConsentState.Disabled
        }
    }

    fun answer(enabled: Boolean) {
        if (isAnswered()) return
        applyHandler?.invoke(enabled)
        _state.value = if (enabled) BundledAddonConsentState.Enabled else BundledAddonConsentState.Disabled
        BundledAddonConsentStorage.save(_state.value.name)
        afterHandler?.invoke(enabled)
    }

    internal fun resetForTest() {
        applyHandler = null
        afterHandler = null
        _state.value = BundledAddonConsentState.Unanswered
    }

    internal fun setForTest(state: BundledAddonConsentState) {
        _state.value = state
    }
}

/** The add-ons that may send a provider request for the current consent state. */
internal fun refreshableAddonUrls(
    addons: List<ManagedAddon>,
    consent: BundledAddonConsentState,
): List<String> {
    if (consent == BundledAddonConsentState.Unanswered) return emptyList()
    return addons.filter { it.enabled }.map { it.manifestUrl }
}
