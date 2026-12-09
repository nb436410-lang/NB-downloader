package com.nb.downloader.storage

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

data class LocalVideoItem(
    val uriString: String,
    val title: String,
    val displayName: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val dateAddedSeconds: Long,
    val isFromNBFolder: Boolean = true
) {
    val resolutionLabel: String
        get() = when {
            height >= 2160 -> "2160p"
            height >= 1440 -> "1440p"
            height >= 1080 -> "1080p"
            height >= 720 -> "720p"
            height >= 480 -> "480p"
            height > 0 -> "${height}p"
            else -> "HD"
        }
}

data class StorageStats(
    val availableBytes: Long,
    val totalBytes: Long,
    val nbVideosCount: Int,
    val nbVideosTotalBytes: Long,
    val tempCacheBytes: Long,
    val targetFolderDisplay: String = "Movies/NB Downloader"
)

class StorageManager(private val context: Context) {

    companion object {
        const val NB_FOLDER_NAME = "NB Downloader"
        val RELATIVE_MOVIES_PATH: String = "${Environment.DIRECTORY_MOVIES}/$NB_FOLDER_NAME"

        fun sanitizeFileName(raw: String, fallbackExt: String = "mp4"): String {
            val cleaned = raw
                .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(80)
            val base = cleaned.ifBlank { "NB_Video_${System.currentTimeMillis()}" }
            return if (base.contains('.')) base else "$base.$fallbackExt"
        }

        fun formatBytes(bytes: Long): String {
            if (bytes < 0L) return "Unknown"
            val kb = 1024.0
            val mb = kb * 1024.0
            val gb = mb * 1024.0
            return when {
                bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
                bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
                bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
                else -> "$bytes B"
            }
        }

        fun formatSpeed(bytesPerSecond: Long): String {
            if (bytesPerSecond <= 0L) return "0 KB/s"
            val kb = 1024.0
            val mb = kb * 1024.0
            return when {
                bytesPerSecond >= mb -> String.format(Locale.US, "%.2f MB/s", bytesPerSecond / mb)
                bytesPerSecond >= kb -> String.format(Locale.US, "%.0f KB/s", bytesPerSecond / kb)
                else -> "$bytesPerSecond B/s"
            }
        }

        fun formatDuration(durationMs: Long): String {
            if (durationMs <= 0L) return "00:00"
            val totalSec = durationMs / 1000
            val hours = totalSec / 3600
            val minutes = (totalSec % 3600) / 60
            val seconds = totalSec % 60
            return if (hours > 0) {
                String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%02d:%02d", minutes, seconds)
            }
        }
    }

    private val tempDir: File
        get() = File(context.cacheDir, "nb_downloads").apply { if (!exists()) mkdirs() }

    fun createTempDownloadFile(downloadId: String, extension: String): File {
        val safeExt = extension.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "").ifBlank { "mp4" }
        return File(tempDir, "${downloadId}.part.$safeExt")
    }

    fun deleteTempFile(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).takeIf { it.exists() }?.delete() }
    }

    suspend fun saveFileToMediaStore(
        sourceFile: File,
        displayName: String,
        mimeType: String
    ): Uri? = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return@withContext null

        val safeName = sanitizeFileName(displayName)
        val safeMime = mimeType.ifBlank { "video/mp4" }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, safeName)
                put(MediaStore.Video.Media.MIME_TYPE, safeMime)
                put(MediaStore.Video.Media.RELATIVE_PATH, RELATIVE_MOVIES_PATH)
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val insertedUri = resolver.insert(collection, values) ?: return@withContext null
            try {
                resolver.openOutputStream(insertedUri)?.use { output ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                } ?: throw IllegalStateException("Unable to open MediaStore output stream")

                val publishValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(insertedUri, publishValues, null, null)
                insertedUri
            } catch (e: Exception) {
                runCatching { resolver.delete(insertedUri, null, null) }
                null
            }
        } else {
            val targetDir = runCatching {
                @Suppress("DEPRECATION")
                val publicMovies = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                val folder = File(publicMovies, NB_FOLDER_NAME)
                if (folder.exists() || folder.mkdirs()) folder else null
            }.getOrNull() ?: File(
                context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir,
                NB_FOLDER_NAME
            ).apply { mkdirs() }

            var destFile = File(targetDir, safeName)
            if (destFile.exists()) {
                val base = safeName.substringBeforeLast('.')
                val ext = safeName.substringAfterLast('.', "mp4")
                destFile = File(targetDir, "${base}_${System.currentTimeMillis()}.$ext")
            }

            runCatching {
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                }
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(destFile.absolutePath),
                    arrayOf(safeMime),
                    null
                )
                Uri.fromFile(destFile)
            }.getOrNull()
        }
    }

    suspend fun listDownloadedVideos(): List<LocalVideoItem> = withContext(Dispatchers.IO) {
        val result = mutableListOf<LocalVideoItem>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            val projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.TITLE,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.WIDTH,
                MediaStore.Video.Media.HEIGHT,
                MediaStore.Video.Media.MIME_TYPE,
                MediaStore.Video.Media.DATE_ADDED,
                MediaStore.Video.Media.RELATIVE_PATH
            )
            val selection = "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?"
            val selectionArgs = arrayOf("%$NB_FOLDER_NAME%")
            val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

            runCatching {
                context.contentResolver.query(
                    collection,
                    projection,
                    selection,
                    selectionArgs,
                    sortOrder
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                    val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                    val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                    val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                    val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                    val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                    val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                    val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val contentUri = ContentUris.withAppendedId(collection, id)
                        val displayName = cursor.getString(nameCol) ?: "Video_$id.mp4"
                        val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                            ?: displayName.substringBeforeLast('.')
                        result += LocalVideoItem(
                            uriString = contentUri.toString(),
                            title = title,
                            displayName = displayName,
                            sizeBytes = cursor.getLong(sizeCol),
                            durationMs = cursor.getLong(durCol),
                            width = cursor.getInt(wCol),
                            height = cursor.getInt(hCol),
                            mimeType = cursor.getString(mimeCol) ?: "video/mp4",
                            dateAddedSeconds = cursor.getLong(dateCol),
                            isFromNBFolder = true
                        )
                    }
                }
            }
        } else {
            val dirs = buildList {
                @Suppress("DEPRECATION")
                add(File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), NB_FOLDER_NAME))
                context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)?.let { add(File(it, NB_FOLDER_NAME)) }
            }.distinctBy { it.absolutePath }

            dirs.forEach { dir ->
                dir.listFiles()?.filter { it.isFile && it.length() > 0L }?.forEach { file ->
                    result += extractMetadataFromFile(file)
                }
            }
            result.sortByDescending { it.dateAddedSeconds }
        }
        result
    }

    suspend fun inspectPickedVideoUri(uri: Uri): LocalVideoItem? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        runCatching {
            var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "Local Video"
            var sizeBytes = 0L
            var mimeType = context.contentResolver.getType(uri) ?: "video/mp4"

            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
                    if (nameIdx >= 0) c.getString(nameIdx)?.let { displayName = it }
                    if (sizeIdx >= 0) sizeBytes = c.getLong(sizeIdx)
                }
            }

            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0

            LocalVideoItem(
                uriString = uri.toString(),
                title = displayName.substringBeforeLast('.'),
                displayName = displayName,
                sizeBytes = sizeBytes,
                durationMs = durationMs,
                width = width,
                height = height,
                mimeType = mimeType,
                dateAddedSeconds = System.currentTimeMillis() / 1000L,
                isFromNBFolder = false
            )
        }.also {
            runCatching { retriever.release() }
        }.getOrNull()
    }

    private fun extractMetadataFromFile(file: File): LocalVideoItem {
        val retriever = MediaMetadataRetriever()
        var durationMs = 0L
        var width = 0
        var height = 0
        runCatching {
            retriever.setDataSource(file.absolutePath)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        }
        runCatching { retriever.release() }

        return LocalVideoItem(
            uriString = Uri.fromFile(file).toString(),
            title = file.nameWithoutExtension,
            displayName = file.name,
            sizeBytes = file.length(),
            durationMs = durationMs,
            width = width,
            height = height,
            mimeType = "video/mp4",
            dateAddedSeconds = file.lastModified() / 1000L,
            isFromNBFolder = true
        )
    }

    suspend fun deleteMediaUri(uriString: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file") {
                val path = uri.path ?: return@runCatching false
                File(path).delete()
            } else {
                context.contentResolver.delete(uri, null, null) > 0
            }
        }.getOrDefault(false)
    }

    suspend fun getStorageStats(videos: List<LocalVideoItem>): StorageStats = withContext(Dispatchers.IO) {
        val statFs = StatFs(Environment.getDataDirectory().path)
        val available = statFs.availableBytes
        val total = statFs.totalBytes
        val cacheBytes = tempDir.listFiles()?.sumOf { it.length() } ?: 0L
        StorageStats(
            availableBytes = available,
            totalBytes = total,
            nbVideosCount = videos.size,
            nbVideosTotalBytes = videos.sumOf { it.sizeBytes },
            tempCacheBytes = cacheBytes
        )
    }

    suspend fun clearOrphanedTempFiles(activePaths: Set<String>): Long = withContext(Dispatchers.IO) {
        var freed = 0L
        tempDir.listFiles()?.forEach { file ->
            if (file.absolutePath !in activePaths) {
                val size = file.length()
                if (file.delete()) freed += size
            }
        }
        freed
    }
}
