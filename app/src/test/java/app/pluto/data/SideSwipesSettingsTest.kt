package app.pluto.data

import app.pluto.util.AppJson
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SideSwipesSettingsTest {

    @Test
    fun sideSwipesDefaultsToEnabled() {
        assertTrue(SettingsState().sideSwipes)
    }

    @Test
    fun disabledSideSwipesSurviveSettingsSerialization() {
        val encoded = Settings.encode(
            SettingsState(sideSwipes = false),
        )

        val decoded = Settings.decode(
            AppJson.parseToJsonElement(encoded).jsonObject,
        ).first

        assertFalse(decoded.sideSwipes)
    }

    @Test
    fun oldSettingsWithoutSideSwipesDefaultToEnabled() {
        val current = AppJson.parseToJsonElement(
            Settings.encode(SettingsState()),
        ).jsonObject

        val legacy = JsonObject(current - "sideSwipes")
        val decoded = Settings.decode(legacy).first

        assertTrue(decoded.sideSwipes)
    }
}
