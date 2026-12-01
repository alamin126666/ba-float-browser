package com.example.features.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.browser.BrowserManager
import com.example.core.datastore.BrowserPreferencesDataStore
import com.example.core.security.AppLockManager
import com.example.data.models.AllowlistSiteEntity
import com.example.data.models.BrowserPreferences
import com.example.data.models.FloatingDefaultPosition
import com.example.data.models.FloatingDefaultSize
import com.example.data.models.SearchEngine
import com.example.data.models.StartupBehavior
import com.example.data.models.UserAgentMode
import com.example.data.models.UserAgentProfileEntity
import com.example.data.models.WebsitePermissionEntity
import com.example.data.repository.BrowserRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val preferences: BrowserPreferences = BrowserPreferences(),
    val userAgentProfiles: List<UserAgentProfileEntity> = emptyList(),
    val allowlistSites: List<AllowlistSiteEntity> = emptyList(),
    val websitePermissions: List<WebsitePermissionEntity> = emptyList()
)

class SettingsViewModel(
    private val preferencesDataStore: BrowserPreferencesDataStore,
    private val browserRepository: BrowserRepository,
    private val browserManager: BrowserManager
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesDataStore.preferencesFlow,
        browserRepository.allUserAgentProfiles,
        browserRepository.allowlistedSites,
        browserRepository.websitePermissions
    ) { prefs, profiles, allowlist, sitePerms ->
        SettingsUiState(
            preferences = prefs,
            userAgentProfiles = profiles,
            allowlistSites = allowlist,
            websitePermissions = sitePerms
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState()
    )

    fun setSearchEngine(engine: SearchEngine) = launch { preferencesDataStore.setSearchEngine(engine) }
    fun setHomepageUrl(url: String) = launch { preferencesDataStore.setHomepageUrl(url.trim()) }
    fun setStartupBehavior(behavior: StartupBehavior) = launch { preferencesDataStore.setStartupBehavior(behavior) }
    fun setJavaScriptEnabled(enabled: Boolean) = launch { preferencesDataStore.setJavaScriptEnabled(enabled) }
    fun setDesktopModeGlobal(enabled: Boolean) = launch { preferencesDataStore.setDesktopModeGlobal(enabled) }
    fun setUserAgentMode(mode: UserAgentMode, customUa: String? = null) = launch {
        preferencesDataStore.setUserAgentMode(mode, customUa)
    }
    fun setOpenExternalLinksInNewTab(enabled: Boolean) = launch { preferencesDataStore.setOpenExternalLinksInNewTab(enabled) }

    fun saveCustomUserAgent(name: String, ua: String, isDesktop: Boolean) = launch {
        browserRepository.saveCustomUserAgent(name, ua, isDesktop)
    }

    fun deleteCustomUserAgent(id: Long) = launch {
        browserRepository.deleteCustomUserAgent(id)
    }

    fun setFloatingSize(size: FloatingDefaultSize) = launch { preferencesDataStore.setFloatingDefaultSize(size) }
    fun setFloatingPosition(position: FloatingDefaultPosition) = launch { preferencesDataStore.setFloatingDefaultPosition(position) }
    fun setBubbleSnap(enabled: Boolean) = launch { preferencesDataStore.setBubbleSnapToEdge(enabled) }
    fun setBubbleAutoMinimize(enabled: Boolean) = launch { preferencesDataStore.setBubbleAutoMinimize(enabled) }
    fun setFloatingTransparency(alpha: Float) = launch { preferencesDataStore.setFloatingTransparency(alpha) }
    fun setMaxFloatingWindows(count: Int) = launch { preferencesDataStore.setMaxFloatingWindows(count) }

    fun setVideoGesturesEnabled(enabled: Boolean) = launch { preferencesDataStore.setVideoGesturesEnabled(enabled) }
    fun setVideoGestureSensitivity(value: Float) = launch { preferencesDataStore.setVideoGestureSensitivity(value) }
    fun setVideoPlaybackSpeed(speed: Float) = launch { preferencesDataStore.setVideoPlaybackSpeed(speed) }
    fun setBackgroundAudioEnabled(enabled: Boolean) = launch { preferencesDataStore.setBackgroundAudioEnabled(enabled) }
    fun setMediaNotificationsEnabled(enabled: Boolean) = launch { preferencesDataStore.setMediaNotificationsEnabled(enabled) }

    fun setIncognitoByDefault(enabled: Boolean) = launch { preferencesDataStore.setIncognitoByDefault(enabled) }
    fun setAdBlockingEnabled(enabled: Boolean) = launch { preferencesDataStore.setAdBlockingEnabled(enabled) }
    fun setTrackerBlockingEnabled(enabled: Boolean) = launch { preferencesDataStore.setTrackerBlockingEnabled(enabled) }
    fun setBiometricLockEnabled(enabled: Boolean) = launch { preferencesDataStore.setBiometricLockEnabled(enabled) }

    fun setPinLock(pin: String) = launch {
        val (hash, salt) = AppLockManager.hashPin(pin)
        preferencesDataStore.setPinLock(hash, salt)
    }

    fun clearPinLock() = launch { preferencesDataStore.clearPinLock() }

    fun removeAllowlistDomain(domain: String) = launch { browserRepository.removeAllowlistDomain(domain) }
    fun addAllowlistDomain(domain: String) = launch { browserRepository.toggleSiteAllowlist(domain) }

    fun deleteWebsitePermission(origin: String) = launch { browserRepository.deleteWebsitePermission(origin) }
    fun clearAllWebsitePermissions() = launch { browserRepository.clearAllWebsitePermissions() }

    fun setDownloadNotificationsEnabled(enabled: Boolean) = launch { preferencesDataStore.setDownloadNotificationsEnabled(enabled) }

    fun clearBrowsingData(history: Boolean, cache: Boolean, cookies: Boolean) = launch {
        if (history) browserRepository.clearAllHistory()
        browserManager.clearAllCacheAndCookies(clearCookies = cookies, clearCache = cache)
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    class Factory(
        private val preferencesDataStore: BrowserPreferencesDataStore,
        private val browserRepository: BrowserRepository,
        private val browserManager: BrowserManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(preferencesDataStore, browserRepository, browserManager) as T
        }
    }
}
