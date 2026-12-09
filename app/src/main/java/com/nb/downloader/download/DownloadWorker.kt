package com.nb.downloader.download

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.nb.downloader.MainActivity
import com.nb.downloader.NBDownloaderApp
import com.nb.downloader.R
import com.nb.downloader.data.local.DownloadRecord
import com.nb.downloader.data.local.DownloadStatus
import com.nb.downloader.data.local.StreamType
import com.nb.downloader.network.VideoLinkDetector
import com.nb.downloader.storage.StorageManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

class DownloadWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val KEY_DOWNLOAD_ID = "download_id"
        const val CHANNEL_ID = "nb_downloads_channel"
        private const val PROGRESS_EMIT_INTERVAL_MS = 450L
    }

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val downloadId = inputData.getString(KEY_DOWNLOAD_ID) ?: return@withContext Result.failure()
        val app = NBDownloaderApp.from(applicationContext)
        val repository = app.downloadRepository
        val storageManager = app.storageManager

        val record = repository.getDownloadById(downloadId) ?: return@withContext Result.failure()
        if (record.downloadStatus == DownloadStatus.CANCELED || record.downloadStatus == DownloadStatus.PAUSED) {
            return@withContext Result.success()
        }

        val notificationId = downloadId.hashCode().let { if (it == Int.MIN_VALUE) 1001 else kotlin.math.abs(it) % 100_000 + 1000 }
        val ext = record.fileName.substringAfterLast('.', if (record.parsedStreamType == StreamType.HLS_M3U8) "ts" else "mp4")
        val tempFile = record.tempFilePath?.let { File(it) }
            ?: storageManager.createTempDownloadFile(downloadId, ext)

        if (record.tempFilePath != tempFile.absolutePath) {
            repository.upsertDownload(record.copy(tempFilePath = tempFile.absolutePath))
        }

        try {
            runCatching {
                setForeground(
                    buildForegroundInfo(
                        notificationId = notificationId,
                        title = record.title,
                        progress = record.progressPercent,
                        statusLine = "Connecting to media server..."
                    )
                )
            }

            val finalBytes = when (record.parsedStreamType) {
                StreamType.HLS_M3U8 -> downloadHlsStream(
                    record = record,
                    tempFile = tempFile,
                    notificationId = notificationId
                )
                StreamType.DIRECT_MP4, StreamType.DIRECT_VIDEO -> downloadDirectFile(
                    record = record,
                    tempFile = tempFile,
                    notificationId = notificationId
                )
            }

            val latest = repository.getDownloadById(downloadId)
            if (isStopped || latest?.downloadStatus == DownloadStatus.PAUSED || latest?.downloadStatus == DownloadStatus.CANCELED) {
                if (latest?.downloadStatus == DownloadStatus.CANCELED) {
                    storageManager.deleteTempFile(tempFile.absolutePath)
                }
                return@withContext Result.success()
            }

            runCatching {
                setForeground(
                    buildForegroundInfo(
                        notificationId = notificationId,
                        title = record.title,
                        progress = 100,
                        statusLine = "Saving to Movies/NB Downloader..."
                    )
                )
            }

            val savedUri = storageManager.saveFileToMediaStore(
                sourceFile = tempFile,
                displayName = record.fileName,
                mimeType = record.mimeType
            ) ?: throw IOException("Failed to save completed video to Movies/NB Downloader")

            storageManager.deleteTempFile(tempFile.absolutePath)
            repository.markCompleted(
                id = downloadId,
                finalBytes = finalBytes,
                localMediaUri = savedUri.toString()
            )
            postCompletionNotification(notificationId + 1, record.title, success = true, detail = "Saved to Movies/NB Downloader")
            Result.success()
        } catch (ce: CancellationException) {
            val latest = repository.getDownloadById(downloadId)
            if (latest?.downloadStatus == DownloadStatus.CANCELED) {
                storageManager.deleteTempFile(tempFile.absolutePath)
            }
            throw ce
        } catch (e: IOException) {
            val latest = repository.getDownloadById(downloadId)
            if (latest?.downloadStatus == DownloadStatus.PAUSED || latest?.downloadStatus == DownloadStatus.CANCELED) {
                if (latest.downloadStatus == DownloadStatus.CANCELED) {
                    storageManager.deleteTempFile(tempFile.absolutePath)
                }
                return@withContext Result.success()
            }
            if (runAttemptCount < 2) {
                repository.updateStatus(
                    id = downloadId,
                    status = DownloadStatus.QUEUED,
                    errorMessage = "Connection interrupted. Retrying automatically..."
                )
                Result.retry()
            } else {
                val msg = e.message ?: "Network error during download"
                repository.updateStatus(downloadId, DownloadStatus.FAILED, msg)
                postCompletionNotification(notificationId + 1, record.title, success = false, detail = msg)
                Result.failure()
            }
        } catch (e: Exception) {
            val msg = e.message ?: "Download failed unexpectedly"
            repository.updateStatus(downloadId, DownloadStatus.FAILED, msg)
            postCompletionNotification(notificationId + 1, record.title, success = false, detail = msg)
            Result.failure()
        }
    }

    private suspend fun downloadDirectFile(
        record: DownloadRecord,
        tempFile: File,
        notificationId: Int
    ): Long {
        val repository = NBDownloaderApp.from(applicationContext).downloadRepository
        val existingBytes = if (tempFile.exists()) tempFile.length() else 0L
        val attemptResume = existingBytes > 0L && record.supportsRange

        val requestBuilder = Request.Builder()
            .url(record.mediaUrl)
            .get()
            .header("User-Agent", "NBDownloader/1.0 (Android)")

        if (attemptResume) {
            requestBuilder.header("Range", "bytes=$existingBytes-")
        }

        val call = httpClient.newCall(requestBuilder.build())
        call.execute().use { response ->
            if (response.code == 416 && existingBytes > 0L && existingBytes == record.totalBytes) {
                return existingBytes
            }
            if (!response.isSuccessful && response.code != 206) {
                throw IOException("Server returned HTTP ${response.code}")
            }

            val isPartial = response.code == 206 && attemptResume
            val contentLength = response.header("Content-Length")?.toLongOrNull() ?: -1L
            val totalFromRange = response.header("Content-Range")
                ?.substringAfter('/')
                ?.toLongOrNull() ?: -1L

            val totalBytes = when {
                totalFromRange > 0L -> totalFromRange
                isPartial && contentLength > 0L -> existingBytes + contentLength
                contentLength > 0L -> contentLength
                record.totalBytes > 0L -> record.totalBytes
                else -> -1L
            }

            val serverSupportsRange = isPartial ||
                (response.header("Accept-Ranges").orEmpty().contains("bytes", ignoreCase = true) && totalBytes > 0L) ||
                record.supportsRange

            val body = response.body ?: throw IOException("Empty response stream from server")
            var downloaded = if (isPartial) existingBytes else 0L
            var lastEmitTime = System.currentTimeMillis()
            var lastEmitBytes = downloaded

            repository.updateProgress(
                id = record.id,
                status = DownloadStatus.DOWNLOADING,
                bytesDownloaded = downloaded,
                totalBytes = totalBytes,
                speedBytesPerSec = 0L,
                progressPercent = computePercent(downloaded, totalBytes),
                supportsRange = serverSupportsRange
            )

            FileOutputStream(tempFile, isPartial).use { output ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        if (isStopped) {
                            call.cancel()
                            break
                        }
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read

                        val now = System.currentTimeMillis()
                        val elapsed = now - lastEmitTime
                        if (elapsed >= PROGRESS_EMIT_INTERVAL_MS) {
                            val deltaBytes = downloaded - lastEmitBytes
                            val speed = ((deltaBytes * 1000L) / elapsed.coerceAtLeast(1L)).coerceAtLeast(0L)
                            val percent = computePercent(downloaded, totalBytes)

                            repository.updateProgress(
                                id = record.id,
                                status = DownloadStatus.DOWNLOADING,
                                bytesDownloaded = downloaded,
                                totalBytes = totalBytes,
                                speedBytesPerSec = speed,
                                progressPercent = percent,
                                supportsRange = serverSupportsRange
                            )
                            val speedLabel = StorageManager.formatSpeed(speed)
                            val sizeLabel = if (totalBytes > 0L) {
                                "${StorageManager.formatBytes(downloaded)} / ${StorageManager.formatBytes(totalBytes)}"
                            } else {
                                StorageManager.formatBytes(downloaded)
                            }
                            runCatching {
                                setForeground(
                                    buildForegroundInfo(
                                        notificationId = notificationId,
                                        title = record.title,
                                        progress = percent,
                                        statusLine = "$percent% • $speedLabel • $sizeLabel"
                                    )
                                )
                            }
                            lastEmitTime = now
                            lastEmitBytes = downloaded
                        }
                    }
                    output.flush()
                }
            }
            return downloaded
        }
    }

    private suspend fun downloadHlsStream(
        record: DownloadRecord,
        tempFile: File,
        notificationId: Int
    ): Long {
        val repository = NBDownloaderApp.from(applicationContext).downloadRepository
        val manifestReq = Request.Builder()
            .url(record.mediaUrl)
            .get()
            .header("User-Agent", "NBDownloader/1.0 (Android)")
            .build()

        val manifestText = httpClient.newCall(manifestReq).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Unable to fetch HLS playlist (HTTP ${response.code})")
            }
            response.body?.string().orEmpty()
        }

        val encryptedRegex = Regex("""#EXT-X-KEY:.*METHOD=([^,\s]+)""", RegexOption.IGNORE_CASE)
        if (encryptedRegex.findAll(manifestText).any { !it.groupValues[1].equals("NONE", ignoreCase = true) }) {
            throw IllegalStateException("Encrypted or DRM-protected HLS streams are not supported.")
        }

        val segmentUrls = manifestText.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { VideoLinkDetector.resolveRelativeUrl(record.mediaUrl, it) }

        if (segmentUrls.isEmpty()) {
            throw IOException("No downloadable media segments found in HLS playlist.")
        }

        var downloadedBytes = 0L
        val estimatedTotal = record.totalBytes
        var lastEmitTime = System.currentTimeMillis()
        var lastEmitBytes = 0L

        FileOutputStream(tempFile, false).use { output ->
            segmentUrls.forEachIndexed { index, segUrl ->
                if (isStopped) return downloadedBytes

                val segReq = Request.Builder()
                    .url(segUrl)
                    .get()
                    .header("User-Agent", "NBDownloader/1.0 (Android)")
                    .build()

                httpClient.newCall(segReq).execute().use { segRes ->
                    if (!segRes.isSuccessful) {
                        throw IOException("Failed loading HLS segment ${index + 1}/${segmentUrls.size} (HTTP ${segRes.code})")
                    }
                    val stream = segRes.body?.byteStream() ?: return@use
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        if (isStopped) break
                        val read = stream.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                    }
                }

                val now = System.currentTimeMillis()
                val elapsed = now - lastEmitTime
                val percent = (((index + 1) * 100) / segmentUrls.size).coerceIn(1, 99)
                if (elapsed >= PROGRESS_EMIT_INTERVAL_MS || index == segmentUrls.lastIndex) {
                    val deltaBytes = downloadedBytes - lastEmitBytes
                    val speed = if (elapsed > 0L) (deltaBytes * 1000L) / elapsed else 0L
                    repository.updateProgress(
                        id = record.id,
                        status = DownloadStatus.DOWNLOADING,
                        bytesDownloaded = downloadedBytes,
                        totalBytes = if (estimatedTotal > downloadedBytes) estimatedTotal else -1L,
                        speedBytesPerSec = speed,
                        progressPercent = percent,
                        supportsRange = false
                    )
                    runCatching {
                        setForeground(
                            buildForegroundInfo(
                                notificationId = notificationId,
                                title = record.title,
                                progress = percent,
                                statusLine = "Segment ${index + 1}/${segmentUrls.size} • ${StorageManager.formatSpeed(speed)}"
                            )
                        )
                    }
                    lastEmitTime = now
                    lastEmitBytes = downloadedBytes
                }
            }
            output.flush()
        }
        return downloadedBytes
    }

    private fun computePercent(downloaded: Long, total: Long): Int {
        if (total <= 0L) return 0
        return ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
    }

    private fun buildForegroundInfo(
        notificationId: Int,
        title: String,
        progress: Int,
        statusLine: String
    ): ForegroundInfo {
        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(statusLine)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, progress.coerceIn(0, 100), progress <= 0)
            .setContentIntent(pendingIntent)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private fun postCompletionNotification(
        notificationId: Int,
        title: String,
        success: Boolean,
        detail: String
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(if (success) "Download Complete" else "Download Failed")
            .setContentText("$title • $detail")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .build()

        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(notificationId, notification)
    }
}
