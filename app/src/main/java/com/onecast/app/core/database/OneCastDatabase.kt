package com.onecast.app.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        AudioItemEntity::class,
        CollectionEntity::class,
        PlaylistItemEntity::class,
        QueueItemEntity::class,
        HistoryEntity::class,
        BookmarkEntity::class,
        DownloadEntity::class,
        CacheEntryEntity::class,
        LyricsCacheEntity::class,
        ChapterCacheEntity::class,
    ],
    version = 2,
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
        fun create(context: Context): OneCastDatabase = Room.databaseBuilder(
            context.applicationContext,
            OneCastDatabase::class.java,
            "onecast.db",
        ).fallbackToDestructiveMigration().build()
    }
}
