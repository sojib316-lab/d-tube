package com.sojib.dtube.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class AudioTrack(
    val id: Long,
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val artworkUri: String?,
    val folderName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val mimeType: String,
    val dateAddedSec: Long
)

data class AlbumGroup(
    val albumId: Long,
    val name: String,
    val artist: String,
    val artworkUri: String?,
    val tracks: List<AudioTrack>
)

data class ArtistGroup(
    val name: String,
    val tracks: List<AudioTrack>
)

data class MediaFolderGroup<T>(
    val folderName: String,
    val items: List<T>
)

data class VideoItem(
    val id: Long,
    val uri: String,
    val title: String,
    val folderName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val dateAddedSec: Long
)

class LocalMediaScanner(private val context: Context) {

    fun hasAudioPermission(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    fun hasVideoPermission(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun scanAudioTracks(): List<AudioTrack> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<AudioTrack>()
        val seenUris = HashSet<String>()

        if (hasAudioPermission()) {
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }
            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.SIZE,
                MediaStore.Audio.Media.MIME_TYPE,
                MediaStore.Audio.Media.DATE_ADDED,
                MediaStore.Audio.Media.DATA
            )
            val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} > 5000"
            val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

            runCatching {
                context.contentResolver.query(collection, projection, selection, null, sortOrder)?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                    val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                    val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                    val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                    val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                    val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                    val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                    val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString()
                        val albumId = cursor.getLong(albumIdCol)
                        val artworkUri = ContentUris.withAppendedId(
                            Uri.parse("content://media/external/audio/albumart"),
                            albumId
                        ).toString()
                        val rawPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                        val folder = rawPath?.let { File(it).parentFile?.name } ?: "Music"
                        val track = AudioTrack(
                            id = id,
                            uri = contentUri,
                            title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "Unknown Track",
                            artist = cursor.getString(artistCol)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Artist",
                            album = cursor.getString(albumCol)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Album",
                            albumId = albumId,
                            artworkUri = artworkUri,
                            folderName = folder,
                            durationMs = cursor.getLong(durCol).coerceAtLeast(0L),
                            sizeBytes = cursor.getLong(sizeCol).coerceAtLeast(0L),
                            mimeType = cursor.getString(mimeCol) ?: "audio/*",
                            dateAddedSec = cursor.getLong(dateCol)
                        )
                        if (seenUris.add(track.uri)) {
                            tracks.add(track)
                        }
                    }
                }
            }
        }

        // Also include audio files saved in D Tube's app-private downloads folder (zero-permission access)
        val dtubeAudioDir = File(context.getExternalFilesDir(null), "DTube/Audio")
        if (dtubeAudioDir.exists()) {
            dtubeAudioDir.listFiles()?.filter { it.isFile && !it.name.endsWith(".part") }?.forEach { file ->
                val uri = Uri.fromFile(file).toString()
                if (seenUris.add(uri)) {
                    val meta = extractAudioMetadata(file)
                    tracks.add(
                        AudioTrack(
                            id = file.absolutePath.hashCode().toLong(),
                            uri = uri,
                            title = meta.first ?: file.nameWithoutExtension,
                            artist = meta.second ?: "D Tube Download",
                            album = meta.third ?: "Downloads",
                            albumId = -1L,
                            artworkUri = null,
                            folderName = "DTube Audio",
                            durationMs = meta.fourth,
                            sizeBytes = file.length(),
                            mimeType = "audio/*",
                            dateAddedSec = file.lastModified() / 1000L
                        )
                    )
                }
            }
        }
        tracks
    }

    suspend fun scanVideos(): List<VideoItem> = withContext(Dispatchers.IO) {
        val videos = mutableListOf<VideoItem>()
        val seenUris = HashSet<String>()

        if (hasVideoPermission()) {
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }
            val projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.TITLE,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.WIDTH,
                MediaStore.Video.Media.HEIGHT,
                MediaStore.Video.Media.MIME_TYPE,
                MediaStore.Video.Media.DATE_ADDED,
                MediaStore.Video.Media.DATA
            )
            val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

            runCatching {
                context.contentResolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                    val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
                    val displayCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                    val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                    val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                    val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                    val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                    val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                    val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                    val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val contentUri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id).toString()
                        val rawPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                        val folder = rawPath?.let { File(it).parentFile?.name } ?: "Videos"
                        val title = cursor.getString(displayCol)?.takeIf { it.isNotBlank() }
                            ?: cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                            ?: "Video $id"
                        val item = VideoItem(
                            id = id,
                            uri = contentUri,
                            title = title,
                            folderName = folder,
                            durationMs = cursor.getLong(durCol).coerceAtLeast(0L),
                            sizeBytes = cursor.getLong(sizeCol).coerceAtLeast(0L),
                            width = cursor.getInt(widthCol),
                            height = cursor.getInt(heightCol),
                            mimeType = cursor.getString(mimeCol) ?: "video/mp4",
                            dateAddedSec = cursor.getLong(dateCol)
                        )
                        if (seenUris.add(item.uri)) {
                            videos.add(item)
                        }
                    }
                }
            }
        }

        // Also include videos downloaded into D Tube's app folder
        val dtubeVideoDir = File(context.getExternalFilesDir(null), "DTube/Videos")
        if (dtubeVideoDir.exists()) {
            dtubeVideoDir.listFiles()?.filter { it.isFile && !it.name.endsWith(".part") }?.forEach { file ->
                val uri = Uri.fromFile(file).toString()
                if (seenUris.add(uri)) {
                    val dur = extractVideoDuration(file)
                    videos.add(
                        VideoItem(
                            id = file.absolutePath.hashCode().toLong(),
                            uri = uri,
                            title = file.nameWithoutExtension,
                            folderName = "DTube Videos",
                            durationMs = dur,
                            sizeBytes = file.length(),
                            width = 0,
                            height = 0,
                            mimeType = "video/mp4",
                            dateAddedSec = file.lastModified() / 1000L
                        )
                    )
                }
            }
        }
        videos
    }

    suspend fun loadVideoThumbnail(uriString: String): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(uriString)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content") {
                context.contentResolver.loadThumbnail(uri, Size(320, 180), null)
            } else {
                val retriever = MediaMetadataRetriever()
                try {
                    if (uri.scheme == "file" && uri.path != null) {
                        retriever.setDataSource(uri.path)
                    } else {
                        retriever.setDataSource(context, uri)
                    }
                    retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } finally {
                    retriever.release()
                }
            }
        }.getOrNull()
    }

    private data class Quad(val first: String?, val second: String?, val third: String?, val fourth: Long)

    private fun extractAudioMetadata(file: File): Quad {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            Quad(title, artist, album, duration)
        } catch (_: Exception) {
            Quad(null, null, null, 0L)
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractVideoDuration(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }
}
