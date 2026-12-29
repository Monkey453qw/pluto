package com.nuvio.app.core.diagnostics

import io.sentry.Breadcrumb
import io.sentry.SentryEvent
import io.sentry.protocol.SentryException
import java.util.Locale

/** Final privacy pass over every field that can leave the device in a Sentry event. */
internal object SentryPrivacyScrubber {
    private val httpDataKeys = setOf("host", "method", "status_code", "error_category")
    private val errorCategories = setOf("timeout", "dns", "connection", "io", "runtime")
    private val urlRegex = Regex("""(?i)\b(https?|stremio)://(?:[^\s/@]+@)?([^/\s?#:]+)(?::\d+)?[^\s]*""")
    private val userInfoRegex = Regex("""\b[^\s/@:]+:[^\s/@]+@[^\s/]+""")
    private val queryOrFragmentRegex = Regex("""[?#][^\s]*""")
    private val emailRegex = Regex("""\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b""")
    private val mediaIdRegex = Regex("""(?i)\b(tt\d{5,}|tmdb[:/]\d+|imdb[:/]tt\d+|tvdb[:/]\d+|mal[:/]\d+|kitsu[:/]\d+|anilist[:/]\d+)\b""")
    private val tokenRegex = Regex("""[A-Za-z0-9_\-]{24,}""")
    private val windowsPathRegex = Regex("""(?i)(?:[A-Za-z]:\\|file://)[^\s]+""")
    private val unixPathRegex = Regex("""(?<![\w:/.])/(?:[^\s/]+/)*[^\s/]+""")
    private val sensitiveKeyRegex = Regex(
        """(?i)(url|uri|path|query|fragment|token|secret|password|passwd|cookie|auth|header|body|email|credential|session|signature|media|imdb|tmdb|tvdb|trakt|simkl|anilist|kitsu|mal|manifest|stream|episode|file|message|stack|error|exception|id)""",
    )
    private val safeTypeRegex = Regex("""[A-Za-z0-9_$]{1,64}""")

    fun scrub(event: SentryEvent) {
        event.request = null
        event.user = null
        event.breadcrumbs?.forEach(::scrubBreadcrumb)
        event.extras?.let { extras ->
            val sanitized = sanitizeMap(extras)
            extras.clear()
            extras.putAll(sanitized)
        }
        event.contexts?.let { contexts ->
            contexts.keys().toList().forEach { key ->
                val sanitized = sanitizeValue(contexts[key])
                if (sanitized == null) contexts.remove(key) else contexts[key] = sanitized
            }
        }
        event.exceptions?.forEach { exception ->
            exception.value = redactedExceptionMessage(exception)
        }
        event.message?.let { message ->
            val text = message.formatted ?: message.message
            if (text != null) {
                val clean = sanitizeText(text)
                message.formatted = clean
                message.message = clean
            }
        }
        event.tags?.let { tags ->
            val sanitized = tags.entries
                .filterNot { isSensitiveKey(it.key) }
                .associate { it.key to sanitizeText(it.value) }
            tags.clear()
            tags.putAll(sanitized)
        }
    }

    internal fun sanitizeText(raw: String): String {
        var text = raw
        text = urlRegex.replace(text) { match ->
            val scheme = match.groupValues[1].lowercase(Locale.ROOT)
            val host = normalizeHost(match.groupValues[2])
            "$scheme://$host"
        }
        text = userInfoRegex.replace(text, "[redacted]")
        text = queryOrFragmentRegex.replace(text, "")
        text = emailRegex.replace(text, "[redacted]")
        text = mediaIdRegex.replace(text, "[redacted]")
        text = windowsPathRegex.replace(text, "[path]")
        text = unixPathRegex.replace(text, "[path]")
        text = tokenRegex.replace(text, "[redacted]")
        return text
    }

    internal fun sanitizeMap(source: Map<*, *>): MutableMap<String, Any> {
        val result = mutableMapOf<String, Any>()
        source.forEach { (rawKey, rawValue) ->
            val key = rawKey?.toString() ?: return@forEach
            if (isSensitiveKey(key)) return@forEach
            val value = sanitizeValue(rawValue) ?: return@forEach
            result[key] = value
        }
        return result
    }

    private fun sanitizeValue(value: Any?): Any? = when (value) {
        null -> null
        is String -> sanitizeText(value)
        is Number, is Boolean -> value
        is Map<*, *> -> sanitizeMap(value)
        is Iterable<*> -> value.mapNotNull(::sanitizeValue)
        else -> sanitizeText(value.toString())
    }

    private fun scrubBreadcrumb(crumb: Breadcrumb) {
        val isHttp = crumb.type == "http" || crumb.category?.startsWith("http") == true
        if (isHttp) {
            crumb.setMessage(null)
        } else {
            crumb.message?.let { crumb.setMessage(sanitizeText(it)) }
        }
        val data = crumb.data ?: return
        val sanitized = mutableMapOf<String, Any>()
        if (isHttp) {
            httpDataKeys.forEach { key ->
                val raw = data[key] ?: return@forEach
                when (key) {
                    "host" -> sanitized[key] = normalizeHost(raw.toString())
                    "method" -> sanitized[key] = raw.toString().uppercase(Locale.ROOT)
                    "status_code" -> (raw as? Number)?.toInt()?.let { sanitized[key] = it }
                        ?: raw.toString().toIntOrNull()?.let { sanitized[key] = it }
                    "error_category" -> {
                        val category = raw.toString().lowercase(Locale.ROOT)
                        sanitized[key] = if (category in errorCategories) category else "error"
                    }
                }
            }
        } else {
            sanitized.putAll(sanitizeMap(data))
        }
        data.clear()
        data.putAll(sanitized)
    }

    private fun redactedExceptionMessage(exception: SentryException): String {
        val simpleType = exception.type
            ?.substringAfterLast('.')
            ?.takeIf { safeTypeRegex.matches(it) }
        return if (simpleType != null) "$simpleType: [redacted]" else "[redacted]"
    }

    private fun isSensitiveKey(key: String): Boolean = sensitiveKeyRegex.containsMatchIn(key)
}
