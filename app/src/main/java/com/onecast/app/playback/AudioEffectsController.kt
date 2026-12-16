package com.onecast.app.playback

import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import com.onecast.app.core.model.AudioSettings

data class EqPreset(
    val name: String,
    val bandOffsetsMb: List<Int>,
)

class AudioEffectsController {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var attachedSessionId: Int = 0

    companion object {
        val PRESETS = listOf(
            EqPreset("Flat", listOf(0, 0, 0, 0, 0)),
            EqPreset("Bass Boost", listOf(500, 350, 0, -100, 0)),
            EqPreset("Podcast Vocal", listOf(-300, 0, 450, 500, 200)),
            EqPreset("Late Night", listOf(-400, -100, 200, 300, -200)),
            EqPreset("Jazz", listOf(300, 150, -150, 200, 350)),
            EqPreset("Rock", listOf(450, 200, -150, 300, 450)),
            EqPreset("Classical", listOf(350, 200, -100, 200, 400)),
        )
    }

    fun attachSession(sessionId: Int, settings: AudioSettings) {
        if (sessionId <= 0) return
        if (attachedSessionId != sessionId) {
            release()
            attachedSessionId = sessionId
            runCatching { equalizer = Equalizer(0, sessionId) }
            runCatching { bassBoost = BassBoost(0, sessionId) }
            runCatching { loudnessEnhancer = LoudnessEnhancer(sessionId) }
        }
        applySettings(settings)
    }

    fun applySettings(settings: AudioSettings) {
        runCatching {
            equalizer?.let { eq ->
                eq.enabled = settings.eqEnabled
                if (settings.eqEnabled) {
                    val bands = eq.numberOfBands.toInt()
                    val minLv = eq.bandLevelRange[0].toInt()
                    val maxLv = eq.bandLevelRange[1].toInt()
                    for (b in 0 until bands) {
                        val target = settings.eqBandLevels.getOrElse(b) { 0 }.coerceIn(minLv, maxLv)
                        eq.setBandLevel(b.toShort(), target.toShort())
                    }
                }
            }
        }
        runCatching {
            bassBoost?.let { bb ->
                val active = settings.eqEnabled && settings.bassBoostStrength > 0
                bb.enabled = active
                if (active && bb.strengthSupported) {
                    bb.setStrength(settings.bassBoostStrength.coerceIn(0, 1000).toShort())
                }
            }
        }
        runCatching {
            loudnessEnhancer?.let { le ->
                val gain = when {
                    settings.loudnessGainMb > 0 -> settings.loudnessGainMb
                    settings.loudnessNormalization -> 250
                    else -> 0
                }
                le.enabled = gain > 0
                if (gain > 0) {
                    le.setTargetGain(gain)
                }
            }
        }
    }

    fun createSystemEqualizerIntent(context: Context): Intent =
        Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, attachedSessionId)
            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
            putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
        }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { loudnessEnhancer?.release() }
        equalizer = null
        bassBoost = null
        loudnessEnhancer = null
        attachedSessionId = 0
    }
}
