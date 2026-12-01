package com.example.features.floating

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.datastore.BrowserPreferencesDataStore
import com.example.data.models.BrowserPreferences
import com.example.data.models.FloatingDefaultSize
import com.example.data.models.FloatingWindowState
import com.example.floating.FloatingWindowManager
import com.example.video.VideoPlayerManager
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class FloatingUiState(
    val windows: List<FloatingWindowState> = emptyList(),
    val preferences: BrowserPreferences = BrowserPreferences()
)

class FloatingViewModel(
    private val floatingWindowManager: FloatingWindowManager,
    private val preferencesDataStore: BrowserPreferencesDataStore,
    val videoPlayerManager: VideoPlayerManager
) : ViewModel() {

    val uiState: StateFlow<FloatingUiState> = combine(
        floatingWindowManager.windows,
        preferencesDataStore.preferencesFlow
    ) { windows, prefs ->
        FloatingUiState(windows = windows, preferences = prefs)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = FloatingUiState()
    )

    fun launchWindow(url: String, startMinimized: Boolean = false): Boolean =
        floatingWindowManager.launchFloatingWindow(url, startMinimized)

    fun minimizeWindow(id: String) = floatingWindowManager.minimizeWindow(id)
    fun restoreWindow(id: String) = floatingWindowManager.restoreWindow(id)
    fun bringToFront(id: String) = floatingWindowManager.bringToFront(id)
    fun closeWindow(id: String) = floatingWindowManager.closeWindow(id)
    fun closeAllWindows() = floatingWindowManager.closeAllWindows()

    fun setDefaultSize(size: FloatingDefaultSize) {
        viewModelScope.launch { preferencesDataStore.setFloatingDefaultSize(size) }
    }

    fun setTransparency(alpha: Float) {
        viewModelScope.launch { preferencesDataStore.setFloatingTransparency(alpha) }
    }

    fun setSnapToEdge(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setBubbleSnapToEdge(enabled) }
    }

    fun launchFloatingVideoStream(url: String, title: String) {
        videoPlayerManager.openMediaInFloatingPlayer(
            mediaUrl = url,
            title = title,
            playbackSpeed = uiState.value.preferences.videoPlaybackSpeed
        )
    }

    class Factory(
        private val floatingWindowManager: FloatingWindowManager,
        private val preferencesDataStore: BrowserPreferencesDataStore,
        private val videoPlayerManager: VideoPlayerManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FloatingViewModel(floatingWindowManager, preferencesDataStore, videoPlayerManager) as T
        }
    }
}
