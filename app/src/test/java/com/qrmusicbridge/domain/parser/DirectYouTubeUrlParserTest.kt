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
import org.junit.Assert.assertNull
import org.junit.Test

class DirectYouTubeUrlParserTest {

    @Test
    fun parseVideoId_youtubeMusicAndWebWatchUrls_extractsElevenCharVideoId() {
        assertEquals(
            "dQw4w9WgXcQ",
            DirectYouTubeUrlParser.parseVideoId("https://music.youtube.com/watch?v=dQw4w9WgXcQ"),
        )
        assertEquals(
            "dQw4w9WgXcQ",
            DirectYouTubeUrlParser.parseVideoId(
                "https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=RD123"
            ),
        )
        assertEquals(
            "dQw4w9WgXcQ",
            DirectYouTubeUrlParser.parseVideoId("https://m.youtube.com/watch?v=dQw4w9WgXcQ"),
        )
    }

    @Test
    fun parseVideoId_shortLinksShortsEmbedAndRockster_extractsVideoId() {
        assertEquals(
            "FTQbiNvZqaY",
            DirectYouTubeUrlParser.parseVideoId("https://youtu.be/FTQbiNvZqaY?si=abc"),
        )
        assertEquals(
            "FTQbiNvZqaY",
            DirectYouTubeUrlParser.parseVideoId("https://youtube.com/shorts/FTQbiNvZqaY"),
        )
        assertEquals(
            "1bP-fFxAMOI",
            DirectYouTubeUrlParser.parseVideoId(
                "https://rockster.brettspiel.digital/?yt=1bP-fFxAMOI"
            ),
        )
    }

    @Test
    fun parseVideoId_schemeLessYouTubeLinks_extractsVideoId() {
        assertEquals("dQw4w9WgXcQ", DirectYouTubeUrlParser.parseVideoId("youtu.be/dQw4w9WgXcQ"))
        assertEquals(
            "dQw4w9WgXcQ",
            DirectYouTubeUrlParser.parseVideoId("music.youtube.com/watch?v=dQw4w9WgXcQ"),
        )
    }

    @Test
    fun parseVideoId_invalidOrNonYouTubeUrls_returnsNull() {
        val rejected =
            listOf(
                "",
                "https://www.youtube.com/playlist?list=PL123456",
                "https://youtu.be/short",
                "https://example.com/watch?v=dQw4w9WgXcQ",
                "https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC",
            )
        rejected.forEach { input ->
            assertNull("Expected null for: $input", DirectYouTubeUrlParser.parseVideoId(input))
        }
    }
}
