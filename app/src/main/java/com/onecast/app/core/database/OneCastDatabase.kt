package com.onecast.app.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AudioItemEntity::class,
        CollectionEntity::class,
        PlaylistItemEntity::class,
        QueueItemEntity::class,
        HistoryEntity::class,
        BookmarkEntity::class,
        DownloadEntity::class,
        LyricsCacheEntity::class,
        ChapterCacheEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class OneCastDatabase : RoomDatabase() {
    abstract fun audioItemDao(): AudioItemDao
    abstract fun collectionDao(): CollectionDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun queueDao(): QueueDao
    abstract fun historyDao(): HistoryDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun downloadDao(): DownloadDao
    abstract fun cacheDao(): CacheDao

    companion object {
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS api_cache")
            }
        }

        fun create(context: Context): OneCastDatabase = Room.databaseBuilder(
            context.applicationContext,
            OneCastDatabase::class.java,
            "onecast.db",
        ).addMigrations(MIGRATION_3_4)
            .fallbackToDestructiveMigration()
            .build()
    }
}
