package com.example.features.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.browser.BrowserManager
import com.example.core.datastore.BrowserPreferencesDataStore
import com.example.data.models.BookmarkEntity
import com.example.data.models.BrowserPreferences
import com.example.data.models.BrowserTabState
import com.example.data.models.FloatingWindowState
import com.example.data.models.HistoryEntity
import com.example.data.models.SavedSessionEntity
import com.example.data.models.SearchEngine
import com.example.data.repository.BrowserRepository
import com.example.floating.FloatingWindowManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val preferences: BrowserPreferences = BrowserPreferences(),
    val pinnedBookmarks: List<BookmarkEntity> = emptyList(),
    val recentHistory: List<HistoryEntity> = emptyList(),
    val savedSessions: List<SavedSessionEntity> = emptyList(),
    val openTabs: List<BrowserTabState> = emptyList(),
    val activeFloatingWindows: List<FloatingWindowState> = emptyList(),
    val searchQuery: String = "",
    val suggestions: List<Pair<String, String>> = emptyList()
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val preferencesDataStore: BrowserPreferencesDataStore,
    private val browserRepository: BrowserRepository,
    private val browserManager: BrowserManager,
    private val floatingWindowManager: FloatingWindowManager
) : ViewModel() {

    private val searchQueryFlow = MutableStateFlow("")

    private val suggestionsFlow = searchQueryFlow
        .debounce(150)
        .flatMapLatest { query ->
            flow {
                emit(browserRepository.searchSuggestions(query))
            }
        }

    val uiState: StateFlow<HomeUiState> = combine(
        preferencesDataStore.preferencesFlow,
        browserRepository.pinnedBookmarks,
        browserRepository.recentHistory,
        browserRepository.allSavedSessions,
        browserManager.tabs,
        floatingWindowManager.windows,
        searchQueryFlow,
        suggestionsFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        HomeUiState(
            preferences = values[0] as BrowserPreferences,
            pinnedBookmarks = values[1] as List<BookmarkEntity>,
            recentHistory = values[2] as List<HistoryEntity>,
            savedSessions = values[3] as List<SavedSessionEntity>,
            openTabs = values[4] as List<BrowserTabState>,
            activeFloatingWindows = values[5] as List<FloatingWindowState>,
            searchQuery = values[6] as String,
            suggestions = values[7] as List<Pair<String, String>>
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState()
    )

    fun onSearchQueryChanged(query: String) {
        searchQueryFlow.value = query
    }

    fun selectSearchEngine(engine: SearchEngine) {
        viewModelScope.launch {
            preferencesDataStore.setSearchEngine(engine)
        }
    }

    fun openUrlInNewTab(url: String, incognito: Boolean = false): String {
        return browserManager.createTab(url = url, incognito = incognito, makeActive = true)
    }

    fun selectTab(tabId: String) {
        browserManager.selectTab(tabId)
    }

    fun restoreSession(session: SavedSessionEntity) {
        val urls = browserRepository.parseSessionUrls(session)
        browserManager.restoreSession(urls)
    }

    fun launchFloatingWindow(url: String): Boolean {
        return floatingWindowManager.launchFloatingWindow(url)
    }

    class Factory(
        private val preferencesDataStore: BrowserPreferencesDataStore,
        private val browserRepository: BrowserRepository,
        private val browserManager: BrowserManager,
        private val floatingWindowManager: FloatingWindowManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(
                preferencesDataStore,
                browserRepository,
                browserManager,
                floatingWindowManager
            ) as T
        }
    }
}
