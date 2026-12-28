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

import com.qrmusicbridge.domain.model.SpotifyTrackMetadata
import java.io.IOException
import java.net.URLEncoder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Finds the best playable YouTube Music `videoId` for a `"title artist"` search query. */
interface YouTubeMusicSearchClient {
    suspend fun findTopSongVideoId(query: String): String?
}

/** Fetches optional title and channel metadata for direct YouTube/Rockster QR links. */
interface YouTubeMetadataClient {
    suspend fun fetchMetadata(videoId: String): SpotifyTrackMetadata?
}

/** No-op default metadata client for unit tests that do not need oEmbed lookups. */
object EmptyYouTubeMetadataClient : YouTubeMetadataClient {
    override suspend fun fetchMetadata(videoId: String): SpotifyTrackMetadata? = null
}

@Serializable
private data class YouTubeOEmbedResponse(
    val title: String? = null,
    @SerialName("author_name") val authorName: String? = null,
)

/**
 * Queries YouTube's public oEmbed endpoint for optional reveal metadata on direct video QR links.
 */
class OkHttpYouTubeMetadataClient(
    private val client: OkHttpClient,
    private val oEmbedBaseUrl: String = DEFAULT_OEMBED_BASE_URL,
    private val json: Json = HttpConfig.json,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : YouTubeMetadataClient {

    override suspend fun fetchMetadata(videoId: String): SpotifyTrackMetadata? =
        withContext(ioDispatcher) {
            val encodedWatch =
                URLEncoder.encode("https://www.youtube.com/watch?v=$videoId", Charsets.UTF_8.name())
            val request =
                Request.Builder()
                    .url("${oEmbedBaseUrl.trimEnd('/')}/oembed?url=$encodedWatch&format=json")
                    .get()
                    .header("User-Agent", HttpConfig.USER_AGENT)
                    .build()

            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext null
                    }
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) {
                        return@withContext null
                    }
                    val parsed = json.decodeFromString<YouTubeOEmbedResponse>(body)
                    val title =
                        parsed.title?.trim()?.takeIf { it.isNotEmpty() } ?: return@withContext null
                    val artist = parsed.authorName?.trim()?.takeIf { it.isNotEmpty() }
                    SpotifyTrackMetadata(title = title, artist = artist)
                }
            } catch (_: Exception) {
                null
            }
        }

    companion object {
        const val DEFAULT_OEMBED_BASE_URL = "https://www.youtube.com"
    }
}

/**
 * Queries YouTube Music's public InnerTube endpoint using the `WEB_REMIX` client context.
 *
 * Searches with the Songs filter first to prioritize official studio audio tracks
 * (`MUSIC_VIDEO_TYPE_ATV`), then retries once unfiltered so live cuts, remixes, and older
 * recordings can still resolve directly to a playable `watch?v=` link.
 */
class OkHttpYouTubeMusicSearchClient(
    private val client: OkHttpClient,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val json: Json = HttpConfig.json,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : YouTubeMusicSearchClient {

    override suspend fun findTopSongVideoId(query: String): String? =
        withContext(ioDispatcher) {
            val cleanQuery = query.trim()
            if (cleanQuery.isEmpty()) {
                return@withContext null
            }

            when (val filtered = executeSearch(cleanQuery, SONGS_FILTER_PARAMS)) {
                is SearchCallResult.Error -> null
                is SearchCallResult.Ok -> {
                    if (filtered.videoId != null) {
                        filtered.videoId
                    } else {
                        // Retry once without the strict Songs filter for live/remix/older tracks.
                        (executeSearch(cleanQuery, params = null) as? SearchCallResult.Ok)?.videoId
                    }
                }
            }
        }

    private fun executeSearch(query: String, params: String?): SearchCallResult {
        val payload =
            buildJsonObject {
                    putJsonObject("context") {
                        putJsonObject("client") {
                            put("clientName", CLIENT_NAME)
                            put("clientVersion", CLIENT_VERSION)
                            put("hl", "en")
                            put("gl", "US")
                        }
                    }
                    put("query", query)
                    if (params != null) {
                        put("params", params)
                    }
                }
                .toString()

        val request =
            Request.Builder()
                .url("${baseUrl.trimEnd('/')}/youtubei/v1/search?prettyPrint=false")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .header("Content-Type", "application/json")
                .header("Origin", DEFAULT_BASE_URL)
                .header("Referer", "$DEFAULT_BASE_URL/")
                .header("User-Agent", HttpConfig.USER_AGENT)
                .header("X-YouTube-Client-Name", WEB_REMIX_CLIENT_ID)
                .header("X-YouTube-Client-Version", CLIENT_VERSION)
                .build()

        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return SearchCallResult.Error
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) {
                    return SearchCallResult.Ok(null)
                }
                SearchCallResult.Ok(extractBestVideoId(body, json))
            }
        } catch (_: IOException) {
            SearchCallResult.Error
        } catch (_: Exception) {
            SearchCallResult.Error
        }
    }

    private sealed interface SearchCallResult {
        data class Ok(val videoId: String?) : SearchCallResult

        data object Error : SearchCallResult
    }

    private data class Candidate(val videoId: String, val priority: Int)

    companion object {
        const val DEFAULT_BASE_URL = "https://music.youtube.com"
        const val CLIENT_NAME = "WEB_REMIX"
        const val CLIENT_VERSION = "1.20250101.01.00"
        const val SONGS_FILTER_PARAMS = "EgWKAQIIAWoMEAMQBBAJEAoQBRAV"

        private const val WEB_REMIX_CLIENT_ID = "67"
        private const val MUSIC_VIDEO_TYPE_ATV = "MUSIC_VIDEO_TYPE_ATV"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val VIDEO_ID_REGEX = Regex("""^[A-Za-z0-9_-]{6,}$""")

        fun buildWatchUrl(videoId: String): String {
            val encodedId = URLEncoder.encode(videoId, Charsets.UTF_8.name())
            return "$DEFAULT_BASE_URL/watch?v=$encodedId"
        }

        fun buildSearchUrl(query: String): String {
            val encodedQuery = URLEncoder.encode(query.trim(), Charsets.UTF_8.name())
            return "$DEFAULT_BASE_URL/search?q=$encodedQuery"
        }

        internal fun extractBestVideoId(
            responseBody: String,
            json: Json = HttpConfig.json,
        ): String? {
            val root =
                runCatching { json.parseToJsonElement(responseBody).jsonObject }.getOrNull()
                    ?: return null

            val sectionContents =
                root
                    .obj("contents")
                    ?.obj("tabbedSearchResultsRenderer")
                    ?.arr("tabs")
                    ?.firstNotNullOfOrNull { tab ->
                        tab.asObj()
                            ?.obj("tabRenderer")
                            ?.obj("content")
                            ?.obj("sectionListRenderer")
                            ?.arr("contents")
                    } ?: return null

            val candidates = mutableListOf<Candidate>()

            for (sectionElement in sectionContents) {
                val section = sectionElement.asObj() ?: continue
                section.obj("musicCardShelfRenderer")?.let { card ->
                    collectCardShelfCandidates(card, candidates)
                }
                section.obj("musicShelfRenderer")?.let { shelf ->
                    collectMusicShelfCandidates(shelf, candidates)
                }
            }

            return candidates.maxByOrNull { it.priority }?.videoId
        }

        private fun collectCardShelfCandidates(card: JsonObject, out: MutableList<Candidate>) {
            card.obj("onTap")?.obj("watchEndpoint")?.let { endpoint ->
                addEndpointCandidate(endpoint, isPreferredSection = true, out = out)
            }

            card.obj("title")?.arr("runs")?.forEach { run ->
                run.asObj()?.obj("navigationEndpoint")?.obj("watchEndpoint")?.let { endpoint ->
                    addEndpointCandidate(endpoint, isPreferredSection = true, out = out)
                }
            }

            card.arr("buttons")?.forEach { button ->
                button.asObj()?.obj("buttonRenderer")?.obj("command")?.obj("watchEndpoint")?.let {
                    endpoint ->
                    addEndpointCandidate(endpoint, isPreferredSection = true, out = out)
                }
            }

            card.arr("contents")?.forEach { item ->
                item.asObj()?.obj("musicResponsiveListItemRenderer")?.let { renderer ->
                    collectListItemCandidates(renderer, isPreferredSection = true, out = out)
                }
            }
        }

        private fun collectMusicShelfCandidates(shelf: JsonObject, out: MutableList<Candidate>) {
            val shelfTitle =
                shelf
                    .obj("title")
                    ?.arr("runs")
                    ?.joinToString("") { it.asObj()?.str("text").orEmpty() }
                    ?.trim()
                    .orEmpty()
            val isSongsShelf = shelfTitle.equals("Songs", ignoreCase = true)

            shelf.arr("contents")?.forEach { item ->
                item.asObj()?.obj("musicResponsiveListItemRenderer")?.let { renderer ->
                    collectListItemCandidates(
                        renderer = renderer,
                        isPreferredSection = isSongsShelf,
                        out = out,
                    )
                }
            }
        }

        private fun collectListItemCandidates(
            renderer: JsonObject,
            isPreferredSection: Boolean,
            out: MutableList<Candidate>,
        ) {
            val overlayEndpoint =
                renderer
                    .obj("overlay")
                    ?.obj("musicItemThumbnailOverlayRenderer")
                    ?.obj("content")
                    ?.obj("musicPlayButtonRenderer")
                    ?.obj("playNavigationEndpoint")
                    ?.obj("watchEndpoint")

            if (overlayEndpoint != null) {
                addEndpointCandidate(overlayEndpoint, isPreferredSection, out)
            }

            renderer.arr("flexColumns")?.forEach { column ->
                column
                    .asObj()
                    ?.obj("musicResponsiveListItemFlexColumnRenderer")
                    ?.obj("text")
                    ?.arr("runs")
                    ?.forEach { run ->
                        run.asObj()?.obj("navigationEndpoint")?.obj("watchEndpoint")?.let { endpoint
                            ->
                            addEndpointCandidate(endpoint, isPreferredSection, out)
                        }
                    }
            }

            renderer.obj("playlistItemData")?.str("videoId")?.let { videoId ->
                if (VIDEO_ID_REGEX.matches(videoId)) {
                    val priority = if (isPreferredSection) 20 else 10
                    out.add(Candidate(videoId = videoId, priority = priority))
                }
            }
        }

        private fun addEndpointCandidate(
            watchEndpoint: JsonObject,
            isPreferredSection: Boolean,
            out: MutableList<Candidate>,
        ) {
            val videoId = watchEndpoint.str("videoId") ?: return
            if (!VIDEO_ID_REGEX.matches(videoId)) {
                return
            }

            val videoType =
                watchEndpoint
                    .obj("watchEndpointMusicSupportedConfigs")
                    ?.obj("watchEndpointMusicConfig")
                    ?.str("musicVideoType")

            val isOfficialSong = videoType == MUSIC_VIDEO_TYPE_ATV
            // Rank official album audio tracks inside a card/Songs shelf highest so guessing games
            // start immediately on the track instead of a long music-video intro.
            val priority =
                when {
                    isOfficialSong && isPreferredSection -> 40
                    isOfficialSong -> 35
                    isPreferredSection -> 25
                    else -> 15
                }
            out.add(Candidate(videoId = videoId, priority = priority))
        }

        private fun JsonElement.asObj(): JsonObject? = this as? JsonObject

        private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

        private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray

        private fun JsonObject.str(key: String): String? =
            runCatching { this[key]?.jsonPrimitive?.content }.getOrNull()
    }
}
