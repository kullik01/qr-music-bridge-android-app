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
package com.qrmusicbridge.domain.model

data class SpotifyTrack(
    val id: String,
    val canonicalUrl: String = "https://open.spotify.com/track/$id",
)

data class SpotifyTrackMetadata(val title: String, val artist: String?) {
    /** Builds a YouTube Music search query avoiding duplicate artist text when already in title. */
    fun toSearchQuery(): String {
        val cleanTitle = title.trim()
        val cleanArtist = artist?.trim().orEmpty()
        val needsArtist = cleanArtist.isNotEmpty() && !cleanTitle.contains(cleanArtist, true)
        return if (needsArtist) "$cleanTitle $cleanArtist" else cleanTitle
    }
}

enum class MatchSource {
    YOUTUBE_MUSIC_DIRECT,
    YOUTUBE_MUSIC_SEARCH_FALLBACK,
}

data class ResolvedTrack(
    val playbackUrl: String,
    val matchSource: MatchSource,
    val title: String,
    val artist: String?,
    val spotifyTrackId: String,
)

sealed interface ResolutionResult {
    data class Success(val track: ResolvedTrack) : ResolutionResult

    data class InvalidMusicLink(val rawValue: String) : ResolutionResult

    data class NetworkError(val message: String) : ResolutionResult
}

data class ScanHistoryEntry(
    val id: Long,
    val scanNumber: Int,
    val scannedAtMillis: Long,
    val track: ResolvedTrack,
    val isRevealed: Boolean = false,
)
