package com.sojib.dtube.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

enum class DownloadMediaType {
    VIDEO,
    AUDIO,
    OTHER
}

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val url: String,
    val sourcePageUrl: String? = null,
    val fileName: String,
    val title: String,
    val mimeType: String,
    val mediaType: DownloadMediaType,
    val qualityLabel: String = "Original",
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val localUri: String? = null,
    val localPath: String? = null,
    val treeUri: String? = null,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "browser_history")
data class BrowserHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val visitedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "favorites")
data class FavoriteMediaEntity(
    @PrimaryKey val mediaKey: String,
    val title: String,
    val subtitle: String,
    val mediaType: String, // "AUDIO" or "VIDEO"
    val durationMs: Long = 0L,
    val artworkUri: String? = null,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "recent_plays")
data class RecentPlayEntity(
    @PrimaryKey val mediaKey: String,
    val title: String,
    val subtitle: String,
    val mediaType: String, // "AUDIO" or "VIDEO"
    val lastPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val artworkUri: String? = null,
    val playedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_tracks",
    indices = [Index(value = ["playlistId"])]
)
data class PlaylistTrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val playlistId: Long,
    val mediaUri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkUri: String? = null,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "blocked_domains")
data class BlockedDomainEntity(
    @PrimaryKey val domain: String,
    val category: String, // "ADS", "TRACKERS", "CUSTOM"
    val isEnabled: Boolean = true,
    val hitCount: Long = 0L,
    val isBuiltIn: Boolean = true
)
