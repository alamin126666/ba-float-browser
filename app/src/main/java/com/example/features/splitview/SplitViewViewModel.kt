package com.example.features.splitview

import android.webkit.WebView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.browser.BrowserManager
import com.example.data.models.SplitPanelState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SplitViewViewModel(
    private val browserManager: BrowserManager
) : ViewModel() {

    val leftPanel: StateFlow<SplitPanelState> = browserManager.splitLeft
    val rightPanel: StateFlow<SplitPanelState> = browserManager.splitRight

    private val _splitRatio = MutableStateFlow(0.5f)
    val splitRatio: StateFlow<Float> = _splitRatio.asStateFlow()

    private val _leftVisible = MutableStateFlow(true)
    val leftVisible: StateFlow<Boolean> = _leftVisible.asStateFlow()

    private val _rightVisible = MutableStateFlow(true)
    val rightVisible: StateFlow<Boolean> = _rightVisible.asStateFlow()

    fun getWebView(panelId: String): WebView = browserManager.getSplitWebView(panelId)
    fun navigate(panelId: String, input: String) = browserManager.navigateSplitPanel(panelId, input)
    fun goBack(panelId: String) = browserManager.splitGoBack(panelId)
    fun goForward(panelId: String) = browserManager.splitGoForward(panelId)
    fun reload(panelId: String) = browserManager.splitReload(panelId)
    fun swapPanels() = browserManager.swapSplitPanels()

    fun setSplitRatio(ratio: Float) {
        _splitRatio.value = ratio.coerceIn(0.25f, 0.75f)
    }

    fun closePanel(panelId: String) {
        if (panelId == "split_left" && _rightVisible.value) {
            _leftVisible.value = false
        } else if (panelId == "split_right" && _leftVisible.value) {
            _rightVisible.value = false
        }
    }

    fun restoreBothPanels() {
        _leftVisible.value = true
        _rightVisible.value = true
        _splitRatio.value = 0.5f
    }

    class Factory(private val browserManager: BrowserManager) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SplitViewViewModel(browserManager) as T
        }
    }
}
