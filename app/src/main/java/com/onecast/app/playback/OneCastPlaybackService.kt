package com.onecast.app.playback

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.extractor.metadata.icy.IcyHeaders
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.onecast.app.MainActivity
import com.onecast.app.OneCastApplication
import com.onecast.app.core.util.DiagnosticLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class OneCastPlaybackService : MediaSessionService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var player: ExoPlayer
    private var mediaSession: MediaSession? = null
    private var pauseWhenMuted = false
    private var pausedByMute = false
    private var volumeReceiver: BroadcastReceiver? = null

    override fun onCreate() {
        super.onCreate()
        val container = (application as OneCastApplication).container

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 60_000, 2_500, 5_000)
            .build()

        val mediaSourceFactory = DefaultMediaSourceFactory(container.dataSourceFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(6))

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build().apply {
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                    .build()
            }

        val launchIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        mediaSession = MediaSession.Builder(this, player)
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
                if (!isPlaying) persistCurrentPosition()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                container.playerController.onActiveMediaItemChanged(mediaItem?.mediaId)
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && container.sleepTimerController.notifyTrackEnded()) {
                    player.pause()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED && !container.sleepTimerController.notifyTrackEnded()) {
                    container.playerController.onQueueEnded()
                }
            }

            override fun onMetadata(metadata: Metadata) {
                for (i in 0 until metadata.length()) {
                    when (val entry = metadata[i]) {
                        is IcyInfo -> {
                            val title = entry.title?.trim().orEmpty()
                            if (title.isNotBlank()) container.playerController.updateIcyMetadata(title, null)
                        }
                        is IcyHeaders -> {
                            if (entry.bitrate > 0) container.playerController.updateIcyMetadata(null, entry.bitrate / 1000)
                        }
                    }
                }
            }
        })

        var prevDuckingDisabled: Boolean? = null
        serviceScope.launch {
            container.settingsRepository.settingsFlow.collect { settings ->
                player.skipSilenceEnabled = settings.skipSilence
                pauseWhenMuted = settings.pauseWhenMuted
                if (prevDuckingDisabled != settings.disableAudioDucking) {
                    prevDuckingDisabled = settings.disableAudioDucking
                    player.setAudioAttributes(audioAttributes, !settings.disableAudioDucking)
                }
            }
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (!pauseWhenMuted) return
                val streamType = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1)
                if (streamType != AudioManager.STREAM_MUSIC) return
                val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
                val vol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                if (vol == 0 && player.isPlaying) {
                    pausedByMute = true
                    player.pause()
                    DiagnosticLog.log("Audio", "Paused playback on mute")
                } else if (vol > 0 && pausedByMute) {
                    pausedByMute = false
                    player.play()
                    DiagnosticLog.log("Audio", "Resumed playback on unmute")
                }
            }
        }
        volumeReceiver = receiver
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter("android.media.VOLUME_CHANGED_ACTION"),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        serviceScope.launch {
            while (true) {
                delay(8_000L)
                if (player.isPlaying) persistCurrentPosition()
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

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        persistCurrentPosition()
        if (!player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        persistCurrentPosition()
        volumeReceiver?.let { runCatching { unregisterReceiver(it) } }
        (application as OneCastApplication).container.effectsController.release()
        mediaSession?.release()
        player.release()
        serviceScope.cancel()
        super.onDestroy()
    }
}
