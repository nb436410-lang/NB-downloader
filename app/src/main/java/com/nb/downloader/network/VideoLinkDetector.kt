package com.nb.downloader.network

import android.net.Uri
import com.nb.downloader.data.local.StreamType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit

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
    val title: String,
    val suggestedFileName: String,
    val streamType: StreamType,
    val mimeType: String,
    val durationSeconds: Double = -1.0,
    val supportsRange: Boolean = false,
    val qualities: List<VideoQualityOption>
)

sealed class LinkDetectionResult {
    data class Supported(val info: DetectedVideoInfo) : LinkDetectionResult()
    data class Unsupported(val reason: String) : LinkDetectionResult()
    data class Error(val message: String) : LinkDetectionResult()
}

class VideoLinkDetector(
    private val httpClient: OkHttpClient = defaultHttpClient()
) {
    companion object {
        private val URL_REGEX = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE)

        private val VIDEO_EXTENSIONS = setOf("mp4", "m4v", "webm", "mkv", "mov", "ts")
        private val HLS_EXTENSIONS = setOf("m3u8")

        private val VIDEO_MIME_PREFIXES = listOf("video/")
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

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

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
            return runCatching {
                URI(baseUrl).resolve(trimmed).toString()
            }.getOrDefault(trimmed)
        }
    }

    suspend fun detectLink(rawInput: String): LinkDetectionResult = withContext(Dispatchers.IO) {
        val candidate = extractUrlFromSharedText(rawInput) ?: rawInput.trim()
        if (candidate.isBlank()) {
            return@withContext LinkDetectionResult.Unsupported("Please paste a valid video URL first.")
        }

        val uri = runCatching { Uri.parse(candidate) }.getOrNull()
        val scheme = uri?.scheme?.lowercase(Locale.US)
        val host = uri?.host?.lowercase(Locale.US)

        if (scheme == "http") {
            return@withContext LinkDetectionResult.Unsupported(
                "Insecure HTTP links are blocked for your security. Please provide an HTTPS direct MP4 or authorized HLS (.m3u8) URL."
            )
        }
        if (scheme != "https" || host.isNullOrBlank()) {
            return@withContext LinkDetectionResult.Unsupported(
                "Invalid link format. Enter a full HTTPS URL pointing to a direct MP4/video file or an authorized HLS (.m3u8) stream."
            )
        }

        val lowerCandidate = candidate.lowercase(Locale.US)
        if (PROTECTED_HOSTS.any { host == it || host.endsWith(".$it") || lowerCandidate.contains(it) }) {
            return@withContext LinkDetectionResult.Unsupported(
                "This platform does not provide direct unauthorized downloads. NB Downloader only supports public direct video URLs (MP4/WebM/MKV) and unencrypted authorized HLS (.m3u8) streams, and never bypasses DRM or platform protections."
            )
        }

        val pathExt = uri.lastPathSegment?.substringAfterLast('.', "")?.lowercase(Locale.US).orEmpty()

        try {
            val probe = probeRemoteUrl(candidate)
            val contentType = probe.contentType.substringBefore(';').trim().lowercase(Locale.US)

            if (probe.responseCode == 401 || probe.responseCode == 403) {
                return@withContext LinkDetectionResult.Unsupported(
                    "Access denied (HTTP ${probe.responseCode}). This link requires authentication, a paywall, or authorization tokens."
                )
            }
            if (probe.responseCode == 404) {
                return@withContext LinkDetectionResult.Unsupported(
                    "Media not found (HTTP 404). Please verify the URL is active and publicly reachable."
                )
            }
            if (probe.responseCode !in 200..299 && probe.responseCode != 206) {
                return@withContext LinkDetectionResult.Error(
                    "Server returned HTTP ${probe.responseCode}. Unable to inspect this media source."
                )
            }

            val isHls = pathExt in HLS_EXTENSIONS ||
                HLS_MIMES.any { contentType.contains(it) } ||
                probe.finalUrl.lowercase(Locale.US).substringBefore('?').endsWith(".m3u8")

            if (isHls) {
                return@withContext inspectHlsPlaylist(probe.finalUrl)
            }

            val isDirectVideo = VIDEO_MIME_PREFIXES.any { contentType.startsWith(it) } ||
                (contentType == "application/octet-stream" && pathExt in VIDEO_EXTENSIONS) ||
                (contentType.isBlank() && pathExt in VIDEO_EXTENSIONS)

            if (isDirectVideo) {
                val fileName = deriveFileName(
                    url = probe.finalUrl,
                    contentDisposition = probe.contentDisposition,
                    fallbackExt = extensionFromMime(contentType, pathExt)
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

                val mime = if (contentType.startsWith("video/")) contentType else "video/mp4"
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
                        title = title,
                        suggestedFileName = fileName,
                        streamType = streamType,
                        mimeType = mime,
                        supportsRange = probe.supportsRange,
                        qualities = listOf(quality)
                    )
                )
            }

            LinkDetectionResult.Unsupported(
                "Unsupported content type (${contentType.ifBlank { "webpage/unknown" }}). Please provide a direct MP4/WebM/MKV video URL or an authorized HLS (.m3u8) playlist URL."
            )
        } catch (e: IOException) {
            LinkDetectionResult.Error("Network error while checking link: ${e.message ?: "Unable to reach server"}")
        } catch (e: Exception) {
            LinkDetectionResult.Error("Could not analyze link: ${e.message ?: "Unexpected error"}")
        }
    }

    private data class ProbeResponse(
        val finalUrl: String,
        val responseCode: Int,
        val contentType: String,
        val contentLength: Long,
        val supportsRange: Boolean,
        val contentDisposition: String?
    )

    private fun probeRemoteUrl(url: String): ProbeResponse {
        val headRequest = Request.Builder()
            .url(url)
            .head()
            .header("User-Agent", "NBDownloader/1.0 (Android)")
            .build()

        httpClient.newCall(headRequest).execute().use { response ->
            val code = response.code
            if (code in 200..299) {
                val length = response.header("Content-Length")?.toLongOrNull() ?: -1L
                val acceptRanges = response.header("Accept-Ranges").orEmpty()
                return ProbeResponse(
                    finalUrl = response.request.url.toString(),
                    responseCode = code,
                    contentType = response.header("Content-Type").orEmpty(),
                    contentLength = length,
                    supportsRange = acceptRanges.contains("bytes", ignoreCase = true) && length > 0L,
                    contentDisposition = response.header("Content-Disposition")
                )
            }
            if (code == 401 || code == 403 || code == 404) {
                return ProbeResponse(
                    finalUrl = response.request.url.toString(),
                    responseCode = code,
                    contentType = response.header("Content-Type").orEmpty(),
                    contentLength = -1L,
                    supportsRange = false,
                    contentDisposition = null
                )
            }
        }

        // Fallback to a 1-byte Range GET when servers reject HEAD (e.g., 405 Method Not Allowed)
        val rangeGet = Request.Builder()
            .url(url)
            .get()
            .header("Range", "bytes=0-1")
            .header("User-Agent", "NBDownloader/1.0 (Android)")
            .build()

        httpClient.newCall(rangeGet).execute().use { response ->
            val contentRange = response.header("Content-Range")
            val totalFromRange = contentRange?.substringAfter('/')?.toLongOrNull() ?: -1L
            val length = if (totalFromRange > 0L) {
                totalFromRange
            } else {
                response.header("Content-Length")?.toLongOrNull() ?: -1L
            }
            val supportsRange = response.code == 206 ||
                response.header("Accept-Ranges").orEmpty().contains("bytes", ignoreCase = true)
            return ProbeResponse(
                finalUrl = response.request.url.toString(),
                responseCode = response.code,
                contentType = response.header("Content-Type").orEmpty(),
                contentLength = length,
                supportsRange = supportsRange && length > 0L,
                contentDisposition = response.header("Content-Disposition")
            )
        }
    }

    private fun inspectHlsPlaylist(playlistUrl: String): LinkDetectionResult {
        val request = Request.Builder()
            .url(playlistUrl)
            .get()
            .header("User-Agent", "NBDownloader/1.0 (Android)")
            .build()

        val bodyText = httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                return LinkDetectionResult.Error("Unable to load HLS manifest (HTTP ${response.code}).")
            }
            response.body?.string().orEmpty()
        }

        if (!bodyText.contains("#EXTM3U")) {
            return LinkDetectionResult.Unsupported("URL did not return a valid HLS (#EXTM3U) playlist.")
        }

        if (isEncryptedHls(bodyText)) {
            return LinkDetectionResult.Unsupported(
                "This HLS stream uses encryption or DRM (#EXT-X-KEY). NB Downloader does not bypass DRM or encrypted streams."
            )
        }

        val lines = bodyText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val fileNameBase = deriveFileName(playlistUrl, null, "ts").substringBeforeLast('.')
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
                        val variantUrl = resolveRelativeUrl(playlistUrl, lines[urlIndex])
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

            // Probe the first variant playlist for total duration & encryption check
            val firstVariant = parsedVariants.first()
            val variantProbe = probeHlsMediaPlaylist(firstVariant.streamUrl)
            if (variantProbe.isEncrypted) {
                return LinkDetectionResult.Unsupported(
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
                    sourceUrl = playlistUrl,
                    title = title,
                    suggestedFileName = "$fileNameBase.ts",
                    streamType = StreamType.HLS_M3U8,
                    mimeType = "video/mp2t",
                    durationSeconds = durationSec,
                    supportsRange = false,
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
            streamUrl = playlistUrl,
            estimatedSizeBytes = -1L,
            mimeType = "video/mp2t",
            streamType = StreamType.HLS_M3U8,
            supportsRange = false
        )

        return LinkDetectionResult.Supported(
            DetectedVideoInfo(
                sourceUrl = playlistUrl,
                title = title,
                suggestedFileName = "$fileNameBase.ts",
                streamType = StreamType.HLS_M3U8,
                mimeType = "video/mp2t",
                durationSeconds = durationSec,
                supportsRange = false,
                qualities = listOf(singleOption)
            )
        )
    }

    private data class HlsMediaProbe(val durationSeconds: Double, val isEncrypted: Boolean)

    private fun probeHlsMediaPlaylist(mediaPlaylistUrl: String): HlsMediaProbe {
        return runCatching {
            val req = Request.Builder()
                .url(mediaPlaylistUrl)
                .get()
                .header("User-Agent", "NBDownloader/1.0 (Android)")
                .build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use HlsMediaProbe(-1.0, false)
                val body = res.body?.string().orEmpty()
                val encrypted = isEncryptedHls(body)
                val duration = sumHlsDuration(body.lines().map { it.trim() })
                HlsMediaProbe(duration, encrypted)
            }
        }.getOrDefault(HlsMediaProbe(-1.0, false))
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

    private fun deriveFileName(url: String, contentDisposition: String?, fallbackExt: String): String {
        if (!contentDisposition.isNullOrBlank()) {
            val match = Regex("""filename\*?=(?:UTF-8'')?"?([^";\r\n]+)"?""", RegexOption.IGNORE_CASE)
                .find(contentDisposition)
            val extracted = match?.groupValues?.get(1)?.trim()
            if (!extracted.isNullOrBlank()) {
                return extracted
            }
        }
        val segment = Uri.parse(url).lastPathSegment?.substringBefore('?')
        return if (!segment.isNullOrBlank() && segment.contains('.')) {
            segment
        } else {
            val base = segment?.takeIf { it.isNotBlank() } ?: "NB_Video_${System.currentTimeMillis()}"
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
}
