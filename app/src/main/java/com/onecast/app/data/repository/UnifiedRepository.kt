package com.onecast.app.data.repository

import android.content.Context
import com.onecast.app.core.cache.MediaCacheManager
import com.onecast.app.core.database.BookmarkEntity
import com.onecast.app.core.database.ChapterCacheEntity
import com.onecast.app.core.database.HistoryEntity
import com.onecast.app.core.database.LyricsCacheEntity
import com.onecast.app.core.database.OneCastDatabase
import com.onecast.app.core.database.PlaylistItemEntity
import com.onecast.app.core.database.QueueItemEntity
import com.onecast.app.core.database.toEntity
import com.onecast.app.core.database.toModel
import com.onecast.app.core.model.ArtistDetail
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
import com.onecast.app.data.source.music.ExternalMusicLinkResolver
import com.onecast.app.data.source.music.InnerTubeClient
import com.onecast.app.data.source.music.ListenBrainzScrobbler
import com.onecast.app.data.source.music.LocalAudioScanner
import com.onecast.app.data.source.music.LrcParser
import com.onecast.app.data.source.music.LrclibClient
import com.onecast.app.data.source.music.SponsorBlockClient
import com.onecast.app.data.source.podcast.ItunesPodcastClient
import com.onecast.app.data.source.podcast.OpmlManager
import com.onecast.app.data.source.podcast.RssPodcastParser
import com.onecast.app.data.source.podcast.TranscriptChapterClient
import com.onecast.app.data.source.radio.RadioBrowserClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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
            byTypeMs = byType,
        )
    }
}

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
    val sponsorBlock: SponsorBlockClient,
    val scrobbler: ListenBrainzScrobbler,
) {
    private val audioDao = db.audioItemDao()
    private val collectionDao = db.collectionDao()
    private val playlistDao = db.playlistDao()
    private val queueDao = db.queueDao()
    private val historyDao = db.historyDao()
    private val bookmarkDao = db.bookmarkDao()
    private val cacheDao = db.cacheDao()

    val likedItemsFlow: Flow<List<AudioItem>> = audioDao.observeLiked().map { list -> list.map { it.toModel() } }
    val pinnedItemsFlow: Flow<List<AudioItem>> = audioDao.observePinned().map { list -> list.map { it.toModel() } }
    val savedStationsFlow: Flow<List<AudioItem>> = audioDao.observeSavedStations().map { list -> list.map { it.toModel() } }
    val downloadedItemsFlow: Flow<List<AudioItem>> = audioDao.observeDownloaded().map { list -> list.map { it.toModel() } }
    val recordingsFlow: Flow<List<AudioItem>> = audioDao.observeByType(MediaType.RECORDING.name).map { list -> list.map { it.toModel() } }
    val localAudioFlow: Flow<List<AudioItem>> = audioDao.observeLocalAudio().map { list -> list.map { it.toModel() } }
    val inProgressFlow: Flow<List<AudioItem>> = audioDao.observeInProgress().map { list -> list.map { it.toModel() } }
    val subscribedCollectionsFlow: Flow<List<CollectionItem>> = collectionDao.observeSubscribed().map { list -> list.map { it.toModel() } }
    val recentItemsFlow: Flow<List<AudioItem>> = historyDao.observeRecentDistinctItems().map { list -> list.map { it.toModel() } }
    val historyFlow: Flow<List<HistoryEntry>> = historyDao.observeRecent().map { list -> list.map { it.toModel() } }
    val statsFlow: Flow<ListeningStats> = historyFlow.map { StatsCalculator.computeStats(it) }

    fun observeBookmarks(itemId: String): Flow<List<Bookmark>> =
        bookmarkDao.observeForItem(itemId).map { list -> list.map { it.toModel() } }

    suspend fun getItemById(id: String): AudioItem? = withContext(Dispatchers.IO) {
        audioDao.getById(id)?.toModel()
    }

    suspend fun getQueueOnce(): List<AudioItem> = withContext(Dispatchers.IO) {
        queueDao.getQueueOnce().map { it.toModel() }
    }

    suspend fun getSmartDownloadCandidates(limit: Int): List<AudioItem> = withContext(Dispatchers.IO) {
        historyDao.getFrequentlyPlayed(limit).map { it.toModel() }.filter { !it.isDownloaded }
    }

    suspend fun saveAudioItem(item: AudioItem) = withContext(Dispatchers.IO) {
        val existing = audioDao.getById(item.id)
        val merged = if (existing != null) {
            item.copy(
                artistId = item.artistId.ifBlank { existing.artistId },
                isLiked = item.isLiked || existing.isLiked,
                isPinned = item.isPinned || existing.isPinned,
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

    suspend fun togglePin(item: AudioItem): Boolean = withContext(Dispatchers.IO) {
        val existing = audioDao.getById(item.id)
        val nextPinned = !(existing?.isPinned ?: item.isPinned)
        if (existing == null) {
            audioDao.upsert(item.copy(isPinned = nextPinned).toEntity())
        } else {
            audioDao.setPinned(item.id, nextPinned)
        }
        nextPinned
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

    suspend fun setPlaylistTags(collectionId: String, tags: String) = withContext(Dispatchers.IO) {
        collectionDao.setTags(collectionId, tags.trim())
    }

    suspend fun createPlaylist(title: String, tags: String = "", initialItems: List<AudioItem> = emptyList()): CollectionItem = withContext(Dispatchers.IO) {
        val id = "pl_${UUID.randomUUID().toString().take(8)}"
        val col = CollectionItem(
            id = id,
            mediaType = MediaType.MUSIC,
            title = title.trim(),
            subtitle = "Playlist · ${initialItems.size} items",
            author = "You",
            itemCount = initialItems.size,
            isSubscribed = true,
            tags = tags.trim(),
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
            collectionDao.upsert(col.copy(itemCount = col.itemCount + 1, subtitle = "Playlist · ${col.itemCount + 1} items", updatedAtMs = System.currentTimeMillis()))
        }
    }

    suspend fun saveQueue(items: List<AudioItem>, currentIndex: Int) = withContext(Dispatchers.IO) {
        if (items.isNotEmpty()) {
            items.forEach { saveAudioItem(it) }
        }
        queueDao.replaceQueue(
            items.mapIndexed { idx, it -> QueueItemEntity(itemId = it.id, sortOrder = idx, isCurrent = idx == currentIndex) },
        )
    }

    suspend fun markCachedAsDownloaded(item: AudioItem) = withContext(Dispatchers.IO) {
        if (item.isLive) return@withContext
        val path = item.localFilePath?.takeIf { it.isNotBlank() } ?: "cache://${item.id}"
        saveAudioItem(item.copy(isDownloaded = true, localFilePath = path))
        audioDao.setDownloaded(item.id, true, path)
    }

    suspend fun syncFullyCachedAsDownloads(): Int = withContext(Dispatchers.IO) {
        val pending = audioDao.getNotDownloadedNonLive()
        var marked = 0
        for (entity in pending) {
            val model = entity.toModel()
            val key = MediaCacheManager.cacheKeyFor(model)
            if (cacheManager.isFullyCached(key)) {
                val path = entity.localFilePath?.takeIf { it.isNotBlank() } ?: "cache://${entity.id}"
                audioDao.setDownloaded(entity.id, true, path)
                marked++
            }
        }
        marked
    }

    suspend fun clearStreamCacheAndUpdateFlags() = withContext(Dispatchers.IO) {
        cacheManager.clearStreamingCache()
        audioDao.clearStreamCachedDownloads()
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
                return@withContext LyricsResult(syncedLines = lines, plainText = lrc, source = "Local .lrc")
            }
        }
        cacheDao.getLyrics(item.id)?.let { cached ->
            val lines = LrcParser.parse(cached.syncedLrc)
            return@withContext LyricsResult(
                syncedLines = lines,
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

        val musicDef = async { runCatching { withTimeoutOrNull(10_000L) { innerTube.searchMusic(q) } }.getOrNull() }
        val radioDef = async { runCatching { withTimeoutOrNull(10_000L) { radioClient.searchStations(q, 20) } }.getOrNull().orEmpty() }
        val podDef = async { runCatching { withTimeoutOrNull(10_000L) { podcastClient.searchPodcasts(q, 20) } }.getOrNull().orEmpty() }
        val bookDef = async { runCatching { withTimeoutOrNull(10_000L) { libraVox.searchByTitleOrAuthor(q, 20).map { it.collection } } }.getOrNull().orEmpty() }
        val localDef = async { runCatching { audioDao.searchLocal(q).map { it.toModel() } }.getOrDefault(emptyList()) }

        val musicRes = musicDef.await()
        SearchResults(
            query = q,
            music = musicRes?.tracks.orEmpty(),
            artists = musicRes?.artists.orEmpty(),
            musicCollections = musicRes?.collections.orEmpty(),
            radio = radioDef.await(),
            podcasts = podDef.await(),
            audiobooks = bookDef.await(),
            local = localDef.await(),
            isLoading = false,
        )
    }

    suspend fun loadArtistDetail(artistName: String, artistId: String = ""): ArtistDetail = withContext(Dispatchers.IO) {
        val remote = runCatching { innerTube.getArtistDetail(artistId, artistName) }.getOrNull()
        val localMatches = if (artistName.isNotBlank()) {
            audioDao.getByArtistName(artistName).map { it.toModel() }
        } else {
            emptyList()
        }
        if (remote != null) {
            val mergedSongs = (remote.topSongs + localMatches).distinctBy { it.id }
            val art = remote.artworkUrl.ifBlank { localMatches.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl.orEmpty() }
            remote.copy(
                artworkUrl = art,
                topSongs = mergedSongs,
            )
        } else {
            ArtistDetail(
                id = artistId.ifBlank { "artist_${artistName.hashCode()}" },
                name = artistName.ifBlank { "Artist" },
                subtitle = if (localMatches.isNotEmpty()) "${localMatches.size} tracks in library" else "",
                artworkUrl = localMatches.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl.orEmpty(),
                topSongs = localMatches,
            )
        }
    }

    // Pure on-demand open directory queries (triggered only when user explicitly taps a directory tag/genre)
    suspend fun queryRadioDirectoryByTag(tag: String): List<AudioItem> = withContext(Dispatchers.IO) {
        if (tag.equals("Top Voted", ignoreCase = true)) {
            radioClient.getTopStations(30)
        } else {
            radioClient.getStationsByTag(tag.lowercase(), 30)
        }
    }

    suspend fun queryAudiobookDirectoryByGenre(genre: String): List<CollectionItem> = withContext(Dispatchers.IO) {
        if (genre.equals("Latest Catalog", ignoreCase = true)) {
            libraVox.browseRecent(25).map { it.collection }
        } else {
            libraVox.searchByGenre(genre, 25).map { it.collection }
        }
    }

    suspend fun queryPodcastDirectory(term: String): List<CollectionItem> = withContext(Dispatchers.IO) {
        podcastClient.searchPodcasts(term, 25)
    }

    suspend fun loadCollectionDetail(collection: CollectionItem): CollectionDetail = withContext(Dispatchers.IO) {
        when (collection.mediaType) {
            MediaType.MUSIC -> {
                if (collection.id.startsWith("pl_")) {
                    val saved = playlistDao.getPlaylistItems(collection.id).map { it.toModel() }
                    return@withContext CollectionDetail(collection = collection, items = saved)
                }
                val res = innerTube.getCollectionDetail(collection.sourceUrl.ifBlank { collection.id })
                val updatedCol = collection.copy(
                    title = res.title.ifBlank { collection.title },
                    subtitle = res.subtitle.ifBlank { collection.subtitle },
                    author = res.author.ifBlank { collection.author },
                    artworkUrl = res.artworkUrl.ifBlank { collection.artworkUrl },
                    itemCount = res.tracks.size,
                    totalDurationMs = res.tracks.sumOf { it.durationMs },
                )
                collectionDao.upsert(updatedCol.toEntity())
                audioDao.upsertAll(res.tracks.map { it.toEntity() })
                CollectionDetail(
                    collection = updatedCol,
                    items = res.tracks,
                    metadataChips = listOfNotNull("${res.tracks.size} tracks".takeIf { res.tracks.isNotEmpty() }, "Music"),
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
                        items = mergedEps,
                        metadataChips = listOf("${mergedEps.size} episodes", "RSS 2.0"),
                    )
                } else {
                    val cached = audioDao.getByCollection(collection.id).map { it.toModel() }
                    CollectionDetail(collection = collection, items = cached)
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
                    remote.copy(collection = finalCol, items = merged)
                } else if (collection.sourceUrl.contains("rss") || collection.sourceUrl.contains("xml")) {
                    val rss = fetchAndParsePodcastFeed(collection.sourceUrl)
                    val items = rss?.episodes?.map { it.copy(mediaType = MediaType.AUDIOBOOK) }.orEmpty()
                    CollectionDetail(collection = collection, items = items)
                } else {
                    val cached = audioDao.getByCollection(collection.id).map { it.toModel() }
                    CollectionDetail(collection = collection, items = cached)
                }
            }
            else -> {
                val cached = audioDao.getByCollection(collection.id).map { it.toModel() }
                CollectionDetail(collection = collection, items = cached)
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
        val trimmed = rawUrl.trim()
        if (ExternalMusicLinkResolver.isExternalMusicServiceUrl(trimmed)) {
            val query = ExternalMusicLinkResolver.extractSearchQueryFromUrl(httpClient, trimmed)
                ?: return@withContext Result.failure(IllegalStateException("Could not resolve metadata from external music link"))
            val res = innerTube.searchMusic(query, songsOnly = true)
            val best = res.tracks.firstOrNull()
                ?: return@withContext Result.failure(IllegalStateException("No playable match found for '$query'"))
            saveAudioItem(best.copy(isLiked = true))
            return@withContext Result.success("Matched & saved: ${best.title}")
        }

        val detected = SmartUrlDetector.classify(trimmed)
            ?: return@withContext Result.failure(IllegalArgumentException("Enter a valid http:// or https:// audio, RSS, M3U, Spotify, Apple Music, TIDAL, or YouTube Music URL."))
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
}

sealed interface DetectedUrl {
    data class YouTubeMusicTrack(val videoId: String, val originalUrl: String) : DetectedUrl
    data class YouTubeMusicPlaylist(val playlistId: String, val originalUrl: String) : DetectedUrl
    data class RadioPlaylistOrStream(val url: String) : DetectedUrl
    data class LibriVoxBook(val url: String) : DetectedUrl
    data class PodcastRssFeed(val url: String) : DetectedUrl
}

object SmartUrlDetector {
    fun classify(rawUrl: String): DetectedUrl? {
        val url = rawUrl.trim()
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return null
        }
        val lower = url.lowercase()

        if ("youtube.com" in lower || "youtu.be" in lower) {
            val listId = Regex("[?&]list=([a-zA-Z0-9_-]+)").find(url)?.groupValues?.get(1)
            val videoId = Regex("[?&]v=([a-zA-Z0-9_-]{11})").find(url)?.groupValues?.get(1)
                ?: Regex("youtu\\.be/([a-zA-Z0-9_-]{11})").find(url)?.groupValues?.get(1)
            return when {
                !videoId.isNullOrBlank() -> DetectedUrl.YouTubeMusicTrack(videoId, url)
                !listId.isNullOrBlank() -> DetectedUrl.YouTubeMusicPlaylist(listId, url)
                else -> null
            }
        }

        if (lower.endsWith(".m3u") || lower.endsWith(".m3u8") || lower.endsWith(".pls") ||
            lower.endsWith(".asx") || lower.endsWith(".xspf") ||
            lower.endsWith(".aac") || lower.endsWith(".ogg") ||
            lower.contains(":8000") || lower.contains("stream") || lower.contains("icecast") || lower.contains("shoutcast")
        ) {
            return DetectedUrl.RadioPlaylistOrStream(url)
        }

        if ("librivox.org" in lower) {
            return DetectedUrl.LibriVoxBook(url)
        }

        return DetectedUrl.PodcastRssFeed(url)
    }
}
