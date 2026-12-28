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

/**
 * Identifies a physical Hitster card extracted from its QR URL.
 *
 * Original country decks provide [country] and [cardNumber] (with [sku] null), expansion decks
 * typically include an 8-character [sku] such as `aaaa0015`, and global/SKU-only URLs may omit
 * [country].
 */
data class HitsterCard(val country: String?, val sku: String?, val cardNumber: Int) {
    /** Returns the most specific human-readable edition identifier for error messages. */
    fun editionLabel(): String = sku ?: country ?: "hitster"
}

/**
 * Row loaded from the bundled offline Hitster card catalog (`hitster_catalog.dat`).
 *
 * Most rows carry both YouTube and Spotify identifiers alongside [title] and [artist]; a small
 * subset of newer JSON-only gamesets carry only [spotifyTrackId].
 */
data class HitsterCatalogEntry(
    val editionKey: String,
    val cardNumber: Int,
    val spotifyTrackId: String?,
    val youtubeVideoId: String?,
    val title: String?,
    val artist: String?,
    val releaseYear: Int? = null,
)

/** Canonical Spotify track identifier and web URL used for metadata lookups. */
data class SpotifyTrack(
    val id: String,
    val canonicalUrl: String = "https://open.spotify.com/track/$id",
)

/** Track title, optional artist, and optional release year for playback and reveal UI. */
data class SpotifyTrackMetadata(
    val title: String,
    val artist: String?,
    val releaseYear: Int? = null,
) {
    /** Builds a YouTube Music search query avoiding duplicate artist text when already in title. */
    fun toSearchQuery(): String {
        val cleanTitle = title.trim()
        val cleanArtist = artist?.trim().orEmpty()
        val needsArtist = cleanArtist.isNotEmpty() && !cleanTitle.contains(cleanArtist, true)
        return if (needsArtist) "$cleanTitle $cleanArtist" else cleanTitle
    }
}

/** Indicates whether playback opens a direct watch URL or a YouTube Music search fallback. */
enum class MatchSource {
    YOUTUBE_MUSIC_DIRECT,
    YOUTUBE_MUSIC_SEARCH_FALLBACK,
}

/** Fully resolved track sent to YouTube Music and stored spoiler-free in scan history. */
data class ResolvedTrack(
    val playbackUrl: String,
    val matchSource: MatchSource,
    val title: String,
    val artist: String?,
    val spotifyTrackId: String,
    val releaseYear: Int? = null,
)

/** Outcome of resolving a scanned QR payload or shared link through the music pipeline. */
sealed interface ResolutionResult {
    data class Success(val track: ResolvedTrack) : ResolutionResult

    data class InvalidMusicLink(val rawValue: String) : ResolutionResult

    data class UnknownHitsterCard(val editionLabel: String, val cardNumber: Int) : ResolutionResult

    data class NetworkError(val message: String) : ResolutionResult
}

/** Single entry displayed in the blurred scan history sheet, hidden until individually tapped. */
data class ScanHistoryEntry(
    val id: Long,
    val scanNumber: Int,
    val scannedAtMillis: Long,
    val track: ResolvedTrack,
    val isRevealed: Boolean = false,
)
