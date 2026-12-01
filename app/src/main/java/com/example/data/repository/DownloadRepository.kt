package com.example.data.repository

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Environment
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import com.example.core.database.DownloadDao
import com.example.core.security.UrlSecurityValidator
import com.example.data.models.DownloadEntity
import com.example.data.models.DownloadStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class DownloadRepository(
    private val context: Context,
    private val downloadDao: DownloadDao
) {
    private val downloadManager: DownloadManager =
        context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    val allDownloads: Flow<List<DownloadEntity>> = downloadDao.observeAll()

    suspend fun enqueueDownload(
        url: String,
        userAgent: String,
        contentDisposition: String?,
        mimeType: String?,
        showNotification: Boolean
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            require(UrlSecurityValidator.isSafeDownloadUrl(url)) {
                "Unsupported or unsafe download URL scheme"
            }
            val guessedName = URLUtil.guessFileName(url, contentDisposition, mimeType)
            val safeFileName = UrlSecurityValidator.sanitizeFileName(guessedName)
            val resolvedMime = mimeType?.takeIf { it.isNotBlank() }
                ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(
                    MimeTypeMap.getFileExtensionFromUrl(url)
                )
                ?: "application/octet-stream"

            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setTitle(safeFileName)
                setDescription("Downloading via BA Float Browser")
                setMimeType(resolvedMime)
                addRequestHeader("User-Agent", userAgent)
                setNotificationVisibility(
                    if (showNotification) {
                        DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                    } else {
                        DownloadManager.Request.VISIBILITY_VISIBLE
                    }
                )
                setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, safeFileName)
            }

            val systemId = downloadManager.enqueue(request)
            downloadDao.insert(
                DownloadEntity(
                    systemDownloadId = systemId,
                    fileName = safeFileName,
                    url = url,
                    mimeType = resolvedMime,
                    status = DownloadStatus.RUNNING.name,
                    progress = 0
                )
            )
            systemId
        }
    }

    @SuppressLint("Range")
    suspend fun syncDownloadStatus(systemDownloadId: Long? = null) = withContext(Dispatchers.IO) {
        val targets = if (systemDownloadId != null) {
            listOfNotNull(downloadDao.findBySystemId(systemDownloadId))
        } else {
            downloadDao.getActiveDownloads()
        }
        for (item in targets) {
            if (item.systemDownloadId < 0L) continue
            val query = DownloadManager.Query().setFilterById(item.systemDownloadId)
            var cursor: Cursor? = null
            try {
                cursor = downloadManager.query(query)
                if (cursor != null && cursor.moveToFirst()) {
                    val statusVal = cursor.getInt(cursor.getColumnIndex(DownloadManager.COLUMN_STATUS))
                    val downloaded = cursor.getLong(cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val total = cursor.getLong(cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    val localUri = cursor.getString(cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)).orEmpty()

                    val mappedStatus = when (statusVal) {
                        DownloadManager.STATUS_SUCCESSFUL -> DownloadStatus.COMPLETED
                        DownloadManager.STATUS_FAILED -> DownloadStatus.FAILED
                        DownloadManager.STATUS_PAUSED -> DownloadStatus.PAUSED
                        DownloadManager.STATUS_RUNNING -> DownloadStatus.RUNNING
                        else -> DownloadStatus.PENDING
                    }
                    val progress = when {
                        mappedStatus == DownloadStatus.COMPLETED -> 100
                        total > 0L -> ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                        else -> item.progress
                    }
                    downloadDao.update(
                        item.copy(
                            status = mappedStatus.name,
                            progress = progress,
                            bytesDownloaded = downloaded,
                            totalBytes = total.coerceAtLeast(0L),
                            localUri = localUri
                        )
                    )
                }
            } catch (_: Exception) {
                // Ignore transient cursor query errors
            } finally {
                cursor?.close()
            }
        }
    }

    fun openDownloadedFile(entity: DownloadEntity): Boolean {
        return runCatching {
            val uri: Uri = if (entity.systemDownloadId >= 0L) {
                downloadManager.getUriForDownloadedFile(entity.systemDownloadId)
                    ?: Uri.parse(entity.localUri)
            } else {
                Uri.parse(entity.localUri)
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, entity.mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Open ${entity.fileName}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }

    suspend fun deleteDownload(entity: DownloadEntity) = withContext(Dispatchers.IO) {
        if (entity.systemDownloadId >= 0L) {
            runCatching { downloadManager.remove(entity.systemDownloadId) }
        }
        downloadDao.deleteById(entity.id)
    }
}
