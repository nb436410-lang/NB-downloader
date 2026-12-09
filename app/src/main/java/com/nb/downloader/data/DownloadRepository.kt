package com.nb.downloader.data

import android.net.Uri
import com.nb.downloader.data.local.DownloadDao
import com.nb.downloader.data.local.DownloadRecord
import com.nb.downloader.data.local.DownloadStatus
import com.nb.downloader.data.local.PlaybackPositionDao
import com.nb.downloader.data.local.PlaybackPositionEntity
import com.nb.downloader.storage.LocalVideoItem
import com.nb.downloader.storage.StorageManager
import com.nb.downloader.storage.StorageStats
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class DownloadRepository(
    private val downloadDao: DownloadDao,
    private val playbackPositionDao: PlaybackPositionDao,
    private val storageManager: StorageManager
) {
    val allDownloads: Flow<List<DownloadRecord>> = downloadDao.observeAllDownloads()
    val activeDownloads: Flow<List<DownloadRecord>> = downloadDao.observeActiveDownloads()
    val playbackPositions: Flow<List<PlaybackPositionEntity>> = playbackPositionDao.observeAllPositions()

    private val _localVideos = MutableStateFlow<List<LocalVideoItem>>(emptyList())
    val localVideos: StateFlow<List<LocalVideoItem>> = _localVideos.asStateFlow()

    private val _importedVideos = MutableStateFlow<List<LocalVideoItem>>(emptyList())

    private val _storageStats = MutableStateFlow(
        StorageStats(
            availableBytes = 0L,
            totalBytes = 0L,
            nbVideosCount = 0,
            nbVideosTotalBytes = 0L,
            tempCacheBytes = 0L
        )
    )
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    suspend fun getDownloadById(id: String): DownloadRecord? = downloadDao.getById(id)

    suspend fun upsertDownload(record: DownloadRecord) = downloadDao.upsert(record)

    suspend fun updateProgress(
        id: String,
        status: DownloadStatus,
        bytesDownloaded: Long,
        totalBytes: Long,
        speedBytesPerSec: Long,
        progressPercent: Int,
        supportsRange: Boolean
    ) {
        downloadDao.updateProgress(
            id = id,
            status = status.name,
            bytesDownloaded = bytesDownloaded,
            totalBytes = totalBytes,
            speedBytesPerSec = speedBytesPerSec,
            progressPercent = progressPercent.coerceIn(0, 100),
            supportsRange = supportsRange
        )
    }

    suspend fun updateStatus(id: String, status: DownloadStatus, errorMessage: String? = null) {
        downloadDao.updateStatus(id = id, status = status.name, errorMessage = errorMessage)
    }

    suspend fun markCompleted(id: String, finalBytes: Long, localMediaUri: String) {
        downloadDao.markCompleted(id = id, finalBytes = finalBytes, localMediaUri = localMediaUri)
        refreshLocalLibrary()
    }

    suspend fun deleteDownloadRecord(record: DownloadRecord, deleteFileFromDevice: Boolean) {
        storageManager.deleteTempFile(record.tempFilePath)
        if (deleteFileFromDevice && !record.localMediaUri.isNullOrBlank()) {
            storageManager.deleteMediaUri(record.localMediaUri)
        }
        downloadDao.deleteById(record.id)
        refreshLocalLibrary()
    }

    suspend fun clearFinishedHistory() {
        downloadDao.clearFinishedHistory()
    }

    suspend fun savePlaybackPosition(
        mediaUri: String,
        title: String,
        positionMs: Long,
        durationMs: Long,
        playbackSpeed: Float
    ) {
        if (mediaUri.isBlank() || durationMs <= 0L) return
        val normalizedPos = if (durationMs - positionMs < 3_000L) 0L else positionMs.coerceAtLeast(0L)
        playbackPositionDao.upsert(
            PlaybackPositionEntity(
                mediaUri = mediaUri,
                title = title,
                positionMs = normalizedPos,
                durationMs = durationMs,
                playbackSpeed = playbackSpeed,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun getPlaybackPosition(mediaUri: String): PlaybackPositionEntity? =
        playbackPositionDao.getPosition(mediaUri)

    suspend fun refreshLocalLibrary() {
        val mediaStoreVideos = storageManager.listDownloadedVideos()
        val merged = (mediaStoreVideos + _importedVideos.value).distinctBy { it.uriString }
        _localVideos.value = merged
        _storageStats.value = storageManager.getStorageStats(mediaStoreVideos)
    }

    suspend fun importLocalVideoUri(uri: Uri): LocalVideoItem? {
        val item = storageManager.inspectPickedVideoUri(uri) ?: return null
        val updated = (listOf(item) + _importedVideos.value).distinctBy { it.uriString }
        _importedVideos.value = updated
        refreshLocalLibrary()
        return item
    }

    suspend fun deleteLocalVideo(item: LocalVideoItem): Boolean {
        val deleted = if (item.isFromNBFolder) {
            storageManager.deleteMediaUri(item.uriString)
        } else {
            _importedVideos.value = _importedVideos.value.filterNot { it.uriString == item.uriString }
            true
        }
        playbackPositionDao.deleteByUri(item.uriString)
        refreshLocalLibrary()
        return deleted
    }

    suspend fun clearOrphanedTempCache(): Long {
        val activePaths = downloadDao.getActiveTempPaths().toSet()
        val freed = storageManager.clearOrphanedTempFiles(activePaths)
        refreshLocalLibrary()
        return freed
    }
}
