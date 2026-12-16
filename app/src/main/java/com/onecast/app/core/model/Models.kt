package com.onecast.app.core.model

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.serialization.Serializable

@Serializable
enum class MediaType {
    MUSIC,
    RADIO,
    PODCAST,
    AUDIOBOOK,
    LOCAL,
    RECORDING,
}

@Serializable
enum class AudioQuality(val label: String, val shortLabel: String, val maxBitrateKbps: Int) {
    LOSSLESS_HIGH("Lossless / Highest", "High", 1000),
    HIGH_192("High (192 kbps)", "192k", 192),
    MEDIUM_128("Balanced (128 kbps)", "128k", 128),
    DATA_SAVER_64("Data Saver (64 kbps)", "64k", 64),
}

@Serializable
enum class AppThemeMode(val label: String) {
    DARK("Obsidian Dark"),
    AMOLED("AMOLED Black"),
    LIGHT("Daylight"),
}

@Serializable
enum class DownloadState {
    NONE,
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
}

@Immutable
@Serializable
data class AudioItem(
    val id: String,
    val mediaType: MediaType,
    val title: String,
    val subtitle: String,
    val artistOrAuthor: String = "",
    val collectionId: String = "",
    val collectionTitle: String = "",
    val artworkUrl: String = "",
    val streamUrl: String,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val bitrateKbps: Int = 0,
    val codec: String = "",
    val isLive: Boolean = false,
    val isLiked: Boolean = false,
    val isDownloaded: Boolean = false,
    val isPlayed: Boolean = false,
    val localFilePath: String? = null,
    val description: String = "",
    val publishedAtMs: Long = 0L,
    val chapterIndex: Int = 0,
    val chapterCount: Int = 0,
    val chaptersUrl: String? = null,
    val transcriptUrl: String? = null,
    val extraJson: String = "",
) {
    val isResumeSupported: Boolean
        get() = mediaType == MediaType.PODCAST || mediaType == MediaType.AUDIOBOOK
}

@Immutable
@Serializable
data class CollectionItem(
    val id: String,
    val mediaType: MediaType,
    val title: String,
    val subtitle: String,
    val author: String = "",
    val artworkUrl: String = "",
    val sourceUrl: String = "",
    val itemCount: Int = 0,
    val year: String = "",
    val description: String = "",
    val isSubscribed: Boolean = false,
    val isPinned: Boolean = false,
    val totalDurationMs: Long = 0L,
)

@Immutable
data class CollectionDetail(
    val collection: CollectionItem,
    val items: ImmutableList<AudioItem> = persistentListOf(),
    val metadataChips: ImmutableList<String> = persistentListOf(),
)

@Immutable
@Serializable
data class Chapter(
    val title: String,
    val startMs: Long,
    val endMs: Long = 0L,
    val imageUrl: String = "",
    val url: String = "",
)

@Immutable
@Serializable
data class LyricsLine(
    val timeMs: Long,
    val text: String,
)

@Immutable
@Serializable
data class LyricsResult(
    val syncedLines: ImmutableList<LyricsLine> = persistentListOf(),
    val plainText: String = "",
    val source: String = "",
    val isInstrumental: Boolean = false,
)

@Immutable
@Serializable
data class TranscriptCue(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val speaker: String = "",
)

@Immutable
@Serializable
data class Bookmark(
    val id: String,
    val itemId: String,
    val itemTitle: String,
    val mediaType: MediaType,
    val positionMs: Long,
    val note: String,
    val createdAtMs: Long,
)

@Immutable
data class DownloadRecord(
    val itemId: String,
    val title: String,
    val subtitle: String,
    val mediaType: MediaType,
    val artworkUrl: String,
    val streamUrl: String,
    val state: DownloadState,
    val progressPercent: Float,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val localPath: String? = null,
    val updatedAtMs: Long = 0L,
)

@Immutable
data class HistoryEntry(
    val id: Long,
    val itemId: String,
    val title: String,
    val subtitle: String,
    val mediaType: MediaType,
    val artworkUrl: String,
    val playedAtMs: Long,
    val durationListenedMs: Long,
)

@Immutable
data class ListeningStats(
    val weekDurationMs: Long = 0L,
    val streakDays: Int = 0,
    val totalPlays: Int = 0,
    val byTypeMs: ImmutableMap<MediaType, Long> = persistentMapOf(),
    val topItems: ImmutableList<AudioItem> = persistentListOf(),
)

@Immutable
data class AudioSettings(
    val wifiQuality: AudioQuality = AudioQuality.LOSSLESS_HIGH,
    val cellularQuality: AudioQuality = AudioQuality.HIGH_192,
    val cacheLimitBytes: Long = 4L * 1024L * 1024L * 1024L,
    val downloadWifiOnly: Boolean = true,
    val loudnessNormalization: Boolean = true,
    val skipSilence: Boolean = false,
    val defaultMusicSpeed: Float = 1.0f,
    val defaultPodcastSpeed: Float = 1.25f,
    val defaultAudiobookSpeed: Float = 1.15f,
    val skipBackSeconds: Int = 10,
    val skipForwardSeconds: Int = 30,
    val autoRewindOnResumeSeconds: Int = 5,
    val autoplayEnabled: Boolean = true,
    val eqEnabled: Boolean = false,
    val eqPresetIndex: Int = 0,
    val eqBandLevels: ImmutableList<Int> = persistentListOf(0, 0, 0, 0, 0),
    val bassBoostStrength: Int = 0,
    val loudnessGainMb: Int = 0,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val shakeToExtendSleep: Boolean = true,
    val localFolderUris: ImmutableList<String> = persistentListOf(),
    val podcastAutoDownload: Boolean = false,
)

@Immutable
data class SearchResults(
    val query: String = "",
    val music: ImmutableList<AudioItem> = persistentListOf(),
    val musicCollections: ImmutableList<CollectionItem> = persistentListOf(),
    val radio: ImmutableList<AudioItem> = persistentListOf(),
    val podcasts: ImmutableList<CollectionItem> = persistentListOf(),
    val audiobooks: ImmutableList<CollectionItem> = persistentListOf(),
    val local: ImmutableList<AudioItem> = persistentListOf(),
    val isLoading: Boolean = false,
    val error: String? = null,
)
