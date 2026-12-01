package com.example.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.core.datastore.BrowserPreferencesDataStore
import com.example.core.security.UrlSecurityValidator
import com.example.data.models.BrowserPreferences
import com.example.data.models.BrowserTabState
import com.example.data.models.ClosedTabRecord
import com.example.data.models.SplitPanelState
import com.example.data.models.WorkspaceTabEntity
import com.example.data.repository.BrowserRepository
import com.example.data.repository.DownloadRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface BrowserEvent {
    data class DownloadStarted(val fileName: String) : BrowserEvent
    data class DownloadFailed(val reason: String) : BrowserEvent
    data class ToastMessage(val message: String) : BrowserEvent
    data class LongPressLink(val url: String, val extraTitle: String?, val isImage: Boolean) : BrowserEvent
    data class WebsitePermissionPrompt(
        val origin: String,
        val resources: List<String>,
        val onResult: (Boolean) -> Unit
    ) : BrowserEvent

    data class EnterCustomView(
        val view: View,
        val callback: WebChromeClient.CustomViewCallback
    ) : BrowserEvent

    data object ExitCustomView : BrowserEvent
}

class BrowserManager(
    private val context: Context,
    private val preferencesDataStore: BrowserPreferencesDataStore,
    private val browserRepository: BrowserRepository,
    private val downloadRepository: DownloadRepository,
    val adBlockerEngine: AdBlockerEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val webViewPool = mutableMapOf<String, WebView>()
    private val splitWebViewPool = mutableMapOf<String, WebView>()
    private val closedTabsStack = ArrayDeque<ClosedTabRecord>()

    private val _tabs = MutableStateFlow<List<BrowserTabState>>(emptyList())
    val tabs: StateFlow<List<BrowserTabState>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow<String?>(null)
    val activeTabId: StateFlow<String?> = _activeTabId.asStateFlow()

    private val _closedTabsCount = MutableStateFlow(0)
    val closedTabsCount: StateFlow<Int> = _closedTabsCount.asStateFlow()

    private val _splitLeft = MutableStateFlow(
        SplitPanelState(panelId = "split_left", url = "https://en.wikipedia.org", title = "Wikipedia")
    )
    val splitLeft: StateFlow<SplitPanelState> = _splitLeft.asStateFlow()

    private val _splitRight = MutableStateFlow(
        SplitPanelState(panelId = "split_right", url = "https://duckduckgo.com", title = "DuckDuckGo")
    )
    val splitRight: StateFlow<SplitPanelState> = _splitRight.asStateFlow()

    private val _events = MutableSharedFlow<BrowserEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<BrowserEvent> = _events.asSharedFlow()

    @Volatile
    var currentPreferences: BrowserPreferences = BrowserPreferences()
        private set

    init {
        scope.launch {
            preferencesDataStore.preferencesFlow.collect { prefs ->
                currentPreferences = prefs
                adBlockerEngine.adBlockingEnabled = prefs.adBlockingEnabled
                adBlockerEngine.trackerBlockingEnabled = prefs.trackerBlockingEnabled
                applyPreferencesToExistingWebViews(prefs)
            }
        }
    }

    suspend fun initializeWorkspace() {
        if (_tabs.value.isNotEmpty()) return
        val prefs = currentPreferences
        val saved = browserRepository.loadWorkspaceTabs()
        if (prefs.startupBehavior == com.example.data.models.StartupBehavior.RESTORE_TABS && saved.isNotEmpty()) {
            val restored = saved.map {
                BrowserTabState(
                    id = it.id,
                    url = it.url,
                    title = it.title,
                    isDesktopMode = it.isDesktopMode
                )
            }
            _tabs.value = restored
            _activeTabId.value = saved.firstOrNull { it.isActive }?.id ?: restored.first().id
        } else {
            val initialUrl = if (prefs.startupBehavior == com.example.data.models.StartupBehavior.OPEN_HOMEPAGE) {
                prefs.homepageUrl
            } else {
                prefs.searchEngine.homeUrl
            }
            createTab(url = initialUrl, incognito = prefs.incognitoByDefault, makeActive = true)
        }
    }

    fun createTab(
        url: String = currentPreferences.homepageUrl,
        incognito: Boolean = currentPreferences.incognitoByDefault,
        isDesktopMode: Boolean = currentPreferences.desktopModeGlobal,
        makeActive: Boolean = true
    ): String {
        val resolvedUrl = UrlSecurityValidator.resolveInputToUrl(url, currentPreferences.searchEngine)
        val id = UUID.randomUUID().toString()
        val tab = BrowserTabState(
            id = id,
            url = resolvedUrl,
            title = if (incognito) "Private Tab" else UrlSecurityValidator.extractHost(resolvedUrl).ifBlank { "New Tab" },
            isIncognito = incognito,
            isDesktopMode = isDesktopMode
        )
        _tabs.update { it + tab }
        if (makeActive) {
            _activeTabId.value = id
        }
        persistWorkspaceTabs()
        return id
    }

    fun selectTab(tabId: String) {
        if (_tabs.value.any { it.id == tabId }) {
            _activeTabId.value = tabId
            persistWorkspaceTabs()
        }
    }

    fun closeTab(tabId: String) {
        val currentList = _tabs.value
        val target = currentList.firstOrNull { it.id == tabId } ?: return
        if (!target.isIncognito && target.url.isNotBlank() && target.url != "about:blank") {
            closedTabsStack.addLast(
                ClosedTabRecord(
                    title = target.title,
                    url = target.url,
                    isDesktopMode = target.isDesktopMode
                )
            )
            if (closedTabsStack.size > 15) closedTabsStack.removeFirst()
            _closedTabsCount.value = closedTabsStack.size
        }

        destroyWebView(tabId)
        adBlockerEngine.resetSessionCount(tabId)

        val remaining = currentList.filterNot { it.id == tabId }
        if (remaining.none { it.isIncognito } && target.isIncognito) {
            clearIncognitoSessionData()
        }

        if (remaining.isEmpty()) {
            _tabs.value = emptyList()
            createTab(url = currentPreferences.homepageUrl, incognito = currentPreferences.incognitoByDefault, makeActive = true)
        } else {
            val closedIdx = currentList.indexOfFirst { it.id == tabId }
            _tabs.value = remaining
            if (_activeTabId.value == tabId) {
                val nextIndex = (closedIdx - 1).coerceIn(0, remaining.lastIndex)
                _activeTabId.value = remaining[nextIndex].id
            }
            persistWorkspaceTabs()
        }
    }

    fun restoreLastClosedTab(): Boolean {
        val record = closedTabsStack.removeLastOrNull() ?: return false
        _closedTabsCount.value = closedTabsStack.size
        createTab(
            url = record.url,
            incognito = false,
            isDesktopMode = record.isDesktopMode,
            makeActive = true
        )
        return true
    }

    fun restoreSession(urls: List<String>) {
        if (urls.isEmpty()) return
        urls.forEachIndexed { idx, url ->
            createTab(url = url, incognito = false, makeActive = idx == 0)
        }
    }

    fun navigateTab(tabId: String, rawInput: String) {
        val resolved = UrlSecurityValidator.resolveInputToUrl(rawInput, currentPreferences.searchEngine)
        _tabs.update { list ->
            list.map { if (it.id == tabId) it.copy(url = resolved) else it }
        }
        webViewPool[tabId]?.loadUrl(resolved)
    }

    fun goBack(tabId: String) {
        webViewPool[tabId]?.let { if (it.canGoBack()) it.goBack() }
    }

    fun goForward(tabId: String) {
        webViewPool[tabId]?.let { if (it.canGoForward()) it.goForward() }
    }

    fun reloadOrStop(tabId: String) {
        val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
        val wv = webViewPool[tabId] ?: return
        if (tab.isLoading) wv.stopLoading() else wv.reload()
    }

    fun toggleDesktopMode(tabId: String) {
        val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
        val nextDesktop = !tab.isDesktopMode
        _tabs.update { list ->
            list.map { if (it.id == tabId) it.copy(isDesktopMode = nextDesktop) else it }
        }
        webViewPool[tabId]?.let { wv ->
            applyUserAgentAndViewport(wv, currentPreferences, nextDesktop, tab.customUserAgent)
            wv.reload()
        }
    }

    fun applyCustomUserAgentToTab(tabId: String, userAgent: String, isDesktop: Boolean) {
        _tabs.update { list ->
            list.map {
                if (it.id == tabId) it.copy(isDesktopMode = isDesktop, customUserAgent = userAgent)
                else it
            }
        }
        webViewPool[tabId]?.let { wv ->
            applyUserAgentAndViewport(wv, currentPreferences, isDesktop, userAgent)
            wv.reload()
        }
    }

    fun findInPage(tabId: String, query: String) {
        val wv = webViewPool[tabId] ?: return
        if (query.isBlank()) {
            wv.clearMatches()
        } else {
            wv.findAllAsync(query)
        }
    }

    fun findNext(tabId: String, forward: Boolean) {
        webViewPool[tabId]?.findNext(forward)
    }

    fun getWebView(tabId: String): WebView {
        webViewPool[tabId]?.let { existing ->
            (existing.parent as? ViewGroup)?.removeView(existing)
            return existing
        }
        val tab = _tabs.value.firstOrNull { it.id == tabId }
            ?: BrowserTabState(id = tabId, url = currentPreferences.homepageUrl)
        val wv = createConfiguredWebView(
            sessionId = tabId,
            isIncognito = tab.isIncognito,
            isDesktopMode = tab.isDesktopMode,
            customUa = tab.customUserAgent,
            onStateUpdate = { updateFn ->
                _tabs.update { list -> list.map { if (it.id == tabId) updateFn(it) else it } }
            },
            onOpenNewTab = { newUrl ->
                createTab(url = newUrl, incognito = tab.isIncognito, makeActive = true)
            },
            onHistoryVisit = { title, url ->
                if (!tab.isIncognito) {
                    scope.launch { browserRepository.recordHistory(title, url) }
                }
                persistWorkspaceTabs()
            }
        )
        webViewPool[tabId] = wv
        if (UrlSecurityValidator.isAllowedWebNavigation(tab.url)) {
            wv.loadUrl(tab.url)
        }
        return wv
    }

    fun peekWebView(tabId: String): WebView? = webViewPool[tabId]

    // Split View WebView Management
    fun getSplitWebView(panelId: String): WebView {
        splitWebViewPool[panelId]?.let { existing ->
            (existing.parent as? ViewGroup)?.removeView(existing)
            return existing
        }
        val stateFlow = if (panelId == "split_left") _splitLeft else _splitRight
        val initial = stateFlow.value
        val wv = createConfiguredWebView(
            sessionId = panelId,
            isIncognito = false,
            isDesktopMode = initial.isDesktopMode,
            customUa = null,
            onStateUpdate = { updateFn ->
                stateFlow.update { cur ->
                    val temp = BrowserTabState(
                        id = cur.panelId,
                        url = cur.url,
                        title = cur.title,
                        isLoading = cur.isLoading,
                        progress = cur.progress,
                        canGoBack = cur.canGoBack,
                        canGoForward = cur.canGoForward,
                        isDesktopMode = cur.isDesktopMode
                    )
                    val updated = updateFn(temp)
                    cur.copy(
                        url = updated.url,
                        title = updated.title,
                        isLoading = updated.isLoading,
                        progress = updated.progress,
                        canGoBack = updated.canGoBack,
                        canGoForward = updated.canGoForward
                    )
                }
            },
            onOpenNewTab = { newUrl ->
                val targetPanel = if (panelId == "split_left") "split_right" else "split_left"
                navigateSplitPanel(targetPanel, newUrl)
            },
            onHistoryVisit = { title, url ->
                scope.launch { browserRepository.recordHistory(title, url) }
            }
        )
        splitWebViewPool[panelId] = wv
        wv.loadUrl(initial.url)
        return wv
    }

    fun navigateSplitPanel(panelId: String, rawInput: String) {
        val resolved = UrlSecurityValidator.resolveInputToUrl(rawInput, currentPreferences.searchEngine)
        val flow = if (panelId == "split_left") _splitLeft else _splitRight
        flow.update { it.copy(url = resolved) }
        splitWebViewPool[panelId]?.loadUrl(resolved)
    }

    fun splitGoBack(panelId: String) {
        splitWebViewPool[panelId]?.let { if (it.canGoBack()) it.goBack() }
    }

    fun splitGoForward(panelId: String) {
        splitWebViewPool[panelId]?.let { if (it.canGoForward()) it.goForward() }
    }

    fun splitReload(panelId: String) {
        splitWebViewPool[panelId]?.reload()
    }

    fun swapSplitPanels() {
        val leftState = _splitLeft.value
        val rightState = _splitRight.value
        _splitLeft.value = rightState.copy(panelId = "split_left")
        _splitRight.value = leftState.copy(panelId = "split_right")

        val leftWv = splitWebViewPool["split_left"]
        val rightWv = splitWebViewPool["split_right"]
        if (leftWv != null && rightWv != null) {
            splitWebViewPool["split_left"] = rightWv
            splitWebViewPool["split_right"] = leftWv
        } else {
            leftWv?.loadUrl(_splitLeft.value.url)
            rightWv?.loadUrl(_splitRight.value.url)
        }
    }

    fun openInSplitPanel(panelId: String, url: String) {
        navigateSplitPanel(panelId, url)
    }

    fun executeVideoControlJs(tabId: String, script: String) {
        webViewPool[tabId]?.evaluateJavascript(script, null)
    }

    fun clearAllCacheAndCookies(clearCookies: Boolean, clearCache: Boolean) {
        if (clearCache) {
            webViewPool.values.forEach { it.clearCache(true) }
            splitWebViewPool.values.forEach { it.clearCache(true) }
            WebStorage.getInstance().deleteAllData()
        }
        if (clearCookies) {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
    }

    fun clearIncognitoSessionData() {
        runCatching {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                val store = ProfileStore.getInstance()
                if (store.getAllProfileNames().contains("IncognitoProfile")) {
                    val profile = store.getProfile("IncognitoProfile")
                    profile?.cookieManager?.removeAllCookies(null)
                    profile?.webStorage?.deleteAllData()
                }
            }
        }
    }

    fun trimUnusedWebViewsOnLowMemory() {
        val activeId = _activeTabId.value
        val toDestroy = webViewPool.keys.filter { it != activeId }
        toDestroy.forEach { destroyWebView(it) }
    }

    private fun destroyWebView(tabId: String) {
        webViewPool.remove(tabId)?.let { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.stopLoading()
            wv.loadUrl("about:blank")
            wv.clearHistory()
            wv.removeAllViews()
            wv.destroy()
        }
    }

    private fun applyPreferencesToExistingWebViews(prefs: BrowserPreferences) {
        webViewPool.forEach { (tabId, wv) ->
            val tab = _tabs.value.firstOrNull { it.id == tabId }
            wv.settings.javaScriptEnabled = prefs.javaScriptEnabled
            applyUserAgentAndViewport(
                wv,
                prefs,
                tab?.isDesktopMode ?: prefs.desktopModeGlobal,
                tab?.customUserAgent
            )
        }
        splitWebViewPool.forEach { (_, wv) ->
            wv.settings.javaScriptEnabled = prefs.javaScriptEnabled
        }
    }

    private fun applyUserAgentAndViewport(
        webView: WebView,
        prefs: BrowserPreferences,
        isDesktop: Boolean,
        customUa: String?
    ) {
        val ua = if (!customUa.isNullOrBlank()) {
            customUa
        } else {
            UserAgentManager.resolveUserAgent(
                context = context,
                mode = prefs.userAgentMode,
                customUserAgent = prefs.customUserAgentString,
                perTabDesktopOverride = isDesktop
            )
        }
        webView.settings.apply {
            userAgentString = ua
            useWideViewPort = true
            loadWithOverviewMode = isDesktop
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(
        sessionId: String,
        isIncognito: Boolean,
        isDesktopMode: Boolean,
        customUa: String?,
        onStateUpdate: ((BrowserTabState) -> BrowserTabState) -> Unit,
        onOpenNewTab: (String) -> Unit,
        onHistoryVisit: (String, String) -> Unit
    ): WebView {
        val webView = WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            if (isIncognito && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                runCatching {
                    WebViewCompat.setProfile(this, "IncognitoProfile")
                }
            }
            settings.apply {
                javaScriptEnabled = currentPreferences.javaScriptEnabled
                domStorageEnabled = true
                databaseEnabled = !isIncognito
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                mediaPlaybackRequiresUserGesture = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    safeBrowsingEnabled = true
                }
                if (isIncognito) {
                    cacheMode = WebSettings.LOAD_NO_CACHE
                }
            }
            applyUserAgentAndViewport(this, currentPreferences, isDesktopMode, customUa)
        }

        webView.setOnLongClickListener {
            val hitResult = webView.hitTestResult
            val extra = hitResult.extra
            when (hitResult.type) {
                WebView.HitTestResult.SRC_ANCHOR_TYPE,
                WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE,
                WebView.HitTestResult.IMAGE_TYPE -> {
                    if (!extra.isNullOrBlank() && UrlSecurityValidator.isAllowedWebNavigation(extra)) {
                        _events.tryEmit(
                            BrowserEvent.LongPressLink(
                                url = extra,
                                extraTitle = null,
                                isImage = hitResult.type == WebView.HitTestResult.IMAGE_TYPE
                            )
                        )
                        true
                    } else false
                }
                else -> false
            }
        }

        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            scope.launch {
                val res = downloadRepository.enqueueDownload(
                    url = url,
                    userAgent = userAgent,
                    contentDisposition = contentDisposition,
                    mimeType = mimeType,
                    showNotification = currentPreferences.downloadNotificationsEnabled
                )
                res.onSuccess {
                    _events.tryEmit(BrowserEvent.DownloadStarted("Download started"))
                }.onFailure { err ->
                    _events.tryEmit(BrowserEvent.DownloadFailed(err.message ?: "Download failed"))
                }
            }
        }

        webView.webViewClient = object : WebViewClient() {
            @Volatile
            private var trackedPageUrl: String = ""

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val targetUrl = request?.url?.toString() ?: return false
                return !UrlSecurityValidator.isAllowedWebNavigation(targetUrl)
            }

            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                if (request == null) return null
                return adBlockerEngine.shouldBlock(
                    request = request,
                    currentPageUrl = trackedPageUrl.ifBlank { request.requestHeaders["Referer"] },
                    sessionId = sessionId,
                    onBlockedCallback = {
                        val count = adBlockerEngine.getBlockedCountForSession(sessionId)
                        onStateUpdate { it.copy(blockedCount = count) }
                        scope.launch { preferencesDataStore.incrementBlockedRequests(1L) }
                    }
                )
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                val safeUrl = url.orEmpty()
                if (safeUrl.isNotEmpty()) trackedPageUrl = safeUrl
                onStateUpdate {
                    it.copy(
                        url = safeUrl,
                        isLoading = true,
                        progress = 10,
                        canGoBack = view?.canGoBack() ?: false,
                        canGoForward = view?.canGoForward() ?: false,
                        favicon = favicon ?: it.favicon
                    )
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val finalUrl = url ?: view?.url.orEmpty()
                if (finalUrl.isNotEmpty()) trackedPageUrl = finalUrl
                val title = view?.title?.takeIf { it.isNotBlank() }
                    ?: UrlSecurityValidator.extractHost(finalUrl).ifBlank { "Webpage" }
                onStateUpdate {
                    it.copy(
                        url = finalUrl,
                        title = title,
                        isLoading = false,
                        progress = 100,
                        canGoBack = view?.canGoBack() ?: false,
                        canGoForward = view?.canGoForward() ?: false
                    )
                }
                onHistoryVisit(title, finalUrl)

                // Detect if page contains HTML5 video elements (read-only query, no sensitive bridge)
                view?.evaluateJavascript(
                    "(function(){ return document.querySelectorAll('video').length > 0; })();"
                ) { result ->
                    val hasVideo = result == "true"
                    onStateUpdate { it.copy(hasActiveVideo = hasVideo) }
                }
            }

            override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                // Security mandate: NEVER call handler.proceed() on SSL errors
                handler?.cancel()
                _events.tryEmit(BrowserEvent.ToastMessage("Blocked insecure SSL connection"))
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                onStateUpdate {
                    it.copy(
                        progress = newProgress,
                        isLoading = newProgress in 1..99
                    )
                }
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) {
                    onStateUpdate { it.copy(title = title) }
                }
            }

            override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                if (icon != null) {
                    onStateUpdate { it.copy(favicon = icon) }
                }
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                val origin = request.origin?.toString().orEmpty()
                val resources = request.resources?.toList().orEmpty()
                scope.launch {
                    val saved = browserRepository.getWebsitePermission(origin)
                    val needsVideo = PermissionRequest.RESOURCE_VIDEO_CAPTURE in resources
                    val needsAudio = PermissionRequest.RESOURCE_AUDIO_CAPTURE in resources
                    if (saved != null &&
                        (!needsVideo || saved.cameraAllowed) &&
                        (!needsAudio || saved.microphoneAllowed)
                    ) {
                        request.grant(request.resources)
                    } else {
                        _events.tryEmit(
                            BrowserEvent.WebsitePermissionPrompt(
                                origin = origin,
                                resources = resources,
                                onResult = { granted ->
                                    if (granted) request.grant(request.resources) else request.deny()
                                }
                            )
                        )
                    }
                }
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?
            ) {
                if (origin == null || callback == null) return
                scope.launch {
                    val saved = browserRepository.getWebsitePermission(origin)
                    if (saved?.locationAllowed == true) {
                        callback.invoke(origin, true, false)
                    } else {
                        _events.tryEmit(
                            BrowserEvent.WebsitePermissionPrompt(
                                origin = origin,
                                resources = listOf("LOCATION"),
                                onResult = { granted -> callback.invoke(origin, granted, false) }
                            )
                        )
                    }
                }
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (view != null && callback != null) {
                    _events.tryEmit(BrowserEvent.EnterCustomView(view, callback))
                }
            }

            override fun onHideCustomView() {
                _events.tryEmit(BrowserEvent.ExitCustomView)
            }
        }

        return webView
    }

    private fun persistWorkspaceTabs() {
        val activeId = _activeTabId.value
        val snapshot = _tabs.value.filter { !it.isIncognito }.mapIndexed { idx, t ->
            WorkspaceTabEntity(
                id = t.id,
                title = t.title,
                url = t.url,
                isDesktopMode = t.isDesktopMode,
                position = idx,
                isActive = t.id == activeId
            )
        }
        scope.launch {
            browserRepository.saveWorkspaceTabs(snapshot)
        }
    }
}
