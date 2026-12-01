package com.example.core.utils

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.WebView
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.min

data class CapturedScreenshot(
    val bitmap: Bitmap,
    val isFullPage: Boolean,
    val pageTitle: String,
    val pageUrl: String
)

object ScreenshotCaptureHelper {

    private const val MAX_FULL_PAGE_HEIGHT_PX = 14000

    /**
     * Captures the full scrollable WebView content safely bounded to prevent OOM,
     * falling back to visible viewport capture if full-page drawing fails.
     */
    fun captureWebView(webView: WebView): CapturedScreenshot? {
        val width = webView.width
        val visibleHeight = webView.height
        if (width <= 0 || visibleHeight <= 0) return null

        val contentHeightPx = (webView.contentHeight * webView.scale).toInt().coerceAtLeast(visibleHeight)
        val targetHeight = min(contentHeightPx, MAX_FULL_PAGE_HEIGHT_PX)

        return try {
            val bitmap = Bitmap.createBitmap(width, targetHeight, Bitmap.Config.RGB_565)
            val canvas = Canvas(bitmap)
            val savedScrollX = webView.scrollX
            val savedScrollY = webView.scrollY
            webView.scrollTo(0, 0)
            webView.draw(canvas)
            webView.scrollTo(savedScrollX, savedScrollY)
            CapturedScreenshot(
                bitmap = bitmap,
                isFullPage = true,
                pageTitle = webView.title.orEmpty().ifBlank { "Webpage" },
                pageUrl = webView.url.orEmpty()
            )
        } catch (_: OutOfMemoryError) {
            captureViewportFallback(webView)
        } catch (_: Exception) {
            captureViewportFallback(webView)
        }
    }

    private fun captureViewportFallback(webView: WebView): CapturedScreenshot? {
        val width = webView.width
        val height = webView.height
        if (width <= 0 || height <= 0) return null
        return runCatching {
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.translate(-webView.scrollX.toFloat(), -webView.scrollY.toFloat())
            webView.draw(canvas)
            CapturedScreenshot(
                bitmap = bitmap,
                isFullPage = false,
                pageTitle = webView.title.orEmpty().ifBlank { "Webpage" },
                pageUrl = webView.url.orEmpty()
            )
        }.getOrNull()
    }

    suspend fun saveToUri(context: Context, bitmap: Bitmap, destinationUri: Uri): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                } ?: error("Unable to open output stream")
                destinationUri
            }
        }

    suspend fun saveToGallery(context: Context, bitmap: Bitmap, fileNamePrefix: String = "BAFloat"): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                val fileName = "${fileNamePrefix}_${System.currentTimeMillis()}.png"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/BA Float Browser")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: error("Failed to create MediaStore entry")
                    context.contentResolver.openOutputStream(uri)?.use { out: OutputStream ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    context.contentResolver.update(uri, values, null, null)
                    uri
                } else {
                    val dir = File(context.cacheDir, "screenshots").apply { mkdirs() }
                    val file = File(dir, fileName)
                    FileOutputStream(file).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }
            }
        }

    suspend fun shareScreenshot(context: Context, bitmap: Bitmap, title: String) {
        val shareUri = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "screenshots").apply { mkdirs() }
            val file = File(dir, "share_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Share Screenshot").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
