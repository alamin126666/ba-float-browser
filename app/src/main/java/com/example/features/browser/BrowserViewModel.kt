package com.example.features.browser

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.browser.BrowserEvent
import com.example.browser.BrowserManager
import com.example.core.datastore.BrowserPreferencesDataStore
import com.example.core.security.UrlSecurityValidator
import com.example.core.utils.CapturedScreenshot
import com.example.core.utils.ScreenshotCaptureHelper
import com.example.data.models.BrowserPreferences
import com.example.data.models.BrowserTabState
import com.example.data.models.UserAgentProfileEntity
import com.example.data.models.WebsitePermissionEntity
import com.example.data.repository.BrowserRepository
import com.example.floating.FloatingWindowManager
import com.example.video.VideoPlayerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BrowserUiState(
    val tabs: List<BrowserTabState> = emptyList(),
    val activeTab: BrowserTabState? = null,
    val closedTabsCount: Int = 0,
    val preferences: BrowserPreferences = BrowserPreferences(),
    val userAgentProfiles: List<UserAgentProfileEntity> = emptyList(),
    val isBookmarked: Boolean = false,
    val isSiteAllowlisted: Boolean = false
)

class BrowserViewModel(
    private val context: Context,
    private val preferencesDataStore: BrowserPreferencesDataStore,
    private val browserRepository: BrowserRepository,
    val browserManager: BrowserManager,
    private val floatingWindowManager: FloatingWindowManager,
    val videoPlayerManager: VideoPlayerManager
) : ViewModel() {

    val events: SharedFlow<BrowserEvent> = browserManager.events

    private val _isCurrentBookmarked = MutableStateFlow(false)
    private val _isCurrentAllowlisted = MutableStateFlow(false)
    private val _capturedScreenshot = MutableStateFlow<CapturedScreenshot?>(null)
    val capturedScreenshot: StateFlow<CapturedScreenshot?> = _capturedScreenshot.asStateFlow()

    val uiState: StateFlow<BrowserUiState> = combine(
        browserManager.tabs,
        browserManager.activeTabId,
        browserManager.closedTabsCount,
        preferencesDataStore.preferencesFlow,
        browserRepository.allUserAgentProfiles,
        _isCurrentBookmarked,
        _isCurrentAllowlisted
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val tabs = values[0] as List<BrowserTabState>
        val activeId = values[1] as String?
        val activeTab = tabs.firstOrNull { it.id == activeId } ?: tabs.firstOrNull()
        BrowserUiState(
            tabs = tabs,
            activeTab = activeTab,
            closedTabsCount = values[2] as Int,
            preferences = values[3] as BrowserPreferences,
            userAgentProfiles = values[4] as List<UserAgentProfileEntity>,
            isBookmarked = values[5] as Boolean,
            isSiteAllowlisted = values[6] as Boolean
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = BrowserUiState()
    )

    init {
        viewModelScope.launch {
            browserManager.initializeWorkspace()
        }
        viewModelScope.launch {
            combine(browserManager.tabs, browserManager.activeTabId) { tabs, activeId ->
                tabs.firstOrNull { it.id == activeId }?.url.orEmpty()
            }.collect { url ->
                _isCurrentBookmarked.value = if (url.isNotBlank()) browserRepository.isBookmarked(url) else false
                _isCurrentAllowlisted.value = browserManager.adBlockerEngine.isSiteAllowlisted(url)
            }
        }
    }

    fun getWebView(tabId: String): WebView = browserManager.getWebView(tabId)

    fun navigate(input: String) {
        val active = uiState.value.activeTab ?: return
        browserManager.navigateTab(active.id, input)
    }

    fun goBack() {
        uiState.value.activeTab?.let { browserManager.goBack(it.id) }
    }

    fun goForward() {
        uiState.value.activeTab?.let { browserManager.goForward(it.id) }
    }

    fun reloadOrStop() {
        uiState.value.activeTab?.let { browserManager.reloadOrStop(it.id) }
    }

    fun goHome() {
        val homeUrl = uiState.value.preferences.homepageUrl
        navigate(homeUrl)
    }

    fun createNewTab(url: String = uiState.value.preferences.homepageUrl, incognito: Boolean = false) {
        browserManager.createTab(url = url, incognito = incognito, makeActive = true)
    }

    fun selectTab(tabId: String) = browserManager.selectTab(tabId)
    fun closeTab(tabId: String) = browserManager.closeTab(tabId)
    fun restoreLastClosedTab(): Boolean = browserManager.restoreLastClosedTab()

    fun toggleDesktopMode() {
        uiState.value.activeTab?.let { browserManager.toggleDesktopMode(it.id) }
    }

    fun applyUserAgentProfile(profile: UserAgentProfileEntity) {
        uiState.value.activeTab?.let {
            browserManager.applyCustomUserAgentToTab(it.id, profile.userAgent, profile.isDesktop)
        }
    }

    fun toggleBookmark() {
        val tab = uiState.value.activeTab ?: return
        viewModelScope.launch {
            val added = browserRepository.toggleBookmark(tab.title, tab.url)
            _isCurrentBookmarked.value = added
        }
    }

    fun toggleSiteAllowlist() {
        val url = uiState.value.activeTab?.url ?: return
        val domain = UrlSecurityValidator.extractHost(url)
        if (domain.isBlank()) return
        viewModelScope.launch {
            val added = browserRepository.toggleSiteAllowlist(domain)
            _isCurrentAllowlisted.value = added
            browserManager.reloadOrStop(uiState.value.activeTab?.id ?: return@launch)
        }
    }

    fun saveCurrentSession(name: String) {
        val urls = uiState.value.tabs.filterNot { it.isIncognito }.map { it.url }
        viewModelScope.launch {
            browserRepository.saveSession(name, urls)
        }
    }

    fun findInPage(query: String) {
        uiState.value.activeTab?.let { browserManager.findInPage(it.id, query) }
    }

    fun findNext(forward: Boolean) {
        uiState.value.activeTab?.let { browserManager.findNext(it.id, forward) }
    }

    fun copyUrl(url: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("URL", url))
    }

    fun shareUrl(url: String, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, url)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Share link").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun captureFullPageScreenshot() {
        val activeId = uiState.value.activeTab?.id ?: return
        val wv = browserManager.peekWebView(activeId) ?: return
        _capturedScreenshot.value = ScreenshotCaptureHelper.captureWebView(wv)
    }

    fun dismissScreenshotPreview() {
        _capturedScreenshot.value = null
    }

    fun saveScreenshotToGallery(onComplete: (Boolean) -> Unit) {
        val shot = _capturedScreenshot.value ?: return
        viewModelScope.launch {
            val res = ScreenshotCaptureHelper.saveToGallery(context, shot.bitmap)
            onComplete(res.isSuccess)
        }
    }

    fun saveScreenshotToUri(uri: Uri, onComplete: (Boolean) -> Unit) {
        val shot = _capturedScreenshot.value ?: return
        viewModelScope.launch {
            val res = ScreenshotCaptureHelper.saveToUri(context, shot.bitmap, uri)
            onComplete(res.isSuccess)
        }
    }

    fun shareCurrentScreenshot() {
        val shot = _capturedScreenshot.value ?: return
        viewModelScope.launch {
            ScreenshotCaptureHelper.shareScreenshot(context, shot.bitmap, shot.pageTitle)
        }
    }

    fun launchUrlInFloating(url: String): Boolean {
        return floatingWindowManager.launchFloatingWindow(url)
    }

    fun openUrlInSplitPanel(panelId: String, url: String) {
        browserManager.openInSplitPanel(panelId, url)
    }

    fun startBackgroundAudioForCurrentTab() {
        val tab = uiState.value.activeTab ?: return
        videoPlayerManager.startBackgroundAudioService(
            title = tab.title,
            url = tab.url,
            isPlaying = true
        )
    }

    fun persistSitePermission(origin: String, resources: List<String>, granted: Boolean) {
        viewModelScope.launch {
            val existing = browserRepository.getWebsitePermission(origin) ?: WebsitePermissionEntity(origin = origin)
            val updated = existing.copy(
                cameraAllowed = if (resources.any { it.contains("VIDEO", true) }) granted else existing.cameraAllowed,
                microphoneAllowed = if (resources.any { it.contains("AUDIO", true) }) granted else existing.microphoneAllowed,
                locationAllowed = if (resources.any { it.contains("LOCATION", true) }) granted else existing.locationAllowed,
                updatedAt = System.currentTimeMillis()
            )
            browserRepository.saveWebsitePermission(updated)
        }
    }

    class Factory(
        private val context: Context,
        private val preferencesDataStore: BrowserPreferencesDataStore,
        private val browserRepository: BrowserRepository,
        private val browserManager: BrowserManager,
        private val floatingWindowManager: FloatingWindowManager,
        private val videoPlayerManager: VideoPlayerManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BrowserViewModel(
                context,
                preferencesDataStore,
                browserRepository,
                browserManager,
                floatingWindowManager,
                videoPlayerManager
            ) as T
        }
    }
}
