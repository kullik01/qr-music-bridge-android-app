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
import com.qrmusicbridge.domain.model.MatchSource
import com.qrmusicbridge.domain.model.ResolutionResult
import com.qrmusicbridge.domain.model.ResolvedTrack
import com.qrmusicbridge.domain.model.SpotifyTrack
import com.qrmusicbridge.domain.model.SpotifyTrackMetadata
import com.qrmusicbridge.domain.parser.DirectYouTubeUrlParser
import com.qrmusicbridge.domain.parser.HitsterUrlParser
import com.qrmusicbridge.domain.parser.SpotifyUrlParser
import java.io.IOException

/** Resolves a raw QR payload or shared URL into a playable YouTube Music link. */
interface TrackResolver {
    suspend fun resolve(rawQrValue: String): ResolutionResult
}

/**
 * Coordinates the full music resolution pipeline without requiring API keys:
 * 1. Physical Hitster card URLs (`hitstergame.com`, `hitsternordics.com`) are looked up offline in
 *    [hitsterCatalog] so Cloudflare challenges are never hit over the network.
 * 2. Direct Spotify track URLs / URIs are resolved via Spotify OpenGraph + oEmbed metadata and
 *    matched to an official YouTube Music audio track via InnerTube search.
 * 3. Other HTTP(S) URLs are walked manually across redirects to uncover an underlying Spotify link.
 */
class TrackResolverRepository(
    private val redirectResolver: RedirectResolver,
    private val spotifyMetadataClient: SpotifyMetadataClient,
    private val youTubeMusicSearchClient: YouTubeMusicSearchClient,
    private val hitsterCatalog: HitsterCatalog = EmptyHitsterCatalog,
    private val youTubeMetadataClient: YouTubeMetadataClient = EmptyYouTubeMetadataClient,
) : TrackResolver {

    override suspend fun resolve(rawQrValue: String): ResolutionResult {
        val cleaned = rawQrValue.trim()
        if (cleaned.isEmpty()) {
            return ResolutionResult.InvalidMusicLink(rawQrValue)
        }

        // Check Hitster cards before attempting any HTTP redirect walk, since official Hitster
        // domains sit behind a Cloudflare challenge that blocks non-browser clients.
        HitsterUrlParser.parseCard(cleaned)?.let { card ->
            return resolveHitsterCard(card)
        }

        // Direct YouTube, YouTube Music, and Rockster links already carry the playable video ID.
        DirectYouTubeUrlParser.parseVideoId(cleaned)?.let { videoId ->
            val metadata = youTubeMetadataClient.fetchMetadata(videoId)
            return ResolutionResult.Success(
                ResolvedTrack(
                    playbackUrl = OkHttpYouTubeMusicSearchClient.buildWatchUrl(videoId),
                    matchSource = MatchSource.YOUTUBE_MUSIC_DIRECT,
                    title = metadata?.title ?: "YouTube Track",
                    artist = metadata?.artist,
                    spotifyTrackId = videoId,
                )
            )
        }

        val track =
            SpotifyUrlParser.parseTrack(cleaned)
                ?: if (SpotifyUrlParser.isHttpUrl(cleaned)) {
                    try {
                        redirectResolver.resolveToSpotifyTrack(cleaned)
                    } catch (_: IOException) {
                        return ResolutionResult.NetworkError(
                            "Couldn't follow the QR link. Check your connection."
                        )
                    }
                } else {
                    null
                }
                ?: return ResolutionResult.InvalidMusicLink(cleaned)

        return resolveSpotifyTrack(track)
    }

    private suspend fun resolveHitsterCard(card: HitsterCard): ResolutionResult {
        val entry =
            hitsterCatalog.findCard(card)
                ?: return ResolutionResult.UnknownHitsterCard(
                    editionLabel = card.editionLabel(),
                    cardNumber = card.cardNumber,
                )

        // Preferred path: we already know the song title & artist locally, so query YouTube Music
        // for the clean studio album Art Track (no music-video intros) and fall back straight to
        // the catalog's verified YouTube video ID if InnerTube is offline or finds no match.
        if (!entry.title.isNullOrBlank()) {
            val metadata =
                SpotifyTrackMetadata(
                    title = entry.title,
                    artist = entry.artist,
                    releaseYear = entry.releaseYear,
                )
            val searchQuery = metadata.toSearchQuery()
            val videoId =
                youTubeMusicSearchClient.findTopSongVideoId(searchQuery) ?: entry.youtubeVideoId
            val trackId = entry.spotifyTrackId ?: "${entry.editionKey}#${entry.cardNumber}"
            return buildResolvedResult(
                videoId = videoId,
                searchQuery = searchQuery,
                title = metadata.title,
                artist = metadata.artist,
                trackId = trackId,
                releaseYear = metadata.releaseYear,
            )
        }

        // Secondary path for newer JSON-only gamesets that store only a Spotify track ID.
        if (!entry.spotifyTrackId.isNullOrBlank()) {
            return resolveSpotifyTrack(SpotifyTrack(id = entry.spotifyTrackId))
        }

        // Last resort when only a direct YouTube video ID is present in the catalog row.
        if (!entry.youtubeVideoId.isNullOrBlank()) {
            return ResolutionResult.Success(
                ResolvedTrack(
                    playbackUrl =
                        OkHttpYouTubeMusicSearchClient.buildWatchUrl(entry.youtubeVideoId),
                    matchSource = MatchSource.YOUTUBE_MUSIC_DIRECT,
                    title = "Hitster #${entry.cardNumber}",
                    artist = entry.artist,
                    spotifyTrackId = "${entry.editionKey}#${entry.cardNumber}",
                    releaseYear = entry.releaseYear,
                )
            )
        }

        return ResolutionResult.UnknownHitsterCard(
            editionLabel = card.editionLabel(),
            cardNumber = card.cardNumber,
        )
    }

    private suspend fun resolveSpotifyTrack(track: SpotifyTrack): ResolutionResult {
        val metadata =
            spotifyMetadataClient.fetchMetadata(track)
                ?: return ResolutionResult.NetworkError("Couldn't retrieve song info from Spotify.")

        val searchQuery = metadata.toSearchQuery()
        val videoId = youTubeMusicSearchClient.findTopSongVideoId(searchQuery)
        return buildResolvedResult(
            videoId = videoId,
            searchQuery = searchQuery,
            title = metadata.title,
            artist = metadata.artist,
            trackId = track.id,
            releaseYear = metadata.releaseYear,
        )
    }

    private fun buildResolvedResult(
        videoId: String?,
        searchQuery: String,
        title: String,
        artist: String?,
        trackId: String,
        releaseYear: Int?,
    ): ResolutionResult.Success {
        val resolvedTrack =
            if (videoId != null) {
                ResolvedTrack(
                    playbackUrl = OkHttpYouTubeMusicSearchClient.buildWatchUrl(videoId),
                    matchSource = MatchSource.YOUTUBE_MUSIC_DIRECT,
                    title = title,
                    artist = artist,
                    spotifyTrackId = trackId,
                    releaseYear = releaseYear,
                )
            } else {
                ResolvedTrack(
                    playbackUrl = OkHttpYouTubeMusicSearchClient.buildSearchUrl(searchQuery),
                    matchSource = MatchSource.YOUTUBE_MUSIC_SEARCH_FALLBACK,
                    title = title,
                    artist = artist,
                    spotifyTrackId = trackId,
                    releaseYear = releaseYear,
                )
            }
        return ResolutionResult.Success(resolvedTrack)
    }
}
