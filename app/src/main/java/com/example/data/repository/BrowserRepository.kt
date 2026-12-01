package com.example.data.repository

import android.content.Context
import com.example.browser.AdBlockerEngine
import com.example.browser.UserAgentManager
import com.example.core.database.AppDatabase
import com.example.data.models.AllowlistSiteEntity
import com.example.data.models.BookmarkEntity
import com.example.data.models.HistoryEntity
import com.example.data.models.SavedSessionEntity
import com.example.data.models.UserAgentProfileEntity
import com.example.data.models.WebsitePermissionEntity
import com.example.data.models.WorkspaceTabEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class BrowserRepository(
    private val context: Context,
    private val database: AppDatabase,
    private val adBlockerEngine: AdBlockerEngine
) {
    private val bookmarkDao = database.bookmarkDao()
    private val historyDao = database.historyDao()
    private val savedSessionDao = database.savedSessionDao()
    private val userAgentProfileDao = database.userAgentProfileDao()
    private val allowlistDao = database.allowlistDao()
    private val websitePermissionDao = database.websitePermissionDao()
    private val workspaceTabDao = database.workspaceTabDao()

    val allBookmarks: Flow<List<BookmarkEntity>> = bookmarkDao.observeAll()
    val pinnedBookmarks: Flow<List<BookmarkEntity>> = bookmarkDao.observePinned()
    val allHistory: Flow<List<HistoryEntity>> = historyDao.observeAll()
    val recentHistory: Flow<List<HistoryEntity>> = historyDao.observeRecent()
    val allSavedSessions: Flow<List<SavedSessionEntity>> = savedSessionDao.observeAll()
    val allUserAgentProfiles: Flow<List<UserAgentProfileEntity>> = userAgentProfileDao.observeAll()
    val allowlistedSites: Flow<List<AllowlistSiteEntity>> = allowlistDao.observeAll()
    val websitePermissions: Flow<List<WebsitePermissionEntity>> = websitePermissionDao.observeAll()

    suspend fun seedDefaultsIfNeeded() {
        if (bookmarkDao.count() == 0) {
            val defaults = listOf(
                BookmarkEntity(title = "Google", url = "https://www.google.com", folder = "Quick Access", isPinnedOnHome = true),
                BookmarkEntity(title = "Wikipedia", url = "https://en.wikipedia.org", folder = "Reference", isPinnedOnHome = true),
                BookmarkEntity(title = "GitHub", url = "https://github.com", folder = "Developer", isPinnedOnHome = true),
                BookmarkEntity(title = "MDN Web Docs", url = "https://developer.mozilla.org", folder = "Developer", isPinnedOnHome = true),
                BookmarkEntity(title = "DuckDuckGo", url = "https://duckduckgo.com", folder = "Privacy", isPinnedOnHome = true),
                BookmarkEntity(title = "BBC News", url = "https://www.bbc.com", folder = "News", isPinnedOnHome = true)
            )
            defaults.forEach { bookmarkDao.insert(it) }
        }
        if (userAgentProfileDao.count() == 0) {
            UserAgentManager.builtInProfiles(context).forEach { userAgentProfileDao.insert(it) }
        }
        syncAllowlistToEngine()
    }

    suspend fun syncAllowlistToEngine() {
        val domains = allowlistDao.getAllDomains()
        adBlockerEngine.updateAllowlist(domains)
    }

    suspend fun toggleBookmark(title: String, url: String, folder: String = "General"): Boolean {
        val existing = bookmarkDao.findByUrl(url)
        return if (existing != null) {
            bookmarkDao.delete(existing)
            false
        } else {
            bookmarkDao.insert(
                BookmarkEntity(
                    title = title.ifBlank { url },
                    url = url,
                    folder = folder,
                    isPinnedOnHome = true
                )
            )
            true
        }
    }

    suspend fun isBookmarked(url: String): Boolean = bookmarkDao.findByUrl(url) != null

    suspend fun saveBookmark(bookmark: BookmarkEntity) {
        if (bookmark.id == 0L) bookmarkDao.insert(bookmark) else bookmarkDao.update(bookmark)
    }

    suspend fun deleteBookmark(id: Long) = bookmarkDao.deleteById(id)

    suspend fun recordHistory(title: String, url: String) {
        if (url.isBlank() || url == "about:blank") return
        historyDao.insert(
            HistoryEntity(
                title = title.ifBlank { url },
                url = url,
                visitedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteHistoryItem(id: Long) = historyDao.deleteById(id)
    suspend fun clearAllHistory() = historyDao.clearAll()

    suspend fun searchSuggestions(query: String): List<Pair<String, String>> {
        if (query.isBlank()) return emptyList()
        val bookmarks = bookmarkDao.searchSuggestions(query).map { it.title to it.url }
        val history = historyDao.searchSuggestions(query).map { it.title to it.url }
        return (bookmarks + history).distinctBy { it.second }.take(6)
    }

    suspend fun saveSession(name: String, urls: List<String>) {
        val cleanUrls = urls.filter { it.isNotBlank() && it != "about:blank" }
        if (cleanUrls.isEmpty()) return
        savedSessionDao.insert(
            SavedSessionEntity(
                name = name.ifBlank { "Session ${System.currentTimeMillis() % 1000}" },
                urlsJson = Json.encodeToString(cleanUrls),
                tabCount = cleanUrls.size
            )
        )
    }

    suspend fun renameSession(session: SavedSessionEntity, newName: String) {
        savedSessionDao.update(
            session.copy(name = newName.trim().ifBlank { session.name }, updatedAt = System.currentTimeMillis())
        )
    }

    suspend fun deleteSession(id: Long) = savedSessionDao.deleteById(id)

    fun parseSessionUrls(session: SavedSessionEntity): List<String> {
        return runCatching { Json.decodeFromString<List<String>>(session.urlsJson) }.getOrDefault(emptyList())
    }

    suspend fun saveCustomUserAgent(name: String, userAgent: String, isDesktop: Boolean) {
        if (userAgent.isBlank()) return
        userAgentProfileDao.insert(
            UserAgentProfileEntity(
                name = name.ifBlank { "Custom Profile" },
                userAgent = userAgent.trim(),
                isDesktop = isDesktop,
                isBuiltIn = false
            )
        )
    }

    suspend fun deleteCustomUserAgent(id: Long) = userAgentProfileDao.deleteCustomById(id)

    suspend fun toggleSiteAllowlist(domain: String): Boolean {
        val normalized = domain.trim().lowercase()
        if (normalized.isEmpty()) return false
        val current = allowlistDao.getAllDomains()
        val added = if (normalized in current) {
            allowlistDao.deleteByDomain(normalized)
            false
        } else {
            allowlistDao.insert(AllowlistSiteEntity(domain = normalized))
            true
        }
        syncAllowlistToEngine()
        return added
    }

    suspend fun removeAllowlistDomain(domain: String) {
        allowlistDao.deleteByDomain(domain)
        syncAllowlistToEngine()
    }

    suspend fun getWebsitePermission(origin: String): WebsitePermissionEntity? =
        websitePermissionDao.findByOrigin(origin)

    suspend fun saveWebsitePermission(permission: WebsitePermissionEntity) =
        websitePermissionDao.insert(permission)

    suspend fun deleteWebsitePermission(origin: String) =
        websitePermissionDao.deleteByOrigin(origin)

    suspend fun clearAllWebsitePermissions() =
        websitePermissionDao.clearAll()

    suspend fun saveWorkspaceTabs(tabs: List<WorkspaceTabEntity>) {
        workspaceTabDao.clearAll()
        if (tabs.isNotEmpty()) {
            workspaceTabDao.insertAll(tabs)
        }
    }

    suspend fun loadWorkspaceTabs(): List<WorkspaceTabEntity> = workspaceTabDao.getAll()
}
