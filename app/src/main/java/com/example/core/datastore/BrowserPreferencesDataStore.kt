package com.example.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.models.BrowserPreferences
import com.example.data.models.FloatingDefaultPosition
import com.example.data.models.FloatingDefaultSize
import com.example.data.models.SearchEngine
import com.example.data.models.StartupBehavior
import com.example.data.models.UserAgentMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.browserDataStore: DataStore<Preferences> by preferencesDataStore(name = "ba_float_browser_prefs")

class BrowserPreferencesDataStore(private val context: Context) {

    private object Keys {
        val SEARCH_ENGINE = stringPreferencesKey("search_engine")
        val HOMEPAGE_URL = stringPreferencesKey("homepage_url")
        val STARTUP_BEHAVIOR = stringPreferencesKey("startup_behavior")
        val JAVASCRIPT_ENABLED = booleanPreferencesKey("javascript_enabled")
        val DESKTOP_MODE_GLOBAL = booleanPreferencesKey("desktop_mode_global")
        val USER_AGENT_MODE = stringPreferencesKey("user_agent_mode")
        val CUSTOM_UA_STRING = stringPreferencesKey("custom_ua_string")
        val OPEN_EXTERNAL_IN_NEW_TAB = booleanPreferencesKey("open_external_in_new_tab")
        val FLOATING_DEFAULT_SIZE = stringPreferencesKey("floating_default_size")
        val FLOATING_DEFAULT_POSITION = stringPreferencesKey("floating_default_position")
        val BUBBLE_SNAP_TO_EDGE = booleanPreferencesKey("bubble_snap_to_edge")
        val BUBBLE_AUTO_MINIMIZE = booleanPreferencesKey("bubble_auto_minimize")
        val FLOATING_TRANSPARENCY = floatPreferencesKey("floating_transparency")
        val MAX_FLOATING_WINDOWS = intPreferencesKey("max_floating_windows")
        val VIDEO_GESTURES_ENABLED = booleanPreferencesKey("video_gestures_enabled")
        val VIDEO_GESTURE_SENSITIVITY = floatPreferencesKey("video_gesture_sensitivity")
        val VIDEO_PLAYBACK_SPEED = floatPreferencesKey("video_playback_speed")
        val BACKGROUND_AUDIO_ENABLED = booleanPreferencesKey("background_audio_enabled")
        val MEDIA_NOTIFICATIONS_ENABLED = booleanPreferencesKey("media_notifications_enabled")
        val INCOGNITO_BY_DEFAULT = booleanPreferencesKey("incognito_by_default")
        val AD_BLOCKING_ENABLED = booleanPreferencesKey("ad_blocking_enabled")
        val TRACKER_BLOCKING_ENABLED = booleanPreferencesKey("tracker_blocking_enabled")
        val BIOMETRIC_LOCK_ENABLED = booleanPreferencesKey("biometric_lock_enabled")
        val PIN_LOCK_HASH = stringPreferencesKey("pin_lock_hash")
        val PIN_LOCK_SALT = stringPreferencesKey("pin_lock_salt")
        val DOWNLOAD_NOTIFICATIONS_ENABLED = booleanPreferencesKey("download_notifications_enabled")
        val BLOCKED_REQUESTS_TOTAL = longPreferencesKey("blocked_requests_total")
    }

    val preferencesFlow: Flow<BrowserPreferences> = context.browserDataStore.data.map { prefs ->
        BrowserPreferences(
            searchEngine = prefs[Keys.SEARCH_ENGINE]?.let { runCatching { SearchEngine.valueOf(it) }.getOrNull() } ?: SearchEngine.GOOGLE,
            homepageUrl = prefs[Keys.HOMEPAGE_URL] ?: "https://www.google.com",
            startupBehavior = prefs[Keys.STARTUP_BEHAVIOR]?.let { runCatching { StartupBehavior.valueOf(it) }.getOrNull() } ?: StartupBehavior.HOME_DASHBOARD,
            javaScriptEnabled = prefs[Keys.JAVASCRIPT_ENABLED] ?: true,
            desktopModeGlobal = prefs[Keys.DESKTOP_MODE_GLOBAL] ?: false,
            userAgentMode = prefs[Keys.USER_AGENT_MODE]?.let { runCatching { UserAgentMode.valueOf(it) }.getOrNull() } ?: UserAgentMode.ANDROID_MOBILE,
            customUserAgentString = prefs[Keys.CUSTOM_UA_STRING] ?: "",
            openExternalLinksInNewTab = prefs[Keys.OPEN_EXTERNAL_IN_NEW_TAB] ?: true,
            floatingDefaultSize = prefs[Keys.FLOATING_DEFAULT_SIZE]?.let { runCatching { FloatingDefaultSize.valueOf(it) }.getOrNull() } ?: FloatingDefaultSize.BALANCED,
            floatingDefaultPosition = prefs[Keys.FLOATING_DEFAULT_POSITION]?.let { runCatching { FloatingDefaultPosition.valueOf(it) }.getOrNull() } ?: FloatingDefaultPosition.CENTER,
            bubbleSnapToEdge = prefs[Keys.BUBBLE_SNAP_TO_EDGE] ?: true,
            bubbleAutoMinimizeEnabled = prefs[Keys.BUBBLE_AUTO_MINIMIZE] ?: true,
            floatingTransparency = prefs[Keys.FLOATING_TRANSPARENCY] ?: 1.0f,
            maxFloatingWindows = (prefs[Keys.MAX_FLOATING_WINDOWS] ?: 5).coerceIn(1, 5),
            videoGesturesEnabled = prefs[Keys.VIDEO_GESTURES_ENABLED] ?: true,
            videoGestureSensitivity = prefs[Keys.VIDEO_GESTURE_SENSITIVITY] ?: 1.0f,
            videoPlaybackSpeed = prefs[Keys.VIDEO_PLAYBACK_SPEED] ?: 1.0f,
            backgroundAudioEnabled = prefs[Keys.BACKGROUND_AUDIO_ENABLED] ?: true,
            mediaNotificationsEnabled = prefs[Keys.MEDIA_NOTIFICATIONS_ENABLED] ?: true,
            incognitoByDefault = prefs[Keys.INCOGNITO_BY_DEFAULT] ?: false,
            adBlockingEnabled = prefs[Keys.AD_BLOCKING_ENABLED] ?: true,
            trackerBlockingEnabled = prefs[Keys.TRACKER_BLOCKING_ENABLED] ?: true,
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK_ENABLED] ?: false,
            pinLockHash = prefs[Keys.PIN_LOCK_HASH] ?: "",
            pinLockSalt = prefs[Keys.PIN_LOCK_SALT] ?: "",
            downloadNotificationsEnabled = prefs[Keys.DOWNLOAD_NOTIFICATIONS_ENABLED] ?: true,
            blockedRequestsTotal = prefs[Keys.BLOCKED_REQUESTS_TOTAL] ?: 0L
        )
    }

    suspend fun setSearchEngine(engine: SearchEngine) = update { it[Keys.SEARCH_ENGINE] = engine.name }
    suspend fun setHomepageUrl(url: String) = update { it[Keys.HOMEPAGE_URL] = url }
    suspend fun setStartupBehavior(behavior: StartupBehavior) = update { it[Keys.STARTUP_BEHAVIOR] = behavior.name }
    suspend fun setJavaScriptEnabled(enabled: Boolean) = update { it[Keys.JAVASCRIPT_ENABLED] = enabled }
    suspend fun setDesktopModeGlobal(enabled: Boolean) = update {
        it[Keys.DESKTOP_MODE_GLOBAL] = enabled
        if (enabled && (it[Keys.USER_AGENT_MODE] ?: UserAgentMode.ANDROID_MOBILE.name) == UserAgentMode.ANDROID_MOBILE.name) {
            it[Keys.USER_AGENT_MODE] = UserAgentMode.DESKTOP_BROWSER.name
        } else if (!enabled && it[Keys.USER_AGENT_MODE] == UserAgentMode.DESKTOP_BROWSER.name) {
            it[Keys.USER_AGENT_MODE] = UserAgentMode.ANDROID_MOBILE.name
        }
    }

    suspend fun setUserAgentMode(mode: UserAgentMode, customUa: String? = null) = update {
        it[Keys.USER_AGENT_MODE] = mode.name
        it[Keys.DESKTOP_MODE_GLOBAL] = (mode == UserAgentMode.DESKTOP_BROWSER)
        if (customUa != null) {
            it[Keys.CUSTOM_UA_STRING] = customUa
        }
    }

    suspend fun setOpenExternalLinksInNewTab(enabled: Boolean) = update { it[Keys.OPEN_EXTERNAL_IN_NEW_TAB] = enabled }
    suspend fun setFloatingDefaultSize(size: FloatingDefaultSize) = update { it[Keys.FLOATING_DEFAULT_SIZE] = size.name }
    suspend fun setFloatingDefaultPosition(position: FloatingDefaultPosition) = update { it[Keys.FLOATING_DEFAULT_POSITION] = position.name }
    suspend fun setBubbleSnapToEdge(enabled: Boolean) = update { it[Keys.BUBBLE_SNAP_TO_EDGE] = enabled }
    suspend fun setBubbleAutoMinimize(enabled: Boolean) = update { it[Keys.BUBBLE_AUTO_MINIMIZE] = enabled }
    suspend fun setFloatingTransparency(alpha: Float) = update { it[Keys.FLOATING_TRANSPARENCY] = alpha.coerceIn(0.45f, 1.0f) }
    suspend fun setMaxFloatingWindows(count: Int) = update { it[Keys.MAX_FLOATING_WINDOWS] = count.coerceIn(1, 5) }
    suspend fun setVideoGesturesEnabled(enabled: Boolean) = update { it[Keys.VIDEO_GESTURES_ENABLED] = enabled }
    suspend fun setVideoGestureSensitivity(sensitivity: Float) = update { it[Keys.VIDEO_GESTURE_SENSITIVITY] = sensitivity.coerceIn(0.5f, 2.0f) }
    suspend fun setVideoPlaybackSpeed(speed: Float) = update { it[Keys.VIDEO_PLAYBACK_SPEED] = speed.coerceIn(0.5f, 2.0f) }
    suspend fun setBackgroundAudioEnabled(enabled: Boolean) = update { it[Keys.BACKGROUND_AUDIO_ENABLED] = enabled }
    suspend fun setMediaNotificationsEnabled(enabled: Boolean) = update { it[Keys.MEDIA_NOTIFICATIONS_ENABLED] = enabled }
    suspend fun setIncognitoByDefault(enabled: Boolean) = update { it[Keys.INCOGNITO_BY_DEFAULT] = enabled }
    suspend fun setAdBlockingEnabled(enabled: Boolean) = update { it[Keys.AD_BLOCKING_ENABLED] = enabled }
    suspend fun setTrackerBlockingEnabled(enabled: Boolean) = update { it[Keys.TRACKER_BLOCKING_ENABLED] = enabled }
    suspend fun setBiometricLockEnabled(enabled: Boolean) = update { it[Keys.BIOMETRIC_LOCK_ENABLED] = enabled }
    suspend fun setPinLock(hash: String, salt: String) = update {
        it[Keys.PIN_LOCK_HASH] = hash
        it[Keys.PIN_LOCK_SALT] = salt
    }
    suspend fun clearPinLock() = update {
        it.remove(Keys.PIN_LOCK_HASH)
        it.remove(Keys.PIN_LOCK_SALT)
    }
    suspend fun setDownloadNotificationsEnabled(enabled: Boolean) = update { it[Keys.DOWNLOAD_NOTIFICATIONS_ENABLED] = enabled }

    suspend fun incrementBlockedRequests(delta: Long = 1L) = update {
        val current = it[Keys.BLOCKED_REQUESTS_TOTAL] ?: 0L
        it[Keys.BLOCKED_REQUESTS_TOTAL] = current + delta
    }

    private suspend inline fun update(crossinline block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.browserDataStore.edit { prefs -> block(prefs) }
    }
}
