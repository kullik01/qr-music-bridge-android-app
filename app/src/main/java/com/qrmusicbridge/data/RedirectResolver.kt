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
import com.qrmusicbridge.domain.parser.SpotifyUrlParser
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Resolves shortened or game-hosted HTTP URLs to a canonical Spotify track identifier. */
interface RedirectResolver {
    suspend fun resolveToSpotifyTrack(url: String): SpotifyTrack?
}

/**
 * Follows HTTP redirect hops manually so custom `spotify:track:` locations are caught safely.
 *
 * OkHttp's built-in redirect follower rejects non-HTTP schemes and hides intermediate `Location`
 * headers, so disabling auto-redirects lets us inspect each hop, break redirect loops via
 * [visited], and stop immediately as soon as a Spotify track ID is discovered.
 */
class OkHttpRedirectResolver(
    client: OkHttpClient,
    private val maxRedirects: Int = DEFAULT_MAX_REDIRECTS,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : RedirectResolver {

    private val noRedirectClient: OkHttpClient =
        client.newBuilder().followRedirects(false).followSslRedirects(false).build()

    override suspend fun resolveToSpotifyTrack(url: String): SpotifyTrack? =
        withContext(ioDispatcher) {
            var currentUrl = url.trim()
            val visited = mutableSetOf<String>()

            repeat(maxRedirects + 1) {
                // Stop immediately if the current URL already names a Spotify track.
                SpotifyUrlParser.parseTrack(currentUrl)?.let {
                    return@withContext it
                }

                // Guard against non-HTTP schemes and cyclic redirect chains.
                if (!SpotifyUrlParser.isHttpUrl(currentUrl) || !visited.add(currentUrl)) {
                    return@withContext null
                }

                val request =
                    Request.Builder()
                        .url(currentUrl)
                        .get()
                        .header("User-Agent", HttpConfig.USER_AGENT)
                        .build()

                noRedirectClient.newCall(request).execute().use { response ->
                    val finalRequestUrl = response.request.url.toString()
                    SpotifyUrlParser.parseTrack(finalRequestUrl)?.let {
                        return@withContext it
                    }

                    if (response.code in 300..399) {
                        val location = response.header("Location")?.trim()
                        if (location.isNullOrEmpty()) {
                            return@withContext null
                        }

                        // Catch custom schemes (e.g. spotify:track:...) before OkHttp resolves.
                        SpotifyUrlParser.parseTrack(location)?.let {
                            return@withContext it
                        }

                        val resolvedNext =
                            response.request.url.resolve(location) ?: return@withContext null
                        currentUrl = resolvedNext.toString()
                    } else if (response.isSuccessful) {
                        return@withContext SpotifyUrlParser.parseTrack(finalRequestUrl)
                    } else {
                        return@withContext null
                    }
                }
            }

            null
        }

    companion object {
        const val DEFAULT_MAX_REDIRECTS = 10
    }
}
