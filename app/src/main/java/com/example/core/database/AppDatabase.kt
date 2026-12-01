package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.models.AllowlistSiteEntity
import com.example.data.models.BookmarkEntity
import com.example.data.models.DownloadEntity
import com.example.data.models.HistoryEntity
import com.example.data.models.SavedSessionEntity
import com.example.data.models.UserAgentProfileEntity
import com.example.data.models.WebsitePermissionEntity
import com.example.data.models.WorkspaceTabEntity

@Database(
    entities = [
        BookmarkEntity::class,
        HistoryEntity::class,
        DownloadEntity::class,
        SavedSessionEntity::class,
        UserAgentProfileEntity::class,
        AllowlistSiteEntity::class,
        WebsitePermissionEntity::class,
        WorkspaceTabEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun historyDao(): HistoryDao
    abstract fun downloadDao(): DownloadDao
    abstract fun savedSessionDao(): SavedSessionDao
    abstract fun userAgentProfileDao(): UserAgentProfileDao
    abstract fun allowlistDao(): AllowlistDao
    abstract fun websitePermissionDao(): WebsitePermissionDao
    abstract fun workspaceTabDao(): WorkspaceTabDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "ba_float_browser.db"
            ).fallbackToDestructiveMigration(dropAllTables = false)
                .build()
    }
}
