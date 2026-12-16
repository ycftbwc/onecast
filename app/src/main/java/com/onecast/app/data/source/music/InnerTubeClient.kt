package com.onecast.app.data.source.music

import com.onecast.app.core.model.ArtistDetail
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.AudioQuality
import com.onecast.app.core.util.DiagnosticLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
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
    val profileId: String,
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
    private data class ClientHealth(
        val consecutiveFailures: Int = 0,
        val cooldownUntilMs: Long = 0L,
    )

    private val streamCache = ConcurrentHashMap<String, ResolvedStream>()
    private val likeCountCache = ConcurrentHashMap<String, String>()
    private val clientHealth = ConcurrentHashMap<String, ClientHealth>()
    private val apiClient = probeHttpClient.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()
    private val rangeProbeClient = apiClient.newBuilder()
        .callTimeout(8, TimeUnit.SECONDS)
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
        private val WATCH_VISITOR_REGEX = Regex("\"VISITOR_DATA\"\\s*:\\s*\"([^\"]+)\"")
        private val CONTENT_RANGE_TOTAL_REGEX = Regex("bytes\\s+\\d+-\\d+/(\\d+)", RegexOption.IGNORE_CASE)
        private const val CPN_CHARS = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_"
        private val SECURE_RANDOM = SecureRandom()
        private const val COOLDOWN_THRESHOLD = 2
        private const val COOLDOWN_MS = 5 * 60_000L

        val WEB_REMIX = InnerTubeProfile(
            profileId = "WEB_REMIX",
            clientName = "WEB_REMIX",
            clientVersion = "1.20260707.12.00",
            clientId = "67",
            userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0",
            isWebClient = true,
        )

        val WEB_DESKTOP = InnerTubeProfile(
            profileId = "WEB_DESKTOP",
            clientName = "WEB",
            clientVersion = "2.20260708.00.00",
            clientId = "1",
            userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0",
            isWebClient = true,
        )

        // Direct YouTube InnerTube player clients only (zero third-party proxies), ranked per innertubex 2026 benchmarks.
        val STREAM_FALLBACK_CLIENTS = listOf(
            InnerTubeProfile(
                profileId = "VISIONOS_0_1",
                clientName = "VISIONOS",
                clientVersion = "0.1",
                clientId = "101",
                userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_6) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Safari/605.1.15",
                osName = "VISION_OS",
                osVersion = "1.3",
                deviceMake = "Apple",
                deviceModel = "RealityDevice14,1",
            ),
            InnerTubeProfile(
                profileId = "VISIONOS_1_02",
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
                profileId = "ANDROID_KIDS",
                clientName = "ANDROID_KIDS",
                clientVersion = "7.36.1",
                clientId = "18",
                userAgent = "com.google.android.apps.youtube.kids/7.36.1 (Linux; U; Android 11) gzip",
                osName = "Android",
                osVersion = "11",
                androidSdkVersion = "30",
            ),
            InnerTubeProfile(
                profileId = "IOS_PRODUCER",
                clientName = "IOS_PRODUCER",
                clientVersion = "0.10",
                clientId = "92",
                userAgent = "com.google.ios.youtubeproducer/0.10 (iPhone16,2; U; CPU iOS 18_6_2 like Mac OS X;)",
                osName = "iPhone",
                osVersion = "18.6.2.22G100",
                deviceMake = "Apple",
                deviceModel = "iPhone16,2",
            ),
            InnerTubeProfile(
                profileId = "ANDROID_VR_1_65_10",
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

    private fun fetchVisitorFromUrl(url: String, regex: Regex): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", WEB_REMIX.userAgent)
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()
        apiClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val txt = resp.body?.string() ?: return@use null
            regex.find(txt)?.groupValues?.get(1)
        }
    }.getOrNull()

    private fun getOrFetchVisitorData(forceRefresh: Boolean = false): String? {
        val now = System.currentTimeMillis()
        val existing = cachedVisitorData
        if (!forceRefresh && !existing.isNullOrBlank() && now - visitorFetchedAtMs < 2L * 3600L * 1000L) {
            return existing
        }

        val fetched = fetchVisitorFromUrl("https://music.youtube.com/sw.js_data", VISITOR_REGEX)
            ?: fetchVisitorFromUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ", WATCH_VISITOR_REGEX)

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
            topSongs = searchRes.tracks,
            albums = searchRes.collections,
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

    private fun orderedClients(): List<InnerTubeProfile> {
        val now = System.currentTimeMillis()
        val (healthy, cooledDown) = STREAM_FALLBACK_CLIENTS.partition { profile ->
            (clientHealth[profile.profileId]?.cooldownUntilMs ?: 0L) <= now
        }
        return healthy + cooledDown
    }

    private fun recordClientResult(profileId: String, success: Boolean) {
        if (success) {
            clientHealth.remove(profileId)
            return
        }
        val prev = clientHealth[profileId] ?: ClientHealth()
        val nextFails = prev.consecutiveFailures + 1
        val cooldownUntil = if (nextFails >= COOLDOWN_THRESHOLD) System.currentTimeMillis() + COOLDOWN_MS else 0L
        clientHealth[profileId] = ClientHealth(nextFails, cooldownUntil)
    }

    private fun resolveWithClients(
        cleanId: String,
        cacheKey: String,
        quality: AudioQuality,
        forceFreshVisitor: Boolean,
    ): ResolvedStream? {
        val visitor = getOrFetchVisitorData(forceRefresh = forceFreshVisitor)
        for (profile in orderedClients()) {
            val body = buildJsonObject {
                putContext(profile, visitor)
                put("videoId", cleanId)
                put("cpn", generateCpn())
                put("contentCheckOk", true)
                put("racyCheckOk", true)
            }.toString()
            val raw = postJson("$PLAYER_API_BASE/player?prettyPrint=false", profile, body, visitor)
            if (raw == null) {
                recordClientResult(profile.profileId, success = false)
                continue
            }
            val candidates = InnerTubeParser.selectAudioFormatCandidates(raw, quality, profile.userAgent).take(4)
            for (candidate in candidates) {
                if (candidate.isHls || verifyStreamReachable(candidate.url, profile.userAgent, candidate.contentLengthBytes)) {
                    streamCache[cacheKey] = candidate
                    recordClientResult(profile.profileId, success = true)
                    DiagnosticLog.log(
                        "InnerTube",
                        "Resolved $cleanId via ${profile.profileId} (${candidate.bitrateKbps} kbps, ${candidate.mimeType}, hls=${candidate.isHls})",
                    )
                    return candidate
                }
            }
            recordClientResult(profile.profileId, success = false)
            DiagnosticLog.log("InnerTube", "Client ${profile.profileId} had no reachable audio for $cleanId")
        }
        DiagnosticLog.log("InnerTube", "All player clients failed for $cleanId (fresh=$forceFreshVisitor)")
        return null
    }

    /** Two-range probe (head + >600KB offset) to catch PO-token-gated URLs that 403 after the initial 512 KiB/1 MiB slice. */
    private fun verifyStreamReachable(url: String, userAgent: String, hintedLength: Long): Boolean = runCatching {
        fun probeRange(start: Long, end: Long): Pair<Int, Long?> {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Range", "bytes=$start-$end")
                .build()
            rangeProbeClient.newCall(req).execute().use { resp ->
                val total = resp.header("Content-Range")
                    ?.let { CONTENT_RANGE_TOTAL_REGEX.find(it)?.groupValues?.get(1)?.toLongOrNull() }
                return resp.code to total
            }
        }

        val (headCode, headerTotal) = probeRange(0L, 1023L)
        if (headCode !in 200..299 && headCode != 416) return@runCatching false

        val totalBytes = (headerTotal ?: 0L).coerceAtLeast(hintedLength)
        if (headCode == 206 && totalBytes > 600_000L) {
            val tailStart = minOf(totalBytes - 1024L, 1_200_000L).coerceAtLeast(600_000L)
            val (tailCode, _) = probeRange(tailStart, tailStart + 1023L)
            return@runCatching tailCode in 200..299
        }
        true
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
                    DiagnosticLog.log("InnerTube", "HTTP ${resp.code} on ${profile.profileId}")
                    null
                }
            }
        }.onFailure {
            DiagnosticLog.log("InnerTube", "Network error on ${profile.profileId}: ${it.message}")
        }.getOrNull()
    }
}
