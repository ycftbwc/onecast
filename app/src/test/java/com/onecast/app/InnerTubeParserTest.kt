package com.onecast.app

import com.onecast.app.core.model.AudioQuality
import com.onecast.app.core.model.MediaType
import com.onecast.app.data.source.music.InnerTubeParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InnerTubeParserTest {

    @Test
    fun `selectBestAudioFormat picks opus within quality cap`() {
        val json = """
        {
          "playabilityStatus": {"status": "OK"},
          "videoDetails": {"lengthSeconds": "228"},
          "playerConfig": {"audioConfig": {"loudnessDb": -5.4}},
          "streamingData": {
            "expiresInSeconds": "21540",
            "adaptiveFormats": [
              {"mimeType": "video/mp4; codecs=avc1", "bitrate": 1200000, "url": "https://cdn/vid.mp4"},
              {"mimeType": "audio/mp4; codecs=mp4a.40.2", "bitrate": 128000, "url": "https://cdn/aac128.m4a"},
              {"mimeType": "audio/webm; codecs=opus", "bitrate": 160000, "url": "https://cdn/opus160.webm"},
              {"mimeType": "audio/webm; codecs=opus", "bitrate": 64000, "url": "https://cdn/opus64.webm"}
            ]
          }
        }
        """.trimIndent()

        val high = InnerTubeParser.selectBestAudioFormat(json, AudioQuality.LOSSLESS_HIGH, "UA")
        assertNotNull(high)
        assertEquals("https://cdn/opus160.webm", high!!.url)
        assertEquals(160, high.bitrateKbps)
        assertEquals(-5.4f, high.loudnessDb)

        val saver = InnerTubeParser.selectBestAudioFormat(json, AudioQuality.DATA_SAVER_64, "UA")
        assertNotNull(saver)
        assertEquals("https://cdn/opus64.webm", saver!!.url)
    }

    @Test
    fun `parseSearchResponse extracts tracks and albums`() {
        val searchJson = """
        {
          "contents": {
            "musicResponsiveListItemRenderer": {
              "playlistItemData": {"videoId": "abc123def45"},
              "flexColumns": [
                {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Midnight in Kyoto"}]}}},
                {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Hiroshi Yoshimura • 03:48"}]}}}
              ],
              "thumbnail": {"musicThumbnailRenderer": {"thumbnail": {"thumbnails": [{"url": "https://lh3.googleusercontent.com/art=w120-h120"}]}}}
            },
            "musicTwoRowItemRenderer": {
              "title": {"runs": [{"text": "Green (1986)"}]},
              "subtitle": {"runs": [{"text": "Album • Hiroshi Yoshimura"}]},
              "navigationEndpoint": {"browseEndpoint": {"browseId": "MPREb_green86"}},
              "thumbnailRenderer": {"musicThumbnailRenderer": {"thumbnail": {"thumbnails": [{"url": "https://lh3.googleusercontent.com/cov=w120-h120"}]}}}
            }
          }
        }
        """.trimIndent()

        val result = InnerTubeParser.parseSearchResponse(searchJson)
        assertEquals(1, result.tracks.size)
        assertEquals("yt_abc123def45", result.tracks[0].id)
        assertEquals("onecast://yt/abc123def45", result.tracks[0].streamUrl)
        assertEquals(228_000L, result.tracks[0].durationMs)
        assertTrue(result.tracks[0].artworkUrl.contains("w544-h544"))

        assertEquals(1, result.collections.size)
        assertEquals("ytcol_MPREb_green86", result.collections[0].id)
        assertEquals(MediaType.MUSIC, result.collections[0].mediaType)
    }
}
