package com.nb.downloader.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELED
}

enum class StreamType {
    DIRECT_MP4,
    HLS_M3U8,
    DIRECT_VIDEO
}

@Entity(tableName = "downloads")
data class DownloadRecord(
    @PrimaryKey val id: String,
    val sourceUrl: String,
    val mediaUrl: String,
    val title: String,
    val fileName: String,
    val mimeType: String,
    val qualityLabel: String,
    val streamType: String,
    val status: String,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val speedBytesPerSec: Long = 0L,
    val progressPercent: Int = 0,
    val supportsRange: Boolean = false,
    val localMediaUri: String? = null,
    val tempFilePath: String? = null,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val downloadStatus: DownloadStatus
        get() = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.FAILED)

    val parsedStreamType: StreamType
        get() = runCatching { StreamType.valueOf(streamType) }.getOrDefault(StreamType.DIRECT_VIDEO)
}

@Entity(tableName = "playback_positions")
data class PlaybackPositionEntity(
    @PrimaryKey val mediaUri: String,
    val title: String,
    val positionMs: Long,
    val durationMs: Long,
    val playbackSpeed: Float = 1.0f,
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAllDownloads(): Flow<List<DownloadRecord>>

    @Query("SELECT * FROM downloads WHERE status IN ('QUEUED', 'DOWNLOADING', 'PAUSED') ORDER BY createdAt DESC")
    fun observeActiveDownloads(): Flow<List<DownloadRecord>>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadRecord?

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<DownloadRecord?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: DownloadRecord)

    @Query(
        """
        UPDATE downloads
        SET status = :status,
            bytesDownloaded = :bytesDownloaded,
            totalBytes = :totalBytes,
            speedBytesPerSec = :speedBytesPerSec,
            progressPercent = :progressPercent,
            supportsRange = :supportsRange,
            updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun updateProgress(
        id: String,
        status: String,
        bytesDownloaded: Long,
        totalBytes: Long,
        speedBytesPerSec: Long,
        progressPercent: Int,
        supportsRange: Boolean,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE downloads
        SET status = :status,
            speedBytesPerSec = 0,
            errorMessage = :errorMessage,
            updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun updateStatus(
        id: String,
        status: String,
        errorMessage: String? = null,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE downloads
        SET status = 'COMPLETED',
            bytesDownloaded = :finalBytes,
            totalBytes = :finalBytes,
            speedBytesPerSec = 0,
            progressPercent = 100,
            localMediaUri = :localMediaUri,
            tempFilePath = NULL,
            errorMessage = NULL,
            updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun markCompleted(
        id: String,
        finalBytes: Long,
        localMediaUri: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("SELECT tempFilePath FROM downloads WHERE tempFilePath IS NOT NULL AND status IN ('QUEUED', 'DOWNLOADING', 'PAUSED')")
    suspend fun getActiveTempPaths(): List<String>

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM downloads WHERE status IN ('COMPLETED', 'FAILED', 'CANCELED')")
    suspend fun clearFinishedHistory()
}

@Dao
interface PlaybackPositionDao {
    @Query("SELECT * FROM playback_positions ORDER BY updatedAt DESC")
    fun observeAllPositions(): Flow<List<PlaybackPositionEntity>>

    @Query("SELECT * FROM playback_positions WHERE mediaUri = :mediaUri LIMIT 1")
    suspend fun getPosition(mediaUri: String): PlaybackPositionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PlaybackPositionEntity)

    @Query("DELETE FROM playback_positions WHERE mediaUri = :mediaUri")
    suspend fun deleteByUri(mediaUri: String)
}

@Database(
    entities = [DownloadRecord::class, PlaybackPositionEntity::class],
    version = 1,
    exportSchema = false
)
abstract class NBDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun playbackPositionDao(): PlaybackPositionDao

    companion object {
        @Volatile
        private var INSTANCE: NBDatabase? = null

        fun getInstance(context: Context): NBDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NBDatabase::class.java,
                    "nb_downloader.db"
                ).fallbackToDestructiveMigration(dropAllTables = false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
