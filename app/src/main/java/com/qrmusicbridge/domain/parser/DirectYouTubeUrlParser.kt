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

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Extracts an 11-character video ID from direct YouTube, YouTube Music, or Rockster QR links.
 *
 * Supports scheme-less links (e.g. `youtu.be/dQw4w9WgXcQ`) while validating against a strict host
 * allow-list so arbitrary plain text is never misclassified as a music link.
 */
object DirectYouTubeUrlParser {

    private val VIDEO_ID_REGEX = Regex("""^[A-Za-z0-9_-]{11}$""")
    private val YOUTUBE_HOSTS =
        setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com")
    private const val SHORT_HOST = "youtu.be"
    private const val ROCKSTER_HOST = "rockster.brettspiel.digital"

    fun parseVideoId(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return null
        }

        val normalized =
            if (!trimmed.contains("://") && trimmed.none { it.isWhitespace() }) {
                "https://$trimmed"
            } else {
                trimmed
            }

        val url = normalized.toHttpUrlOrNull() ?: return null
        if (url.scheme != "http" && url.scheme != "https") {
            return null
        }

        val host = url.host.lowercase()
        val segments = url.pathSegments.filter { it.isNotEmpty() }

        val candidate =
            when {
                host == ROCKSTER_HOST -> url.queryParameter("yt")
                host == SHORT_HOST -> segments.firstOrNull()
                host in YOUTUBE_HOSTS -> {
                    val queryId = url.queryParameter("v")
                    when {
                        queryId != null -> queryId
                        segments.size >= 2 &&
                            segments[0].lowercase() in setOf("shorts", "embed", "v") -> segments[1]
                        else -> null
                    }
                }
                else -> return null
            }

        return candidate?.trim()?.takeIf { VIDEO_ID_REGEX.matches(it) }
    }
}
