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
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSink
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.onecast.app.core.cache.MediaCacheManager
import com.onecast.app.core.datastore.SettingsRepository
import com.onecast.app.core.model.AudioQuality
import com.onecast.app.core.model.AudioSettings
import com.onecast.app.core.network.NetworkModule
import com.onecast.app.core.util.DiagnosticLog
import com.onecast.app.data.source.music.InnerTubeClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import java.io.IOException

@OptIn(UnstableApi::class)
class SmartRoutingDataSourceFactory(
    private val context: Context,
    streamingHttpClient: OkHttpClient,
    cacheManager: MediaCacheManager,
    private val innerTubeClient: InnerTubeClient,
    settingsRepository: SettingsRepository,
) : DataSource.Factory {

    companion object {
        const val LIVE_NOCACHE_KEY = "onecast_nocache_live"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var latestSettings: AudioSettings = AudioSettings()

    @Volatile
    var isCurrentPlaybackLive: Boolean = false

    @Volatile
    var onYtMetadataResolved: ((videoId: String, author: String, channelId: String, durationMs: Long) -> Unit)? = null

    init {
        scope.launch {
            settingsRepository.settingsFlow.collect { latestSettings = it }
        }
    }

    // Leave User-Agent unset on ytOkHttpFactory so per-request DataSpec headers from InnerTube
    // (ANDROID_VR / VISIONOS / IOS) are preserved verbatim when streaming from GoogleVideo CDN.
    private val ytOkHttpFactory = OkHttpDataSource.Factory(streamingHttpClient)

    private val okHttpFactory = OkHttpDataSource.Factory(streamingHttpClient)
        .setUserAgent(NetworkModule.STREAMING_USER_AGENT)

    private val liveOkHttpFactory = OkHttpDataSource.Factory(streamingHttpClient)
        .setUserAgent(NetworkModule.STREAMING_USER_AGENT)
        .setDefaultRequestProperties(
            mapOf(
                "Icy-MetaData" to "1",
                "Accept" to "*/*",
            ),
        )

    // ResolvingDataSource wraps ONLY the upstream network leg so CacheDataSource hits local
    // disk cache first (allowing 100% cached / downloaded YT tracks to play offline immediately).
    private val resolvingUpstreamFactory: ResolvingDataSource.Factory = ResolvingDataSource.Factory(ytOkHttpFactory) { spec ->
        val uriStr = spec.uri.toString()
        if (uriStr.startsWith("onecast://yt/")) {
            val videoId = uriStr.removePrefix("onecast://yt/").substringBefore("?")
            val quality = currentPreferredQuality()
            val resolved = runBlocking { innerTubeClient.resolveAudioStream(videoId, quality) }
                ?: throw IOException("Unable to resolve YouTube Music audio stream for $videoId")
            if (resolved.author.isNotBlank() || resolved.channelId.isNotBlank() || resolved.durationMs > 0L) {
                onYtMetadataResolved?.invoke(videoId, resolved.author, resolved.channelId, resolved.durationMs)
            }
            val headers = HashMap(spec.httpRequestHeaders)
            headers["User-Agent"] = resolved.userAgent
            spec.buildUpon()
                .setUri(Uri.parse(resolved.url))
                .setKey("yt_$videoId")
                .setHttpRequestHeaders(headers)
                .build()
        } else {
            val headers = HashMap(spec.httpRequestHeaders)
            headers.putIfAbsent("User-Agent", NetworkModule.STREAMING_USER_AGENT)
            spec.buildUpon()
                .setKey(spec.key ?: uriStr)
                .setHttpRequestHeaders(headers)
                .build()
        }
    }

    private val streamingCacheSinkFactory = CacheDataSink.Factory()
        .setCache(cacheManager.streamingCache)
        .setFragmentSize(2L * 1024L * 1024L)

    private val streamingCacheFactory: CacheDataSource.Factory = CacheDataSource.Factory()
        .setCache(cacheManager.streamingCache)
        .setCacheWriteDataSinkFactory(streamingCacheSinkFactory)
        .setUpstreamDataSourceFactory(resolvingUpstreamFactory)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    private val tieredCacheFactory: CacheDataSource.Factory = CacheDataSource.Factory()
        .setCache(cacheManager.downloadCache)
        .setUpstreamDataSourceFactory(streamingCacheFactory)
        .setCacheWriteDataSinkFactory(null)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    private val localFactory = DefaultDataSource.Factory(context, okHttpFactory)

    override fun createDataSource(): DataSource = RouterDataSource(
        cachedDelegate = tieredCacheFactory.createDataSource(),
        liveDelegate = liveOkHttpFactory.createDataSource(),
        localDelegate = localFactory.createDataSource(),
        isLivePlayback = { isCurrentPlaybackLive },
    )

    private fun currentPreferredQuality(): AudioQuality {
        return if (isOnUnmeteredWifi()) latestSettings.wifiQuality else latestSettings.cellularQuality
    }

    private fun isOnUnmeteredWifi(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    fun createDownloadUpstreamFactory(): DataSource.Factory = ResolvingDataSource.Factory(ytOkHttpFactory) { spec ->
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
            val headers = HashMap(spec.httpRequestHeaders)
            headers.putIfAbsent("User-Agent", NetworkModule.STREAMING_USER_AGENT)
            spec.buildUpon()
                .setKey(spec.key ?: uriStr)
                .setHttpRequestHeaders(headers)
                .build()
        }
    }

    private class RouterDataSource(
        private val cachedDelegate: DataSource,
        private val liveDelegate: DataSource,
        private val localDelegate: DataSource,
        private val isLivePlayback: () -> Boolean,
    ) : DataSource {
        private var active: DataSource = cachedDelegate

        override fun addTransferListener(transferListener: TransferListener) {
            cachedDelegate.addTransferListener(transferListener)
            liveDelegate.addTransferListener(transferListener)
            localDelegate.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val scheme = dataSpec.uri.scheme?.lowercase().orEmpty()
            val uriStr = dataSpec.uri.toString()
            val isLiveSegment = dataSpec.key == LIVE_NOCACHE_KEY ||
                (isLivePlayback() && !uriStr.startsWith("onecast://yt/")) ||
                uriStr.contains(".m3u8", ignoreCase = true)
            active = when {
                scheme == "content" || scheme == "file" -> localDelegate
                isLiveSegment -> liveDelegate
                else -> cachedDelegate
            }
            DiagnosticLog.log("DataSource", "Open [${active.javaClass.simpleName}] ${uriStr.take(80)}")
            return active.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = active.read(buffer, offset, length)
        override fun getUri(): Uri? = active.uri
        override fun getResponseHeaders(): MutableMap<String, MutableList<String>> = active.responseHeaders
        override fun close() = active.close()
    }
}
