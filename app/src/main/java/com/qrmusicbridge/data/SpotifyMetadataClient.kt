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

import com.qrmusicbridge.domain.model.SpotifyTrack
import com.qrmusicbridge.domain.model.SpotifyTrackMetadata
import java.io.IOException
import java.net.URLEncoder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/** Retrieves track title and optional artist metadata for a resolved Spotify track ID. */
interface SpotifyMetadataClient {
    suspend fun fetchMetadata(track: SpotifyTrack): SpotifyTrackMetadata?
}

@Serializable
private data class SpotifyOEmbedResponse(
    val title: String? = null,
    @SerialName("author_name") val authorName: String? = null,
)

/**
 * Fetches Spotify track title and artist from OpenGraph meta tags first, falling back to or
 * enriching missing fields from Spotify's public oEmbed endpoint.
 */
class OkHttpSpotifyMetadataClient(
    private val client: OkHttpClient,
    private val oEmbedBaseUrl: String = DEFAULT_BASE_URL,
    private val pageBaseUrl: String = DEFAULT_BASE_URL,
    private val json: Json = HttpConfig.json,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : SpotifyMetadataClient {

    override suspend fun fetchMetadata(track: SpotifyTrack): SpotifyTrackMetadata? =
        withContext(ioDispatcher) {
            // Prefer OpenGraph HTML tags because Spotify's track page usually includes the artist
            // via `music:musician_description` or `og:description` without needing an API key.
            val ogMetadata = fetchOpenGraph(track)
            if (ogMetadata != null && !ogMetadata.artist.isNullOrBlank()) {
                return@withContext ogMetadata
            }

            // Fill missing title/artist fields from Spotify's lightweight public oEmbed JSON.
            val oEmbed = fetchOEmbed(track)
            val title =
                ogMetadata?.title?.takeIf { it.isNotBlank() }
                    ?: oEmbed?.title?.trim()?.takeIf { it.isNotBlank() }
                    ?: return@withContext null

            val artist =
                ogMetadata?.artist?.takeIf { it.isNotBlank() }
                    ?: oEmbed?.authorName?.trim()?.takeIf { it.isNotBlank() }

            SpotifyTrackMetadata(
                title = title,
                artist = artist,
                releaseYear = ogMetadata?.releaseYear,
            )
        }

    private fun fetchOpenGraph(track: SpotifyTrack): SpotifyTrackMetadata? {
        val request =
            Request.Builder()
                .url("${pageBaseUrl.trimEnd('/')}/track/${track.id}")
                .get()
                .header("User-Agent", HttpConfig.USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()

        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return null
                }
                val html = response.body?.string().orEmpty()
                if (html.isBlank()) {
                    return null
                }
                parseOpenGraphMetadata(html)
            }
        } catch (_: IOException) {
            null
        }
    }

    private fun fetchOEmbed(track: SpotifyTrack): SpotifyOEmbedResponse? {
        val encodedUrl = URLEncoder.encode(track.canonicalUrl, Charsets.UTF_8.name())
        val request =
            Request.Builder()
                .url("${oEmbedBaseUrl.trimEnd('/')}/oembed?url=$encodedUrl")
                .get()
                .header("User-Agent", HttpConfig.USER_AGENT)
                .header("Accept", "application/json")
                .build()

        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return null
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) {
                    return null
                }
                json.decodeFromString<SpotifyOEmbedResponse>(body)
            }
        } catch (_: IOException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://open.spotify.com"

        private val META_TAG_REGEX = Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE)
        private val ATTR_REGEX = Regex("""([a-zA-Z_:][\w:.-]*)\s*=\s*(?:"([^"]*)"|'([^']*)')""")
        private val LISTEN_TO_PREFIX_REGEX =
            Regex("""^Listen to\b.*?\bon Spotify\.?\s*""", RegexOption.IGNORE_CASE)
        private val YEAR_REGEX = Regex("""^\d{4}$""")
        private val GENERIC_SEGMENTS = setOf("song", "single", "album", "ep", "spotify", "track")

        private val NUMERIC_HEX_ENTITY_REGEX = Regex("""&#x([0-9a-fA-F]+);""")
        private val NUMERIC_DEC_ENTITY_REGEX = Regex("""&#(\d+);""")

        fun parseOpenGraphMetadata(html: String): SpotifyTrackMetadata? {
            val tags = mutableMapOf<String, String>()
            for (match in META_TAG_REGEX.findAll(html)) {
                val attrs = mutableMapOf<String, String>()
                for (attrMatch in ATTR_REGEX.findAll(match.value)) {
                    val key = attrMatch.groupValues[1].lowercase()
                    val value = attrMatch.groups[2]?.value ?: attrMatch.groups[3]?.value ?: ""
                    attrs[key] = value
                }
                val metaKey = (attrs["property"] ?: attrs["name"])?.lowercase() ?: continue
                val content = attrs["content"] ?: continue
                if (metaKey !in tags && content.isNotBlank()) {
                    tags[metaKey] = unescapeHtml(content).trim()
                }
            }

            val rawTitle = tags["og:title"]?.takeIf { it.isNotBlank() } ?: return null
            val cleanTitle = rawTitle.removeSuffix(" | Spotify").removeSuffix(" - Spotify").trim()
            if (cleanTitle.isEmpty()) {
                return null
            }

            val description = tags["og:description"]
            val artist =
                tags["music:musician_description"]?.takeIf { it.isNotBlank() }
                    ?: parseArtistFromDescription(description, cleanTitle)
            val releaseYear = parseYearFromDescription(description)

            return SpotifyTrackMetadata(
                title = cleanTitle,
                artist = artist,
                releaseYear = releaseYear,
            )
        }

        internal fun parseYearFromDescription(description: String?): Int? {
            val raw = description?.trim().orEmpty()
            if (raw.isEmpty()) {
                return null
            }

            val withoutPrefix = raw.replace(LISTEN_TO_PREFIX_REGEX, "").trim().trimEnd('.').trim()
            val segments =
                if (withoutPrefix.contains('·') || withoutPrefix.contains('•')) {
                    withoutPrefix
                        .split('·', '•')
                        .map { it.trim().trimEnd('.').trim() }
                        .filter { it.isNotEmpty() }
                } else {
                    listOf(withoutPrefix)
                }

            return segments
                .firstOrNull { YEAR_REGEX.matches(it) }
                ?.toIntOrNull()
                ?.takeIf { it in 1900..2099 }
        }

        internal fun parseArtistFromDescription(description: String?, title: String): String? {
            val raw = description?.trim().orEmpty()
            if (raw.isEmpty()) {
                return null
            }

            val withoutPrefix = raw.replace(LISTEN_TO_PREFIX_REGEX, "").trim().trimEnd('.').trim()
            if (withoutPrefix.isEmpty()) {
                return null
            }

            val segments =
                if (withoutPrefix.contains('·') || withoutPrefix.contains('•')) {
                    withoutPrefix
                        .split('·', '•')
                        .map { it.trim().trimEnd('.').trim() }
                        .filter { it.isNotEmpty() }
                } else {
                    listOf(withoutPrefix)
                }

            return segments.firstOrNull { segment ->
                val lower = segment.lowercase()
                lower !in GENERIC_SEGMENTS &&
                    !YEAR_REGEX.matches(segment) &&
                    !segment.equals(title, ignoreCase = true)
            }
        }

        internal fun unescapeHtml(value: String): String {
            var result =
                value
                    .replace("&amp;", "&")
                    .replace("&lt;", "<")
                    .replace("&gt;", ">")
                    .replace("&quot;", "\"")
                    .replace("&apos;", "'")
                    .replace("&#39;", "'")
                    .replace("&nbsp;", " ")
            result =
                NUMERIC_HEX_ENTITY_REGEX.replace(result) { match ->
                    decodeCodePoint(match.groupValues[1], radix = 16) ?: match.value
                }
            result =
                NUMERIC_DEC_ENTITY_REGEX.replace(result) { match ->
                    decodeCodePoint(match.groupValues[1], radix = 10) ?: match.value
                }
            return result
        }

        private fun decodeCodePoint(digits: String, radix: Int): String? {
            val code = digits.toIntOrNull(radix) ?: return null
            return if (Character.isValidCodePoint(code)) {
                String(Character.toChars(code))
            } else {
                null
            }
        }
    }
}
