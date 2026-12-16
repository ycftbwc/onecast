package com.onecast.app.core.cache

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.DatabaseProvider
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.onecast.app.core.model.AudioSettings
import java.io.File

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

    fun clearStreamingCache() {
        runCatching {
            streamingCache.keys.toList().forEach { key ->
                streamingCache.removeResource(key)
            }
        }
    }
}
