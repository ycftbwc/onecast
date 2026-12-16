package com.onecast.app.data.source.radio

import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.MediaType
import com.onecast.app.core.network.NetworkModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress

@Serializable
data class RadioStationDto(
    val stationuuid: String = "",
    val name: String = "",
    val url: String = "",
    @SerialName("url_resolved") val urlResolved: String = "",
    val favicon: String = "",
    val tags: String = "",
    val countrycode: String = "",
    val state: String = "",
    val language: String = "",
    val codec: String = "",
    val bitrate: Int = 0,
    val votes: Int = 0,
    val clickcount: Int = 0,
)

class RadioBrowserClient(private val httpClient: OkHttpClient) {
    @Volatile
    private var cachedServers: List<String> = emptyList()

    companion object {
        private val FALLBACK_SERVERS = listOf(
            "de1.api.radio-browser.info",
            "nl1.api.radio-browser.info",
            "at1.api.radio-browser.info",
        )
    }

    private fun resolveServers(): List<String> {
        if (cachedServers.isNotEmpty()) return cachedServers
        val discovered = runCatching {
            InetAddress.getAllByName("all.api.radio-browser.info")
                .mapNotNull { addr -> addr.canonicalHostName?.takeIf { it.contains("radio-browser.info") } }
                .distinct()
                .shuffled()
        }.getOrDefault(emptyList())
        val result = (discovered + FALLBACK_SERVERS).distinct()
        cachedServers = result
        return result
    }

    suspend fun getTopStations(limit: Int = 30): List<AudioItem> = withContext(Dispatchers.IO) {
        fetchStations("/json/stations/topclick/$limit")
    }

    suspend fun getStationsByTag(tag: String, limit: Int = 30): List<AudioItem> = withContext(Dispatchers.IO) {
        fetchStations("/json/stations/bytag/${tag.trim()}?limit=$limit&order=votes&reverse=true&hidebroken=true")
    }

    suspend fun searchStations(query: String, limit: Int = 30): List<AudioItem> = withContext(Dispatchers.IO) {
        val encoded = java.net.URLEncoder.encode(query.trim(), "UTF-8")
        fetchStations("/json/stations/search?name=$encoded&limit=$limit&order=votes&reverse=true&hidebroken=true")
    }

    suspend fun notifyStationClick(stationUuid: String) = withContext(Dispatchers.IO) {
        if (stationUuid.isBlank()) return@withContext
        val server = resolveServers().firstOrNull() ?: return@withContext
        runCatching {
            val req = Request.Builder()
                .url("https://$server/json/url/$stationUuid")
                .header("User-Agent", NetworkModule.USER_AGENT)
                .build()
            httpClient.newCall(req).execute().close()
        }
    }

    suspend fun resolvePlaylistUrl(url: String, fallbackTitle: String = "Live Station"): AudioItem? = withContext(Dispatchers.IO) {
        val lower = url.lowercase()
        val finalStream = if (lower.endsWith(".m3u") || lower.endsWith(".m3u8") || lower.endsWith(".pls") || lower.endsWith(".asx") || lower.endsWith(".xspf")) {
            val body = runCatching {
                httpClient.newCall(Request.Builder().url(url).build()).execute().use { r ->
                    if (r.isSuccessful) r.body?.string() else null
                }
            }.getOrNull()
            val entries = body?.let { PlaylistParser.parse(it, fallbackTitle) }.orEmpty()
            entries.firstOrNull()
        } else {
            ParsedStreamEntry(fallbackTitle, url)
        } ?: return@withContext null

        AudioItem(
            id = "radio_${finalStream.streamUrl.hashCode()}",
            mediaType = MediaType.RADIO,
            title = finalStream.title,
            subtitle = "Live stream · Custom URL",
            artistOrAuthor = "Internet Radio",
            streamUrl = finalStream.streamUrl,
            isLive = true,
            codec = "STREAM",
        )
    }

    private fun fetchStations(pathAndQuery: String): List<AudioItem> {
        for (host in resolveServers()) {
            val url = "https://$host$pathAndQuery".toHttpUrl()
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", NetworkModule.USER_AGENT)
                .build()
            val parsed = runCatching {
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string() ?: return@use null
                    NetworkModule.json.decodeFromString<List<RadioStationDto>>(body)
                }
            }.getOrNull()
            if (parsed != null) {
                return parsed
                    .filter { (it.urlResolved.isNotBlank() || it.url.isNotBlank()) && it.name.isNotBlank() }
                    .map { it.toAudioItem() }
            }
        }
        return emptyList()
    }

    private fun RadioStationDto.toAudioItem(): AudioItem {
        val stream = urlResolved.ifBlank { url }
        val kbps = if (bitrate > 0) "$bitrate kbps" else "Live"
        val cc = countrycode.uppercase().ifBlank { "Global" }
        val tagSummary = tags.split(",").map { it.trim() }.filter { it.isNotBlank() }.take(2).joinToString(" · ")
        val sub = listOfNotNull(
            "Live stream",
            kbps,
            cc.takeIf { it.isNotBlank() },
            tagSummary.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        return AudioItem(
            id = "radio_${stationuuid.ifBlank { stream.hashCode().toString() }}",
            mediaType = MediaType.RADIO,
            title = name.trim(),
            subtitle = sub,
            artistOrAuthor = "$cc · ${codec.ifBlank { "Radio" }}",
            artworkUrl = favicon.takeIf { it.startsWith("http") }.orEmpty(),
            streamUrl = stream,
            bitrateKbps = bitrate,
            codec = codec.ifBlank { "MP3" },
            isLive = true,
        )
    }
}
