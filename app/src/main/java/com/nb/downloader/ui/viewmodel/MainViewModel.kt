package com.nb.downloader.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nb.downloader.NBDownloaderApp
import com.nb.downloader.data.DownloadRepository
import com.nb.downloader.data.local.AppSettings
import com.nb.downloader.data.local.DownloadRecord
import com.nb.downloader.data.local.PlaybackPositionEntity
import com.nb.downloader.data.local.SettingsStore
import com.nb.downloader.download.DownloadManager
import com.nb.downloader.network.DetectedVideoInfo
import com.nb.downloader.network.LinkDetectionResult
import com.nb.downloader.network.LinkInspectionProgress
import com.nb.downloader.network.VideoLinkDetector
import com.nb.downloader.network.VideoQualityOption
import com.nb.downloader.storage.LocalVideoItem
import com.nb.downloader.storage.StorageManager
import com.nb.downloader.storage.StorageStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed class LinkCheckUiState {
    data object Idle : LinkCheckUiState()
    data object Checking : LinkCheckUiState()
    data class FollowingRedirect(
        val hop: Int,
        val maxHops: Int,
        val statusCode: Int,
        val targetHost: String
    ) : LinkCheckUiState()
    data class Detected(
        val info: DetectedVideoInfo,
        val selectedQuality: VideoQualityOption
    ) : LinkCheckUiState()
    data class Unsupported(val reason: String) : LinkCheckUiState()
    data class AccessRestricted(val reason: String) : LinkCheckUiState()
    data class Error(val title: String, val message: String) : LinkCheckUiState()
}

data class PlayerMediaItem(
    val uriString: String,
    val title: String,
    val subtitle: String = ""
)

data class PlayerSessionState(
    val playlist: List<PlayerMediaItem> = emptyList(),
    val currentIndex: Int = -1
) {
    val currentItem: PlayerMediaItem?
        get() = playlist.getOrNull(currentIndex)
    val hasPrevious: Boolean
        get() = currentIndex > 0
    val hasNext: Boolean
        get() = currentIndex in 0 until playlist.lastIndex
}

class MainViewModel(
    private val repository: DownloadRepository,
    private val downloadManager: DownloadManager,
    private val linkDetector: VideoLinkDetector,
    private val settingsStore: SettingsStore
) : ViewModel() {

    private val _linkInput = MutableStateFlow("")
    val linkInput: StateFlow<String> = _linkInput.asStateFlow()

    private val _linkCheckState = MutableStateFlow<LinkCheckUiState>(LinkCheckUiState.Idle)
    val linkCheckState: StateFlow<LinkCheckUiState> = _linkCheckState.asStateFlow()

    private val _playerSession = MutableStateFlow(PlayerSessionState())
    val playerSession: StateFlow<PlayerSessionState> = _playerSession.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    val allDownloads: StateFlow<List<DownloadRecord>> = repository.allDownloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeDownloads: StateFlow<List<DownloadRecord>> = repository.activeDownloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val localVideos: StateFlow<List<LocalVideoItem>> = repository.localVideos
    val storageStats: StateFlow<StorageStats> = repository.storageStats

    val playbackPositionsMap: StateFlow<Map<String, PlaybackPositionEntity>> =
        repository.playbackPositions
            .map { list -> list.associateBy { it.mediaUri } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    init {
        refreshLocalLibrary()
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun postMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun onLinkInputChanged(value: String) {
        _linkInput.value = value
        if (value.isBlank()) {
            _linkCheckState.value = LinkCheckUiState.Idle
        }
    }

    fun onClearLink() {
        _linkInput.value = ""
        _linkCheckState.value = LinkCheckUiState.Idle
    }

    fun onPasteClipboardText(text: String?) {
        val extracted = VideoLinkDetector.extractUrlFromSharedText(text) ?: text?.trim().orEmpty()
        if (extracted.isBlank()) {
            postMessage("Clipboard does not contain a link.")
            return
        }
        _linkInput.value = extracted
        onCheckLink()
    }

    fun handleIncomingShareText(sharedText: String?) {
        val extracted = VideoLinkDetector.extractUrlFromSharedText(sharedText) ?: return
        _linkInput.value = extracted
        onCheckLink()
    }

    fun onCheckLink() {
        val url = _linkInput.value.trim()
        if (url.isBlank()) {
            _linkCheckState.value = LinkCheckUiState.Unsupported("Paste a direct MP4 or authorized HLS (.m3u8) URL first.")
            return
        }
        viewModelScope.launch {
            _linkCheckState.value = LinkCheckUiState.Checking
            val result = linkDetector.detectLink(url) { progress ->
                when (progress) {
                    is LinkInspectionProgress.CheckingLink -> {
                        _linkCheckState.value = LinkCheckUiState.Checking
                    }
                    is LinkInspectionProgress.FollowingRedirect -> {
                        _linkCheckState.value = LinkCheckUiState.FollowingRedirect(
                            hop = progress.hop,
                            maxHops = progress.maxHops,
                            statusCode = progress.statusCode,
                            targetHost = progress.targetHost
                        )
                    }
                }
            }
            when (result) {
                is LinkDetectionResult.Supported -> {
                    val preferred = settings.value.preferredQuality
                    val defaultOption = result.info.qualities.firstOrNull {
                        it.label.equals(preferred, ignoreCase = true)
                    } ?: result.info.qualities.firstOrNull {
                        it.label == "Auto"
                    } ?: result.info.qualities.last()

                    _linkCheckState.value = LinkCheckUiState.Detected(
                        info = result.info,
                        selectedQuality = defaultOption
                    )
                }
                is LinkDetectionResult.Unsupported -> {
                    _linkCheckState.value = LinkCheckUiState.Unsupported(result.reason)
                }
                is LinkDetectionResult.AccessRestricted -> {
                    _linkCheckState.value = LinkCheckUiState.AccessRestricted(result.reason)
                }
                is LinkDetectionResult.Error -> {
                    _linkCheckState.value = LinkCheckUiState.Error(
                        title = result.title,
                        message = result.message
                    )
                }
            }
        }
    }

    fun onSelectQuality(option: VideoQualityOption) {
        val current = _linkCheckState.value
        if (current is LinkCheckUiState.Detected) {
            _linkCheckState.value = current.copy(selectedQuality = option)
        }
    }

    fun onStartDownload(onEnqueued: () -> Unit = {}) {
        val state = _linkCheckState.value
        if (state !is LinkCheckUiState.Detected) {
            postMessage("Check and verify a supported video link before downloading.")
            return
        }
        viewModelScope.launch {
            val record = downloadManager.enqueueDownload(
                info = state.info,
                quality = state.selectedQuality,
                wifiOnly = settings.value.wifiOnlyDownloads
            )
            postMessage("Started downloading ${record.title} (${record.qualityLabel})")
            onEnqueued()
        }
    }

    fun onPauseDownload(record: DownloadRecord) {
        viewModelScope.launch {
            val paused = downloadManager.pauseDownload(record)
            if (!paused) {
                postMessage("Pause is not supported by this source server.")
            }
        }
    }

    fun onResumeDownload(record: DownloadRecord) {
        viewModelScope.launch {
            val resumed = downloadManager.resumeDownload(record, settings.value.wifiOnlyDownloads)
            if (!resumed) {
                postMessage("Server does not support HTTP Range resume for this file.")
            }
        }
    }

    fun onCancelDownload(record: DownloadRecord) {
        viewModelScope.launch {
            downloadManager.cancelDownload(record)
            postMessage("Canceled ${record.title}")
        }
    }

    fun onRetryDownload(record: DownloadRecord) {
        viewModelScope.launch {
            downloadManager.retryDownload(record, settings.value.wifiOnlyDownloads)
            postMessage("Retrying ${record.title}")
        }
    }

    fun onDeleteDownload(record: DownloadRecord, deleteFileFromDevice: Boolean) {
        viewModelScope.launch {
            downloadManager.deleteDownload(record, deleteFileFromDevice)
            postMessage(if (deleteFileFromDevice) "Deleted file and record" else "Removed from history")
        }
    }

    fun onClearFinishedHistory() {
        viewModelScope.launch {
            repository.clearFinishedHistory()
            postMessage("Cleared finished download history")
        }
    }

    fun refreshLocalLibrary() {
        viewModelScope.launch {
            repository.refreshLocalLibrary()
        }
    }

    fun onImportLocalVideo(uri: Uri, onReadyToPlay: (LocalVideoItem) -> Unit = {}) {
        viewModelScope.launch {
            val item = repository.importLocalVideoUri(uri)
            if (item != null) {
                postMessage("Added ${item.title} to My Videos")
                onReadyToPlay(item)
            } else {
                postMessage("Unable to read selected video file.")
            }
        }
    }

    fun onDeleteLocalVideo(item: LocalVideoItem) {
        viewModelScope.launch {
            val ok = repository.deleteLocalVideo(item)
            postMessage(if (ok) "Deleted ${item.title}" else "Unable to delete video")
        }
    }

    fun openVideoInPlayer(item: LocalVideoItem, allItems: List<LocalVideoItem> = localVideos.value) {
        val queue = allItems.ifEmpty { listOf(item) }.map {
            PlayerMediaItem(
                uriString = it.uriString,
                title = it.title,
                subtitle = "${it.resolutionLabel} • ${StorageManager.formatBytes(it.sizeBytes)}"
            )
        }
        val idx = queue.indexOfFirst { it.uriString == item.uriString }.coerceAtLeast(0)
        _playerSession.value = PlayerSessionState(playlist = queue, currentIndex = idx)
    }

    fun openDownloadInPlayer(record: DownloadRecord) {
        val uri = record.localMediaUri ?: return
        val localQueue = localVideos.value
        val matchedLocal = localQueue.firstOrNull { it.uriString == uri }
        if (matchedLocal != null) {
            openVideoInPlayer(matchedLocal, localQueue)
        } else {
            val item = PlayerMediaItem(
                uriString = uri,
                title = record.title,
                subtitle = "${record.qualityLabel} • ${StorageManager.formatBytes(record.bytesDownloaded)}"
            )
            _playerSession.value = PlayerSessionState(playlist = listOf(item), currentIndex = 0)
        }
    }

    fun openExternalUriInPlayer(uri: Uri) {
        viewModelScope.launch {
            val inspected = repository.importLocalVideoUri(uri)
            if (inspected != null) {
                openVideoInPlayer(inspected, localVideos.value)
            } else {
                val fallback = PlayerMediaItem(
                    uriString = uri.toString(),
                    title = uri.lastPathSegment?.substringAfterLast('/') ?: "Local Video"
                )
                _playerSession.value = PlayerSessionState(playlist = listOf(fallback), currentIndex = 0)
            }
        }
    }

    fun playNextEpisode() {
        val session = _playerSession.value
        if (session.hasNext) {
            _playerSession.value = session.copy(currentIndex = session.currentIndex + 1)
        }
    }

    fun playPreviousEpisode() {
        val session = _playerSession.value
        if (session.hasPrevious) {
            _playerSession.value = session.copy(currentIndex = session.currentIndex - 1)
        }
    }

    fun savePlaybackProgress(
        mediaUri: String,
        title: String,
        positionMs: Long,
        durationMs: Long,
        playbackSpeed: Float
    ) {
        viewModelScope.launch {
            repository.savePlaybackPosition(mediaUri, title, positionMs, durationMs, playbackSpeed)
        }
    }

    suspend fun getSavedPlaybackPosition(mediaUri: String): PlaybackPositionEntity? {
        return repository.getPlaybackPosition(mediaUri)
    }

    fun clearOrphanedTempCache() {
        viewModelScope.launch {
            val freed = repository.clearOrphanedTempCache()
            postMessage("Freed ${StorageManager.formatBytes(freed)} of temporary cache")
        }
    }

    fun setPreferredQuality(quality: String) {
        viewModelScope.launch { settingsStore.setPreferredQuality(quality) }
    }

    fun setWifiOnlyDownloads(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setWifiOnlyDownloads(enabled) }
    }

    fun setMaxConcurrentDownloads(count: Int) {
        viewModelScope.launch { settingsStore.setMaxConcurrentDownloads(count) }
    }

    fun setAutoResumePlayback(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAutoResumePlayback(enabled) }
    }

    fun setDownloadNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setDownloadNotificationsEnabled(enabled) }
    }

    class Factory(private val app: NBDownloaderApp) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(
                repository = app.downloadRepository,
                downloadManager = app.downloadManager,
                linkDetector = app.videoLinkDetector,
                settingsStore = app.settingsStore
            ) as T
        }
    }
}
