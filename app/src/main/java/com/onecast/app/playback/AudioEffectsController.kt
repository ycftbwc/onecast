package com.onecast.app.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import com.onecast.app.core.model.AudioSettings

data class EqPreset(
    val name: String,
    val bandOffsetsMb: List<Int>,
)

class AudioEffectsController {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var attachedSessionId: Int = 0

    companion object {
        val PRESETS: List<EqPreset> = listOf(
            EqPreset("Flat", listOf(0, 0, 0, 0, 0)),
            EqPreset("Bass Boost", listOf(550, 350, 0, -50, 0)),
            EqPreset("Deep Bass", listOf(750, 450, 0, -100, -150)),
            EqPreset("Sub-Bass", listOf(850, 250, -100, 0, 50)),
            EqPreset("Vocal Boost", listOf(-300, -100, 450, 550, 200)),
            EqPreset("Podcast Clarity", listOf(-450, -150, 500, 600, 250)),
            EqPreset("Audiobook Warmth", listOf(-200, 200, 400, 350, -100)),
            EqPreset("Spoken Word", listOf(-500, 0, 550, 500, 100)),
            EqPreset("Late Night", listOf(-350, -100, 250, 350, -250)),
            EqPreset("Treble Boost", listOf(-100, 0, 150, 450, 650)),
            EqPreset("Acoustic", listOf(300, 150, 250, 350, 300)),
            EqPreset("Electronic / EDM", listOf(600, 350, -150, 250, 500)),
            EqPreset("Hip-Hop", listOf(650, 400, -100, 200, 300)),
            EqPreset("Jazz", listOf(300, 150, -150, 250, 400)),
            EqPreset("Rock", listOf(450, 250, -200, 300, 500)),
            EqPreset("Metal", listOf(500, 150, -350, 400, 550)),
            EqPreset("Classical", listOf(350, 200, -100, 250, 450)),
            EqPreset("Pop", listOf(-100, 250, 400, 250, -100)),
            EqPreset("R&B / Soul", listOf(450, 300, 150, 200, 250)),
            EqPreset("Lo-Fi / Chill", listOf(350, 250, 100, -200, -350)),
            EqPreset("Ambient", listOf(250, 150, 0, 200, 400)),
            EqPreset("Radio Broadcast", listOf(-250, 150, 450, 350, 150)),
            EqPreset("Studio Monitor", listOf(50, 0, -50, 100, 150)),
            EqPreset("Loudness (V-Shape)", listOf(550, 200, -250, 300, 550)),
        )
    }

    fun attachSession(sessionId: Int, settings: AudioSettings) {
        if (sessionId <= 0) return
        if (attachedSessionId != sessionId) {
            release()
            attachedSessionId = sessionId
            runCatching { equalizer = Equalizer(0, sessionId) }
            runCatching { bassBoost = BassBoost(0, sessionId) }
            runCatching { virtualizer = Virtualizer(0, sessionId) }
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
            virtualizer?.let { vz ->
                val active = settings.eqEnabled && settings.virtualizerStrength > 0
                vz.enabled = active
                if (active && vz.strengthSupported) {
                    vz.setStrength(settings.virtualizerStrength.coerceIn(0, 1000).toShort())
                }
            }
        }
        runCatching {
            loudnessEnhancer?.let { le ->
                val gain = when {
                    settings.disableDrcAudio -> 0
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

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { loudnessEnhancer?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudnessEnhancer = null
        attachedSessionId = 0
    }
}
