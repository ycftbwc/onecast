package com.onecast.app.playback

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.sqrt

object SleepFadeCurve {
    fun computeVolume(remainingMs: Long, fadeWindowMs: Long = 15_000L): Float {
        if (remainingMs <= 0L) return 0f
        if (remainingMs >= fadeWindowMs) return 1f
        return (remainingMs.toFloat() / fadeWindowMs.toFloat()).coerceIn(0.02f, 1f)
    }
}

data class SleepTimerState(
    val isActive: Boolean = false,
    val endOfTrackMode: Boolean = false,
    val remainingMs: Long = 0L,
)

class SleepTimerController(
    context: Context,
    private val onVolumeChange: (Float) -> Unit,
    private val onTimerExpired: () -> Unit,
) : SensorEventListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var timerJob: Job? = null
    private var endTimeMs: Long = 0L
    private var shakeExtendEnabled = true
    private var lastShakeMs = 0L

    private val _state = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()

    fun startCountdown(minutes: Int, enableShakeExtend: Boolean) {
        cancel()
        shakeExtendEnabled = enableShakeExtend
        val durationMs = minutes * 60_000L
        endTimeMs = System.currentTimeMillis() + durationMs
        _state.value = SleepTimerState(isActive = true, endOfTrackMode = false, remainingMs = durationMs)
        registerShakeListener()

        timerJob = scope.launch {
            while (true) {
                val remaining = endTimeMs - System.currentTimeMillis()
                if (remaining <= 0L) {
                    onVolumeChange(0f)
                    onTimerExpired()
                    onVolumeChange(1f)
                    cancel()
                    break
                }
                _state.value = SleepTimerState(isActive = true, endOfTrackMode = false, remainingMs = remaining)
                onVolumeChange(SleepFadeCurve.computeVolume(remaining))
                delay(500L)
            }
        }
    }

    fun startEndOfTrack() {
        cancel()
        _state.value = SleepTimerState(isActive = true, endOfTrackMode = true, remainingMs = 0L)
    }

    fun notifyTrackEnded(): Boolean {
        if (_state.value.isActive && _state.value.endOfTrackMode) {
            onTimerExpired()
            cancel()
            return true
        }
        return false
    }

    fun extendMinutes(minutes: Int = 10) {
        if (!_state.value.isActive || _state.value.endOfTrackMode) return
        endTimeMs += minutes * 60_000L
        onVolumeChange(1f)
    }

    fun cancel() {
        timerJob?.cancel()
        timerJob = null
        unregisterShakeListener()
        _state.value = SleepTimerState()
        onVolumeChange(1f)
    }

    private fun registerShakeListener() {
        if (shakeExtendEnabled && accelerometer != null) {
            sensorManager?.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI)
        }
    }

    private fun unregisterShakeListener() {
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val vals = event?.values ?: return
        val gForce = sqrt(vals[0] * vals[0] + vals[1] * vals[1] + vals[2] * vals[2]) / SensorManager.GRAVITY_EARTH
        val now = System.currentTimeMillis()
        if (gForce > 2.3f && now - lastShakeMs > 3000L) {
            lastShakeMs = now
            extendMinutes(10)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
