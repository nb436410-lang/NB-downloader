package com.nb.downloader

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.nb.downloader.data.DownloadRepository
import com.nb.downloader.data.local.NBDatabase
import com.nb.downloader.data.local.SettingsStore
import com.nb.downloader.download.DownloadManager
import com.nb.downloader.download.DownloadWorker
import com.nb.downloader.network.VideoLinkDetector
import com.nb.downloader.storage.StorageManager

class NBDownloaderApp : Application() {

    lateinit var database: NBDatabase
        private set

    lateinit var settingsStore: SettingsStore
        private set

    lateinit var storageManager: StorageManager
        private set

    lateinit var downloadRepository: DownloadRepository
        private set

    lateinit var videoLinkDetector: VideoLinkDetector
        private set

    lateinit var downloadManager: DownloadManager
        private set

    override fun onCreate() {
        super.onCreate()
        createDownloadNotificationChannel()

        database = NBDatabase.getInstance(this)
        settingsStore = SettingsStore(this)
        storageManager = StorageManager(this)
        downloadRepository = DownloadRepository(
            downloadDao = database.downloadDao(),
            playbackPositionDao = database.playbackPositionDao(),
            storageManager = storageManager
        )
        videoLinkDetector = VideoLinkDetector()
        downloadManager = DownloadManager(
            context = this,
            repository = downloadRepository,
            storageManager = storageManager
        )
    }

    private fun createDownloadNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                DownloadWorker.CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        fun from(context: Context): NBDownloaderApp {
            return context.applicationContext as NBDownloaderApp
        }
    }
}
