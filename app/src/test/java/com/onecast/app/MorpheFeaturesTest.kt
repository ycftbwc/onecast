package com.onecast.app

import com.onecast.app.core.cache.CacheCompleteness
import com.onecast.app.core.model.AudioQuality
import com.onecast.app.core.model.AudioSettings
import com.onecast.app.data.source.music.ExternalMusicLinkResolver
import com.onecast.app.data.source.music.InnerTubeClient
import com.onecast.app.data.source.music.InnerTubeParser
import com.onecast.app.data.source.music.LinkSanitizer
import com.onecast.app.data.source.music.LocalAudioMetadataFilter
import com.onecast.app.data.source.music.SponsorBlockParser
import com.onecast.app.data.source.podcast.RssPodcastParser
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

    @Test
    fun `LocalAudioMetadataFilter accepts tagged music and rejects recordings and unknown tags`() {
        assertTrue(
            LocalAudioMetadataFilter.isValidMetadata(
                title = "Teardrop",
                artist = "Massive Attack",
                album = "Mezzanine",
                path = "/storage/emulated/0/Music/Teardrop.flac",
            ),
        )
        assertFalse(
            LocalAudioMetadataFilter.isValidMetadata(
                title = "Call@0091234",
                artist = "<unknown>",
                album = "Recordings",
                path = "/storage/emulated/0/Recordings/Call/audio.m4a",
            ),
        )
        assertFalse(
            LocalAudioMetadataFilter.isValidMetadata(
                title = "PTT-2026-WA0001",
                artist = "WhatsApp Audio",
                album = "",
                path = "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio/msg.opus",
            ),
        )
        assertFalse(
            LocalAudioMetadataFilter.isValidMetadata(
                title = "Track 01",
                artist = "",
                album = "Unknown Album",
                path = "/storage/emulated/0/Download/Track01.mp3",
            ),
        )
    }

    @Test
    fun `CacheCompleteness requires positive length and full byte count`() {
        assertFalse(CacheCompleteness.isComplete(0L, 0L))
        assertFalse(CacheCompleteness.isComplete(1024L, -1L))
        assertFalse(CacheCompleteness.isComplete(999L, 1000L))
        assertTrue(CacheCompleteness.isComplete(1000L, 1000L))
        assertTrue(CacheCompleteness.isComplete(2048L, 1000L))
    }

    @Test
    fun `InnerTubeParser extracts artists and artist detail shelves`() {
        val searchJson = """
        {
          "contents": {
            "tabbedSearchResultsRenderer": {
              "tabs": [{
                "tabRenderer": {
                  "content": {
                    "sectionListRenderer": {
                      "contents": [{
                        "musicCardShelfRenderer": {
                          "title": {
                            "runs": [{
                              "text": "Boards of Canada",
                              "navigationEndpoint": {"browseEndpoint": {"browseId": "UC12345artist"}}
                            }]
                          },
                          "subtitle": {"runs": [{"text": "Artist · 1.2M listeners"}]},
                          "thumbnail": {"musicThumbnailRenderer": {"thumbnail": {"thumbnails": [{"url": "https://img.example/boc.jpg"}]}}}
                        }
                      }, {
                        "musicShelfRenderer": {
                          "contents": [{
                            "musicResponsiveListItemRenderer": {
                              "playlistItemData": {"videoId": "vid001"},
                              "flexColumns": [
                                {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Roygbiv"}]}}},
                                {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Boards of Canada", "navigationEndpoint": {"browseEndpoint": {"browseId": "UC12345artist"}}}, {"text": " • 2:31"}]}}}
                              ]
                            }
                          }]
                        }
                      }]
                    }
                  }
                }
              }]
            }
          }
        }
        """.trimIndent()

        val searchRes = InnerTubeParser.parseSearchResponse(searchJson)
        assertEquals(1, searchRes.artists.size)
        assertEquals("UC12345artist", searchRes.artists[0].id)
        assertEquals("Boards of Canada", searchRes.artists[0].name)
        assertEquals(1, searchRes.tracks.size)
        assertEquals("UC12345artist", searchRes.tracks[0].artistId)

        val artistJson = """
        {
          "header": {
            "musicImmersiveHeaderRenderer": {
              "title": {"runs": [{"text": "Boards of Canada"}]},
              "description": {"runs": [{"text": "Scottish electronic music duo."}]},
              "subscriptionButton": {"subscribeButtonRenderer": {"subscriberCountText": {"runs": [{"text": "500K subscribers"}]}}}
            }
          },
          "contents": {
            "singleColumnBrowseResultsRenderer": {
              "tabs": [{
                "tabRenderer": {
                  "content": {
                    "sectionListRenderer": {
                      "contents": [{
                        "musicShelfRenderer": {
                          "contents": [{
                            "musicResponsiveListItemRenderer": {
                              "playlistItemData": {"videoId": "vid001"},
                              "flexColumns": [
                                {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Roygbiv"}]}}},
                                {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "2:31"}]}}}
                              ]
                            }
                          }]
                        }
                      }, {
                        "musicCarouselShelfRenderer": {
                          "header": {"musicCarouselShelfBasicHeaderRenderer": {"title": {"runs": [{"text": "Albums"}]}}},
                          "contents": [{
                            "musicTwoRowItemRenderer": {
                              "title": {"runs": [{"text": "Geogaddi"}]},
                              "subtitle": {"runs": [{"text": "Album • 2002"}]},
                              "navigationEndpoint": {"browseEndpoint": {"browseId": "MPREb_geo"}}
                            }
                          }]
                        }
                      }]
                    }
                  }
                }
              }]
            }
          }
        }
        """.trimIndent()

        val artistDetail = InnerTubeParser.parseArtistDetailResponse(artistJson, "UC12345artist")
        assertEquals("Boards of Canada", artistDetail.name)
        assertEquals("Scottish electronic music duo.", artistDetail.description)
        assertEquals("500K subscribers", artistDetail.subtitle)
        assertEquals(1, artistDetail.topSongs.size)
        assertEquals(1, artistDetail.albums.size)
        assertEquals("Geogaddi", artistDetail.albums[0].title)
    }

    @Test
    fun `InnerTubeParser extracts author from player response and straplineTextOne on albums`() {
        val playerJson = """
        {
          "playabilityStatus": {"status": "OK"},
          "videoDetails": {
            "lengthSeconds": "240",
            "author": "Aphex Twin - Topic",
            "channelId": "UC_aphex_topic"
          },
          "streamingData": {
            "expiresInSeconds": "21540",
            "adaptiveFormats": [
              {"url": "https://cdn.example/audio.webm", "mimeType": "audio/webm; codecs=\"opus\"", "bitrate": 160000}
            ]
          }
        }
        """.trimIndent()
        val resolved = InnerTubeParser.selectBestAudioFormat(playerJson, AudioQuality.LOSSLESS_HIGH, "UA")
        assertNotNull(resolved)
        assertEquals("Aphex Twin", resolved!!.author)
        assertEquals("UC_aphex_topic", resolved.channelId)

        val albumJson = """
        {
          "contents": {
            "twoColumnBrowseResultsRenderer": {
              "tabs": [{
                "tabRenderer": {
                  "content": {
                    "sectionListRenderer": {
                      "contents": [{
                        "musicResponsiveHeaderRenderer": {
                          "title": {"runs": [{"text": "Selected Ambient Works 85-92"}]},
                          "straplineTextOne": {
                            "runs": [{"text": "Aphex Twin", "navigationEndpoint": {"browseEndpoint": {"browseId": "UC_aphex"}}}]
                          }
                        }
                      }]
                    }
                  }
                }
              }],
              "secondaryContents": {
                "sectionListRenderer": {
                  "contents": [{
                    "musicShelfRenderer": {
                      "contents": [{
                        "musicResponsiveListItemRenderer": {
                          "playlistItemData": {"videoId": "xtal01"},
                          "flexColumns": [
                            {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Xtal"}]}}},
                            {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "4:54"}]}}}
                          ]
                        }
                      }]
                    }
                  }]
                }
              }
            }
          }
        }
        """.trimIndent()
        val albumRes = InnerTubeParser.parseBrowseDetailResponse(albumJson, "ytcol_MPREb_saw")
        assertEquals(1, albumRes.tracks.size)
        assertEquals("Aphex Twin", albumRes.author)
        assertEquals("Aphex Twin", albumRes.tracks[0].artistOrAuthor)
        assertEquals("UC_aphex", albumRes.tracks[0].artistId)
    }

    @Test
    fun `InnerTubeParser extracts playlist owner from facepile, native like count, and HLS fallback`() {
        val playlistJson = """
        {
          "contents": {
            "twoColumnBrowseResultsRenderer": {
              "tabs": [{
                "tabRenderer": {
                  "content": {
                    "sectionListRenderer": {
                      "contents": [{
                        "musicResponsiveHeaderRenderer": {
                          "title": {"runs": [{"text": "Late Night Mix"}]},
                          "subtitle": {"runs": [{"text": "Playlist • 2024"}]},
                          "facepile": {"avatarStackViewModel": {"text": {"content": "lyndsay smith"}}}
                        }
                      }]
                    }
                  }
                }
              }]
            }
          }
        }
        """.trimIndent()
        val plRes = InnerTubeParser.parseBrowseDetailResponse(playlistJson, "ytcol_VL123")
        assertEquals("lyndsay smith", plRes.author)

        val nextJson = """
        {
          "contents": {
            "twoColumnWatchNextResults": {
              "results": {
                "results": {
                  "contents": [{
                    "videoPrimaryInfoRenderer": {
                      "videoActions": {
                        "menuRenderer": {
                          "topLevelButtons": [{
                            "segmentedLikeDislikeButtonViewModel": {
                              "likeButtonViewModel": {
                                "likeButtonViewModel": {
                                  "toggleButtonViewModel": {
                                    "toggleButtonViewModel": {
                                      "defaultButtonViewModel": {
                                        "buttonViewModel": {
                                          "iconName": "LIKE",
                                          "title": "19M"
                                        }
                                      }
                                    }
                                  }
                                }
                              }
                            }
                          }]
                        }
                      }
                    }
                  }]
                }
              }
            }
          }
        }
        """.trimIndent()
        assertEquals("19M", InnerTubeParser.parseNativeLikeCount(nextJson))

        val hlsPlayerJson = """
        {
          "playabilityStatus": {"status": "OK"},
          "videoDetails": {"lengthSeconds": "180", "author": "Artist", "channelId": "UC123"},
          "streamingData": {
            "expiresInSeconds": "21540",
            "adaptiveFormats": [],
            "hlsManifestUrl": "https://manifest.googlevideo.com/api/manifest/hls_playlist/index.m3u8"
          }
        }
        """.trimIndent()
        val hlsStream = InnerTubeParser.selectBestAudioFormat(hlsPlayerJson, AudioQuality.LOSSLESS_HIGH, "UA")
        assertNotNull(hlsStream)
        assertTrue(hlsStream!!.isHls)
        assertEquals("application/x-mpegURL", hlsStream.mimeType)
    }

    @Test
    fun `InnerTubeParser returns ranked format candidates and multi-artist playlist creators without inheriting uploader`() {
        val multiFmtJson = """
        {
          "playabilityStatus": {"status": "OK"},
          "videoDetails": {"lengthSeconds": "248", "author": "Daft Punk", "channelId": "UC_dp"},
          "streamingData": {
            "expiresInSeconds": "21540",
            "adaptiveFormats": [
              {"url": "https://cdn.example/140.m4a", "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "bitrate": 129000},
              {"url": "https://cdn.example/251.webm", "mimeType": "audio/webm; codecs=\"opus\"", "bitrate": 160000}
            ],
            "hlsManifestUrl": "https://manifest.googlevideo.com/index.m3u8"
          }
        }
        """.trimIndent()
        val candidates = InnerTubeParser.selectAudioFormatCandidates(multiFmtJson, AudioQuality.LOSSLESS_HIGH, "VR-UA")
        assertEquals(3, candidates.size)
        assertEquals(160, candidates[0].bitrateKbps)
        assertEquals(129, candidates[1].bitrateKbps)
        assertTrue(candidates[2].isHls)

        val multiArtistPlaylistJson = """
        {
          "contents": {
            "twoColumnBrowseResultsRenderer": {
              "tabs": [{
                "tabRenderer": {
                  "content": {
                    "sectionListRenderer": {
                      "contents": [{
                        "musicResponsiveHeaderRenderer": {
                          "title": {"runs": [{"text": "Summer Collab Mix"}]},
                          "subtitle": {"runs": [{"text": "Playlist • 2025"}]},
                          "facepile": {"avatarStackViewModel": {"text": {"content": "CuratorAlex"}}}
                        }
                      }]
                    }
                  }
                }
              }],
              "secondaryContents": {
                "sectionListRenderer": {
                  "contents": [{
                    "musicShelfRenderer": {
                      "contents": [{
                        "musicResponsiveListItemRenderer": {
                          "playlistItemData": {"videoId": "gl01"},
                          "flexColumns": [
                            {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Get Lucky"}]}}},
                            {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [
                              {"text": "Daft Punk", "navigationEndpoint": {"browseEndpoint": {"browseId": "UC_dp"}}},
                              {"text": " & "},
                              {"text": "Pharrell Williams", "navigationEndpoint": {"browseEndpoint": {"browseId": "UC_pw"}}},
                              {"text": " • 4:08"}
                            ]}}}
                          ]
                        }
                      }, {
                        "musicResponsiveListItemRenderer": {
                          "playlistItemData": {"videoId": "unlabeled02"},
                          "flexColumns": [
                            {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Untitled Track"}]}}},
                            {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "3:15"}]}}}
                          ]
                        }
                      }]
                    }
                  }]
                }
              }
            }
          }
        }
        """.trimIndent()
        val plRes = InnerTubeParser.parseBrowseDetailResponse(multiArtistPlaylistJson, "ytcol_VLmix")
        assertEquals("CuratorAlex", plRes.author)
        assertEquals(2, plRes.tracks.size)
        assertEquals("Daft Punk, Pharrell Williams", plRes.tracks[0].artistOrAuthor)
        assertFalse(plRes.tracks[1].artistOrAuthor == "CuratorAlex")
    }

    @Test
    fun `InnerTube extracts contentLength, falls back to muxed itag 18, and orders verified clients`() {
        val iosProducerJson = """
        {
          "playabilityStatus": {"status": "OK"},
          "videoDetails": {"lengthSeconds": "195", "author": "Artist"},
          "streamingData": {
            "expiresInSeconds": "21540",
            "formats": [
              {"itag": 18, "url": "https://cdn.example/itag18.mp4", "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"", "bitrate": 96000, "contentLength": "3200000"}
            ]
          }
        }
        """.trimIndent()
        val muxedCandidates = InnerTubeParser.selectAudioFormatCandidates(iosProducerJson, AudioQuality.LOSSLESS_HIGH, "IOS_PRODUCER_UA")
        assertEquals(1, muxedCandidates.size)
        assertEquals("https://cdn.example/itag18.mp4", muxedCandidates[0].url)
        assertEquals(3_200_000L, muxedCandidates[0].contentLengthBytes)

        val clients = InnerTubeClient.STREAM_FALLBACK_CLIENTS.map { it.profileId }
        assertEquals("VISIONOS_0_1", clients.first())
        assertTrue("ANDROID_KIDS" in clients)
        assertTrue("IOS_PRODUCER" in clients)
    }
}
