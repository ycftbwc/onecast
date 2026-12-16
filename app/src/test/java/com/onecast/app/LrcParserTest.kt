package com.onecast.app

import com.onecast.app.data.source.music.LrcParser
import org.junit.Assert.assertEquals
import org.junit.Test

class LrcParserTest {

    @Test
    fun `parses synced lines and multi-timestamps in chronological order`() {
        val lrc = """
        [00:18.50]Quiet rain on cedar eaves
        [01:32.00][02:14.25]Warm analog chords
        [00:05.1]Intro breath
        """.trimIndent()

        val lines = LrcParser.parse(lrc)
        assertEquals(4, lines.size)
        assertEquals(5100L, lines[0].timeMs)
        assertEquals("Intro breath", lines[0].text)
        assertEquals(18500L, lines[1].timeMs)
        assertEquals(92000L, lines[2].timeMs)
        assertEquals(134250L, lines[3].timeMs)

        assertEquals(1, LrcParser.activeLineIndex(lines, 30_000L))
        assertEquals(2, LrcParser.activeLineIndex(lines, 91_900L, offsetMs = 200L))
    }
}
