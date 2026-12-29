package com.nuvio.app.core.diagnostics

import io.sentry.Breadcrumb
import io.sentry.Sentry
import io.sentry.SentryLevel
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale

class SentryNetworkBreadcrumbInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!Sentry.isEnabled()) return chain.proceed(request)

        return try {
            val response = chain.proceed(request)
            record(
                url = request.url,
                method = request.method,
                statusCode = response.code,
                error = null,
            )
            response
        } catch (error: IOException) {
            record(
                url = request.url,
                method = request.method,
                statusCode = null,
                error = error,
            )
            throw error
        } catch (error: RuntimeException) {
            record(
                url = request.url,
                method = request.method,
                statusCode = null,
                error = error,
            )
            throw error
        }
    }

    private fun record(
        url: HttpUrl,
        method: String,
        statusCode: Int?,
        error: Throwable?,
    ) {
        Sentry.addBreadcrumb(sentryHttpBreadcrumb(url, method, statusCode, error))
    }
}

/** A breadcrumb with only a normalized host, method, status code and fixed error category. */
internal fun sentryHttpBreadcrumb(
    url: HttpUrl,
    method: String,
    statusCode: Int?,
    error: Throwable?,
): Breadcrumb {
    val breadcrumb = Breadcrumb()
    breadcrumb.setCategory("http.client")
    breadcrumb.setType("http")
    breadcrumb.setLevel(levelFor(statusCode, error))
    breadcrumb.setData("host", normalizeHost(url.host))
    breadcrumb.setData("method", method.uppercase(Locale.ROOT))
    if (statusCode != null) {
        breadcrumb.setData("status_code", statusCode)
    }
    sentryErrorCategory(error)?.let { category ->
        breadcrumb.setData("error_category", category)
    }
    return breadcrumb
}

internal fun levelFor(statusCode: Int?, error: Throwable?): SentryLevel {
    if (error != null) return SentryLevel.ERROR
    val code = statusCode ?: return SentryLevel.INFO
    return when {
        code >= 500 -> SentryLevel.ERROR
        code >= 400 -> SentryLevel.WARNING
        else -> SentryLevel.INFO
    }
}

internal fun sentryErrorCategory(error: Throwable?): String? = when (error) {
    null -> null
    is SocketTimeoutException -> "timeout"
    is UnknownHostException -> "dns"
    is ConnectException -> "connection"
    is IOException -> "io"
    else -> "runtime"
}

internal fun normalizeHost(raw: String): String {
    var host = raw.trim().lowercase(Locale.ROOT)
    if ('@' in host) host = host.substringAfterLast('@')
    host = if (host.startsWith("[")) {
        val end = host.indexOf(']')
        if (end >= 0) host.substring(0, end + 1) else host
    } else {
        host.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
    }
    return host.trimEnd('.')
}
