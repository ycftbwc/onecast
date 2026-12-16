package com.onecast.app.core.cache

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.DatabaseProvider
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.AudioSettings
import java.io.File

object CacheCompleteness {
    fun isComplete(cachedBytes: Long, contentLength: Long): Boolean =
        contentLength > 0L && cachedBytes >= contentLength
}

@OptIn(UnstableApi::class)
class MediaCacheManager(
    context: Context,
    initialStreamLimitBytes: Long = AudioSettings.CACHE_UNLIMITED,
) {
    private val appContext = context.applicationContext
    val databaseProvider: DatabaseProvider = StandaloneDatabaseProvider(appContext)

    private val streamDir = File(appContext.cacheDir, "media_stream_cache").apply { mkdirs() }
    private val downloadDir = File(appContext.filesDir, "media_downloads").apply { mkdirs() }

    val streamingCache: SimpleCache by lazy {
        val evictor = if (initialStreamLimitBytes <= 0L) {
            NoOpCacheEvictor()
        } else {
            LeastRecentlyUsedCacheEvictor(initialStreamLimitBytes.coerceAtLeast(256L * 1024L * 1024L))
        }
        SimpleCache(streamDir, evictor, databaseProvider)
    }

    val downloadCache: SimpleCache by lazy {
        SimpleCache(downloadDir, NoOpCacheEvictor(), databaseProvider)
    }

    fun getStreamingCacheUsedBytes(): Long = runCatching { streamingCache.cacheSpace }.getOrDefault(0L)
    fun getDownloadCacheUsedBytes(): Long = runCatching { downloadCache.cacheSpace }.getOrDefault(0L)

    fun isFullyCached(cacheKey: String): Boolean {
        if (cacheKey.isBlank()) return false
        return isCompleteInCache(downloadCache, cacheKey) || isCompleteInCache(streamingCache, cacheKey)
    }

    private fun isCompleteInCache(cache: SimpleCache, cacheKey: String): Boolean = runCatching {
        val len = ContentMetadata.getContentLength(cache.getContentMetadata(cacheKey))
        if (len <= 0L) return@runCatching false
        val cached = cache.getCachedBytes(cacheKey, 0L, len)
        CacheCompleteness.isComplete(cached, len)
    }.getOrDefault(false)

    fun clearStreamingCache() {
        runCatching {
            streamingCache.keys.toList().forEach { key ->
                streamingCache.removeResource(key)
            }
        }
    }

    fun removeFromStreamingCache(cacheKey: String) {
        if (cacheKey.isBlank()) return
        runCatching { streamingCache.removeResource(cacheKey) }
    }

    companion object {
        fun cacheKeyFor(item: AudioItem): String {
            return if (item.streamUrl.startsWith("onecast://yt/")) {
                "yt_${item.streamUrl.removePrefix("onecast://yt/").substringBefore("?")}"
            } else {
                item.streamUrl
            }
        }
    }
}
