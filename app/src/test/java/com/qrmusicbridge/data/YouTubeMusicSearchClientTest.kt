/*
 * Copyright (c) 2026, Hannah Kullik
 *
 * Licensed under the BSD 3-Clause License (the "License"); you may not use this
 * file except in compliance with the License. You may obtain a copy of the
 * License in the root LICENSE file or at:
 * https://opensource.org/licenses/BSD-3-Clause
 *
 * SPDX-License-Identifier: BSD-3-Clause
 */
package com.qrmusicbridge.data

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class YouTubeMusicSearchClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpYouTubeMusicSearchClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client =
            OkHttpYouTubeMusicSearchClient(
                client = OkHttpClient(),
                baseUrl = server.url("").toString().trimEnd('/'),
            )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun findTopSongVideoId_musicShelfSongHit_returnsOfficialSongIdAndSendsWebRemixContext() =
        runTest {
            val fixture =
                """
                {
                  "contents": {
                    "tabbedSearchResultsRenderer": {
                      "tabs": [
                        {
                          "tabRenderer": {
                            "content": {
                              "sectionListRenderer": {
                                "contents": [
                                  {
                                    "musicShelfRenderer": {
                                      "title": { "runs": [{ "text": "Videos" }] },
                                      "contents": [
                                        {
                                          "musicResponsiveListItemRenderer": {
                                            "overlay": {
                                              "musicItemThumbnailOverlayRenderer": {
                                                "content": {
                                                  "musicPlayButtonRenderer": {
                                                    "playNavigationEndpoint": {
                                                      "watchEndpoint": {
                                                        "videoId": "vidNonAtv01",
                                                        "watchEndpointMusicSupportedConfigs": {
                                                          "watchEndpointMusicConfig": {
                                                            "musicVideoType": "MUSIC_VIDEO_TYPE_OMV"
                                                          }
                                                        }
                                                      }
                                                    }
                                                  }
                                                }
                                              }
                                            }
                                          }
                                        }
                                      ]
                                    }
                                  },
                                  {
                                    "musicShelfRenderer": {
                                      "title": { "runs": [{ "text": "Songs" }] },
                                      "contents": [
                                        {
                                          "musicResponsiveListItemRenderer": {
                                            "overlay": {
                                              "musicItemThumbnailOverlayRenderer": {
                                                "content": {
                                                  "musicPlayButtonRenderer": {
                                                    "playNavigationEndpoint": {
                                                      "watchEndpoint": {
                                                        "videoId": "fJ9rUzIMcZQ",
                                                        "watchEndpointMusicSupportedConfigs": {
                                                          "watchEndpointMusicConfig": {
                                                            "musicVideoType": "MUSIC_VIDEO_TYPE_ATV"
                                                          }
                                                        }
                                                      }
                                                    }
                                                  }
                                                }
                                              }
                                            }
                                          }
                                        }
                                      ]
                                    }
                                  }
                                ]
                              }
                            }
                          }
                        }
                      ]
                    }
                  }
                }
                """
                    .trimIndent()

            server.enqueue(MockResponse().setResponseCode(200).setBody(fixture))

            val videoId = client.findTopSongVideoId("Bohemian Rhapsody Queen")

            assertEquals("fJ9rUzIMcZQ", videoId)

            val recorded = server.takeRequest()
            assertEquals("POST", recorded.method)
            assertTrue(recorded.path.orEmpty().startsWith("/youtubei/v1/search"))
            val requestBody = recorded.body.readUtf8()
            assertTrue(requestBody.contains("WEB_REMIX"))
            assertTrue(requestBody.contains("Bohemian Rhapsody Queen"))
        }

    @Test
    fun findTopSongVideoId_musicCardShelfRendererTopResult_returnsVideoId() = runTest {
        val fixture =
            """
            {
              "contents": {
                "tabbedSearchResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "musicCardShelfRenderer": {
                                  "title": {
                                    "runs": [
                                      {
                                        "text": "Take On Me",
                                        "navigationEndpoint": {
                                          "watchEndpoint": {
                                            "videoId": "djV11Xbc914",
                                            "watchEndpointMusicSupportedConfigs": {
                                              "watchEndpointMusicConfig": {
                                                "musicVideoType": "MUSIC_VIDEO_TYPE_ATV"
                                              }
                                            }
                                          }
                                        }
                                      }
                                    ]
                                  }
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
            """
                .trimIndent()

        server.enqueue(MockResponse().setResponseCode(200).setBody(fixture))

        val videoId = client.findTopSongVideoId("Take On Me a-ha")

        assertEquals("djV11Xbc914", videoId)
    }

    @Test
    fun findTopSongVideoId_filteredEmpty_retriesUnfilteredAndReturnsVideoId() = runTest {
        val emptyFixture =
            """
            {
              "contents": {
                "tabbedSearchResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": []
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
            """
                .trimIndent()
        val videoFixture =
            """
            {
              "contents": {
                "tabbedSearchResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "musicCardShelfRenderer": {
                                  "onTap": {
                                    "watchEndpoint": {
                                      "videoId": "liveHit9999"
                                    }
                                  }
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
            """
                .trimIndent()

        server.enqueue(MockResponse().setResponseCode(200).setBody(emptyFixture))
        server.enqueue(MockResponse().setResponseCode(200).setBody(videoFixture))

        val videoId = client.findTopSongVideoId("Classic Live Track")

        assertEquals("liveHit9999", videoId)
        assertEquals(2, server.requestCount)
        val firstBody = server.takeRequest().body.readUtf8()
        val secondBody = server.takeRequest().body.readUtf8()
        assertTrue(firstBody.contains(OkHttpYouTubeMusicSearchClient.SONGS_FILTER_PARAMS))
        assertTrue(!secondBody.contains("\"params\""))
    }

    @Test
    fun findTopSongVideoId_emptyResults_returnsNull() = runTest {
        val fixture =
            """
            {
              "contents": {
                "tabbedSearchResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": []
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
            """
                .trimIndent()

        server.enqueue(MockResponse().setResponseCode(200).setBody(fixture))
        server.enqueue(MockResponse().setResponseCode(200).setBody(fixture))

        assertNull(client.findTopSongVideoId("unknown song xyz"))
        assertEquals(2, server.requestCount)
    }

    @Test
    fun findTopSongVideoId_httpErrors_returnsNullWithoutRetry() = runTest {
        server.enqueue(MockResponse().setResponseCode(429))
        assertNull(client.findTopSongVideoId("rate limited query"))
        assertEquals(1, server.requestCount)

        server.enqueue(MockResponse().setResponseCode(500))
        assertNull(client.findTopSongVideoId("server error query"))
        assertEquals(2, server.requestCount)
    }

    @Test
    fun urlBuilders_formatWatchAndEncodedSearchUrls() {
        assertEquals(
            "https://music.youtube.com/watch?v=fJ9rUzIMcZQ",
            OkHttpYouTubeMusicSearchClient.buildWatchUrl("fJ9rUzIMcZQ"),
        )
        assertEquals(
            "https://music.youtube.com/search?q=Bohemian+Rhapsody+Queen",
            OkHttpYouTubeMusicSearchClient.buildSearchUrl("Bohemian Rhapsody Queen"),
        )
    }
}
