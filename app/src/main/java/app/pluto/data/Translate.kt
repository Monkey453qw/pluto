package app.pluto.data

import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray

/**
 * Translation for comments and community posts, through Google's public translate endpoint.
 * It needs no account and no key, runs only when someone taps Translate, and keeps a session cache
 * so scrolling back over the same comments costs nothing. The AI assistant never uses this.
 */
class Translate {
    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }
    private val cache = ConcurrentHashMap<String, String>()

    suspend fun text(text: String, target: String): String = withContext(Dispatchers.IO) {
        val plain = text.trim()
        if (plain.isEmpty()) return@withContext ""
        val language = target.substringBefore('-').ifBlank { "en" }
        val key = "$language\u0000$plain"
        val cached = cache[key]
        if (cached != null) return@withContext cached
        val (protected, values) = protect(plain)
        val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=" +
            URLEncoder.encode(language, "UTF-8") + "&dt=t&q=" + URLEncoder.encode(protected, "UTF-8")
        val request = Request.Builder().url(url).header("User-Agent", "Pluto/1.0").build()
        val response = http.newCall(request).execute()
        val body = try {
            if (response.isSuccessful) response.body?.string().orEmpty() else ""
        } finally {
            response.close()
        }
        if (body.isBlank()) return@withContext ""
        val translated = runCatching {
            val parts = JSONArray(body).optJSONArray(0)
            if (parts == null) "" else buildString {
                for (i in 0 until parts.length()) append(parts.optJSONArray(i)?.optString(0).orEmpty())
            }
        }.getOrDefault("")
        if (translated.isBlank()) return@withContext ""
        val restored = restore(translated, values)
        cache[key] = restored
        restored
    }

    /** Links, timestamps, handles and emoji travel as markers so the translator leaves them alone. */
    private fun protect(text: String): Pair<String, List<String>> {
        val values = ArrayList<String>()
        val out = StringBuilder(text.length)
        var last = 0
        KEEP.findAll(text).forEach { m ->
            out.append(text, last, m.range.first)
            out.append("[[[").append(values.size).append("]]]")
            values += m.value
            last = m.range.last + 1
        }
        out.append(text, last, text.length)
        return out.toString() to values
    }

    private fun restore(text: String, values: List<String>): String {
        var out = text
        values.forEachIndexed { i, value -> out = out.replace("[[[$i]]]", value).replace("[[[$i]] ]", value) }
        return out
    }

    private companion object {
        val KEEP = Regex("""https?://[^\s]+|(?<![\d:])(?:\d{1,2}:)?\d{1,2}:\d{2}(?![\d:])|@[\w.]+|:\w+:|[\uD800-\uDBFF][\uDC00-\uDFFF]""")
    }
}
