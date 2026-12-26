package com.onecast.app.data.source.music

import com.onecast.app.core.model.LyricsLine
import com.onecast.app.core.model.LyricsResult
import com.onecast.app.core.network.NetworkModule
import com.onecast.app.data.source.podcast.XmlHelper
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.w3c.dom.Element
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale

interface LyricsProvider {
    val id: String
    val displayName: String
    val supportsSynced: Boolean
    suspend fun fetch(query: TrackLyricsQuery, ctx: LyricsLookupContext): LyricsResult?
}

data class ItunesTrackMatch(
    val trackId: Long,
    val title: String,
    val artist: String,
    val durationSec: Int,
)

class LyricsLookupContext(private val client: OkHttpClient) {
    private val itunesMutex = Mutex()
    private var itunesLookedUp = false
    private var itunesMatch: ItunesTrackMatch? = null

    private val isrcMutex = Mutex()
    private var cachedIsrc: String? = null
    private var isrcResolvedFromApi = false

    suspend fun getItunesMatch(query: TrackLyricsQuery): ItunesTrackMatch? = itunesMutex.withLock {
        if (itunesLookedUp) return@withLock itunesMatch
        itunesLookedUp = true
        val term = listOf(query.cleanTitle, query.primaryArtist).filter { it.isNotBlank() }.joinToString(" ")
        if (term.isBlank()) return@withLock null
        val url = "https://itunes.apple.com/search?term=${ProviderHttp.enc(term)}&entity=song&limit=6"
        val body = runCatching { ProviderHttp.getString(client, url) }.getOrNull() ?: return@withLock null
        val results = ProviderHttp.parseObj(body)?.get("results")?.asArr() ?: return@withLock null
        var bestScore = LyricsTrackMatcher.MIN_MATCH_SCORE - 1
        var best: ItunesTrackMatch? = null
        for (el in results) {
            val obj = el.asObj() ?: continue
            val trackId = obj["trackId"]?.asLong() ?: continue
            val title = obj["trackName"]?.asStr().orEmpty()
            val artist = obj["artistName"]?.asStr().orEmpty()
            val durSec = ((obj["trackTimeMillis"]?.asLong() ?: 0L) / 1000L).toInt()
            val album = obj["collectionName"]?.asStr().orEmpty()
            val score = LyricsTrackMatcher.scoreCandidate(query, title, artist, durSec, album)
            if (score > bestScore) {
                bestScore = score
                best = ItunesTrackMatch(trackId, title, artist, durSec)
            }
        }
        itunesMatch = best
        best
    }

    suspend fun recordIsrc(rawIsrc: String?) {
        val clean = rawIsrc?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.length in 10..15 } ?: return
        isrcMutex.withLock {
            if (cachedIsrc == null) cachedIsrc = clean
        }
    }

    suspend fun getOrResolveIsrc(query: TrackLyricsQuery): String? = isrcMutex.withLock {
        cachedIsrc?.let { return@withLock it }
        if (isrcResolvedFromApi) return@withLock null
        isrcResolvedFromApi = true
        val q = listOf(query.cleanTitle, query.primaryArtist).filter { it.isNotBlank() }.joinToString(" ")
        if (q.isBlank()) return@withLock null

        // Primary free ISRC resolver: Deezer public API (credits.fm now requires auth).
        resolveIsrcViaDeezer(q, query)?.let {
            cachedIsrc = it
            return@withLock it
        }
        // Fallback: LyricsPlus songlist search.
        resolveIsrcViaLyricsPlus(q, query)?.let {
            cachedIsrc = it
            return@withLock it
        }
        null
    }

    private fun resolveIsrcViaDeezer(q: String, query: TrackLyricsQuery): String? {
        val searchBody = runCatching {
            ProviderHttp.getString(client, "https://api.deezer.com/search?q=${ProviderHttp.enc(q)}&limit=5")
        }.getOrNull() ?: return null
        val data = ProviderHttp.parseObj(searchBody)?.get("data")?.asArr() ?: return null
        var bestScore = LyricsTrackMatcher.MIN_MATCH_SCORE - 1
        var bestId = 0L
        for (el in data) {
            val obj = el.asObj() ?: continue
            val id = obj["id"]?.asLong() ?: continue
            val title = obj["title"]?.asStr().orEmpty()
            val artist = obj["artist"]?.asObj()?.get("name")?.asStr().orEmpty()
            val dur = obj["duration"]?.asInt() ?: 0
            val album = obj["album"]?.asObj()?.get("title")?.asStr().orEmpty()
            val score = LyricsTrackMatcher.scoreCandidate(query, title, artist, dur, album)
            if (score > bestScore) {
                bestScore = score
                bestId = id
            }
        }
        if (bestId <= 0L) return null
        val detailBody = runCatching {
            ProviderHttp.getString(client, "https://api.deezer.com/track/$bestId")
        }.getOrNull() ?: return null
        return ProviderHttp.parseObj(detailBody)?.get("isrc")?.asStr()?.trim()?.takeIf { it.length in 10..15 }
    }

    private fun resolveIsrcViaLyricsPlus(q: String, query: TrackLyricsQuery): String? {
        val body = runCatching {
            ProviderHttp.getString(client, "https://lyricsplus.binimum.org/v1/songlist/search?q=${ProviderHttp.enc(q)}")
        }.getOrNull() ?: return null
        val results = ProviderHttp.parseObj(body)?.get("results")?.asArr() ?: return null
        var bestScore = LyricsTrackMatcher.MIN_MATCH_SCORE - 1
        var bestIsrc: String? = null
        for (el in results) {
            val obj = el.asObj() ?: continue
            val isrc = obj["isrc"]?.asStr()?.trim().orEmpty()
            if (isrc.length !in 10..15) continue
            val title = obj["title"]?.asStr().orEmpty()
            val artist = obj["artist"]?.asStr().orEmpty()
            val dur = ((obj["durationMs"]?.asLong() ?: 0L) / 1000L).toInt()
            val score = LyricsTrackMatcher.scoreCandidate(query, title, artist, dur)
            if (score > bestScore) {
                bestScore = score
                bestIsrc = isrc
            }
        }
        return bestIsrc
    }
}

internal object ProviderHttp {
    const val BROWSER_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
    const val MOBILE_CHROME_UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0 Mobile Safari/537.36"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    fun enc(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

    fun getString(
        client: OkHttpClient,
        url: String,
        headers: Map<String, String> = emptyMap(),
    ): String? {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", headers["User-Agent"] ?: BROWSER_UA)
            .header("Accept", headers["Accept"] ?: "application/json, */*")
        headers.forEach { (k, v) -> if (k != "User-Agent" && k != "Accept") builder.header(k, v) }
        client.newCall(builder.build()).execute().use { resp ->
            val code = resp.code
            if (code == 429 || code >= 500) throw IOException("HTTP $code for $url")
            if (code !in 200..299) return null
            return resp.body?.string()?.takeIf { it.isNotEmpty() }
        }
    }

    fun postJson(
        client: OkHttpClient,
        url: String,
        jsonBody: String,
        headers: Map<String, String> = emptyMap(),
    ): String? {
        val builder = Request.Builder()
            .url(url)
            .post(jsonBody.toRequestBody(JSON_MEDIA))
            .header("User-Agent", headers["User-Agent"] ?: BROWSER_UA)
            .header("Accept", headers["Accept"] ?: "application/json, */*")
        headers.forEach { (k, v) -> if (k != "User-Agent" && k != "Accept") builder.header(k, v) }
        client.newCall(builder.build()).execute().use { resp ->
            val code = resp.code
            if (code == 429 || code >= 500) throw IOException("HTTP $code for $url")
            if (code !in 200..299) return null
            return resp.body?.string()?.takeIf { it.isNotEmpty() }
        }
    }

    fun postForm(
        client: OkHttpClient,
        url: String,
        params: Map<String, String>,
        headers: Map<String, String> = emptyMap(),
    ): String? {
        val form = FormBody.Builder().apply {
            params.forEach { (k, v) -> add(k, v) }
        }.build()
        val builder = Request.Builder()
            .url(url)
            .post(form)
            .header("User-Agent", headers["User-Agent"] ?: BROWSER_UA)
            .header("Accept", headers["Accept"] ?: "*/*")
        headers.forEach { (k, v) -> if (k != "User-Agent" && k != "Accept") builder.header(k, v) }
        client.newCall(builder.build()).execute().use { resp ->
            val code = resp.code
            if (code == 429 || code >= 500) throw IOException("HTTP $code for $url")
            if (code !in 200..299) return null
            return resp.body?.string()?.takeIf { it.isNotEmpty() }
        }
    }

    fun parseObj(raw: String?): JsonObject? =
        raw?.let { runCatching { NetworkModule.json.parseToJsonElement(it).jsonObject }.getOrNull() }

    fun parseArr(raw: String?): JsonArray? =
        raw?.let { runCatching { NetworkModule.json.parseToJsonElement(it).jsonArray }.getOrNull() }

    fun validateTtml(ttml: String, source: String, query: TrackLyricsQuery): LyricsResult? {
        val parsed = TtmlParser.parse(ttml)
        if (parsed.lines.isEmpty()) return null
        return LyricsTrackMatcher.validateLyrics(
            LyricsResult(syncedLines = parsed.lines, source = source),
            query,
            bodyDurationMs = parsed.bodyDurationMs,
        )
    }

    fun validateLrcOrPlain(
        syncedRaw: String?,
        plainRaw: String?,
        source: String,
        query: TrackLyricsQuery,
    ): LyricsResult? {
        if (!syncedRaw.isNullOrBlank()) {
            val lines = LrcParser.parse(syncedRaw)
            if (lines.isNotEmpty()) {
                val res = LyricsResult(
                    syncedLines = lines,
                    plainText = LrcParser.parsePlain(plainRaw),
                    source = source,
                )
                LyricsTrackMatcher.validateLyrics(res, query)?.let { return it }
            }
        }
        if (!plainRaw.isNullOrBlank()) {
            val plain = LrcParser.parsePlain(plainRaw)
            if (plain.isNotBlank()) {
                return LyricsTrackMatcher.validateLyrics(
                    LyricsResult(plainText = plain, source = source),
                    query,
                )
            }
        }
        return null
    }
}

private fun JsonElement?.asObj(): JsonObject? = this as? JsonObject
private fun JsonElement?.asArr(): JsonArray? = this as? JsonArray
private fun JsonElement?.asStr(): String? = (this as? JsonPrimitive)?.contentOrNull
private fun JsonElement?.asLong(): Long? = (this as? JsonPrimitive)?.longOrNull
private fun JsonElement?.asInt(): Int? = (this as? JsonPrimitive)?.intOrNull
private fun JsonElement?.asDouble(): Double? = (this as? JsonPrimitive)?.doubleOrNull
private fun JsonElement?.asBool(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull

private fun searchTerm(query: TrackLyricsQuery): String =
    listOf(query.cleanTitle, query.primaryArtist).filter { it.isNotBlank() }.joinToString(" ")

private fun artistFirstTerm(query: TrackLyricsQuery): String =
    listOf(query.primaryArtist, query.cleanTitle).filter { it.isNotBlank() }.joinToString(" ")

private fun walkJson(el: JsonElement, onObject: (JsonObject) -> Unit) {
    when (el) {
        is JsonObject -> {
            onObject(el)
            el.values.forEach { walkJson(it, onObject) }
        }
        is JsonArray -> el.forEach { walkJson(it, onObject) }
        is JsonPrimitive -> Unit
    }
}

// 1. Unison (crowdsourced Better Lyrics platform — TTML/LRC/plain)
internal class UnisonLyricsProvider(private val client: OkHttpClient) : LyricsProvider {
    override val id = "unison"
    override val displayName = "Unison"
    override val supportsSynced = true

    private val headers = mapOf("X-Key-ID" to "0".repeat(64))

    override suspend fun fetch(query: TrackLyricsQuery, ctx: LyricsLookupContext): LyricsResult? {
        if (!query.videoId.isNullOrBlank()) {
            val url = buildString {
                append("https://unison.betterlyrics.org/lyrics?v=").append(ProviderHttp.enc(query.videoId))
                if (query.cleanTitle.isNotBlank()) append("&song=").append(ProviderHttp.enc(query.cleanTitle))
                if (query.primaryArtist.isNotBlank()) append("&artist=").append(ProviderHttp.enc(query.primaryArtist))
                if (query.durationSec > 0) append("&duration=").append(query.durationSec)
                if (query.album.isNotBlank()) append("&album=").append(ProviderHttp.enc(query.album))
            }
            val data = ProviderHttp.parseObj(ProviderHttp.getString(client, url, headers))?.get("data")?.asObj()
            parseVariant(data, query)?.let { return it }
        }

        if (query.cleanTitle.isBlank()) return null
        val searchUrl = buildString {
            append("https://unison.betterlyrics.org/lyrics/search?song=").append(ProviderHttp.enc(query.cleanTitle))
            if (query.primaryArtist.isNotBlank()) append("&artist=").append(ProviderHttp.enc(query.primaryArtist))
            append("&limit=5")
        }
        val hits = ProviderHttp.parseObj(ProviderHttp.getString(client, searchUrl, headers))?.get("data")?.asArr()
            ?: return null
        val ranked = hits.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val title = obj["song"]?.asStr().orEmpty()
            val artist = obj["artist"]?.asStr().orEmpty()
            val rawDur = obj["duration"]?.asInt() ?: 0
            val durSec = if (rawDur > 1000) rawDur / 1000 else rawDur
            val score = LyricsTrackMatcher.scoreCandidate(query, title, artist, durSec)
            if (score >= LyricsTrackMatcher.MIN_MATCH_SCORE) score to obj else null
        }.sortedByDescending { it.first }

        for ((_, variant) in ranked.take(3)) {
            parseVariant(variant, query)?.let { return it }
        }
        return null
    }

    private fun parseVariant(variant: JsonObject?, query: TrackLyricsQuery): LyricsResult? {
        if (variant == null) return null
        val raw = variant["lyrics"]?.asStr()?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val format = variant["format"]?.asStr()?.lowercase(Locale.ROOT).orEmpty()
        return when {
            format == "ttml" || raw.startsWith("<tt", ignoreCase = true) || raw.startsWith("<?xml", ignoreCase = true) ->
                ProviderHttp.validateTtml(raw, displayName, query)
            format == "lrc" || raw.contains(Regex("\\[\\d{1,3}:\\d{2}")) ->
                ProviderHttp.validateLrcOrPlain(raw, null, displayName, query)
            else -> ProviderHttp.validateLrcOrPlain(null, raw, displayName, query)
        }
    }
}

// 2. YouTube Music native lyrics (WEB_REMIX /next -> ANDROID_MUSIC /browse)
internal class YouTubeMusicLyricsProvider(private val client: OkHttpClient) : LyricsProvider {
    override val id = "ytmusic"
    override val displayName = "YT Music"
    override val supportsSynced = true

    override suspend fun fetch(query: TrackLyricsQuery, ctx: LyricsLookupContext): LyricsResult? {
        val videoId = query.videoId ?: return null
        val nextBody = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", "1.20260707.12.00")
                    put("hl", "en")
                }
            }
            put("videoId", videoId)
            put("playlistId", "RDAMVM$videoId")
        }.toString()
        val nextHeaders = mapOf(
            "Origin" to "https://music.youtube.com",
            "Referer" to "https://music.youtube.com/",
            "Cookie" to "SOCS=CAI",
            "X-YouTube-Client-Name" to "67",
            "X-YouTube-Client-Version" to "1.20260707.12.00",
        )
        val nextRoot = ProviderHttp.parseObj(
            ProviderHttp.postJson(client, "https://music.youtube.com/youtubei/v1/next?prettyPrint=false", nextBody, nextHeaders),
        ) ?: return null
        val browseId = extractLyricsBrowseId(nextRoot) ?: return null

        val browseBody = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "ANDROID_MUSIC")
                    put("clientVersion", "7.21.50")
                    put("hl", "en")
                }
            }
            put("browseId", browseId)
        }.toString()
        val browseHeaders = mapOf(
            "X-YouTube-Client-Name" to "21",
            "X-YouTube-Client-Version" to "7.21.50",
        )
        val browseRoot = ProviderHttp.parseObj(
            ProviderHttp.postJson(client, "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false", browseBody, browseHeaders),
        ) ?: return null
        return parseLyricsBrowse(browseRoot, query)
    }

    private fun extractLyricsBrowseId(root: JsonObject): String? {
        var found: String? = null
        walkJson(root) { obj ->
            if (found != null) return@walkJson
            val ep = obj["browseEndpoint"]?.asObj() ?: return@walkJson
            val pageType = ep["browseEndpointContextSupportedConfigs"]?.asObj()
                ?.get("browseEndpointContextMusicConfig")?.asObj()
                ?.get("pageType")?.asStr()
            if (pageType == "MUSIC_PAGE_TYPE_TRACK_LYRICS") {
                found = ep["browseId"]?.asStr()?.takeIf { it.isNotBlank() }
            }
        }
        return found
    }

    private fun parseLyricsBrowse(root: JsonObject, query: TrackLyricsQuery): LyricsResult? {
        var timedData: JsonArray? = null
        var instrumentalFlag = false
        var descriptionPlain = ""
        walkJson(root) { obj ->
            if (timedData == null) {
                obj["timedLyricsData"]?.asArr()?.takeIf { it.isNotEmpty() }?.let { timedData = it }
            }
            obj["lyricsData"]?.asObj()?.get("lyrics")?.asStr()?.let {
                if (LrcParser.isInstrumentalText(it)) instrumentalFlag = true
            }
            if (descriptionPlain.isBlank()) {
                obj["musicDescriptionShelfRenderer"]?.asObj()?.get("description")?.asObj()?.get("runs")?.asArr()?.let { runs ->
                    val txt = runs.mapNotNull { it.asObj()?.get("text")?.asStr() }.joinToString("")
                    if (txt.isNotBlank()) descriptionPlain = txt
                }
            }
        }

        timedData?.let { arr ->
            val synced = mutableListOf<LyricsLine>()
            val plain = mutableListOf<String>()
            var hasTiming = false
            for (el in arr) {
                val entry = el.asObj() ?: continue
                val lineText = SpecialLyricsParsers.decodeHtmlEntities(entry["lyricLine"]?.asStr().orEmpty()).trim()
                if (lineText.isEmpty()) continue
                plain.add(lineText)
                val startMs = entry["cueRange"]?.asObj()?.get("startTimeMilliseconds")?.asStr()?.toLongOrNull()
                    ?: entry["cueRange"]?.asObj()?.get("startTimeMilliseconds")?.asLong()
                if (startMs != null && startMs >= 0L) {
                    hasTiming = true
                    synced.add(LyricsLine(timeMs = startMs, text = lineText))
                }
            }
            if (hasTiming && synced.size >= 2) {
                val res = LyricsResult(
                    syncedLines = synced.sortedBy { it.timeMs },
                    plainText = plain.joinToString("\n"),
                    source = displayName,
                )
                LyricsTrackMatcher.validateLyrics(res, query)?.let { return it }
            }
            if (plain.isNotEmpty()) {
                val res = LyricsResult(plainText = plain.joinToString("\n"), source = displayName)
                LyricsTrackMatcher.validateLyrics(res, query)?.let { return it }
            }
        }

        if (instrumentalFlag) {
            return LyricsResult(plainText = "Instrumental", source = displayName, isInstrumental = true)
        }
        if (descriptionPlain.isNotBlank()) {
            return ProviderHttp.validateLrcOrPlain(null, descriptionPlain, displayName, query)
        }
        return null
    }
}

// 3. LRCLIB (open synced/plain lyrics database)
internal class LrclibLyricsProvider(private val client: OkHttpClient) : LyricsProvider {
    override val id = "lrclib"
    override val displayName = "LRCLIB"
    override val supportsSynced = true

    private val headers = mapOf("User-Agent" to NetworkModule.USER_AGENT)

    override suspend fun fetch(query: TrackLyricsQuery, ctx: LyricsLookupContext): LyricsResult? {
        if (query.cleanTitle.isBlank()) return null
        if (query.primaryArtist.isNotBlank()) {
            val getUrl = buildString {
                append("https://lrclib.net/api/get?track_name=").append(ProviderHttp.enc(query.cleanTitle))
                append("&artist_name=").append(ProviderHttp.enc(query.primaryArtist))
                if (query.durationSec > 0) append("&duration=").append(query.durationSec)
            }
            ProviderHttp.parseObj(ProviderHttp.getString(client, getUrl, headers))?.let { dto ->
                parseAndScore(dto, query)?.let { return it }
            }
        }

        val q = searchTerm(query)
        val searchUrl = "https://lrclib.net/api/search?q=${ProviderHttp.enc(q)}"
        val list = ProviderHttp.parseArr(ProviderHttp.getString(client, searchUrl, headers)) ?: return null
        val scored = list.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val title = obj["trackName"]?.asStr().orEmpty()
            val artist = obj["artistName"]?.asStr().orEmpty()
            val dur = obj["duration"]?.asDouble()?.toInt() ?: 0
            val album = obj["albumName"]?.asStr().orEmpty()
            val score = LyricsTrackMatcher.scoreCandidate(query, title, artist, dur, album)
            if (score < LyricsTrackMatcher.MIN_MATCH_SCORE) return@mapNotNull null
            val hasSync = !obj["syncedLyrics"]?.asStr().isNullOrBlank()
            Triple(if (hasSync) score + 100 else score, obj, hasSync)
        }.sortedByDescending { it.first }

        for ((_, obj, _) in scored.take(3)) {
            toLyrics(obj, query)?.let { return it }
        }
        return null
    }

    private fun parseAndScore(obj: JsonObject, query: TrackLyricsQuery): LyricsResult? {
        val title = obj["trackName"]?.asStr().orEmpty()
        val artist = obj["artistName"]?.asStr().orEmpty()
        val dur = obj["duration"]?.asDouble()?.toInt() ?: 0
        if (title.isNotBlank() && LyricsTrackMatcher.scoreCandidate(query, title, artist, dur) < 0) {
            return null
        }
        return toLyrics(obj, query)
    }

    private fun toLyrics(obj: JsonObject, query: TrackLyricsQuery): LyricsResult? {
        if (obj["instrumental"]?.asBool() == true) {
            return LyricsResult(plainText = "Instrumental", source = displayName, isInstrumental = true)
        }
        return ProviderHttp.validateLrcOrPlain(
            obj["syncedLyrics"]?.asStr(),
            obj["plainLyrics"]?.asStr(),
            displayName,
            query,
        )
    }
}

// 4. BiniLyrics / LyricsPlus (multi-mirror TTML & v2 JSON API)
internal class BiniLyricsProvider(private val client: OkHttpClient) : LyricsProvider {
    override val id = "binilyrics"
    override val displayName = "BiniLyrics"
    override val supportsSynced = true

    private val hosts = listOf(
        "https://lyricsplus.binimum.org",
        "https://lyricsplus.prjktla.my.id",
        "https://lyricsplus.prjktla.workers.dev",
    )

    override suspend fun fetch(query: TrackLyricsQuery, ctx: LyricsLookupContext): LyricsResult? {
        if (query.cleanTitle.isBlank()) return null
        val params = buildString {
            append("?title=").append(ProviderHttp.enc(query.cleanTitle))
            if (query.primaryArtist.isNotBlank()) append("&artist=").append(ProviderHttp.enc(query.primaryArtist))
            if (query.album.isNotBlank()) append("&album=").append(ProviderHttp.enc(query.album))
            if (query.durationSec > 0) append("&duration=").append(query.durationSec)
        }
        var lastError: Exception? = null
        var anySucceeded = false
        for (host in hosts) {
            try {
                val root = ProviderHttp.parseObj(ProviderHttp.getString(client, "$host/v1/ttml/get$params"))
                anySucceeded = true
                parseResponse(root, query)?.let { return it }
            } catch (e: Exception) {
                lastError = e
            }
        }

        // Songlist search fallback (records ISRC for Lyricify too).
        val q = searchTerm(query)
        for (host in hosts) {
            try {
                val root = ProviderHttp.parseObj(
                    ProviderHttp.getString(client, "$host/v1/songlist/search?q=${ProviderHttp.enc(q)}"),
                )
                anySucceeded = true
                val items = root?.get("results")?.asArr() ?: continue
                val best = items.mapNotNull { el ->
                    val obj = el.asObj() ?: return@mapNotNull null
                    val score = LyricsTrackMatcher.scoreCandidate(
                        query,
                        obj["title"]?.asStr().orEmpty(),
                        obj["artist"]?.asStr().orEmpty(),
                        ((obj["durationMs"]?.asLong() ?: 0L) / 1000L).toInt(),
                    )
                    if (score >= LyricsTrackMatcher.MIN_MATCH_SCORE) score to obj else null
                }.maxByOrNull { it.first }?.second ?: continue

                val isrc = best["isrc"]?.asStr()?.takeIf { it.isNotBlank() }
                ctx.recordIsrc(isrc)
                if (isrc != null) {
                    val resRoot = ProviderHttp.parseObj(
                        ProviderHttp.getString(client, "$host/v1/ttml/get?isrc=${ProviderHttp.enc(isrc)}"),
                    )
                    parseResponse(resRoot, query)?.let { return it }
                }
                val ids = best["id"]?.asObj()
                for (key in listOf("spotify", "qq", "appleMusic", "apple", "deezer")) {
                    val pid = ids?.get(key)?.asStr()?.takeIf { it.isNotBlank() } ?: continue
                    val resRoot = ProviderHttp.parseObj(
                        ProviderHttp.getString(client, "$host/v1/ttml/get?platformId=${ProviderHttp.enc(pid)}"),
                    )
                    parseResponse(resRoot, query)?.let { return it }
                }
            } catch (e: Exception) {
                lastError = e
            }
        }
        if (!anySucceeded && lastError != null) throw lastError
        return null
    }

    private fun parseResponse(root: JsonObject?, query: TrackLyricsQuery): LyricsResult? {
        if (root == null) return null
        val ttml = root["ttml"]?.asStr()
        if (!ttml.isNullOrBlank()) {
            ProviderHttp.validateTtml(ttml, displayName, query)?.let { return it }
        }
        val arr = root["lyrics"]?.asArr() ?: return null
        val lines = arr.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val text = obj["text"]?.asStr()?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val t = obj["time"]?.asLong() ?: return@mapNotNull null
            LyricsLine(timeMs = t.coerceAtLeast(0L), text = text)
        }.sortedBy { it.timeMs }
        if (lines.isEmpty()) return null
        return LyricsTrackMatcher.validateLyrics(LyricsResult(syncedLines = lines, source = displayName), query)
    }
}

// 5. BetterLyrics (bLyrics TTML API)
internal class BetterLyricsProvider(private val client: OkHttpClient) : LyricsProvider {
    override val id = "betterlyrics"
    override val displayName = "BetterLyrics"
    override val supportsSynced = true

    override suspend fun fetch(query: TrackLyricsQuery, ctx: LyricsLookupContext): LyricsResult? {
        if (query.cleanTitle.isBlank() || query.primaryArtist.isBlank()) return null
        val url = buildString {
            append("https://api.betterlyrics.org/getLyrics?s=").append(ProviderHttp.enc(query.cleanTitle))
            append("&a=").append(ProviderHttp.enc(query.primaryArtist))
            if (query.durationSec > 0) append("&d=").append(query.durationSec)
            if (query.album.isNotBlank()) append("&al=").append(ProviderHttp.enc(query.album))
        }
        val ttml = ProviderHttp.parseObj(ProviderHttp.getString(client, url))?.get("ttml")?.asStr() ?: return null
        return ProviderHttp.validateTtml(ttml, displayName, query)
    }
}

// 6. lrc.red (ISRC-keyed TTML catalog)
internal class LrcRedLyricsProvider(private val client: OkHttpClient) : LyricsProvider {
    override val id = "lrcred"
    override val displayName = "lrc.red"
    override val supportsSynced = true

    override suspend fun fetch(query: TrackLyricsQuery, ctx: LyricsLookupContext): LyricsResult? {
        val q = searchTerm(query)
        if (q.isBlank()) return null
        val hits = searchHits(q).ifEmpty {
            if (query.title != query.cleanTitle) searchHits(listOf(query.title, query.primaryArtist).joinToString(" "))
            else emptyList()
        }
        val ranked = hits.mapNotNull { obj ->
            val isrc = obj["isrc"]?.asStr()?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val title = obj["title"]?.asStr().orEmpty()
            val artist = obj["artist"]?.asStr().orEmpty()
            val dur = obj["duration"]?.asDouble()?.toInt() ?: 0
            val album = obj["album"]?.asStr().orEmpty()
            val score = LyricsTrackMatcher.scoreCandidate(query, title, artist, dur, album)
            if (score >= LyricsTrackMatcher.MIN_MATCH_SCORE) Triple(score, isrc, obj) else null
        }.sortedByDescending { it.first }

        for ((_, isrc, _) in ranked.take(2)) {
            ctx.recordIsrc(isrc)
            val doc = ProviderHttp.parseObj(ProviderHttp.getString(client, "https://lrc.red/s/${ProviderHttp.enc(isrc)}.song.json"))
            val ttml = doc?.get("source")?.asStr()?.takeIf { it.isNotBlank() } ?: continue
            ProviderHttp.validateTtml(ttml, displayName, query)?.let { return it }
        }
        return null
    }

    private fun searchHits(q: String): List<JsonObject> {
        val body = ProviderHttp.getString(client, "https://lrc.red/search.json?q=${ProviderHttp.enc(q)}") ?: return emptyList()
        val obj = ProviderHttp.parseObj(body)
        val arr = obj?.get("hits")?.asArr() ?: ProviderHttp.parseArr(body) ?: return emptyList()
        return arr.mapNotNull { it.asObj() }
    }
}

// 7. Apple Music (tokenless via Lyrically paxsenix proxy + shared iTunes trackId lookup)
internal class AppleMusicLyricsProvider(private val client: OkHttpClient) : LyricsProvider {
    override val id = "applemusic"
    override val displayName = "Apple Music"
    override val supportsSynced = true

    override suspend fun fetch(query: TrackLyricsQuery, ctx: LyricsLookupContext): LyricsResult? {
        val match = ctx.getItunesMatch(query) ?: return null
        val root = ProviderHttp.parseObj(
            ProviderHttp.getString(client, "https://lyrics.paxsenix.org/apple-music/lyrics?id=${match.trackId}"),
        ) ?: return null

        root["ttmlContent"]?.asStr()?.takeIf { it.isNotBlank() }?.let { ttml ->
            ProviderHttp.validateTtml(ttml, displayName, query)?.let { return it }
        }
        for (key in listOf("elrcMultiPerson", "elrc", "lrc")) {
            root[key]?.asStr()?.takeIf { it.isNotBlank() }?.let { lrc ->
                ProviderHttp.validateLrcOrPlain(lrc, null, displayName, query)?.let { return it }
            }
        }
        root["content"]?.asArr()?.takeIf { it.isNotEmpty() }?.let { contentArr ->
            val lines = contentArr.mapNotNull { el ->
                val obj = el.asObj() ?: return@mapNotNull null
                val ts = obj["timestamp"]?.asLong() ?: return@mapNotNull null
                val text = obj["text"]?.asStr()?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                LyricsLine(timeMs = ts.coerceAtLeast(0L), text = text)
            }.sortedBy { it.timeMs }
            if (lines.isNotEmpty()) {
                LyricsTrackMatcher.validateLyrics(LyricsResult(syncedLines = lines, source = displayName), query)
                    ?.let { return it }
            }
        }
        return null
    }
}

// 8. SimpMusic (videoId-keyed community lyrics + search fallback)
internal class SimpMusicLyricsProvider(private val client: OkHttpClient) : LyricsProvider {
    override val id = "simpmusic"
    override val displayName = "SimpMusic"
    override val supportsSynced = true

    private val headers = mapOf("User-Agent" to "SimpMusicLyrics/1.0")

    override suspend fun fetch(query: TrackLyricsQuery, ctx: LyricsLookupContext): LyricsResult? {
        if (!query.videoId.isNullOrBlank()) {
            fetchEntries("https://api-lyrics.simpmusic.org/v1/${ProviderHttp.enc(query.videoId)}")
                ?.let { parseBestEntry(it, query) }
                ?.let { return it }
        }
        val q = searchTerm(query)
        if (q.isBlank()) return null
        val hits = fetchEntries("https://api-lyrics.simpmusic.org/v1/search?q=${ProviderHttp.enc(q)}&limit=5")
            ?: return null
        val ranked = hits.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val vid = obj["videoId"]?.asStr()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val score = LyricsTrackMatcher.scoreCandidate(
                query,
                obj["songTitle"]?.asStr().orEmpty(),
                obj["artistName"]?.asStr().orEmpty(),
                obj["durationSeconds"]?.asInt() ?: 0,
            )
            if (score >= LyricsTrackMatcher.MIN_MATCH_SCORE) score to vid else null
        }.sortedByDescending { it.first }

        for ((_, vid) in ranked.take(2)) {
            fetchEntries("https://api-lyrics.simpmusic.org/v1/${ProviderHttp.enc(vid)}")
                ?.let { parseBestEntry(it, query) }
                ?.let { return it }
        }
        return null
    }

    private fun fetchEntries(url: String): JsonArray? {
        val root = ProviderHttp.parseObj(ProviderHttp.getString(client, url, headers)) ?: return null
        if (root["success"]?.asBool() == false) return null
        return root["data"]?.asArr()?.takeIf { it.isNotEmpty() }
    }

    private fun parseBestEntry(data: JsonArray, query: TrackLyricsQuery): LyricsResult? {
        val sorted = data.mapNotNull { it.asObj() }.sortedByDescending { it["vote"]?.asInt() ?: 0 }
        for (entry in sorted) {
            val rich = entry["richSyncLyrics"]?.asStr()
            val synced = entry["syncedLyrics"]?.asStr()
            val plain = entry["plainLyric"]?.asStr() ?: entry["plainLyrics"]?.asStr()
            ProviderHttp.validateLrcOrPlain(rich ?: synced, plain, displayName, query)?.let { return it }
        }
        return null
    }
}

// 9. RMM Revival (SpicyLyrics mirror keyed by iTunes trackId)
internal class RmmRevivalLyricsProvider(private val client: OkHttpClient) : LyricsProvider {
    override val id = "rmmrevival"
    override val displayName = "RMM Revival"
    override val supportsSynced = true

    override suspend fun fetch(query: TrackLyricsQuery, ctx: LyricsLookupContext): LyricsResult? {
        val match = ctx.getItunesMatch(query) ?: return null
        val root = ProviderHttp.parseObj(
            ProviderHttp.getString(client, "https://lyrics.rmmreviv.al/lyrics?id=${match.trackId}"),
        ) ?: return null

        // Re-verify returned track metadata to prevent iTunes ID collisions/remixes.
        val retTitle = root["name"]?.asStr().orEmpty()
        val retArtist = root["artist"]?.asStr().orEmpty()
        val retDur = root["duration"]?.asInt() ?: 0
        if (retTitle.isNotBlank() && LyricsTrackMatcher.scoreCandidate(query, retTitle, retArtist, retDur) < 0) {
            return null
        }
        ctx.recordIsrc(root["isrc"]?.asStr())

        root["ttml"]?.asStr()?.takeIf { it.isNotBlank() }?.let { ttml ->
            ProviderHttp.validateTtml(ttml, displayName, query)?.let { return it }
        }
        root["syncedLyrics"]?.asStr()?.takeIf { it.isNotBlank() }?.let { lrc ->
            ProviderHttp.validateLrcOrPlain(lrc, root["plainLyrics"]?.asStr(), displayName, query)?.let { return it }
        }
        root["lineLyrics"]?.asArr()?.takeIf { it.isNotEmpty() }?.let { arr ->
            val lines = arr.mapNotNull { el ->
                val obj = el.asObj() ?: return@mapNotNull null
                val sec = obj["time"]?.asDouble() ?: return@mapNotNull null
                val text = obj["text"]?.asStr()?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                LyricsLine(timeMs = (sec * 1000.0).toLong().coerceAtLeast(0L), text = text)
            }.sortedBy { it.timeMs }
            if (lines.isNotEmpty()) {
                LyricsTrackMatcher.validateLyrics(LyricsResult(syncedLines = lines, source = displayName), query)
                    ?.let { return it }
            }
        }
        return ProviderHttp.validateLrcOrPlain(null, root["plainLyrics"]?.asStr(), displayName, query)
    }
}

// 10. Lyricify (ISRC-keyed LyricifyLines / LyricifySyllable API)
internal class LyricifyLyricsProvider(private val client: OkHttpClient) : LyricsProvider {
    override val id = "lyricify"
    override val displayName = "Lyricify"
    override val supportsSynced = true

    private val rng = SecureRandom()

    override suspend fun fetch(query: TrackLyricsQuery, ctx: LyricsLookupContext): LyricsResult? {
        val isrc = ctx.getOrResolveIsrc(query) ?: return null
        val username = buildString(8) { repeat(8) { append(('a' + rng.nextInt(26))) } }
        val isrcB64 = Base64.getEncoder().encodeToString(isrc.toByteArray(StandardCharsets.UTF_8))
        val url = "https://api.lyricify.app/lyrics/get/mobile/new?username=$username&isrc=${ProviderHttp.enc(isrcB64)}"
        val root = ProviderHttp.parseObj(ProviderHttp.getString(client, url)) ?: return null
        if (root["isInstrumental"]?.asBool() == true) {
            return LyricsResult(plainText = "Instrumental", source = displayName, isInstrumental = true)
        }
        val text = root["text"]?.asStr()?.takeIf { it.isNotBlank() } ?: return null
        val lines = SpecialLyricsParsers.parseLyricify(text).ifEmpty { LrcParser.parse(text) }
        return if (lines.isNotEmpty()) {
            LyricsTrackMatcher.validateLyrics(LyricsResult(syncedLines = lines, source = displayName), query)
        } else {
            ProviderHttp.validateLrcOrPlain(null, text, displayName, query)
        }
    }
}

// 11. Musixmatch (anonymous Android token + macro.subtitles.get)
internal class MusixmatchLyricsProvider(private val client: OkHttpClient) : LyricsProvider {
    override val id = "musixmatch"
    override val displayName = "Musixmatch"
    override val supportsSynced = true

    private val base = "https://apic.musixmatch.com/ws/1.1"
    private val appId = "android-player-v1.0"
    private val headers = mapOf(
        "User-Agent" to "Dalvik/2.1.0 (Linux; U; Android 17)",
        "Cookie" to "AWSELB=0; AWSELBCORS=0",
    )
    private val noticeMarker = "******* This Lyrics is NOT for Commercial use *******"
    private val tokenMutex = Mutex()
    @Volatile
    private var cachedToken: String? = null

    override suspend fun fetch(query: TrackLyricsQuery, ctx: LyricsLookupContext): LyricsResult? {
        if (query.cleanTitle.isBlank()) return null
        var token = getOrFetchToken(forceRefresh = false) ?: return null
        var result = tryFetchWithToken(query, token)
        if (result.authFailed) {
            token = getOrFetchToken(forceRefresh = true) ?: return null
            result = tryFetchWithToken(query, token)
        }
        return result.lyrics
    }

    private data class Attempt(val lyrics: LyricsResult? = null, val authFailed: Boolean = false)

    private suspend fun getOrFetchToken(forceRefresh: Boolean): String? = tokenMutex.withLock {
        if (!forceRefresh) cachedToken?.let { return@withLock it }
        val url = "$base/token.get?user_language=en&app_id=$appId&t=${System.currentTimeMillis()}"
        val root = ProviderHttp.parseObj(ProviderHttp.getString(client, url, headers)) ?: return@withLock null
        val status = root["message"]?.asObj()?.get("header")?.asObj()?.get("status_code")?.asInt() ?: 0
        if (status != 200) return@withLock null
        val tok = root["message"]?.asObj()?.get("body")?.asObj()?.get("user_token")?.asStr()
            ?.takeIf { it.isNotBlank() && !it.startsWith("UpgradeOnly") }
        if (tok != null) cachedToken = tok
        tok
    }

    private fun tryFetchWithToken(query: TrackLyricsQuery, token: String): Attempt {
        val searchUrl = buildString {
            append("$base/track.search?q_track=").append(ProviderHttp.enc(query.cleanTitle))
            if (query.primaryArtist.isNotBlank()) append("&q_artist=").append(ProviderHttp.enc(query.primaryArtist))
            append("&f_has_lyrics=1&page_size=5&s_track_rating=desc")
            append("&usertoken=").append(ProviderHttp.enc(token))
            append("&format=json&app_id=$appId&t=").append(System.currentTimeMillis())
        }
        val searchRoot = ProviderHttp.parseObj(ProviderHttp.getString(client, searchUrl, headers)) ?: return Attempt()
        val sStatus = searchRoot["message"]?.asObj()?.get("header")?.asObj()?.get("status_code")?.asInt() ?: 0
        if (sStatus == 401) return Attempt(authFailed = true)
        if (sStatus != 200) return Attempt()

        val tracks = searchRoot["message"]?.asObj()?.get("body")?.asObj()?.get("track_list")?.asArr() ?: return Attempt()
        val bestTrackId = tracks.mapNotNull { el ->
            val track = el.asObj()?.get("track")?.asObj() ?: return@mapNotNull null
            val tid = track["track_id"]?.asLong() ?: return@mapNotNull null
            val score = LyricsTrackMatcher.scoreCandidate(
                query,
                track["track_name"]?.asStr().orEmpty(),
                track["artist_name"]?.asStr().orEmpty(),
                track["track_length"]?.asInt() ?: 0,
                track["album_name"]?.asStr().orEmpty(),
            )
            if (score >= LyricsTrackMatcher.MIN_MATCH_SCORE) score to tid else null
        }.maxByOrNull { it.first }?.second ?: return Attempt()

        val macroUrl = buildString {
            append("$base/macro.subtitles.get?namespace=lyrics_richsynched&optional_calls=track.richsync")
            append("&subtitle_format=lrc&track_id=").append(bestTrackId)
            append("&f_subtitle_length_max_deviation=40")
            append("&usertoken=").append(ProviderHttp.enc(token))
            append("&format=json&app_id=$appId&t=").append(System.currentTimeMillis() + 1L)
        }
        val macroRoot = ProviderHttp.parseObj(ProviderHttp.getString(client, macroUrl, headers)) ?: return Attempt()
        val mStatus = macroRoot["message"]?.asObj()?.get("header")?.asObj()?.get("status_code")?.asInt() ?: 0
        if (mStatus == 401) return Attempt(authFailed = true)
        if (mStatus != 200) return Attempt()

        val calls = macroRoot["message"]?.asObj()?.get("body")?.asObj()?.get("macro_calls")?.asObj() ?: return Attempt()
        val subtitleBody = calls["track.subtitles.get"]?.asObj()?.get("message")?.asObj()?.get("body")?.asObj()
            ?.get("subtitle_list")?.asArr()?.firstOrNull()?.asObj()?.get("subtitle")?.asObj()
            ?.get("subtitle_body")?.asStr()
        val lyricsObj = calls["track.lyrics.get"]?.asObj()?.get("message")?.asObj()?.get("body")?.asObj()
            ?.get("lyrics")?.asObj()
        val rawPlain = lyricsObj?.get("lyrics_body")?.asStr()?.substringBefore(noticeMarker)?.trim()
        if (lyricsObj?.get("instrumental")?.asInt() == 1 && subtitleBody.isNullOrBlank()) {
            return Attempt(LyricsResult(plainText = "Instrumental", source = displayName, isInstrumental = true))
        }
        return Attempt(ProviderHttp.validateLrcOrPlain(subtitleBody, rawPlain, displayName, query))
    }
}

// 12. AMLL (TTML community DB)
internal class AmllLyricsProvider(private val client: OkHttpClient) : LyricsProvider {
    override val id = "amll"
    override val displayName = "AMLL"
    override val supportsSynced = true

    override suspend fun fetch(query: TrackLyricsQuery, ctx: LyricsLookupContext): LyricsResult? {
        if (query.cleanTitle.isBlank() || query.primaryArtist.isBlank()) return null
        val url = buildString {
            append("https://api.amll.dev/v1/lyrics/search?musicName=").append(ProviderHttp.enc(query.cleanTitle))
            append("&artistName=").append(ProviderHttp.enc(query.primaryArtist))
            if (query.album.isNotBlank()) append("&albumName=").append(ProviderHttp.enc(query.album))
        }
        val items = ProviderHttp.parseObj(ProviderHttp.getString(client, url))
            ?.get("data")?.asObj()?.get("items")?.asArr() ?: return null
        val ranked = items.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val lid = obj["id"]?.asLong() ?: return@mapNotNull null
            val names = obj["musicNames"]?.asArr()?.mapNotNull { it.asStr() }.orEmpty()
            val artists = obj["artistNames"]?.asArr()?.mapNotNull { it.asStr() }.orEmpty().joinToString(", ")
            val bestScore = names.maxOfOrNull { t -> LyricsTrackMatcher.scoreCandidate(query, t, artists) } ?: -1
            if (bestScore >= LyricsTrackMatcher.MIN_MATCH_SCORE) bestScore to lid else null
        }.sortedByDescending { it.first }

        for ((_, lid) in ranked.take(2)) {
            val ttml = ProviderHttp.parseObj(
                ProviderHttp.getString(client, "https://api.amll.dev/v1/lyrics/get?id=$lid&format=ttml"),
            )?.get("data")?.asObj()?.get("lyrics")?.asStr() ?: continue
            ProviderHttp.validateTtml(ttml, displayName, query)?.let { return it }
        }
        return null
    }
}

// 13. NetEase Cloud Music (LRC + YRC fallback)
internal class NetEaseLyricsProvider(private val client: OkHttpClient) : LyricsProvider {
    override val id = "netease"
    override val displayName = "NetEase"
    override val supportsSynced = true

    private val headers = mapOf("Referer" to "https://music.163.com/")

    override suspend fun fetch(query: TrackLyricsQuery, ctx: LyricsLookupContext): LyricsResult? {
        val kw = artistFirstTerm(query)
        if (kw.isBlank()) return null
        val searchBody = ProviderHttp.postForm(
            client,
            "https://music.163.com/api/cloudsearch/pc",
            mapOf("s" to kw, "type" to "1", "limit" to "5", "offset" to "0"),
            headers,
        )
        val songs = ProviderHttp.parseObj(searchBody)?.get("result")?.asObj()?.get("songs")?.asArr() ?: return null
        val ranked = songs.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val sid = obj["id"]?.asLong() ?: return@mapNotNull null
            val title = obj["name"]?.asStr().orEmpty()
            val artist = obj["ar"]?.asArr()?.mapNotNull { it.asObj()?.get("name")?.asStr() }.orEmpty().joinToString(", ")
            val durSec = ((obj["dt"]?.asLong() ?: 0L) / 1000L).toInt()
            val album = obj["al"]?.asObj()?.get("name")?.asStr().orEmpty()
            val score = LyricsTrackMatcher.scoreCandidate(query, title, artist, durSec, album)
            if (score >= LyricsTrackMatcher.MIN_MATCH_SCORE) score to sid else null
        }.sortedByDescending { it.first }

        for ((_, sid) in ranked.take(2)) {
            val lyrRoot = ProviderHttp.parseObj(
                ProviderHttp.getString(client, "https://music.163.com/api/song/lyric?id=$sid&lv=-1&tv=-1&yv=-1", headers),
            ) ?: continue
            val lrcText = lyrRoot["lrc"]?.asObj()?.get("lyric")?.asStr()
            val yrcText = lyrRoot["yrc"]?.asObj()?.get("lyric")?.asStr()
            ProviderHttp.validateLrcOrPlain(lrcText, null, displayName, query)?.let { return it }
            if (!yrcText.isNullOrBlank()) {
                val yrcLines = SpecialLyricsParsers.parseYrc(yrcText)
                if (yrcLines.isNotEmpty()) {
                    LyricsTrackMatcher.validateLyrics(LyricsResult(syncedLines = yrcLines, source = displayName), query)
                        ?.let { return it }
                }
            }
        }
        return null
    }
}

// 14. QQ Music (smartbox_new search + fcg_query_lyric_new)
internal class QqLyricsProvider(private val client: OkHttpClient) : LyricsProvider {
    override val id = "qq"
    override val displayName = "QQ Music"
    override val supportsSynced = true

    private val headers = mapOf("Referer" to "https://y.qq.com/")

    override suspend fun fetch(query: TrackLyricsQuery, ctx: LyricsLookupContext): LyricsResult? {
        val kw = artistFirstTerm(query)
        if (kw.isBlank()) return null
        val candidates = smartboxSearch(kw).ifEmpty { musicuSearch(kw) }
        val ranked = candidates.mapNotNull { cand ->
            val score = LyricsTrackMatcher.scoreCandidate(query, cand.title, cand.artist, cand.durationSec)
            if (score >= LyricsTrackMatcher.MIN_MATCH_SCORE) score to cand else null
        }.sortedByDescending { it.first }

        for ((_, cand) in ranked.take(2)) {
            val raw = ProviderHttp.getString(
                client,
                "https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg?songmid=${ProviderHttp.enc(cand.mid)}&format=json&nobase64=1",
                headers,
            ) ?: continue
            val cleanedJson = raw.trim().let { s ->
                if (s.startsWith("{")) s else s.substringAfter("(", "").substringBeforeLast(")", "")
            }
            val lyric = ProviderHttp.parseObj(cleanedJson)?.get("lyric")?.asStr() ?: continue
            ProviderHttp.validateLrcOrPlain(lyric, lyric, displayName, query)?.let { return it }
        }
        return null
    }

    private data class QqSong(val mid: String, val title: String, val artist: String, val durationSec: Int)

    private fun smartboxSearch(kw: String): List<QqSong> {
        val body = ProviderHttp.getString(
            client,
            "https://c.y.qq.com/splcloud/fcgi-bin/smartbox_new.fcg?key=${ProviderHttp.enc(kw)}",
            headers,
        ) ?: return emptyList()
        val items = ProviderHttp.parseObj(body)?.get("data")?.asObj()?.get("song")?.asObj()?.get("itemlist")?.asArr()
            ?: return emptyList()
        return items.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val mid = obj["mid"]?.asStr()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            QqSong(mid, obj["name"]?.asStr().orEmpty(), obj["singer"]?.asStr().orEmpty(), 0)
        }
    }

    private fun musicuSearch(kw: String): List<QqSong> {
        val payload = buildJsonObject {
            putJsonObject("comm") {
                put("ct", "11")
                put("cv", "1003006")
                put("v", "1003006")
                put("tmeAppID", "qqmusiclight")
            }
            putJsonObject("req_0") {
                put("module", "music.search.SearchCgiService")
                put("method", "DoSearchForQQMusicLite")
                putJsonObject("param") {
                    put("search_id", System.currentTimeMillis())
                    put("query", kw)
                    put("search_type", 0)
                    put("num_per_page", 5)
                    put("page_num", 1)
                }
            }
        }.toString()
        val body = ProviderHttp.postJson(client, "https://u.y.qq.com/cgi-bin/musicu.fcg", payload, headers)
            ?: return emptyList()
        val songs = ProviderHttp.parseObj(body)?.get("req_0")?.asObj()?.get("data")?.asObj()
            ?.get("body")?.asObj()?.get("item_song")?.asArr() ?: return emptyList()
        return songs.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val mid = obj["mid"]?.asStr()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val singer = obj["singer"]?.asArr()?.mapNotNull { it.asObj()?.get("name")?.asStr() }.orEmpty().joinToString(", ")
            QqSong(mid, obj["title"]?.asStr().orEmpty(), singer, obj["interval"]?.asInt() ?: 0)
        }
    }
}

// 15. KuGou (LRC + KRC encrypted/deflated fallback)
internal class KuGouLyricsProvider(private val client: OkHttpClient) : LyricsProvider {
    override val id = "kugou"
    override val displayName = "KuGou"
    override val supportsSynced = true

    override suspend fun fetch(query: TrackLyricsQuery, ctx: LyricsLookupContext): LyricsResult? {
        val kw = artistFirstTerm(query)
        if (kw.isBlank()) return null
        val info = ProviderHttp.parseObj(
            ProviderHttp.getString(
                client,
                "https://mobiles.kugou.com/api/v3/search/song?version=10000&plat=0&correct=1&pagesize=5&keyword=${ProviderHttp.enc(kw)}",
            ),
        )?.get("data")?.asObj()?.get("info")?.asArr() ?: return null

        val bestHash = info.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val hash = obj["hash"]?.asStr()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val score = LyricsTrackMatcher.scoreCandidate(
                query,
                obj["songname"]?.asStr().orEmpty(),
                obj["singername"]?.asStr().orEmpty(),
                obj["duration"]?.asInt() ?: 0,
                obj["album_name"]?.asStr().orEmpty(),
            )
            if (score >= LyricsTrackMatcher.MIN_MATCH_SCORE) score to hash else null
        }.maxByOrNull { it.first }?.second ?: return null

        val candidates = ProviderHttp.parseObj(
            ProviderHttp.getString(client, "https://lyrics.kugou.com/search?ver=1&man=yes&client=mobi&hash=${ProviderHttp.enc(bestHash)}"),
        )?.get("candidates")?.asArr() ?: return null

        for (el in candidates.take(2)) {
            val cand = el.asObj() ?: continue
            val cid = cand["id"]?.asStr() ?: continue
            val accessKey = cand["accesskey"]?.asStr() ?: continue
            val lrcB64 = ProviderHttp.parseObj(
                ProviderHttp.getString(
                    client,
                    "https://lyrics.kugou.com/download?ver=1&client=pc&fmt=lrc&charset=utf8&id=$cid&accesskey=${ProviderHttp.enc(accessKey)}",
                ),
            )?.get("content")?.asStr()
            if (!lrcB64.isNullOrBlank()) {
                val decoded = runCatching {
                    Base64.getMimeDecoder().decode(lrcB64).toString(StandardCharsets.UTF_8)
                }.getOrNull()
                ProviderHttp.validateLrcOrPlain(decoded, decoded, displayName, query)?.let { return it }
            }
            val krcB64 = ProviderHttp.parseObj(
                ProviderHttp.getString(
                    client,
                    "https://lyrics.kugou.com/download?ver=1&client=pc&fmt=krc&charset=utf8&id=$cid&accesskey=${ProviderHttp.enc(accessKey)}",
                ),
            )?.get("content")?.asStr()
            if (!krcB64.isNullOrBlank()) {
                val krcLines = runCatching {
                    SpecialLyricsParsers.parseKrc(Base64.getMimeDecoder().decode(krcB64))
                }.getOrDefault(emptyList())
                if (krcLines.isNotEmpty()) {
                    LyricsTrackMatcher.validateLyrics(LyricsResult(syncedLines = krcLines, source = displayName), query)
                        ?.let { return it }
                }
            }
        }
        return null
    }
}

// 16. PetitLyrics (Japanese/anime specialist — WSY XML, LSY binary, or plain)
internal class PetitLyricsProvider(private val client: OkHttpClient) : LyricsProvider {
    override val id = "petitlyrics"
    override val displayName = "PetitLyrics"
    override val supportsSynced = true

    override suspend fun fetch(query: TrackLyricsQuery, ctx: LyricsLookupContext): LyricsResult? {
        if (query.cleanTitle.isBlank()) return null
        val songs = querySongs(query, lyricsType = "3")
        val best = songs.mapNotNull { s ->
            val score = LyricsTrackMatcher.scoreCandidate(query, s.title, s.artist, s.durationSec, s.album)
            if (score >= LyricsTrackMatcher.MIN_MATCH_SCORE) score to s else null
        }.maxByOrNull { it.first }?.second ?: return null

        val rawBytes = runCatching { Base64.getMimeDecoder().decode(best.lyricsDataB64) }.getOrNull() ?: return null
        val utf8Preview = rawBytes.toString(StandardCharsets.UTF_8).trimStart()
        if (utf8Preview.startsWith("<wsy", ignoreCase = true) || utf8Preview.startsWith("<?xml", ignoreCase = true)) {
            val wsyLines = SpecialLyricsParsers.parsePetitLyricsWsy(utf8Preview)
            if (wsyLines.isNotEmpty()) {
                LyricsTrackMatcher.validateLyrics(LyricsResult(syncedLines = wsyLines, source = displayName), query)
                    ?.let { return it }
            }
        }

        val hasNul = rawBytes.any { it == 0.toByte() }
        if (hasNul && rawBytes.size >= 0xcc) {
            val plainSong = querySongs(query, lyricsType = "1").firstOrNull { it.lyricsId == best.lyricsId }
            val plainText = plainSong?.let {
                runCatching { Base64.getMimeDecoder().decode(it.lyricsDataB64).toString(StandardCharsets.UTF_8) }.getOrNull()
            }.orEmpty()
            if (plainText.isNotBlank()) {
                val lsyLines = SpecialLyricsParsers.parsePetitLyricsLsy(rawBytes, plainText)
                if (lsyLines.isNotEmpty()) {
                    LyricsTrackMatcher.validateLyrics(LyricsResult(syncedLines = lsyLines, source = displayName), query)
                        ?.let { return it }
                }
                return ProviderHttp.validateLrcOrPlain(null, plainText, displayName, query)
            }
            return null
        }

        return ProviderHttp.validateLrcOrPlain(null, utf8Preview, displayName, query)
    }

    private data class PetitSong(
        val lyricsId: String,
        val title: String,
        val artist: String,
        val album: String,
        val durationSec: Int,
        val lyricsDataB64: String,
    )

    private fun querySongs(query: TrackLyricsQuery, lyricsType: String): List<PetitSong> {
        val xml = ProviderHttp.postForm(
            client,
            "https://p0.petitlyrics.com/api/GetPetitLyricsData.php",
            mapOf(
                "clientAppId" to "p1110417",
                "terminalType" to "10",
                "lyricsType" to lyricsType,
                "key_title" to query.cleanTitle,
                "key_artist" to query.primaryArtist,
                "key_album" to query.album,
            ),
        ) ?: return emptyList()
        val doc = XmlHelper.parseSafe(xml) ?: return emptyList()
        val status = doc.getElementsByTagName("status").let { if (it.length > 0) it.item(0).textContent.orEmpty().trim() else "" }
        if (status != "00000000") return emptyList()
        val nodes = doc.getElementsByTagName("song")
        val out = mutableListOf<PetitSong>()
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as? Element ?: continue
            val data = tagText(el, "lyricsData").trim()
            if (data.isEmpty()) continue
            out.add(
                PetitSong(
                    lyricsId = tagText(el, "lyricsId"),
                    title = tagText(el, "title"),
                    artist = tagText(el, "artist"),
                    album = tagText(el, "album"),
                    durationSec = ((tagText(el, "duration").trim().toLongOrNull() ?: 0L) / 1000L).toInt(),
                    lyricsDataB64 = data,
                ),
            )
        }
        return out
    }

    private fun tagText(el: Element, name: String): String {
        val list = el.getElementsByTagName(name)
        return if (list.length > 0) list.item(0).textContent.orEmpty() else ""
    }
}

// 17. LunaBeat (static GitHub Pages TTML hub — lazy-loaded index once per process)
internal class LunaBeatLyricsProvider(private val client: OkHttpClient) : LyricsProvider {
    override val id = "lunabeat"
    override val displayName = "LunaBeat"
    override val supportsSynced = true

    private val baseUrl = "https://2755337087.github.io/ttml-hub/"
    private val indexMutex = Mutex()
    private var cachedIndex: List<IndexEntry>? = null

    private data class IndexEntry(
        val title: String,
        val artists: List<String>,
        val album: String,
        val path: String,
    )

    override suspend fun fetch(query: TrackLyricsQuery, ctx: LyricsLookupContext): LyricsResult? {
        if (query.cleanTitle.isBlank()) return null
        val index = loadIndexOnce() ?: return null
        val qNorm = LyricsTrackMatcher.normalize(query.cleanTitle)
        val best = index.asSequence()
            .filter { entry ->
                val eNorm = LyricsTrackMatcher.normalize(entry.title)
                eNorm == qNorm || (qNorm.length >= 3 && (eNorm.contains(qNorm) || qNorm.contains(eNorm)))
            }
            .mapNotNull { entry ->
                val score = LyricsTrackMatcher.scoreCandidate(
                    query,
                    entry.title,
                    entry.artists.joinToString(", "),
                    0,
                    entry.album,
                )
                if (score >= LyricsTrackMatcher.MIN_MATCH_SCORE) score to entry else null
            }
            .maxByOrNull { it.first }?.second ?: return null

        val ttml = ProviderHttp.getString(client, "$baseUrl${best.path}") ?: return null
        return ProviderHttp.validateTtml(ttml, displayName, query)
    }

    private suspend fun loadIndexOnce(): List<IndexEntry>? = indexMutex.withLock {
        cachedIndex?.let { return@withLock it }
        val raw = ProviderHttp.getString(client, "${baseUrl}api/v1/songs.json") ?: return@withLock null
        val arr = ProviderHttp.parseObj(raw)?.get("songs")?.asArr() ?: return@withLock null
        val entries = arr.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val title = obj["title"]?.asStr()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val path = obj["path"]?.asStr()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val artists = obj["artists"]?.asArr()?.mapNotNull { it.asStr() }.orEmpty()
            IndexEntry(title, artists, obj["album"]?.asStr().orEmpty(), path)
        }
        if (entries.isNotEmpty()) cachedIndex = entries
        entries.takeIf { it.isNotEmpty() }
    }
}

// 18. Soda / Luna (Douyin Qishui — gracefully returns null when geo-blocked with empty HTTP 200)
internal class SodaLunaLyricsProvider(private val client: OkHttpClient) : LyricsProvider {
    override val id = "luna"
    override val displayName = "Soda (Luna)"
    override val supportsSynced = true

    private val searchUa =
        "com.luna.music/100198030 (Linux; U; Android 15; zh_CN_#Hans; ABR-AL80; Build/V417IR;tt-ok/3.12.13.19)"
    private val rng = SecureRandom()

    override suspend fun fetch(query: TrackLyricsQuery, ctx: LyricsLookupContext): LyricsResult? {
        val kw = artistFirstTerm(query)
        if (kw.isBlank()) return null
        val did = randomDigits()
        val iid = randomDigits()
        val searchUrl = "https://api.qishui.com/luna/search/track?device_platform=android&os=android&ssmix=a" +
            "&cdid=46556f98-1720-4248-83da-62b74b60b46a&channel=xiaomi_8478_64&aid=386088&app_name=luna" +
            "&version_code=100198030&version_name=19.8.0&manifest_version_code=100198030&update_version_code=100198030" +
            "&resolution=1080*1920&dpi=480&device_type=ABR-AL80&device_brand=HUAWEI&language=zh&os_api=35&os_version=15" +
            "&ac=wifi&device_model=ABR-AL80&tz_name=Asia/Shanghai&tz_offset=28800&package=com.luna.music&sim_region=cn" +
            "&iid=$iid&device_id=$did&_rticket=${System.currentTimeMillis()}&q=${ProviderHttp.enc(kw)}&cursor=0&count=10"
        val body = ProviderHttp.getString(client, searchUrl, mapOf("User-Agent" to searchUa)) ?: return null
        val groups = ProviderHttp.parseObj(body)?.get("result_groups")?.asArr() ?: return null

        val ranked = mutableListOf<Pair<Int, String>>()
        for (g in groups) {
            for (item in g.asObj()?.get("data")?.asArr().orEmpty()) {
                val track = item.asObj()?.get("entity")?.asObj()?.get("track")?.asObj() ?: continue
                val tid = track["id"]?.asStr()?.takeIf { it.isNotBlank() } ?: continue
                val title = track["name"]?.asStr().orEmpty()
                val artist = track["artists"]?.asArr()?.mapNotNull { it.asObj()?.get("name")?.asStr() }.orEmpty().joinToString(", ")
                val durSec = ((track["duration"]?.asLong() ?: 0L) / 1000L).toInt()
                val score = LyricsTrackMatcher.scoreCandidate(query, title, artist, durSec)
                if (score >= LyricsTrackMatcher.MIN_MATCH_SCORE) ranked.add(score to tid)
            }
        }
        val bestTid = ranked.maxByOrNull { it.first }?.second ?: return null
        val detail = ProviderHttp.parseObj(
            ProviderHttp.getString(client, "https://beta-luna.douyin.com/luna/h5/seo_track?track_id=${ProviderHttp.enc(bestTid)}&device_platform=web"),
        ) ?: return null
        val lyricObj = detail["lyric"]?.asObj() ?: return null
        val content = lyricObj["content"]?.asStr()?.takeIf { it.isNotBlank() } ?: return null
        val type = lyricObj["type"]?.asStr()?.lowercase(Locale.ROOT).orEmpty()
        return when (type) {
            "lrc" -> ProviderHttp.validateLrcOrPlain(content, content, displayName, query)
            "krc" -> {
                val lines = runCatching { SpecialLyricsParsers.parseKrc(Base64.getMimeDecoder().decode(content)) }
                    .getOrDefault(emptyList())
                if (lines.isNotEmpty()) {
                    LyricsTrackMatcher.validateLyrics(LyricsResult(syncedLines = lines, source = displayName), query)
                } else {
                    ProviderHttp.validateLrcOrPlain(null, content, displayName, query)
                }
            }
            else -> ProviderHttp.validateLrcOrPlain(null, content, displayName, query)
        }
    }

    private fun randomDigits(): String = buildString(16) {
        append(1 + rng.nextInt(9))
        repeat(15) { append(rng.nextInt(10)) }
    }
}

// 19. Genius (plain lyrics last-resort HTML scraper)
internal class GeniusLyricsProvider(private val client: OkHttpClient) : LyricsProvider {
    override val id = "genius"
    override val displayName = "Genius"
    override val supportsSynced = false

    private val headers = mapOf(
        "User-Agent" to ProviderHttp.MOBILE_CHROME_UA,
        "Accept" to "text/html,application/json;q=0.9,*/*;q=0.8",
    )

    override suspend fun fetch(query: TrackLyricsQuery, ctx: LyricsLookupContext): LyricsResult? {
        val q = searchTerm(query)
        if (q.isBlank()) return null
        val sections = ProviderHttp.parseObj(
            ProviderHttp.getString(client, "https://genius.com/api/search/multi?q=${ProviderHttp.enc(q)}", headers),
        )?.get("response")?.asObj()?.get("sections")?.asArr() ?: return null

        val queryHasTrans = query.title.contains("translat", ignoreCase = true)
        val candidates = mutableListOf<Pair<Int, String>>()
        for (sec in sections) {
            val sObj = sec.asObj() ?: continue
            val sType = sObj["type"]?.asStr().orEmpty()
            if (sType != "top_hit" && sType != "song") continue
            for (hit in sObj["hits"]?.asArr().orEmpty()) {
                val hObj = hit.asObj() ?: continue
                if (hObj["type"]?.asStr() != "song") continue
                val res = hObj["result"]?.asObj() ?: continue
                val url = res["url"]?.asStr()?.takeIf { it.startsWith("https://genius.com/") } ?: continue
                if (!queryHasTrans && ("-translated" in url.lowercase(Locale.ROOT) || "-translation" in url.lowercase(Locale.ROOT))) {
                    continue
                }
                val title = res["title"]?.asStr().orEmpty()
                val artist = res["artist_names"]?.asStr()
                    ?: res["primary_artist"]?.asObj()?.get("name")?.asStr().orEmpty()
                val score = LyricsTrackMatcher.scoreCandidate(query, title, artist)
                if (score >= LyricsTrackMatcher.MIN_MATCH_SCORE) {
                    candidates.add(score to url)
                }
            }
        }
        val bestUrl = candidates.distinctBy { it.second }.maxByOrNull { it.first }?.second ?: return null
        val html = ProviderHttp.getString(client, bestUrl, headers) ?: return null
        val plain = SpecialLyricsParsers.parseGeniusHtml(html)
        return ProviderHttp.validateLrcOrPlain(null, plain, displayName, query)
    }
}
