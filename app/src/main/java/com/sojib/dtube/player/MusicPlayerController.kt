package com.sojib.dtube.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.sojib.dtube.data.AudioTrack
import com.sojib.dtube.database.MediaLibraryDao
import com.sojib.dtube.database.RecentPlayEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class MusicPlayerState(
    val currentTrack: AudioTrack? = null,
    val queue: List<AudioTrack> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerRemainingMs: Long = 0L,
    val errorMessage: String? = null
)

class MusicPlayerController(
    private val context: Context,
    private val mediaLibraryDao: MediaLibraryDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var sleepTimerJob: Job? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(MusicPlayerState())
    val state: StateFlow<MusicPlayerState> = _state.asStateFlow()

    private val trackLookup = LinkedHashMap<String, AudioTrack>()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncCurrentTrackFromController()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val ctrl = mediaController ?: return
            _state.update {
                it.copy(
                    durationMs = ctrl.duration.coerceAtLeast(it.currentTrack?.durationMs ?: 0L),
                    positionMs = ctrl.currentPosition.coerceAtLeast(0L)
                )
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _state.update { it.copy(repeatMode = repeatMode) }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update {
                it.copy(
                    isPlaying = false,
                    errorMessage = error.localizedMessage ?: "Audio playback error. File may be corrupted or unsupported."
                )
            }
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val sessionToken = SessionToken(context, ComponentName(context, DTubePlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching {
                val ctrl = future.get()
                mediaController = ctrl
                ctrl.addListener(playerListener)
                syncCurrentTrackFromController()
                startProgressLoop()
            }
        }, MoreExecutors.directExecutor())
    }

    fun playTrack(track: AudioTrack, queue: List<AudioTrack>) {
        connect()
        val effectiveQueue = if (queue.any { it.uri == track.uri }) queue else listOf(track)
        trackLookup.clear()
        effectiveQueue.forEach { trackLookup[it.uri] = it }

        val startIndex = effectiveQueue.indexOfFirst { it.uri == track.uri }.coerceAtLeast(0)
        val mediaItems = effectiveQueue.map { toMediaItem(it) }

        val ctrl = mediaController
        if (ctrl != null) {
            ctrl.setMediaItems(mediaItems, startIndex, 0L)
            ctrl.prepare()
            ctrl.play()
            _state.update {
                it.copy(
                    currentTrack = track,
                    queue = effectiveQueue,
                    currentIndex = startIndex,
                    isPlaying = true,
                    durationMs = track.durationMs,
                    positionMs = 0L,
                    errorMessage = null
                )
            }
            recordRecentPlay(track)
        } else {
            // Controller still connecting; wait briefly then play
            scope.launch {
                repeat(20) {
                    delay(100)
                    val ready = mediaController
                    if (ready != null) {
                        ready.setMediaItems(mediaItems, startIndex, 0L)
                        ready.prepare()
                        ready.play()
                        _state.update {
                            it.copy(
                                currentTrack = track,
                                queue = effectiveQueue,
                                currentIndex = startIndex,
                                isPlaying = true,
                                durationMs = track.durationMs,
                                positionMs = 0L,
                                errorMessage = null
                            )
                        }
                        recordRecentPlay(track)
                        return@launch
                    }
                }
            }
        }
    }

    fun addToQueue(track: AudioTrack) {
        val ctrl = mediaController ?: return
        trackLookup[track.uri] = track
        ctrl.addMediaItem(toMediaItem(track))
        _state.update { current ->
            val updated = current.queue + track
            current.copy(queue = updated)
        }
    }

    fun removeFromQueue(index: Int) {
        val ctrl = mediaController ?: return
        if (index < 0 || index >= ctrl.mediaItemCount) return
        ctrl.removeMediaItem(index)
        _state.update { current ->
            val mutable = current.queue.toMutableList()
            if (index in mutable.indices) mutable.removeAt(index)
            current.copy(
                queue = mutable,
                currentIndex = ctrl.currentMediaItemIndex
            )
        }
    }

    fun jumpToQueueIndex(index: Int) {
        val ctrl = mediaController ?: return
        if (index in 0 until ctrl.mediaItemCount) {
            ctrl.seekToDefaultPosition(index)
            ctrl.play()
        }
    }

    fun togglePlayPause() {
        val ctrl = mediaController ?: return
        if (ctrl.isPlaying) ctrl.pause() else {
            if (ctrl.playbackState == Player.STATE_IDLE) ctrl.prepare()
            ctrl.play()
        }
    }

    fun skipNext() {
        val ctrl = mediaController ?: return
        if (ctrl.hasNextMediaItem()) {
            ctrl.seekToNextMediaItem()
            ctrl.play()
        }
    }

    fun skipPrevious() {
        val ctrl = mediaController ?: return
        if (ctrl.currentPosition > 3000L) {
            ctrl.seekTo(0L)
        } else if (ctrl.hasPreviousMediaItem()) {
            ctrl.seekToPreviousMediaItem()
            ctrl.play()
        } else {
            ctrl.seekTo(0L)
        }
    }

    fun seekTo(positionMs: Long) {
        mediaController?.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun toggleShuffle() {
        val ctrl = mediaController ?: return
        ctrl.shuffleModeEnabled = !ctrl.shuffleModeEnabled
        _state.update { it.copy(shuffleEnabled = ctrl.shuffleModeEnabled) }
    }

    fun cycleRepeatMode() {
        val ctrl = mediaController ?: return
        val next = when (ctrl.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        ctrl.repeatMode = next
        _state.update { it.copy(repeatMode = next) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        mediaController?.setPlaybackSpeed(clamped)
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _state.update { it.copy(sleepTimerRemainingMs = 0L) }
            return
        }
        var remaining = minutes * 60_000L
        _state.update { it.copy(sleepTimerRemainingMs = remaining) }
        sleepTimerJob = scope.launch {
            while (remaining > 0L && isActive) {
                delay(1000L)
                remaining -= 1000L
                _state.update { it.copy(sleepTimerRemainingMs = remaining.coerceAtLeast(0L)) }
            }
            if (isActive && remaining <= 0L) {
                mediaController?.pause()
                _state.update { it.copy(sleepTimerRemainingMs = 0L) }
            }
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        _state.update { it.copy(sleepTimerRemainingMs = 0L) }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val ctrl = mediaController
                if (ctrl != null && ctrl.isPlaying) {
                    _state.update {
                        it.copy(
                            positionMs = ctrl.currentPosition.coerceAtLeast(0L),
                            durationMs = ctrl.duration.coerceAtLeast(it.currentTrack?.durationMs ?: 0L)
                        )
                    }
                }
                delay(400L)
            }
        }
    }

    private fun syncCurrentTrackFromController() {
        val ctrl = mediaController ?: return
        val item = ctrl.currentMediaItem
        val uriStr = item?.mediaId
        val track = uriStr?.let { trackLookup[it] } ?: item?.let {
            AudioTrack(
                id = it.mediaId.hashCode().toLong(),
                uri = it.mediaId,
                title = it.mediaMetadata.title?.toString() ?: "Unknown Track",
                artist = it.mediaMetadata.artist?.toString() ?: "Unknown Artist",
                album = it.mediaMetadata.albumTitle?.toString() ?: "Unknown Album",
                albumId = -1L,
                artworkUri = it.mediaMetadata.artworkUri?.toString(),
                folderName = "Music",
                durationMs = ctrl.duration.coerceAtLeast(0L),
                sizeBytes = 0L,
                mimeType = "audio/*",
                dateAddedSec = 0L
            )
        }
        _state.update {
            it.copy(
                currentTrack = track,
                currentIndex = ctrl.currentMediaItemIndex,
                isPlaying = ctrl.isPlaying,
                shuffleEnabled = ctrl.shuffleModeEnabled,
                repeatMode = ctrl.repeatMode,
                durationMs = ctrl.duration.coerceAtLeast(track?.durationMs ?: 0L),
                positionMs = ctrl.currentPosition.coerceAtLeast(0L)
            )
        }
        if (track != null) recordRecentPlay(track)
    }

    private fun recordRecentPlay(track: AudioTrack) {
        scope.launch(Dispatchers.IO) {
            mediaLibraryDao.upsertRecentPlay(
                RecentPlayEntity(
                    mediaKey = track.uri,
                    title = track.title,
                    subtitle = track.artist,
                    mediaType = "AUDIO",
                    lastPositionMs = 0L,
                    durationMs = track.durationMs,
                    artworkUri = track.artworkUri
                )
            )
        }
    }

    private fun toMediaItem(track: AudioTrack): MediaItem {
        val extras = Bundle().apply {
            putString("folder", track.folderName)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setArtworkUri(track.artworkUri?.let { Uri.parse(it) })
            .setExtras(extras)
            .build()

        return MediaItem.Builder()
            .setMediaId(track.uri)
            .setUri(Uri.parse(track.uri))
            .setMediaMetadata(metadata)
            .build()
    }
}
