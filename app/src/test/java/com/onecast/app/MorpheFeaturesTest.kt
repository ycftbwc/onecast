package com.onecast.app

import com.onecast.app.core.model.AudioSettings
import com.onecast.app.data.source.music.ExternalMusicLinkResolver
import com.onecast.app.data.source.music.LinkSanitizer
import com.onecast.app.data.source.music.SponsorBlockParser
import com.onecast.app.data.source.podcast.RssPodcastParser
import com.onecast.app.playback.AbLoopLogic
import com.onecast.app.playback.AudioEffectsController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MorpheFeaturesTest {

    @Test
    fun `has 24 valid 5-band EQ presets`() {
        assertEquals(24, AudioEffectsController.PRESETS.size)
        AudioEffectsController.PRESETS.forEach { preset ->
            assertTrue(preset.name.isNotBlank())
            assertEquals(5, preset.bandOffsetsMb.size)
        }
    }

    @Test
    fun `LinkSanitizer strips tracking parameters cleanly`() {
        val dirty = "https://music.youtube.com/watch?v=dQw4w9WgXcQ&si=abcdef123&feature=share&utm_source=yt"
        val clean = LinkSanitizer.clean(dirty)
        assertEquals("https://music.youtube.com/watch?v=dQw4w9WgXcQ", clean)
    }

    @Test
    fun `SponsorBlockParser parses and detects active segment`() {
        val json = """
        [
          {"category": "music_offtopic", "segment": [12.5, 28.0]},
          {"category": "outro", "segment": [190.0, 215.0]}
        ]
        """.trimIndent()
        val segs = SponsorBlockParser.parseSegments(json)
        assertEquals(2, segs.size)
        assertEquals(12_500L, segs[0].startMs)
        assertEquals(28_000L, segs[0].endMs)

        val hit = SponsorBlockParser.findActiveSegment(segs, 15_000L)
        assertNotNull(hit)
        assertEquals("music_offtopic", hit!!.category)
    }

    @Test
    fun `AbLoopLogic triggers only inside valid A-B bounds`() {
        assertFalse(AbLoopLogic.shouldLoopBack(10_000L, null, 20_000L))
        assertFalse(AbLoopLogic.shouldLoopBack(15_000L, 10_000L, 20_000L))
        assertTrue(AbLoopLogic.shouldLoopBack(20_500L, 10_000L, 20_000L))
    }

    @Test
    fun `ExternalMusicLinkResolver identifies Spotify Apple TIDAL Deezer`() {
        assertTrue(ExternalMusicLinkResolver.isExternalMusicServiceUrl("https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC"))
        assertTrue(ExternalMusicLinkResolver.isExternalMusicServiceUrl("https://music.apple.com/us/album/green/12345"))
        assertTrue(ExternalMusicLinkResolver.isExternalMusicServiceUrl("https://tidal.com/browse/track/999"))
        assertFalse(ExternalMusicLinkResolver.isExternalMusicServiceUrl("https://feeds.simplecast.com/BqbsxVfO"))
    }

    @Test
    fun `default cache setting is unlimited and RSS strips DOCTYPE`() {
        assertEquals(AudioSettings.CACHE_UNLIMITED, AudioSettings().cacheLimitBytes)
        val xmlWithDoctype = """
        <?xml version="1.0" encoding="UTF-8"?>
        <!DOCTYPE rss PUBLIC "-//Netscape//DTD RSS 0.91//EN" "http://my.netscape.com/publish/formats/rss-0.91.dtd">
        <rss version="2.0"><channel><title>Safe Cast</title><item><title>Ep 1</title><enclosure url="https://ex.com/1.mp3" type="audio/mpeg"/></item></channel></rss>
        """.trimIndent()
        val parsed = RssPodcastParser.parseFeed(xmlWithDoctype, "https://ex.com/feed.xml")
        assertNotNull(parsed)
        assertEquals("Safe Cast", parsed!!.show.title)
        assertEquals(1, parsed.episodes.size)
    }
}
