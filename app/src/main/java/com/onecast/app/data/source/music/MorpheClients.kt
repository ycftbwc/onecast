package com.onecast.app.data.source.music

import com.onecast.app.core.model.SponsorSegment
import com.onecast.app.core.model.TrackVoteCounts
import com.onecast.app.core.network.NetworkModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.ConcurrentHashMap

@Serializable
internal data class SponsorSegmentDto(
    val category: String = "",
    val segment: List<Double> = emptyList(),
)

@Serializable
internal data class RydResponseDto(
    val likes: Long = 0L,
    val dislikes: Long = 0L,
    val viewCount: Long = 0L,
)

object SponsorBlockParser {
    fun parseSegments(rawJson: String): List<SponsorSegment> {
        val list = runCatching { NetworkModule.json.decodeFromString<List<SponsorSegmentDto>>(rawJson) }
            .getOrNull() ?: return emptyList()
        return list.mapNotNull { dto ->
            if (dto.segment.size < 2) return@mapNotNull null
            val startMs = (dto.segment[0] * 1000.0).toLong()
            val endMs = (dto.segment[1] * 1000.0).toLong()
            if (endMs <= startMs) return@mapNotNull null
            SponsorSegment(startMs = startMs, endMs = endMs, category = dto.category)
        }.sortedBy { it.startMs }
    }

    fun findActiveSegment(segments: List<SponsorSegment>, positionMs: Long): SponsorSegment? =
        segments.firstOrNull { positionMs in it.startMs until (it.endMs - 400L) }
}

class SponsorBlockClient(private val httpClient: OkHttpClient) {
    private val cache = ConcurrentHashMap<String, List<SponsorSegment>>()

    suspend fun getSegments(videoId: String): List<SponsorSegment> {
        val cleanId = videoId.removePrefix("yt_")
        cache[cleanId]?.let { return it }
        return withContext(Dispatchers.IO) {
            val url = "https://sponsor.ajay.app/api/skipSegments?videoID=$cleanId&categories=[%22music_offtopic%22,%22sponsor%22,%22intro%22,%22outro%22,%22selfpromo%22,%22interaction%22]"
            val req = Request.Builder().url(url).build()
            val parsed = runCatching {
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use emptyList()
                    val body = resp.body?.string() ?: return@use emptyList()
                    SponsorBlockParser.parseSegments(body)
                }
            }.getOrDefault(emptyList())
            cache[cleanId] = parsed
            parsed
        }
    }
}

class ReturnYouTubeDislikeClient(private val httpClient: OkHttpClient) {
    private val cache = ConcurrentHashMap<String, TrackVoteCounts>()

    suspend fun getVotes(videoId: String): TrackVoteCounts? {
        val cleanId = videoId.removePrefix("yt_")
        cache[cleanId]?.let { return it }
        return withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("https://returnyoutubedislikeapi.com/Votes?videoId=$cleanId")
                .build()
            val res = runCatching {
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string() ?: return@use null
                    val dto = NetworkModule.json.decodeFromString<RydResponseDto>(body)
                    TrackVoteCounts(likes = dto.likes, dislikes = dto.dislikes, viewCount = dto.viewCount)
                }
            }.getOrNull()
            if (res != null) cache[cleanId] = res
            res
        }
    }
}

class ListenBrainzScrobbler(private val httpClient: OkHttpClient) {
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    suspend fun submitListen(token: String, trackName: String, artistName: String, albumName: String?) = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank() || trackName.isBlank()) return@withContext
        val payload = buildJsonObject {
            put("listen_type", "single")
            put("payload", buildJsonArray {
                add(
                    buildJsonObject {
                        put("listened_at", System.currentTimeMillis() / 1000L)
                        putJsonObject("track_metadata") {
                            put("artist_name", artistName.ifBlank { "Unknown" })
                            put("track_name", trackName)
                            if (!albumName.isNullOrBlank()) put("release_name", albumName)
                        }
                    },
                )
            })
        }.toString()

        runCatching {
            val req = Request.Builder()
                .url("https://api.listenbrainz.org/1/submit-listens")
                .header("Authorization", "Token $cleanToken")
                .post(payload.toRequestBody(JSON_MEDIA))
                .build()
            httpClient.newCall(req).execute().close()
        }
    }
}

object LinkSanitizer {
    private val TRACKING_PARAMS = setOf("si", "feature", "pp", "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "fbclid", "gclid", "igshid")

    fun clean(rawUrl: String): String {
        val parsed = rawUrl.trim().toHttpUrlOrNull() ?: return rawUrl.trim()
        val builder = parsed.newBuilder()
        var changed = false
        for (name in parsed.queryParameterNames) {
            if (name.lowercase() in TRACKING_PARAMS || name.lowercase().startsWith("utm_")) {
                builder.removeAllQueryParameters(name)
                changed = true
            }
        }
        return if (changed) builder.build().toString() else rawUrl.trim()
    }
}

object ExternalMusicLinkResolver {
    fun isExternalMusicServiceUrl(url: String): Boolean {
        val lower = url.lowercase()
        return "open.spotify.com/" in lower ||
            "music.apple.com/" in lower ||
            "deezer.com/" in lower ||
            "tidal.com/" in lower
    }

    suspend fun extractSearchQueryFromUrl(httpClient: OkHttpClient, url: String): String? = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).build()
        val html = runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string()?.take(32768) else null
            }
        }.getOrNull() ?: return@withContext null

        val ogTitle = Regex("<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)
        val ogDesc = Regex("<meta[^>]+property=[\"']og:description[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)
        val titleTag = Regex("<title>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.get(1)

        val raw = ogTitle ?: titleTag ?: return@withContext null
        val cleaned = raw
            .replace(" - song and lyrics by ", " ")
            .replace(" | Spotify", "")
            .replace(" on Apple Music", "")
            .replace(" - Deezer", "")
            .replace(" - TIDAL", "")
            .replace("&amp;", "&")
            .replace("&#39;", "'")
            .trim()
        val artistHint = ogDesc?.substringBefore("·")?.trim().orEmpty()
        if (artistHint.isNotBlank() && artistHint.length < 40 && !cleaned.contains(artistHint, ignoreCase = true)) {
            "$cleaned $artistHint"
        } else {
            cleaned.takeIf { it.isNotBlank() }
        }
    }
}
