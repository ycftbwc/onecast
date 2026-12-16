package com.onecast.app.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.metadata.icy.IcyHeaders
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.onecast.app.MainActivity
import com.onecast.app.OneCastApplication
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.MediaType
import com.onecast.app.widget.OneCastWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class OneCastPlaybackService : MediaLibraryService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var player: ExoPlayer
    private var mediaLibrarySession: MediaLibrarySession? = null

    companion object {
        const val CUSTOM_ACTION_ICY_META = "com.onecast.app.ICY_META"
        const val EXTRA_ICY_TITLE = "icy_title"
        const val EXTRA_ICY_BITRATE = "icy_bitrate"
    }

    override fun onCreate() {
        super.onCreate()
        val container = (application as OneCastApplication).container

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(container.dataSourceFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        val launchIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        mediaLibrarySession = MediaLibrarySession.Builder(this, player, LibraryCallback())
            .setSessionActivity(launchIntent)
            .build()

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                serviceScope.launch {
                    val settings = container.settingsRepository.settingsFlow.first()
                    container.effectsController.attachSession(audioSessionId, settings)
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                val title = player.mediaMetadata.title?.toString() ?: "onecast"
                val sub = player.mediaMetadata.artist?.toString() ?: "Ready"
                OneCastWidgetProvider.updateAllWidgets(this@OneCastPlaybackService, title, sub, isPlaying)
                if (!isPlaying) {
                    persistCurrentPosition()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                container.playerController.onActiveMediaItemChanged(mediaItem?.mediaId)
                val title = mediaItem?.mediaMetadata?.title?.toString() ?: "onecast"
                val sub = mediaItem?.mediaMetadata?.artist?.toString() ?: "Playing"
                OneCastWidgetProvider.updateAllWidgets(this@OneCastPlaybackService, title, sub, player.isPlaying)
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    if (container.sleepTimerController.notifyTrackEnded()) {
                        player.pause()
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    if (!container.sleepTimerController.notifyTrackEnded()) {
                        container.playerController.onQueueEnded()
                    }
                }
            }

            override fun onMetadata(metadata: Metadata) {
                for (i in 0 until metadata.length()) {
                    when (val entry = metadata[i]) {
                        is IcyInfo -> {
                            val title = entry.title?.trim().orEmpty()
                            if (title.isNotBlank()) {
                                container.playerController.updateIcyMetadata(title, null)
                                OneCastWidgetProvider.updateAllWidgets(
                                    this@OneCastPlaybackService,
                                    player.mediaMetadata.title?.toString() ?: "Live Radio",
                                    title,
                                    player.isPlaying,
                                )
                            }
                        }
                        is IcyHeaders -> {
                            if (entry.bitrate > 0) {
                                container.playerController.updateIcyMetadata(null, entry.bitrate / 1000)
                            }
                        }
                    }
                }
            }
        })

        // Live-sync Skip Silence and audio effects settings to ExoPlayer
        serviceScope.launch {
            container.settingsRepository.settingsFlow.collect { settings ->
                player.skipSilenceEnabled = settings.skipSilence
            }
        }

        // Periodic position persistence every 8 seconds during podcast/audiobook playback
        serviceScope.launch {
            while (true) {
                delay(8_000L)
                if (player.isPlaying) {
                    persistCurrentPosition()
                }
            }
        }
    }

    private fun persistCurrentPosition() {
        val mediaId = player.currentMediaItem?.mediaId ?: return
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration.coerceAtLeast(0L)
        val container = (application as OneCastApplication).container
        serviceScope.launch(Dispatchers.IO) {
            container.repository.updatePlaybackPosition(mediaId, pos, dur)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = mediaLibrarySession

    override fun onTaskRemoved(rootIntent: Intent?) {
        persistCurrentPosition()
        if (!player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        persistCurrentPosition()
        (application as OneCastApplication).container.effectsController.release()
        mediaLibrarySession?.release()
        player.release()
        serviceScope.cancel()
        super.onDestroy()
    }

    private inner class LibraryCallback : MediaLibrarySession.Callback {
        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val root = MediaItem.Builder()
                .setMediaId("root")
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle("onecast")
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .build(),
                )
                .build()
            return Futures.immediateFuture(LibraryResult.ofItem(root, params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            if (parentId == "root") {
                val categories = listOf(
                    browsableNode("cat_liked", "Saved & Liked"),
                    browsableNode("cat_radio", "Radio Stations"),
                    browsableNode("cat_downloads", "Offline Downloads"),
                    browsableNode("cat_resume", "Continue Listening"),
                )
                return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(categories), params))
            }
            val container = (application as OneCastApplication).container
            val items: List<AudioItem> = kotlinx.coroutines.runBlocking {
                when (parentId) {
                    "cat_liked" -> container.repository.likedItemsFlow.first()
                    "cat_radio" -> container.repository.savedStationsFlow.first()
                    "cat_downloads" -> container.repository.downloadedItemsFlow.first()
                    "cat_resume" -> container.repository.inProgressFlow.first()
                    else -> emptyList()
                }
            }
            val mediaItems = items.take(50).map { it.toAutoMediaItem() }
            return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(mediaItems), params))
        }

        private fun browsableNode(id: String, title: String): MediaItem = MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .build(),
            )
            .build()

        private fun AudioItem.toAutoMediaItem(): MediaItem = MediaItem.Builder()
            .setMediaId(id)
            .setUri(if (isLive) Uri.parse("onecast://live?url=${Uri.encode(streamUrl)}") else Uri.parse(streamUrl))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artistOrAuthor.ifBlank { subtitle })
                    .setArtworkUri(artworkUrl.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build(),
            )
            .build()
    }
}
