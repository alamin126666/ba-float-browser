package com.example.data.models

import android.graphics.Bitmap

enum class SearchEngine(
    val displayName: String,
    val searchUrlTemplate: String,
    val homeUrl: String
) {
    GOOGLE(
        displayName = "Google",
        searchUrlTemplate = "https://www.google.com/search?q=%s",
        homeUrl = "https://www.google.com"
    ),
    DUCKDUCKGO(
        displayName = "DuckDuckGo",
        searchUrlTemplate = "https://duckduckgo.com/?q=%s",
        homeUrl = "https://duckduckgo.com"
    ),
    BING(
        displayName = "Bing",
        searchUrlTemplate = "https://www.bing.com/search?q=%s",
        homeUrl = "https://www.bing.com"
    ),
    BRAVE(
        displayName = "Brave",
        searchUrlTemplate = "https://search.brave.com/search?q=%s",
        homeUrl = "https://search.brave.com"
    ),
    ECOSIA(
        displayName = "Ecosia",
        searchUrlTemplate = "https://www.ecosia.org/search?q=%s",
        homeUrl = "https://www.ecosia.org"
    );

    fun buildSearchUrl(query: String): String {
        val encoded = android.net.Uri.encode(query.trim())
        return searchUrlTemplate.replace("%s", encoded)
    }
}

enum class UserAgentMode(val label: String) {
    ANDROID_MOBILE("Android Mobile"),
    DESKTOP_BROWSER("Desktop Browser"),
    CUSTOM("Custom User-Agent")
}

enum class StartupBehavior(val label: String) {
    HOME_DASHBOARD("Open Home Dashboard"),
    RESTORE_TABS("Restore Previous Tabs"),
    OPEN_HOMEPAGE("Load Homepage")
}

enum class FloatingDefaultSize(val label: String, val widthFraction: Float, val heightFraction: Float) {
    COMPACT("Compact", 0.72f, 0.42f),
    BALANCED("Balanced", 0.84f, 0.52f),
    LARGE("Large", 0.94f, 0.65f)
}

enum class FloatingDefaultPosition(val label: String) {
    TOP_RIGHT("Top Right"),
    CENTER("Center"),
    BOTTOM_RIGHT("Bottom Right")
}

data class BrowserTabState(
    val id: String,
    val url: String,
    val title: String = "New Tab",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isIncognito: Boolean = false,
    val isDesktopMode: Boolean = false,
    val customUserAgent: String? = null,
    val favicon: Bitmap? = null,
    val blockedCount: Int = 0,
    val hasActiveVideo: Boolean = false
)

data class ClosedTabRecord(
    val title: String,
    val url: String,
    val isDesktopMode: Boolean,
    val closedAt: Long = System.currentTimeMillis()
)

data class FloatingWindowState(
    val id: String,
    val title: String = "Floating Tab",
    val url: String = "https://www.google.com",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isMinimized: Boolean = false,
    val isMaximized: Boolean = false,
    val isDesktopMode: Boolean = false,
    val x: Int = 40,
    val y: Int = 180,
    val width: Int = 820,
    val height: Int = 1050,
    val alpha: Float = 1.0f,
    val createdAt: Long = System.currentTimeMillis()
)

data class SplitPanelState(
    val panelId: String,
    val url: String,
    val title: String = "Split Panel",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isDesktopMode: Boolean = false
)

data class MediaPlaybackState(
    val isPlaying: Boolean = false,
    val title: String = "",
    val sourceUrl: String = "",
    val isBackgroundAudioActive: Boolean = false,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L
)

data class BrowserPreferences(
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    val homepageUrl: String = "https://www.google.com",
    val startupBehavior: StartupBehavior = StartupBehavior.HOME_DASHBOARD,
    val javaScriptEnabled: Boolean = true,
    val desktopModeGlobal: Boolean = false,
    val userAgentMode: UserAgentMode = UserAgentMode.ANDROID_MOBILE,
    val customUserAgentString: String = "",
    val openExternalLinksInNewTab: Boolean = true,
    val floatingDefaultSize: FloatingDefaultSize = FloatingDefaultSize.BALANCED,
    val floatingDefaultPosition: FloatingDefaultPosition = FloatingDefaultPosition.CENTER,
    val bubbleSnapToEdge: Boolean = true,
    val bubbleAutoMinimizeEnabled: Boolean = true,
    val floatingTransparency: Float = 1.0f,
    val maxFloatingWindows: Int = 5,
    val videoGesturesEnabled: Boolean = true,
    val videoGestureSensitivity: Float = 1.0f,
    val videoPlaybackSpeed: Float = 1.0f,
    val backgroundAudioEnabled: Boolean = true,
    val mediaNotificationsEnabled: Boolean = true,
    val incognitoByDefault: Boolean = false,
    val adBlockingEnabled: Boolean = true,
    val trackerBlockingEnabled: Boolean = true,
    val biometricLockEnabled: Boolean = false,
    val pinLockHash: String = "",
    val pinLockSalt: String = "",
    val downloadNotificationsEnabled: Boolean = true,
    val blockedRequestsTotal: Long = 0L
)
