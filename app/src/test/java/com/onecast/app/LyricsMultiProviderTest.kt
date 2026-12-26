package com.onecast.app

import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.LyricsLine
import com.onecast.app.core.model.LyricsResult
import com.onecast.app.core.model.MediaType
import com.onecast.app.data.source.music.LrcParser
import com.onecast.app.data.source.music.LyricsAggregator
import com.onecast.app.data.source.music.LyricsLookupContext
import com.onecast.app.data.source.music.LyricsProvider
import com.onecast.app.data.source.music.LyricsTrackMatcher
import com.onecast.app.data.source.music.SpecialLyricsParsers
import com.onecast.app.data.source.music.TrackLyricsQuery
import com.onecast.app.data.source.music.TtmlParser
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.DeflaterOutputStream

class LyricsMultiProviderTest {

    private fun musicItem(
        title: String = "Blinding Lights",
        artist: String = "The Weeknd",
        durationMs: Long = 200_000L,
        id: String = "yt_4NRXx6U8ABQ",
        streamUrl: String = "onecast://yt/4NRXx6U8ABQ",
        collectionTitle: String = "After Hours",
    ) = AudioItem(
        id = id,
        mediaType = MediaType.MUSIC,
        title = title,
        subtitle = artist,
        artistOrAuthor = artist,
        collectionTitle = collectionTitle,
        streamUrl = streamUrl,
        durationMs = durationMs,
    )

    private fun syncedResult(source: String, lastTimeMs: Long = 120_000L) = LyricsResult(
        syncedLines = listOf(
            LyricsLine(10_000L, "First line"),
            LyricsLine(lastTimeMs, "Second line"),
        ),
        source = source,
    )

    private fun plainResult(source: String, text: String = "Line one\nLine two") = LyricsResult(
        plainText = text,
        source = source,
    )

    @Test
    fun `matcher strips video noise, blocks wrong variants and duration mismatch, allows cross-script`() {
        assertEquals(
            "Blinding Lights",
            LyricsTrackMatcher.stripVideoNoise("The Weeknd - Blinding Lights (Official Music Video) [4K]", "The Weeknd"),
        )
        assertEquals(
            "The Weeknd - Blinding Lights",
            LyricsTrackMatcher.stripVideoNoise("The Weeknd - Blinding Lights (Official Music Video) [4K]"),
        )
        assertEquals(
            "Blinding Lights",
            LyricsTrackMatcher.stripVideoNoise("The Weeknd - Blinding Lights (Official Audio)", "The Weeknd"),
        )
        assertEquals(
            "Blinding Lights (Acoustic)",
            LyricsTrackMatcher.stripVideoNoise("Blinding Lights (Acoustic) (Official Video)"),
        )

        val query = TrackLyricsQuery.from(musicItem(title = "Blinding Lights (Official Video)"))
        assertEquals("4NRXx6U8ABQ", query.videoId)
        assertEquals("Blinding Lights", query.cleanTitle)

        assertTrue(LyricsTrackMatcher.scoreCandidate(query, "Blinding Lights", "The Weeknd", 200) >= LyricsTrackMatcher.MIN_MATCH_SCORE)
        assertEquals(-1, LyricsTrackMatcher.scoreCandidate(query, "Blinding Lights (Remix)", "The Weeknd & ROSALÍA", 200))
        assertEquals(-1, LyricsTrackMatcher.scoreCandidate(query, "Blinding Lights (Acoustic)", "The Weeknd", 200))
        assertEquals(-1, LyricsTrackMatcher.scoreCandidate(query, "Blinding Lights (Karaoke)", "The Weeknd", 200))
        assertEquals(-1, LyricsTrackMatcher.scoreCandidate(query, "Blinding Lights (Live)", "The Weeknd", 200))
        assertEquals(-1, LyricsTrackMatcher.scoreCandidate(query, "Blinding Lights", "The Weeknd", 240))
        assertEquals(-1, LyricsTrackMatcher.scoreCandidate(query, "Save Your Tears", "The Weeknd", 200))
        assertEquals(-1, LyricsTrackMatcher.scoreCandidate(query, "Blinding Lights", "Totally Other Artist", 200))

        val remixQuery = TrackLyricsQuery.from(musicItem(title = "Blinding Lights (Remix)", durationMs = 216_000L))
        assertEquals(-1, LyricsTrackMatcher.scoreCandidate(remixQuery, "Blinding Lights", "The Weeknd", 216))
        assertTrue(LyricsTrackMatcher.scoreCandidate(remixQuery, "Blinding Lights (Remix)", "The Weeknd", 216) >= LyricsTrackMatcher.MIN_MATCH_SCORE)

        val jpQuery = TrackLyricsQuery.from(musicItem(title = "アイドル", artist = "YOASOBI", durationMs = 213_000L))
        assertTrue(LyricsTrackMatcher.scoreCandidate(jpQuery, "アイドル", "夜遊び", 214) >= LyricsTrackMatcher.MIN_MATCH_SCORE)
        assertEquals(-1, LyricsTrackMatcher.scoreCandidate(jpQuery, "アイドル", "夜遊び", 225))
    }

    @Test
    fun `validateLyrics enforces duration, downgrades fake sync, and detects instrumental`() {
        val query = TrackLyricsQuery.from(musicItem(durationMs = 200_000L))

        assertNull(LyricsTrackMatcher.validateLyrics(syncedResult("TTML", 100_000L), query, bodyDurationMs = 260_000L))
        assertNull(LyricsTrackMatcher.validateLyrics(syncedResult("LRC", 245_000L), query))

        val fakeSynced = LyricsResult(
            syncedLines = listOf(LyricsLine(0L, "Line one"), LyricsLine(0L, "Line two")),
            source = "Fake",
        )
        val downgraded = LyricsTrackMatcher.validateLyrics(fakeSynced, query)
        assertNotNull(downgraded)
        assertTrue(downgraded!!.syncedLines.isEmpty())
        assertTrue(downgraded.plainText.contains("Line one"))

        val cnInst = LyricsTrackMatcher.validateLyrics(plainResult("NetEase", "纯音乐，请欣赏"), query)
        assertNotNull(cnInst)
        assertTrue(cnInst!!.isInstrumental)

        assertNull(LyricsTrackMatcher.validateLyrics(plainResult("Tiny", "Only one line"), query))
    }

    @Test
    fun `LrcParser strips enhanced word tags, applies offset, skips headers, and decodes entities`() {
        val lrc = """
        [ti:Sample]
        [ar:Artist]
        [offset:500]
        [00:10.50]<00:10.50>Hello <00:11.00>world &amp; friends
        [00:15.00]Second line
        """.trimIndent()
        val lines = LrcParser.parse(lrc)
        assertEquals(2, lines.size)
        assertEquals(10_000L, lines[0].timeMs)
        assertEquals("Hello world & friends", lines[0].text)
        assertEquals(14_500L, lines[1].timeMs)
    }

    @Test
    fun `TtmlParser reads body dur and skips x-translation and x-roman`() {
        val xml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
          <body dur="03:20.000">
            <div>
              <p begin="00:00:12.500" end="00:00:15.000">
                <span>Hello </span><span>world</span>
                <span ttm:role="x-translation">Merhaba dünya</span>
                <span ttm:role="x-roman">he-lo</span>
              </p>
              <p begin="16.2s" end="19s">Second line</p>
              <p begin="20000ms" ttm:role="x-translation">Skipped whole line</p>
            </div>
          </body>
        </tt>
        """.trimIndent()
        val parsed = TtmlParser.parse(xml)
        assertEquals(200_000L, parsed.bodyDurationMs)
        assertEquals(2, parsed.lines.size)
        assertEquals(12_500L, parsed.lines[0].timeMs)
        assertEquals("Hello world", parsed.lines[0].text)
        assertEquals(16_200L, parsed.lines[1].timeMs)
        assertEquals("Second line", parsed.lines[1].text)
    }

    @Test
    fun `SpecialLyricsParsers handle Lyricify, YRC, KRC, PetitLyrics WSY and LSY, and Genius HTML`() {
        val lyricifyLines = SpecialLyricsParsers.parseLyricify("[type:LyricifyLines]\n[27395,30189]I been tryna call\n[30189,32873]On my own")
        assertEquals(2, lyricifyLines.size)
        assertEquals(27_395L, lyricifyLines[0].timeMs)

        val lyricifySyl = SpecialLyricsParsers.parseLyricify("[type:LyricifySyllable]\n[5,5]Hel(1000,200)lo (1200,300)world(1500,400)")
        assertEquals(1, lyricifySyl.size)
        assertEquals(1_000L, lyricifySyl[0].timeMs)
        assertEquals("Hello world", lyricifySyl[0].text)

        val yrc = """
        {"t":0,"c":[{"tx":"Credit"}]}
        [12340,2000](12340,300,0)First (12640,400,0)line
        """.trimIndent()
        val yrcLines = SpecialLyricsParsers.parseYrc(yrc)
        assertEquals(1, yrcLines.size)
        assertEquals(12_340L, yrcLines[0].timeMs)
        assertEquals("First line", yrcLines[0].text)

        // Synthetic KuGou KRC round-trip
        val krcPayload = "[1500,1000]<0,200,0>Hello <200,300,0>KRC\n[3000,1000]<0,400,0>Line two".toByteArray(StandardCharsets.UTF_8)
        val baos = ByteArrayOutputStream()
        DeflaterOutputStream(baos).use { it.write(krcPayload) }
        val deflated = baos.toByteArray()
        val krcKey = byteArrayOf(64, 71, 97, 119, 94, 50, 116, 71, 81, 54, 49, 45, 206.toByte(), 210.toByte(), 110, 105)
        val krcBytes = ByteArray(4 + deflated.size)
        "krc1".toByteArray(StandardCharsets.US_ASCII).copyInto(krcBytes)
        for (i in deflated.indices) {
            krcBytes[i + 4] = (deflated[i].toInt() xor krcKey[i % krcKey.size].toInt()).toByte()
        }
        val krcLines = SpecialLyricsParsers.parseKrc(krcBytes)
        assertEquals(2, krcLines.size)
        assertEquals(1_500L, krcLines[0].timeMs)
        assertEquals("Hello KRC", krcLines[0].text)

        // PetitLyrics WSY XML
        val wsy = """
        <wsy><line><word><starttime>1200</starttime><wordstring>Hel</wordstring></word><word><starttime>1400</starttime><wordstring>lo</wordstring></word></line></wsy>
        """.trimIndent()
        val wsyLines = SpecialLyricsParsers.parsePetitLyricsWsy(wsy)
        assertEquals(1, wsyLines.size)
        assertEquals(1_200L, wsyLines[0].timeMs)
        assertEquals("Hello", wsyLines[0].text)

        // Synthetic PetitLyrics LSY binary (switchFlag = true)
        val protectionId = 0x1234
        val derivedKey = SpecialLyricsParsers.deriveLsyKey(protectionId, switchFlag = true)
        val lsyBuf = ByteBuffer.allocate(0xcc + 4).order(ByteOrder.LITTLE_ENDIAN)
        lsyBuf.put(0x19, 1)
        lsyBuf.putShort(0x1a, protectionId.toShort())
        lsyBuf.putInt(0x38, 2)
        lsyBuf.putShort(0x42, 0)
        lsyBuf.putShort(0xcc, (150 xor derivedKey).toShort())
        lsyBuf.putShort(0xce, (320 xor derivedKey).toShort())
        val lsyLines = SpecialLyricsParsers.parsePetitLyricsLsy(lsyBuf.array(), "First line\nSecond line\n")
        assertEquals(2, lsyLines.size)
        assertEquals(1_500L, lsyLines[0].timeMs)
        assertEquals(3_200L, lsyLines[1].timeMs)

        // Genius HTML container scraping with excluded header block
        val geniusHtml = """
        <html><body>
        <div data-lyrics-container="true">
          <div data-exclude-from-selection="true"><span>20 Contributors</span><div>Lyrics Header</div></div>
          First &amp; line<br/>Second line
        </div>
        <div data-lyrics-container="true"><p>Third line</p>Fourth line</div>
        </body></html>
        """.trimIndent()
        val parsedGenius = SpecialLyricsParsers.parseGeniusHtml(geniusHtml)
        assertFalse(parsedGenius.contains("Contributors"))
        assertTrue(parsedGenius.contains("First & line\nSecond line"))
        assertTrue(parsedGenius.contains("Third line\nFourth line"))
    }

    @Test
    fun `aggregator lists all 19 providers in exact ranked order`() {
        val agg = LyricsAggregator(OkHttpClient())
        assertEquals(
            listOf(
                "Unison", "YT Music", "LRCLIB", "BiniLyrics",
                "BetterLyrics", "lrc.red", "Apple Music", "SimpMusic",
                "RMM Revival", "Lyricify", "Musixmatch", "AMLL",
                "NetEase", "QQ Music", "KuGou", "PetitLyrics",
                "LunaBeat", "Soda (Luna)", "Genius",
            ),
            agg.orderedProviderNames,
        )
    }

    private fun fakeProvider(
        id: String,
        name: String = id,
        delayMs: Long = 0L,
        action: suspend (TrackLyricsQuery) -> LyricsResult?,
    ) = object : LyricsProvider {
        override val id = id
        override val displayName = name
        override val supportsSynced = id != "genius"
        override suspend fun fetch(query: TrackLyricsQuery, ctx: LyricsLookupContext): LyricsResult? {
            if (delayMs > 0L) delay(delayMs)
            return action(query)
        }
    }

    @Test
    fun `aggregator enforces priority within tier, prefers synced over plain, skips Genius, and excludes`() = runTest {
        val geniusCalled = AtomicInteger(0)
        val agg = LyricsAggregator(
            apiClient = OkHttpClient(),
            tiers = listOf(
                listOf(
                    fakeProvider("p1", "Unison", delayMs = 40L) { syncedResult("Unison") },
                    fakeProvider("p2", "LRCLIB", delayMs = 5L) { syncedResult("LRCLIB") },
                ),
                listOf(
                    fakeProvider("genius", "Genius") {
                        geniusCalled.incrementAndGet()
                        plainResult("Genius")
                    },
                ),
            ),
        )
        assertEquals("Unison", agg.fetchLyrics(musicItem())?.source)
        assertEquals(0, geniusCalled.get())
        assertEquals("LRCLIB", agg.fetchLyrics(musicItem(), excludeProviders = setOf("Unison"))?.source)

        // Synced in Tier 2 beats plain in Tier 1
        val syncedWins = LyricsAggregator(
            apiClient = OkHttpClient(),
            tiers = listOf(
                listOf(fakeProvider("ytmusic", "YT Music") { plainResult("YT Music") }),
                listOf(fakeProvider("lrcred", "lrc.red") { syncedResult("lrc.red") }),
            ),
        )
        assertEquals("lrc.red", syncedWins.fetchLyrics(musicItem())?.source)

        // When only plain exists in Tier 1, retain it and skip Genius
        val plainKeepsAndSkipsGenius = LyricsAggregator(
            apiClient = OkHttpClient(),
            tiers = listOf(
                listOf(fakeProvider("ytmusic", "YT Music") { plainResult("YT Music") }),
                listOf(fakeProvider("genius", "Genius") {
                    geniusCalled.incrementAndGet()
                    plainResult("Genius")
                }),
            ),
        )
        assertEquals("YT Music", plainKeepsAndSkipsGenius.fetchLyrics(musicItem())?.source)
        assertEquals(0, geniusCalled.get())
    }

    @Test
    fun `aggregator circuit breaker trips only on repeated errors, never on null misses`() = runTest {
        val errorCalls = AtomicInteger(0)
        val missCalls = AtomicInteger(0)
        val agg = LyricsAggregator(
            apiClient = OkHttpClient(),
            tiers = listOf(
                listOf(
                    fakeProvider("flaky", "Flaky") {
                        errorCalls.incrementAndGet()
                        throw IOException("HTTP 503")
                    },
                    fakeProvider("miss", "Miss") {
                        missCalls.incrementAndGet()
                        null
                    },
                ),
            ),
        )
        repeat(4) { agg.fetchLyrics(musicItem()) }
        assertEquals(3, errorCalls.get())
        assertEquals(4, missCalls.get())
    }
}
