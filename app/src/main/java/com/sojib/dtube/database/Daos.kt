package com.sojib.dtube.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAllDownloads(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE status = :status ORDER BY createdAt DESC")
    fun observeDownloadsByStatus(status: DownloadStatus): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun getDownloadById(id: Long): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE status = 'DOWNLOADING' OR status = 'QUEUED'")
    suspend fun getActiveDownloads(): List<DownloadEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(download: DownloadEntity): Long

    @Update
    suspend fun update(download: DownloadEntity)

    @Query(
        "UPDATE downloads SET status = :status, downloadedBytes = :downloaded, totalBytes = :total, speedBytesPerSec = :speed, errorMessage = :error, updatedAt = :updatedAt WHERE id = :id"
    )
    suspend fun updateProgress(
        id: Long,
        status: DownloadStatus,
        downloaded: Long,
        total: Long,
        speed: Long,
        error: String?,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        "UPDATE downloads SET status = :status, localUri = :localUri, localPath = :localPath, fileName = :fileName, downloadedBytes = :downloaded, totalBytes = :total, speedBytesPerSec = 0, errorMessage = NULL, updatedAt = :updatedAt WHERE id = :id"
    )
    suspend fun markCompleted(
        id: Long,
        status: DownloadStatus = DownloadStatus.COMPLETED,
        localUri: String?,
        localPath: String?,
        fileName: String,
        downloaded: Long,
        total: Long,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE downloads SET status = 'PAUSED', speedBytesPerSec = 0, updatedAt = :updatedAt WHERE status = 'DOWNLOADING'")
    suspend fun pauseInterruptedDownloads(updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM downloads WHERE status = 'COMPLETED'")
    suspend fun clearCompleted()
}

@Dao
interface BrowserHistoryDao {
    @Query("SELECT * FROM browser_history ORDER BY visitedAt DESC LIMIT 200")
    fun observeHistory(): Flow<List<BrowserHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: BrowserHistoryEntity)

    @Query("DELETE FROM browser_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM browser_history")
    suspend fun clearAll()
}

@Dao
interface MediaLibraryDao {
    @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
    fun observeFavorites(): Flow<List<FavoriteMediaEntity>>

    @Query("SELECT * FROM favorites WHERE mediaType = :type ORDER BY addedAt DESC")
    fun observeFavoritesByType(type: String): Flow<List<FavoriteMediaEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE mediaKey = :mediaKey)")
    fun observeIsFavorite(mediaKey: String): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE mediaKey = :mediaKey)")
    suspend fun isFavorite(mediaKey: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFavorite(favorite: FavoriteMediaEntity)

    @Query("DELETE FROM favorites WHERE mediaKey = :mediaKey")
    suspend fun deleteFavorite(mediaKey: String)

    @Query("SELECT * FROM recent_plays ORDER BY playedAt DESC LIMIT 50")
    fun observeRecentPlays(): Flow<List<RecentPlayEntity>>

    @Query("SELECT * FROM recent_plays WHERE mediaType = :type ORDER BY playedAt DESC LIMIT 30")
    fun observeRecentPlaysByType(type: String): Flow<List<RecentPlayEntity>>

    @Query("SELECT * FROM recent_plays WHERE mediaKey = :mediaKey")
    suspend fun getRecentPlay(mediaKey: String): RecentPlayEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecentPlay(recent: RecentPlayEntity)

    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun deleteTracksForPlaylist(playlistId: Long)

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY addedAt ASC")
    fun observePlaylistTracks(playlistId: Long): Flow<List<PlaylistTrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistTrack(track: PlaylistTrackEntity)

    @Query("DELETE FROM playlist_tracks WHERE id = :trackId")
    suspend fun deletePlaylistTrack(trackId: Long)
}

@Dao
interface ShieldsDao {
    @Query("SELECT * FROM blocked_domains ORDER BY isBuiltIn ASC, domain ASC")
    fun observeBlockedDomains(): Flow<List<BlockedDomainEntity>>

    @Query("SELECT * FROM blocked_domains WHERE isEnabled = 1")
    suspend fun getEnabledDomains(): List<BlockedDomainEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(domains: List<BlockedDomainEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDomain(domain: BlockedDomainEntity)

    @Query("UPDATE blocked_domains SET isEnabled = :enabled WHERE domain = :domain")
    suspend fun setDomainEnabled(domain: String, enabled: Boolean)

    @Query("UPDATE blocked_domains SET hitCount = hitCount + 1 WHERE domain = :domain")
    suspend fun incrementHit(domain: String)

    @Query("DELETE FROM blocked_domains WHERE domain = :domain AND isBuiltIn = 0")
    suspend fun deleteCustomDomain(domain: String)

    @Query("UPDATE blocked_domains SET hitCount = 0")
    suspend fun resetHitCounts()
}
