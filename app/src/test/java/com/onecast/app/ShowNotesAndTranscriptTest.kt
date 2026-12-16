package com.onecast.app

import com.onecast.app.data.source.podcast.ShowNotesFormatter
import com.onecast.app.data.source.podcast.TranscriptParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShowNotesAndTranscriptTest {

    @Test
    fun `strips HTML and extracts clickable timestamps`() {
        val html = "<p>Intro at <b>00:45</b> and deep dive at 1:02:10.</p>"
        val formatted = ShowNotesFormatter.format(html)
        assertTrue(!formatted.cleanText.contains("<p>"))
        assertEquals(2, formatted.timestamps.size)
        assertEquals(45_000L, formatted.timestamps[0].positionMs)
        assertEquals(3_730_000L, formatted.timestamps[1].positionMs)
    }

    @Test
    fun `parses VTT and JSON chapters`() {
        val vtt = """
        WEBVTT

        00:00:01.000 --> 00:00:04.500
        Welcome to <i>OneCast</i>.
        """.trimIndent()
        val cues = TranscriptParser.parseTranscript(vtt)
        assertEquals(1, cues.size)
        assertEquals(1000L, cues[0].startMs)
        assertEquals("Welcome to OneCast.", cues[0].text)

        val chJson = "{\"chapters\":[{\"startTime\":0.0,\"title\":\"Opening\"},{\"startTime\":92.5,\"title\":\"Part Two\"}]}"
        val chapters = TranscriptParser.parseJsonChapters(chJson)
        assertEquals(2, chapters.size)
        assertEquals(92_500L, chapters[1].startMs)
    }
}
