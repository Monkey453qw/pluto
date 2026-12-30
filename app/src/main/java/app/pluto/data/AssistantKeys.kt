package app.pluto.data

import android.content.Context
import androidx.core.content.edit

/**
 * The AI assistant's API key, sealed with [SecretBox] so a copy of the app's files can't read it.
 * It never goes into settings or logs: the provider request is the only place it's opened.
 */
class AssistantKeys(context: Context) {
    private val prefs = context.getSharedPreferences("assistant", Context.MODE_PRIVATE)
    private val box by lazy { SecretBox.keystore(KEY_ALIAS) }

    fun load(): String? {
        val stored = prefs.getString(KEY, null) ?: return null
        return runCatching { box.open(stored) }.getOrNull()
    }

    fun save(key: String) {
        if (key.isBlank()) return clear()
        val sealed = runCatching { box.seal(key.trim()) }.getOrNull() ?: return
        prefs.edit { putString(KEY, sealed) }
    }

    fun clear() = prefs.edit { remove(KEY) }

    fun hasKey(): Boolean = prefs.contains(KEY)

    private companion object {
        const val KEY = "api_key"
        const val KEY_ALIAS = "pluto.assistant.key"
    }
}
