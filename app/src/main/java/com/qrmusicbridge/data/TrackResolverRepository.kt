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
import com.qrmusicbridge.domain.model.ResolvedTrack
import com.qrmusicbridge.domain.parser.SpotifyUrlParser
import java.io.IOException

interface TrackResolver {
    suspend fun resolve(rawQrValue: String): ResolutionResult
}

/** Coordinates QR parsing, redirect resolution, Spotify metadata, and YouTube Music lookup. */
class TrackResolverRepository(
    private val redirectResolver: RedirectResolver,
    private val spotifyMetadataClient: SpotifyMetadataClient,
    private val youTubeMusicSearchClient: YouTubeMusicSearchClient,
) : TrackResolver {

    override suspend fun resolve(rawQrValue: String): ResolutionResult {
        val cleaned = rawQrValue.trim()
        if (cleaned.isEmpty()) {
            return ResolutionResult.InvalidMusicLink(rawQrValue)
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

        val metadata =
            spotifyMetadataClient.fetchMetadata(track)
                ?: return ResolutionResult.NetworkError("Couldn't retrieve song info from Spotify.")

        val searchQuery = metadata.toSearchQuery()
        val videoId = youTubeMusicSearchClient.findTopSongVideoId(searchQuery)

        val resolvedTrack =
            if (videoId != null) {
                ResolvedTrack(
                    playbackUrl = OkHttpYouTubeMusicSearchClient.buildWatchUrl(videoId),
                    matchSource = MatchSource.YOUTUBE_MUSIC_DIRECT,
                    title = metadata.title,
                    artist = metadata.artist,
                    spotifyTrackId = track.id,
                )
            } else {
                ResolvedTrack(
                    playbackUrl = OkHttpYouTubeMusicSearchClient.buildSearchUrl(searchQuery),
                    matchSource = MatchSource.YOUTUBE_MUSIC_SEARCH_FALLBACK,
                    title = metadata.title,
                    artist = metadata.artist,
                    spotifyTrackId = track.id,
                )
            }

        return ResolutionResult.Success(resolvedTrack)
    }
}
