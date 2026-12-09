package com.nb.downloader

import com.nb.downloader.data.local.StreamType
import com.nb.downloader.network.LinkDetectionResult
import com.nb.downloader.network.LinkInspectionProgress
import com.nb.downloader.network.RedirectErrorType
import com.nb.downloader.network.SafeHttpOutcome
import com.nb.downloader.network.SafeRedirectResolver
import com.nb.downloader.network.VideoLinkDetector
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import okhttp3.Headers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

class LinkInspectionRedirectTest {

    private lateinit var primaryServer: HttpServer
    private lateinit var secondaryServer: HttpServer
    private var primaryPort: Int = 0
    private var secondaryPort: Int = 0

    private val receivedHeadersByPath = ConcurrentHashMap<String, Map<String, String>>()

    @Before
    fun setUp() {
        receivedHeadersByPath.clear()

        primaryServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = Executors.newCachedThreadPool()
            configurePrimaryRoutes(this)
            start()
        }
        primaryPort = primaryServer.address.port

        secondaryServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = Executors.newCachedThreadPool()
            configureSecondaryRoutes(this)
            start()
        }
        secondaryPort = secondaryServer.address.port
    }

    @After
    fun tearDown() {
        primaryServer.stop(0)
        secondaryServer.stop(0)
    }

    private fun basePrimaryUrl(path: String): String = "http://127.0.0.1:$primaryPort$path"
    private fun baseSecondaryUrl(path: String): String = "http://127.0.0.1:$secondaryPort$path"

    private fun testDetector(
        allowCleartext: Boolean = true,
        maxRedirects: Int = SafeRedirectResolver.MAX_REDIRECT_HOPS
    ): VideoLinkDetector = VideoLinkDetector(
        allowCleartextHttp = allowCleartext,
        maxRedirects = maxRedirects
    )

    private fun configurePrimaryRoutes(server: HttpServer) {
        // 1. Normal direct MP4 endpoint
        server.createContext("/direct/sample.mp4") { exchange ->
            recordHeaders("primary:/direct/sample.mp4", exchange)
            serveMp4(
                exchange = exchange,
                fileSize = 2_097_152L,
                contentDisposition = """attachment; filename="authorized_demo_clip.mp4""""
            )
        }

        // 2. Single-hop redirects for 301, 302, 303, 307, 308
        for (code in listOf(301, 302, 303, 307, 308)) {
            server.createContext("/redirect/$code") { exchange ->
                recordHeaders("primary:/redirect/$code", exchange)
                sendRedirect(exchange, code, "/direct/sample.mp4")
            }
        }

        // 3. Multi-hop relative redirect chain: /chain/start -> 301 ../mid/step2 -> 302 ./final_video.mp4
        server.createContext("/chain/start") { exchange ->
            sendRedirect(exchange, 301, "mid/step2")
        }
        server.createContext("/chain/mid/step2") { exchange ->
            sendRedirect(exchange, 302, "../../direct/sample.mp4")
        }

        // 4. Redirect loop: /loop/a -> /loop/b -> /loop/a
        server.createContext("/loop/a") { exchange ->
            sendRedirect(exchange, 301, "/loop/b")
        }
        server.createContext("/loop/b") { exchange ->
            sendRedirect(exchange, 302, "/loop/a")
        }

        // 5. Redirect chain exceeding 10 hops (12 hops)
        server.createContext("/deep/") { exchange ->
            val path = exchange.requestURI.path
            val step = path.substringAfter("/deep/").toIntOrNull() ?: 0
            if (step < 12) {
                sendRedirect(exchange, 302, "/deep/${step + 1}")
            } else {
                serveMp4(exchange, fileSize = 512_000L)
            }
        }

        // 6. Same-origin redirect preserving headers
        server.createContext("/same-origin-auth") { exchange ->
            recordHeaders("primary:/same-origin-auth", exchange)
            sendRedirect(exchange, 302, "/same-origin-target.mp4")
        }
        server.createContext("/same-origin-target.mp4") { exchange ->
            recordHeaders("primary:/same-origin-target.mp4", exchange)
            serveMp4(exchange, fileSize = 1_024_000L)
        }

        // 7. Cross-origin redirect to secondary server (different port = different origin)
        server.createContext("/cross-origin-auth") { exchange ->
            recordHeaders("primary:/cross-origin-auth", exchange)
            sendRedirect(exchange, 302, baseSecondaryUrl("/cross-target.mp4"))
        }

        // 8. HEAD returns 405 Method Not Allowed; GET with Range returns 206 Partial Content
        server.createContext("/no-head/video.mp4") { exchange ->
            if (exchange.requestMethod.equals("HEAD", ignoreCase = true)) {
                exchange.sendResponseHeaders(405, -1)
                exchange.close()
                return@createContext
            }
            val rangeHeader = exchange.requestHeaders.getFirst("Range")
            if (rangeHeader != null && rangeHeader.startsWith("bytes=0-1")) {
                val payload = byteArrayOf(0x00, 0x00)
                exchange.responseHeaders.add("Content-Type", "video/mp4")
                exchange.responseHeaders.add("Accept-Ranges", "bytes")
                exchange.responseHeaders.add("Content-Range", "bytes 0-1/4194304")
                exchange.responseHeaders.add("Content-Disposition", """inline; filename="range_fallback.mp4"""")
                exchange.sendResponseHeaders(206, payload.size.toLong())
                exchange.responseBody.use { it.write(payload) }
            } else {
                serveMp4(exchange, fileSize = 4_194_304L)
            }
        }

        // 9. Webpage disguised with .mp4 suffix (returns text/html)
        server.createContext("/webpage/fake_video.mp4") { exchange ->
            val html = "<html><body><h1>Video Landing Page</h1></body></html>".toByteArray()
            exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
            if (exchange.requestMethod.equals("HEAD", ignoreCase = true)) {
                exchange.responseHeaders.add("Content-Length", html.size.toString())
                exchange.sendResponseHeaders(200, -1)
                exchange.close()
            } else {
                exchange.sendResponseHeaders(200, html.size.toLong())
                exchange.responseBody.use { it.write(html) }
            }
        }

        // 10. Restricted (401 / 403), Not Found (404), Expired (410)
        server.createContext("/restricted/401") { exchange ->
            exchange.sendResponseHeaders(401, -1)
            exchange.close()
        }
        server.createContext("/restricted/403") { exchange ->
            exchange.sendResponseHeaders(403, -1)
            exchange.close()
        }
        server.createContext("/expired/410") { exchange ->
            exchange.sendResponseHeaders(410, -1)
            exchange.close()
        }
        server.createContext("/missing/404") { exchange ->
            exchange.sendResponseHeaders(404, -1)
            exchange.close()
        }

        // 11. Redirect without Location header
        server.createContext("/broken-redirect") { exchange ->
            exchange.sendResponseHeaders(301, -1)
            exchange.close()
        }
    }

    private fun configureSecondaryRoutes(server: HttpServer) {
        server.createContext("/cross-target.mp4") { exchange ->
            recordHeaders("secondary:/cross-target.mp4", exchange)
            serveMp4(exchange, fileSize = 3_145_728L)
        }
    }

    private fun sendRedirect(exchange: HttpExchange, statusCode: Int, location: String) {
        exchange.responseHeaders.add("Location", location)
        exchange.sendResponseHeaders(statusCode, -1)
        exchange.close()
    }

    private fun serveMp4(
        exchange: HttpExchange,
        fileSize: Long,
        contentDisposition: String? = null
    ) {
        exchange.responseHeaders.add("Content-Type", "video/mp4")
        exchange.responseHeaders.add("Accept-Ranges", "bytes")
        if (contentDisposition != null) {
            exchange.responseHeaders.add("Content-Disposition", contentDisposition)
        }
        if (exchange.requestMethod.equals("HEAD", ignoreCase = true)) {
            exchange.responseHeaders.add("Content-Length", fileSize.toString())
            exchange.sendResponseHeaders(200, -1)
            exchange.close()
        } else {
            val sampleBytes = ByteArray(16) { 0x1A }
            exchange.sendResponseHeaders(200, sampleBytes.size.toLong())
            exchange.responseBody.use { it.write(sampleBytes) }
        }
    }

    private fun recordHeaders(key: String, exchange: HttpExchange) {
        val snapshot = mutableMapOf<String, String>()
        exchange.requestHeaders.forEach { (name, values) ->
            snapshot[name.lowercase()] = values.joinToString(", ")
        }
        receivedHeadersByPath[key] = snapshot
    }

    @Test
    fun `direct MP4 URL continues to inspect cleanly with zero redirects`() = runBlocking {
        val events = mutableListOf<LinkInspectionProgress>()
        val result = testDetector().detectLink(basePrimaryUrl("/direct/sample.mp4")) { events += it }

        assertTrue("Expected Supported but got $result", result is LinkDetectionResult.Supported)
        val info = (result as LinkDetectionResult.Supported).info
        assertEquals(StreamType.DIRECT_MP4, info.streamType)
        assertEquals("video/mp4", info.mimeType)
        assertEquals("authorized_demo_clip.mp4", info.suggestedFileName)
        assertEquals(0, info.redirectCount)
        assertTrue(info.supportsRange)
        assertEquals(2_097_152L, info.qualities.first().estimatedSizeBytes)
        assertEquals(1, events.count { it is LinkInspectionProgress.CheckingLink })
        assertEquals(0, events.count { it is LinkInspectionProgress.FollowingRedirect })
    }

    @Test
    fun `HTTP 301 redirect is followed and resolves to direct MP4`() = runBlocking {
        assertRedirectStatusSupported(301)
    }

    @Test
    fun `HTTP 302 redirect is followed and resolves to direct MP4`() = runBlocking {
        assertRedirectStatusSupported(302)
    }

    @Test
    fun `HTTP 303 redirect switches to GET and resolves to direct MP4`() = runBlocking {
        assertRedirectStatusSupported(303)
    }

    @Test
    fun `HTTP 307 redirect is followed and resolves to direct MP4`() = runBlocking {
        assertRedirectStatusSupported(307)
    }

    @Test
    fun `HTTP 308 redirect is followed and resolves to direct MP4`() = runBlocking {
        assertRedirectStatusSupported(308)
    }

    private suspend fun assertRedirectStatusSupported(statusCode: Int) {
        val progressEvents = mutableListOf<LinkInspectionProgress>()
        val result = testDetector().detectLink(basePrimaryUrl("/redirect/$statusCode")) {
            progressEvents += it
        }

        assertTrue("Expected Supported for HTTP $statusCode but got $result", result is LinkDetectionResult.Supported)
        val info = (result as LinkDetectionResult.Supported).info
        assertEquals(basePrimaryUrl("/direct/sample.mp4"), info.resolvedUrl)
        assertEquals(1, info.redirectCount)
        assertEquals("video/mp4", info.mimeType)
        assertEquals("authorized_demo_clip.mp4", info.suggestedFileName)

        val redirectEvent = progressEvents.filterIsInstance<LinkInspectionProgress.FollowingRedirect>().firstOrNull()
        assertTrue("Expected FollowingRedirect progress event for HTTP $statusCode", redirectEvent != null)
        assertEquals(statusCode, redirectEvent?.statusCode)
        assertEquals(1, redirectEvent?.hop)
    }

    @Test
    fun `relative redirect Location headers resolve accurately across multiple hops`() = runBlocking {
        val hops = mutableListOf<LinkInspectionProgress.FollowingRedirect>()
        val result = testDetector().detectLink(basePrimaryUrl("/chain/start")) { event ->
            if (event is LinkInspectionProgress.FollowingRedirect) hops += event
        }

        assertTrue("Expected Supported but got $result", result is LinkDetectionResult.Supported)
        val info = (result as LinkDetectionResult.Supported).info
        assertEquals(2, info.redirectCount)
        assertEquals(basePrimaryUrl("/direct/sample.mp4"), info.resolvedUrl)
        assertEquals(listOf(301, 302), hops.map { it.statusCode })
    }

    @Test
    fun `redirect loops are detected and reported safely`() = runBlocking {
        val result = testDetector().detectLink(basePrimaryUrl("/loop/a"))
        assertTrue("Expected Error for redirect loop, got $result", result is LinkDetectionResult.Error)
        val err = result as LinkDetectionResult.Error
        assertEquals("Redirect Loop Detected", err.title)
    }

    @Test
    fun `redirect chains exceeding 10 hops are terminated`() = runBlocking {
        val result = testDetector().detectLink(basePrimaryUrl("/deep/0"))
        assertTrue("Expected Error for >10 hops, got $result", result is LinkDetectionResult.Error)
        val err = result as LinkDetectionResult.Error
        assertEquals("Too Many Redirects", err.title)
    }

    @Test
    fun `Authorization and Cookie headers are stripped across origins but preserved on same origin`() {
        val resolver = SafeRedirectResolver(allowCleartextHttp = true)
        val sensitiveHeaders = mapOf(
            "Authorization" to "Bearer secret-token-123",
            "Cookie" to "session=abc987"
        )

        // Same-origin redirect preserves Authorization & Cookie
        val sameOriginOutcome = resolver.executeWithRedirects(
            initialUrl = basePrimaryUrl("/same-origin-auth"),
            initialMethod = "HEAD",
            initialHeaders = sensitiveHeaders
        )
        assertTrue(sameOriginOutcome is SafeHttpOutcome.Success)
        (sameOriginOutcome as SafeHttpOutcome.Success).response.close()
        val sameOriginTargetHeaders = receivedHeadersByPath["primary:/same-origin-target.mp4"].orEmpty()
        assertEquals("Bearer secret-token-123", sameOriginTargetHeaders["authorization"])
        assertEquals("session=abc987", sameOriginTargetHeaders["cookie"])

        // Cross-origin redirect MUST strip Authorization & Cookie
        val crossOriginOutcome = resolver.executeWithRedirects(
            initialUrl = basePrimaryUrl("/cross-origin-auth"),
            initialMethod = "HEAD",
            initialHeaders = sensitiveHeaders
        )
        assertTrue(crossOriginOutcome is SafeHttpOutcome.Success)
        (crossOriginOutcome as SafeHttpOutcome.Success).response.close()
        val crossTargetHeaders = receivedHeadersByPath["secondary:/cross-target.mp4"].orEmpty()
        assertNull("Authorization header leaked across origins!", crossTargetHeaders["authorization"])
        assertNull("Cookie header leaked across origins!", crossTargetHeaders["cookie"])
    }

    @Test
    fun `HEAD 405 falls back to GET with Range bytes 0-1 and reads Content-Range and Content-Disposition`() = runBlocking {
        val result = testDetector().detectLink(basePrimaryUrl("/no-head/video.mp4"))
        assertTrue("Expected Supported after Range GET fallback, got $result", result is LinkDetectionResult.Supported)
        val info = (result as LinkDetectionResult.Supported).info
        assertEquals("range_fallback.mp4", info.suggestedFileName)
        assertEquals(4_194_304L, info.qualities.first().estimatedSizeBytes)
        assertTrue(info.supportsRange)
    }

    @Test
    fun `webpage returning text html is never treated as a direct video even with mp4 path`() = runBlocking {
        val result = testDetector().detectLink(basePrimaryUrl("/webpage/fake_video.mp4"))
        assertTrue("Expected Unsupported for text/html page, got $result", result is LinkDetectionResult.Unsupported)
        val unsupported = result as LinkDetectionResult.Unsupported
        assertTrue(unsupported.reason.contains("webpage", ignoreCase = true))
    }

    @Test
    fun `401 and 403 return AccessRestricted and 410 returns Link Expired`() = runBlocking {
        val r401 = testDetector().detectLink(basePrimaryUrl("/restricted/401"))
        assertTrue("Expected AccessRestricted for 401, got $r401", r401 is LinkDetectionResult.AccessRestricted)

        val r403 = testDetector().detectLink(basePrimaryUrl("/restricted/403"))
        assertTrue("Expected AccessRestricted for 403, got $r403", r403 is LinkDetectionResult.AccessRestricted)

        val r410 = testDetector().detectLink(basePrimaryUrl("/expired/410"))
        assertTrue("Expected Error for 410, got $r410", r410 is LinkDetectionResult.Error)
        assertEquals("Link Expired", (r410 as LinkDetectionResult.Error).title)

        val r404 = testDetector().detectLink(basePrimaryUrl("/missing/404"))
        assertTrue("Expected Error for 404, got $r404", r404 is LinkDetectionResult.Error)
        assertEquals("Source Not Found", (r404 as LinkDetectionResult.Error).title)
    }

    @Test
    fun `missing Location header on 301 returns clear Invalid Redirect Response error`() = runBlocking {
        val result = testDetector().detectLink(basePrimaryUrl("/broken-redirect"))
        assertTrue("Expected Error for missing Location, got $result", result is LinkDetectionResult.Error)
        assertEquals("Invalid Redirect Response", (result as LinkDetectionResult.Error).title)
    }

    @Test
    fun `production default blocks cleartext HTTP and cross-origin helper strips headers`() = runBlocking {
        val prodDetector = VideoLinkDetector() // allowCleartextHttp = false by default
        val result = prodDetector.detectLink("http://example.com/video.mp4")
        assertTrue("Expected Unsupported for cleartext HTTP in production mode", result is LinkDetectionResult.Unsupported)

        val resolver = SafeRedirectResolver(allowCleartextHttp = false)
        val outcome = resolver.executeWithRedirects("http://example.com/video.mp4")
        assertTrue(outcome is SafeHttpOutcome.Failure)
        assertEquals(RedirectErrorType.INSECURE_REDIRECT, (outcome as SafeHttpOutcome.Failure).errorType)

        assertTrue(SafeRedirectResolver.isSameOrigin("https://cdn.example.com/a", "https://cdn.example.com:443/b"))
        assertFalse(SafeRedirectResolver.isSameOrigin("https://cdn.example.com/a", "https://other.example.com/b"))

        val headers = Headers.Builder()
            .add("Authorization", "Bearer tok")
            .add("Cookie", "sid=1")
            .add("User-Agent", "NBDownloader/1.0")
            .build()
        val stripped = SafeRedirectResolver.stripSensitiveHeadersForCrossOrigin(
            headers = headers,
            previousUrl = "https://a.example.com/1",
            nextUrl = "https://b.example.com/2"
        )
        assertNull(stripped["Authorization"])
        assertNull(stripped["Cookie"])
        assertEquals("NBDownloader/1.0", stripped["User-Agent"])
    }
}
