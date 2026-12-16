package com.onecast.app

import com.onecast.app.core.model.MediaType
import com.onecast.app.data.source.podcast.RssPodcastParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class RssPodcastParserTest {

    @Test
    fun `parses RSS 2_0 with Podcasting 2_0 chapters transcripts and Podlove`() {
        val xml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd" xmlns:podcast="https://podcastindex.org/namespace/1.0" xmlns:psc="http://podlove.org/simple-chapters">
          <channel>
            <title>99% Invisible</title>
            <itunes:author>Roman Mars</itunes:author>
            <itunes:image href="https://cdn.example.com/99pi.jpg"/>
            <description>Design and architecture.</description>
            <item>
              <title>The Acoustic City</title>
              <guid>ep-42</guid>
              <itunes:duration>42:15</itunes:duration>
              <enclosure url="https://cdn.example.com/ep42.mp3" type="audio/mpeg" length="40000000"/>
              <podcast:chapters url="https://cdn.example.com/ep42.chapters.json" type="application/json+chapters"/>
              <podcast:transcript url="https://cdn.example.com/ep42.vtt" type="text/vtt"/>
              <psc:chapters>
                <psc:chapter start="00:00:00" title="Intro"/>
                <psc:chapter start="00:05:30" title="City Soundscapes"/>
              </psc:chapters>
            </item>
          </channel>
        </rss>
        """.trimIndent()

        val feed = RssPodcastParser.parseFeed(xml, "https://feeds.example.com/99pi.xml")
        assertNotNull(feed)
        assertEquals("99% Invisible", feed!!.show.title)
        assertEquals(MediaType.PODCAST, feed.show.mediaType)
        assertEquals(1, feed.episodes.size)

        val ep = feed.episodes[0]
        assertEquals("The Acoustic City", ep.title)
        assertEquals(2_535_000L, ep.durationMs)
        assertEquals("https://cdn.example.com/ep42.chapters.json", ep.chaptersUrl)
        assertEquals("https://cdn.example.com/ep42.vtt", ep.transcriptUrl)
        assertEquals(2, feed.embeddedChaptersByEpisodeId[ep.id]?.size)
    }
}
