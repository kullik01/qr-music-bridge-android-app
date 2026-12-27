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

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class OkHttpRedirectResolverTest {

    private lateinit var server: MockWebServer
    private lateinit var resolver: OkHttpRedirectResolver

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        resolver = OkHttpRedirectResolver(client = OkHttpClient(), maxRedirects = 5)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun resolveToSpotifyTrack_singleHopToHttpsSpotifyTrack_returnsTrack() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .addHeader(
                    "Location",
                    "https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC?si=game",
                )
        )

        val track = resolver.resolveToSpotifyTrack(server.url("/de/00268").toString())

        assertEquals("4uLU6hMCjMI75M1A2tKUQC", track?.id)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun resolveToSpotifyTrack_multiHopWithRelativeLocation_followsChain() = runTest {
        server.enqueue(MockResponse().setResponseCode(301).addHeader("Location", "/step-two"))
        server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "/intl-en/final"))
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .addHeader(
                    "Location",
                    "https://open.spotify.com/intl-en/track/7tFiyTwD0nx5a1eklYtX2J",
                )
        )

        val track = resolver.resolveToSpotifyTrack(server.url("/hitster/001").toString())

        assertEquals("7tFiyTwD0nx5a1eklYtX2J", track?.id)
        assertEquals(3, server.requestCount)
    }

    @Test
    fun resolveToSpotifyTrack_redirectToSpotifyUriScheme_stopsImmediately() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .addHeader("Location", "spotify:track:6habFhsOp2NvshLv26DqMb")
        )

        val track = resolver.resolveToSpotifyTrack(server.url("/card/42").toString())

        assertEquals("6habFhsOp2NvshLv26DqMb", track?.id)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun resolveToSpotifyTrack_redirectLoop_returnsNull() = runTest {
        repeat(10) {
            server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "/loop"))
        }

        val track = resolver.resolveToSpotifyTrack(server.url("/loop").toString())

        assertNull(track)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun resolveToSpotifyTrack_exceedsMaxRedirects_returnsNull() = runTest {
        for (i in 1..8) {
            server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "/hop-$i"))
        }

        val track = resolver.resolveToSpotifyTrack(server.url("/start").toString())

        assertNull(track)
    }

    @Test
    fun resolveToSpotifyTrack_nonSpotifyFinalPage_returnsNull() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .addHeader("Location", server.url("/landing").toString())
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody("<html><body>Not a track</body></html>")
        )

        val track = resolver.resolveToSpotifyTrack(server.url("/short").toString())

        assertNull(track)
    }
}
