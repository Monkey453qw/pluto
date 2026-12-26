package app.pluto.data

import app.pluto.util.AppJson
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.3 player preferences remembered across videos and app restarts. */
class SettingsV13Test {
    @Test fun ambientLightDefaultsOnAndCanBeTurnedOff() {
        assertTrue(SettingsState().ambientLight)
        val encoded = Settings.encode(SettingsState(ambientLight = false))
        val decoded = Settings.decode(AppJson.parseToJsonElement(encoded).jsonObject).first
        assertEquals(false, decoded.ambientLight)
    }

    @Test fun lastBrightnessAndQualitySurviveSerialization() {
        val encoded = Settings.encode(SettingsState(lastBrightness = 0.64f, lastQualityHeight = 1080))
        val decoded = Settings.decode(AppJson.parseToJsonElement(encoded).jsonObject).first
        assertEquals(0.64f, decoded.lastBrightness!!, 0.0001f)
        assertEquals(1080, decoded.lastQualityHeight)
    }

    @Test fun oldSettingsWithoutTheNewFieldsUseDefaults() {
        val current = AppJson.parseToJsonElement(Settings.encode(SettingsState())).jsonObject
        val legacy = JsonObject(current - "ambientLight" - "lastBrightness" - "lastQualityHeight")
        val decoded = Settings.decode(legacy).first
        assertTrue(decoded.ambientLight)
        assertNull(decoded.lastBrightness)
        assertNull(decoded.lastQualityHeight)
    }
}
