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

import com.qrmusicbridge.domain.model.HitsterCard
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HitsterCatalogTest {

    private val sampleTsv =
        listOf(
                "de\taaaa0002\t268\t5ZULALImTm80tzUbYQYM9d\tq0hyYWKXF0Q\t" +
                    "Dance Monkey\tTones And I\t2019",
                "de/aaaa0015\taaaa0015\t3\t0ikz6tENMONtK6qGkOrU3c\tc5DGcQoBC9k\t" +
                    "Wake Me Up Before You Go-Go\tWham!\t1984",
                "global/aaaa0054\taaaa0054\t1\t4qjrCkcVbsYlitCqbBkeKe\tYRSmToaXySU\t" +
                    "Colors Of The Wind\tVanessa Williams\t1995",
                "nordics\t\t42\t\tdQw4w9WgXcQ\tNever Gonna Give You Up\tRick Astley",
                "us/aaab0001\taaab0001\t10\t0KMGxYKeUzK9wc5DZCt3HT\t\t\t\t",
            )
            .joinToString("\n", postfix = "\n")

    @Test
    fun findCard_baseEditionAndSkuPrinting_resolvesBothPathsAndCachesEdition() = runTest {
        var openCount = 0
        val gzBytes = gzipBytes(sampleTsv)
        val catalog =
            GzipTsvHitsterCatalog(
                openStream = {
                    openCount++
                    gzBytes.inputStream()
                }
            )

        val baseMatch = catalog.findCard(HitsterCard(country = "de", sku = null, cardNumber = 268))
        assertNotNull(baseMatch)
        assertEquals("Dance Monkey", baseMatch?.title)
        assertEquals("Tones And I", baseMatch?.artist)
        assertEquals("q0hyYWKXF0Q", baseMatch?.youtubeVideoId)
        assertEquals("5ZULALImTm80tzUbYQYM9d", baseMatch?.spotifyTrackId)
        assertEquals(2019, baseMatch?.releaseYear)
        assertEquals(1, openCount)

        // Second lookup on the same cached edition or its original SKU does not reopen the stream.
        val skuMatch =
            catalog.findCard(HitsterCard(country = "de", sku = "aaaa0002", cardNumber = 268))
        assertEquals("Dance Monkey", skuMatch?.title)
        assertEquals(1, openCount)
    }

    @Test
    fun findCard_crossCountrySkuAndRegionalBaseFallback_resolvesExpectedTrack() = runTest {
        val gzBytes = gzipBytes(sampleTsv)
        val catalog = GzipTsvHitsterCatalog(openStream = { gzBytes.inputStream() })

        // Global SKU scanned from an English/German URL prefix still matches by globally unique
        // SKU.
        val platinum =
            catalog.findCard(HitsterCard(country = "gb", sku = "aaaa0054", cardNumber = 1))
        assertEquals("Colors Of The Wind", platinum?.title)
        assertEquals("Vanessa Williams", platinum?.artist)

        // Austrian or Swedish base cards fall back to German / Nordics base editions respectively.
        val austriaFallback =
            catalog.findCard(HitsterCard(country = "at", sku = null, cardNumber = 268))
        assertEquals("Dance Monkey", austriaFallback?.title)

        val swedenFallback =
            catalog.findCard(HitsterCard(country = "se", sku = null, cardNumber = 42))
        assertEquals("Never Gonna Give You Up", swedenFallback?.title)
        // Legacy 7-column TSV row without a release year remains valid with null year.
        assertNull(swedenFallback?.releaseYear)
    }

    @Test
    fun findCard_spotifyOnlyEntryAndUnknownCard_handlesNullFieldsAndMissesCleanly() = runTest {
        val gzBytes = gzipBytes(sampleTsv)
        val catalog = GzipTsvHitsterCatalog(openStream = { gzBytes.inputStream() })

        val spotifyOnly =
            catalog.findCard(HitsterCard(country = "us", sku = "aaab0001", cardNumber = 10))
        assertNotNull(spotifyOnly)
        assertEquals("0KMGxYKeUzK9wc5DZCt3HT", spotifyOnly?.spotifyTrackId)
        assertNull(spotifyOnly?.title)
        assertNull(spotifyOnly?.youtubeVideoId)

        val missing =
            catalog.findCard(HitsterCard(country = "de", sku = "aaaa9999", cardNumber = 999))
        assertNull(missing)
    }

    @Test
    fun bundledAssetCatalog_resolvesRealGermanUkAndExpansionCards() = runTest {
        val assetFile =
            listOf(
                    File("src/main/assets/hitster_catalog.dat"),
                    File("app/src/main/assets/hitster_catalog.dat"),
                )
                .firstOrNull { it.isFile }
        assertNotNull("Expected bundled hitster_catalog.dat asset to exist", assetFile)

        val catalog = GzipTsvHitsterCatalog(openStream = { assetFile!!.inputStream() })

        val deOriginal = catalog.findCard(HitsterCard(country = "de", sku = null, cardNumber = 268))
        assertEquals("Dance Monkey", deOriginal?.title)
        assertEquals(2019, deOriginal?.releaseYear)
        assertTrue(!deOriginal?.youtubeVideoId.isNullOrBlank())

        val deGuiltyPleasures =
            catalog.findCard(HitsterCard(country = "de", sku = "aaaa0015", cardNumber = 3))
        assertEquals("Wake Me Up Before You Go-Go", deGuiltyPleasures?.title)
        assertEquals("Wham!", deGuiltyPleasures?.artist)
        assertEquals(1984, deGuiltyPleasures?.releaseYear)

        val ukOriginal = catalog.findCard(HitsterCard(country = "gb", sku = null, cardNumber = 1))
        assertEquals("If You Leave Me Now", ukOriginal?.title)
        assertEquals("Chicago", ukOriginal?.artist)
        assertEquals(1976, ukOriginal?.releaseYear)
    }

    private fun gzipBytes(content: String): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).bufferedWriter(Charsets.UTF_8).use { writer -> writer.write(content) }
        return out.toByteArray()
    }
}
