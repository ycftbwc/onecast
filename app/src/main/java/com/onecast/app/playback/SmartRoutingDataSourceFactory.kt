package com.onecast.app.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.onecast.app.core.cache.MediaCacheManager
import com.onecast.app.core.datastore.SettingsRepository
import com.onecast.app.core.model.AudioQuality
import com.onecast.app.core.network.NetworkModule
import com.onecast.app.data.source.music.InnerTubeClient
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import java.io.IOException

@OptIn(UnstableApi::class)
class SmartRoutingDataSourceFactory(
    private val context: Context,
    httpClient: OkHttpClient,
    private val cacheManager: MediaCacheManager,
    private val innerTubeClient: InnerTubeClient,
    private val settingsRepository: SettingsRepository,
) : DataSource.Factory {

    private val okHttpFactory = OkHttpDataSource.Factory(httpClient)
        .setUserAgent(NetworkModule.USER_AGENT)

    // Tier 2: Read/Write streaming LRU cache
    private val streamingCacheFactory: CacheDataSource.Factory = CacheDataSource.Factory()
        .setCache(cacheManager.streamingCache)
        .setUpstreamDataSourceFactory(okHttpFactory)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    // Tier 1: Read-only permanent download cache falling back to streaming LRU cache
    private val tieredCacheFactory: CacheDataSource.Factory = CacheDataSource.Factory()
        .setCache(cacheManager.downloadCache)
        .setUpstreamDataSourceFactory(streamingCacheFactory)
        .setCacheWriteDataSinkFactory(null)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    private val localFactory = DefaultDataSource.Factory(context, okHttpFactory)

    // Live Radio bypasses disk caches completely
    private val liveOkHttpFactory: DataSource.Factory = okHttpFactory

    private val resolvingCachedFactory: ResolvingDataSource.Factory = ResolvingDataSource.Factory(tieredCacheFactory) { spec ->
        val uriStr = spec.uri.toString()
        when {
            uriStr.startsWith("onecast://yt/") -> {
                val videoId = uriStr.removePrefix("onecast://yt/").substringBefore("?")
                val quality = currentPreferredQuality()
                val resolved = runBlocking { innerTubeClient.resolveAudioStream(videoId, quality) }
                    ?: throw IOException("Unable to resolve YouTube Music audio stream for $videoId")
                val headers = HashMap(spec.httpRequestHeaders)
                headers["User-Agent"] = resolved.userAgent
                spec.buildUpon()
                    .setUri(Uri.parse(resolved.url))
                    .setKey("yt_$videoId")
                    .setHttpRequestHeaders(headers)
                    .build()
            }
            else -> spec.buildUpon().setKey(spec.key ?: uriStr).build()
        }
    }

    override fun createDataSource(): DataSource {
        val delegateResolver = resolvingCachedFactory.createDataSource()
        val liveDelegate = liveOkHttpFactory.createDataSource()
        val localDelegate = localFactory.createDataSource()
        return RouterDataSource(
            cachedResolver = delegateResolver,
            liveDelegate = liveDelegate,
            localDelegate = localDelegate,
        )
    }

    private fun currentPreferredQuality(): AudioQuality {
        val settings = runBlocking { settingsRepository.settingsFlow.first() }
        return if (isOnUnmeteredWifi()) settings.wifiQuality else settings.cellularQuality
    }

    private fun isOnUnmeteredWifi(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    /**
     * Also exposed for DownloadManager (which reads directly into downloadCache).
     */
    fun createDownloadUpstreamFactory(): DataSource.Factory = ResolvingDataSource.Factory(okHttpFactory) { spec ->
        val uriStr = spec.uri.toString()
        if (uriStr.startsWith("onecast://yt/")) {
            val videoId = uriStr.removePrefix("onecast://yt/").substringBefore("?")
            val resolved = runBlocking { innerTubeClient.resolveAudioStream(videoId, AudioQuality.LOSSLESS_HIGH) }
                ?: throw IOException("Unable to resolve download stream for $videoId")
            val headers = HashMap(spec.httpRequestHeaders)
            headers["User-Agent"] = resolved.userAgent
            spec.buildUpon()
                .setUri(Uri.parse(resolved.url))
                .setKey("yt_$videoId")
                .setHttpRequestHeaders(headers)
                .build()
        } else {
            spec.buildUpon().setKey(spec.key ?: uriStr).build()
        }
    }

    private class RouterDataSource(
        private val cachedResolver: DataSource,
        private val liveDelegate: DataSource,
        private val localDelegate: DataSource,
    ) : DataSource {
        private var active: DataSource = cachedResolver

        override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
            cachedResolver.addTransferListener(transferListener)
            liveDelegate.addTransferListener(transferListener)
            localDelegate.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val scheme = dataSpec.uri.scheme?.lowercase().orEmpty()
            val uriStr = dataSpec.uri.toString()
            active = when {
                scheme == "content" || scheme == "file" -> localDelegate
                uriStr.startsWith("onecast://live") -> {
                    val realUrl = dataSpec.uri.getQueryParameter("url") ?: uriStr
                    val newSpec = dataSpec.buildUpon().setUri(Uri.parse(realUrl)).build()
                    return liveDelegate.open(newSpec)
                }
                else -> cachedResolver
            }
            return active.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = active.read(buffer, offset, length)
        override fun getUri(): Uri? = active.uri
        override fun getResponseHeaders(): MutableMap<String, MutableList<String>> = active.responseHeaders
        override fun close() = active.close()
    }
}
