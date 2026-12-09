package com.nb.downloader

import com.nb.downloader.data.local.DownloadRecord
import com.nb.downloader.data.local.DownloadStatus
import com.nb.downloader.data.local.StreamType
import com.nb.downloader.network.VideoLinkDetector
import com.nb.downloader.storage.StorageManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NBDownloaderUnitTest {

    @Test
    fun `extractUrlFromSharedText finds https url inside shared message`() {
        val shared = "Watch this sample video: https://cdn.example.com/media/sample_1080p.mp4."
        assertEquals(
            "https://cdn.example.com/media/sample_1080p.mp4",
            VideoLinkDetector.extractUrlFromSharedText(shared)
        )
        assertNull(VideoLinkDetector.extractUrlFromSharedText("No link here"))
    }

    @Test
    fun `mapHeightToQualityLabel maps resolutions accurately`() {
        assertEquals("360p", VideoLinkDetector.mapHeightToQualityLabel(360))
        assertEquals("480p", VideoLinkDetector.mapHeightToQualityLabel(480))
        assertEquals("720p", VideoLinkDetector.mapHeightToQualityLabel(720))
        assertEquals("1080p", VideoLinkDetector.mapHeightToQualityLabel(1080))
        assertEquals("1440p", VideoLinkDetector.mapHeightToQualityLabel(1440))
        assertEquals("2160p", VideoLinkDetector.mapHeightToQualityLabel(2160))
        assertEquals("Original", VideoLinkDetector.mapHeightToQualityLabel(0))
    }

    @Test
    fun `resolveRelativeUrl resolves HLS relative variant paths`() {
        val base = "https://cdn.example.com/streams/movie/master.m3u8"
        assertEquals(
            "https://cdn.example.com/streams/movie/720p/index.m3u8",
            VideoLinkDetector.resolveRelativeUrl(base, "720p/index.m3u8")
        )
        assertEquals(
            "https://other.example.com/1080p.m3u8",
            VideoLinkDetector.resolveRelativeUrl(base, "https://other.example.com/1080p.m3u8")
        )
    }

    @Test
    fun `storage formatting helpers produce clean human-readable labels`() {
        assertEquals("1.0 MB", StorageManager.formatBytes(1024L * 1024L))
        assertEquals("512 KB/s", StorageManager.formatSpeed(512L * 1024L))
        assertEquals("02:05", StorageManager.formatDuration(125_000L))
        assertEquals("1:01:01", StorageManager.formatDuration(3_661_000L))
        assertEquals("NB_Test_Video.mp4", StorageManager.sanitizeFileName("NB:Test/Video", "mp4"))
    }

    @Test
    fun `download record parses status and stream type safely`() {
        val record = DownloadRecord(
            id = "test-1",
            sourceUrl = "https://cdn.example.com/demo.mp4",
            mediaUrl = "https://cdn.example.com/demo.mp4",
            title = "Demo",
            fileName = "demo.mp4",
            mimeType = "video/mp4",
            qualityLabel = "Original",
            streamType = StreamType.DIRECT_MP4.name,
            status = DownloadStatus.DOWNLOADING.name,
            supportsRange = true
        )
        assertEquals(DownloadStatus.DOWNLOADING, record.downloadStatus)
        assertEquals(StreamType.DIRECT_MP4, record.parsedStreamType)
    }
}
