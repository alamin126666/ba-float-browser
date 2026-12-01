package com.example

import android.app.Application
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.webkit.WebView
import androidx.core.content.ContextCompat
import com.example.browser.AdBlockerEngine
import com.example.browser.BrowserManager
import com.example.core.database.AppDatabase
import com.example.core.datastore.BrowserPreferencesDataStore
import com.example.data.repository.BrowserRepository
import com.example.data.repository.DownloadRepository
import com.example.floating.FloatingWindowManager
import com.example.video.VideoPlayerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    val database: AppDatabase = AppDatabase.build(context)
    val preferencesDataStore = BrowserPreferencesDataStore(context)
    val adBlockerEngine = AdBlockerEngine()
    val browserRepository = BrowserRepository(context, database, adBlockerEngine)
    val downloadRepository = DownloadRepository(context, database.downloadDao())
    val browserManager = BrowserManager(
        context = context,
        preferencesDataStore = preferencesDataStore,
        browserRepository = browserRepository,
        downloadRepository = downloadRepository,
        adBlockerEngine = adBlockerEngine
    )
    val floatingWindowManager = FloatingWindowManager(context, preferencesDataStore)
    val videoPlayerManager = VideoPlayerManager(context)
}

class FloatBrowserApplication : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val downloadCompleteReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == DownloadManager.ACTION_DOWNLOAD_COMPLETE) {
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                appScope.launch {
                    container.downloadRepository.syncDownloadStatus(if (id >= 0L) id else null)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        // Required before WebView creation if full-page screenshots are supported
        runCatching { WebView.enableSlowWholeDocumentDraw() }

        container = AppContainer(this)
        appScope.launch {
            container.browserRepository.seedDefaultsIfNeeded()
        }

        ContextCompat.registerReceiver(
            this,
            downloadCompleteReceiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_EXPORTED
        )
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE) {
            container.browserManager.trimUnusedWebViewsOnLowMemory()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        container.browserManager.trimUnusedWebViewsOnLowMemory()
    }
}
