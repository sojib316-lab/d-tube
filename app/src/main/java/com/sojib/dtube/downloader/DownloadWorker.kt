package com.sojib.dtube.downloader

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.example.R
import com.sojib.dtube.DTubeApplication
import com.sojib.dtube.MainActivity
import com.sojib.dtube.database.DownloadEntity
import com.sojib.dtube.database.DownloadMediaType
import com.sojib.dtube.database.DownloadStatus
import com.sojib.dtube.utils.FormatUtils
import com.sojib.dtube.utils.NetworkUtils
import com.sojib.dtube.utils.StorageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

class DownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val downloadId = inputData.getLong(KEY_DOWNLOAD_ID, -1L)
        if (downloadId <= 0L) return@withContext Result.failure()

        val app = applicationContext as DTubeApplication
        val dao = app.container.database.downloadDao()
        val settings = app.container.settingsRepository.settingsFlow.first()
        val entity = dao.getDownloadById(downloadId) ?: return@withContext Result.failure()

        if (!NetworkUtils.isNetworkAvailable(applicationContext)) {
            dao.updateProgress(
                id = downloadId,
                status = DownloadStatus.FAILED,
                downloaded = entity.downloadedBytes,
                total = entity.totalBytes,
                speed = 0L,
                error = "Network unavailable. Reconnect and tap Retry."
            )
            return@withContext Result.failure()
        }

        val partialDir = File(applicationContext.cacheDir, "dtube_partial").apply { if (!exists()) mkdirs() }
        val partFile = File(partialDir, "dl_${downloadId}.part")
        val existingBytes = if (partFile.exists()) partFile.length() else 0L

        runCatching {
            setForeground(createForegroundInfo(entity.title, 0, entity.totalBytes <= 0L, downloadId.toInt()))
        }

        dao.updateProgress(
            id = downloadId,
            status = DownloadStatus.DOWNLOADING,
            downloaded = existingBytes,
            total = entity.totalBytes,
            speed = 0L,
            error = null
        )

        try {
            val requestBuilder = Request.Builder()
                .url(entity.url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) DTube/1.0")
            if (existingBytes > 0L) {
                requestBuilder.header("Range", "bytes=$existingBytes-")
            }

            client.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful && response.code != 206) {
                    if (response.code == 416 && existingBytes > 0L) {
                        partFile.delete()
                    }
                    dao.updateProgress(
                        id = downloadId,
                        status = DownloadStatus.FAILED,
                        downloaded = existingBytes,
                        total = entity.totalBytes,
                        speed = 0L,
                        error = "Download failed (HTTP ${response.code})."
                    )
                    return@withContext Result.failure()
                }

                val isResuming = response.code == 206 && existingBytes > 0L
                val body = response.body ?: run {
                    dao.updateProgress(
                        id = downloadId,
                        status = DownloadStatus.FAILED,
                        downloaded = existingBytes,
                        total = entity.totalBytes,
                        speed = 0L,
                        error = "Empty server response."
                    )
                    return@withContext Result.failure()
                }

                val contentLen = body.contentLength()
                val totalBytes = if (isResuming && contentLen > 0L) {
                    existingBytes + contentLen
                } else if (contentLen > 0L) {
                    contentLen
                } else {
                    entity.totalBytes
                }

                val remainingNeeded = if (totalBytes > 0L) (totalBytes - existingBytes).coerceAtLeast(0L) else 0L
                if (!StorageUtils.hasEnoughSpace(remainingNeeded)) {
                    dao.updateProgress(
                        id = downloadId,
                        status = DownloadStatus.FAILED,
                        downloaded = existingBytes,
                        total = totalBytes,
                        speed = 0L,
                        error = applicationContext.getString(R.string.err_insufficient_storage)
                    )
                    return@withContext Result.failure()
                }

                var downloaded = if (isResuming) existingBytes else 0L
                var lastUpdateMs = System.currentTimeMillis()
                var bytesSinceLastUpdate = 0L
                val buffer = ByteArray(32 * 1024)

                FileOutputStream(partFile, isResuming).use { output ->
                    body.byteStream().use { input ->
                        while (true) {
                            if (isStopped) {
                                val latest = dao.getDownloadById(downloadId)
                                val nextStatus = if (latest?.status == DownloadStatus.CANCELLED) {
                                    partFile.delete()
                                    DownloadStatus.CANCELLED
                                } else {
                                    DownloadStatus.PAUSED
                                }
                                dao.updateProgress(
                                    id = downloadId,
                                    status = nextStatus,
                                    downloaded = downloaded,
                                    total = totalBytes,
                                    speed = 0L,
                                    error = null
                                )
                                return@withContext Result.success()
                            }

                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            bytesSinceLastUpdate += read

                            val now = System.currentTimeMillis()
                            val elapsed = now - lastUpdateMs
                            if (elapsed >= 450L) {
                                val speed = (bytesSinceLastUpdate * 1000L) / elapsed.coerceAtLeast(1L)
                                dao.updateProgress(
                                    id = downloadId,
                                    status = DownloadStatus.DOWNLOADING,
                                    downloaded = downloaded,
                                    total = totalBytes,
                                    speed = speed,
                                    error = null
                                )
                                if (settings.downloadNotificationsEnabled) {
                                    val progressPct = if (totalBytes > 0L) {
                                        ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                    } else 0
                                    setForegroundAsync(
                                        createForegroundInfo(
                                            title = entity.title,
                                            progress = progressPct,
                                            indeterminate = totalBytes <= 0L,
                                            notificationId = downloadId.toInt(),
                                            subtitle = "${FormatUtils.formatBytes(downloaded)} • ${FormatUtils.formatSpeed(speed)}"
                                        )
                                    )
                                }
                                lastUpdateMs = now
                                bytesSinceLastUpdate = 0L
                            }
                        }
                    }
                }

                // Finalize into user-selected SAF folder or organized DTube directory
                val savedLocation = finalizeSavedFile(entity, partFile)
                partFile.delete()

                dao.markCompleted(
                    id = downloadId,
                    status = DownloadStatus.COMPLETED,
                    localUri = savedLocation.uriString,
                    localPath = savedLocation.localPath,
                    fileName = savedLocation.finalName,
                    downloaded = downloaded,
                    total = if (totalBytes > 0L) totalBytes else downloaded
                )

                if (settings.downloadNotificationsEnabled) {
                    showCompletedNotification(entity.title, downloadId.toInt() + 100_000)
                }
                Result.success()
            }
        } catch (e: Exception) {
            val latest = dao.getDownloadById(downloadId)
            if (latest?.status != DownloadStatus.PAUSED && latest?.status != DownloadStatus.CANCELLED) {
                dao.updateProgress(
                    id = downloadId,
                    status = DownloadStatus.FAILED,
                    downloaded = if (partFile.exists()) partFile.length() else entity.downloadedBytes,
                    total = entity.totalBytes,
                    speed = 0L,
                    error = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Download interrupted."
                )
            }
            Result.failure()
        }
    }

    private data class SavedFileLocation(
        val uriString: String?,
        val localPath: String?,
        val finalName: String
    )

    private fun finalizeSavedFile(entity: DownloadEntity, partFile: File): SavedFileLocation {
        // 1. User-selected SAF folder
        if (!entity.treeUri.isNullOrBlank()) {
            val safSaved = runCatching {
                val treeUri = Uri.parse(entity.treeUri)
                val treeDoc = DocumentFile.fromTreeUri(applicationContext, treeUri)
                val subFolderName = when (entity.mediaType) {
                    DownloadMediaType.VIDEO -> "Videos"
                    DownloadMediaType.AUDIO -> "Audio"
                    DownloadMediaType.OTHER -> "Files"
                }
                val targetDir = treeDoc?.findFile(subFolderName)?.takeIf { it.isDirectory }
                    ?: treeDoc?.createDirectory(subFolderName)
                    ?: treeDoc
                val created = targetDir?.createFile(entity.mimeType, entity.fileName)
                if (created != null) {
                    applicationContext.contentResolver.openOutputStream(created.uri)?.use { out ->
                        FileInputStream(partFile).use { inp -> inp.copyTo(out) }
                    }
                    SavedFileLocation(
                        uriString = created.uri.toString(),
                        localPath = null,
                        finalName = created.name ?: entity.fileName
                    )
                } else null
            }.getOrNull()
            if (safSaved != null) return safSaved
        }

        // 2. Organized DTube app-external library directory (Videos / Audio / Files)
        val subFolder = when (entity.mediaType) {
            DownloadMediaType.VIDEO -> "Videos"
            DownloadMediaType.AUDIO -> "Audio"
            DownloadMediaType.OTHER -> "Files"
        }
        val destDir = File(applicationContext.getExternalFilesDir(null), "DTube/$subFolder").apply {
            if (!exists()) mkdirs()
        }
        var destFile = File(destDir, entity.fileName)
        if (destFile.exists()) {
            val base = entity.fileName.substringBeforeLast('.')
            val ext = entity.fileName.substringAfterLast('.', "")
            val suffix = System.currentTimeMillis() % 10000
            destFile = if (ext.isNotBlank()) File(destDir, "${base}_$suffix.$ext") else File(destDir, "${base}_$suffix")
        }
        FileInputStream(partFile).use { inp ->
            FileOutputStream(destFile).use { out -> inp.copyTo(out) }
        }

        // 3. Also publish to MediaStore.Downloads/DTube on Android 10+ for easy access in Files app
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, destFile.name)
                    put(MediaStore.Downloads.MIME_TYPE, entity.mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/DTube/$subFolder")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = applicationContext.contentResolver
                val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (itemUri != null) {
                    resolver.openOutputStream(itemUri)?.use { out ->
                        FileInputStream(destFile).use { inp -> inp.copyTo(out) }
                    }
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                }
            }
        }

        return SavedFileLocation(
            uriString = Uri.fromFile(destFile).toString(),
            localPath = destFile.absolutePath,
            finalName = destFile.name
        )
    }

    private fun createForegroundInfo(
        title: String,
        progress: Int,
        indeterminate: Boolean,
        notificationId: Int,
        subtitle: String = "Downloading…"
    ): ForegroundInfo {
        val intent = Intent(applicationContext, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, DTubeApplication.CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .setProgress(100, progress, indeterminate)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private fun showCompletedNotification(title: String, notificationId: Int) {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val intent = Intent(applicationContext, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(applicationContext, DTubeApplication.CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Download complete")
            .setContentText(title)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        nm.notify(notificationId, notification)
    }

    companion object {
        const val KEY_DOWNLOAD_ID = "download_id"
        fun workName(downloadId: Long): String = "dtube_download_$downloadId"
    }
}
