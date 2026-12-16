package com.onecast.app.data.source.music

import com.onecast.app.core.model.ArtistDetail
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.AudioQuality
import com.onecast.app.core.network.NetworkModule
import com.onecast.app.core.util.DiagnosticLog
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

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
    val isWebClient: Boolean = false,
)

class InnerTubeClient(
    @Suppress("unused") private val httpClient: OkHttpClient,
    private val probeHttpClient: OkHttpClient = httpClient,
) {
    private val streamCache = ConcurrentHashMap<String, ResolvedStream>()
    private val likeCountCache = ConcurrentHashMap<String, String>()
    private val apiClient = probeHttpClient.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cachedVisitorData: String? = null

    @Volatile
    private var visitorFetchedAtMs: Long = 0L

    companion object {
        private const val MUSIC_API_BASE = "https://music.youtube.com/youtubei/v1"
        private const val PLAYER_API_BASE = "https://youtubei.googleapis.com/youtubei/v1"
        private const val WWW_API_BASE = "https://www.youtube.com/youtubei/v1"
        private const val ORIGIN = "https://music.youtube.com"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private val VISITOR_REGEX = Regex("\"(Cg[a-zA-Z0-9_%-]{10,})\"")
        private const val CPN_CHARS = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_"
        private val SECURE_RANDOM = SecureRandom()

        val WEB_REMIX = InnerTubeProfile(
            clientName = "WEB_REMIX",
            clientVersion = "1.20250303.01.00",
            clientId = "67",
            userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0",
            isWebClient = true,
        )

        val WEB_DESKTOP = InnerTubeProfile(
            clientName = "WEB",
            clientVersion = "2.20250303.01.00",
            clientId = "1",
            userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0",
            isWebClient = true,
        )

        // Direct YouTube InnerTube player clients only (zero third-party proxies).
        val STREAM_FALLBACK_CLIENTS = listOf(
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

    private fun generateCpn(): String = buildString(16) {
        repeat(16) {
            append(CPN_CHARS[SECURE_RANDOM.nextInt(CPN_CHARS.length)])
        }
    }

    fun invalidateVisitorData() {
        cachedVisitorData = null
        visitorFetchedAtMs = 0L
    }

    fun invalidateAllStreams() {
        streamCache.clear()
    }

    fun invalidateStream(videoId: String) {
        val cleanId = videoId.removePrefix("yt_")
        streamCache.keys.filter { it.startsWith("${cleanId}_") }.forEach { streamCache.remove(it) }
    }

    private fun getOrFetchVisitorData(forceRefresh: Boolean = false): String? {
        val now = System.currentTimeMillis()
        val existing = cachedVisitorData
        if (!forceRefresh && !existing.isNullOrBlank() && now - visitorFetchedAtMs < 2L * 3600L * 1000L) {
            return existing
        }

        val iosProfile = STREAM_FALLBACK_CLIENTS.first { it.clientName == "IOS" }
        val visitorReqBody = buildJsonObject {
            putContext(iosProfile, null)
        }.toString()
        val minted = postJson("$PLAYER_API_BASE/visitor_id?prettyPrint=false", iosProfile, visitorReqBody, null)
            ?.let { raw ->
                runCatching {
                    NetworkModule.json.parseToJsonElement(raw).jsonObject["responseContext"]?.jsonObject
                        ?.get("visitorData")?.jsonPrimitive?.contentOrNull
                }.getOrNull()
            }?.takeIf { it.isNotBlank() }

        val fetched = minted ?: runCatching {
            val req = Request.Builder()
                .url("https://music.youtube.com/sw.js_data")
                .header("User-Agent", WEB_REMIX.userAgent)
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            apiClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val txt = resp.body?.string() ?: return@use null
                VISITOR_REGEX.find(txt)?.groupValues?.get(1)
            }
        }.getOrNull()

        if (!fetched.isNullOrBlank()) {
            cachedVisitorData = fetched
            visitorFetchedAtMs = now
            DiagnosticLog.log("InnerTube", "Refreshed visitorData (${fetched.take(16)}...)")
        }
        return fetched ?: existing
    }

    private fun postMusicWithRetry(endpoint: String, buildBody: (String?) -> String): String? {
        val v1 = getOrFetchVisitorData(forceRefresh = false)
        postJson("$MUSIC_API_BASE/$endpoint", WEB_REMIX, buildBody(v1), v1)?.let { return it }
        invalidateVisitorData()
        val v2 = getOrFetchVisitorData(forceRefresh = true)
        return postJson("$MUSIC_API_BASE/$endpoint", WEB_REMIX, buildBody(v2), v2)
    }

    suspend fun searchMusic(query: String, songsOnly: Boolean = false): MusicBrowseResult = withContext(Dispatchers.IO) {
        fun buildSearchBody(visitor: String?) = buildJsonObject {
            putContext(WEB_REMIX, visitor)
            put("query", query)
            if (songsOnly) {
                put("params", "EgWKAQIIAWoMEAMQBBAJEAoQBRAV")
            }
        }.toString()

        val json1 = postMusicWithRetry("search?prettyPrint=false", ::buildSearchBody)
        val parsed1 = json1?.let { InnerTubeParser.parseSearchResponse(it) }
        if (parsed1 != null && (parsed1.tracks.isNotEmpty() || parsed1.collections.isNotEmpty() || parsed1.artists.isNotEmpty())) {
            return@withContext parsed1
        }
        invalidateVisitorData()
        val freshVisitor = getOrFetchVisitorData(forceRefresh = true)
        val json2 = postJson("$MUSIC_API_BASE/search?prettyPrint=false", WEB_REMIX, buildSearchBody(freshVisitor), freshVisitor)
        json2?.let { InnerTubeParser.parseSearchResponse(it) } ?: parsed1 ?: MusicBrowseResult(emptyList(), emptyList())
    }

    suspend fun getHomeOrCharts(browseId: String = "FEmusic_charts"): MusicBrowseResult = withContext(Dispatchers.IO) {
        val json = postMusicWithRetry("browse?prettyPrint=false") { visitor ->
            buildJsonObject {
                putContext(WEB_REMIX, visitor)
                put("browseId", browseId)
            }.toString()
        } ?: return@withContext MusicBrowseResult(emptyList(), emptyList())
        InnerTubeParser.parseBrowseDetailResponse(json, browseId)
    }

    suspend fun getCollectionDetail(browseId: String): MusicBrowseResult = withContext(Dispatchers.IO) {
        val cleanId = browseId.removePrefix("ytcol_")
        val json = postMusicWithRetry("browse?prettyPrint=false") { visitor ->
            buildJsonObject {
                putContext(WEB_REMIX, visitor)
                put("browseId", cleanId)
            }.toString()
        } ?: return@withContext MusicBrowseResult(emptyList(), emptyList())
        InnerTubeParser.parseBrowseDetailResponse(json, "ytcol_$cleanId")
    }

    suspend fun getArtistDetail(artistId: String, artistName: String): ArtistDetail = withContext(Dispatchers.IO) {
        var resolvedBrowseId = artistId.takeIf { it.startsWith("UC") }
        var fallbackSearchResult: MusicBrowseResult? = null
        if (resolvedBrowseId == null && artistName.isNotBlank()) {
            val res = searchMusic(artistName)
            fallbackSearchResult = res
            resolvedBrowseId = res.artists.firstOrNull { it.name.equals(artistName, ignoreCase = true) }?.id
                ?: res.artists.firstOrNull()?.id
                ?: res.tracks.firstOrNull { it.artistId.startsWith("UC") }?.artistId
        }
        if (!resolvedBrowseId.isNullOrBlank()) {
            val json = postMusicWithRetry("browse?prettyPrint=false") { visitor ->
                buildJsonObject {
                    putContext(WEB_REMIX, visitor)
                    put("browseId", resolvedBrowseId)
                }.toString()
            }
            if (json != null) {
                val parsed = InnerTubeParser.parseArtistDetailResponse(json, resolvedBrowseId, artistName)
                if (parsed.topSongs.isNotEmpty() || parsed.albums.isNotEmpty() || parsed.singles.isNotEmpty()) {
                    return@withContext parsed
                }
            }
        }
        val searchRes = fallbackSearchResult ?: if (artistName.isNotBlank()) {
            searchMusic(artistName)
        } else {
            MusicBrowseResult(emptyList(), emptyList())
        }
        ArtistDetail(
            id = artistId.ifBlank { "artist_${artistName.hashCode()}" },
            name = artistName.ifBlank { "Artist" },
            subtitle = if (searchRes.tracks.isNotEmpty()) "${searchRes.tracks.size} tracks found" else "",
            artworkUrl = searchRes.tracks.firstOrNull()?.artworkUrl.orEmpty(),
            topSongs = searchRes.tracks.toImmutableList(),
            albums = searchRes.collections.toImmutableList(),
        )
    }

    suspend fun getRadioQueue(videoId: String): List<AudioItem> = withContext(Dispatchers.IO) {
        val cleanId = videoId.removePrefix("yt_")
        val json = postMusicWithRetry("next?prettyPrint=false") { visitor ->
            buildJsonObject {
                putContext(WEB_REMIX, visitor)
                put("videoId", cleanId)
                put("playlistId", "RDAMVM$cleanId")
                put("isAudioOnly", true)
            }.toString()
        } ?: return@withContext emptyList()
        InnerTubeParser.parseNextRadioResponse(json)
    }

    suspend fun fetchLikeCountText(videoId: String): String = withContext(Dispatchers.IO) {
        val cleanId = videoId.removePrefix("yt_")
        likeCountCache[cleanId]?.let { return@withContext it }
        val body = buildJsonObject {
            putContext(WEB_DESKTOP, null)
            put("videoId", cleanId)
        }.toString()
        val json = postJson("$WWW_API_BASE/next?prettyPrint=false", WEB_DESKTOP, body, null) ?: return@withContext ""
        val parsed = InnerTubeParser.parseNativeLikeCount(json)
        if (parsed.isNotBlank()) likeCountCache[cleanId] = parsed
        parsed
    }

    suspend fun resolveAudioStream(videoId: String, quality: AudioQuality = AudioQuality.LOSSLESS_HIGH): ResolvedStream? {
        val cleanId = videoId.removePrefix("yt_")
        val cacheKey = "${cleanId}_${quality.name}"
        val cached = streamCache[cacheKey]
        if (cached != null && System.currentTimeMillis() < cached.expiresAtMs) {
            return cached
        }
        return withContext(Dispatchers.IO) {
            resolveWithClients(cleanId, cacheKey, quality, forceFreshVisitor = false)
                ?: run {
                    invalidateVisitorData()
                    resolveWithClients(cleanId, cacheKey, quality, forceFreshVisitor = true)
                }
        }
    }

    private fun resolveWithClients(
        cleanId: String,
        cacheKey: String,
        quality: AudioQuality,
        forceFreshVisitor: Boolean,
    ): ResolvedStream? {
        val visitor = getOrFetchVisitorData(forceRefresh = forceFreshVisitor)
        for (profile in STREAM_FALLBACK_CLIENTS) {
            val body = buildJsonObject {
                putContext(profile, visitor)
                put("videoId", cleanId)
                put("cpn", generateCpn())
                put("contentCheckOk", true)
                put("racyCheckOk", true)
            }.toString()
            val raw = postJson("$PLAYER_API_BASE/player?prettyPrint=false", profile, body, visitor) ?: continue
            val candidates = InnerTubeParser.selectAudioFormatCandidates(raw, quality, profile.userAgent).take(3)
            for (candidate in candidates) {
                if (candidate.isHls || verifyStreamReachable(candidate.url, profile.userAgent)) {
                    streamCache[cacheKey] = candidate
                    DiagnosticLog.log(
                        "InnerTube",
                        "Resolved $cleanId via ${profile.clientName} (${candidate.bitrateKbps} kbps, ${candidate.mimeType}, hls=${candidate.isHls})",
                    )
                    return candidate
                }
            }
            DiagnosticLog.log("InnerTube", "Client ${profile.clientName} had no reachable audio for $cleanId")
        }
        DiagnosticLog.log("InnerTube", "All player clients failed for $cleanId (fresh=$forceFreshVisitor)")
        return null
    }

    private fun verifyStreamReachable(url: String, userAgent: String): Boolean = runCatching {
        val probeClient = apiClient.newBuilder().callTimeout(8, TimeUnit.SECONDS).build()
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Range", "bytes=0-1")
            .build()
        probeClient.newCall(req).execute().use { resp ->
            resp.code in 200..299 || resp.code == 416
        }
    }.getOrDefault(false)

    private fun kotlinx.serialization.json.JsonObjectBuilder.putContext(profile: InnerTubeProfile, visitorData: String?) {
        putJsonObject("context") {
            putJsonObject("client") {
                put("clientName", profile.clientName)
                put("clientVersion", profile.clientVersion)
                put("hl", "en")
                put("gl", "US")
                visitorData?.let { put("visitorData", it) }
                profile.osName?.let { put("osName", it) }
                profile.osVersion?.let { put("osVersion", it) }
                profile.deviceMake?.let { put("deviceMake", it) }
                profile.deviceModel?.let { put("deviceModel", it) }
                profile.androidSdkVersion?.let { put("androidSdkVersion", it) }
            }
        }
    }

    private fun postJson(url: String, profile: InnerTubeProfile, body: String, visitorData: String?): String? {
        val builder = Request.Builder()
            .url(url)
            .post(body.toRequestBody(JSON_MEDIA))
            .header("User-Agent", profile.userAgent)
            .header("X-YouTube-Client-Name", profile.clientId)
            .header("X-YouTube-Client-Version", profile.clientVersion)
            .header("Accept", "application/json")
        if (!visitorData.isNullOrBlank()) {
            builder.header("X-Goog-Visitor-Id", visitorData)
        }
        if (profile.isWebClient) {
            builder.header("Origin", ORIGIN)
            builder.header("Referer", "$ORIGIN/")
        }
        return runCatching {
            apiClient.newCall(builder.build()).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else {
                    DiagnosticLog.log("InnerTube", "HTTP ${resp.code} on ${profile.clientName}")
                    null
                }
            }
        }.onFailure {
            DiagnosticLog.log("InnerTube", "Network error ${it.message}")
        }.getOrNull()
    }
}
