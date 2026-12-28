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
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class SpotifyMetadataClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpSpotifyMetadataClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val baseUrl = server.url("").toString().trimEnd('/')
        client =
            OkHttpSpotifyMetadataClient(
                client = OkHttpClient(),
                oEmbedBaseUrl = baseUrl,
                pageBaseUrl = baseUrl,
            )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun parseOpenGraphMetadata_standardSpotifyMetaTags_extractsTitleAndArtist() {
        val html =
            """
            <html><head>
              <meta property="og:title" content="Bohemian Rhapsody" />
              <meta property="og:description" content="Queen · Song · 1975" />
            </head></html>
            """
                .trimIndent()

        val metadata = OkHttpSpotifyMetadataClient.parseOpenGraphMetadata(html)

        assertEquals("Bohemian Rhapsody", metadata?.title)
        assertEquals("Queen", metadata?.artist)
        assertEquals(1975, metadata?.releaseYear)
        assertEquals("Bohemian Rhapsody Queen", metadata?.toSearchQuery())
    }

    @Test
    fun parseOpenGraphMetadata_listenToPrefixAndHtmlEntities_parsesCleanly() {
        val description =
            "Listen to Rock &amp; Roll on Spotify. Guns N&#39; Roses &#183; Song &#183; 1987."
        val html =
            """
            <html><head>
              <meta content="Rock &amp; Roll" property="og:title">
              <meta content='$description' property='og:description'>
            </head></html>
            """
                .trimIndent()

        val metadata = OkHttpSpotifyMetadataClient.parseOpenGraphMetadata(html)

        assertEquals("Rock & Roll", metadata?.title)
        assertEquals("Guns N' Roses", metadata?.artist)
    }

    @Test
    fun parseOpenGraphMetadata_prefersMusicMusicianDescriptionWhenPresent() {
        val html =
            """
            <html><head>
              <meta property="og:title" content="Blinding Lights" />
              <meta property="music:musician_description" content="The Weeknd" />
              <meta property="og:description" content="Song · 2019" />
            </head></html>
            """
                .trimIndent()

        val metadata = OkHttpSpotifyMetadataClient.parseOpenGraphMetadata(html)

        assertEquals("Blinding Lights", metadata?.title)
        assertEquals("The Weeknd", metadata?.artist)
    }

    @Test
    fun fetchMetadata_openGraphHasTitleAndArtist_skipsOEmbed() = runTest {
        val body =
            """
            <meta property="og:title" content="Take On Me">
            <meta property="og:description" content="a-ha · Song · 1985">
            """
                .trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(body))

        val metadata = client.fetchMetadata(SpotifyTrack("2WfaOiMkCvy7F5fcp2zZ8L"))

        assertEquals("Take On Me", metadata?.title)
        assertEquals("a-ha", metadata?.artist)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun fetchMetadata_pageFails_fallsBackToOEmbedJson() = runTest {
        val oEmbedJson = """{"title":"Billie Jean","author_name":"Michael Jackson","type":"rich"}"""
        server.enqueue(MockResponse().setResponseCode(403))
        server.enqueue(MockResponse().setResponseCode(200).setBody(oEmbedJson))

        val metadata = client.fetchMetadata(SpotifyTrack("5ChkMS8OtdzJeqyybCc9R5"))

        assertEquals("Billie Jean", metadata?.title)
        assertEquals("Michael Jackson", metadata?.artist)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun fetchMetadata_pageMissingArtist_enrichesArtistFromOEmbed() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""<meta property="og:title" content="Dreams">""")
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"title":"Dreams","author_name":"Fleetwood Mac"}""")
        )

        val metadata = client.fetchMetadata(SpotifyTrack("0ofHAoxe9vBkTCp2UQIavz"))

        assertEquals("Dreams", metadata?.title)
        assertEquals("Fleetwood Mac", metadata?.artist)
        assertNull(metadata?.releaseYear)
    }

    @Test
    fun fetchMetadata_bothFail_returnsNull() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))
        server.enqueue(MockResponse().setResponseCode(404))

        val metadata = client.fetchMetadata(SpotifyTrack("0ofHAoxe9vBkTCp2UQIavz"))

        assertNull(metadata)
    }
}
