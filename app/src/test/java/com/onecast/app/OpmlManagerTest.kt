package com.onecast.app

import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.CollectionItem
import com.onecast.app.core.model.MediaType
import com.onecast.app.data.source.podcast.OpmlManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpmlManagerTest {

    @Test
    fun `OPML round-trip preserves feed titles and URLs`() {
        val shows = listOf(
            CollectionItem(
                id = "p1",
                mediaType = MediaType.PODCAST,
                title = "99% Invisible & Friends",
                subtitle = "Roman Mars",
                sourceUrl = "https://feeds.simplecast.com/BqbsxVfO",
            ),
        )
        val xml = OpmlManager.exportOpml(shows)
        val parsed = OpmlManager.parseOpml(xml)
        assertEquals(1, parsed.size)
        assertEquals("99% Invisible & Friends", parsed[0].title)
        assertEquals("https://feeds.simplecast.com/BqbsxVfO", parsed[0].feedUrl)

        val m3u = OpmlManager.exportM3u(
            listOf(
                AudioItem(
                    id = "1",
                    mediaType = MediaType.MUSIC,
                    title = "Green",
                    subtitle = "Yoshimura",
                    artistOrAuthor = "Yoshimura",
                    streamUrl = "https://example.com/green.mp3",
                    durationMs = 120_000L,
                ),
            ),
        )
        assertTrue(m3u.startsWith("#EXTM3U"))
        assertTrue(m3u.contains("#EXTINF:120,Yoshimura - Green"))
    }
}
