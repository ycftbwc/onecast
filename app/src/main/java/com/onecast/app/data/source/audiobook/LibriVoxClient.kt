package com.onecast.app.data.source.audiobook

import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.CollectionDetail
import com.onecast.app.core.model.CollectionItem
import com.onecast.app.core.model.MediaType
import com.onecast.app.core.network.NetworkModule
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
data class LibriVoxResponse(
    val books: List<LibriVoxBookDto> = emptyList(),
)

@Serializable
data class LibriVoxBookDto(
    val id: String = "",
    val title: String = "",
    val description: String = "",
    val language: String = "",
    @SerialName("copyright_year") val copyrightYear: String = "",
    @SerialName("num_sections") val numSections: String = "",
    @SerialName("url_rss") val urlRss: String = "",
    @SerialName("url_zip_file") val urlZipFile: String = "",
    @SerialName("url_iarchive") val urlIarchive: String = "",
    val totaltime: String = "",
    val totaltimesecs: Long = 0L,
    @SerialName("coverart_jpg") val coverArtJpg: String = "",
    @SerialName("coverart_thumbnail") val coverArtThumb: String = "",
    val authors: List<LibriVoxAuthorDto> = emptyList(),
    val genres: List<LibriVoxGenreDto> = emptyList(),
    val sections: List<LibriVoxSectionDto> = emptyList(),
)

@Serializable
data class LibriVoxAuthorDto(
    @SerialName("first_name") val firstName: String = "",
    @SerialName("last_name") val lastName: String = "",
)

@Serializable
data class LibriVoxGenreDto(
    val name: String = "",
)

@Serializable
data class LibriVoxSectionDto(
    val id: String = "",
    @SerialName("section_number") val sectionNumber: String = "",
    val title: String = "",
    @SerialName("listen_url") val listenUrl: String = "",
    val playtime: String = "",
)

object LibriVoxParser {
    fun parseBooksJson(rawJson: String): List<CollectionDetail> {
        val resp = runCatching { NetworkModule.json.decodeFromString<LibriVoxResponse>(rawJson) }.getOrNull()
            ?: return emptyList()
        return resp.books.map { it.toCollectionDetail() }
    }

    fun resolveCoverUrl(book: LibriVoxBookDto): String {
        if (book.coverArtJpg.startsWith("http")) return book.coverArtJpg
        if (book.coverArtThumb.startsWith("http")) return book.coverArtThumb
        val iaIdentifier = book.urlIarchive.trimEnd('/').substringAfterLast('/', "")
        if (iaIdentifier.isNotBlank() && book.urlIarchive.contains("archive.org")) {
            return "https://archive.org/services/img/$iaIdentifier"
        }
        return ""
    }

    fun LibriVoxBookDto.toCollectionDetail(): CollectionDetail {
        val authorName = authors.joinToString(", ") { "${it.firstName} ${it.lastName}".trim() }
            .ifBlank { "LibriVox Volunteer" }
        val cleanDesc = description.replace(Regex("<[^>]+>"), "").trim()
        val art = resolveCoverUrl(this)
        val colId = "lv_$id"
        val chapterTotal = sections.size.takeIf { it > 0 } ?: (numSections.toIntOrNull() ?: 0)
        val genreLabel = genres.firstOrNull()?.name.orEmpty()

        val chapters = sections.mapIndexedNotNull { idx, sec ->
            if (sec.listenUrl.isBlank()) return@mapIndexedNotNull null
            val chNum = sec.sectionNumber.toIntOrNull() ?: (idx + 1)
            val durSec = sec.playtime.toLongOrNull() ?: 0L
            AudioItem(
                id = "lv_${id}_ch_${sec.id.ifBlank { chNum.toString() }}",
                mediaType = MediaType.AUDIOBOOK,
                title = sec.title.ifBlank { "Chapter $chNum" },
                subtitle = "$authorName · Ch. $chNum of $chapterTotal",
                artistOrAuthor = authorName,
                collectionId = colId,
                collectionTitle = title,
                artworkUrl = art,
                streamUrl = sec.listenUrl,
                durationMs = durSec * 1000L,
                chapterIndex = chNum,
                chapterCount = chapterTotal,
                codec = "MP3",
            )
        }

        val col = CollectionItem(
            id = colId,
            mediaType = MediaType.AUDIOBOOK,
            title = title,
            subtitle = listOfNotNull(
                authorName,
                "$chapterTotal chapters".takeIf { chapterTotal > 0 },
                totaltime.takeIf { it.isNotBlank() },
            ).joinToString(" · "),
            author = authorName,
            artworkUrl = art,
            sourceUrl = urlRss.ifBlank { "https://librivox.org/api/feed/audiobooks/?id=$id&extended=1&format=json" },
            itemCount = chapterTotal,
            year = copyrightYear,
            description = cleanDesc,
            totalDurationMs = totaltimesecs * 1000L,
        )

        val chips = listOfNotNull(
            language.takeIf { it.isNotBlank() },
            genreLabel.takeIf { it.isNotBlank() },
            "Public Domain",
        ).toImmutableList()

        return CollectionDetail(
            collection = col,
            items = chapters.toImmutableList(),
            metadataChips = chips,
        )
    }
}

class LibriVoxClient(private val httpClient: OkHttpClient) {
    suspend fun browseRecent(limit: Int = 20, offset: Int = 0): List<CollectionDetail> = withContext(Dispatchers.IO) {
        val url = "https://librivox.org/api/feed/audiobooks/".toHttpUrl().newBuilder()
            .addQueryParameter("format", "json")
            .addQueryParameter("extended", "1")
            .addQueryParameter("coverart", "1")
            .addQueryParameter("limit", limit.toString())
            .addQueryParameter("offset", offset.toString())
            .build()
        fetchAndParse(url.toString())
    }

    suspend fun searchByTitleOrAuthor(query: String, limit: Int = 20): List<CollectionDetail> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        val byTitleUrl = "https://librivox.org/api/feed/audiobooks/".toHttpUrl().newBuilder()
            .addQueryParameter("format", "json")
            .addQueryParameter("extended", "1")
            .addQueryParameter("coverart", "1")
            .addQueryParameter("title", "^$clean")
            .addQueryParameter("limit", limit.toString())
            .build()
        val titleHits = fetchAndParse(byTitleUrl.toString())
        if (titleHits.isNotEmpty()) return@withContext titleHits

        val byAuthorUrl = "https://librivox.org/api/feed/audiobooks/".toHttpUrl().newBuilder()
            .addQueryParameter("format", "json")
            .addQueryParameter("extended", "1")
            .addQueryParameter("coverart", "1")
            .addQueryParameter("author", clean)
            .addQueryParameter("limit", limit.toString())
            .build()
        fetchAndParse(byAuthorUrl.toString())
    }

    suspend fun searchByGenre(genre: String, limit: Int = 20): List<CollectionDetail> = withContext(Dispatchers.IO) {
        val url = "https://librivox.org/api/feed/audiobooks/".toHttpUrl().newBuilder()
            .addQueryParameter("format", "json")
            .addQueryParameter("extended", "1")
            .addQueryParameter("coverart", "1")
            .addQueryParameter("genre", genre)
            .addQueryParameter("limit", limit.toString())
            .build()
        fetchAndParse(url.toString())
    }

    suspend fun getBookDetail(bookId: String): CollectionDetail? = withContext(Dispatchers.IO) {
        val cleanId = bookId.removePrefix("lv_")
        val url = "https://librivox.org/api/feed/audiobooks/".toHttpUrl().newBuilder()
            .addQueryParameter("format", "json")
            .addQueryParameter("extended", "1")
            .addQueryParameter("coverart", "1")
            .addQueryParameter("id", cleanId)
            .build()
        fetchAndParse(url.toString()).firstOrNull()
    }

    private fun fetchAndParse(url: String): List<CollectionDetail> {
        val req = Request.Builder().url(url).build()
        val body = runCatching {
            httpClient.newCall(req).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
        }.getOrNull() ?: return emptyList()
        return LibriVoxParser.parseBooksJson(body)
    }
}
