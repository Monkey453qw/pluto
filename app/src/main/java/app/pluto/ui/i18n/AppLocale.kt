package app.pluto.ui.i18n

import android.content.Context
import android.content.res.Configuration
import androidx.core.content.edit
import app.pluto.R
import java.util.Locale
import org.json.JSONObject

/** The languages Pluto's own interface can be drawn in. */
enum class AppLanguage(val code: String, val nativeName: String) {
    ENGLISH("en", "English"),
    SPANISH("es", "Español"),
    FRENCH("fr", "Français"),
    PORTUGUESE("pt-BR", "Português (Brasil)"),
    GERMAN("de", "Deutsch"),
    INDONESIAN("id", "Bahasa Indonesia"),
    ITALIAN("it", "Italiano"),
    DUTCH("nl", "Nederlands"),
}

/** Holds the picked interface language and its dictionary; [text] reads the current one. */
object AppLocale {
    private const val PREFS = "pluto_ui_language"
    private const val KEY = "code"
    private var language = AppLanguage.ENGLISH
    private var strings: Map<String, String> = emptyMap()
    private var loadedFor: AppLanguage? = null

    fun code(context: Context): AppLanguage {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        return AppLanguage.entries.firstOrNull { it.code == saved } ?: AppLanguage.ENGLISH
    }

    fun install(context: Context) = apply(context, code(context))

    fun apply(context: Context, target: AppLanguage) {
        language = target
        if (loadedFor == target) return
        loadedFor = target
        strings = if (target == AppLanguage.ENGLISH) emptyMap() else load(context, target.code)
    }

    fun remember(context: Context, target: AppLanguage) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY, target.code) }
        apply(context, target)
    }

    fun wrap(base: Context): Context {
        val target = code(base)
        apply(base, target)
        if (target == AppLanguage.ENGLISH) return base
        val config = Configuration(base.resources.configuration)
        val locale = Locale.forLanguageTag(target.code)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }

    fun text(value: String): String {
        if (language == AppLanguage.ENGLISH || value.isEmpty()) return value
        return strings[value] ?: value
    }

    /** A translated line with {name} slots filled in. */
    fun format(value: String, vararg args: Pair<String, String>): String {
        val template = text(value)
        return args.fold(template) { line, (key, replacement) -> line.replace("{$key}", replacement) }
    }

    private fun load(context: Context, code: String): Map<String, String> = runCatching {
        val raw = context.resources.openRawResource(R.raw.translations).bufferedReader().use { it.readText() }
        val table = JSONObject(raw).optJSONObject(code) ?: return emptyMap()
        buildMap {
            val keys = table.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                put(key, table.optString(key))
            }
        }
    }.getOrDefault(emptyMap())
}
