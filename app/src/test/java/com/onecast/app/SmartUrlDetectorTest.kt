package com.onecast.app

import com.onecast.app.data.repository.DetectedUrl
import com.onecast.app.data.repository.SmartUrlDetector
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartUrlDetectorTest {

    @Test
    fun `classifies YTM, Radio playlists, LibriVox, and Podcast RSS URLs`() {
        val yt = SmartUrlDetector.classify("https://music.youtube.com/watch?v=dQw4w9WgXcQ")
        assertTrue(yt is DetectedUrl.YouTubeMusicTrack && yt.videoId == "dQw4w9WgXcQ")

        val pl = SmartUrlDetector.classify("https://music.youtube.com/playlist?list=PL12345")
        assertTrue(pl is DetectedUrl.YouTubeMusicPlaylist && pl.playlistId == "PL12345")

        val radio = SmartUrlDetector.classify("https://somafm.com/groovesalad.pls")
        assertTrue(radio is DetectedUrl.RadioPlaylistOrStream)

        val lv = SmartUrlDetector.classify("https://librivox.org/api/feed/audiobooks/?id=51")
        assertTrue(lv is DetectedUrl.LibriVoxBook)

        val rss = SmartUrlDetector.classify("https://feeds.simplecast.com/BqbsxVfO")
        assertTrue(rss is DetectedUrl.PodcastRssFeed)

        assertNull(SmartUrlDetector.classify("not-a-url"))
    }
}
