package com.onecast.app.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.runtime.Immutable
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import com.onecast.app.core.cache.MediaCacheManager
import com.onecast.app.core.datastore.SettingsRepository
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.MediaType
import com.onecast.app.core.model.SponsorSegment
import com.onecast.app.core.util.DiagnosticLog
import com.onecast.app.data.repository.UnifiedRepository
import com.onecast.app.data.source.music.SponsorBlockParser
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Immutable
data class PlaybackUiState(
    val currentItem: AudioItem? = null,
    val queue: ImmutableList<AudioItem> = persistentListOf(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1.0f,
    val pitch: Float = 1.0f,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val icyTitle: String = "",
    val icyBitrateKbps: Int = 0,
    val sleepTimerRemainingMs: Long = 0L,
    val sleepEndOfTrack: Boolean = false,
    val isRecordingRadio: Boolean = false,
    val recordingElapsedMs: Long = 0L,
    val sponsorSegments: ImmutableList<SponsorSegment> = persistentListOf(),
    val likeCountText: String = "",
    val errorMessage: String? = null,
)

@OptIn(UnstableApi::class)
class PlayerController(
    private val context: Context,
    private val repository: UnifiedRepository,
    private val settingsRepository: SettingsRepository,
    val sleepTimerController: SleepTimerController,
    val effectsController: AudioEffectsController,
    private val radioRecorder: com.onecast.app.data.source.radio.RadioRecorder,
    private val cacheManager: MediaCacheManager,
    private val dataSourceFactory: SmartRoutingDataSourceFactory,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null
    private var pendingAction: ((MediaController) -> Unit)? = null
    private var progressJob: Job? = null
    private var radioReconnectJob: Job? = null
    private var radioStableJob: Job? = null
    private var radioReconnectAttempts: Int = 0
    private var ytRetryCount: Int = 0
    private var lastKnownPositionMs: Long = 0L
    private var scrobbledTrackId: String? = null

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val itemRegistry = linkedMapOf<String, AudioItem>()

    init {
        dataSourceFactory.onYtMetadataResolved = { videoId, author, channelId, durMs ->
            scope.launch {
                patchResolvedMetadata("yt_$videoId", author, channelId, durMs)
            }
        }
        connectService()
        observeSleepAndRecording()
        restoreSavedQueue()
    }

    private fun isGenericArtist(name: String): Boolean {
        val lower = name.trim().lowercase()
        return lower.isBlank() || lower == "unknown artist" || lower == "youtube music" || lower == "music"
    }

    private fun patchResolvedMetadata(itemId: String, author: String, channelId: String, durationMs: Long) {
        fun AudioItem.withPatched(): AudioItem {
            val nextArtist = if (isGenericArtist(artistOrAuthor) && author.isNotBlank()) author else artistOrAuthor
            val nextArtistId = artistId.ifBlank { channelId }
            val nextDur = if (this.durationMs <= 0L && durationMs > 0L) durationMs else this.durationMs
            val nextSub = if (isGenericArtist(artistOrAuthor) && author.isNotBlank()) author else subtitle
            return copy(
                artistOrAuthor = nextArtist,
                artistId = nextArtistId,
                durationMs = nextDur,
                subtitle = nextSub,
            )
        }

        itemRegistry[itemId]?.let { existing ->
            val updated = existing.withPatched()
            if (updated != existing) {
                itemRegistry[itemId] = updated
                scope.launch(Dispatchers.IO) { repository.saveAudioItem(updated) }
            }
        }
        val cur = _state.value.currentItem
        val updatedCur = if (cur?.id == itemId) cur.withPatched() else cur
        val updatedQueue = _state.value.queue.map {
            if (it.id == itemId) it.withPatched() else it
        }.toImmutableList()
        if (updatedCur != cur || updatedQueue != _state.value.queue) {
            _state.value = _state.value.copy(currentItem = updatedCur, queue = updatedQueue)
        }
    }

    private fun connectService() {
        val token = SessionToken(context, ComponentName(context, OneCastPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                runCatching {
                    val mc = future.get()
                    controller = mc
                    attachControllerListener(mc)
                    pendingAction?.invoke(mc)
                    pendingAction = null
                }
            },
            MoreExecutors.directExecutor(),
        )
    }

    private fun attachControllerListener(mc: MediaController) {
        mc.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.value = _state.value.copy(isPlaying = isPlaying)
                if (isPlaying) startProgressTicker() else stopProgressTicker()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _state.value = _state.value.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = mc.duration.coerceAtLeast(0L),
                )
                val cur = _state.value.currentItem
                if (playbackState == Player.STATE_READY) {
                    if (cur?.id?.startsWith("yt_") == true) {
                        ytRetryCount = 0
                    }
                    if (cur?.isLive == true) {
                        radioStableJob?.cancel()
                        radioStableJob = scope.launch {
                            delay(10_000L)
                            radioReconnectAttempts = 0
                        }
                    }
                } else if (playbackState == Player.STATE_ENDED && cur?.isLive == true && mc.playWhenReady) {
                    scheduleLiveRadioReconnect(cur)
                }
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                _state.value = _state.value.copy(shuffleEnabled = shuffleModeEnabled)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                _state.value = _state.value.copy(repeatMode = repeatMode)
            }

            override fun onPlayerError(error: PlaybackException) {
                val cur = _state.value.currentItem
                DiagnosticLog.log("Player", "Error on ${cur?.id}: ${error.errorCodeName} - ${error.message}")
                if (cur != null && cur.isLive) {
                    if (radioReconnectAttempts < 5) {
                        scheduleLiveRadioReconnect(cur)
                        return
                    }
                }
                if (cur != null && cur.id.startsWith("yt_") && ytRetryCount < 2) {
                    ytRetryCount++
                    val attempt = ytRetryCount
                    val resumeFromMs = lastKnownPositionMs.coerceAtLeast(0L)
                    DiagnosticLog.log("Player", "Retrying YT track ${cur.id} (attempt #$attempt at ${resumeFromMs}ms)")
                    cacheManager.removeFromStreamingCache(MediaCacheManager.cacheKeyFor(cur))
                    if (attempt == 1) {
                        repository.innerTube.invalidateStream(cur.id)
                    } else {
                        repository.innerTube.invalidateAllStreams()
                        repository.innerTube.invalidateVisitorData()
                    }
                    val queueSnapshot = _state.value.queue.ifEmpty { listOf(cur) }
                    val idx = queueSnapshot.indexOfFirst { it.id == cur.id }.coerceAtLeast(0)
                    mc.setMediaItems(queueSnapshot.map { it.toMediaItem() }, idx, resumeFromMs)
                    mc.prepare()
                    mc.play()
                } else {
                    _state.value = _state.value.copy(
                        isBuffering = false,
                        errorMessage = error.localizedMessage ?: "Playback failed (${error.errorCodeName})",
                    )
                }
            }
        })
    }

    private fun scheduleLiveRadioReconnect(item: AudioItem) {
        if (radioReconnectAttempts >= 5) {
            _state.value = _state.value.copy(
                isBuffering = false,
                errorMessage = "Radio stream disconnected after multiple attempts",
            )
            return
        }
        radioStableJob?.cancel()
        radioReconnectJob?.cancel()
        radioReconnectAttempts++
        val attempt = radioReconnectAttempts
        val delayMs = (1500L * attempt).coerceAtMost(6000L)
        DiagnosticLog.log("Radio", "Stream interrupted on ${item.title}; reconnecting (#$attempt in ${delayMs}ms)")
        _state.value = _state.value.copy(isBuffering = true)
        radioReconnectJob = scope.launch {
            delay(delayMs)
            val current = _state.value.currentItem
            if (current?.id == item.id) {
                withController { mc ->
                    dataSourceFactory.isCurrentPlaybackLive = true
                    mc.setMediaItem(current.toMediaItem())
                    mc.prepare()
                    mc.play()
                }
            }
        }
    }

    private fun observeSleepAndRecording() {
        scope.launch {
            sleepTimerController.state.collect { st ->
                _state.value = _state.value.copy(
                    sleepTimerRemainingMs = st.remainingMs,
                    sleepEndOfTrack = st.endOfTrackMode,
                )
            }
        }
        scope.launch {
            radioRecorder.status.collect { rec ->
                _state.value = _state.value.copy(
                    isRecordingRadio = rec.isRecording,
                    recordingElapsedMs = rec.elapsedMs,
                    icyTitle = if (rec.icyTrackTitle.isNotBlank()) rec.icyTrackTitle else _state.value.icyTitle,
                )
            }
        }
    }

    private fun restoreSavedQueue() {
        scope.launch {
            val saved = repository.getQueueOnce()
            if (saved.isNotEmpty()) {
                saved.forEach { itemRegistry[it.id] = it }
                _state.value = _state.value.copy(
                    queue = saved.toImmutableList(),
                    currentItem = _state.value.currentItem ?: saved.first(),
                    currentIndex = if (_state.value.currentIndex >= 0) _state.value.currentIndex else 0,
                )
            }
        }
    }

    fun playItem(item: AudioItem, queue: List<AudioItem> = listOf(item)) {
        radioReconnectJob?.cancel()
        radioStableJob?.cancel()
        radioReconnectAttempts = 0
        ytRetryCount = 0
        lastKnownPositionMs = 0L
        scrobbledTrackId = null

        scope.launch {
            val settings = settingsRepository.settingsFlow.first()
            val savedItem = repository.getItemById(item.id)
            var effectiveItem = if (savedItem != null) {
                item.copy(
                    artistId = item.artistId.ifBlank { savedItem.artistId },
                    isLiked = item.isLiked || savedItem.isLiked,
                    isPinned = item.isPinned || savedItem.isPinned,
                    isDownloaded = item.isDownloaded || savedItem.isDownloaded,
                    localFilePath = item.localFilePath ?: savedItem.localFilePath,
                )
            } else {
                item
            }

            if (effectiveItem.isLive) {
                val lowerUrl = effectiveItem.streamUrl.lowercase()
                if (lowerUrl.endsWith(".m3u") || lowerUrl.endsWith(".pls") || lowerUrl.endsWith(".asx") || lowerUrl.endsWith(".xspf")) {
                    val resolved = repository.radioClient.resolvePlaylistUrl(effectiveItem.streamUrl, effectiveItem.title)
                    if (resolved != null && resolved.streamUrl.isNotBlank()) {
                        effectiveItem = effectiveItem.copy(streamUrl = resolved.streamUrl)
                    }
                }
            }

            val rawQueue = if (queue.any { it.id == effectiveItem.id }) {
                queue.map { if (it.id == effectiveItem.id) effectiveItem else it }
            } else {
                listOf(effectiveItem) + queue
            }
            rawQueue.forEach { itemRegistry[it.id] = it }
            val startIndex = rawQueue.indexOfFirst { it.id == effectiveItem.id }.coerceAtLeast(0)

            val resumeMs = if (effectiveItem.isResumeSupported) {
                val raw = maxOf(effectiveItem.positionMs, savedItem?.positionMs ?: 0L)
                (raw - settings.autoRewindOnResumeSeconds * 1000L).coerceAtLeast(0L)
            } else {
                0L
            }

            val targetSpeed = when (effectiveItem.mediaType) {
                MediaType.PODCAST -> settings.defaultPodcastSpeed
                MediaType.AUDIOBOOK -> settings.defaultAudiobookSpeed
                MediaType.RADIO -> 1.0f
                else -> settings.defaultMusicSpeed
            }
            val targetPitch = if (effectiveItem.mediaType == MediaType.RADIO) 1.0f else settings.playbackPitch

            dataSourceFactory.isCurrentPlaybackLive = effectiveItem.isLive

            _state.value = _state.value.copy(
                currentItem = effectiveItem,
                queue = rawQueue.toImmutableList(),
                currentIndex = startIndex,
                icyTitle = "",
                icyBitrateKbps = effectiveItem.bitrateKbps,
                speed = targetSpeed,
                pitch = targetPitch,
                sponsorSegments = persistentListOf(),
                likeCountText = "",
                errorMessage = null,
            )

            loadTrackEnhancements(effectiveItem)
            repository.saveQueue(rawQueue, startIndex)
            repository.recordListening(effectiveItem, effectiveItem.durationMs.coerceAtMost(120_000L))
            if (effectiveItem.mediaType == MediaType.RADIO) {
                val uuid = effectiveItem.id.removePrefix("radio_")
                if (uuid.length > 10) {
                    launch(Dispatchers.IO) { repository.radioClient.notifyStationClick(uuid) }
                }
            }

            withController { mc ->
                val mediaItems = rawQueue.map { it.toMediaItem() }
                if (settings.rememberRepeatMode) mc.repeatMode = settings.savedRepeatMode
                if (settings.rememberShuffleState) mc.shuffleModeEnabled = settings.savedShuffleEnabled
                mc.volume = 1f
                mc.setMediaItems(mediaItems, startIndex, resumeMs)
                mc.playbackParameters = PlaybackParameters(targetSpeed, targetPitch)
                mc.prepare()
                mc.play()
            }
        }
    }

    fun updateItemFlags(
        itemId: String,
        isLiked: Boolean? = null,
        isPinned: Boolean? = null,
        isDownloaded: Boolean? = null,
    ) {
        fun AudioItem.applyFlags(): AudioItem = copy(
            isLiked = isLiked ?: this.isLiked,
            isPinned = isPinned ?: this.isPinned,
            isDownloaded = isDownloaded ?: this.isDownloaded,
        )

        itemRegistry[itemId]?.let { itemRegistry[itemId] = it.applyFlags() }
        val updatedQueue = _state.value.queue.map {
            if (it.id == itemId) it.applyFlags() else it
        }.toImmutableList()
        val updatedCurrent = _state.value.currentItem?.let {
            if (it.id == itemId) it.applyFlags() else it
        }
        _state.value = _state.value.copy(currentItem = updatedCurrent, queue = updatedQueue)
    }

    private fun loadTrackEnhancements(item: AudioItem) {
        if (!item.id.startsWith("yt_")) return
        scope.launch {
            val settings = settingsRepository.settingsFlow.first()
            if (settings.sponsorBlockEnabled) {
                val segs = repository.sponsorBlock.getSegments(item.id)
                if (_state.value.currentItem?.id == item.id) {
                    _state.value = _state.value.copy(sponsorSegments = segs.toImmutableList())
                }
            }
            val likes = repository.innerTube.fetchLikeCountText(item.id)
            if (likes.isNotBlank() && _state.value.currentItem?.id == item.id) {
                _state.value = _state.value.copy(likeCountText = likes)
            }
        }
    }

    fun dismissMiniPlayer() {
        radioReconnectJob?.cancel()
        radioStableJob?.cancel()
        dataSourceFactory.isCurrentPlaybackLive = false
        withController { mc ->
            mc.stop()
            mc.clearMediaItems()
        }
        radioRecorder.stopRecording()
        stopProgressTicker()
        _state.value = PlaybackUiState()
        scope.launch { repository.saveQueue(emptyList(), -1) }
    }

    fun addToQueueNext(item: AudioItem) {
        itemRegistry[item.id] = item
        val current = _state.value.queue.toMutableList()
        val insertIdx = (_state.value.currentIndex + 1).coerceIn(0, current.size)
        current.add(insertIdx, item)
        _state.value = _state.value.copy(queue = current.toImmutableList())
        withController { mc -> mc.addMediaItem(insertIdx, item.toMediaItem()) }
        scope.launch { repository.saveQueue(current, _state.value.currentIndex) }
    }

    fun addToQueueEnd(item: AudioItem) {
        itemRegistry[item.id] = item
        val current = _state.value.queue.toMutableList()
        current.add(item)
        _state.value = _state.value.copy(queue = current.toImmutableList())
        withController { mc -> mc.addMediaItem(item.toMediaItem()) }
        scope.launch { repository.saveQueue(current, _state.value.currentIndex) }
    }

    fun removeFromQueue(index: Int) {
        val current = _state.value.queue.toMutableList()
        if (index !in current.indices) return
        current.removeAt(index)
        val newIdx = when {
            current.isEmpty() -> -1
            index < _state.value.currentIndex -> _state.value.currentIndex - 1
            else -> _state.value.currentIndex.coerceAtMost(current.lastIndex)
        }
        _state.value = _state.value.copy(queue = current.toImmutableList(), currentIndex = newIdx)
        withController { mc -> if (index < mc.mediaItemCount) mc.removeMediaItem(index) }
        scope.launch { repository.saveQueue(current, newIdx) }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val current = _state.value.queue.toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val moved = current.removeAt(fromIndex)
        current.add(toIndex, moved)
        _state.value = _state.value.copy(queue = current.toImmutableList())
        withController { mc -> mc.moveMediaItem(fromIndex, toIndex) }
        scope.launch { repository.saveQueue(current, _state.value.currentIndex) }
    }

    fun togglePlayPause() = withController { mc ->
        if (mc.isPlaying) {
            radioReconnectJob?.cancel()
            mc.pause()
        } else {
            if (mc.mediaItemCount == 0 && _state.value.currentItem != null) {
                playItem(_state.value.currentItem!!, _state.value.queue)
            } else {
                mc.play()
            }
        }
    }

    fun skipNext() = withController { mc ->
        if (mc.hasNextMediaItem()) mc.seekToNextMediaItem()
    }

    fun skipPrevious() = withController { mc ->
        if (mc.currentPosition > 5000L || !mc.hasPreviousMediaItem()) {
            mc.seekTo(0L)
        } else {
            mc.seekToPreviousMediaItem()
        }
    }

    fun seekTo(positionMs: Long) = withController { mc ->
        mc.seekTo(positionMs.coerceAtLeast(0L))
        _state.value = _state.value.copy(positionMs = positionMs.coerceAtLeast(0L))
    }

    fun skipBy(deltaMs: Long) = withController { mc ->
        val dur = mc.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = (mc.currentPosition + deltaMs).coerceIn(0L, dur)
        mc.seekTo(target)
        _state.value = _state.value.copy(positionMs = target)
    }

    fun setSpeedAndPitch(speed: Float = _state.value.speed, pitch: Float = _state.value.pitch) {
        val clampedSpeed = speed.coerceIn(0.25f, 3.0f)
        val clampedPitch = pitch.coerceIn(0.5f, 2.0f)
        _state.value = _state.value.copy(speed = clampedSpeed, pitch = clampedPitch)
        withController { mc -> mc.playbackParameters = PlaybackParameters(clampedSpeed, clampedPitch) }
        val activeType = _state.value.currentItem?.mediaType
        scope.launch {
            settingsRepository.setPlaybackPitch(clampedPitch)
            when (activeType) {
                MediaType.PODCAST -> settingsRepository.setPodcastSpeed(clampedSpeed)
                MediaType.AUDIOBOOK -> settingsRepository.setAudiobookSpeed(clampedSpeed)
                else -> settingsRepository.setMusicSpeed(clampedSpeed)
            }
        }
    }

    fun toggleShuffle() = withController { mc ->
        val next = !mc.shuffleModeEnabled
        mc.shuffleModeEnabled = next
        scope.launch { settingsRepository.setSavedShuffleEnabled(next) }
    }

    fun cycleRepeatMode() = withController { mc ->
        val next = when (mc.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        mc.repeatMode = next
        scope.launch { settingsRepository.setSavedRepeatMode(next) }
    }

    fun toggleRadioRecording() {
        val current = _state.value.currentItem ?: return
        if (radioRecorder.status.value.isRecording) {
            radioRecorder.stopRecording()
        } else {
            radioRecorder.startRecording(current) { recorded ->
                repository.saveAudioItem(recorded)
            }
        }
    }

    fun setPlayerVolume(volume: Float) = withController { mc ->
        mc.volume = volume.coerceIn(0f, 1f)
    }

    fun pausePlayback() = withController { mc ->
        radioReconnectJob?.cancel()
        mc.pause()
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }

    internal fun onActiveMediaItemChanged(mediaId: String?) {
        val id = mediaId ?: return
        val item = itemRegistry[id] ?: return
        val idx = _state.value.queue.indexOfFirst { it.id == id }
        scrobbledTrackId = null
        radioReconnectAttempts = 0
        dataSourceFactory.isCurrentPlaybackLive = item.isLive
        _state.value = _state.value.copy(
            currentItem = item,
            currentIndex = idx,
            icyTitle = "",
            icyBitrateKbps = item.bitrateKbps,
            sponsorSegments = persistentListOf(),
            likeCountText = "",
        )
        loadTrackEnhancements(item)
        checkAndSyncFullyCached(item)
    }

    internal fun updateIcyMetadata(title: String?, bitrateKbps: Int?) {
        _state.value = _state.value.copy(
            icyTitle = title ?: _state.value.icyTitle,
            icyBitrateKbps = bitrateKbps ?: _state.value.icyBitrateKbps,
        )
    }

    internal fun onQueueEnded() {
        val current = _state.value.currentItem ?: return
        if (current.mediaType != MediaType.MUSIC || !current.id.startsWith("yt_")) return
        scope.launch {
            val settings = settingsRepository.settingsFlow.first()
            if (!settings.autoplayEnabled || settings.noAutomaticMix) return@launch
            val radioTracks = repository.innerTube.getRadioQueue(current.id)
                .filter { t -> _state.value.queue.none { it.id == t.id } }
            if (radioTracks.isNotEmpty()) {
                radioTracks.forEach { itemRegistry[it.id] = it }
                val updatedQueue = (_state.value.queue + radioTracks).toImmutableList()
                _state.value = _state.value.copy(queue = updatedQueue)
                withController { mc ->
                    mc.addMediaItems(radioTracks.map { it.toMediaItem() })
                    if (mc.hasNextMediaItem()) {
                        mc.seekToNextMediaItem()
                        mc.play()
                    }
                }
            }
        }
    }

    private fun checkAndSyncFullyCached(cur: AudioItem) {
        if (cur.isLive || cur.isDownloaded) return
        val key = MediaCacheManager.cacheKeyFor(cur)
        scope.launch(Dispatchers.IO) {
            if (cacheManager.isFullyCached(key)) {
                repository.markCachedAsDownloaded(cur)
                scope.launch(Dispatchers.Main.immediate) {
                    updateItemFlags(cur.id, isDownloaded = true)
                }
            }
        }
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            var tickCount = 0
            while (true) {
                tickCount++
                val mc = controller
                if (mc != null) {
                    val pos = mc.currentPosition.coerceAtLeast(0L)
                    val dur = mc.duration.coerceAtLeast(_state.value.currentItem?.durationMs ?: 0L)
                    lastKnownPositionMs = pos
                    _state.value = _state.value.copy(positionMs = pos, durationMs = dur)

                    // SponsorBlock auto-skip
                    val segs = _state.value.sponsorSegments
                    if (segs.isNotEmpty()) {
                        val hit = SponsorBlockParser.findActiveSegment(segs, pos)
                        if (hit != null) {
                            mc.seekTo(hit.endMs)
                        }
                    }

                    // Crossfade volume ramp, 100%-cache check & ListenBrainz scrobble
                    val settings = settingsRepository.settingsFlow.first()
                    val cur = _state.value.currentItem
                    if (cur != null && tickCount % 6 == 0) {
                        checkAndSyncFullyCached(cur)
                    }
                    if (cur != null && cur.mediaType == MediaType.MUSIC && settings.crossfadeSeconds > 0 && dur > 15_000L && mc.hasNextMediaItem()) {
                        val fadeMs = settings.crossfadeSeconds * 1000L
                        val remaining = dur - pos
                        if (remaining in 1L..fadeMs) {
                            mc.volume = (remaining.toFloat() / fadeMs.toFloat()).coerceIn(0.05f, 1f)
                        } else if (pos < fadeMs / 2) {
                            mc.volume = ((pos.toFloat() / (fadeMs / 2f)).coerceIn(0.2f, 1f))
                        } else if (!sleepTimerController.state.value.isActive) {
                            mc.volume = 1f
                        }
                    }
                    if (cur != null && cur.mediaType == MediaType.MUSIC && settings.listenBrainzToken.isNotBlank() && scrobbledTrackId != cur.id && pos > 30_000L) {
                        scrobbledTrackId = cur.id
                        launch(Dispatchers.IO) {
                            repository.scrobbler.submitListen(settings.listenBrainzToken, cur.title, cur.artistOrAuthor, cur.collectionTitle.ifBlank { null })
                        }
                    }
                }
                delay(350L)
            }
        }
    }

    private fun stopProgressTicker() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun withController(block: (MediaController) -> Unit) {
        val mc = controller
        if (mc != null) {
            block(mc)
        } else {
            pendingAction = block
            connectService()
        }
    }

    private fun AudioItem.toMediaItem(): MediaItem {
        val builder = MediaItem.Builder()
            .setMediaId(id)
            .setUri(Uri.parse(streamUrl))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artistOrAuthor.ifBlank { subtitle })
                    .setAlbumTitle(collectionTitle)
                    .setArtworkUri(artworkUrl.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
                    .build(),
            )
        if (isLive) {
            builder.setCustomCacheKey(SmartRoutingDataSourceFactory.LIVE_NOCACHE_KEY)
        } else {
            builder.setCustomCacheKey(MediaCacheManager.cacheKeyFor(this))
        }
        if (streamUrl.contains(".m3u8", ignoreCase = true)) {
            builder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        return builder.build()
    }
}
