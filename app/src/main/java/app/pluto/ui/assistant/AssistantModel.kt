package app.pluto.ui.assistant

import app.pluto.core.model.Video
import app.pluto.ui.AppState
import app.pluto.ui.navigation.SettingsSectionRoute
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/** One line of the assistant conversation, as the panel shows it. */
data class AssistantMessage(val fromUser: Boolean, val text: String)

data class AssistantChatState(
    val messages: List<AssistantMessage> = emptyList(),
    val busy: Boolean = false,
    val error: String? = null,
)

/** The provider kinds the assistant speaks: most services, Anthropic's Messages and Google's Gemini. */
enum class AssistantApi { OPENAI, ANTHROPIC, GEMINI }

/** A provider offered in Settings: its name, the key's home and a sensible first model. */
data class AssistantProvider(
    val label: String,
    val defaultModel: String,
    val api: AssistantApi,
    val baseUrl: String,
    /** Models tried when the key is saved; the fastest answer wins. */
    val fastModels: List<String> = listOf(defaultModel),
)

object AssistantProviders {
    val all = listOf(
        AssistantProvider("OpenAI", "gpt-4o-mini", AssistantApi.OPENAI, "https://api.openai.com/v1", listOf("gpt-4o-mini", "gpt-4.1-mini", "gpt-4.1-nano")),
        AssistantProvider("Anthropic", "claude-3-5-haiku-latest", AssistantApi.ANTHROPIC, "https://api.anthropic.com/v1", listOf("claude-3-5-haiku-latest", "claude-3-7-sonnet-latest")),
        AssistantProvider(
            "Google Gemini", "gemini-2.0-flash", AssistantApi.GEMINI, "https://generativelanguage.googleapis.com/v1beta",
            listOf("gemini-2.0-flash", "gemini-2.0-flash-lite", "gemini-1.5-flash"),
        ),
        AssistantProvider(
            "Groq", "openai/gpt-oss-20b", AssistantApi.OPENAI, "https://api.groq.com/openai/v1",
            listOf("qwen/qwen3.8-27b", "openai/gpt-oss-20b", "openai/gpt-oss-120b"),
        ),
        AssistantProvider("OpenRouter", "openai/gpt-4o-mini", AssistantApi.OPENAI, "https://openrouter.ai/api/v1", listOf("openai/gpt-4o-mini", "google/gemini-2.0-flash-001")),
        AssistantProvider("DeepSeek", "deepseek-chat", AssistantApi.OPENAI, "https://api.deepseek.com/v1"),
        AssistantProvider("Mistral", "mistral-small-latest", AssistantApi.OPENAI, "https://api.mistral.ai/v1", listOf("mistral-small-latest", "open-mistral-nemo")),
        AssistantProvider("xAI", "grok-2-latest", AssistantApi.OPENAI, "https://api.x.ai/v1"),
        AssistantProvider(
            "Together", "meta-llama/Llama-3.3-70B-Instruct-Turbo", AssistantApi.OPENAI, "https://api.together.xyz/v1",
            listOf("meta-llama/Llama-3.3-70B-Instruct-Turbo", "meta-llama/Meta-Llama-3.1-8B-Instruct-Turbo"),
        ),
        AssistantProvider("Fireworks", "accounts/fireworks/models/llama-v3p3-70b-instruct", AssistantApi.OPENAI, "https://api.fireworks.ai/inference/v1"),
        AssistantProvider("Cerebras", "llama-3.3-70b", AssistantApi.OPENAI, "https://api.cerebras.ai/v1", listOf("llama3.1-8b", "llama-3.3-70b")),
        AssistantProvider("Perplexity", "sonar", AssistantApi.OPENAI, "https://api.perplexity.ai"),
    )

    fun find(label: String?): AssistantProvider = all.firstOrNull { it.label == label } ?: all.first()
}

/**
 * The assistant's brain and hands: it holds the conversation, sends it to the provider picked in
 * Settings, and carries out the one action each answer asks for (search, open, seek, speed, settings).
 * The provider only ever sees the current video's title, description and transcript, never an account.
 */
class AssistantModel(private val app: AppState) {
    private val _state = MutableStateFlow(AssistantChatState())
    val state: StateFlow<AssistantChatState> = _state.asStateFlow()

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(70, TimeUnit.SECONDS)
            .build()
    }

    private val history = ArrayList<Pair<String, String>>()
    private val found = HashMap<String, Video>()
    private var videoId: String? = null
    private var job: Job? = null

    /** A new video starts a clean conversation; the panel calls this whenever the watched video changes. */
    fun reset(id: String?) {
        if (id == videoId) return
        videoId = id
        job?.cancel()
        history.clear()
        found.clear()
        _state.value = AssistantChatState()
    }

    fun send(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || _state.value.busy) return
        val video = app.watch.state.value.video ?: return
        val provider = AssistantProviders.find(app.graph.settings.current.aiProvider)
        val model = app.graph.settings.current.aiModel.trim().ifBlank { provider.defaultModel }
        val key = app.graph.assistantKeys.load()
        _state.value = _state.value.copy(
            messages = _state.value.messages + AssistantMessage(true, text),
            busy = true,
            error = null,
        )
        job = app.scope.launch {
            try {
                answer(video, provider, model, key, text)
            } catch (e: AssistantFailure) {
                fail(e.message ?: "Could not reach your AI provider.")
            } catch (e: Exception) {
                fail(e.message ?: "Could not reach your AI provider.")
            }
        }
    }

    fun stop() {
        job?.cancel()
        _state.value = _state.value.copy(busy = false)
    }

    private suspend fun answer(video: Video, provider: AssistantProvider, model: String, key: String?, question: String) {
        if (key.isNullOrBlank()) throw AssistantFailure("Add your API key in Settings > AI assistant.")
        app.watch.wantTranscript()
        val transcript = waitForTranscript()
        if (transcript.isEmpty() && asksAboutVideo(question)) {
            finish("no transcript for this video")
            return
        }
        history += "user" to question
        repeat(3) {
            val system = systemPrompt(video, transcript)
            val raw = call(provider, model, key, system, history)
            val step = parseStep(raw)
            val action = step.second
            if (action == null) {
                finish(step.first.ifBlank { "Done." })
                return
            }
            history += "assistant" to raw
            val result = perform(action)
            history += "user" to "Action result: $result"
        }
        finish("I couldn't finish that. Try asking again, a little more simply.")
    }

    private fun finish(reply: String) {
        history += "assistant" to reply
        if (history.size > 16) history.subList(0, history.size - 16).clear()
        _state.value = _state.value.copy(
            messages = _state.value.messages + AssistantMessage(false, reply),
            busy = false,
        )
    }

    private fun fail(message: String) {
        _state.value = _state.value.copy(busy = false, error = message)
    }

    private fun systemPrompt(video: Video, transcript: String): String = buildString {
        appendLine("You are Pluto's assistant, built into an Android video app. Be warm, concise and useful. You can browse Pluto and control the player for the person through one action at a time.")
        appendLine("Current video: ${video.title}")
        appendLine("Video id: ${video.id}")
        video.channel?.name?.let { appendLine("Channel: $it") }
        appendLine("Duration: ${clock((video.durationSec ?: 0) * 1000L)}")
        appendLine("Playback position: ${clock(app.connection.position())}")
        appendLine("Reply with ONLY one JSON object, no markdown fences:")
        appendLine("""{"reply":"what to show the person","action":null}""")
        appendLine("or, when you need to do something first:")
        appendLine("""{"reply":"","action":{"tool":"search","query":"..."}}""")
        appendLine(
            "Tools: search {query}; open_video {id}; seek_to {seconds}; play {}; pause {}; set_speed {speed}; " +
                "open_settings {section: APPEARANCE, PLAYBACK, QUALITY, COMMUNITY, LANGUAGE, DOWNLOADS, PRIVACY, NOTIFICATIONS, ABOUT}; " +
                "find_in_transcript {query}.",
        )
        appendLine("After an action you will get its result and can answer or take one more action.")
        appendLine("If the video has no transcript and the person asks what is said or shown in it, reply exactly \"no transcript for this video\" and no action. Never invent transcript content.")
        appendLine("Use timestamps like 1:23 when pointing at a moment. Keep replies short enough for a phone.")
        val page = app.watch.state.value.page
        page?.description?.takeIf { it.isNotBlank() }?.let { appendLine("Description: ${it.take(1200)}") }
        page?.chapters?.takeIf { it.isNotEmpty() }?.let { chapters ->
            appendLine("Chapters: " + chapters.take(30).joinToString("; ") { "${clock(it.startMs)} ${it.title}" })
        }
        if (transcript.isNotEmpty()) appendLine("Transcript:\n$transcript") else appendLine("Transcript: none available.")
    }

    private suspend fun call(provider: AssistantProvider, model: String, key: String, system: String, messages: List<Pair<String, String>>): String = withContext(Dispatchers.IO) {
        val request = when (provider.api) {
            AssistantApi.OPENAI -> openAiRequest(provider, model, key, system, messages)
            AssistantApi.ANTHROPIC -> anthropicRequest(provider, model, key, system, messages)
            AssistantApi.GEMINI -> geminiRequest(provider, model, key, system, messages)
        }
        http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw AssistantFailure(errorMessage(body, response.code))
            when (provider.api) {
                AssistantApi.OPENAI -> JSONObject(body).optJSONArray("choices")?.optJSONObject(0)
                    ?.optJSONObject("message")?.optString("content").orEmpty()
                AssistantApi.ANTHROPIC -> {
                    val parts = JSONObject(body).optJSONArray("content") ?: JSONArray()
                    buildString {
                        for (i in 0 until parts.length()) {
                            val part = parts.optJSONObject(i) ?: continue
                            if (part.optString("type") == "text") append(part.optString("text"))
                        }
                    }
                }
                AssistantApi.GEMINI -> {
                    val parts = JSONObject(body).optJSONArray("candidates")?.optJSONObject(0)
                        ?.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
                    buildString {
                        for (i in 0 until parts.length()) append(parts.optJSONObject(i)?.optString("text").orEmpty())
                    }
                }
            }.ifBlank { throw AssistantFailure("Your provider returned an empty answer.") }
        }
    }

    private fun openAiRequest(provider: AssistantProvider, model: String, key: String, system: String, messages: List<Pair<String, String>>): Request {
        val all = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        messages.forEach { (role, text) -> all.put(JSONObject().put("role", role).put("content", text)) }
        val body = JSONObject().put("model", model).put("messages", all).put("temperature", 0.4).put("max_tokens", 700).toString()
        return Request.Builder()
            .url("${provider.baseUrl}/chat/completions")
            .header("Authorization", "Bearer $key")
            .header("Content-Type", "application/json")
            .post(body.toRequestBody(JSON))
            .build()
    }

    private fun anthropicRequest(provider: AssistantProvider, model: String, key: String, system: String, messages: List<Pair<String, String>>): Request {
        val all = JSONArray()
        messages.forEach { (role, text) -> all.put(JSONObject().put("role", role).put("content", text)) }
        val body = JSONObject().put("model", model).put("max_tokens", 1024).put("system", system).put("messages", all).toString()
        return Request.Builder()
            .url("${provider.baseUrl}/messages")
            .header("x-api-key", key)
            .header("anthropic-version", "2023-06-01")
            .header("Content-Type", "application/json")
            .post(body.toRequestBody(JSON))
            .build()
    }

    private fun geminiRequest(provider: AssistantProvider, model: String, key: String, system: String, messages: List<Pair<String, String>>): Request {
        val all = JSONArray()
        messages.forEach { (role, text) ->
            all.put(JSONObject().put("role", if (role == "assistant") "model" else "user").put("parts", JSONArray().put(JSONObject().put("text", text))))
        }
        val body = JSONObject()
            .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            .put("contents", all)
            .toString()
        val encodedModel = URLEncoder.encode(model, "UTF-8")
        val encodedKey = URLEncoder.encode(key, "UTF-8")
        return Request.Builder()
            .url("${provider.baseUrl}/models/$encodedModel:generateContent?key=$encodedKey")
            .header("Content-Type", "application/json")
            .post(body.toRequestBody(JSON))
            .build()
    }

    private fun parseStep(raw: String): Pair<String, JSONObject?> {
        val cleaned = raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        val objectText = if (start >= 0 && end > start) cleaned.substring(start, end + 1) else cleaned
        val obj = runCatching { JSONObject(objectText) }.getOrNull() ?: return cleaned to null
        val reply = obj.optString("reply").ifBlank { obj.optString("message") }
        val action = obj.optJSONObject("action") ?: obj.optJSONObject("tool_call")
        return reply to action
    }

    private suspend fun perform(action: JSONObject): String {
        val tool = action.optString("tool").ifBlank { action.optString("name") }
        return when (tool) {
            "search" -> search(action.optString("query"))
            "open_video" -> openVideo(action.optString("id"))
            "seek_to" -> {
                val seconds = action.optDouble("seconds", -1.0)
                if (seconds < 0) "No valid time." else {
                    app.connection.seekTo((seconds * 1000).toLong())
                    "Seeked to ${clock((seconds * 1000).toLong())}."
                }
            }
            "play" -> { app.connection.play(); "Playing." }
            "pause" -> { app.connection.pause(); "Paused." }
            "set_speed" -> {
                val speed = action.optDouble("speed", 1.0).toFloat().coerceIn(0.25f, 2f)
                app.connection.setUserSpeed(speed)
                "Speed set to ${speed}x."
            }
            "open_settings" -> {
                val section = action.optString("section").uppercase()
                app.navigate(SettingsSectionRoute(section))
                "Opened Settings > ${section.lowercase().replaceFirstChar { it.uppercase() }}."
            }
            "find_in_transcript" -> findInTranscript(action.optString("query"))
            else -> "Unknown tool: $tool"
        }
    }

    private suspend fun search(query: String): String {
        if (query.isBlank()) return "No search words."
        val page = app.graph.yt.search(query)
        val videos = page.feed.shelves.flatMap { it.items }.filterIsInstance<Video>().distinctBy { it.id }.take(8)
        if (videos.isEmpty()) return "No videos found for $query."
        videos.forEach { found[it.id] = it }
        return videos.joinToString("\n") { v ->
            "${v.id} | ${v.title} | ${v.channel?.name ?: "Unknown channel"} | ${v.durationSec?.let { clock(it * 1000L) } ?: ""}"
        }
    }

    private fun openVideo(id: String): String {
        val video = found[id] ?: return "No video with that id. Search first."
        app.openVideo(video)
        return "Opened ${video.title}."
    }

    private suspend fun waitForTranscript(): String {
        val current = app.watch.captions.value
        if (current.transcriptCues == null && !current.transcriptFailed) {
            withTimeoutOrNull(8_000) {
                app.watch.captions.first { it.transcriptCues != null || it.transcriptFailed }
            }
        }
        val cues = app.watch.captions.value.transcriptCues ?: return ""
        val text = buildString {
            cues.forEach { cue ->
                val line = "${clock(cue.startMs)} ${cue.text.replace('\n', ' ').trim()}"
                if (length + line.length > 6_000) {
                    appendLine("(Transcript shortened to fit the request. Ask about a specific moment.)")
                    return@buildString
                }
                appendLine(line)
            }
        }
        return text.trim()
    }

    private fun findInTranscript(query: String): String {
        if (query.isBlank()) return "No search words."
        val cues = app.watch.captions.value.transcriptCues ?: return "no transcript for this video"
        val hits = cues.filter { it.text.contains(query, ignoreCase = true) }.take(8)
        if (hits.isEmpty()) return "Nothing in the transcript matches $query."
        return hits.joinToString("\n") { "${clock(it.startMs)} ${it.text.trim()}" }
    }

    private fun asksAboutVideo(text: String): Boolean {
        val t = text.lowercase()
        return listOf("transcript", "say", "said", "says", "summar", "explain", "mention", "quote", "moment", "what happens", "video about", "chapter", "topic").any { it in t }
    }

    private fun errorMessage(body: String, code: Int): String {
        runCatching { JSONObject(body).optJSONObject("error")?.optString("message") }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return it }
        return "Your AI provider refused the request ($code)."
    }

    private fun clock(ms: Long): String {
        val total = (ms / 1000).coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    private class AssistantFailure(message: String) : Exception(message)

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
