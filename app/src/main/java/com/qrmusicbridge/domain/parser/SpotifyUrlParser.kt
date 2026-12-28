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
package com.qrmusicbridge.domain.parser

import com.qrmusicbridge.domain.model.SpotifyTrack
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Parses Spotify track URLs and URIs while rejecting non-track links and plain text. */
object SpotifyUrlParser {

    private val SPOTIFY_URI_REGEX =
        Regex(
            pattern = """^spotify:track:([A-Za-z0-9]+)(?:\?.*)?$""",
            option = RegexOption.IGNORE_CASE,
        )
    private val EMBEDDED_SPOTIFY_URI_REGEX =
        Regex(
            pattern = """\bspotify:track:[A-Za-z0-9]+(?:\?[^\s)\]>,"']*)?""",
            option = RegexOption.IGNORE_CASE,
        )
    private val EMBEDDED_HTTP_URL_REGEX =
        Regex(pattern = """https?://[^\s<>"]+""", option = RegexOption.IGNORE_CASE)
    private val TRAILING_PUNCTUATION =
        charArrayOf('.', ',', ';', ':', '!', '?', ')', ']', '}', '\'')

    private val SPOTIFY_HOSTS = setOf("open.spotify.com", "play.spotify.com")
    private val TRACK_ID_REGEX = Regex("""^[A-Za-z0-9]+$""")
    private val INTL_SEGMENT_REGEX =
        Regex(pattern = """^intl-[a-z]{2}(?:-[a-z]{2})?$""", option = RegexOption.IGNORE_CASE)

    /** Parses a direct Spotify track URL or `spotify:track:` URI, returning `null` otherwise. */
    fun parseTrack(rawInput: String): SpotifyTrack? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return null
        }

        // Handle native app URIs such as `spotify:track:4uLU6hMCjMI75M1A2tKUQC?si=...`.
        SPOTIFY_URI_REGEX.matchEntire(trimmed)?.let { match ->
            return SpotifyTrack(id = match.groupValues[1])
        }

        val normalized =
            if (
                !trimmed.contains("://") &&
                    (trimmed.startsWith("open.spotify.com/", ignoreCase = true) ||
                        trimmed.startsWith("play.spotify.com/", ignoreCase = true))
            ) {
                "https://$trimmed"
            } else {
                trimmed
            }

        val url = normalized.toHttpUrlOrNull() ?: return null
        if (url.host.lowercase() !in SPOTIFY_HOSTS) {
            return null
        }

        // Accept both `/track/{id}` and localized paths such as `/intl-de/track/{id}`.
        val segments = url.pathSegments.filter { it.isNotEmpty() }
        val trackId =
            when {
                segments.size == 2 && segments[0].equals("track", ignoreCase = true) -> segments[1]
                segments.size == 3 &&
                    INTL_SEGMENT_REGEX.matches(segments[0]) &&
                    segments[1].equals("track", ignoreCase = true) -> segments[2]
                else -> return null
            }

        if (!TRACK_ID_REGEX.matches(trackId)) {
            return null
        }
        return SpotifyTrack(id = trackId)
    }

    fun isHttpUrl(rawInput: String): Boolean {
        val url = rawInput.trim().toHttpUrlOrNull() ?: return false
        return (url.scheme == "http" || url.scheme == "https") && url.host.isNotBlank()
    }

    /** Extracts a `spotify:track:` URI or HTTP(S) link from Android Share Sheet plain text. */
    fun extractSharedPayload(rawText: String): String? {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            return null
        }

        EMBEDDED_SPOTIFY_URI_REGEX.find(trimmed)?.let { match ->
            return match.value.trimEnd(*TRAILING_PUNCTUATION)
        }

        for (match in EMBEDDED_HTTP_URL_REGEX.findAll(trimmed)) {
            val candidate = match.value.trimEnd(*TRAILING_PUNCTUATION)
            if (isHttpUrl(candidate)) {
                return candidate
            }
        }
        return null
    }
}
