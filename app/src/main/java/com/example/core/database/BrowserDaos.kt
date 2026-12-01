package com.example.core.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.models.AllowlistSiteEntity
import com.example.data.models.BookmarkEntity
import com.example.data.models.DownloadEntity
import com.example.data.models.HistoryEntity
import com.example.data.models.SavedSessionEntity
import com.example.data.models.UserAgentProfileEntity
import com.example.data.models.WebsitePermissionEntity
import com.example.data.models.WorkspaceTabEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE isPinnedOnHome = 1 ORDER BY createdAt DESC LIMIT 12")
    fun observePinned(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE url = :url LIMIT 1")
    suspend fun findByUrl(url: String): BookmarkEntity?

    @Query("SELECT * FROM bookmarks WHERE title LIKE '%' || :query || '%' OR url LIKE '%' || :query || '%' LIMIT 6")
    suspend fun searchSuggestions(query: String): List<BookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: BookmarkEntity): Long

    @Update
    suspend fun update(bookmark: BookmarkEntity)

    @Delete
    suspend fun delete(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM bookmarks")
    suspend fun count(): Int
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY visitedAt DESC LIMIT 500")
    fun observeAll(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history ORDER BY visitedAt DESC LIMIT 12")
    fun observeRecent(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history WHERE title LIKE '%' || :query || '%' OR url LIKE '%' || :query || '%' ORDER BY visitedAt DESC LIMIT 8")
    suspend fun searchSuggestions(query: String): List<HistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: HistoryEntity): Long

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM history")
    suspend fun clearAll()
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE systemDownloadId = :systemId LIMIT 1")
    suspend fun findBySystemId(systemId: Long): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE status IN ('PENDING', 'RUNNING', 'PAUSED')")
    suspend fun getActiveDownloads(): List<DownloadEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(download: DownloadEntity): Long

    @Update
    suspend fun update(download: DownloadEntity)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface SavedSessionDao {
    @Query("SELECT * FROM saved_sessions ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<SavedSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: SavedSessionEntity): Long

    @Update
    suspend fun update(session: SavedSessionEntity)

    @Query("DELETE FROM saved_sessions WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface UserAgentProfileDao {
    @Query("SELECT * FROM user_agent_profiles ORDER BY isBuiltIn DESC, createdAt DESC")
    fun observeAll(): Flow<List<UserAgentProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(profile: UserAgentProfileEntity): Long

    @Query("DELETE FROM user_agent_profiles WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomById(id: Long)

    @Query("SELECT COUNT(*) FROM user_agent_profiles")
    suspend fun count(): Int
}

@Dao
interface AllowlistDao {
    @Query("SELECT * FROM adblock_allowlist ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<AllowlistSiteEntity>>

    @Query("SELECT domain FROM adblock_allowlist")
    suspend fun getAllDomains(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(site: AllowlistSiteEntity)

    @Query("DELETE FROM adblock_allowlist WHERE domain = :domain")
    suspend fun deleteByDomain(domain: String)
}

@Dao
interface WebsitePermissionDao {
    @Query("SELECT * FROM website_permissions ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<WebsitePermissionEntity>>

    @Query("SELECT * FROM website_permissions WHERE origin = :origin LIMIT 1")
    suspend fun findByOrigin(origin: String): WebsitePermissionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(permission: WebsitePermissionEntity)

    @Query("DELETE FROM website_permissions WHERE origin = :origin")
    suspend fun deleteByOrigin(origin: String)

    @Query("DELETE FROM website_permissions")
    suspend fun clearAll()
}

@Dao
interface WorkspaceTabDao {
    @Query("SELECT * FROM workspace_tabs ORDER BY position ASC")
    suspend fun getAll(): List<WorkspaceTabEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tabs: List<WorkspaceTabEntity>)

    @Query("DELETE FROM workspace_tabs")
    suspend fun clearAll()
}
