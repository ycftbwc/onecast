package com.onecast.app.ui

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.onecast.app.OneCastApplication
import com.onecast.app.core.model.AppThemeMode
import com.onecast.app.core.model.ArtistDetail
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.AudioQuality
import com.onecast.app.core.model.AudioSettings
import com.onecast.app.core.model.Bookmark
import com.onecast.app.core.model.Chapter
import com.onecast.app.core.model.CollectionDetail
import com.onecast.app.core.model.CollectionItem
import com.onecast.app.core.model.DownloadRecord
import com.onecast.app.core.model.HistoryEntry
import com.onecast.app.core.model.ListeningStats
import com.onecast.app.core.model.LyricsResult
import com.onecast.app.core.model.MediaType
import com.onecast.app.core.model.PlaylistTapAction
import com.onecast.app.core.model.SearchResults
import com.onecast.app.core.model.StartTabOption
import com.onecast.app.core.model.TranscriptCue
import com.onecast.app.core.util.DiagnosticLog
import com.onecast.app.data.source.music.LinkSanitizer
import com.onecast.app.playback.PlaybackUiState
import com.onecast.app.playback.SleepTimerState
import com.onecast.app.ui.components.formatDuration
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class HomeUiState(
    val pinnedItems: List<AudioItem> = emptyList(),
    val continueListening: List<AudioItem> = emptyList(),
    val recentItems: List<AudioItem> = emptyList(),
    val likedItems: List<AudioItem> = emptyList(),
)

@Immutable
data class DirectoryState(
    val selectedCategoryLabel: String = "",
    val radioStations: List<AudioItem> = emptyList(),
    val collections: List<CollectionItem> = emptyList(),
    val isLoading: Boolean = false,
)

@OptIn(FlowPreview::class)
class OneCastViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as OneCastApplication).container
    private val repo = container.repository
    val settingsRepo = container.settingsRepository
    val player = container.playerController
    val downloads = container.downloadRepository

    val playbackState: StateFlow<PlaybackUiState> = player.state
    val sleepTimerState: StateFlow<SleepTimerState> = container.sleepTimerController.state

    val settings: StateFlow<AudioSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AudioSettings())

    val likedItems: StateFlow<List<AudioItem>> = repo.likedItemsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val pinnedItems: StateFlow<List<AudioItem>> = repo.pinnedItemsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val recentItems: StateFlow<List<AudioItem>> = repo.recentItemsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val savedStations: StateFlow<List<AudioItem>> = repo.savedStationsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val downloadedItems: StateFlow<List<AudioItem>> = repo.downloadedItemsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val recordings: StateFlow<List<AudioItem>> = repo.recordingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val localAudio: StateFlow<List<AudioItem>> = repo.localAudioFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val inProgressItems: StateFlow<List<AudioItem>> = repo.inProgressFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val subscribedCollections: StateFlow<List<CollectionItem>> = repo.subscribedCollectionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val downloadRecords: StateFlow<List<DownloadRecord>> = downloads.downloadsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val history: StateFlow<List<HistoryEntry>> = repo.historyFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val stats: StateFlow<ListeningStats> = repo.statsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ListeningStats())

    // Strictly user-curated Home state — zero unsolicited or hardcoded recommendations
    val homeState: StateFlow<HomeUiState> = combine(
        pinnedItems,
        inProgressItems,
        recentItems,
        likedItems,
    ) { pinned, inProgress, recent, liked ->
        HomeUiState(
            pinnedItems = pinned,
            continueListening = inProgress,
            recentItems = recent,
            likedItems = liked,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResults = MutableStateFlow(SearchResults())
    val searchResults: StateFlow<SearchResults> = _searchResults.asStateFlow()

    private val _directoryState = MutableStateFlow(DirectoryState())
    val directoryState: StateFlow<DirectoryState> = _directoryState.asStateFlow()

    private val _activeCollection = MutableStateFlow<CollectionDetail?>(null)
    val activeCollection: StateFlow<CollectionDetail?> = _activeCollection.asStateFlow()

    private val _isCollectionLoading = MutableStateFlow(false)
    val isCollectionLoading: StateFlow<Boolean> = _isCollectionLoading.asStateFlow()

    private val _activeArtist = MutableStateFlow<ArtistDetail?>(null)
    val activeArtist: StateFlow<ArtistDetail?> = _activeArtist.asStateFlow()

    private val _isArtistLoading = MutableStateFlow(false)
    val isArtistLoading: StateFlow<Boolean> = _isArtistLoading.asStateFlow()

    private val _lyrics = MutableStateFlow<LyricsResult?>(null)
    val lyrics: StateFlow<LyricsResult?> = _lyrics.asStateFlow()

    private val _isLyricsLoading = MutableStateFlow(false)
    val isLyricsLoading: StateFlow<Boolean> = _isLyricsLoading.asStateFlow()

    private var companionJob: Job? = null
    private var loadedCompanionItemId: String? = null
    private val excludedLyricsProviders = mutableSetOf<String>()

    private val _chapters = MutableStateFlow<List<Chapter>>(emptyList())
    val chapters: StateFlow<List<Chapter>> = _chapters.asStateFlow()

    private val _transcript = MutableStateFlow<List<TranscriptCue>>(emptyList())
    val transcript: StateFlow<List<TranscriptCue>> = _transcript.asStateFlow()

    private val _bookmarks = MutableStateFlow<List<Bookmark>>(emptyList())
    val bookmarks: StateFlow<List<Bookmark>> = _bookmarks.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _streamCacheUsedBytes = MutableStateFlow(0L)
    val streamCacheUsedBytes: StateFlow<Long> = _streamCacheUsedBytes.asStateFlow()

    private val _downloadCacheUsedBytes = MutableStateFlow(0L)
    val downloadCacheUsedBytes: StateFlow<Long> = _downloadCacheUsedBytes.asStateFlow()

    init {
        refreshCacheSizes()
        observeSearch()
        observePlaybackErrorsAndSmartDownloads()
    }

    private fun observeSearch() {
        viewModelScope.launch {
            _searchQuery
                .debounce(350L)
                .distinctUntilChanged()
                .collectLatest { q ->
                    if (q.isBlank()) {
                        _searchResults.value = SearchResults()
                    } else {
                        _searchResults.value = _searchResults.value.copy(query = q, isLoading = true)
                        _searchResults.value = repo.searchAll(q)
                    }
                }
        }
    }

    private fun observePlaybackErrorsAndSmartDownloads() {
        viewModelScope.launch {
            var lastItemId: String? = null
            playbackState.collect { st ->
                val err = st.errorMessage
                if (!err.isNullOrBlank()) {
                    _snackbarMessage.value = err
                    player.clearError()
                }
                val item = st.currentItem
                if (item != null && item.id != lastItemId) {
                    lastItemId = item.id
                    loadCompanionMetadata(item)
                    if (settings.value.smartDownloadsEnabled) {
                        val candidates = repo.getSmartDownloadCandidates(settings.value.smartDownloadsLimit)
                        if (candidates.isNotEmpty()) {
                            downloads.enqueueBatch(candidates.take(3), settings.value.downloadWifiOnly)
                        }
                    }
                }
            }
        }
    }

    fun loadCompanionMetadata(item: AudioItem, force: Boolean = false) {
        if (!force && loadedCompanionItemId == item.id && companionJob != null) return
        loadedCompanionItemId = item.id
        excludedLyricsProviders.clear()
        companionJob?.cancel()
        companionJob = viewModelScope.launch {
            _lyrics.value = null
            _chapters.value = emptyList()
            _transcript.value = emptyList()
            val needsLyrics = item.mediaType == MediaType.MUSIC || item.mediaType == MediaType.LOCAL
            _isLyricsLoading.value = needsLyrics
            launch { repo.observeBookmarks(item.id).collect { _bookmarks.value = it } }
            if (needsLyrics) {
                _lyrics.value = repo.getLyricsForTrack(effectiveItemForLyrics(item))
                _isLyricsLoading.value = false
            }
            if (item.chaptersUrl != null) {
                _chapters.value = repo.getChaptersForItem(item)
            }
            if (item.transcriptUrl != null) {
                _transcript.value = repo.getTranscriptForItem(item)
            }
        }
    }

    private fun effectiveItemForLyrics(item: AudioItem): AudioItem {
        val dur = item.durationMs.takeIf { it > 0L } ?: playbackState.value.durationMs.coerceAtLeast(0L)
        return if (dur != item.durationMs) item.copy(durationMs = dur) else item
    }

    fun retryLyrics() {
        val item = playbackState.value.currentItem ?: return
        if (item.mediaType != MediaType.MUSIC && item.mediaType != MediaType.LOCAL) return
        excludedLyricsProviders.clear()
        viewModelScope.launch {
            _isLyricsLoading.value = true
            _lyrics.value = repo.getLyricsForTrack(effectiveItemForLyrics(item), forceRefresh = true)
            _isLyricsLoading.value = false
            if (_lyrics.value == null) {
                _snackbarMessage.value = "No matching lyrics found across providers"
            }
        }
    }

    fun tryNextLyricsSource() {
        val item = playbackState.value.currentItem ?: return
        if (item.mediaType != MediaType.MUSIC && item.mediaType != MediaType.LOCAL) return
        _lyrics.value?.source?.takeIf { it.isNotBlank() }?.let { excludedLyricsProviders.add(it) }
        val snapshot = excludedLyricsProviders.toSet()
        viewModelScope.launch {
            _isLyricsLoading.value = true
            val next = repo.getLyricsForTrack(
                effectiveItemForLyrics(item),
                forceRefresh = true,
                excludeProviders = snapshot,
            )
            _isLyricsLoading.value = false
            if (next != null) {
                _lyrics.value = next
                _snackbarMessage.value = "Switched lyrics to ${next.source}"
            } else {
                _snackbarMessage.value = "No other matching lyrics source found"
            }
        }
    }

    fun browseDirectory(kind: String, filterLabel: String) {
        viewModelScope.launch {
            _directoryState.value = DirectoryState(selectedCategoryLabel = filterLabel, isLoading = true)
            when (kind) {
                "radio" -> {
                    val stations = repo.queryRadioDirectoryByTag(filterLabel)
                    _directoryState.value = DirectoryState(
                        selectedCategoryLabel = "Radio · $filterLabel",
                        radioStations = stations,
                        isLoading = false,
                    )
                }
                "books" -> {
                    val books = repo.queryAudiobookDirectoryByGenre(filterLabel)
                    _directoryState.value = DirectoryState(
                        selectedCategoryLabel = "Audiobooks · $filterLabel",
                        collections = books,
                        isLoading = false,
                    )
                }
                "podcasts" -> {
                    val shows = repo.queryPodcastDirectory(filterLabel)
                    _directoryState.value = DirectoryState(
                        selectedCategoryLabel = "Podcasts · $filterLabel",
                        collections = shows,
                        isLoading = false,
                    )
                }
            }
        }
    }

    fun onSearchQueryChanged(q: String) {
        _searchQuery.value = q
    }

    fun openCollection(collection: CollectionItem) {
        viewModelScope.launch {
            _isCollectionLoading.value = true
            _activeCollection.value = CollectionDetail(collection = collection)
            val detail = repo.loadCollectionDetail(collection)
            _activeCollection.value = detail
            _isCollectionLoading.value = false
        }
    }

    fun openArtist(artistName: String, artistId: String = "") {
        viewModelScope.launch {
            _isArtistLoading.value = true
            _activeArtist.value = ArtistDetail(
                id = artistId.ifBlank { "artist_${artistName.hashCode()}" },
                name = artistName.ifBlank { "Artist" },
            )
            val detail = repo.loadArtistDetail(artistName, artistId)
            _activeArtist.value = detail
            _isArtistLoading.value = false
        }
    }

    fun playItem(item: AudioItem, queue: List<AudioItem> = listOf(item)) {
        player.playItem(item, queue)
    }

    suspend fun getItemById(itemId: String): AudioItem? = repo.getItemById(itemId)

    fun playItemById(itemId: String) {
        viewModelScope.launch {
            val found = repo.getItemById(itemId)
            if (found != null) {
                playItem(found)
            } else {
                _snackbarMessage.value = "Item not available for playback"
            }
        }
    }

    fun playHistoryEntry(entry: HistoryEntry) {
        viewModelScope.launch {
            val found = repo.getItemById(entry.itemId)
            if (found != null) {
                playItem(found)
            } else {
                _snackbarMessage.value = "Playback link unavailable for '${entry.title}'"
            }
        }
    }

    fun handleCollectionTrackTap(item: AudioItem, collectionTracks: List<AudioItem>) {
        when (settings.value.playlistTapAction) {
            PlaylistTapAction.PLAY_COLLECTION -> playItem(item, collectionTracks)
            PlaylistTapAction.PLAY_SINGLE -> playItem(item, listOf(item))
            PlaylistTapAction.ADD_TO_QUEUE -> {
                player.addToQueueEnd(item)
                _snackbarMessage.value = "Added '${item.title}' to queue"
            }
        }
    }

    fun toggleLike(item: AudioItem) {
        viewModelScope.launch {
            val liked = repo.toggleLike(item)
            player.updateItemFlags(item.id, isLiked = liked)
            _snackbarMessage.value = if (liked) "Saved to Liked" else "Removed from Liked"
        }
    }

    fun togglePin(item: AudioItem) {
        viewModelScope.launch {
            val pinned = repo.togglePin(item)
            player.updateItemFlags(item.id, isPinned = pinned)
            _snackbarMessage.value = if (pinned) "Pinned to Home" else "Unpinned from Home"
        }
    }

    fun toggleSubscribe(collection: CollectionItem) {
        viewModelScope.launch {
            val sub = repo.toggleSubscribe(collection)
            _activeCollection.value = _activeCollection.value?.let {
                if (it.collection.id == collection.id) it.copy(collection = it.collection.copy(isSubscribed = sub)) else it
            }
            _snackbarMessage.value = if (sub) "Saved ${collection.title}" else "Removed"
        }
    }

    fun createPlaylist(title: String, tags: String = "") {
        viewModelScope.launch {
            repo.createPlaylist(title, tags)
            _snackbarMessage.value = "Created playlist \"$title\""
        }
    }

    fun setPlaylistTags(collectionId: String, tags: String) {
        viewModelScope.launch {
            repo.setPlaylistTags(collectionId, tags)
            _snackbarMessage.value = "Updated playlist tags"
        }
    }

    fun addToPlaylist(playlistId: String, item: AudioItem) {
        viewModelScope.launch {
            repo.addToPlaylist(playlistId, item)
            _snackbarMessage.value = "Added to playlist"
        }
    }

    fun downloadItem(item: AudioItem) {
        downloads.enqueueDownload(item, settings.value.downloadWifiOnly)
        _snackbarMessage.value = "Downloading ${item.title}"
    }

    fun downloadCollectionAll(detail: CollectionDetail) {
        downloads.enqueueBatch(detail.items, settings.value.downloadWifiOnly)
        _snackbarMessage.value = "Queued ${detail.items.size} items for offline download"
    }

    fun addSmartUrl(url: String) {
        viewModelScope.launch {
            val res = repo.addBySmartUrl(url)
            _snackbarMessage.value = res.getOrElse { it.message ?: "Failed to add URL" }
        }
    }

    fun addBookmark(item: AudioItem, positionMs: Long, note: String) {
        viewModelScope.launch {
            repo.addBookmark(item, positionMs, note)
            _snackbarMessage.value = "Bookmark saved at ${formatDuration(positionMs)}"
        }
    }

    fun deleteBookmark(id: String) {
        viewModelScope.launch { repo.deleteBookmark(id) }
    }

    fun rescanLocalFolders() {
        viewModelScope.launch {
            val count = repo.rescanLocalAudio(settings.value.localFolderUris)
            _snackbarMessage.value = "Indexed $count local audio files"
        }
    }

    fun addLocalFolderUri(uriString: String) {
        viewModelScope.launch {
            settingsRepo.addLocalFolder(uriString)
            rescanLocalFolders()
        }
    }

    fun importOpml(xml: String) {
        viewModelScope.launch {
            val count = repo.importOpml(xml)
            _snackbarMessage.value = "Imported $count podcast feeds"
        }
    }

    suspend fun exportOpml(): String = repo.exportOpmlString()

    fun refreshCacheSizes() {
        viewModelScope.launch {
            repo.syncFullyCachedAsDownloads()
            _streamCacheUsedBytes.value = repo.cacheManager.getStreamingCacheUsedBytes()
            _downloadCacheUsedBytes.value = repo.cacheManager.getDownloadCacheUsedBytes()
        }
    }

    fun clearStreamingCache() {
        viewModelScope.launch {
            repo.clearStreamCacheAndUpdateFlags()
            _streamCacheUsedBytes.value = repo.cacheManager.getStreamingCacheUsedBytes()
            _downloadCacheUsedBytes.value = repo.cacheManager.getDownloadCacheUsedBytes()
            _snackbarMessage.value = "Cleared streaming cache"
        }
    }

    fun startSleepTimer(minutes: Int) {
        container.sleepTimerController.startCountdown(minutes, settings.value.shakeToExtendSleep)
    }

    fun startSleepEndOfTrack() {
        container.sleepTimerController.startEndOfTrack()
    }

    fun cancelSleepTimer() {
        container.sleepTimerController.cancel()
    }

    fun sanitizeShareUrl(rawUrl: String): String = LinkSanitizer.clean(rawUrl)

    fun getDiagnosticDump(): String = DiagnosticLog.dump()

    private inline fun launchSetting(
        crossinline effectsUpdate: (AudioSettings) -> AudioSettings = { it },
        crossinline repoCall: suspend com.onecast.app.core.datastore.SettingsRepository.() -> Unit,
    ) {
        viewModelScope.launch {
            settingsRepo.repoCall()
            val updated = effectsUpdate(settings.value)
            if (updated !== settings.value) container.effectsController.applySettings(updated)
        }
    }

    fun setWifiQuality(q: AudioQuality) = launchSetting { setWifiQuality(q) }
    fun setCellularQuality(q: AudioQuality) = launchSetting { setCellularQuality(q) }
    fun setCacheLimitBytes(bytes: Long) = launchSetting { setCacheLimitBytes(bytes) }
    fun setDownloadWifiOnly(v: Boolean) = launchSetting { setDownloadWifiOnly(v) }
    fun setLoudnessNorm(v: Boolean) = launchSetting({ it.copy(loudnessNormalization = v) }) { setLoudnessNormalization(v) }
    fun setDisableDrc(v: Boolean) = launchSetting({ it.copy(disableDrcAudio = v) }) { setDisableDrcAudio(v) }
    fun setLoudnessGain(mb: Int) = launchSetting({ it.copy(loudnessGainMb = mb) }) { setLoudnessGain(mb) }
    fun setSkipSilence(v: Boolean) = launchSetting { setSkipSilence(v) }
    fun setAutoplay(v: Boolean) = launchSetting { setAutoplay(v) }
    fun setNoAutomaticMix(v: Boolean) = launchSetting { setNoAutomaticMix(v) }
    fun setCrossfadeSeconds(s: Int) = launchSetting { setCrossfadeSeconds(s) }
    fun setRememberRepeat(v: Boolean) = launchSetting { setRememberRepeat(v) }
    fun setRememberShuffle(v: Boolean) = launchSetting { setRememberShuffle(v) }
    fun setPauseWhenMuted(v: Boolean) = launchSetting { setPauseWhenMuted(v) }
    fun setDisableDucking(v: Boolean) = launchSetting { setDisableAudioDucking(v) }
    fun setShowMiniPrevNext(v: Boolean) = launchSetting { setShowMiniPlayerPrevNext(v) }
    fun setSwipeDismissMini(v: Boolean) = launchSetting { setSwipeDownToDismissMiniPlayer(v) }
    fun setDisableSwipeTrack(v: Boolean) = launchSetting { setDisableSwipeToChangeTrack(v) }
    fun setSponsorBlock(v: Boolean) = launchSetting { setSponsorBlockEnabled(v) }
    fun setSmartDownloads(v: Boolean) = launchSetting { setSmartDownloadsEnabled(v) }
    fun setForcePortrait(v: Boolean) = launchSetting { setForcePortrait(v) }
    fun setAlwaysFullscreen(v: Boolean) = launchSetting { setAlwaysFullscreen(v) }
    fun setKeepScreenLyrics(v: Boolean) = launchSetting { setKeepScreenOnLyrics(v) }
    fun setStartTab(tab: StartTabOption) = launchSetting { setStartTab(tab) }
    fun setPlaylistTapAction(action: PlaylistTapAction) = launchSetting { setPlaylistTapAction(action) }
    fun setListenBrainzToken(token: String) = launchSetting { setListenBrainzToken(token) }
    fun setThemeMode(m: AppThemeMode) = launchSetting { setThemeMode(m) }
    fun setShakeToExtendSleep(v: Boolean) = launchSetting { setShakeToExtendSleep(v) }
    fun setPodcastAutoDownload(v: Boolean) = launchSetting { setPodcastAutoDownload(v) }
    fun setEqEnabled(v: Boolean) = launchSetting({ it.copy(eqEnabled = v) }) { setEqEnabled(v) }
    fun setEqPreset(idx: Int, bands: List<Int>) = launchSetting({ it.copy(eqPresetIndex = idx, eqBandLevels = bands) }) { setEqPresetAndBands(idx, bands) }
    fun setEqBand(bandIdx: Int, valueMb: Int) {
        val next = settings.value.eqBandLevels.toMutableList()
        if (bandIdx in next.indices) next[bandIdx] = valueMb
        launchSetting({ it.copy(eqPresetIndex = -1, eqBandLevels = next) }) { setEqPresetAndBands(-1, next) }
    }
    fun setBassBoost(strength: Int) = launchSetting({ it.copy(bassBoostStrength = strength) }) { setBassBoost(strength) }
    fun setVirtualizer(strength: Int) = launchSetting({ it.copy(virtualizerStrength = strength) }) { setVirtualizer(strength) }

    fun handleIncomingUri(rawUri: String, titleHint: String = "Opened Audio") {
        viewModelScope.launch {
            if (rawUri.startsWith("content://") || rawUri.startsWith("file://")) {
                val item = AudioItem(
                    id = "intent_${rawUri.hashCode()}",
                    mediaType = MediaType.LOCAL,
                    title = titleHint,
                    subtitle = "External Audio",
                    streamUrl = rawUri,
                    isDownloaded = true,
                )
                playItem(item)
            } else {
                addSmartUrl(rawUri)
            }
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }
}
