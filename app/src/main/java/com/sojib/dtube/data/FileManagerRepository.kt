package com.sojib.dtube.data

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.sojib.dtube.database.DownloadDao
import com.sojib.dtube.database.DownloadMediaType
import com.sojib.dtube.database.DownloadStatus
import com.sojib.dtube.utils.NetworkUtils
import com.sojib.dtube.utils.StorageStats
import com.sojib.dtube.utils.StorageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class FileCategory {
    VIDEOS, AUDIO, OTHER
}

enum class FileSortOrder(val label: String) {
    DATE_DESC("Newest First"),
    NAME_ASC("Name (A–Z)"),
    SIZE_DESC("Largest First")
}

data class ManagedFile(
    val id: String,
    val name: String,
    val uriString: String,
    val localPath: String?,
    val mimeType: String,
    val category: FileCategory,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val isSafDocument: Boolean,
    val downloadId: Long? = null
)

class FileManagerRepository(
    private val context: Context,
    private val downloadDao: DownloadDao
) {
    fun getBaseDTubeDir(): File {
        val dir = File(context.getExternalFilesDir(null), "DTube")
        if (!dir.exists()) dir.mkdirs()
        File(dir, "Videos").apply { if (!exists()) mkdirs() }
        File(dir, "Audio").apply { if (!exists()) mkdirs() }
        File(dir, "Files").apply { if (!exists()) mkdirs() }
        return dir
    }

    suspend fun loadFiles(treeUriString: String?): List<ManagedFile> = withContext(Dispatchers.IO) {
        val result = mutableListOf<ManagedFile>()
        val seenKeys = HashSet<String>()

        // 1. Scan DTube app organized directories
        val baseDir = getBaseDTubeDir()
        val subDirs = listOf(
            File(baseDir, "Videos") to FileCategory.VIDEOS,
            File(baseDir, "Audio") to FileCategory.AUDIO,
            File(baseDir, "Files") to FileCategory.OTHER
        )
        subDirs.forEach { (dir, category) ->
            dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".part") }?.forEach { file ->
                val uri = Uri.fromFile(file).toString()
                if (seenKeys.add(file.absolutePath)) {
                    result.add(
                        ManagedFile(
                            id = file.absolutePath,
                            name = file.name,
                            uriString = uri,
                            localPath = file.absolutePath,
                            mimeType = NetworkUtils.guessMimeType(file.name),
                            category = category,
                            sizeBytes = file.length(),
                            lastModifiedMs = file.lastModified(),
                            isSafDocument = false
                        )
                    )
                }
            }
        }

        // 2. Scan SAF user-selected folder if configured
        if (!treeUriString.isNullOrBlank()) {
            runCatching {
                val treeUri = Uri.parse(treeUriString)
                val docTree = DocumentFile.fromTreeUri(context, treeUri)
                docTree?.listFiles()?.filter { it.isFile }?.forEach { doc ->
                    val name = doc.name ?: "file"
                    if (!name.endsWith(".part")) {
                        val docUriStr = doc.uri.toString()
                        if (seenKeys.add(docUriStr)) {
                            val mime = doc.type ?: NetworkUtils.guessMimeType(name)
                            val cat = when {
                                mime.startsWith("video/") -> FileCategory.VIDEOS
                                mime.startsWith("audio/") -> FileCategory.AUDIO
                                else -> FileCategory.OTHER
                            }
                            result.add(
                                ManagedFile(
                                    id = docUriStr,
                                    name = name,
                                    uriString = docUriStr,
                                    localPath = null,
                                    mimeType = mime,
                                    category = cat,
                                    sizeBytes = doc.length(),
                                    lastModifiedMs = doc.lastModified(),
                                    isSafDocument = true
                                )
                            )
                        }
                    }
                }
            }
        }

        // 3. Also include completed downloads stored in MediaStore Downloads / external URIs not already listed
        val completed = downloadDao.getActiveDownloads() // unused here; query completed safely below
        result
    }

    suspend fun loadFilesIncludingDownloads(
        treeUriString: String?,
        completedDownloads: List<com.sojib.dtube.database.DownloadEntity>
    ): List<ManagedFile> = withContext(Dispatchers.IO) {
        val base = loadFiles(treeUriString).toMutableList()
        val existingUris = base.map { it.uriString }.toHashSet()
        val existingPaths = base.mapNotNull { it.localPath }.toHashSet()

        completedDownloads.filter { it.status == DownloadStatus.COMPLETED }.forEach { dl ->
            val pathExists = dl.localPath?.let { File(it).exists() } ?: false
            val uriStr = dl.localUri ?: dl.localPath?.let { Uri.fromFile(File(it)).toString() }
            if (uriStr != null &&
                !existingUris.contains(uriStr) &&
                (dl.localPath == null || !existingPaths.contains(dl.localPath))
            ) {
                if (pathExists || uriStr.startsWith("content://")) {
                    val cat = when (dl.mediaType) {
                        DownloadMediaType.VIDEO -> FileCategory.VIDEOS
                        DownloadMediaType.AUDIO -> FileCategory.AUDIO
                        DownloadMediaType.OTHER -> FileCategory.OTHER
                    }
                    base.add(
                        ManagedFile(
                            id = "dl_${dl.id}",
                            name = dl.fileName,
                            uriString = uriStr,
                            localPath = dl.localPath,
                            mimeType = dl.mimeType,
                            category = cat,
                            sizeBytes = dl.downloadedBytes.coerceAtLeast(0L),
                            lastModifiedMs = dl.updatedAt,
                            isSafDocument = uriStr.startsWith("content://"),
                            downloadId = dl.id
                        )
                    )
                    existingUris.add(uriStr)
                }
            }
        }
        base
    }

    suspend fun renameFile(file: ManagedFile, newName: String): Boolean = withContext(Dispatchers.IO) {
        val sanitized = newName.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
        if (sanitized.isBlank()) return@withContext false
        if (file.localPath != null) {
            val src = File(file.localPath)
            if (!src.exists()) return@withContext false
            val dst = File(src.parentFile, sanitized)
            if (dst.exists()) return@withContext false
            src.renameTo(dst)
        } else if (file.isSafDocument) {
            runCatching {
                val doc = DocumentFile.fromSingleUri(context, Uri.parse(file.uriString))
                doc?.renameTo(sanitized) ?: false
            }.getOrDefault(false)
        } else {
            false
        }
    }

    suspend fun deleteFile(file: ManagedFile): Boolean = withContext(Dispatchers.IO) {
        val deleted = if (file.localPath != null) {
            val f = File(file.localPath)
            if (f.exists()) f.delete() else true
        } else if (file.isSafDocument) {
            runCatching {
                val doc = DocumentFile.fromSingleUri(context, Uri.parse(file.uriString))
                if (doc != null && doc.exists()) doc.delete()
                else context.contentResolver.delete(Uri.parse(file.uriString), null, null) > 0
            }.getOrDefault(false)
        } else {
            false
        }
        if (deleted && file.downloadId != null) {
            downloadDao.deleteById(file.downloadId)
        }
        deleted
    }

    suspend fun getStorageStats(files: List<ManagedFile>): StorageStats = withContext(Dispatchers.IO) {
        val dtubeBytes = files.sumOf { it.sizeBytes }
        StorageUtils.getDeviceStorageStats(dtubeBytes)
    }

    suspend fun clearAppCache(): Long = withContext(Dispatchers.IO) {
        var freed = 0L
        fun clearDir(dir: File?) {
            dir?.listFiles()?.forEach { child ->
                if (child.isDirectory) {
                    clearDir(child)
                    child.delete()
                } else {
                    freed += child.length()
                    child.delete()
                }
            }
        }
        clearDir(context.cacheDir)
        clearDir(context.externalCacheDir)
        freed
    }
}
