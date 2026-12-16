package com.onecast.app.data.source.music

import com.onecast.app.core.model.LyricsLine
import com.onecast.app.core.model.LyricsResult
import com.onecast.app.core.network.NetworkModule
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

object LrcParser {
    private val TIMESTAMP_REGEX = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]")

    fun parse(lrcContent: String?): List<LyricsLine> {
        if (lrcContent.isNullOrBlank()) return emptyList()
        val result = mutableListOf<LyricsLine>()
        for (rawLine in lrcContent.lineSequence()) {
            val matches = TIMESTAMP_REGEX.findAll(rawLine).toList()
            if (matches.isEmpty()) continue
            val text = rawLine.replace(TIMESTAMP_REGEX, "").trim()
            for (m in matches) {
                val min = m.groupValues[1].toLongOrNull() ?: 0L
                val sec = m.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = m.groupValues[3]
                val ms = when (fracRaw.length) {
                    0 -> 0L
                    1 -> fracRaw.toLong() * 100L
                    2 -> fracRaw.toLong() * 10L
                    else -> fracRaw.take(3).toLong()
                }
                val totalMs = (min * 60L + sec) * 1000L + ms
                result.add(LyricsLine(timeMs = totalMs, text = text.ifBlank { "♪" }))
            }
        }
        return result.sortedBy { it.timeMs }
    }

    fun activeLineIndex(lines: List<LyricsLine>, positionMs: Long, offsetMs: Long = 0L): Int {
        if (lines.isEmpty()) return -1
        val adjusted = positionMs + offsetMs
        var lo = 0
        var hi = lines.lastIndex
        var ans = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].timeMs <= adjusted) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }
}

@Serializable
internal data class LrclibDto(
    val id: Long = 0,
    val trackName: String? = null,
    val artistName: String? = null,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
    val instrumental: Boolean = false,
)

class LrclibClient(private val httpClient: OkHttpClient) {
    suspend fun fetchLyrics(title: String, artist: String, durationSec: Int): LyricsResult? = withContext(Dispatchers.IO) {
        val cleanTitle = title.replace(Regex("\\(.*?\\)|\\[.*?\\]"), "").trim().ifBlank { title }
        val cleanArtist = artist.substringBefore(",").substringBefore("&").trim().ifBlank { artist }

        val getUrl = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", cleanTitle)
            .addQueryParameter("artist_name", cleanArtist)
            .apply { if (durationSec > 0) addQueryParameter("duration", durationSec.toString()) }
            .build()
        executeSingle(getUrl.toString())?.let { return@withContext it }

        val searchUrl = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", "$cleanArtist $cleanTitle".trim())
            .build()
        executeSearch(searchUrl.toString())
    }

    private fun executeSingle(url: String): LyricsResult? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", NetworkModule.USER_AGENT)
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val dto = NetworkModule.json.decodeFromString<LrclibDto>(body)
                dto.toResult()
            }
        }.getOrNull()
    }

    private fun executeSearch(url: String): LyricsResult? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", NetworkModule.USER_AGENT)
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val list = NetworkModule.json.decodeFromString<List<LrclibDto>>(body)
                val best = list.firstOrNull { !it.syncedLyrics.isNullOrBlank() } ?: list.firstOrNull()
                best?.toResult()
            }
        }.getOrNull()
    }

    private fun LrclibDto.toResult(): LyricsResult? {
        val synced = LrcParser.parse(syncedLyrics)
        val plain = plainLyrics.orEmpty().trim()
        if (synced.isEmpty() && plain.isBlank() && !instrumental) return null
        return LyricsResult(
            syncedLines = synced.toImmutableList(),
            plainText = plain,
            source = "LRCLIB",
            isInstrumental = instrumental,
        )
    }
}
