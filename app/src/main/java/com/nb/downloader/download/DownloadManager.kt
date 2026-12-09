package com.nb.downloader.download

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.nb.downloader.data.DownloadRepository
import com.nb.downloader.data.local.DownloadRecord
import com.nb.downloader.data.local.DownloadStatus
import com.nb.downloader.network.DetectedVideoInfo
import com.nb.downloader.network.VideoQualityOption
import com.nb.downloader.storage.StorageManager
import java.util.UUID
import java.util.concurrent.TimeUnit

class DownloadManager(
    context: Context,
    private val repository: DownloadRepository,
    private val storageManager: StorageManager
) {
    private val workManager: WorkManager = WorkManager.getInstance(context.applicationContext)

    private fun uniqueWorkName(downloadId: String): String = "nb_download_$downloadId"

    suspend fun enqueueDownload(
        info: DetectedVideoInfo,
        quality: VideoQualityOption,
        wifiOnly: Boolean
    ): DownloadRecord {
        val id = UUID.randomUUID().toString()
        val ext = info.suggestedFileName.substringAfterLast('.', "mp4")
        val qualitySuffix = if (quality.label == "Original" || quality.label == "Auto") "" else "_${quality.label}"
        val baseName = info.suggestedFileName.substringBeforeLast('.')
        val fileName = StorageManager.sanitizeFileName("$baseName$qualitySuffix.$ext", ext)
        val tempFile = storageManager.createTempDownloadFile(id, ext)

        val record = DownloadRecord(
            id = id,
            sourceUrl = info.sourceUrl,
            mediaUrl = quality.streamUrl,
            title = info.title,
            fileName = fileName,
            mimeType = quality.mimeType,
            qualityLabel = quality.label,
            streamType = quality.streamType.name,
            status = DownloadStatus.QUEUED.name,
            bytesDownloaded = 0L,
            totalBytes = quality.estimatedSizeBytes,
            speedBytesPerSec = 0L,
            progressPercent = 0,
            supportsRange = quality.supportsRange,
            tempFilePath = tempFile.absolutePath,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        repository.upsertDownload(record)
        scheduleWorker(id, wifiOnly)
        return record
    }

    suspend fun pauseDownload(record: DownloadRecord): Boolean {
        if (!record.supportsRange) return false
        repository.updateStatus(record.id, DownloadStatus.PAUSED, null)
        workManager.cancelUniqueWork(uniqueWorkName(record.id))
        return true
    }

    suspend fun resumeDownload(record: DownloadRecord, wifiOnly: Boolean): Boolean {
        if (!record.supportsRange) return false
        repository.updateStatus(record.id, DownloadStatus.QUEUED, null)
        scheduleWorker(record.id, wifiOnly)
        return true
    }

    suspend fun retryDownload(record: DownloadRecord, wifiOnly: Boolean) {
        if (!record.supportsRange) {
            storageManager.deleteTempFile(record.tempFilePath)
            repository.updateProgress(
                id = record.id,
                status = DownloadStatus.QUEUED,
                bytesDownloaded = 0L,
                totalBytes = record.totalBytes,
                speedBytesPerSec = 0L,
                progressPercent = 0,
                supportsRange = false
            )
        } else {
            repository.updateStatus(record.id, DownloadStatus.QUEUED, null)
        }
        scheduleWorker(record.id, wifiOnly)
    }

    suspend fun cancelDownload(record: DownloadRecord) {
        repository.updateStatus(record.id, DownloadStatus.CANCELED, "Canceled by user")
        workManager.cancelUniqueWork(uniqueWorkName(record.id))
        storageManager.deleteTempFile(record.tempFilePath)
    }

    suspend fun deleteDownload(record: DownloadRecord, deleteFileFromDevice: Boolean) {
        workManager.cancelUniqueWork(uniqueWorkName(record.id))
        repository.deleteDownloadRecord(record, deleteFileFromDevice)
    }

    private fun scheduleWorker(downloadId: String, wifiOnly: Boolean) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(DownloadWorker.KEY_DOWNLOAD_ID to downloadId))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .addTag("nb_downloads")
            .build()

        workManager.enqueueUniqueWork(
            uniqueWorkName(downloadId),
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
