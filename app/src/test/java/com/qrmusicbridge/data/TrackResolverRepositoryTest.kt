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

import com.qrmusicbridge.domain.model.HitsterCard
import com.qrmusicbridge.domain.model.HitsterCatalogEntry
import com.qrmusicbridge.domain.model.MatchSource
import com.qrmusicbridge.domain.model.ResolutionResult
import com.qrmusicbridge.domain.model.SpotifyTrack
import com.qrmusicbridge.domain.model.SpotifyTrackMetadata
import java.io.File
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackResolverRepositoryTest {

    @Test
    fun resolve_directSpotifyUrlWithInnerTubeMatch_returnsDirectWatchUrl() = runTest {
        val repo =
            TrackResolverRepository(
                redirectResolver = FakeRedirectResolver(null),
                spotifyMetadataClient =
                    FakeMetadataClient(SpotifyTrackMetadata("Africa", "Toto", releaseYear = 1982)),
                youTubeMusicSearchClient = FakeYtmSearchClient("FTQbiNvZqaY"),
            )

        val result = repo.resolve("https://open.spotify.com/track/2374M0fQpWi3dLnB54qaLX")

        assertTrue(result is ResolutionResult.Success)
        val track = (result as ResolutionResult.Success).track
        assertEquals(MatchSource.YOUTUBE_MUSIC_DIRECT, track.matchSource)
        assertEquals("https://music.youtube.com/watch?v=FTQbiNvZqaY", track.playbackUrl)
        assertEquals("Africa", track.title)
        assertEquals("Toto", track.artist)
        assertEquals(1982, track.releaseYear)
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

        val result = repo.resolve("https://short.example/card/101")

        assertTrue(result is ResolutionResult.Success)
        val track = (result as ResolutionResult.Success).track
        assertEquals(MatchSource.YOUTUBE_MUSIC_SEARCH_FALLBACK, track.matchSource)
        assertEquals(
            "https://music.youtube.com/search?q=Never+Gonna+Give+You+Up+Rick+Astley",
            track.playbackUrl,
        )
    }

    @Test
    fun resolve_hitsterCardWithCatalogEntryAndInnerTubeMatch_skipsRedirectAndSpotify() = runTest {
        val redirect = FakeRedirectResolver(null)
        val metadata = FakeMetadataClient(null)
        val entry =
            HitsterCatalogEntry(
                editionKey = "de",
                cardNumber = 268,
                spotifyTrackId = "5ZULALImTm80tzUbYQYM9d",
                youtubeVideoId = "q0hyYWKXF0Q",
                title = "Dance Monkey",
                artist = "Tones And I",
                releaseYear = 2019,
            )
        val repo =
            TrackResolverRepository(
                redirectResolver = redirect,
                spotifyMetadataClient = metadata,
                youTubeMusicSearchClient = FakeYtmSearchClient("ytmStudioId1"),
                hitsterCatalog = FakeHitsterCatalog(entry),
            )

        val result = repo.resolve("http://www.hitstergame.com/de/00268")

        assertTrue(result is ResolutionResult.Success)
        val track = (result as ResolutionResult.Success).track
        assertEquals(MatchSource.YOUTUBE_MUSIC_DIRECT, track.matchSource)
        assertEquals("https://music.youtube.com/watch?v=ytmStudioId1", track.playbackUrl)
        assertEquals("Dance Monkey", track.title)
        assertEquals("Tones And I", track.artist)
        assertEquals(2019, track.releaseYear)
        assertEquals("5ZULALImTm80tzUbYQYM9d", track.spotifyTrackId)
        assertFalse(redirect.called)
        assertFalse(metadata.called)
    }

    @Test
    fun resolve_hitsterCardWithEmptyInnerTube_fallsBackToCatalogVideoId() = runTest {
        val entry =
            HitsterCatalogEntry(
                editionKey = "de/aaaa0015",
                cardNumber = 3,
                spotifyTrackId = "0ikz6tENMONtK6qGkOrU3c",
                youtubeVideoId = "c5DGcQoBC9k",
                title = "Wake Me Up Before You Go-Go",
                artist = "Wham!",
            )
        val repo =
            TrackResolverRepository(
                redirectResolver = FakeRedirectResolver(null),
                spotifyMetadataClient = FakeMetadataClient(null),
                youTubeMusicSearchClient = FakeYtmSearchClient(null),
                hitsterCatalog = FakeHitsterCatalog(entry),
            )

        val result = repo.resolve("https://www.hitstergame.com/de/aaaa0015/00003")

        assertTrue(result is ResolutionResult.Success)
        val track = (result as ResolutionResult.Success).track
        assertEquals(MatchSource.YOUTUBE_MUSIC_DIRECT, track.matchSource)
        assertEquals("https://music.youtube.com/watch?v=c5DGcQoBC9k", track.playbackUrl)
        assertEquals("Wake Me Up Before You Go-Go", track.title)
    }

    @Test
    fun resolve_hitsterCardSpotifyOnlyEntry_fetchesSpotifyMetadataAndResolvesInnerTube() = runTest {
        val redirect = FakeRedirectResolver(null)
        val metadata = FakeMetadataClient(SpotifyTrackMetadata("If You Leave Me Now", "Chicago"))
        val entry =
            HitsterCatalogEntry(
                editionKey = "us/aaab0001",
                cardNumber = 1,
                spotifyTrackId = "0KMGxYKeUzK9wc5DZCt3HT",
                youtubeVideoId = null,
                title = null,
                artist = null,
            )
        val repo =
            TrackResolverRepository(
                redirectResolver = redirect,
                spotifyMetadataClient = metadata,
                youTubeMusicSearchClient = FakeYtmSearchClient("OaOQdWyN67U"),
                hitsterCatalog = FakeHitsterCatalog(entry),
            )

        val result = repo.resolve("https://www.hitstergame.com/us/aaab0001/00001")

        assertTrue(result is ResolutionResult.Success)
        val track = (result as ResolutionResult.Success).track
        assertEquals(MatchSource.YOUTUBE_MUSIC_DIRECT, track.matchSource)
        assertEquals("https://music.youtube.com/watch?v=OaOQdWyN67U", track.playbackUrl)
        assertEquals("If You Leave Me Now", track.title)
        assertEquals("Chicago", track.artist)
        assertFalse(redirect.called)
        assertTrue(metadata.called)
    }

    @Test
    fun resolve_schemeLessHitsterCardsAgainstBundledCatalog_returnsDirectYouTubeMusicUrl() =
        runTest {
            val assetFile =
                listOf(
                        File("src/main/assets/hitster_catalog.dat"),
                        File("app/src/main/assets/hitster_catalog.dat"),
                    )
                    .first { it.isFile }
            val catalog = GzipTsvHitsterCatalog(openStream = { assetFile.inputStream() })
            val repo =
                TrackResolverRepository(
                    redirectResolver = FakeRedirectResolver(null),
                    spotifyMetadataClient = FakeMetadataClient(null),
                    youTubeMusicSearchClient = FakeYtmSearchClient(null),
                    hitsterCatalog = catalog,
                )

            val original = repo.resolve("www.hitstergame.com/de/00268")
            assertTrue(original is ResolutionResult.Success)
            val originalTrack = (original as ResolutionResult.Success).track
            assertEquals(MatchSource.YOUTUBE_MUSIC_DIRECT, originalTrack.matchSource)
            assertTrue(originalTrack.playbackUrl.startsWith("https://music.youtube.com/watch?v="))
            assertEquals("Dance Monkey", originalTrack.title)
            assertEquals(2019, originalTrack.releaseYear)

            val expansion = repo.resolve("www.hitstergame.com/de/aaaa0015/00003")
            assertTrue(expansion is ResolutionResult.Success)
            val expansionTrack = (expansion as ResolutionResult.Success).track
            assertEquals(MatchSource.YOUTUBE_MUSIC_DIRECT, expansionTrack.matchSource)
            assertTrue(expansionTrack.playbackUrl.startsWith("https://music.youtube.com/watch?v="))
            assertEquals("Wake Me Up Before You Go-Go", expansionTrack.title)
            assertEquals(1984, expansionTrack.releaseYear)
        }

    @Test
    fun resolve_directYouTubeAndRocksterUrls_resolveDirectlyWithoutRedirect() = runTest {
        val redirect = FakeRedirectResolver(null)
        val ytmMetadata =
            object : YouTubeMetadataClient {
                override suspend fun fetchMetadata(videoId: String): SpotifyTrackMetadata? =
                    if (videoId == "dQw4w9WgXcQ") {
                        SpotifyTrackMetadata(
                            title = "Never Gonna Give You Up",
                            artist = "Rick Astley",
                        )
                    } else {
                        null
                    }
            }
        val repo =
            TrackResolverRepository(
                redirectResolver = redirect,
                spotifyMetadataClient = FakeMetadataClient(null),
                youTubeMusicSearchClient = FakeYtmSearchClient(null),
                youTubeMetadataClient = ytmMetadata,
            )

        val ytResult = repo.resolve("https://youtu.be/dQw4w9WgXcQ")
        assertTrue(ytResult is ResolutionResult.Success)
        val ytTrack = (ytResult as ResolutionResult.Success).track
        assertEquals(MatchSource.YOUTUBE_MUSIC_DIRECT, ytTrack.matchSource)
        assertEquals("https://music.youtube.com/watch?v=dQw4w9WgXcQ", ytTrack.playbackUrl)
        assertEquals("Never Gonna Give You Up", ytTrack.title)
        assertEquals("Rick Astley", ytTrack.artist)

        val rocksterResult = repo.resolve("https://rockster.brettspiel.digital/?yt=1bP-fFxAMOI")
        assertTrue(rocksterResult is ResolutionResult.Success)
        val rocksterTrack = (rocksterResult as ResolutionResult.Success).track
        assertEquals(MatchSource.YOUTUBE_MUSIC_DIRECT, rocksterTrack.matchSource)
        assertEquals("https://music.youtube.com/watch?v=1bP-fFxAMOI", rocksterTrack.playbackUrl)
        assertEquals("YouTube Track", rocksterTrack.title)
        assertFalse(redirect.called)
    }

    @Test
    fun resolve_unknownHitsterCard_returnsUnknownHitsterCardWithoutRedirect() = runTest {
        val redirect = FakeRedirectResolver(null)
        val repo =
            TrackResolverRepository(
                redirectResolver = redirect,
                spotifyMetadataClient = FakeMetadataClient(null),
                youTubeMusicSearchClient = FakeYtmSearchClient(null),
                hitsterCatalog = FakeHitsterCatalog(null),
            )

        val result = repo.resolve("https://www.hitstergame.com/de/aaaa9999/00099")

        assertEquals(
            ResolutionResult.UnknownHitsterCard(editionLabel = "aaaa9999", cardNumber = 99),
            result,
        )
        assertFalse(redirect.called)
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
        var called = false

        override suspend fun resolveToSpotifyTrack(url: String): SpotifyTrack? {
            called = true
            return track
        }
    }

    private class FakeMetadataClient(private val metadata: SpotifyTrackMetadata?) :
        SpotifyMetadataClient {
        var called = false

        override suspend fun fetchMetadata(track: SpotifyTrack): SpotifyTrackMetadata? {
            called = true
            return metadata
        }
    }

    private class FakeYtmSearchClient(private val videoId: String?) : YouTubeMusicSearchClient {
        override suspend fun findTopSongVideoId(query: String): String? = videoId
    }

    private class FakeHitsterCatalog(private val entry: HitsterCatalogEntry?) : HitsterCatalog {
        override suspend fun findCard(card: HitsterCard): HitsterCatalogEntry? = entry
    }
}
