package com.example.floating

import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.core.datastore.BrowserPreferencesDataStore
import com.example.core.permissions.PermissionHelper
import com.example.core.security.UrlSecurityValidator
import com.example.data.models.BrowserPreferences
import com.example.data.models.FloatingWindowState
import com.example.services.FloatingWindowService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class FloatingWindowManager(
    private val context: Context,
    private val preferencesDataStore: BrowserPreferencesDataStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _windows = MutableStateFlow<List<FloatingWindowState>>(emptyList())
    val windows: StateFlow<List<FloatingWindowState>> = _windows.asStateFlow()

    @Volatile
    var preferences: BrowserPreferences = BrowserPreferences()
        private set

    init {
        scope.launch {
            preferencesDataStore.preferencesFlow.collect { prefs ->
                preferences = prefs
            }
        }
    }

    fun launchFloatingWindow(url: String = preferences.homepageUrl, startMinimized: Boolean = false): Boolean {
        if (!PermissionHelper.canDrawOverlays(context)) {
            return false
        }
        val maxAllowed = preferences.maxFloatingWindows.coerceIn(1, 5)
        if (_windows.value.size >= maxAllowed) {
            return false
        }
        val resolvedUrl = UrlSecurityValidator.resolveInputToUrl(url, preferences.searchEngine)
        val id = UUID.randomUUID().toString()
        val displayMetrics = context.resources.displayMetrics
        val screenW = displayMetrics.widthPixels
        val screenH = displayMetrics.heightPixels

        val sizePreset = preferences.floatingDefaultSize
        val targetW = (screenW * sizePreset.widthFraction).toInt().coerceAtLeast(540)
        val targetH = (screenH * sizePreset.heightFraction).toInt().coerceAtLeast(620)
        val offsetIndex = _windows.value.size * 36
        val startX = ((screenW - targetW) / 2 + offsetIndex).coerceIn(24, (screenW - targetW).coerceAtLeast(24))
        val startY = when (preferences.floatingDefaultPosition) {
            com.example.data.models.FloatingDefaultPosition.TOP_RIGHT -> 120 + offsetIndex
            com.example.data.models.FloatingDefaultPosition.CENTER -> ((screenH - targetH) / 2 + offsetIndex).coerceAtLeast(100)
            com.example.data.models.FloatingDefaultPosition.BOTTOM_RIGHT -> (screenH - targetH - 160).coerceAtLeast(120)
        }

        val state = FloatingWindowState(
            id = id,
            title = UrlSecurityValidator.extractHost(resolvedUrl).ifBlank { "Floating Browser" },
            url = resolvedUrl,
            isMinimized = startMinimized,
            x = startX,
            y = startY,
            width = targetW,
            height = targetH,
            alpha = preferences.floatingTransparency
        )
        _windows.update { it + state }
        sendServiceAction(FloatingWindowService.ACTION_ADD_WINDOW, id)
        return true
    }

    fun minimizeWindow(id: String) {
        updateWindow(id) { it.copy(isMinimized = true, isMaximized = false) }
        sendServiceAction(FloatingWindowService.ACTION_SYNC_WINDOWS, id)
    }

    fun restoreWindow(id: String) {
        updateWindow(id) { it.copy(isMinimized = false) }
        sendServiceAction(FloatingWindowService.ACTION_SYNC_WINDOWS, id)
    }

    fun toggleMaximize(id: String) {
        updateWindow(id) { it.copy(isMaximized = !it.isMaximized, isMinimized = false) }
        sendServiceAction(FloatingWindowService.ACTION_SYNC_WINDOWS, id)
    }

    fun closeWindow(id: String) {
        _windows.update { list -> list.filterNot { it.id == id } }
        sendServiceAction(FloatingWindowService.ACTION_REMOVE_WINDOW, id)
    }

    fun closeAllWindows() {
        _windows.value = emptyList()
        sendServiceAction(FloatingWindowService.ACTION_STOP_ALL, null)
    }

    fun updateWindow(id: String, transform: (FloatingWindowState) -> FloatingWindowState) {
        _windows.update { list ->
            list.map { if (it.id == id) transform(it) else it }
        }
    }

    fun bringToFront(id: String) {
        _windows.update { list ->
            val target = list.firstOrNull { it.id == id } ?: return@update list
            list.filterNot { it.id == id } + target.copy(isMinimized = false)
        }
        sendServiceAction(FloatingWindowService.ACTION_BRING_TO_FRONT, id)
    }

    private fun sendServiceAction(action: String, windowId: String?) {
        val intent = Intent(context, FloatingWindowService::class.java).apply {
            this.action = action
            if (windowId != null) putExtra(FloatingWindowService.EXTRA_WINDOW_ID, windowId)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }
}
