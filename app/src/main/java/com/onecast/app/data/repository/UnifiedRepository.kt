package com.onecast.app.data.repository

import android.content.Context
import com.onecast.app.core.cache.MediaCacheManager
import com.onecast.app.core.database.BookmarkEntity
import com.onecast.app.core.database.CacheEntryEntity
import com.onecast.app.core.database.ChapterCacheEntity
import com.onecast.app.core.database.HistoryEntity
import com.onecast.app.core.database.LyricsCacheEntity
import com.onecast.app.core.database.OneCastDatabase
import com.onecast.app.core.database.PlaylistItemEntity
import com.onecast.app.core.database.QueueItemEntity
import com.onecast.app.core.database.toEntity
import com.onecast.app.core.database.toModel
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.Bookmark
import com.onecast.app.core.model.Chapter
import com.onecast.app.core.model.CollectionDetail
import com.onecast.app.core.model.CollectionItem
import com.onecast.app.core.model.HistoryEntry
import com.onecast.app.core.model.ListeningStats
import com.onecast.app.core.model.LyricsResult
import com.onecast.app.core.model.MediaType
import com.onecast.app.core.model.SearchResults
import com.onecast.app.core.model.TranscriptCue
import com.onecast.app.core.network.NetworkModule
import com.onecast.app.data.source.audiobook.LibriVoxClient
import com.onecast.app.data.source.music.InnerTubeClient
import com.onecast.app.data.source.music.LocalAudioScanner
import com.onecast.app.data.source.music.LrcParser
import com.onecast.app.data.source.music.LrclibClient
import com.onecast.app.data.source.podcast.ItunesPodcastClient
import com.onecast.app.data.source.podcast.OpmlManager
import com.onecast.app.data.source.podcast.RssPodcastParser
import com.onecast.app.data.source.podcast.TranscriptChapterClient
import com.onecast.app.data.source.radio.RadioBrowserClient
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

object StatsCalculator {
    fun computeStats(entries: List<HistoryEntry>, nowMs: Long = System.currentTimeMillis()): ListeningStats {
        val weekAgo = nowMs - 7L * 24L * 3600L * 1000L
        val weekEntries = entries.filter { it.playedAtMs >= weekAgo }
        val weekMs = weekEntries.sumOf { it.durationListenedMs.coerceAtLeast(0L) }

        val byType = mutableMapOf<MediaType, Long>()
        for (e in weekEntries) {
            byType[e.mediaType] = (byType[e.mediaType] ?: 0L) + e.durationListenedMs.coerceAtLeast(0L)
        }

        val zone = ZoneId.systemDefault()
        val activeDays = entries
            .map { Instant.ofEpochMilli(it.playedAtMs).atZone(zone).toLocalDate() }
            .toHashSet()
        var streak = 0
        var cursor = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        if (cursor !in activeDays && cursor.minusDays(1) in activeDays) {
            cursor = cursor.minusDays(1)
        }
        while (cursor in activeDays) {
            streak++
            cursor = cursor.minusDays(1)
        }

        return ListeningStats(
            weekDurationMs = weekMs,
            streakDays = streak,
            totalPlays = entries.size,
            byTypeMs = byType.toImmutableMap(),
        )
    }
}

@Serializable
data class DiscoverFeeds(
    val featuredMusic: List<AudioItem> = emptyList(),
    val topStations: List<AudioItem> = emptyList(),
    val trendingPodcasts: List<CollectionItem> = emptyList(),
    val classicAudiobooks: List<CollectionItem> = emptyList(),
)

class UnifiedRepository(
    private val context: Context,
    private val db: OneCastDatabase,
    private val httpClient: OkHttpClient,
    val cacheManager: MediaCacheManager,
    val innerTube: InnerTubeClient,
    val lrclib: LrclibClient,
    val localScanner: LocalAudioScanner,
    val radioClient: RadioBrowserClient,
    val podcastClient: ItunesPodcastClient,
    val transcriptClient: TranscriptChapterClient,
    val libraVox: LibriVoxClient,
) {
    private val audioDao = db.audioItemDao()
    private val collectionDao = db.collectionDao()
    private val playlistDao = db.playlistDao()
    private val queueDao = db.queueDao()
    private val historyDao = db.historyDao()
    private val bookmarkDao = db.bookmarkDao()
    private val cacheDao = db.cacheDao()

    val likedItemsFlow: Flow<List<AudioItem>> = audioDao.observeLiked().map { list -> list.map { it.toModel() } }
    val savedStationsFlow: Flow<List<AudioItem>> = audioDao.observeByType(MediaType.RADIO.name).map { list -> list.map { it.toModel() } }
    val downloadedItemsFlow: Flow<List<AudioItem>> = audioDao.observeDownloaded().map { list -> list.map { it.toModel() } }
    val recordingsFlow: Flow<List<AudioItem>> = audioDao.observeByType(MediaType.RECORDING.name).map { list -> list.map { it.toModel() } }
    val localAudioFlow: Flow<List<AudioItem>> = audioDao.observeLocalAudio().map { list -> list.map { it.toModel() } }
    val inProgressFlow: Flow<List<AudioItem>> = audioDao.observeInProgress().map { list -> list.map { it.toModel() } }
    val subscribedCollectionsFlow: Flow<List<CollectionItem>> = collectionDao.observeSubscribed().map { list -> list.map { it.toModel() } }
    val queueFlow: Flow<List<AudioItem>> = queueDao.observeQueue().map { list -> list.map { it.toModel() } }
    val historyFlow: Flow<List<HistoryEntry>> = historyDao.observeRecent().map { list -> list.map { it.toModel() } }
    val statsFlow: Flow<ListeningStats> = historyFlow.map { StatsCalculator.computeStats(it) }

    fun observeBookmarks(itemId: String): Flow<List<Bookmark>> =
        bookmarkDao.observeForItem(itemId).map { list -> list.map { it.toModel() } }

    fun observeCollection(collectionId: String): Flow<CollectionDetail?> = combine(
        collectionDao.observeById(collectionId),
        audioDao.observeByCollection(collectionId),
    ) { col, items ->
        col ?: return@combine null
        CollectionDetail(
            collection = col.toModel(),
            items = items.map { it.toModel() }.toImmutableList(),
        )
    }

    fun observePlaylistItems(playlistId: String): Flow<List<AudioItem>> =
        playlistDao.observePlaylistItems(playlistId).map { list -> list.map { it.toModel() } }

    suspend fun getItemById(id: String): AudioItem? = withContext(Dispatchers.IO) {
        audioDao.getById(id)?.toModel()
    }

    suspend fun getQueueOnce(): List<AudioItem> = withContext(Dispatchers.IO) {
        queueDao.getQueueOnce().map { it.toModel() }
    }

    suspend fun saveAudioItem(item: AudioItem) = withContext(Dispatchers.IO) {
        val existing = audioDao.getById(item.id)
        val merged = if (existing != null) {
            item.copy(
                isLiked = item.isLiked || existing.isLiked,
                isDownloaded = item.isDownloaded || existing.isDownloaded,
                localFilePath = item.localFilePath ?: existing.localFilePath,
                positionMs = maxOf(item.positionMs, existing.positionMs),
                isPlayed = item.isPlayed || existing.isPlayed,
            )
        } else item
        audioDao.upsert(merged.toEntity())
    }

    suspend fun toggleLike(item: AudioItem): Boolean = withContext(Dispatchers.IO) {
        val existing = audioDao.getById(item.id)
        val nextLiked = !(existing?.isLiked ?: item.isLiked)
        if (existing == null) {
            audioDao.upsert(item.copy(isLiked = nextLiked).toEntity())
        } else {
            audioDao.setLiked(item.id, nextLiked)
        }
        nextLiked
    }

    suspend fun toggleSubscribe(collection: CollectionItem): Boolean = withContext(Dispatchers.IO) {
        val existing = collectionDao.getById(collection.id)
        val nextSub = !(existing?.isSubscribed ?: collection.isSubscribed)
        if (existing == null) {
            collectionDao.upsert(collection.copy(isSubscribed = nextSub).toEntity())
        } else {
            collectionDao.setSubscribed(collection.id, nextSub)
        }
        nextSub
    }

    suspend fun createPlaylist(title: String, initialItems: List<AudioItem> = emptyList()): CollectionItem = withContext(Dispatchers.IO) {
        val id = "pl_${UUID.randomUUID().toString().take(8)}"
        val col = CollectionItem(
            id = id,
            mediaType = MediaType.MUSIC,
            title = title.trim(),
            subtitle = "Custom playlist · ${initialItems.size} items",
            author = "You",
            itemCount = initialItems.size,
            isSubscribed = true,
        )
        collectionDao.upsert(col.toEntity())
        initialItems.forEachIndexed { index, audioItem ->
            saveAudioItem(audioItem)
            playlistDao.addItem(PlaylistItemEntity(playlistId = id, itemId = audioItem.id, sortOrder = index, addedAtMs = System.currentTimeMillis()))
        }
        col
    }

    suspend fun addToPlaylist(playlistId: String, item: AudioItem) = withContext(Dispatchers.IO) {
        saveAudioItem(item)
        val nextOrd = playlistDao.nextOrder(playlistId)
        playlistDao.addItem(PlaylistItemEntity(playlistId = playlistId, itemId = item.id, sortOrder = nextOrd, addedAtMs = System.currentTimeMillis()))
        val col = collectionDao.getById(playlistId)
        if (col != null) {
            collectionDao.upsert(col.copy(itemCount = col.itemCount + 1, subtitle = "Custom playlist · ${col.itemCount + 1} items", updatedAtMs = System.currentTimeMillis()))
        }
    }

    suspend fun saveQueue(items: List<AudioItem>, currentIndex: Int) = withContext(Dispatchers.IO) {
        if (items.isNotEmpty()) {
            audioDao.upsertAll(items.map { it.toEntity() })
        }
        queueDao.replaceQueue(
            items.mapIndexed { idx, it -> QueueItemEntity(itemId = it.id, sortOrder = idx, isCurrent = idx == currentIndex) },
        )
    }

    suspend fun recordListening(item: AudioItem, listenedMs: Long) = withContext(Dispatchers.IO) {
        saveAudioItem(item)
        historyDao.insert(
            HistoryEntity(
                itemId = item.id,
                title = item.title,
                subtitle = item.subtitle,
                mediaType = item.mediaType.name,
                artworkUrl = item.artworkUrl,
                playedAtMs = System.currentTimeMillis(),
                durationListenedMs = listenedMs.coerceAtLeast(1000L),
            ),
        )
    }

    suspend fun updatePlaybackPosition(itemId: String, positionMs: Long, durationMs: Long) = withContext(Dispatchers.IO) {
        audioDao.updatePosition(itemId, positionMs, durationMs)
    }

    suspend fun markPlayed(itemId: String, played: Boolean) = withContext(Dispatchers.IO) {
        audioDao.setPlayed(itemId, played)
    }

    suspend fun markDownloaded(itemId: String, downloaded: Boolean, localPath: String? = null) = withContext(Dispatchers.IO) {
        audioDao.setDownloaded(itemId, downloaded, localPath)
    }

    suspend fun addBookmark(item: AudioItem, positionMs: Long, note: String) = withContext(Dispatchers.IO) {
        bookmarkDao.upsert(
            BookmarkEntity(
                id = UUID.randomUUID().toString(),
                itemId = item.id,
                itemTitle = item.title,
                mediaType = item.mediaType.name,
                positionMs = positionMs,
                note = note.ifBlank { "Bookmark" },
                createdAtMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteBookmark(id: String) = withContext(Dispatchers.IO) {
        bookmarkDao.deleteById(id)
    }

    suspend fun rescanLocalAudio(folderUris: List<String>): Int = withContext(Dispatchers.IO) {
        val items = localScanner.scanDeviceAndFolders(folderUris)
        audioDao.clearLocal()
        if (items.isNotEmpty()) {
            audioDao.upsertAll(items.map { it.toEntity() })
        }
        items.size
    }

    suspend fun getLyricsForTrack(item: AudioItem): LyricsResult? = withContext(Dispatchers.IO) {
        localScanner.findSidecarLrc(item.localFilePath)?.let { lrc ->
            val lines = LrcParser.parse(lrc)
            if (lines.isNotEmpty()) {
                return@withContext LyricsResult(syncedLines = lines.toImmutableList(), plainText = lrc, source = "Local .lrc")
            }
        }
        cacheDao.getLyrics(item.id)?.let { cached ->
            val lines = LrcParser.parse(cached.syncedLrc)
            return@withContext LyricsResult(
                syncedLines = lines.toImmutableList(),
                plainText = cached.plainLyrics,
                source = cached.source,
                isInstrumental = cached.isInstrumental,
            )
        }
        val remote = lrclib.fetchLyrics(item.title, item.artistOrAuthor, (item.durationMs / 1000L).toInt())
        if (remote != null) {
            val lrcSerialized = remote.syncedLines.joinToString("\n") { line ->
                val sec = line.timeMs / 1000L
                val cs = (line.timeMs % 1000L) / 10L
                "[%02d:%02d.%02d]%s".format(sec / 60L, sec % 60L, cs, line.text)
            }
            cacheDao.putLyrics(
                LyricsCacheEntity(
                    itemId = item.id,
                    syncedLrc = lrcSerialized,
                    plainLyrics = remote.plainText,
                    source = remote.source,
                    isInstrumental = remote.isInstrumental,
                    fetchedAtMs = System.currentTimeMillis(),
                ),
            )
        }
        remote
    }

    suspend fun getChaptersForItem(item: AudioItem): List<Chapter> = withContext(Dispatchers.IO) {
        cacheDao.getChapters(item.id)?.let { cached ->
            runCatching { return@withContext NetworkModule.json.decodeFromString<List<Chapter>>(cached.chaptersJson) }
        }
        val url = item.chaptersUrl ?: return@withContext emptyList()
        val fetched = transcriptClient.fetchChapters(url)
        if (fetched.isNotEmpty()) {
            cacheDao.putChapters(
                ChapterCacheEntity(
                    itemId = item.id,
                    chaptersJson = NetworkModule.json.encodeToString(ListSerializer(Chapter.serializer()), fetched),
                    fetchedAtMs = System.currentTimeMillis(),
                ),
            )
        }
        fetched
    }

    suspend fun getTranscriptForItem(item: AudioItem): List<TranscriptCue> = withContext(Dispatchers.IO) {
        val url = item.transcriptUrl ?: return@withContext emptyList()
        transcriptClient.fetchTranscript(url)
    }

    suspend fun searchAll(query: String): SearchResults = coroutineScope {
        val q = query.trim()
        if (q.isBlank()) return@coroutineScope SearchResults()

        val musicDef = async { runCatching { innerTube.searchMusic(q) }.getOrNull() }
        val radioDef = async { runCatching { radioClient.searchStations(q, 20) }.getOrDefault(emptyList()) }
        val podDef = async { runCatching { podcastClient.searchPodcasts(q, 20) }.getOrDefault(emptyList()) }
        val bookDef = async { runCatching { libraVox.searchByTitleOrAuthor(q, 20).map { it.collection } }.getOrDefault(emptyList()) }
        val localDef = async { runCatching { audioDao.searchLocal(q).map { it.toModel() } }.getOrDefault(emptyList()) }

        val musicRes = musicDef.await()
        SearchResults(
            query = q,
            music = musicRes?.tracks.orEmpty().toImmutableList(),
            musicCollections = musicRes?.collections.orEmpty().toImmutableList(),
            radio = radioDef.await().toImmutableList(),
            podcasts = podDef.await().toImmutableList(),
            audiobooks = bookDef.await().toImmutableList(),
            local = localDef.await().toImmutableList(),
            isLoading = false,
        )
    }

    suspend fun loadDiscoverFeeds(forceRefresh: Boolean = false): DiscoverFeeds = withContext(Dispatchers.IO) {
        val cacheKey = "discover_feeds_v1"
        if (!forceRefresh) {
            val cached = cacheDao.getApiCache(cacheKey)
            if (cached != null && System.currentTimeMillis() - cached.fetchedAtMs < cached.ttlMs) {
                runCatching { return@withContext NetworkModule.json.decodeFromString<DiscoverFeeds>(cached.payload) }
            }
        }

        coroutineScope {
            val musicDef = async { runCatching { innerTube.getHomeOrCharts("FEmusic_charts") }.getOrNull() }
            val radioDef = async { runCatching { radioClient.getTopStations(15) }.getOrDefault(emptyList()) }
            val podDef = async { runCatching { podcastClient.searchPodcasts("technology design science", 12) }.getOrDefault(emptyList()) }
            val bookDef = async { runCatching { libraVox.browseRecent(12).map { it.collection } }.getOrDefault(emptyList()) }

            val musicRes = musicDef.await()
            val feeds = DiscoverFeeds(
                featuredMusic = musicRes?.tracks.orEmpty().take(12),
                topStations = (radioDef.await().ifEmpty { fallbackStations() }).take(12),
                trendingPodcasts = (podDef.await().ifEmpty { fallbackPodcasts() }).take(12),
                classicAudiobooks = (bookDef.await().ifEmpty { fallbackAudiobooks() }).take(12),
            )
            runCatching {
                cacheDao.putApiCache(
                    CacheEntryEntity(
                        cacheKey = cacheKey,
                        payload = NetworkModule.json.encodeToString(DiscoverFeeds.serializer(), feeds),
                        fetchedAtMs = System.currentTimeMillis(),
                        ttlMs = 30L * 60L * 1000L,
                    ),
                )
            }
            feeds
        }
    }

    suspend fun loadCollectionDetail(collection: CollectionItem): CollectionDetail = withContext(Dispatchers.IO) {
        when (collection.mediaType) {
            MediaType.MUSIC -> {
                if (collection.id.startsWith("pl_")) {
                    val saved = audioDao.getByCollection(collection.id).map { it.toModel() }
                    return@withContext CollectionDetail(collection = collection, items = saved.toImmutableList())
                }
                val res = innerTube.getCollectionDetail(collection.sourceUrl.ifBlank { collection.id })
                val updatedCol = collection.copy(
                    title = res.title.ifBlank { collection.title },
                    subtitle = res.subtitle.ifBlank { collection.subtitle },
                    artworkUrl = res.artworkUrl.ifBlank { collection.artworkUrl },
                    itemCount = res.tracks.size,
                    totalDurationMs = res.tracks.sumOf { it.durationMs },
                )
                collectionDao.upsert(updatedCol.toEntity())
                audioDao.upsertAll(res.tracks.map { it.toEntity() })
                CollectionDetail(
                    collection = updatedCol,
                    items = res.tracks.toImmutableList(),
                    metadataChips = listOfNotNull("${res.tracks.size} tracks".takeIf { res.tracks.isNotEmpty() }, "Music").toImmutableList(),
                )
            }
            MediaType.PODCAST -> {
                val parsed = fetchAndParsePodcastFeed(collection.sourceUrl)
                if (parsed != null) {
                    val existingSub = collectionDao.getById(parsed.show.id)?.isSubscribed ?: collection.isSubscribed
                    val finalShow = parsed.show.copy(isSubscribed = existingSub)
                    collectionDao.upsert(finalShow.toEntity())
                    val existingMap = audioDao.getByCollection(finalShow.id).associateBy { it.id }
                    val mergedEps = parsed.episodes.map { ep ->
                        val ex = existingMap[ep.id]
                        if (ex != null) ep.copy(positionMs = ex.positionMs, isPlayed = ex.isPlayed, isDownloaded = ex.isDownloaded, localFilePath = ex.localFilePath) else ep
                    }
                    audioDao.upsertAll(mergedEps.map { it.toEntity() })
                    CollectionDetail(
                        collection = finalShow,
                        items = mergedEps.toImmutableList(),
                        metadataChips = listOf("${mergedEps.size} episodes", "RSS 2.0").toImmutableList(),
                    )
                } else {
                    val cached = audioDao.getByCollection(collection.id).map { it.toModel() }
                    CollectionDetail(collection = collection, items = cached.toImmutableList())
                }
            }
            MediaType.AUDIOBOOK -> {
                val remote = libraVox.getBookDetail(collection.id)
                if (remote != null && remote.items.isNotEmpty()) {
                    val existingSub = collectionDao.getById(remote.collection.id)?.isSubscribed ?: collection.isSubscribed
                    val finalCol = remote.collection.copy(isSubscribed = existingSub)
                    collectionDao.upsert(finalCol.toEntity())
                    val existingMap = audioDao.getByCollection(finalCol.id).associateBy { it.id }
                    val merged = remote.items.map { ch ->
                        val ex = existingMap[ch.id]
                        if (ex != null) ch.copy(positionMs = ex.positionMs, isPlayed = ex.isPlayed, isDownloaded = ex.isDownloaded, localFilePath = ex.localFilePath) else ch
                    }
                    audioDao.upsertAll(merged.map { it.toEntity() })
                    remote.copy(collection = finalCol, items = merged.toImmutableList())
                } else if (collection.sourceUrl.contains("rss") || collection.sourceUrl.contains("xml")) {
                    val rss = fetchAndParsePodcastFeed(collection.sourceUrl)
                    val items = rss?.episodes?.map { it.copy(mediaType = MediaType.AUDIOBOOK) }.orEmpty()
                    CollectionDetail(collection = collection, items = items.toImmutableList())
                } else {
                    val cached = audioDao.getByCollection(collection.id).map { it.toModel() }
                    CollectionDetail(collection = collection, items = cached.toImmutableList())
                }
            }
            else -> {
                val cached = audioDao.getByCollection(collection.id).map { it.toModel() }
                CollectionDetail(collection = collection, items = cached.toImmutableList())
            }
        }
    }

    suspend fun fetchAndParsePodcastFeed(feedUrl: String) = withContext(Dispatchers.IO) {
        if (feedUrl.isBlank()) return@withContext null
        val req = Request.Builder().url(feedUrl).build()
        val xml = runCatching {
            httpClient.newCall(req).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
        }.getOrNull() ?: return@withContext null
        RssPodcastParser.parseFeed(xml, feedUrl)
    }

    suspend fun addBySmartUrl(rawUrl: String): Result<String> = withContext(Dispatchers.IO) {
        val detected = SmartUrlDetector.classify(rawUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("Enter a valid http:// or https:// audio, RSS, M3U, or YouTube Music URL."))
        when (detected) {
            is DetectedUrl.YouTubeMusicTrack -> {
                val item = AudioItem(
                    id = "yt_${detected.videoId}",
                    mediaType = MediaType.MUSIC,
                    title = "YouTube Track (${detected.videoId})",
                    subtitle = "YouTube Music · Imported",
                    artistOrAuthor = "YouTube Music",
                    streamUrl = "onecast://yt/${detected.videoId}",
                    isLiked = true,
                    codec = "Opus",
                )
                saveAudioItem(item)
                Result.success("Added music track to Saved & Liked")
            }
            is DetectedUrl.YouTubeMusicPlaylist -> {
                val col = CollectionItem(
                    id = "ytcol_VL${detected.playlistId}",
                    mediaType = MediaType.MUSIC,
                    title = "Imported Playlist",
                    subtitle = "YouTube Music",
                    sourceUrl = "VL${detected.playlistId}",
                    isSubscribed = true,
                )
                collectionDao.upsert(col.toEntity())
                Result.success("Added playlist to Library")
            }
            is DetectedUrl.RadioPlaylistOrStream -> {
                val station = radioClient.resolvePlaylistUrl(detected.url)
                    ?: return@withContext Result.failure(IllegalStateException("Could not parse stream or playlist URL"))
                saveAudioItem(station.copy(isLiked = true))
                Result.success("Added radio station: ${station.title}")
            }
            is DetectedUrl.LibriVoxBook -> {
                val idMatch = Regex("id=(\\d+)").find(detected.url)?.groupValues?.get(1)
                if (idMatch != null) {
                    val book = libraVox.getBookDetail(idMatch)
                        ?: return@withContext Result.failure(IllegalStateException("Audiobook not found"))
                    collectionDao.upsert(book.collection.copy(isSubscribed = true).toEntity())
                    audioDao.upsertAll(book.items.map { it.toEntity() })
                    Result.success("Added audiobook: ${book.collection.title}")
                } else {
                    val feed = fetchAndParsePodcastFeed(detected.url)
                        ?: return@withContext Result.failure(IllegalStateException("Could not parse LibriVox RSS feed"))
                    val bookCol = feed.show.copy(mediaType = MediaType.AUDIOBOOK, isSubscribed = true)
                    collectionDao.upsert(bookCol.toEntity())
                    audioDao.upsertAll(feed.episodes.map { it.copy(mediaType = MediaType.AUDIOBOOK).toEntity() })
                    Result.success("Added audiobook: ${bookCol.title}")
                }
            }
            is DetectedUrl.PodcastRssFeed -> {
                val feed = fetchAndParsePodcastFeed(detected.url)
                    ?: return@withContext Result.failure(IllegalStateException("Could not parse RSS/Atom feed"))
                collectionDao.upsert(feed.show.copy(isSubscribed = true).toEntity())
                audioDao.upsertAll(feed.episodes.map { it.toEntity() })
                Result.success("Subscribed to ${feed.show.title} (${feed.episodes.size} episodes)")
            }
        }
    }

    suspend fun importOpml(xml: String): Int = withContext(Dispatchers.IO) {
        val entries = OpmlManager.parseOpml(xml)
        var count = 0
        for (entry in entries) {
            val col = CollectionItem(
                id = "pod_${entry.feedUrl.hashCode()}",
                mediaType = MediaType.PODCAST,
                title = entry.title,
                subtitle = "Podcast RSS",
                sourceUrl = entry.feedUrl,
                isSubscribed = true,
            )
            collectionDao.upsert(col.toEntity())
            count++
        }
        count
    }

    suspend fun exportOpmlString(): String = withContext(Dispatchers.IO) {
        val subs = collectionDao.getSubscribedPodcasts().map { it.toModel() }
        OpmlManager.exportOpml(subs)
    }

    suspend fun refreshAllSubscribedPodcasts(): Int = withContext(Dispatchers.IO) {
        val subs = collectionDao.getSubscribedPodcasts()
        var refreshed = 0
        for (sub in subs) {
            val feed = fetchAndParsePodcastFeed(sub.sourceUrl) ?: continue
            audioDao.upsertAll(feed.episodes.map { it.toEntity() })
            refreshed++
        }
        refreshed
    }

    companion object {
        fun fallbackStations(): List<AudioItem> = listOf(
            AudioItem(
                id = "radio_somafm_groovesalad",
                mediaType = MediaType.RADIO,
                title = "SomaFM Groove Salad",
                subtitle = "Live stream · 128 kbps · Ambient",
                artistOrAuthor = "US · SomaFM",
                artworkUrl = "https://somafm.com/img3/groovesalad-400.jpg",
                streamUrl = "https://ice2.somafm.com/groovesalad-128-aac",
                bitrateKbps = 128,
                codec = "AAC",
                isLive = true,
            ),
            AudioItem(
                id = "radio_fip_paris",
                mediaType = MediaType.RADIO,
                title = "FIP Paris",
                subtitle = "Live stream · 192 kbps · Eclectic",
                artistOrAuthor = "FR · Radio France",
                streamUrl = "https://icecast.radiofrance.fr/fip-hifi.aac",
                bitrateKbps = 192,
                codec = "AAC",
                isLive = true,
            ),
            AudioItem(
                id = "radio_kexp_seattle",
                mediaType = MediaType.RADIO,
                title = "KEXP 90.3 FM Seattle",
                subtitle = "Live stream · 128 kbps · Indie",
                artistOrAuthor = "US · KEXP",
                streamUrl = "https://kexp-mp3-128.streamguys1.com/kexp128.mp3",
                bitrateKbps = 128,
                codec = "MP3",
                isLive = true,
            ),
            AudioItem(
                id = "radio_somafm_dronezone",
                mediaType = MediaType.RADIO,
                title = "SomaFM Drone Zone",
                subtitle = "Live stream · 128 kbps · Atmospheric",
                artistOrAuthor = "US · SomaFM",
                artworkUrl = "https://somafm.com/img3/dronezone-400.jpg",
                streamUrl = "https://ice2.somafm.com/dronezone-128-aac",
                bitrateKbps = 128,
                codec = "AAC",
                isLive = true,
            ),
        )

        fun fallbackPodcasts(): List<CollectionItem> = listOf(
            CollectionItem(
                id = "pod_99pi",
                mediaType = MediaType.PODCAST,
                title = "99% Invisible",
                subtitle = "Roman Mars · Design & Architecture",
                author = "Roman Mars",
                sourceUrl = "https://feeds.simplecast.com/BqbsxVfO",
            ),
            CollectionItem(
                id = "pod_darknet",
                mediaType = MediaType.PODCAST,
                title = "Darknet Diaries",
                subtitle = "Jack Rhysider · Cybersecurity",
                author = "Jack Rhysider",
                sourceUrl = "https://feeds.megaphone.fm/darknetdiaries",
            ),
        )

        fun fallbackAudiobooks(): List<CollectionItem> = listOf(
            CollectionItem(
                id = "lv_51",
                mediaType = MediaType.AUDIOBOOK,
                title = "Moby-Dick; or, The Whale",
                subtitle = "Herman Melville · 135 chapters",
                author = "Herman Melville",
                sourceUrl = "https://librivox.org/rss/51",
                itemCount = 135,
            ),
            CollectionItem(
                id = "lv_135",
                mediaType = MediaType.AUDIOBOOK,
                title = "Pride and Prejudice",
                subtitle = "Jane Austen · 61 chapters",
                author = "Jane Austen",
                sourceUrl = "https://librivox.org/rss/135",
                itemCount = 61,
            ),
        )
    }
}
