package com.nb.downloader.network

import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

enum class RedirectErrorType {
    TOO_MANY_REDIRECTS,
    REDIRECT_LOOP,
    MISSING_LOCATION,
    INVALID_REDIRECT_URL,
    INSECURE_REDIRECT,
    TIMEOUT,
    SSL_ERROR,
    UNREACHABLE,
    NETWORK_ERROR
}

sealed class SafeHttpOutcome {
    data class Success(
        val response: Response,
        val finalUrl: String,
        val redirectCount: Int,
        val redirectHistory: List<String>
    ) : SafeHttpOutcome()

    data class Failure(
        val errorType: RedirectErrorType,
        val message: String,
        val lastUrl: String
    ) : SafeHttpOutcome()
}

class SafeRedirectResolver(
    private val rawClient: OkHttpClient = defaultNoRedirectClient(),
    private val maxHops: Int = MAX_REDIRECT_HOPS,
    private val allowCleartextHttp: Boolean = false
) {
    companion object {
        const val MAX_REDIRECT_HOPS = 10
        const val DEFAULT_USER_AGENT = "NBDownloader/1.0 (Android)"

        val REDIRECT_STATUS_CODES: Set<Int> = setOf(301, 302, 303, 307, 308)

        fun defaultNoRedirectClient(
            connectTimeoutSec: Long = 20L,
            readTimeoutSec: Long = 30L
        ): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(connectTimeoutSec, TimeUnit.SECONDS)
            .readTimeout(readTimeoutSec, TimeUnit.SECONDS)
            // Disable automatic redirects so every hop is validated explicitly.
            // Default SSLSocketFactory & HostnameVerifier remain untouched.
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        fun isSameOrigin(firstUrl: String, secondUrl: String): Boolean {
            val a = firstUrl.toHttpUrlOrNull() ?: return false
            val b = secondUrl.toHttpUrlOrNull() ?: return false
            return a.scheme.equals(b.scheme, ignoreCase = true) &&
                a.host.equals(b.host, ignoreCase = true) &&
                a.port == b.port
        }

        fun resolveRedirectUrl(baseUrl: String, locationHeader: String): String? {
            val trimmed = locationHeader.trim()
            if (trimmed.isEmpty()) return null

            val baseHttpUrl = baseUrl.toHttpUrlOrNull()
            if (baseHttpUrl != null) {
                val resolved = baseHttpUrl.resolve(trimmed)
                if (resolved != null) return resolved.toString()
            }

            return runCatching {
                URI(baseUrl).resolve(trimmed).toString()
            }.getOrNull()?.takeIf { it.toHttpUrlOrNull() != null }
        }

        fun stripSensitiveHeadersForCrossOrigin(
            headers: Headers,
            previousUrl: String,
            nextUrl: String
        ): Headers {
            if (isSameOrigin(previousUrl, nextUrl)) return headers
            return headers.newBuilder()
                .removeAll("Authorization")
                .removeAll("Cookie")
                .removeAll("Proxy-Authorization")
                .build()
        }
    }

    /**
     * Executes an HTTP request while safely following 301, 302, 303, 307, and 308 redirects.
     * Caller owns and must close [SafeHttpOutcome.Success.response].
     */
    fun executeWithRedirects(
        initialUrl: String,
        initialMethod: String = "GET",
        initialHeaders: Map<String, String> = emptyMap(),
        onRedirect: (hop: Int, statusCode: Int, targetUrl: String) -> Unit = { _, _, _ -> },
        onHopValidated: (nextUrl: String) -> String? = { null }
    ): SafeHttpOutcome {
        var currentUrl = initialUrl.trim()
        var currentMethod = initialMethod.uppercase(Locale.US)
        var currentHeaders = Headers.Builder().apply {
            add("User-Agent", DEFAULT_USER_AGENT)
            add("Accept", "*/*")
            initialHeaders.forEach { (k, v) -> set(k, v) }
        }.build()

        val visited = linkedSetOf(normalizeForLoopCheck(currentUrl))
        val history = mutableListOf(currentUrl)
        var hops = 0

        while (true) {
            val parsedUrl: HttpUrl = currentUrl.toHttpUrlOrNull()
                ?: return SafeHttpOutcome.Failure(
                    errorType = RedirectErrorType.INVALID_REDIRECT_URL,
                    message = "Invalid URL format encountered while resolving link.",
                    lastUrl = currentUrl
                )

            if (!allowCleartextHttp && !parsedUrl.isHttps) {
                return SafeHttpOutcome.Failure(
                    errorType = RedirectErrorType.INSECURE_REDIRECT,
                    message = "Redirect target uses insecure HTTP instead of HTTPS. For your security, NB Downloader only follows HTTPS media links.",
                    lastUrl = currentUrl
                )
            }

            val requestBuilder = Request.Builder()
                .url(parsedUrl)
                .headers(currentHeaders)

            when (currentMethod) {
                "HEAD" -> requestBuilder.head()
                else -> requestBuilder.get()
            }

            val response: Response = try {
                rawClient.newCall(requestBuilder.build()).execute()
            } catch (e: SocketTimeoutException) {
                return SafeHttpOutcome.Failure(
                    errorType = RedirectErrorType.TIMEOUT,
                    message = "The media server timed out while responding. Please try again later.",
                    lastUrl = currentUrl
                )
            } catch (e: SSLException) {
                return SafeHttpOutcome.Failure(
                    errorType = RedirectErrorType.SSL_ERROR,
                    message = "SSL/TLS certificate verification failed for this server. Connection blocked for your security.",
                    lastUrl = currentUrl
                )
            } catch (e: UnknownHostException) {
                return SafeHttpOutcome.Failure(
                    errorType = RedirectErrorType.UNREACHABLE,
                    message = "Unable to reach host '${parsedUrl.host}'. Check your internet connection or verify the link.",
                    lastUrl = currentUrl
                )
            } catch (e: ConnectException) {
                return SafeHttpOutcome.Failure(
                    errorType = RedirectErrorType.UNREACHABLE,
                    message = "Connection refused by '${parsedUrl.host}'. The media source is currently inaccessible.",
                    lastUrl = currentUrl
                )
            } catch (e: IOException) {
                return SafeHttpOutcome.Failure(
                    errorType = RedirectErrorType.NETWORK_ERROR,
                    message = "Network error while contacting server: ${e.message ?: "Connection failed"}",
                    lastUrl = currentUrl
                )
            }

            val statusCode = response.code
            if (statusCode !in REDIRECT_STATUS_CODES) {
                return SafeHttpOutcome.Success(
                    response = response,
                    finalUrl = currentUrl,
                    redirectCount = hops,
                    redirectHistory = history
                )
            }

            val location = response.header("Location")?.trim()
            response.close()

            if (location.isNullOrEmpty()) {
                return SafeHttpOutcome.Failure(
                    errorType = RedirectErrorType.MISSING_LOCATION,
                    message = "Server returned HTTP $statusCode redirect without a destination Location header.",
                    lastUrl = currentUrl
                )
            }

            if (hops >= maxHops) {
                return SafeHttpOutcome.Failure(
                    errorType = RedirectErrorType.TOO_MANY_REDIRECTS,
                    message = "Too many redirects (exceeded maximum of $maxHops hops). This link may be misconfigured or expired.",
                    lastUrl = currentUrl
                )
            }

            val resolvedNext = resolveRedirectUrl(currentUrl, location)
                ?: return SafeHttpOutcome.Failure(
                    errorType = RedirectErrorType.INVALID_REDIRECT_URL,
                    message = "Server returned an invalid redirect Location header after HTTP $statusCode.",
                    lastUrl = currentUrl
                )

            val normalizedNext = normalizeForLoopCheck(resolvedNext)
            if (normalizedNext in visited) {
                return SafeHttpOutcome.Failure(
                    errorType = RedirectErrorType.REDIRECT_LOOP,
                    message = "Redirect loop detected after $hops hop(s). The server keeps redirecting back to a previous URL.",
                    lastUrl = resolvedNext
                )
            }

            val validationRejection = onHopValidated(resolvedNext)
            if (validationRejection != null) {
                return SafeHttpOutcome.Failure(
                    errorType = RedirectErrorType.INVALID_REDIRECT_URL,
                    message = validationRejection,
                    lastUrl = resolvedNext
                )
            }

            // Strip Authorization / Cookie when crossing origins
            currentHeaders = stripSensitiveHeadersForCrossOrigin(
                headers = currentHeaders,
                previousUrl = currentUrl,
                nextUrl = resolvedNext
            )

            // Per RFC 9110: 303 See Other switches to GET; 301/302/307/308 preserve HEAD or GET
            if (statusCode == 303 && currentMethod != "GET") {
                currentMethod = "GET"
            }

            hops += 1
            visited += normalizedNext
            history += resolvedNext
            currentUrl = resolvedNext

            onRedirect(hops, statusCode, resolvedNext)
        }
    }

    private fun normalizeForLoopCheck(url: String): String {
        val parsed = url.toHttpUrlOrNull() ?: return url.trim()
        return parsed.newBuilder().fragment(null).build().toString()
    }
}
