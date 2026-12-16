package com.onecast.app.data.source.podcast

import com.onecast.app.core.model.CollectionItem
import com.onecast.app.core.model.MediaType
import com.onecast.app.core.network.NetworkModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
internal data class ItunesSearchResponse(val results: List<ItunesPodcastDto> = emptyList())

@Serializable
internal data class ItunesPodcastDto(
    val collectionId: Long = 0L,
    val collectionName: String = "",
    val artistName: String = "",
    val feedUrl: String = "",
    val artworkUrl600: String = "",
    val artworkUrl100: String = "",
    val primaryGenreName: String = "",
    val trackCount: Int = 0,
)

class ItunesPodcastClient(private val httpClient: OkHttpClient) {
    suspend fun searchPodcasts(query: String, limit: Int = 25): List<CollectionItem> = withContext(Dispatchers.IO) {
        val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("media", "podcast")
            .addQueryParameter("entity", "podcast")
            .addQueryParameter("term", query.trim())
            .addQueryParameter("limit", limit.toString())
            .build()
        val req = Request.Builder().url(url).build()
        val body = runCatching {
            httpClient.newCall(req).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
        }.getOrNull() ?: return@withContext emptyList()
        val parsed = runCatching { NetworkModule.json.decodeFromString<ItunesSearchResponse>(body) }.getOrNull()
            ?: return@withContext emptyList()
        parsed.results
            .filter { it.feedUrl.isNotBlank() && it.collectionName.isNotBlank() }
            .map { dto ->
                CollectionItem(
                    id = "pod_${dto.feedUrl.hashCode()}",
                    mediaType = MediaType.PODCAST,
                    title = dto.collectionName,
                    subtitle = listOfNotNull(dto.artistName.takeIf { it.isNotBlank() }, dto.primaryGenreName.takeIf { it.isNotBlank() }).joinToString(" · "),
                    author = dto.artistName,
                    artworkUrl = dto.artworkUrl600.ifBlank { dto.artworkUrl100 },
                    sourceUrl = dto.feedUrl,
                    itemCount = dto.trackCount,
                )
            }
    }
}
