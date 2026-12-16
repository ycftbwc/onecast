package com.onecast.app.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.Bookmark
import com.onecast.app.core.model.CollectionItem
import com.onecast.app.core.model.DownloadRecord
import com.onecast.app.core.model.DownloadState
import com.onecast.app.core.model.HistoryEntry
import com.onecast.app.core.model.MediaType

@Entity(
    tableName = "audio_items",
    indices = [
        Index("mediaType"),
        Index("collectionId"),
        Index("isLiked"),
        Index("isPinned"),
        Index("isDownloaded"),
        Index("updatedAtMs"),
    ],
)
data class AudioItemEntity(
    @PrimaryKey val id: String,
    val mediaType: String,
    val title: String,
    val subtitle: String,
    val artistOrAuthor: String,
    val artistId: String = "",
    val collectionId: String,
    val collectionTitle: String,
    val artworkUrl: String,
    val streamUrl: String,
    val durationMs: Long,
    val positionMs: Long,
    val bitrateKbps: Int,
    val codec: String,
    val isLive: Boolean,
    val isLiked: Boolean,
    val isPinned: Boolean,
    val isDownloaded: Boolean,
    val isPlayed: Boolean,
    val localFilePath: String?,
    val description: String,
    val publishedAtMs: Long,
    val chapterIndex: Int,
    val chapterCount: Int,
    val chaptersUrl: String?,
    val transcriptUrl: String?,
    val extraJson: String,
    val updatedAtMs: Long,
)

fun AudioItemEntity.toModel(): AudioItem = AudioItem(
    id = id,
    mediaType = runCatching { MediaType.valueOf(mediaType) }.getOrDefault(MediaType.MUSIC),
    title = title,
    subtitle = subtitle,
    artistOrAuthor = artistOrAuthor,
    artistId = artistId,
    collectionId = collectionId,
    collectionTitle = collectionTitle,
    artworkUrl = artworkUrl,
    streamUrl = streamUrl,
    durationMs = durationMs,
    positionMs = positionMs,
    bitrateKbps = bitrateKbps,
    codec = codec,
    isLive = isLive,
    isLiked = isLiked,
    isPinned = isPinned,
    isDownloaded = isDownloaded,
    isPlayed = isPlayed,
    localFilePath = localFilePath,
    description = description,
    publishedAtMs = publishedAtMs,
    chapterIndex = chapterIndex,
    chapterCount = chapterCount,
    chaptersUrl = chaptersUrl,
    transcriptUrl = transcriptUrl,
    extraJson = extraJson,
)

fun AudioItem.toEntity(updatedAtMs: Long = System.currentTimeMillis()): AudioItemEntity = AudioItemEntity(
    id = id,
    mediaType = mediaType.name,
    title = title,
    subtitle = subtitle,
    artistOrAuthor = artistOrAuthor,
    artistId = artistId,
    collectionId = collectionId,
    collectionTitle = collectionTitle,
    artworkUrl = artworkUrl,
    streamUrl = streamUrl,
    durationMs = durationMs,
    positionMs = positionMs,
    bitrateKbps = bitrateKbps,
    codec = codec,
    isLive = isLive,
    isLiked = isLiked,
    isPinned = isPinned,
    isDownloaded = isDownloaded,
    isPlayed = isPlayed,
    localFilePath = localFilePath,
    description = description,
    publishedAtMs = publishedAtMs,
    chapterIndex = chapterIndex,
    chapterCount = chapterCount,
    chaptersUrl = chaptersUrl,
    transcriptUrl = transcriptUrl,
    extraJson = extraJson,
    updatedAtMs = updatedAtMs,
)

@Entity(
    tableName = "collections",
    indices = [Index("mediaType"), Index("isSubscribed"), Index("updatedAtMs")],
)
data class CollectionEntity(
    @PrimaryKey val id: String,
    val mediaType: String,
    val title: String,
    val subtitle: String,
    val author: String,
    val artworkUrl: String,
    val sourceUrl: String,
    val itemCount: Int,
    val year: String,
    val description: String,
    val isSubscribed: Boolean,
    val isPinned: Boolean,
    val totalDurationMs: Long,
    val tags: String,
    val etag: String?,
    val lastModified: String?,
    val updatedAtMs: Long,
)

fun CollectionEntity.toModel(): CollectionItem = CollectionItem(
    id = id,
    mediaType = runCatching { MediaType.valueOf(mediaType) }.getOrDefault(MediaType.MUSIC),
    title = title,
    subtitle = subtitle,
    author = author,
    artworkUrl = artworkUrl,
    sourceUrl = sourceUrl,
    itemCount = itemCount,
    year = year,
    description = description,
    isSubscribed = isSubscribed,
    isPinned = isPinned,
    totalDurationMs = totalDurationMs,
    tags = tags,
)

fun CollectionItem.toEntity(
    etag: String? = null,
    lastModified: String? = null,
    updatedAtMs: Long = System.currentTimeMillis(),
): CollectionEntity = CollectionEntity(
    id = id,
    mediaType = mediaType.name,
    title = title,
    subtitle = subtitle,
    author = author,
    artworkUrl = artworkUrl,
    sourceUrl = sourceUrl,
    itemCount = itemCount,
    year = year,
    description = description,
    isSubscribed = isSubscribed,
    isPinned = isPinned,
    totalDurationMs = totalDurationMs,
    tags = tags,
    etag = etag,
    lastModified = lastModified,
    updatedAtMs = updatedAtMs,
)

@Entity(
    tableName = "playlist_items",
    primaryKeys = ["playlistId", "itemId"],
    indices = [Index("playlistId"), Index("sortOrder")],
)
data class PlaylistItemEntity(
    val playlistId: String,
    val itemId: String,
    val sortOrder: Int,
    val addedAtMs: Long,
)

@Entity(
    tableName = "queue_items",
    indices = [Index("sortOrder")],
)
data class QueueItemEntity(
    @PrimaryKey val itemId: String,
    val sortOrder: Int,
    val isCurrent: Boolean,
)

@Entity(
    tableName = "listening_history",
    indices = [Index("playedAtMs"), Index("itemId"), Index("mediaType")],
)
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val itemId: String,
    val title: String,
    val subtitle: String,
    val mediaType: String,
    val artworkUrl: String,
    val playedAtMs: Long,
    val durationListenedMs: Long,
)

fun HistoryEntity.toModel(): HistoryEntry = HistoryEntry(
    id = id,
    itemId = itemId,
    title = title,
    subtitle = subtitle,
    mediaType = runCatching { MediaType.valueOf(mediaType) }.getOrDefault(MediaType.MUSIC),
    artworkUrl = artworkUrl,
    playedAtMs = playedAtMs,
    durationListenedMs = durationListenedMs,
)

@Entity(
    tableName = "bookmarks",
    indices = [Index("itemId"), Index("createdAtMs")],
)
data class BookmarkEntity(
    @PrimaryKey val id: String,
    val itemId: String,
    val itemTitle: String,
    val mediaType: String,
    val positionMs: Long,
    val note: String,
    val createdAtMs: Long,
)

fun BookmarkEntity.toModel(): Bookmark = Bookmark(
    id = id,
    itemId = itemId,
    itemTitle = itemTitle,
    mediaType = runCatching { MediaType.valueOf(mediaType) }.getOrDefault(MediaType.AUDIOBOOK),
    positionMs = positionMs,
    note = note,
    createdAtMs = createdAtMs,
)

@Entity(
    tableName = "downloads",
    indices = [Index("state"), Index("updatedAtMs")],
)
data class DownloadEntity(
    @PrimaryKey val itemId: String,
    val title: String,
    val subtitle: String,
    val mediaType: String,
    val artworkUrl: String,
    val streamUrl: String,
    val state: String,
    val progressPercent: Float,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val localPath: String?,
    val updatedAtMs: Long,
)

fun DownloadEntity.toModel(): DownloadRecord = DownloadRecord(
    itemId = itemId,
    title = title,
    subtitle = subtitle,
    mediaType = runCatching { MediaType.valueOf(mediaType) }.getOrDefault(MediaType.MUSIC),
    artworkUrl = artworkUrl,
    streamUrl = streamUrl,
    state = runCatching { DownloadState.valueOf(state) }.getOrDefault(DownloadState.QUEUED),
    progressPercent = progressPercent,
    bytesDownloaded = bytesDownloaded,
    totalBytes = totalBytes,
    localPath = localPath,
    updatedAtMs = updatedAtMs,
)

@Entity(tableName = "api_cache")
data class CacheEntryEntity(
    @PrimaryKey val cacheKey: String,
    val payload: String,
    val fetchedAtMs: Long,
    val ttlMs: Long,
)

@Entity(tableName = "lyrics_cache")
data class LyricsCacheEntity(
    @PrimaryKey val itemId: String,
    val syncedLrc: String,
    val plainLyrics: String,
    val source: String,
    val isInstrumental: Boolean,
    val fetchedAtMs: Long,
)

@Entity(tableName = "chapter_cache")
data class ChapterCacheEntity(
    @PrimaryKey val itemId: String,
    val chaptersJson: String,
    val fetchedAtMs: Long,
)
