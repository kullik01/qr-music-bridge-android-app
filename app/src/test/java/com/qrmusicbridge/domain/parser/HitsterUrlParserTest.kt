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

import com.qrmusicbridge.domain.model.HitsterCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HitsterUrlParserTest {

    @Test
    fun parseCard_germanOriginalHttpUrl_extractsCountryAndIntCardNumber() {
        val card = HitsterUrlParser.parseCard("http://www.hitstergame.com/de/00268")

        assertEquals(HitsterCard(country = "de", sku = null, cardNumber = 268), card)
    }

    @Test
    fun parseCard_expansionSkuUrlWithHttpsAndQuery_extractsCountrySkuAndCard() {
        val card =
            HitsterUrlParser.parseCard("  https://hitstergame.com/de/AAAA0015/00003/?utm=qr#top ")

        assertEquals(HitsterCard(country = "de", sku = "aaaa0015", cardNumber = 3), card)
    }

    @Test
    fun parseCard_skuOnlyTwoSegmentPath_extractsNullCountryAndSku() {
        val card = HitsterUrlParser.parseCard("https://www.hitstergame.com/aaaa0054/00012")

        assertEquals(HitsterCard(country = null, sku = "aaaa0054", cardNumber = 12), card)
    }

    @Test
    fun parseCard_localeAndUkAliases_normalizeToCanonicalCountryCodes() {
        assertEquals(
            HitsterCard(country = "de", sku = null, cardNumber = 42),
            HitsterUrlParser.parseCard("https://www.hitstergame.com/de-de/00042"),
        )
        assertEquals(
            HitsterCard(country = "ch", sku = null, cardNumber = 19),
            HitsterUrlParser.parseCard("https://www.hitstergame.com/de-ch/00019"),
        )
        assertEquals(
            HitsterCard(country = "gb", sku = null, cardNumber = 101),
            HitsterUrlParser.parseCard("http://www.hitstergame.com/en/00101"),
        )
        assertEquals(
            HitsterCard(country = "gb", sku = null, cardNumber = 101),
            HitsterUrlParser.parseCard("http://www.hitstergame.com/uk/00101"),
        )
        assertEquals(
            HitsterCard(country = "us", sku = null, cardNumber = 7),
            HitsterUrlParser.parseCard("https://www.hitstergame.com/en-us/00007"),
        )
    }

    @Test
    fun parseCard_schemeLessPhysicalCardUrls_extractsCardDetails() {
        assertEquals(
            HitsterCard(country = "de", sku = null, cardNumber = 268),
            HitsterUrlParser.parseCard("www.hitstergame.com/de/00268"),
        )
        assertEquals(
            HitsterCard(country = "de", sku = "aaaa0015", cardNumber = 3),
            HitsterUrlParser.parseCard("www.hitstergame.com/de/aaaa0015/00003"),
        )
        assertEquals(
            HitsterCard(country = "de", sku = null, cardNumber = 1),
            HitsterUrlParser.parseCard("hitstergame.com/de/00001"),
        )
        assertEquals(
            HitsterCard(country = "de", sku = null, cardNumber = 268),
            HitsterUrlParser.parseCard("WWW.HITSTERGAME.COM/DE/00268"),
        )
    }

    @Test
    fun parseCard_hyphenatedCountryAndSkuSegments_extractsBoth() {
        assertEquals(
            HitsterCard(country = "de", sku = "aaaa0012", cardNumber = 237),
            HitsterUrlParser.parseCard("www.hitstergame.com/de-aaaa0012/00237"),
        )
        assertEquals(
            HitsterCard(country = "de", sku = "aaaa0012", cardNumber = 237),
            HitsterUrlParser.parseCard("https://www.hitstergame.com/de-aaaa0012/237"),
        )
    }

    @Test
    fun parseCard_hitsterNordicsDomain_defaultsMissingCountryToNordics() {
        assertEquals(
            HitsterCard(country = "nordics", sku = null, cardNumber = 55),
            HitsterUrlParser.parseCard("http://www.hitsternordics.com/00055"),
        )
        assertEquals(
            HitsterCard(country = "se", sku = "aaaa0043", cardNumber = 12),
            HitsterUrlParser.parseCard("https://hitsternordics.com/se/aaaa0043/00012"),
        )
        assertEquals(
            HitsterCard(country = "nordics", sku = null, cardNumber = 42),
            HitsterUrlParser.parseCard("app.hitsternordics.com/resources/songs/00042"),
        )
        assertEquals(
            HitsterCard(country = "nordics", sku = null, cardNumber = 42),
            HitsterUrlParser.parseCard("https://app.hitsternordics.com/resources/songs/42"),
        )
    }

    @Test
    fun parseCard_nonHitsterOrMarketingPages_returnsNull() {
        val rejected =
            listOf(
                "",
                "just plain text",
                "https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC",
                "https://www.hitstergame.com/",
                "https://www.hitstergame.com/de-de/",
                "https://www.hitstergame.com/de/00000",
                "https://www.hitstergame.com/de/aaaa0015/notanumber",
                "https://evilhitstergame.com/de/00268",
            )
        rejected.forEach { input ->
            assertNull("Expected null for: $input", HitsterUrlParser.parseCard(input))
        }
    }

    @Test
    fun normalizeManualInput_shorthandHitsterCodes_expandsToCanonicalUrls() {
        assertEquals(
            "https://www.hitstergame.com/de/268",
            HitsterUrlParser.normalizeManualInput("de 268"),
        )
        assertEquals(
            "https://www.hitstergame.com/de/268",
            HitsterUrlParser.normalizeManualInput("de #268"),
        )
        assertEquals(
            "https://www.hitstergame.com/de/268",
            HitsterUrlParser.normalizeManualInput("de/268"),
        )
        assertEquals(
            "https://www.hitstergame.com/de/aaaa0015/3",
            HitsterUrlParser.normalizeManualInput("de/aaaa0015 3"),
        )
        assertEquals(
            "https://www.hitstergame.com/de/aaaa0015/3",
            HitsterUrlParser.normalizeManualInput("de aaaa0015 3"),
        )
        assertEquals(
            "https://www.hitstergame.com/aaaa0015/3",
            HitsterUrlParser.normalizeManualInput("aaaa0015 #3"),
        )
    }

    @Test
    fun normalizeManualInput_fullLinks_returnsTrimmedLinkUnchanged() {
        assertEquals(
            "https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC",
            HitsterUrlParser.normalizeManualInput(
                "  https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC  "
            ),
        )
        assertEquals(
            "youtu.be/dQw4w9WgXcQ",
            HitsterUrlParser.normalizeManualInput("  youtu.be/dQw4w9WgXcQ "),
        )
    }
}
