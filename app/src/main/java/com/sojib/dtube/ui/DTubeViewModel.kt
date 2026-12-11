package com.sojib.dtube.ui

import android.app.Application
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sojib.dtube.DTubeApplication
import com.sojib.dtube.data.AppSettings
import com.sojib.dtube.data.AudioTrack
import com.sojib.dtube.data.ManagedFile
import com.sojib.dtube.data.VideoItem
import com.sojib.dtube.data.VideoQualityPreference
import com.sojib.dtube.database.BlockedDomainEntity
import com.sojib.dtube.database.BrowserHistoryEntity
import com.sojib.dtube.database.DownloadEntity
import com.sojib.dtube.database.FavoriteMediaEntity
import com.sojib.dtube.database.PlaylistEntity
import com.sojib.dtube.database.PlaylistTrackEntity
import com.sojib.dtube.database.RecentPlayEntity
import com.sojib.dtube.downloader.DetectedMediaOption
import com.sojib.dtube.downloader.UrlAnalysisResult
import com.sojib.dtube.player.MusicPlayerState
import com.sojib.dtube.ui.theme.ThemeMode
import com.sojib.dtube.utils.FormatUtils
import com.sojib.dtube.utils.StorageStats
import com.sojib.dtube.utils.StorageUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DTubeViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as DTubeApplication).container

    val settings: StateFlow<AppSettings> = container.settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val downloads: StateFlow<List<DownloadEntity>> = container.downloadController.allDownloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val browserHistory: StateFlow<List<BrowserHistoryEntity>> = container.database.browserHistoryDao().observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favorites: StateFlow<List<FavoriteMediaEntity>> = container.database.mediaLibraryDao().observeFavorites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentPlays: StateFlow<List<RecentPlayEntity>> = container.database.mediaLibraryDao().observeRecentPlays()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<PlaylistEntity>> = container.database.mediaLibraryDao().observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val blockedDomains: StateFlow<List<BlockedDomainEntity>> = container.shieldsEngine.blockedDomainsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val musicPlayerState: StateFlow<MusicPlayerState> = container.musicPlayerController.state

    private val _urlInput = MutableStateFlow("")
    val urlInput: StateFlow<String> = _urlInput.asStateFlow()

    private val _isAnalyzing = MutableStateFlow(false)
    val isAnalyzing: StateFlow<Boolean> = _isAnalyzing.asStateFlow()

    private val _analysisResult = MutableStateFlow<UrlAnalysisResult?>(null)
    val analysisResult: StateFlow<UrlAnalysisResult?> = _analysisResult.asStateFlow()

    private val _audioTracks = MutableStateFlow<List<AudioTrack>>(emptyList())
    val audioTracks: StateFlow<List<AudioTrack>> = _audioTracks.asStateFlow()

    private val _isScanningAudio = MutableStateFlow(false)
    val isScanningAudio: StateFlow<Boolean> = _isScanningAudio.asStateFlow()

    private val _videoItems = MutableStateFlow<List<VideoItem>>(emptyList())
    val videoItems: StateFlow<List<VideoItem>> = _videoItems.asStateFlow()

    private val _isScanningVideos = MutableStateFlow(false)
    val isScanningVideos: StateFlow<Boolean> = _isScanningVideos.asStateFlow()

    private val _managedFiles = MutableStateFlow<List<ManagedFile>>(emptyList())
    val managedFiles: StateFlow<List<ManagedFile>> = _managedFiles.asStateFlow()

    private val _storageStats = MutableStateFlow(StorageUtils.getDeviceStorageStats(0L))
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents = _toastEvents.asSharedFlow()

    val mediaLibraryDao get() = container.database.mediaLibraryDao()
    val browserHistoryDao get() = container.database.browserHistoryDao()
    val shieldsEngine get() = container.shieldsEngine
    val mediaScanner get() = container.mediaScanner

    init {
        container.musicPlayerController.connect()
        container.downloadController.recoverInterruptedOnStartup()
        refreshMediaAndFiles()
    }

    fun updateUrlInput(value: String) {
        _urlInput.value = value
    }

    fun clearAnalysis() {
        _analysisResult.value = null
    }

    fun analyzeUrl(rawUrl: String = _urlInput.value) {
        val trimmed = rawUrl.trim()
        _urlInput.value = trimmed
        if (trimmed.isBlank()) {
            _analysisResult.value = UrlAnalysisResult.Error("Please paste or type a media URL first.")
            return
        }
        viewModelScope.launch {
            _isAnalyzing.value = true
            _analysisResult.value = null
            _analysisResult.value = container.urlAnalyzer.analyze(trimmed)
            _isAnalyzing.value = false
        }
    }

    fun startDownload(option: DetectedMediaOption, sourcePageUrl: String? = null) {
        viewModelScope.launch {
            container.downloadController.startDownload(option, sourcePageUrl)
            _analysisResult.value = null
            _toastEvents.tryEmit("Download started: ${option.fileName}")
        }
    }

    fun pauseDownload(id: Long) = container.downloadController.pauseDownload(id)
    fun resumeDownload(id: Long) = container.downloadController.resumeDownload(id)
    fun retryDownload(id: Long) = container.downloadController.retryDownload(id)
    fun cancelDownload(id: Long) = container.downloadController.cancelDownload(id)
    fun deleteDownload(entity: DownloadEntity, deleteFile: Boolean = false) {
        container.downloadController.deleteDownload(entity, deleteFile)
        refreshFiles()
    }

    fun refreshMediaAndFiles() {
        refreshAudioLibrary()
        refreshVideoLibrary()
        refreshFiles()
    }

    fun refreshAudioLibrary() {
        viewModelScope.launch {
            _isScanningAudio.value = true
            _audioTracks.value = container.mediaScanner.scanAudioTracks()
            _isScanningAudio.value = false
        }
    }

    fun refreshVideoLibrary() {
        viewModelScope.launch {
            _isScanningVideos.value = true
            _videoItems.value = container.mediaScanner.scanVideos()
            _isScanningVideos.value = false
        }
    }

    fun refreshFiles() {
        viewModelScope.launch {
            val currentSettings = container.settingsRepository.settingsFlow.first()
            val allDownloads = downloads.value
            val files = container.fileManagerRepository.loadFilesIncludingDownloads(
                treeUriString = currentSettings.downloadFolderUri,
                completedDownloads = allDownloads
            )
            _managedFiles.value = files
            _storageStats.value = container.fileManagerRepository.getStorageStats(files)
        }
    }

    fun renameManagedFile(file: ManagedFile, newName: String) {
        viewModelScope.launch {
            val ok = container.fileManagerRepository.renameFile(file, newName)
            _toastEvents.tryEmit(if (ok) "File renamed" else "Could not rename file")
            refreshMediaAndFiles()
        }
    }

    fun deleteManagedFile(file: ManagedFile) {
        viewModelScope.launch {
            val ok = container.fileManagerRepository.deleteFile(file)
            _toastEvents.tryEmit(if (ok) "File deleted" else "Could not delete file")
            refreshMediaAndFiles()
        }
    }

    // Music player controls
    fun playAudioTrack(track: AudioTrack, queue: List<AudioTrack>) {
        container.musicPlayerController.playTrack(track, queue)
        container.musicPlayerController.setPlaybackSpeed(settings.value.defaultPlaybackSpeed)
    }

    fun playPickedAudioUri(uri: Uri, title: String) {
        val track = AudioTrack(
            id = uri.toString().hashCode().toLong(),
            uri = uri.toString(),
            title = title,
            artist = "Selected Audio",
            album = "Device File",
            albumId = -1L,
            artworkUri = null,
            folderName = "Device",
            durationMs = 0L,
            sizeBytes = 0L,
            mimeType = "audio/*",
            dateAddedSec = System.currentTimeMillis() / 1000L
        )
        playAudioTrack(track, listOf(track))
    }

    fun toggleMusicPlayPause() = container.musicPlayerController.togglePlayPause()
    fun skipNextTrack() = container.musicPlayerController.skipNext()
    fun skipPrevTrack() = container.musicPlayerController.skipPrevious()
    fun seekMusicTo(ms: Long) = container.musicPlayerController.seekTo(ms)
    fun toggleMusicShuffle() = container.musicPlayerController.toggleShuffle()
    fun cycleMusicRepeat() = container.musicPlayerController.cycleRepeatMode()
    fun setMusicSpeed(speed: Float) = container.musicPlayerController.setPlaybackSpeed(speed)
    fun addToMusicQueue(track: AudioTrack) {
        container.musicPlayerController.addToQueue(track)
        _toastEvents.tryEmit("Added \"${track.title}\" to queue")
    }
    fun removeFromMusicQueue(index: Int) = container.musicPlayerController.removeFromQueue(index)
    fun jumpToMusicQueueIndex(index: Int) = container.musicPlayerController.jumpToQueueIndex(index)
    fun startSleepTimer(minutes: Int) {
        container.musicPlayerController.startSleepTimer(minutes)
        if (minutes > 0) _toastEvents.tryEmit("Sleep timer set for $minutes min")
    }
    fun cancelSleepTimer() = container.musicPlayerController.cancelSleepTimer()
    fun clearMusicError() = container.musicPlayerController.clearError()

    // Favorites & Playlists
    fun toggleFavorite(
        mediaKey: String,
        title: String,
        subtitle: String,
        mediaType: String,
        durationMs: Long,
        artworkUri: String? = null
    ) {
        viewModelScope.launch {
            val dao = container.database.mediaLibraryDao()
            if (dao.isFavorite(mediaKey)) {
                dao.deleteFavorite(mediaKey)
            } else {
                dao.upsertFavorite(
                    FavoriteMediaEntity(
                        mediaKey = mediaKey,
                        title = title,
                        subtitle = subtitle,
                        mediaType = mediaType,
                        durationMs = durationMs,
                        artworkUri = artworkUri
                    )
                )
            }
        }
    }

    fun createPlaylist(name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            container.database.mediaLibraryDao().insertPlaylist(PlaylistEntity(name = clean))
            _toastEvents.tryEmit("Playlist \"$clean\" created")
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            val dao = container.database.mediaLibraryDao()
            dao.deleteTracksForPlaylist(playlistId)
            dao.deletePlaylist(playlistId)
        }
    }

    fun observePlaylistTracks(playlistId: Long): Flow<List<PlaylistTrackEntity>> {
        return container.database.mediaLibraryDao().observePlaylistTracks(playlistId)
    }

    fun addTrackToPlaylist(playlistId: Long, track: AudioTrack) {
        viewModelScope.launch {
            container.database.mediaLibraryDao().insertPlaylistTrack(
                PlaylistTrackEntity(
                    playlistId = playlistId,
                    mediaUri = track.uri,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    durationMs = track.durationMs,
                    artworkUri = track.artworkUri
                )
            )
            _toastEvents.tryEmit("Added to playlist")
        }
    }

    fun removeTrackFromPlaylist(trackId: Long) {
        viewModelScope.launch {
            container.database.mediaLibraryDao().deletePlaylistTrack(trackId)
        }
    }

    // Shields & Browser
    fun setShieldsEnabled(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setShieldsEnabled(enabled) }
    }

    fun setBlockTrackers(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setBlockTrackers(enabled) }
    }

    fun toggleBlockedDomain(domain: String, enabled: Boolean) = container.shieldsEngine.toggleDomain(domain, enabled)
    fun addCustomBlockedDomain(domain: String) = container.shieldsEngine.addCustomDomain(domain)
    fun deleteCustomBlockedDomain(domain: String) = container.shieldsEngine.deleteCustomDomain(domain)
    fun resetShieldsStats() = container.shieldsEngine.resetStats()

    fun clearBrowsingData() {
        viewModelScope.launch {
            runCatching {
                CookieManager.getInstance().removeAllCookies(null)
                WebStorage.getInstance().deleteAllData()
            }
            container.database.browserHistoryDao().clearAll()
            _toastEvents.tryEmit("Browser history & cookies cleared")
        }
    }

    // Settings
    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { container.settingsRepository.setThemeMode(mode) }
    }

    fun setDownloadFolder(uri: String?, label: String) {
        viewModelScope.launch {
            container.settingsRepository.setDownloadFolder(uri, label)
            refreshFiles()
        }
    }

    fun setDefaultVideoQuality(quality: VideoQualityPreference) {
        viewModelScope.launch { container.settingsRepository.setDefaultVideoQuality(quality) }
    }

    fun setDownloadNotifications(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setDownloadNotifications(enabled) }
    }

    fun setResumeVideoPosition(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setResumeVideoPosition(enabled) }
    }

    fun setPauseOnHeadsetDisconnect(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setPauseOnHeadsetDisconnect(enabled) }
    }

    fun setDefaultPlaybackSpeed(speed: Float) {
        viewModelScope.launch { container.settingsRepository.setDefaultPlaybackSpeed(speed) }
    }

    fun setJavascriptEnabled(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setJavascriptEnabled(enabled) }
    }

    fun setSafeBrowsingEnabled(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setSafeBrowsingEnabled(enabled) }
    }

    fun clearAppCache() {
        viewModelScope.launch {
            val freed = container.fileManagerRepository.clearAppCache()
            _toastEvents.tryEmit("Cleared ${FormatUtils.formatBytes(freed)} cache")
            refreshFiles()
        }
    }

    fun showMessage(msg: String) {
        _toastEvents.tryEmit(msg)
    }

    class Factory(private val application: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DTubeViewModel(application) as T
        }
    }
}
