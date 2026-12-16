package com.onecast.app.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.onecast.app.core.model.AppThemeMode
import com.onecast.app.core.model.AudioQuality
import com.onecast.app.core.model.AudioSettings
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "onecast_settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val WIFI_QUALITY = stringPreferencesKey("wifi_quality")
        val CELLULAR_QUALITY = stringPreferencesKey("cellular_quality")
        val CACHE_LIMIT_BYTES = longPreferencesKey("cache_limit_bytes")
        val DOWNLOAD_WIFI_ONLY = booleanPreferencesKey("download_wifi_only")
        val LOUDNESS_NORM = booleanPreferencesKey("loudness_norm")
        val SKIP_SILENCE = booleanPreferencesKey("skip_silence")
        val MUSIC_SPEED = floatPreferencesKey("music_speed")
        val PODCAST_SPEED = floatPreferencesKey("podcast_speed")
        val AUDIOBOOK_SPEED = floatPreferencesKey("audiobook_speed")
        val SKIP_BACK_SEC = intPreferencesKey("skip_back_sec")
        val SKIP_FWD_SEC = intPreferencesKey("skip_fwd_sec")
        val AUTO_REWIND_SEC = intPreferencesKey("auto_rewind_sec")
        val AUTOPLAY = booleanPreferencesKey("autoplay")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = intPreferencesKey("eq_preset")
        val EQ_BANDS = stringPreferencesKey("eq_bands")
        val BASS_BOOST = intPreferencesKey("bass_boost")
        val LOUDNESS_GAIN = intPreferencesKey("loudness_gain")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SHAKE_EXTEND_SLEEP = booleanPreferencesKey("shake_extend_sleep")
        val LOCAL_FOLDERS = stringPreferencesKey("local_folders")
        val PODCAST_AUTO_DL = booleanPreferencesKey("podcast_auto_dl")
    }

    val settingsFlow: Flow<AudioSettings> = context.dataStore.data.map { prefs ->
        val bands = (prefs[Keys.EQ_BANDS] ?: "0,0,0,0,0")
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .let { if (it.size == 5) it else listOf(0, 0, 0, 0, 0) }
            .toImmutableList()
        val folders = (prefs[Keys.LOCAL_FOLDERS] ?: "")
            .split("|")
            .filter { it.isNotBlank() }
            .toImmutableList()
        AudioSettings(
            wifiQuality = prefs[Keys.WIFI_QUALITY]?.let { runCatching { AudioQuality.valueOf(it) }.getOrNull() }
                ?: AudioQuality.LOSSLESS_HIGH,
            cellularQuality = prefs[Keys.CELLULAR_QUALITY]?.let { runCatching { AudioQuality.valueOf(it) }.getOrNull() }
                ?: AudioQuality.HIGH_192,
            cacheLimitBytes = prefs[Keys.CACHE_LIMIT_BYTES] ?: (4L * 1024L * 1024L * 1024L),
            downloadWifiOnly = prefs[Keys.DOWNLOAD_WIFI_ONLY] ?: true,
            loudnessNormalization = prefs[Keys.LOUDNESS_NORM] ?: true,
            skipSilence = prefs[Keys.SKIP_SILENCE] ?: false,
            defaultMusicSpeed = prefs[Keys.MUSIC_SPEED] ?: 1.0f,
            defaultPodcastSpeed = prefs[Keys.PODCAST_SPEED] ?: 1.25f,
            defaultAudiobookSpeed = prefs[Keys.AUDIOBOOK_SPEED] ?: 1.15f,
            skipBackSeconds = prefs[Keys.SKIP_BACK_SEC] ?: 10,
            skipForwardSeconds = prefs[Keys.SKIP_FWD_SEC] ?: 30,
            autoRewindOnResumeSeconds = prefs[Keys.AUTO_REWIND_SEC] ?: 5,
            autoplayEnabled = prefs[Keys.AUTOPLAY] ?: true,
            eqEnabled = prefs[Keys.EQ_ENABLED] ?: false,
            eqPresetIndex = prefs[Keys.EQ_PRESET] ?: 0,
            eqBandLevels = bands,
            bassBoostStrength = prefs[Keys.BASS_BOOST] ?: 0,
            loudnessGainMb = prefs[Keys.LOUDNESS_GAIN] ?: 0,
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
                ?: AppThemeMode.DARK,
            shakeToExtendSleep = prefs[Keys.SHAKE_EXTEND_SLEEP] ?: true,
            localFolderUris = folders,
            podcastAutoDownload = prefs[Keys.PODCAST_AUTO_DL] ?: false,
        )
    }

    suspend fun setWifiQuality(q: AudioQuality) = edit { it[Keys.WIFI_QUALITY] = q.name }
    suspend fun setCellularQuality(q: AudioQuality) = edit { it[Keys.CELLULAR_QUALITY] = q.name }
    suspend fun setCacheLimitBytes(bytes: Long) = edit { it[Keys.CACHE_LIMIT_BYTES] = bytes }
    suspend fun setDownloadWifiOnly(wifiOnly: Boolean) = edit { it[Keys.DOWNLOAD_WIFI_ONLY] = wifiOnly }
    suspend fun setLoudnessNormalization(enabled: Boolean) = edit { it[Keys.LOUDNESS_NORM] = enabled }
    suspend fun setSkipSilence(enabled: Boolean) = edit { it[Keys.SKIP_SILENCE] = enabled }
    suspend fun setPodcastSpeed(speed: Float) = edit { it[Keys.PODCAST_SPEED] = speed.coerceIn(0.5f, 3.0f) }
    suspend fun setAudiobookSpeed(speed: Float) = edit { it[Keys.AUDIOBOOK_SPEED] = speed.coerceIn(0.5f, 3.0f) }
    suspend fun setMusicSpeed(speed: Float) = edit { it[Keys.MUSIC_SPEED] = speed.coerceIn(0.5f, 2.5f) }
    suspend fun setSkipIntervals(back: Int, fwd: Int) = edit {
        it[Keys.SKIP_BACK_SEC] = back
        it[Keys.SKIP_FWD_SEC] = fwd
    }
    suspend fun setAutoplay(enabled: Boolean) = edit { it[Keys.AUTOPLAY] = enabled }
    suspend fun setEqEnabled(enabled: Boolean) = edit { it[Keys.EQ_ENABLED] = enabled }
    suspend fun setEqPresetAndBands(presetIndex: Int, bands: List<Int>) = edit {
        it[Keys.EQ_PRESET] = presetIndex
        it[Keys.EQ_BANDS] = bands.joinToString(",")
    }
    suspend fun setBassBoost(strength: Int) = edit { it[Keys.BASS_BOOST] = strength.coerceIn(0, 1000) }
    suspend fun setLoudnessGain(gainMb: Int) = edit { it[Keys.LOUDNESS_GAIN] = gainMb.coerceIn(0, 1500) }
    suspend fun setThemeMode(mode: AppThemeMode) = edit { it[Keys.THEME_MODE] = mode.name }
    suspend fun setShakeToExtendSleep(enabled: Boolean) = edit { it[Keys.SHAKE_EXTEND_SLEEP] = enabled }
    suspend fun setPodcastAutoDownload(enabled: Boolean) = edit { it[Keys.PODCAST_AUTO_DL] = enabled }

    suspend fun addLocalFolder(uri: String) = edit { prefs ->
        val current = (prefs[Keys.LOCAL_FOLDERS] ?: "").split("|").filter { it.isNotBlank() }.toMutableSet()
        current.add(uri)
        prefs[Keys.LOCAL_FOLDERS] = current.joinToString("|")
    }

    suspend fun removeLocalFolder(uri: String) = edit { prefs ->
        val current = (prefs[Keys.LOCAL_FOLDERS] ?: "").split("|").filter { it.isNotBlank() && it != uri }
        prefs[Keys.LOCAL_FOLDERS] = current.joinToString("|")
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit(block)
    }
}
