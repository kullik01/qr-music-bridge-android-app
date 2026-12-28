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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyUrlParserTest {

    @Test
    fun parseTrack_directHttpsUrl_extractsCanonicalTrack() {
        val track =
            SpotifyUrlParser.parseTrack("https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC")
        assertNotNull(track)
        assertEquals("4uLU6hMCjMI75M1A2tKUQC", track?.id)
        assertEquals("https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC", track?.canonicalUrl)
    }

    @Test
    fun parseTrack_urlWithQueryParamsAndFragment_stripsExtras() {
        val track =
            SpotifyUrlParser.parseTrack(
                "  https://open.spotify.com/track/7tFiyTwD0nx5a1eklYtX2J?si=abc123&nd=1#section  "
            )
        assertEquals("7tFiyTwD0nx5a1eklYtX2J", track?.id)
        assertEquals("https://open.spotify.com/track/7tFiyTwD0nx5a1eklYtX2J", track?.canonicalUrl)
    }

    @Test
    fun parseTrack_localizedIntlPath_extractsTrackId() {
        val track =
            SpotifyUrlParser.parseTrack(
                "https://open.spotify.com/intl-de/track/2takcwOaAZWiXQijPHIx7B?si=xyz"
            )
        assertEquals("2takcwOaAZWiXQijPHIx7B", track?.id)
    }

    @Test
    fun parseTrack_localizedRegionPath_extractsTrackId() {
        val track =
            SpotifyUrlParser.parseTrack(
                "https://open.spotify.com/intl-pt-br/track/3n3Ppam7vgaVa1iaRUc9Lp"
            )
        assertEquals("3n3Ppam7vgaVa1iaRUc9Lp", track?.id)
    }

    @Test
    fun parseTrack_playSpotifySubdomain_extractsTrackId() {
        val track =
            SpotifyUrlParser.parseTrack("http://play.spotify.com/track/0VjIjW4GlUZAMYd2vXMi3b")
        assertEquals("0VjIjW4GlUZAMYd2vXMi3b", track?.id)
    }

    @Test
    fun parseTrack_schemeLessSpotifyTrackUrl_extractsTrackId() {
        val track = SpotifyUrlParser.parseTrack("open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC")
        assertEquals("4uLU6hMCjMI75M1A2tKUQC", track?.id)
        assertEquals("https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC", track?.canonicalUrl)
    }

    @Test
    fun parseTrack_spotifyTrackUri_extractsTrackId() {
        val track = SpotifyUrlParser.parseTrack("spotify:track:6habFhsOp2NvshLv26DqMb")
        assertEquals("6habFhsOp2NvshLv26DqMb", track?.id)
        assertEquals("https://open.spotify.com/track/6habFhsOp2NvshLv26DqMb", track?.canonicalUrl)
    }

    @Test
    fun parseTrack_spotifyTrackUriWithQuery_stripsQuery() {
        val track = SpotifyUrlParser.parseTrack("spotify:track:6habFhsOp2NvshLv26DqMb?si=987")
        assertEquals("6habFhsOp2NvshLv26DqMb", track?.id)
    }

    @Test
    fun parseTrack_nonTrackSpotifyUrls_returnsNull() {
        val rejectedUrls =
            listOf(
                "https://open.spotify.com/album/1ATL5GLyefJaxhQzSPVrLX",
                "https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M",
                "https://open.spotify.com/artist/1dfeR4HaWDbWqFHLkxsg1d",
                "https://open.spotify.com/episode/512ojhOuo1ktJprKbVcKyQ",
                "spotify:album:1ATL5GLyefJaxhQzSPVrLX",
            )
        rejectedUrls.forEach { url -> assertNull(SpotifyUrlParser.parseTrack(url)) }
    }

    @Test
    fun parseTrack_arbitraryTextAndOtherSites_returnsNull() {
        assertNull(SpotifyUrlParser.parseTrack(""))
        assertNull(SpotifyUrlParser.parseTrack("hello world"))
        assertNull(SpotifyUrlParser.parseTrack("https://example.com/track/4uLU6hMCjMI75M1A2tKUQC"))
        assertNull(SpotifyUrlParser.parseTrack("https://open.spotify.com/track/bad-id!"))
    }

    @Test
    fun isHttpUrl_distinguishesHttpUrlsFromText() {
        assertTrue(SpotifyUrlParser.isHttpUrl("http://www.hitstergame.com/de/00268"))
        assertTrue(SpotifyUrlParser.isHttpUrl("https://bit.ly/abc123"))
        assertFalse(SpotifyUrlParser.isHttpUrl("spotify:track:6habFhsOp2NvshLv26DqMb"))
        assertFalse(SpotifyUrlParser.isHttpUrl("not a url"))
    }

    @Test
    fun extractSharedPayload_sentenceWithSpotifyUrl_extractsCleanUrl() {
        val shared =
            "Here's a song for you… https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC?si=abc123"
        assertEquals(
            "https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC?si=abc123",
            SpotifyUrlParser.extractSharedPayload(shared),
        )
    }

    @Test
    fun extractSharedPayload_urlWithTrailingPunctuation_stripsTrailingPunctuation() {
        assertEquals(
            "https://spotify.link/AbCdEf123",
            SpotifyUrlParser.extractSharedPayload("Listen here (https://spotify.link/AbCdEf123)."),
        )
    }

    @Test
    fun extractSharedPayload_spotifyTrackUriInText_extractsUri() {
        assertEquals(
            "spotify:track:6habFhsOp2NvshLv26DqMb",
            SpotifyUrlParser.extractSharedPayload("Play spotify:track:6habFhsOp2NvshLv26DqMb now"),
        )
    }

    @Test
    fun extractSharedPayload_plainTextWithoutLink_returnsNull() {
        assertNull(SpotifyUrlParser.extractSharedPayload(""))
        assertNull(SpotifyUrlParser.extractSharedPayload("Just some plain shared text"))
    }
}
