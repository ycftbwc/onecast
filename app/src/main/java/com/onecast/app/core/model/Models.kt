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
    LOSSLESS_HIGH("Highest Available", "High", 1000),
    HIGH_192("High (192 kbps)", "192k", 192),
    MEDIUM_128("Balanced (128 kbps)", "128k", 128),
    DATA_SAVER_64("Data Saver (64 kbps)", "64k", 64),
}

@Serializable
enum class AppThemeMode(val label: String) {
    DARK("Studio Dark"),
    AMOLED("AMOLED Black"),
    LIGHT("Daylight"),
}

@Serializable
enum class StartTabOption(val label: String) {
    HOME("Home"),
    DISCOVER("Directory"),
    LIBRARY("Library"),
    OFFLINE("Offline"),
}

@Serializable
enum class PlaylistTapAction(val label: String) {
    PLAY_COLLECTION("Play from here (queue collection)"),
    PLAY_SINGLE("Play tapped track only"),
    ADD_TO_QUEUE("Add tapped track to queue"),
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
    val artistId: String = "",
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
    val isPinned: Boolean = false,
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
    val tags: String = "",
)

@Immutable
data class CollectionDetail(
    val collection: CollectionItem,
    val items: ImmutableList<AudioItem> = persistentListOf(),
    val metadataChips: ImmutableList<String> = persistentListOf(),
)

@Immutable
@Serializable
data class ArtistSummary(
    val id: String,
    val name: String,
    val subtitle: String = "",
    val artworkUrl: String = "",
)

@Immutable
data class ArtistDetail(
    val id: String,
    val name: String,
    val subtitle: String = "",
    val description: String = "",
    val artworkUrl: String = "",
    val topSongs: ImmutableList<AudioItem> = persistentListOf(),
    val albums: ImmutableList<CollectionItem> = persistentListOf(),
    val singles: ImmutableList<CollectionItem> = persistentListOf(),
    val relatedArtists: ImmutableList<ArtistSummary> = persistentListOf(),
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
@Serializable
data class SponsorSegment(
    val startMs: Long,
    val endMs: Long,
    val category: String,
)

@Immutable
data class TrackVoteCounts(
    val likes: Long = 0L,
    val dislikes: Long = 0L,
    val viewCount: Long = 0L,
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
    val cacheLimitBytes: Long = CACHE_UNLIMITED,
    val downloadWifiOnly: Boolean = true,
    val loudnessNormalization: Boolean = false,
    val disableDrcAudio: Boolean = false,
    val skipSilence: Boolean = false,
    val defaultMusicSpeed: Float = 1.0f,
    val defaultPodcastSpeed: Float = 1.25f,
    val defaultAudiobookSpeed: Float = 1.15f,
    val playbackPitch: Float = 1.0f,
    val skipBackSeconds: Int = 10,
    val skipForwardSeconds: Int = 30,
    val autoRewindOnResumeSeconds: Int = 5,
    val autoplayEnabled: Boolean = true,
    val noAutomaticMix: Boolean = false,
    val eqEnabled: Boolean = false,
    val eqPresetIndex: Int = 0,
    val eqBandLevels: ImmutableList<Int> = persistentListOf(0, 0, 0, 0, 0),
    val bassBoostStrength: Int = 0,
    val virtualizerStrength: Int = 0,
    val loudnessGainMb: Int = 0,
    val crossfadeSeconds: Int = 0,
    val rememberRepeatMode: Boolean = true,
    val rememberShuffleState: Boolean = true,
    val savedRepeatMode: Int = 0,
    val savedShuffleEnabled: Boolean = false,
    val pauseWhenMuted: Boolean = false,
    val disableAudioDucking: Boolean = false,
    val showMiniPlayerPrevNext: Boolean = false,
    val swipeDownToDismissMiniPlayer: Boolean = true,
    val disableSwipeToChangeTrack: Boolean = false,
    val sponsorBlockEnabled: Boolean = true,
    val returnDislikeEnabled: Boolean = true,
    val sanitizeSharedLinks: Boolean = true,
    val smartDownloadsEnabled: Boolean = false,
    val smartDownloadsLimit: Int = 25,
    val forcePortrait: Boolean = false,
    val alwaysFullscreen: Boolean = false,
    val keepScreenOnLyrics: Boolean = true,
    val startTab: StartTabOption = StartTabOption.HOME,
    val playlistTapAction: PlaylistTapAction = PlaylistTapAction.PLAY_COLLECTION,
    val listenBrainzToken: String = "",
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val shakeToExtendSleep: Boolean = true,
    val localFolderUris: ImmutableList<String> = persistentListOf(),
    val podcastAutoDownload: Boolean = false,
) {
    companion object {
        const val CACHE_UNLIMITED = -1L
    }
}

@Immutable
data class SearchResults(
    val query: String = "",
    val music: ImmutableList<AudioItem> = persistentListOf(),
    val artists: ImmutableList<ArtistSummary> = persistentListOf(),
    val musicCollections: ImmutableList<CollectionItem> = persistentListOf(),
    val radio: ImmutableList<AudioItem> = persistentListOf(),
    val podcasts: ImmutableList<CollectionItem> = persistentListOf(),
    val audiobooks: ImmutableList<CollectionItem> = persistentListOf(),
    val local: ImmutableList<AudioItem> = persistentListOf(),
    val isLoading: Boolean = false,
    val error: String? = null,
)
