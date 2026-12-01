package com.example.features.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.browser.BrowserManager
import com.example.data.models.BookmarkEntity
import com.example.data.models.DownloadEntity
import com.example.data.models.HistoryEntity
import com.example.data.models.SavedSessionEntity
import com.example.data.repository.BrowserRepository
import com.example.data.repository.DownloadRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LibraryUiState(
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val history: List<HistoryEntity> = emptyList(),
    val downloads: List<DownloadEntity> = emptyList(),
    val sessions: List<SavedSessionEntity> = emptyList()
)

class LibraryViewModel(
    private val browserRepository: BrowserRepository,
    private val downloadRepository: DownloadRepository,
    private val browserManager: BrowserManager
) : ViewModel() {

    private val _selectedTabIndex = MutableStateFlow(0)
    val selectedTabIndex: StateFlow<Int> = _selectedTabIndex.asStateFlow()

    val uiState: StateFlow<LibraryUiState> = combine(
        browserRepository.allBookmarks,
        browserRepository.allHistory,
        downloadRepository.allDownloads,
        browserRepository.allSavedSessions
    ) { bookmarks, history, downloads, sessions ->
        LibraryUiState(
            bookmarks = bookmarks,
            history = history,
            downloads = downloads,
            sessions = sessions
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState()
    )

    fun selectTab(index: Int) {
        _selectedTabIndex.value = index.coerceIn(0, 3)
    }

    fun saveBookmark(bookmark: BookmarkEntity) {
        viewModelScope.launch { browserRepository.saveBookmark(bookmark) }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch { browserRepository.deleteBookmark(id) }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { browserRepository.deleteHistoryItem(id) }
    }

    fun clearAllHistory() {
        viewModelScope.launch { browserRepository.clearAllHistory() }
    }

    fun syncDownloads() {
        viewModelScope.launch { downloadRepository.syncDownloadStatus(null) }
    }

    fun openDownload(entity: DownloadEntity): Boolean = downloadRepository.openDownloadedFile(entity)

    fun deleteDownload(entity: DownloadEntity) {
        viewModelScope.launch { downloadRepository.deleteDownload(entity) }
    }

    fun saveCurrentTabsAsSession(name: String) {
        val urls = browserManager.tabs.value.filterNot { it.isIncognito }.map { it.url }
        viewModelScope.launch { browserRepository.saveSession(name, urls) }
    }

    fun restoreSession(session: SavedSessionEntity) {
        val urls = browserRepository.parseSessionUrls(session)
        browserManager.restoreSession(urls)
    }

    fun renameSession(session: SavedSessionEntity, newName: String) {
        viewModelScope.launch { browserRepository.renameSession(session, newName) }
    }

    fun deleteSession(id: Long) {
        viewModelScope.launch { browserRepository.deleteSession(id) }
    }

    fun openUrlInBrowser(url: String) {
        browserManager.createTab(url = url, makeActive = true)
    }

    class Factory(
        private val browserRepository: BrowserRepository,
        private val downloadRepository: DownloadRepository,
        private val browserManager: BrowserManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LibraryViewModel(browserRepository, downloadRepository, browserManager) as T
        }
    }
}
