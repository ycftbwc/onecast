package com.onecast.app.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.runtime.Immutable
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import com.onecast.app.core.datastore.SettingsRepository
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.MediaType
import com.onecast.app.data.repository.UnifiedRepository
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
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val icyTitle: String = "",
    val icyBitrateKbps: Int = 0,
    val sleepTimerRemainingMs: Long = 0L,
    val sleepEndOfTrack: Boolean = false,
    val isRecordingRadio: Boolean = false,
    val recordingElapsedMs: Long = 0L,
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
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null
    private var pendingAction: ((MediaController) -> Unit)? = null
    private var progressJob: Job? = null
    private var lastTrackedStartMs: Long = 0L

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val itemRegistry = linkedMapOf<String, AudioItem>()

    init {
        connectService()
        observeSleepAndRecording()
        restoreSavedQueue()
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
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                _state.value = _state.value.copy(shuffleEnabled = shuffleModeEnabled)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                _state.value = _state.value.copy(repeatMode = repeatMode)
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                _state.value = _state.value.copy(
                    isBuffering = false,
                    errorMessage = error.localizedMessage ?: "Playback failed",
                )
            }
        })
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
        val normalizedQueue = if (queue.any { it.id == item.id }) queue else listOf(item) + queue
        normalizedQueue.forEach { itemRegistry[it.id] = it }
        val startIndex = normalizedQueue.indexOfFirst { it.id == item.id }.coerceAtLeast(0)

        scope.launch {
            val settings = settingsRepository.settingsFlow.first()
            val savedItem = repository.getItemById(item.id)
            val resumeMs = if (item.isResumeSupported) {
                val raw = maxOf(item.positionMs, savedItem?.positionMs ?: 0L)
                (raw - settings.autoRewindOnResumeSeconds * 1000L).coerceAtLeast(0L)
            } else 0L

            val targetSpeed = when (item.mediaType) {
                MediaType.PODCAST -> settings.defaultPodcastSpeed
                MediaType.AUDIOBOOK -> settings.defaultAudiobookSpeed
                MediaType.RADIO -> 1.0f
                else -> settings.defaultMusicSpeed
            }

            _state.value = _state.value.copy(
                currentItem = item,
                queue = normalizedQueue.toImmutableList(),
                currentIndex = startIndex,
                icyTitle = "",
                icyBitrateKbps = item.bitrateKbps,
                speed = targetSpeed,
                errorMessage = null,
            )

            repository.saveQueue(normalizedQueue, startIndex)
            repository.recordListening(item, item.durationMs.coerceAtMost(120_000L))
            if (item.mediaType == MediaType.RADIO) {
                val uuid = item.id.removePrefix("radio_")
                if (uuid.length > 10) {
                    launch(Dispatchers.IO) { repository.radioClient.notifyStationClick(uuid) }
                }
            }

            withController { mc ->
                val mediaItems = normalizedQueue.map { it.toMediaItem() }
                mc.setMediaItems(mediaItems, startIndex, resumeMs)
                mc.playbackParameters = PlaybackParameters(targetSpeed)
                mc.prepare()
                mc.play()
            }
        }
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

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 3.0f)
        _state.value = _state.value.copy(speed = clamped)
        withController { mc -> mc.playbackParameters = PlaybackParameters(clamped) }
        val activeType = _state.value.currentItem?.mediaType
        scope.launch {
            when (activeType) {
                MediaType.PODCAST -> settingsRepository.setPodcastSpeed(clamped)
                MediaType.AUDIOBOOK -> settingsRepository.setAudiobookSpeed(clamped)
                else -> settingsRepository.setMusicSpeed(clamped)
            }
        }
    }

    fun toggleShuffle() = withController { mc ->
        mc.shuffleModeEnabled = !mc.shuffleModeEnabled
    }

    fun cycleRepeatMode() = withController { mc ->
        mc.repeatMode = when (mc.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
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

    fun pausePlayback() = withController { mc -> mc.pause() }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }

    internal fun onActiveMediaItemChanged(mediaId: String?) {
        val id = mediaId ?: return
        val item = itemRegistry[id] ?: return
        val idx = _state.value.queue.indexOfFirst { it.id == id }
        _state.value = _state.value.copy(
            currentItem = item,
            currentIndex = idx,
            icyTitle = "",
            icyBitrateKbps = item.bitrateKbps,
        )
        lastTrackedStartMs = System.currentTimeMillis()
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
            if (!settings.autoplayEnabled) return@launch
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

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (true) {
                val mc = controller
                if (mc != null) {
                    _state.value = _state.value.copy(
                        positionMs = mc.currentPosition.coerceAtLeast(0L),
                        durationMs = mc.duration.coerceAtLeast(_state.value.currentItem?.durationMs ?: 0L),
                    )
                }
                delay(400L)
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
        val uri = when {
            isLive -> Uri.parse("onecast://live?url=${Uri.encode(streamUrl)}")
            else -> Uri.parse(streamUrl)
        }
        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artistOrAuthor.ifBlank { subtitle })
                    .setAlbumTitle(collectionTitle)
                    .setArtworkUri(artworkUrl.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
                    .build(),
            )
            .build()
    }
}
