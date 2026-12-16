package com.onecast.app.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface AudioItemDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: AudioItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<AudioItemEntity>)

    @Query("SELECT * FROM audio_items WHERE id = :id")
    suspend fun getById(id: String): AudioItemEntity?

    @Query("SELECT * FROM audio_items WHERE isLiked = 1 ORDER BY updatedAtMs DESC")
    fun observeLiked(): Flow<List<AudioItemEntity>>

    @Query("SELECT * FROM audio_items WHERE isPinned = 1 ORDER BY updatedAtMs DESC")
    fun observePinned(): Flow<List<AudioItemEntity>>

    @Query("SELECT * FROM audio_items WHERE mediaType = :mediaType ORDER BY updatedAtMs DESC")
    fun observeByType(mediaType: String): Flow<List<AudioItemEntity>>

    @Query("SELECT * FROM audio_items WHERE mediaType = 'RADIO' AND isLiked = 1 ORDER BY updatedAtMs DESC")
    fun observeSavedStations(): Flow<List<AudioItemEntity>>

    @Query("SELECT * FROM audio_items WHERE isLive = 0 AND isDownloaded = 0")
    suspend fun getNotDownloadedNonLive(): List<AudioItemEntity>

    @Query("UPDATE audio_items SET isDownloaded = 0, localFilePath = NULL, updatedAtMs = :now WHERE localFilePath LIKE 'cache://%'")
    suspend fun clearStreamCachedDownloads(now: Long = System.currentTimeMillis())

    @Query("SELECT * FROM audio_items WHERE LOWER(artistOrAuthor) = LOWER(:artistName) ORDER BY updatedAtMs DESC LIMIT 40")
    suspend fun getByArtistName(artistName: String): List<AudioItemEntity>

    @Query("SELECT * FROM audio_items WHERE collectionId = :collectionId ORDER BY chapterIndex ASC, publishedAtMs DESC, title ASC")
    fun observeByCollection(collectionId: String): Flow<List<AudioItemEntity>>

    @Query("SELECT * FROM audio_items WHERE collectionId = :collectionId ORDER BY chapterIndex ASC, publishedAtMs DESC, title ASC")
    suspend fun getByCollection(collectionId: String): List<AudioItemEntity>

    @Query("SELECT * FROM audio_items WHERE isDownloaded = 1 ORDER BY updatedAtMs DESC")
    fun observeDownloaded(): Flow<List<AudioItemEntity>>

    @Query("SELECT * FROM audio_items WHERE (mediaType = 'PODCAST' OR mediaType = 'AUDIOBOOK') AND positionMs > 1000 AND isPlayed = 0 ORDER BY updatedAtMs DESC LIMIT 20")
    fun observeInProgress(): Flow<List<AudioItemEntity>>

    @Query("SELECT * FROM audio_items WHERE mediaType = 'LOCAL' ORDER BY title ASC")
    fun observeLocalAudio(): Flow<List<AudioItemEntity>>

    @Query("SELECT * FROM audio_items WHERE mediaType = 'LOCAL' AND (title LIKE '%' || :query || '%' OR artistOrAuthor LIKE '%' || :query || '%' OR collectionTitle LIKE '%' || :query || '%') LIMIT 40")
    suspend fun searchLocal(query: String): List<AudioItemEntity>

    @Query("UPDATE audio_items SET isLiked = :liked, updatedAtMs = :now WHERE id = :id")
    suspend fun setLiked(id: String, liked: Boolean, now: Long = System.currentTimeMillis())

    @Query("UPDATE audio_items SET isPinned = :pinned, updatedAtMs = :now WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean, now: Long = System.currentTimeMillis())

    @Query("UPDATE audio_items SET positionMs = :positionMs, durationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE durationMs END, updatedAtMs = :now WHERE id = :id")
    suspend fun updatePosition(id: String, positionMs: Long, durationMs: Long = 0L, now: Long = System.currentTimeMillis())

    @Query("UPDATE audio_items SET isPlayed = :played, updatedAtMs = :now WHERE id = :id")
    suspend fun setPlayed(id: String, played: Boolean, now: Long = System.currentTimeMillis())

    @Query("UPDATE audio_items SET isDownloaded = :downloaded, localFilePath = :localPath, updatedAtMs = :now WHERE id = :id")
    suspend fun setDownloaded(id: String, downloaded: Boolean, localPath: String?, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM audio_items WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM audio_items WHERE mediaType = 'LOCAL'")
    suspend fun clearLocal()
}

@Dao
interface CollectionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(collection: CollectionEntity)

    @Query("SELECT * FROM collections WHERE id = :id")
    suspend fun getById(id: String): CollectionEntity?

    @Query("SELECT * FROM collections WHERE id = :id")
    fun observeById(id: String): Flow<CollectionEntity?>

    @Query("SELECT * FROM collections WHERE isSubscribed = 1 ORDER BY isPinned DESC, updatedAtMs DESC")
    fun observeSubscribed(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections WHERE isSubscribed = 1 AND mediaType = 'PODCAST'")
    suspend fun getSubscribedPodcasts(): List<CollectionEntity>

    @Query("UPDATE collections SET isSubscribed = :subscribed, updatedAtMs = :now WHERE id = :id")
    suspend fun setSubscribed(id: String, subscribed: Boolean, now: Long = System.currentTimeMillis())

    @Query("UPDATE collections SET tags = :tags, updatedAtMs = :now WHERE id = :id")
    suspend fun setTags(id: String, tags: String, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface PlaylistDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addItem(entry: PlaylistItemEntity)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId AND itemId = :itemId")
    suspend fun removeItem(playlistId: String, itemId: String)

    @Query("SELECT a.* FROM audio_items a INNER JOIN playlist_items p ON a.id = p.itemId WHERE p.playlistId = :playlistId ORDER BY p.sortOrder ASC, p.addedAtMs ASC")
    fun observePlaylistItems(playlistId: String): Flow<List<AudioItemEntity>>

    @Query("SELECT a.* FROM audio_items a INNER JOIN playlist_items p ON a.id = p.itemId WHERE p.playlistId = :playlistId ORDER BY p.sortOrder ASC, p.addedAtMs ASC")
    suspend fun getPlaylistItems(playlistId: String): List<AudioItemEntity>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM playlist_items WHERE playlistId = :playlistId")
    suspend fun nextOrder(playlistId: String): Int
}

@Dao
interface QueueDao {
    @Query("SELECT a.* FROM audio_items a INNER JOIN queue_items q ON a.id = q.itemId ORDER BY q.sortOrder ASC")
    fun observeQueue(): Flow<List<AudioItemEntity>>

    @Query("SELECT a.* FROM audio_items a INNER JOIN queue_items q ON a.id = q.itemId ORDER BY q.sortOrder ASC")
    suspend fun getQueueOnce(): List<AudioItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<QueueItemEntity>)

    @Query("DELETE FROM queue_items")
    suspend fun clear()

    @Transaction
    suspend fun replaceQueue(entries: List<QueueItemEntity>) {
        clear()
        insertAll(entries)
    }
}

@Dao
interface HistoryDao {
    @Insert
    suspend fun insert(entry: HistoryEntity)

    @Query("SELECT * FROM listening_history ORDER BY playedAtMs DESC LIMIT 200")
    fun observeRecent(): Flow<List<HistoryEntity>>

    @Query("SELECT a.* FROM audio_items a INNER JOIN (SELECT itemId, MAX(playedAtMs) as maxT FROM listening_history GROUP BY itemId) h ON a.id = h.itemId ORDER BY h.maxT DESC LIMIT 24")
    fun observeRecentDistinctItems(): Flow<List<AudioItemEntity>>

    @Query("SELECT a.* FROM audio_items a INNER JOIN (SELECT itemId, COUNT(*) as cnt FROM listening_history GROUP BY itemId HAVING cnt >= 3) h ON a.id = h.itemId WHERE a.isLive = 0 ORDER BY h.cnt DESC LIMIT :limit")
    suspend fun getFrequentlyPlayed(limit: Int): List<AudioItemEntity>

    @Query("DELETE FROM listening_history")
    suspend fun clear()
}

@Dao
interface BookmarkDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(bookmark: BookmarkEntity)

    @Query("SELECT * FROM bookmarks WHERE itemId = :itemId ORDER BY positionMs ASC")
    fun observeForItem(itemId: String): Flow<List<BookmarkEntity>>

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface DownloadDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(download: DownloadEntity)

    @Query("SELECT * FROM downloads ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE itemId = :itemId")
    suspend fun getById(itemId: String): DownloadEntity?

    @Query("DELETE FROM downloads WHERE itemId = :itemId")
    suspend fun deleteById(itemId: String)
}

@Dao
interface CacheDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putApiCache(entry: CacheEntryEntity)

    @Query("SELECT * FROM api_cache WHERE cacheKey = :key")
    suspend fun getApiCache(key: String): CacheEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putLyrics(entry: LyricsCacheEntity)

    @Query("SELECT * FROM lyrics_cache WHERE itemId = :itemId")
    suspend fun getLyrics(itemId: String): LyricsCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putChapters(entry: ChapterCacheEntity)

    @Query("SELECT * FROM chapter_cache WHERE itemId = :itemId")
    suspend fun getChapters(itemId: String): ChapterCacheEntity?
}
