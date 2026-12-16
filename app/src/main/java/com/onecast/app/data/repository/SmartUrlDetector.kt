package com.onecast.app.data.repository

sealed interface DetectedUrl {
    data class YouTubeMusicTrack(val videoId: String, val originalUrl: String) : DetectedUrl
    data class YouTubeMusicPlaylist(val playlistId: String, val originalUrl: String) : DetectedUrl
    data class RadioPlaylistOrStream(val url: String) : DetectedUrl
    data class LibriVoxBook(val url: String) : DetectedUrl
    data class PodcastRssFeed(val url: String) : DetectedUrl
}

object SmartUrlDetector {
    fun classify(rawUrl: String): DetectedUrl? {
        val url = rawUrl.trim()
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return null
        }
        val lower = url.lowercase()

        if ("youtube.com" in lower || "youtu.be" in lower) {
            val listId = Regex("[?&]list=([a-zA-Z0-9_-]+)").find(url)?.groupValues?.get(1)
            val videoId = Regex("[?&]v=([a-zA-Z0-9_-]{11})").find(url)?.groupValues?.get(1)
                ?: Regex("youtu\\.be/([a-zA-Z0-9_-]{11})").find(url)?.groupValues?.get(1)
            return when {
                !videoId.isNullOrBlank() -> DetectedUrl.YouTubeMusicTrack(videoId, url)
                !listId.isNullOrBlank() -> DetectedUrl.YouTubeMusicPlaylist(listId, url)
                else -> null
            }
        }

        if (lower.endsWith(".m3u") || lower.endsWith(".m3u8") || lower.endsWith(".pls") ||
            lower.endsWith(".asx") || lower.endsWith(".xspf") ||
            lower.endsWith(".aac") || lower.endsWith(".ogg") ||
            lower.contains(":8000") || lower.contains("stream") || lower.contains("icecast") || lower.contains("shoutcast")
        ) {
            return DetectedUrl.RadioPlaylistOrStream(url)
        }

        if ("librivox.org" in lower) {
            return DetectedUrl.LibriVoxBook(url)
        }

        return DetectedUrl.PodcastRssFeed(url)
    }
}
