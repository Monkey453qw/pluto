package app.pluto.ui.assistant

import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Picks the provider's fastest answering model. First the provider's live model list is read, so
 * renamed or retired models are never tried. Then a few fast chat models get one tiny request at
 * the same time; the first to answer is kept. The model is not a setting: it is chosen when the
 * API key is saved and stored in [app.pluto.data.SettingsState.aiModel].
 */
object AssistantRouter {
    private const val PROBE_TIMEOUT_MS = 8_000L
    private const val MAX_CANDIDATES = 5
    private val JSON = "application/json".toMediaType()
    private val SKIP_WORDS = listOf(
        "whisper", "tts", "embed", "audio", "image", "dall", "guard", "moderation", "realtime",
        "transcribe", "orpheus", "rerank", "search", "davinci", "babbage", "safeguard", "canopylabs",
    )
    private val FAST_WORDS = listOf("instant", "flash", "mini", "nano", "haiku", "lite", "small", "20b", "8b", "oss", "turbo", "qwen")

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    /** Every chat model the key can use now, fastest-looking first; the provider's short list when its list can't be read. */
    suspend fun models(provider: AssistantProvider, key: String): List<String> {
        val live = available(provider, key)
        if (live.isEmpty()) return provider.fastModels.distinct()
        return live.filter { id -> SKIP_WORDS.none { it in id.lowercase() } }
            .sortedWith(compareBy({ fastRank(it) }, { it }))
    }

    /** The fastest model that answered, or null when none did. */
    suspend fun fastest(provider: AssistantProvider, key: String): String? {
        if (key.isBlank()) return null
        val live = available(provider, key)
        val candidates = choose(provider, live)
        if (candidates.isEmpty()) return null
        return coroutineScope {
            candidates.map { model ->
                async(Dispatchers.IO) { probe(provider, model, key) }
            }.awaitAll().filterNotNull().minByOrNull { it.second }?.first
        }
    }

    /** Models the key can use now, from the provider's own list; empty when that list can't be read. */
    private suspend fun available(provider: AssistantProvider, key: String): List<String> = withContext(Dispatchers.IO) {
        val request = modelsRequest(provider, key) ?: return@withContext emptyList()
        withTimeoutOrNull(PROBE_TIMEOUT_MS) {
            runCatching {
                http.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use emptyList()
                    parseModels(provider.api, response.body?.string().orEmpty())
                }
            }.getOrDefault(emptyList())
        } ?: emptyList()
    }

    private fun choose(provider: AssistantProvider, live: List<String>): List<String> {
        if (live.isEmpty()) return provider.fastModels.distinct().take(MAX_CANDIDATES)
        val liveSet = live.toSet()
        val known = provider.fastModels.filter { it in liveSet }
        val usable = live.filter { id -> SKIP_WORDS.none { it in id.lowercase() } }
        val fast = usable.filter { id -> FAST_WORDS.any { it in id.lowercase() } }.sortedBy(::fastRank)
        val picked = (known + fast + usable.sortedBy(::fastRank)).distinct().take(MAX_CANDIDATES)
        return picked.ifEmpty { provider.fastModels.distinct() }
    }

    private fun fastRank(id: String): Int {
        val lower = id.lowercase()
        return FAST_WORDS.indexOfFirst { it in lower }.let { if (it < 0) FAST_WORDS.size else it }
    }

    private fun modelsRequest(provider: AssistantProvider, key: String): Request? = runCatching {
        val builder = Request.Builder().url("${provider.baseUrl}/models")
        when (provider.api) {
            AssistantApi.OPENAI -> builder.header("Authorization", "Bearer $key")
            AssistantApi.ANTHROPIC -> builder.header("x-api-key", key).header("anthropic-version", "2023-06-01")
            AssistantApi.GEMINI -> builder.url("${provider.baseUrl}/models?key=${URLEncoder.encode(key, "UTF-8")}")
        }
        builder.build()
    }.getOrNull()

    private fun parseModels(api: AssistantApi, body: String): List<String> = runCatching {
        val root = JSONObject(body)
        when (api) {
            AssistantApi.GEMINI -> root.optJSONArray("models").names()
            else -> root.optJSONArray("data").ids()
        }
    }.getOrDefault(emptyList())

    private fun JSONArray?.names(): List<String> {
        if (this == null) return emptyList()
        val out = ArrayList<String>()
        for (i in 0 until length()) {
            val name = optJSONObject(i)?.optString("name").orEmpty().removePrefix("models/")
            if (name.isNotBlank()) out += name
        }
        return out
    }

    private fun JSONArray?.ids(): List<String> {
        if (this == null) return emptyList()
        val out = ArrayList<String>()
        for (i in 0 until length()) {
            val id = optJSONObject(i)?.optString("id").orEmpty()
            if (id.isNotBlank()) out += id
        }
        return out
    }

    private suspend fun probe(provider: AssistantProvider, model: String, key: String): Pair<String, Long>? = withContext(Dispatchers.IO) {
        val request = request(provider, model, key) ?: return@withContext null
        val started = System.nanoTime()
        val ok = withTimeoutOrNull(PROBE_TIMEOUT_MS) {
            runCatching {
                http.newCall(request).execute().use { response -> response.isSuccessful }
            }.getOrDefault(false)
        } ?: false
        if (!ok) return@withContext null
        model to (System.nanoTime() - started) / 1_000_000L
    }

    private fun request(provider: AssistantProvider, model: String, key: String): Request? = runCatching {
        when (provider.api) {
            AssistantApi.OPENAI -> {
                val body = JSONObject()
                    .put("model", model)
                    .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "Reply with OK.")))
                    .put("max_tokens", 1)
                    .toString()
                Request.Builder()
                    .url("${provider.baseUrl}/chat/completions")
                    .header("Authorization", "Bearer $key")
                    .header("Content-Type", "application/json")
                    .post(body.toRequestBody(JSON))
                    .build()
            }
            AssistantApi.ANTHROPIC -> {
                val body = JSONObject()
                    .put("model", model)
                    .put("max_tokens", 1)
                    .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "Reply with OK.")))
                    .toString()
                Request.Builder()
                    .url("${provider.baseUrl}/messages")
                    .header("x-api-key", key)
                    .header("anthropic-version", "2023-06-01")
                    .header("Content-Type", "application/json")
                    .post(body.toRequestBody(JSON))
                    .build()
            }
            AssistantApi.GEMINI -> {
                val encodedModel = URLEncoder.encode(model, "UTF-8")
                val encodedKey = URLEncoder.encode(key, "UTF-8")
                val body = JSONObject()
                    .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "Reply with OK.")))))
                    .toString()
                Request.Builder()
                    .url("${provider.baseUrl}/models/$encodedModel:generateContent?key=$encodedKey")
                    .header("Content-Type", "application/json")
                    .post(body.toRequestBody(JSON))
                    .build()
            }
        }
    }.getOrNull()
}
