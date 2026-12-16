package com.onecast.app.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Requirements
import com.onecast.app.core.cache.MediaCacheManager
import com.onecast.app.core.database.DownloadEntity
import com.onecast.app.core.database.OneCastDatabase
import com.onecast.app.core.database.toEntity
import com.onecast.app.core.database.toModel
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.DownloadRecord
import com.onecast.app.core.model.DownloadState
import com.onecast.app.core.model.MediaType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

@OptIn(UnstableApi::class)
class DownloadRepository(
    private val context: Context,
    private val db: OneCastDatabase,
    private val cacheManager: MediaCacheManager,
    dataSourceFactory: SmartRoutingDataSourceFactory,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloadDao = db.downloadDao()
    private val audioDao = db.audioItemDao()

    val downloadManager: DownloadManager = DownloadManager(
        context.applicationContext,
        cacheManager.databaseProvider,
        cacheManager.downloadCache,
        dataSourceFactory.createDownloadUpstreamFactory(),
        Executors.newFixedThreadPool(3),
    ).apply {
        maxParallelDownloads = 3
        addListener(object : DownloadManager.Listener {
            override fun onDownloadChanged(
                downloadManager: DownloadManager,
                download: Download,
                finalException: Exception?,
            ) {
                scope.launch { syncDownloadFromMedia3(download) }
            }

            override fun onDownloadRemoved(downloadManager: DownloadManager, download: Download) {
                scope.launch {
                    val itemId = download.request.id
                    downloadDao.deleteById(itemId)
                    audioDao.setDownloaded(itemId, false, null)
                }
            }
        })
    }

    val downloadsFlow: Flow<List<DownloadRecord>> =
        downloadDao.observeAll().map { list -> list.map { it.toModel() } }

    fun enqueueDownload(item: AudioItem, wifiOnly: Boolean) {
        if (item.isLive || item.mediaType == MediaType.RADIO || item.mediaType == MediaType.LOCAL) return
        val cacheKey = if (item.streamUrl.startsWith("onecast://yt/")) {
            "yt_${item.streamUrl.removePrefix("onecast://yt/").substringBefore("?")}"
        } else {
            item.streamUrl
        }
        val req = DownloadRequest.Builder(item.id, Uri.parse(item.streamUrl))
            .setCustomCacheKey(cacheKey)
            .build()

        scope.launch {
            audioDao.upsert(item.toEntity())
            downloadDao.upsert(
                DownloadEntity(
                    itemId = item.id,
                    title = item.title,
                    subtitle = item.subtitle,
                    mediaType = item.mediaType.name,
                    artworkUrl = item.artworkUrl,
                    streamUrl = item.streamUrl,
                    state = DownloadState.QUEUED.name,
                    progressPercent = 0f,
                    bytesDownloaded = 0L,
                    totalBytes = 0L,
                    localPath = null,
                    updatedAtMs = System.currentTimeMillis(),
                ),
            )
        }

        val requirements = if (wifiOnly) Requirements(Requirements.NETWORK_UNMETERED) else Requirements(Requirements.NETWORK)
        DownloadService.sendSetRequirements(context, OneCastDownloadService::class.java, requirements, false)
        DownloadService.sendAddDownload(context, OneCastDownloadService::class.java, req, false)
    }

    fun enqueueBatch(items: List<AudioItem>, wifiOnly: Boolean) {
        items.filter { !it.isLive && !it.isDownloaded }.forEach { enqueueDownload(it, wifiOnly) }
    }

    fun pauseDownload(itemId: String) {
        DownloadService.sendSetStopReason(context, OneCastDownloadService::class.java, itemId, 1, false)
    }

    fun resumeDownload(itemId: String) {
        DownloadService.sendSetStopReason(context, OneCastDownloadService::class.java, itemId, Download.STOP_REASON_NONE, false)
    }

    fun removeDownload(itemId: String) {
        DownloadService.sendRemoveDownload(context, OneCastDownloadService::class.java, itemId, false)
    }

    private suspend fun syncDownloadFromMedia3(download: Download) {
        val itemId = download.request.id
        val existing = downloadDao.getById(itemId) ?: return
        val mappedState = when (download.state) {
            Download.STATE_COMPLETED -> DownloadState.COMPLETED
            Download.STATE_DOWNLOADING -> DownloadState.DOWNLOADING
            Download.STATE_FAILED -> DownloadState.FAILED
            Download.STATE_STOPPED -> DownloadState.PAUSED
            Download.STATE_QUEUED, Download.STATE_RESTARTING -> DownloadState.QUEUED
            else -> DownloadState.NONE
        }
        val pct = download.percentDownloaded.takeIf { it >= 0f } ?: 0f
        downloadDao.upsert(
            existing.copy(
                state = mappedState.name,
                progressPercent = pct,
                bytesDownloaded = download.bytesDownloaded,
                totalBytes = download.contentLength.coerceAtLeast(0L),
                updatedAtMs = System.currentTimeMillis(),
            ),
        )
        if (mappedState == DownloadState.COMPLETED) {
            audioDao.setDownloaded(itemId, true, download.request.uri.toString())
        }
    }
}
