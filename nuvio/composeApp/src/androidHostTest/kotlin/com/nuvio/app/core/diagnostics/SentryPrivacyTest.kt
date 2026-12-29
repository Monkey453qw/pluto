package com.nuvio.app.core.diagnostics

import io.sentry.Breadcrumb
import io.sentry.SentryEvent
import io.sentry.protocol.SentryException
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SentryPrivacyTest {
    private val secrets = listOf(
        "hunter2",
        "secret-token-1234567890abcdef",
        "private-path",
        "query-value",
        "fragment-value",
        "tt1234567",
        "tmdb-998877",
    )

    @Test
    fun httpBreadcrumbKeepsOnlyHostMethodStatusAndFixedErrorCategory() {
        val url = "https://alice:hunter2@Example.COM:8443/private-path/tt1234567/manifest.json?token=secret-token-1234567890abcdef#fragment-value"
            .toHttpUrl()
        val error = IOException("failed https://alice:hunter2@example.com/private-path?token=secret-token-1234567890abcdef#fragment-value")

        val breadcrumb = sentryHttpBreadcrumb(url, "get", null, error)
        val data = assertNotNull(breadcrumb.data)

        assertEquals("example.com", data["host"])
        assertEquals("GET", data["method"])
        assertEquals(setOf("host", "method", "error_category"), data.keys)
        assertEquals("io", data["error_category"])
        assertNoSecrets(data.toString())
    }

    @Test
    fun finalScrubberRemovesSecretsFromBreadcrumbsExtrasContextsAndExceptions() {
        val event = SentryEvent()
        event.extras = mutableMapOf(
            "url" to "https://alice:hunter2@example.com/private-path/tt1234567?token=secret-token-1234567890abcdef#fragment-value",
            "message" to "raw exception https://alice:hunter2@example.com/private-path?token=secret-token-1234567890abcdef",
            "device_tmdb_id" to "tmdb-998877",
            "safe" to "just a plain value",
        )
        event.contexts["media"] = mapOf(
            "path" to "/private-path/tt1234567",
            "query" to "token=secret-token-1234567890abcdef",
            "model" to "Pixel 9",
        )
        val exception = SentryException()
        exception.type = "java.lang.IllegalStateException"
        exception.value = "raw exception https://alice:hunter2@example.com/private-path/tt1234567?token=secret-token-1234567890abcdef#fragment-value"
        event.exceptions = listOf(exception)

        val breadcrumb = Breadcrumb().apply {
            setCategory("http.client")
            setType("http")
            setMessage("GET https://alice:hunter2@example.com/private-path/tt1234567?token=secret-token-1234567890abcdef")
            setData("host", "alice:hunter2@Example.COM")
            setData("path", "/private-path/tt1234567")
            setData("query", "token=secret-token-1234567890abcdef")
            setData("error_message", "raw exception https://alice:hunter2@example.com/private-path?token=secret-token-1234567890abcdef")
        }
        event.addBreadcrumb(breadcrumb)

        SentryPrivacyScrubber.scrub(event)

        val serialized = serializedEvent(event)
        assertNoSecrets(serialized)
        assertTrue(serialized.contains("example.com"))
        assertTrue(serialized.contains("just a plain value"))
        assertEquals("IllegalStateException: [redacted]", exception.value)
        val recipe = assertNotNull(event.breadcrumbs?.firstOrNull())
        assertEquals("example.com", recipe.data?.get("host"))
        assertEquals(setOf("host"), recipe.data?.keys)
    }

    private fun assertNoSecrets(text: String) {
        secrets.forEach { secret ->
            assertFalse(text.contains(secret), "event contained secret: $secret")
        }
    }

    private fun serializedEvent(event: SentryEvent): String = buildString {
        append(event.request).append('\n')
        append(event.user).append('\n')
        append(event.message?.formatted).append('\n')
        append(event.message?.message).append('\n')
        event.exceptions?.forEach { exception ->
            append(exception.type).append('\n').append(exception.value).append('\n')
        }
        event.breadcrumbs?.forEach { crumb ->
            append(crumb.message).append('\n').append(crumb.data).append('\n')
        }
        append(event.extras).append('\n')
        append(event.contexts).append('\n')
        append(event.tags).append('\n')
    }
}
