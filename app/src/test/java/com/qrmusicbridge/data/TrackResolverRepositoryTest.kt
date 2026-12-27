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

import com.qrmusicbridge.domain.model.MatchSource
import com.qrmusicbridge.domain.model.ResolutionResult
import com.qrmusicbridge.domain.model.SpotifyTrack
import com.qrmusicbridge.domain.model.SpotifyTrackMetadata
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackResolverRepositoryTest {

    @Test
    fun resolve_directSpotifyUrlWithInnerTubeMatch_returnsDirectWatchUrl() = runTest {
        val repo =
            TrackResolverRepository(
                redirectResolver = FakeRedirectResolver(null),
                spotifyMetadataClient = FakeMetadataClient(SpotifyTrackMetadata("Africa", "Toto")),
                youTubeMusicSearchClient = FakeYtmSearchClient("FTQbiNvZqaY"),
            )

        val result = repo.resolve("https://open.spotify.com/track/2374M0fQpWi3dLnB54qaLX")

        assertTrue(result is ResolutionResult.Success)
        val track = (result as ResolutionResult.Success).track
        assertEquals(MatchSource.YOUTUBE_MUSIC_DIRECT, track.matchSource)
        assertEquals("https://music.youtube.com/watch?v=FTQbiNvZqaY", track.playbackUrl)
        assertEquals("Africa", track.title)
        assertEquals("Toto", track.artist)
    }

    @Test
    fun resolve_redirectUrlWithEmptyInnerTube_fallsBackToSearchUrl() = runTest {
        val metadata = SpotifyTrackMetadata("Never Gonna Give You Up", "Rick Astley")
        val repo =
            TrackResolverRepository(
                redirectResolver = FakeRedirectResolver(SpotifyTrack("4uLU6hMCjMI75M1A2tKUQC")),
                spotifyMetadataClient = FakeMetadataClient(metadata),
                youTubeMusicSearchClient = FakeYtmSearchClient(null),
            )

        val result = repo.resolve("http://www.hitstergame.com/en/00101")

        assertTrue(result is ResolutionResult.Success)
        val track = (result as ResolutionResult.Success).track
        assertEquals(MatchSource.YOUTUBE_MUSIC_SEARCH_FALLBACK, track.matchSource)
        assertEquals(
            "https://music.youtube.com/search?q=Never+Gonna+Give+You+Up+Rick+Astley",
            track.playbackUrl,
        )
    }

    @Test
    fun resolve_nonMusicText_returnsInvalidMusicLink() = runTest {
        val repo =
            TrackResolverRepository(
                redirectResolver = FakeRedirectResolver(null),
                spotifyMetadataClient = FakeMetadataClient(null),
                youTubeMusicSearchClient = FakeYtmSearchClient(null),
            )

        val result = repo.resolve("just some plain qr text")

        assertTrue(result is ResolutionResult.InvalidMusicLink)
    }

    @Test
    fun resolve_redirectIoFailure_returnsNetworkError() = runTest {
        val failingRedirect =
            object : RedirectResolver {
                override suspend fun resolveToSpotifyTrack(url: String): SpotifyTrack? {
                    throw IOException("offline")
                }
            }
        val repo =
            TrackResolverRepository(
                redirectResolver = failingRedirect,
                spotifyMetadataClient = FakeMetadataClient(null),
                youTubeMusicSearchClient = FakeYtmSearchClient(null),
            )

        val result = repo.resolve("https://short.example/card")

        assertTrue(result is ResolutionResult.NetworkError)
    }

    @Test
    fun resolve_metadataUnavailable_returnsNetworkError() = runTest {
        val repo =
            TrackResolverRepository(
                redirectResolver = FakeRedirectResolver(null),
                spotifyMetadataClient = FakeMetadataClient(null),
                youTubeMusicSearchClient = FakeYtmSearchClient("FTQbiNvZqaY"),
            )

        val result = repo.resolve("spotify:track:2374M0fQpWi3dLnB54qaLX")

        assertTrue(result is ResolutionResult.NetworkError)
    }

    private class FakeRedirectResolver(private val track: SpotifyTrack?) : RedirectResolver {
        override suspend fun resolveToSpotifyTrack(url: String): SpotifyTrack? = track
    }

    private class FakeMetadataClient(private val metadata: SpotifyTrackMetadata?) :
        SpotifyMetadataClient {
        override suspend fun fetchMetadata(track: SpotifyTrack): SpotifyTrackMetadata? = metadata
    }

    private class FakeYtmSearchClient(private val videoId: String?) : YouTubeMusicSearchClient {
        override suspend fun findTopSongVideoId(query: String): String? = videoId
    }
}
