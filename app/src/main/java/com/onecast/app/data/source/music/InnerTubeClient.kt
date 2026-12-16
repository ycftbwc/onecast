package com.onecast.app.data.source.music

import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.AudioQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.ConcurrentHashMap

data class InnerTubeProfile(
    val clientName: String,
    val clientVersion: String,
    val clientId: String,
    val userAgent: String,
    val osName: String? = null,
    val osVersion: String? = null,
    val deviceMake: String? = null,
    val deviceModel: String? = null,
    val androidSdkVersion: String? = null,
)

class InnerTubeClient(private val httpClient: OkHttpClient) {
    private val streamCache = ConcurrentHashMap<String, ResolvedStream>()

    companion object {
        private const val API_BASE = "https://music.youtube.com/youtubei/v1"
        private const val ORIGIN = "https://music.youtube.com"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        val WEB_REMIX = InnerTubeProfile(
            clientName = "WEB_REMIX",
            clientVersion = "1.20260707.12.00",
            clientId = "67",
            userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0",
        )

        val STREAM_FALLBACK_CLIENTS = listOf(
            InnerTubeProfile(
                clientName = "VISIONOS",
                clientVersion = "1.02",
                clientId = "101",
                userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15",
                osName = "visionOS",
                osVersion = "26.5.23O471",
                deviceMake = "Apple",
                deviceModel = "RealityDevice17,1",
            ),
            InnerTubeProfile(
                clientName = "ANDROID_VR",
                clientVersion = "1.65.10",
                clientId = "28",
                userAgent = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
                osName = "Android",
                osVersion = "12L",
                deviceMake = "Oculus",
                deviceModel = "Quest 3",
                androidSdkVersion = "32",
            ),
            InnerTubeProfile(
                clientName = "ANDROID_VR",
                clientVersion = "1.61.48",
                clientId = "28",
                userAgent = "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12; en_US; Oculus Quest 3; Build/SQ3A.220605.009.A1)",
                osName = "Android",
                osVersion = "12",
                deviceMake = "Oculus",
                deviceModel = "Quest 3",
            ),
            InnerTubeProfile(
                clientName = "IOS",
                clientVersion = "20.10.4",
                clientId = "5",
                userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X)",
                osName = "iPhone",
                osVersion = "18.3.2.22D82",
                deviceMake = "Apple",
                deviceModel = "iPhone16,2",
            ),
        )
    }

    suspend fun searchMusic(query: String, songsOnly: Boolean = false): MusicBrowseResult = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            putContext(WEB_REMIX)
            put("query", query)
            if (songsOnly) {
                put("params", "EgWKAQIIAWoMEAMQBBAJEAoQBRAV")
            }
        }.toString()
        val json = postJson("$API_BASE/search?prettyPrint=false", WEB_REMIX, body) ?: return@withContext MusicBrowseResult(emptyList(), emptyList())
        InnerTubeParser.parseSearchResponse(json)
    }

    suspend fun getSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val body = buildJsonObject {
            putContext(WEB_REMIX)
            put("input", query)
        }.toString()
        val json = postJson("$API_BASE/music/get_search_suggestions?prettyPrint=false", WEB_REMIX, body) ?: return@withContext emptyList()
        InnerTubeParser.parseSearchSuggestions(json)
    }

    suspend fun getHomeOrCharts(browseId: String = "FEmusic_charts"): MusicBrowseResult = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            putContext(WEB_REMIX)
            put("browseId", browseId)
        }.toString()
        val json = postJson("$API_BASE/browse?prettyPrint=false", WEB_REMIX, body) ?: return@withContext MusicBrowseResult(emptyList(), emptyList())
        InnerTubeParser.parseBrowseDetailResponse(json, browseId)
    }

    suspend fun getCollectionDetail(browseId: String): MusicBrowseResult = withContext(Dispatchers.IO) {
        val cleanId = browseId.removePrefix("ytcol_")
        val body = buildJsonObject {
            putContext(WEB_REMIX)
            put("browseId", cleanId)
        }.toString()
        val json = postJson("$API_BASE/browse?prettyPrint=false", WEB_REMIX, body) ?: return@withContext MusicBrowseResult(emptyList(), emptyList())
        InnerTubeParser.parseBrowseDetailResponse(json, "ytcol_$cleanId")
    }

    suspend fun getRadioQueue(videoId: String): List<AudioItem> = withContext(Dispatchers.IO) {
        val cleanId = videoId.removePrefix("yt_")
        val body = buildJsonObject {
            putContext(WEB_REMIX)
            put("videoId", cleanId)
            put("playlistId", "RDAMVM$cleanId")
            put("isAudioOnly", true)
        }.toString()
        val json = postJson("$API_BASE/next?prettyPrint=false", WEB_REMIX, body) ?: return@withContext emptyList()
        InnerTubeParser.parseNextRadioResponse(json)
    }

    suspend fun resolveAudioStream(videoId: String, quality: AudioQuality = AudioQuality.LOSSLESS_HIGH): ResolvedStream? {
        val cleanId = videoId.removePrefix("yt_")
        val cacheKey = "${cleanId}_${quality.name}"
        val cached = streamCache[cacheKey]
        if (cached != null && System.currentTimeMillis() < cached.expiresAtMs) {
            return cached
        }
        return withContext(Dispatchers.IO) {
            for (profile in STREAM_FALLBACK_CLIENTS) {
                val body = buildJsonObject {
                    putContext(profile)
                    put("videoId", cleanId)
                    put("contentCheckOk", true)
                    put("racyCheckOk", true)
                }.toString()
                val raw = postJson("$API_BASE/player?prettyPrint=false", profile, body) ?: continue
                val resolved = InnerTubeParser.selectBestAudioFormat(raw, quality, profile.userAgent)
                if (resolved != null) {
                    streamCache[cacheKey] = resolved
                    return@withContext resolved
                }
            }
            null
        }
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putContext(profile: InnerTubeProfile) {
        putJsonObject("context") {
            putJsonObject("client") {
                put("clientName", profile.clientName)
                put("clientVersion", profile.clientVersion)
                put("hl", "en")
                put("gl", "US")
                profile.osName?.let { put("osName", it) }
                profile.osVersion?.let { put("osVersion", it) }
                profile.deviceMake?.let { put("deviceMake", it) }
                profile.deviceModel?.let { put("deviceModel", it) }
                profile.androidSdkVersion?.let { put("androidSdkVersion", it) }
            }
        }
    }

    private fun postJson(url: String, profile: InnerTubeProfile, body: String): String? {
        val req = Request.Builder()
            .url(url)
            .post(body.toRequestBody(JSON_MEDIA))
            .header("User-Agent", profile.userAgent)
            .header("X-YouTube-Client-Name", profile.clientId)
            .header("X-YouTube-Client-Version", profile.clientVersion)
            .header("Origin", ORIGIN)
            .header("Referer", "$ORIGIN/")
            .header("Accept", "application/json")
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else null
            }
        }.getOrNull()
    }
}
