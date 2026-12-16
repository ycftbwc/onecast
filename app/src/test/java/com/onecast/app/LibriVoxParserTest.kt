package com.onecast.app

import com.onecast.app.core.model.MediaType
import com.onecast.app.data.source.audiobook.LibriVoxParser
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
}
