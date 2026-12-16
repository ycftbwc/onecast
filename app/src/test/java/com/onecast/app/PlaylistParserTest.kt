package com.onecast.app

import com.onecast.app.data.source.radio.PlaylistParser
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistParserTest {

    @Test
    fun `parses M3U PLS ASX and XSPF playlists`() {
        val m3u = """
        #EXTM3U
        #EXTINF:-1,SomaFM Groove Salad
        https://ice2.somafm.com/groovesalad-128-aac
        """.trimIndent()
        val m3uRes = PlaylistParser.parse(m3u)
        assertEquals(1, m3uRes.size)
        assertEquals("SomaFM Groove Salad", m3uRes[0].title)

        val pls = """
        [playlist]
        NumberOfEntries=1
        File1=https://stream.example.org/radio.mp3
        Title1=KEXP Live
        """.trimIndent()
        val plsRes = PlaylistParser.parse(pls)
        assertEquals(1, plsRes.size)
        assertEquals("KEXP Live", plsRes[0].title)
        assertEquals("https://stream.example.org/radio.mp3", plsRes[0].streamUrl)

        val asx = "<asx version=\"3.0\"><entry><ref href=\"https://radio.asx/live.aac\"/></entry></asx>"
        assertEquals("https://radio.asx/live.aac", PlaylistParser.parse(asx)[0].streamUrl)

        val xspf = "<playlist><trackList><track><location>https://radio.xspf/stream.ogg</location></track></trackList></playlist>"
        assertEquals("https://radio.xspf/stream.ogg", PlaylistParser.parse(xspf)[0].streamUrl)
    }
}
