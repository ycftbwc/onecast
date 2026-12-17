package com.onecast.app

import com.onecast.app.core.model.MediaType
import com.onecast.app.data.source.audiobook.LibriVoxParser
import com.onecast.app.data.source.audiobook.LibriVoxClient
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test

class LibriVoxParserTest {

    @Test
    fun `parses LibriVox JSON and falls back to Archive org cover`() {
        val json = """
        {
          "books": [
            {
              "id": "51",
              "title": "Moby-Dick; or, The Whale",
              "description": "<p>Call me Ishmael.</p>",
              "language": "English",
              "num_sections": "2",
              "url_iarchive": "https://archive.org/details/moby_dick_librivox",
              "totaltime": "24:00:00",
              "totaltimesecs": 86400,
              "authors": [{"first_name": "Herman", "last_name": "Melville"}],
              "genres": [{"name": "Nautical Fiction"}],
              "sections": [
                {"id": "101", "section_number": "1", "title": "Chapter 1: Loomings", "listen_url": "https://archive.org/download/moby_dick/01.mp3", "playtime": "900"}
              ]
            }
          ]
        }
        """.trimIndent()

        val books = LibriVoxParser.parseBooksJson(json)
        assertEquals(1, books.size)
        val detail = books[0]
        assertEquals("lv_51", detail.collection.id)
        assertEquals(MediaType.AUDIOBOOK, detail.collection.mediaType)
        assertEquals("https://archive.org/services/img/moby_dick_librivox", detail.collection.artworkUrl)
        assertEquals("Herman Melville", detail.collection.author)
        assertEquals(1, detail.items.size)
        assertEquals(900_000L, detail.items[0].durationMs)
    }
    @Test
    fun `requests keep common parameters and search falls back to author`() = runBlocking {
        val urls = mutableListOf<okhttp3.HttpUrl>()
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            urls.add(request.url)
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("{\"books\":[]}".toResponseBody()).build()
        }.build()
        val client = LibriVoxClient(http)
        client.browseRecent(7, 3)
        client.searchByTitleOrAuthor("  Jane Doe  ", 4)
        client.searchByGenre("Science Fiction", 5)
        client.getBookDetail("lv_51")

        assertEquals(5, urls.size)
        urls.forEach {
            assertEquals("json", it.queryParameter("format"))
            assertEquals("1", it.queryParameter("extended"))
            assertEquals("1", it.queryParameter("coverart"))
        }
        assertEquals("7", urls[0].queryParameter("limit"))
        assertEquals("3", urls[0].queryParameter("offset"))
        assertEquals("^Jane Doe", urls[1].queryParameter("title"))
        assertEquals("Jane Doe", urls[2].queryParameter("author"))
        assertEquals("4", urls[2].queryParameter("limit"))
        assertEquals("Science Fiction", urls[3].queryParameter("genre"))
        assertEquals("5", urls[3].queryParameter("limit"))
        assertEquals("51", urls[4].queryParameter("id"))
    }
}
