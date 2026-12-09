package com.nb.downloader.network

import com.nb.downloader.data.local.StreamType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Response
import java.net.URI
import java.util.Locale

data class VideoQualityOption(
    val label: String,
    val streamUrl: String,
    val width: Int = 0,
    val height: Int = 0,
    val bandwidthBps: Long = 0L,
    val estimatedSizeBytes: Long = -1L,
    val mimeType: String = "video/mp4",
    val streamType: StreamType = StreamType.DIRECT_MP4,
    val supportsRange: Boolean = false
)

data class DetectedVideoInfo(
    val sourceUrl: String,
    val resolvedUrl: String = sourceUrl,
    val title: String,
    val suggestedFileName: String,
    val streamType: StreamType,
    val mimeType: String,
    val durationSeconds: Double = -1.0,
    val supportsRange: Boolean = false,
    val redirectCount: Int = 0,
    val qualities: List<VideoQualityOption>
)

sealed class LinkInspectionProgress {
    data object CheckingLink : LinkInspectionProgress()
    data class FollowingRedirect(
        val hop: Int,
        val maxHops: Int,
        val statusCode: Int,
        val targetHost: String
    ) : LinkInspectionProgress()
}

sealed class LinkDetectionResult {
    data class Supported(val info: DetectedVideoInfo) : LinkDetectionResult()
    data class Unsupported(val reason: String) : LinkDetectionResult()
    data class AccessRestricted(val reason: String) : LinkDetectionResult()
    data class Error(val title: String, val message: String) : LinkDetectionResult()
}

class VideoLinkDetector(
    httpClient: OkHttpClient = SafeRedirectResolver.defaultNoRedirectClient(),
    private val allowCleartextHttp: Boolean = false,
    private val maxRedirects: Int = SafeRedirectResolver.MAX_REDIRECT_HOPS
) {
    private val redirectResolver = SafeRedirectResolver(
        rawClient = httpClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build(),
        maxHops = maxRedirects,
        allowCleartextHttp = allowCleartextHttp
    )

    companion object {
        private val URL_REGEX = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE)

        private val VIDEO_EXTENSIONS = setOf("mp4", "m4v", "webm", "mkv", "mov", "ts")
        private val HLS_EXTENSIONS = setOf("m3u8")

        private val VIDEO_MIME_PREFIXES = listOf("video/")
        private val WEBPAGE_MIMES = setOf(
            "text/html",
            "application/xhtml+xml",
            "application/json",
            "text/xml",
            "application/xml"
        )
        private val HLS_MIMES = listOf(
            "application/vnd.apple.mpegurl",
            "application/x-mpegurl",
            "audio/mpegurl"
        )

        private val PROTECTED_HOSTS = listOf(
            "netflix.com",
            "primevideo.com",
            "disneyplus.com",
            "hotstar.com",
            "hulu.com",
            "max.com",
            "hbomax.com",
            "apple.com/tv",
            "youtube.com",
            "youtu.be",
            "instagram.com",
            "tiktok.com",
            "facebook.com",
            "fb.watch",
            "x.com",
            "twitter.com"
        )

        fun defaultHttpClient(): OkHttpClient = SafeRedirectResolver.defaultNoRedirectClient()

        fun extractUrlFromSharedText(rawText: String?): String? {
            if (rawText.isNullOrBlank()) return null
            return URL_REGEX.find(rawText.trim())?.value?.trimEnd('.', ',', ';', ')')
        }

        fun mapHeightToQualityLabel(height: Int): String = when {
            height >= 2160 -> "2160p"
            height >= 1440 -> "1440p"
            height >= 1080 -> "1080p"
            height >= 720 -> "720p"
            height >= 480 -> "480p"
            height > 0 -> "360p"
            else -> "Original"
        }

        fun resolveRelativeUrl(baseUrl: String, relativeOrAbsolute: String): String {
            val trimmed = relativeOrAbsolute.trim()
            if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                return trimmed
            }
            return SafeRedirectResolver.resolveRedirectUrl(baseUrl, trimmed)
                ?: runCatching { URI(baseUrl).resolve(trimmed).toString() }.getOrDefault(trimmed)
        }
    }

    suspend fun detectLink(
        rawInput: String,
        onProgress: (LinkInspectionProgress) -> Unit = {}
    ): LinkDetectionResult = withContext(Dispatchers.IO) {
        val candidate = extractUrlFromSharedText(rawInput) ?: rawInput.trim()
        if (candidate.isBlank()) {
            return@withContext LinkDetectionResult.Unsupported("Please paste a valid direct video or HLS (.m3u8) URL first.")
        }

        val parsed = candidate.toHttpUrlOrNull()
        if (parsed == null) {
            return@withContext LinkDetectionResult.Unsupported(
                "Invalid link format. Enter a full HTTPS URL pointing to a direct MP4/video file or an authorized HLS (.m3u8) stream."
            )
        }

        if (!allowCleartextHttp && !parsed.isHttps) {
            return@withContext LinkDetectionResult.Unsupported(
                "Insecure HTTP links are blocked for your security. Please provide an HTTPS direct MP4 or authorized HLS (.m3u8) URL."
            )
        }

        if (isProtectedPlatformUrl(candidate, parsed.host)) {
            return@withContext LinkDetectionResult.AccessRestricted(
                "This platform restricts direct downloads. NB Downloader only supports public direct video URLs (MP4/WebM/MKV) and unencrypted authorized HLS (.m3u8) streams, and never bypasses DRM or platform protections."
            )
        }

        onProgress(LinkInspectionProgress.CheckingLink)

        val probeOutcome = probeRemoteUrl(
            url = candidate,
            onRedirect = { hop, statusCode, targetUrl ->
                val host = targetUrl.toHttpUrlOrNull()?.host ?: targetUrl
                onProgress(
                    LinkInspectionProgress.FollowingRedirect(
                        hop = hop,
                        maxHops = maxRedirects,
                        statusCode = statusCode,
                        targetHost = host
                    )
                )
            }
        )

        val probe = when (probeOutcome) {
            is ProbeOutcome.Failure -> return@withContext probeOutcome.result
            is ProbeOutcome.Success -> probeOutcome.data
        }

        val finalParsed = probe.finalUrl.toHttpUrlOrNull()
        if (finalParsed != null && isProtectedPlatformUrl(probe.finalUrl, finalParsed.host)) {
            return@withContext LinkDetectionResult.AccessRestricted(
                "This link redirected to a protected platform (${finalParsed.host}) that does not provide direct unauthorized downloads."
            )
        }

        val contentType = probe.contentType.substringBefore(';').trim().lowercase(Locale.US)

        when (probe.responseCode) {
            401, 403 -> {
                return@withContext LinkDetectionResult.AccessRestricted(
                    "Access restricted (HTTP ${probe.responseCode}). This media requires authentication, valid authorization, or a subscription."
                )
            }
            404 -> {
                return@withContext LinkDetectionResult.Error(
                    title = "Source Not Found",
                    message = "The media URL returned HTTP 404 (Not Found). Verify the link is active and publicly reachable."
                )
            }
            410 -> {
                return@withContext LinkDetectionResult.Error(
                    title = "Link Expired",
                    message = "This media link has expired or been permanently removed (HTTP 410 Gone)."
                )
            }
            429 -> {
                return@withContext LinkDetectionResult.Error(
                    title = "Too Many Requests",
                    message = "The source server temporarily rate-limited requests (HTTP 429). Please try again shortly."
                )
            }
            in 500..599 -> {
                return@withContext LinkDetectionResult.Error(
                    title = "Source Server Unavailable",
                    message = "The remote server encountered an error (HTTP ${probe.responseCode}). Please try again later."
                )
            }
        }

        if (probe.responseCode !in 200..299 && probe.responseCode != 206) {
            return@withContext LinkDetectionResult.Error(
                title = "Unable to Inspect Media",
                message = "The server responded with unexpected status HTTP ${probe.responseCode} after ${probe.redirectCount} redirect(s)."
            )
        }

        // Never assume a webpage URL is a direct video URL
        if (contentType in WEBPAGE_MIMES) {
            return@withContext LinkDetectionResult.Unsupported(
                "This link points to a webpage ($contentType), not a direct downloadable video file. Paste a direct MP4/WebM/MKV file URL or an authorized HLS (.m3u8) playlist URL."
            )
        }

        val finalPathExt = extractExtensionFromUrl(probe.finalUrl)
        val dispositionExt = extractExtensionFromContentDisposition(probe.contentDisposition)
        val effectiveExt = dispositionExt.ifBlank { finalPathExt }

        val isHls = effectiveExt in HLS_EXTENSIONS ||
            HLS_MIMES.any { contentType.contains(it) } ||
            probe.finalUrl.lowercase(Locale.US).substringBefore('?').endsWith(".m3u8")

        if (isHls) {
            return@withContext inspectHlsPlaylist(
                sourceUrl = candidate,
                playlistUrl = probe.finalUrl,
                initialRedirects = probe.redirectCount
            )
        }

        val isDirectVideo = VIDEO_MIME_PREFIXES.any { contentType.startsWith(it) } ||
            (contentType == "application/octet-stream" && effectiveExt in VIDEO_EXTENSIONS) ||
            (contentType.isBlank() && effectiveExt in VIDEO_EXTENSIONS)

        if (isDirectVideo) {
            val fileName = deriveFileName(
                url = probe.finalUrl,
                contentDisposition = probe.contentDisposition,
                fallbackExt = extensionFromMime(contentType, effectiveExt)
            )
            val title = fileName.substringBeforeLast('.')
                .replace('_', ' ')
                .replace('-', ' ')
                .trim()
                .ifBlank { "Direct Video" }

            val streamType = if (contentType == "video/mp4" || fileName.endsWith(".mp4", true)) {
                StreamType.DIRECT_MP4
            } else {
                StreamType.DIRECT_VIDEO
            }

            val mime = if (contentType.startsWith("video/")) contentType else mimeFromExtension(effectiveExt)
            val quality = VideoQualityOption(
                label = "Original",
                streamUrl = probe.finalUrl,
                estimatedSizeBytes = probe.contentLength,
                mimeType = mime,
                streamType = streamType,
                supportsRange = probe.supportsRange
            )
            return@withContext LinkDetectionResult.Supported(
                DetectedVideoInfo(
                    sourceUrl = candidate,
                    resolvedUrl = probe.finalUrl,
                    title = title,
                    suggestedFileName = fileName,
                    streamType = streamType,
                    mimeType = mime,
                    supportsRange = probe.supportsRange,
                    redirectCount = probe.redirectCount,
                    qualities = listOf(quality)
                )
            )
        }

        LinkDetectionResult.Unsupported(
            "Unsupported source content type (${contentType.ifBlank { "unknown" }}). NB Downloader supports direct MP4/WebM/MKV video URLs and authorized unencrypted HLS (.m3u8) streams."
        )
    }

    private data class ProbeData(
        val finalUrl: String,
        val responseCode: Int,
        val contentType: String,
        val contentLength: Long,
        val supportsRange: Boolean,
        val contentDisposition: String?,
        val redirectCount: Int
    )

    private sealed class ProbeOutcome {
        data class Success(val data: ProbeData) : ProbeOutcome()
        data class Failure(val result: LinkDetectionResult) : ProbeOutcome()
    }

    private fun probeRemoteUrl(
        url: String,
        onRedirect: (hop: Int, statusCode: Int, targetUrl: String) -> Unit
    ): ProbeOutcome {
        var totalRedirects = 0
        var lastResolvedUrl = url

        // 1. Try HEAD first (lightweight metadata check)
        val headOutcome = redirectResolver.executeWithRedirects(
            initialUrl = url,
            initialMethod = "HEAD",
            onRedirect = { hop, code, target ->
                totalRedirects = hop
                onRedirect(hop, code, target)
            }
        )

        when (headOutcome) {
            is SafeHttpOutcome.Failure -> {
                return ProbeOutcome.Failure(mapRedirectFailure(headOutcome))
            }
            is SafeHttpOutcome.Success -> {
                lastResolvedUrl = headOutcome.finalUrl
                totalRedirects = headOutcome.redirectCount
                val headProbe = headOutcome.response.use { res ->
                    extractProbeData(res, headOutcome.finalUrl, headOutcome.redirectCount)
                }
                val headNeedsGetFallback = headProbe.responseCode in setOf(400, 403, 405, 501) ||
                    (headProbe.responseCode in 200..299 && headProbe.contentType.isBlank() && headProbe.contentLength <= 0L)

                if (!headNeedsGetFallback) {
                    return ProbeOutcome.Success(headProbe)
                }
            }
        }

        // 2. Fallback to GET with Range: bytes=0-1 when HEAD is unsupported or incomplete
        val rangeOutcome = redirectResolver.executeWithRedirects(
            initialUrl = lastResolvedUrl,
            initialMethod = "GET",
            initialHeaders = mapOf("Range" to "bytes=0-1"),
            onRedirect = { hop, code, target ->
                onRedirect(totalRedirects + hop, code, target)
            }
        )

        when (rangeOutcome) {
            is SafeHttpOutcome.Failure -> {
                return ProbeOutcome.Failure(mapRedirectFailure(rangeOutcome))
            }
            is SafeHttpOutcome.Success -> {
                lastResolvedUrl = rangeOutcome.finalUrl
                val combinedRedirects = totalRedirects + rangeOutcome.redirectCount
                val rangeProbe = rangeOutcome.response.use { res ->
                    extractProbeData(res, rangeOutcome.finalUrl, combinedRedirects)
                }
                val rangeRejected = rangeProbe.responseCode in setOf(400, 416, 501)
                if (!rangeRejected) {
                    return ProbeOutcome.Success(rangeProbe)
                }
            }
        }

        // 3. Final fallback: plain streaming GET (inspect headers and immediately close body)
        val streamOutcome = redirectResolver.executeWithRedirects(
            initialUrl = lastResolvedUrl,
            initialMethod = "GET",
            onRedirect = { hop, code, target ->
                onRedirect(totalRedirects + hop, code, target)
            }
        )

        return when (streamOutcome) {
            is SafeHttpOutcome.Failure -> ProbeOutcome.Failure(mapRedirectFailure(streamOutcome))
            is SafeHttpOutcome.Success -> {
                val combinedRedirects = totalRedirects + streamOutcome.redirectCount
                val data = streamOutcome.response.use { res ->
                    extractProbeData(res, streamOutcome.finalUrl, combinedRedirects)
                }
                ProbeOutcome.Success(data)
            }
        }
    }

    private fun extractProbeData(response: Response, finalUrl: String, redirectCount: Int): ProbeData {
        val contentRange = response.header("Content-Range")
        val totalFromRange = contentRange?.substringAfter('/')?.trim()?.toLongOrNull() ?: -1L
        val contentLengthHeader = response.header("Content-Length")?.trim()?.toLongOrNull() ?: -1L
        val length = when {
            totalFromRange > 0L -> totalFromRange
            response.code != 206 && contentLengthHeader > 0L -> contentLengthHeader
            else -> -1L
        }
        val acceptRanges = response.header("Accept-Ranges").orEmpty()
        val supportsRange = (response.code == 206 || acceptRanges.contains("bytes", ignoreCase = true)) && length > 0L

        return ProbeData(
            finalUrl = finalUrl,
            responseCode = response.code,
            contentType = response.header("Content-Type").orEmpty(),
            contentLength = length,
            supportsRange = supportsRange,
            contentDisposition = response.header("Content-Disposition"),
            redirectCount = redirectCount
        )
    }

    private fun mapRedirectFailure(failure: SafeHttpOutcome.Failure): LinkDetectionResult {
        return when (failure.errorType) {
            RedirectErrorType.TOO_MANY_REDIRECTS -> LinkDetectionResult.Error(
                title = "Too Many Redirects",
                message = failure.message
            )
            RedirectErrorType.REDIRECT_LOOP -> LinkDetectionResult.Error(
                title = "Redirect Loop Detected",
                message = failure.message
            )
            RedirectErrorType.MISSING_LOCATION,
            RedirectErrorType.INVALID_REDIRECT_URL -> LinkDetectionResult.Error(
                title = "Invalid Redirect Response",
                message = failure.message
            )
            RedirectErrorType.INSECURE_REDIRECT -> LinkDetectionResult.Unsupported(failure.message)
            RedirectErrorType.TIMEOUT -> LinkDetectionResult.Error(
                title = "Connection Timed Out",
                message = failure.message
            )
            RedirectErrorType.SSL_ERROR -> LinkDetectionResult.Error(
                title = "SSL Verification Failed",
                message = failure.message
            )
            RedirectErrorType.UNREACHABLE,
            RedirectErrorType.NETWORK_ERROR -> LinkDetectionResult.Error(
                title = "Source Unreachable",
                message = failure.message
            )
        }
    }

    private fun inspectHlsPlaylist(
        sourceUrl: String,
        playlistUrl: String,
        initialRedirects: Int
    ): LinkDetectionResult {
        val outcome = redirectResolver.executeWithRedirects(
            initialUrl = playlistUrl,
            initialMethod = "GET"
        )
        val (resolvedPlaylistUrl, totalRedirects, bodyText) = when (outcome) {
            is SafeHttpOutcome.Failure -> return mapRedirectFailure(outcome)
            is SafeHttpOutcome.Success -> {
                outcome.response.use { res ->
                    if (res.code == 401 || res.code == 403) {
                        return LinkDetectionResult.AccessRestricted(
                            "Access restricted (HTTP ${res.code}) while fetching HLS playlist."
                        )
                    }
                    if (!res.isSuccessful) {
                        return LinkDetectionResult.Error(
                            title = "HLS Playlist Unavailable",
                            message = "Unable to load HLS manifest (HTTP ${res.code})."
                        )
                    }
                    Triple(
                        outcome.finalUrl,
                        initialRedirects + outcome.redirectCount,
                        res.body?.string().orEmpty()
                    )
                }
            }
        }

        if (!bodyText.contains("#EXTM3U")) {
            return LinkDetectionResult.Unsupported("URL did not return a valid HLS (#EXTM3U) playlist.")
        }

        if (isEncryptedHls(bodyText)) {
            return LinkDetectionResult.AccessRestricted(
                "This HLS stream uses encryption or DRM (#EXT-X-KEY). NB Downloader does not bypass DRM or encrypted streams."
            )
        }

        val lines = bodyText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val fileNameBase = deriveFileName(resolvedPlaylistUrl, null, "ts").substringBeforeLast('.')
        val title = fileNameBase.replace('_', ' ').replace('-', ' ').trim().ifBlank { "HLS Video Stream" }

        // Master playlist containing multiple quality variants
        if (lines.any { it.startsWith("#EXT-X-STREAM-INF:") }) {
            val parsedVariants = mutableListOf<VideoQualityOption>()
            var idx = 0
            while (idx < lines.size) {
                val line = lines[idx]
                if (line.startsWith("#EXT-X-STREAM-INF:")) {
                    val attrs = line.removePrefix("#EXT-X-STREAM-INF:")
                    val bandwidth = Regex("""BANDWIDTH=(\d+)""").find(attrs)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                    val resMatch = Regex("""RESOLUTION=(\d+)x(\d+)""").find(attrs)
                    val width = resMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0
                    val height = resMatch?.groupValues?.get(2)?.toIntOrNull() ?: 0

                    var urlIndex = idx + 1
                    while (urlIndex < lines.size && lines[urlIndex].startsWith("#")) {
                        urlIndex++
                    }
                    if (urlIndex < lines.size) {
                        val variantUrl = resolveRelativeUrl(resolvedPlaylistUrl, lines[urlIndex])
                        val label = mapHeightToQualityLabel(height)
                        parsedVariants += VideoQualityOption(
                            label = label,
                            streamUrl = variantUrl,
                            width = width,
                            height = height,
                            bandwidthBps = bandwidth,
                            estimatedSizeBytes = -1L,
                            mimeType = "video/mp2t",
                            streamType = StreamType.HLS_M3U8,
                            supportsRange = false
                        )
                    }
                }
                idx++
            }

            if (parsedVariants.isEmpty()) {
                return LinkDetectionResult.Unsupported("No downloadable video variants were declared in this HLS master playlist.")
            }

            val firstVariant = parsedVariants.first()
            val variantProbe = probeHlsMediaPlaylist(firstVariant.streamUrl)
            if (variantProbe.isEncrypted) {
                return LinkDetectionResult.AccessRestricted(
                    "This HLS variant stream is encrypted or DRM-protected. NB Downloader only downloads unencrypted authorized streams."
                )
            }

            val durationSec = variantProbe.durationSeconds
            val dedupedByQuality = parsedVariants
                .groupBy { it.label }
                .values
                .map { group -> group.maxBy { it.bandwidthBps } }
                .sortedBy { it.height }
                .map { variant ->
                    val estBytes = if (durationSec > 0.0 && variant.bandwidthBps > 0L) {
                        ((variant.bandwidthBps / 8.0) * durationSec).toLong()
                    } else {
                        -1L
                    }
                    variant.copy(estimatedSizeBytes = estBytes)
                }

            val bestVariant = dedupedByQuality.maxByOrNull { it.height * 1_000_000L + it.bandwidthBps }
                ?: dedupedByQuality.last()
            val autoOption = bestVariant.copy(label = "Auto")
            val allOptions = dedupedByQuality + autoOption

            return LinkDetectionResult.Supported(
                DetectedVideoInfo(
                    sourceUrl = sourceUrl,
                    resolvedUrl = resolvedPlaylistUrl,
                    title = title,
                    suggestedFileName = "$fileNameBase.ts",
                    streamType = StreamType.HLS_M3U8,
                    mimeType = "video/mp2t",
                    durationSeconds = durationSec,
                    supportsRange = false,
                    redirectCount = totalRedirects,
                    qualities = allOptions
                )
            )
        }

        // Single media playlist (#EXTINF segments directly)
        val durationSec = sumHlsDuration(lines)
        val hasSegments = lines.any { !it.startsWith("#") }
        if (!hasSegments) {
            return LinkDetectionResult.Unsupported("This HLS playlist does not contain downloadable media segments.")
        }

        val singleOption = VideoQualityOption(
            label = "Original",
            streamUrl = resolvedPlaylistUrl,
            estimatedSizeBytes = -1L,
            mimeType = "video/mp2t",
            streamType = StreamType.HLS_M3U8,
            supportsRange = false
        )

        return LinkDetectionResult.Supported(
            DetectedVideoInfo(
                sourceUrl = sourceUrl,
                resolvedUrl = resolvedPlaylistUrl,
                title = title,
                suggestedFileName = "$fileNameBase.ts",
                streamType = StreamType.HLS_M3U8,
                mimeType = "video/mp2t",
                durationSeconds = durationSec,
                supportsRange = false,
                redirectCount = totalRedirects,
                qualities = listOf(singleOption)
            )
        )
    }

    private data class HlsMediaProbe(val durationSeconds: Double, val isEncrypted: Boolean)

    private fun probeHlsMediaPlaylist(mediaPlaylistUrl: String): HlsMediaProbe {
        return when (val outcome = redirectResolver.executeWithRedirects(mediaPlaylistUrl, "GET")) {
            is SafeHttpOutcome.Failure -> HlsMediaProbe(-1.0, false)
            is SafeHttpOutcome.Success -> outcome.response.use { res ->
                if (!res.isSuccessful) return@use HlsMediaProbe(-1.0, false)
                val body = res.body?.string().orEmpty()
                HlsMediaProbe(
                    durationSeconds = sumHlsDuration(body.lines().map { it.trim() }),
                    isEncrypted = isEncryptedHls(body)
                )
            }
        }
    }

    private fun isProtectedPlatformUrl(fullUrl: String, host: String): Boolean {
        val lowerHost = host.lowercase(Locale.US)
        val lowerUrl = fullUrl.lowercase(Locale.US)
        return PROTECTED_HOSTS.any { blocked ->
            lowerHost == blocked || lowerHost.endsWith(".$blocked") || lowerUrl.contains(blocked)
        }
    }

    private fun isEncryptedHls(playlistContent: String): Boolean {
        val keyRegex = Regex("""#EXT-X-KEY:.*METHOD=([^,\s]+)""", RegexOption.IGNORE_CASE)
        return keyRegex.findAll(playlistContent).any { match ->
            !match.groupValues[1].equals("NONE", ignoreCase = true)
        }
    }

    private fun sumHlsDuration(lines: List<String>): Double {
        var total = 0.0
        for (line in lines) {
            if (line.startsWith("#EXTINF:")) {
                val value = line.removePrefix("#EXTINF:").substringBefore(',').trim().toDoubleOrNull()
                if (value != null && value > 0.0) total += value
            }
        }
        return if (total > 0.0) total else -1.0
    }

    private fun extractExtensionFromUrl(url: String): String {
        val lastSegment = url.toHttpUrlOrNull()?.pathSegments?.lastOrNull().orEmpty()
        return if (lastSegment.contains('.')) {
            lastSegment.substringAfterLast('.').lowercase(Locale.US)
        } else {
            ""
        }
    }

    private fun extractExtensionFromContentDisposition(contentDisposition: String?): String {
        if (contentDisposition.isNullOrBlank()) return ""
        val match = Regex("""filename\*?=(?:UTF-8'')?"?([^";\r\n]+)"?""", RegexOption.IGNORE_CASE)
            .find(contentDisposition)
        val name = match?.groupValues?.get(1)?.trim().orEmpty()
        return if (name.contains('.')) name.substringAfterLast('.').lowercase(Locale.US) else ""
    }

    private fun deriveFileName(url: String, contentDisposition: String?, fallbackExt: String): String {
        if (!contentDisposition.isNullOrBlank()) {
            val match = Regex("""filename\*?=(?:UTF-8'')?"?([^";\r\n]+)"?""", RegexOption.IGNORE_CASE)
                .find(contentDisposition)
            val extracted = match?.groupValues?.get(1)?.trim()
            if (!extracted.isNullOrBlank()) {
                return extracted
            }
        }
        val segment = url.toHttpUrlOrNull()?.pathSegments?.lastOrNull()?.takeIf { it.isNotBlank() }
        return if (!segment.isNullOrBlank() && segment.contains('.')) {
            segment
        } else {
            val base = segment ?: "NB_Video_${System.currentTimeMillis()}"
            "$base.$fallbackExt"
        }
    }

    private fun extensionFromMime(mime: String, pathExt: String): String = when {
        pathExt in VIDEO_EXTENSIONS -> pathExt
        mime.contains("webm") -> "webm"
        mime.contains("matroska") -> "mkv"
        mime.contains("quicktime") -> "mov"
        mime.contains("mp2t") -> "ts"
        else -> "mp4"
    }

    private fun mimeFromExtension(ext: String): String = when (ext.lowercase(Locale.US)) {
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "mov" -> "video/quicktime"
        "ts" -> "video/mp2t"
        else -> "video/mp4"
    }
}
