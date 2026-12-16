package com.onecast.app.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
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
import com.onecast.app.core.model.PlaylistTapAction
import com.onecast.app.core.model.StartTabOption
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
        val DISABLE_DRC = booleanPreferencesKey("disable_drc")
        val SKIP_SILENCE = booleanPreferencesKey("skip_silence")
        val MUSIC_SPEED = floatPreferencesKey("music_speed")
        val PODCAST_SPEED = floatPreferencesKey("podcast_speed")
        val AUDIOBOOK_SPEED = floatPreferencesKey("audiobook_speed")
        val PITCH = floatPreferencesKey("playback_pitch")
        val SKIP_BACK_SEC = intPreferencesKey("skip_back_sec")
        val SKIP_FWD_SEC = intPreferencesKey("skip_fwd_sec")
        val AUTO_REWIND_SEC = intPreferencesKey("auto_rewind_sec")
        val AUTOPLAY = booleanPreferencesKey("autoplay")
        val NO_AUTO_MIX = booleanPreferencesKey("no_auto_mix")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = intPreferencesKey("eq_preset")
        val EQ_BANDS = stringPreferencesKey("eq_bands")
        val BASS_BOOST = intPreferencesKey("bass_boost")
        val VIRTUALIZER = intPreferencesKey("virtualizer")
        val LOUDNESS_GAIN = intPreferencesKey("loudness_gain")
        val CROSSFADE_SEC = intPreferencesKey("crossfade_sec")
        val REMEMBER_REPEAT = booleanPreferencesKey("remember_repeat")
        val REMEMBER_SHUFFLE = booleanPreferencesKey("remember_shuffle")
        val SAVED_REPEAT = intPreferencesKey("saved_repeat")
        val SAVED_SHUFFLE = booleanPreferencesKey("saved_shuffle")
        val PAUSE_WHEN_MUTED = booleanPreferencesKey("pause_when_muted")
        val DISABLE_DUCKING = booleanPreferencesKey("disable_ducking")
        val MINI_PREV_NEXT = booleanPreferencesKey("mini_prev_next")
        val SWIPE_DISMISS_MINI = booleanPreferencesKey("swipe_dismiss_mini")
        val DISABLE_SWIPE_TRACK = booleanPreferencesKey("disable_swipe_track")
        val SPONSOR_BLOCK = booleanPreferencesKey("sponsor_block")
        val RETURN_DISLIKE = booleanPreferencesKey("return_dislike")
        val SANITIZE_LINKS = booleanPreferencesKey("sanitize_links")
        val SMART_DL = booleanPreferencesKey("smart_dl")
        val SMART_DL_LIMIT = intPreferencesKey("smart_dl_limit")
        val FORCE_PORTRAIT = booleanPreferencesKey("force_portrait")
        val ALWAYS_FULLSCREEN = booleanPreferencesKey("always_fullscreen")
        val KEEP_SCREEN_LYRICS = booleanPreferencesKey("keep_screen_lyrics")
        val START_TAB = stringPreferencesKey("start_tab")
        val PLAYLIST_TAP = stringPreferencesKey("playlist_tap")
        val LB_TOKEN = stringPreferencesKey("lb_token")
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
            cacheLimitBytes = prefs[Keys.CACHE_LIMIT_BYTES] ?: AudioSettings.CACHE_UNLIMITED,
            downloadWifiOnly = prefs[Keys.DOWNLOAD_WIFI_ONLY] ?: true,
            loudnessNormalization = prefs[Keys.LOUDNESS_NORM] ?: false,
            disableDrcAudio = prefs[Keys.DISABLE_DRC] ?: false,
            skipSilence = prefs[Keys.SKIP_SILENCE] ?: false,
            defaultMusicSpeed = prefs[Keys.MUSIC_SPEED] ?: 1.0f,
            defaultPodcastSpeed = prefs[Keys.PODCAST_SPEED] ?: 1.25f,
            defaultAudiobookSpeed = prefs[Keys.AUDIOBOOK_SPEED] ?: 1.15f,
            playbackPitch = prefs[Keys.PITCH] ?: 1.0f,
            skipBackSeconds = prefs[Keys.SKIP_BACK_SEC] ?: 10,
            skipForwardSeconds = prefs[Keys.SKIP_FWD_SEC] ?: 30,
            autoRewindOnResumeSeconds = prefs[Keys.AUTO_REWIND_SEC] ?: 5,
            autoplayEnabled = prefs[Keys.AUTOPLAY] ?: true,
            noAutomaticMix = prefs[Keys.NO_AUTO_MIX] ?: false,
            eqEnabled = prefs[Keys.EQ_ENABLED] ?: false,
            eqPresetIndex = prefs[Keys.EQ_PRESET] ?: 0,
            eqBandLevels = bands,
            bassBoostStrength = prefs[Keys.BASS_BOOST] ?: 0,
            virtualizerStrength = prefs[Keys.VIRTUALIZER] ?: 0,
            loudnessGainMb = prefs[Keys.LOUDNESS_GAIN] ?: 0,
            crossfadeSeconds = prefs[Keys.CROSSFADE_SEC] ?: 0,
            rememberRepeatMode = prefs[Keys.REMEMBER_REPEAT] ?: true,
            rememberShuffleState = prefs[Keys.REMEMBER_SHUFFLE] ?: true,
            savedRepeatMode = prefs[Keys.SAVED_REPEAT] ?: 0,
            savedShuffleEnabled = prefs[Keys.SAVED_SHUFFLE] ?: false,
            pauseWhenMuted = prefs[Keys.PAUSE_WHEN_MUTED] ?: false,
            disableAudioDucking = prefs[Keys.DISABLE_DUCKING] ?: false,
            showMiniPlayerPrevNext = prefs[Keys.MINI_PREV_NEXT] ?: false,
            swipeDownToDismissMiniPlayer = prefs[Keys.SWIPE_DISMISS_MINI] ?: true,
            disableSwipeToChangeTrack = prefs[Keys.DISABLE_SWIPE_TRACK] ?: false,
            sponsorBlockEnabled = prefs[Keys.SPONSOR_BLOCK] ?: true,
            returnDislikeEnabled = prefs[Keys.RETURN_DISLIKE] ?: true,
            sanitizeSharedLinks = true,
            smartDownloadsEnabled = prefs[Keys.SMART_DL] ?: false,
            smartDownloadsLimit = prefs[Keys.SMART_DL_LIMIT] ?: 25,
            forcePortrait = prefs[Keys.FORCE_PORTRAIT] ?: false,
            alwaysFullscreen = prefs[Keys.ALWAYS_FULLSCREEN] ?: false,
            keepScreenOnLyrics = prefs[Keys.KEEP_SCREEN_LYRICS] ?: true,
            startTab = prefs[Keys.START_TAB]?.let { raw ->
                if (raw == "QUEUE") StartTabOption.OFFLINE else runCatching { StartTabOption.valueOf(raw) }.getOrNull()
            } ?: StartTabOption.HOME,
            playlistTapAction = prefs[Keys.PLAYLIST_TAP]?.let { runCatching { PlaylistTapAction.valueOf(it) }.getOrNull() }
                ?: PlaylistTapAction.PLAY_COLLECTION,
            listenBrainzToken = prefs[Keys.LB_TOKEN] ?: "",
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
    suspend fun setDisableDrcAudio(enabled: Boolean) = edit { it[Keys.DISABLE_DRC] = enabled }
    suspend fun setSkipSilence(enabled: Boolean) = edit { it[Keys.SKIP_SILENCE] = enabled }
    suspend fun setPodcastSpeed(speed: Float) = edit { it[Keys.PODCAST_SPEED] = speed.coerceIn(0.25f, 3.0f) }
    suspend fun setAudiobookSpeed(speed: Float) = edit { it[Keys.AUDIOBOOK_SPEED] = speed.coerceIn(0.25f, 3.0f) }
    suspend fun setMusicSpeed(speed: Float) = edit { it[Keys.MUSIC_SPEED] = speed.coerceIn(0.25f, 3.0f) }
    suspend fun setPlaybackPitch(pitch: Float) = edit { it[Keys.PITCH] = pitch.coerceIn(0.5f, 2.0f) }
    suspend fun setAutoplay(enabled: Boolean) = edit { it[Keys.AUTOPLAY] = enabled }
    suspend fun setNoAutomaticMix(enabled: Boolean) = edit { it[Keys.NO_AUTO_MIX] = enabled }
    suspend fun setEqEnabled(enabled: Boolean) = edit { it[Keys.EQ_ENABLED] = enabled }
    suspend fun setEqPresetAndBands(presetIndex: Int, bands: List<Int>) = edit {
        it[Keys.EQ_PRESET] = presetIndex
        it[Keys.EQ_BANDS] = bands.joinToString(",")
    }
    suspend fun setBassBoost(strength: Int) = edit { it[Keys.BASS_BOOST] = strength.coerceIn(0, 1000) }
    suspend fun setVirtualizer(strength: Int) = edit { it[Keys.VIRTUALIZER] = strength.coerceIn(0, 1000) }
    suspend fun setLoudnessGain(gainMb: Int) = edit { it[Keys.LOUDNESS_GAIN] = gainMb.coerceIn(0, 1500) }
    suspend fun setCrossfadeSeconds(sec: Int) = edit { it[Keys.CROSSFADE_SEC] = sec.coerceIn(0, 12) }
    suspend fun setRememberRepeat(v: Boolean) = edit { it[Keys.REMEMBER_REPEAT] = v }
    suspend fun setRememberShuffle(v: Boolean) = edit { it[Keys.REMEMBER_SHUFFLE] = v }
    suspend fun setSavedRepeatMode(mode: Int) = edit { it[Keys.SAVED_REPEAT] = mode }
    suspend fun setSavedShuffleEnabled(enabled: Boolean) = edit { it[Keys.SAVED_SHUFFLE] = enabled }
    suspend fun setPauseWhenMuted(v: Boolean) = edit { it[Keys.PAUSE_WHEN_MUTED] = v }
    suspend fun setDisableAudioDucking(v: Boolean) = edit { it[Keys.DISABLE_DUCKING] = v }
    suspend fun setShowMiniPlayerPrevNext(v: Boolean) = edit { it[Keys.MINI_PREV_NEXT] = v }
    suspend fun setSwipeDownToDismissMiniPlayer(v: Boolean) = edit { it[Keys.SWIPE_DISMISS_MINI] = v }
    suspend fun setDisableSwipeToChangeTrack(v: Boolean) = edit { it[Keys.DISABLE_SWIPE_TRACK] = v }
    suspend fun setSponsorBlockEnabled(v: Boolean) = edit { it[Keys.SPONSOR_BLOCK] = v }
    suspend fun setReturnDislikeEnabled(v: Boolean) = edit { it[Keys.RETURN_DISLIKE] = v }
    suspend fun setSanitizeSharedLinks(v: Boolean) = edit { it[Keys.SANITIZE_LINKS] = v }
    suspend fun setSmartDownloadsEnabled(v: Boolean) = edit { it[Keys.SMART_DL] = v }
    suspend fun setForcePortrait(v: Boolean) = edit { it[Keys.FORCE_PORTRAIT] = v }
    suspend fun setAlwaysFullscreen(v: Boolean) = edit { it[Keys.ALWAYS_FULLSCREEN] = v }
    suspend fun setKeepScreenOnLyrics(v: Boolean) = edit { it[Keys.KEEP_SCREEN_LYRICS] = v }
    suspend fun setStartTab(tab: StartTabOption) = edit { it[Keys.START_TAB] = tab.name }
    suspend fun setPlaylistTapAction(action: PlaylistTapAction) = edit { it[Keys.PLAYLIST_TAP] = action.name }
    suspend fun setListenBrainzToken(token: String) = edit { it[Keys.LB_TOKEN] = token.trim() }
    suspend fun setThemeMode(mode: AppThemeMode) = edit { it[Keys.THEME_MODE] = mode.name }
    suspend fun setShakeToExtendSleep(enabled: Boolean) = edit { it[Keys.SHAKE_EXTEND_SLEEP] = enabled }
    suspend fun setPodcastAutoDownload(enabled: Boolean) = edit { it[Keys.PODCAST_AUTO_DL] = enabled }

    suspend fun addLocalFolder(uri: String) = edit { prefs ->
        val current = (prefs[Keys.LOCAL_FOLDERS] ?: "").split("|").filter { it.isNotBlank() }.toMutableSet()
        current.add(uri)
        prefs[Keys.LOCAL_FOLDERS] = current.joinToString("|")
    }

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        context.dataStore.edit(block)
    }
}
