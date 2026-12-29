package com.nuvio.app.features.addons

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BundledAddonConsentTest {
    private val addons = listOf(
        ManagedAddon("https://a.example/manifest.json", enabled = true),
        ManagedAddon("https://b.example/manifest.json", enabled = false),
    )

    @BeforeTest
    fun setUp() {
        BundledAddonConsent.resetForTest()
    }

    @AfterTest
    fun tearDown() {
        BundledAddonConsent.resetForTest()
    }

    @Test
    fun freshInstallMakesNoProviderRequestsBeforeTheUserAnswers() {
        assertFalse(BundledAddonConsent.allowsProviderRequests())
        assertTrue(refreshableAddonUrls(addons, BundledAddonConsent.state.value).isEmpty())
    }

    @Test
    fun noLeavesEveryBundledProviderOff() {
        val disabled = addons.map { it.copy(enabled = false) }
        assertTrue(refreshableAddonUrls(disabled, BundledAddonConsentState.Disabled).isEmpty())
    }

    @Test
    fun yesContactsOnlyEnabledProviders() {
        assertEquals(
            listOf("https://a.example/manifest.json"),
            refreshableAddonUrls(addons, BundledAddonConsentState.Enabled),
        )
    }

    @Test
    fun answerRunsHandlersOnceAndPersistsTheChoice() {
        val calls = mutableListOf<String>()
        BundledAddonConsent.setHandlers(
            apply = { enabled -> calls += "apply:$enabled" },
            after = { enabled -> calls += "after:$enabled" },
        )
        BundledAddonConsent.answer(false)
        BundledAddonConsent.answer(true)
        assertEquals(listOf("apply:false", "after:false"), calls)
        assertEquals(BundledAddonConsentState.Disabled, BundledAddonConsent.state.value)
        assertTrue(BundledAddonConsent.allowsProviderRequests())
    }
}
