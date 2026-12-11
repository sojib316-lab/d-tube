package com.sojib.dtube.downloader

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.sojib.dtube.data.SettingsPreferencesRepository
import com.sojib.dtube.database.DownloadDao
import com.sojib.dtube.database.DownloadEntity
import com.sojib.dtube.database.DownloadStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

class DownloadController(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val settingsRepository: SettingsPreferencesRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val workManager = WorkManager.getInstance(context)

    val allDownloads: Flow<List<DownloadEntity>> = downloadDao.observeAllDownloads()

    fun recoverInterruptedOnStartup() {
        scope.launch {
            val active = downloadDao.getActiveDownloads()
            if (active.isNotEmpty()) {
                // Re-enqueue active/queued items so background downloads recover cleanly after process restart
                active.forEach { item ->
                    if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.QUEUED) {
                        enqueueWorker(item.id)
                    }
                }
            }
        }
    }

    suspend fun startDownload(
        option: DetectedMediaOption,
        sourcePageUrl: String? = null
    ): Long {
        val settings = settingsRepository.settingsFlow.first()
        val entity = DownloadEntity(
            url = option.url,
            sourcePageUrl = sourcePageUrl,
            fileName = option.fileName,
            title = option.title,
            mimeType = option.mimeType,
            mediaType = option.mediaType,
            qualityLabel = option.qualityLabel,
            totalBytes = option.contentLength,
            downloadedBytes = 0L,
            speedBytesPerSec = 0L,
            status = DownloadStatus.QUEUED,
            treeUri = settings.downloadFolderUri
        )
        val id = downloadDao.insert(entity)
        enqueueWorker(id)
        return id
    }

    fun pauseDownload(downloadId: Long) {
        scope.launch {
            downloadDao.updateProgress(
                id = downloadId,
                status = DownloadStatus.PAUSED,
                downloaded = downloadDao.getDownloadById(downloadId)?.downloadedBytes ?: 0L,
                total = downloadDao.getDownloadById(downloadId)?.totalBytes ?: -1L,
                speed = 0L,
                error = null
            )
            workManager.cancelUniqueWork(DownloadWorker.workName(downloadId))
        }
    }

    fun resumeDownload(downloadId: Long) {
        scope.launch {
            val item = downloadDao.getDownloadById(downloadId) ?: return@launch
            downloadDao.updateProgress(
                id = downloadId,
                status = DownloadStatus.QUEUED,
                downloaded = item.downloadedBytes,
                total = item.totalBytes,
                speed = 0L,
                error = null
            )
            enqueueWorker(downloadId)
        }
    }

    fun retryDownload(downloadId: Long) {
        resumeDownload(downloadId)
    }

    fun cancelDownload(downloadId: Long) {
        scope.launch {
            val item = downloadDao.getDownloadById(downloadId)
            downloadDao.updateProgress(
                id = downloadId,
                status = DownloadStatus.CANCELLED,
                downloaded = item?.downloadedBytes ?: 0L,
                total = item?.totalBytes ?: -1L,
                speed = 0L,
                error = null
            )
            workManager.cancelUniqueWork(DownloadWorker.workName(downloadId))
            File(context.cacheDir, "dtube_partial/dl_${downloadId}.part").delete()
        }
    }

    fun deleteDownload(download: DownloadEntity, deleteLocalFile: Boolean = false) {
        scope.launch {
            workManager.cancelUniqueWork(DownloadWorker.workName(download.id))
            File(context.cacheDir, "dtube_partial/dl_${download.id}.part").delete()
            if (deleteLocalFile && !download.localPath.isNullOrBlank()) {
                runCatching { File(download.localPath).delete() }
            }
            downloadDao.deleteById(download.id)
        }
    }

    fun clearCompletedHistory() {
        scope.launch { downloadDao.clearCompleted() }
    }

    private fun enqueueWorker(downloadId: Long) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(DownloadWorker.KEY_DOWNLOAD_ID to downloadId))
            .build()
        workManager.enqueueUniqueWork(
            DownloadWorker.workName(downloadId),
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
