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
import com.qrmusicbridge.domain.model.HitsterCatalogEntry
import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Looks up physical Hitster cards by edition, SKU, and card number. */
interface HitsterCatalog {
    suspend fun findCard(card: HitsterCard): HitsterCatalogEntry?
}

/** No-op catalog default used by pure unit tests that do not supply Hitster fixtures. */
object EmptyHitsterCatalog : HitsterCatalog {
    override suspend fun findCard(card: HitsterCard): HitsterCatalogEntry? = null
}

/**
 * Lazy streaming reader for the bundled gzipped TSV Hitster catalog (`hitster_catalog.dat`).
 *
 * Each TSV row contains 7 or 8 tab-separated fields:
 * `edition_key\tsku\tcard_number\tspotify_track_id\tyoutube_video_id\ttitle\tartist` plus an
 * optional `release_year` column.
 *
 * Editions and SKUs are loaded on demand and cached in memory so scanning a deck only decompresses
 * the asset once per edition rather than holding all 48,000+ cards in RAM at app startup.
 */
class GzipTsvHitsterCatalog(
    private val openStream: () -> InputStream,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : HitsterCatalog {

    private val lock = Mutex()
    private val editionCache = mutableMapOf<String, MutableMap<Int, HitsterCatalogEntry>>()
    private val skuCache = mutableMapOf<String, MutableMap<Int, HitsterCatalogEntry>>()

    // Tracks keys already scanned so missing cards do not trigger repeated full-file scans.
    private val loadedEditions = mutableSetOf<String>()
    private val loadedSkus = mutableSetOf<String>()

    override suspend fun findCard(card: HitsterCard): HitsterCatalogEntry? =
        lock.withLock {
            if (card.sku != null) {
                val exactEditionKey = card.country?.let { "${it}/${card.sku}" }
                if (exactEditionKey != null) {
                    editionCache[exactEditionKey]?.get(card.cardNumber)?.let {
                        return@withLock it
                    }
                    // If this SKU was already loaded from the matching base country edition (e.g.
                    // `de` carrying SKU `aaaa0002`), reuse it without reopening the gzip stream.
                    if (card.sku in loadedSkus) {
                        val cachedSkuEntry = skuCache[card.sku]?.get(card.cardNumber)
                        if (cachedSkuEntry != null && cachedSkuEntry.editionKey == card.country) {
                            return@withLock cachedSkuEntry
                        }
                    }
                    ensureLoaded(editions = setOf(exactEditionKey), skus = setOf(card.sku))
                    editionCache[exactEditionKey]?.get(card.cardNumber)?.let {
                        return@withLock it
                    }
                } else {
                    ensureLoaded(editions = emptySet(), skus = setOf(card.sku))
                }
                return@withLock skuCache[card.sku]?.get(card.cardNumber)
            }

            val country = card.country ?: return@withLock null
            val candidateEditions = buildList {
                add(country)
                REGIONAL_BASE_FALLBACKS[country]?.let { addAll(it) }
            }
            ensureLoaded(editions = candidateEditions.toSet(), skus = emptySet())
            candidateEditions.firstNotNullOfOrNull { key ->
                editionCache[key]?.get(card.cardNumber)
            }
        }

    /**
     * Streams the gzipped TSV once to populate any requested [editions] or [skus] not yet cached.
     *
     * Whenever a requested edition row also carries a SKU, that row is mirrored into [skuCache] and
     * the SKU is marked loaded so subsequent scans using the explicit SKU skip another read.
     */
    private suspend fun ensureLoaded(editions: Set<String>, skus: Set<String>) {
        val missingEditions = editions.filter { it !in loadedEditions }.toSet()
        val missingSkus = skus.filter { it !in loadedSkus }.toSet()
        if (missingEditions.isEmpty() && missingSkus.isEmpty()) {
            return
        }

        withContext(ioDispatcher) {
            val discoveredSkus = mutableSetOf<String>()
            openStream().use { raw ->
                GZIPInputStream(raw).bufferedReader(Charsets.UTF_8).useLines { lines ->
                    for (line in lines) {
                        val parts = line.split('\t')
                        if (parts.size < COLUMN_COUNT) {
                            continue
                        }

                        val editionKey = parts[0]
                        val sku = parts[1]
                        val matchesEdition = editionKey in missingEditions
                        val matchesSku = sku.isNotEmpty() && sku in missingSkus
                        if (!matchesEdition && !matchesSku) {
                            continue
                        }

                        val cardNumber = parts[2].toIntOrNull() ?: continue
                        val entry =
                            HitsterCatalogEntry(
                                editionKey = editionKey,
                                cardNumber = cardNumber,
                                spotifyTrackId = parts[3].emptyToNull(),
                                youtubeVideoId = parts[4].emptyToNull(),
                                title = parts[5].emptyToNull(),
                                artist = parts[6].emptyToNull(),
                                // Column 8 is optional so legacy 7-column fixtures still load.
                                releaseYear =
                                    parts.getOrNull(7)?.trim()?.toIntOrNull()?.takeIf {
                                        it in MIN_RELEASE_YEAR..MAX_RELEASE_YEAR
                                    },
                            )

                        if (matchesEdition) {
                            editionCache.getOrPut(editionKey) { mutableMapOf() }[cardNumber] = entry
                            if (sku.isNotEmpty()) {
                                putPreferredSkuEntry(sku, cardNumber, entry)
                                discoveredSkus.add(sku)
                            }
                        }

                        if (matchesSku) {
                            putPreferredSkuEntry(sku, cardNumber, entry)
                        }
                    }
                }
            }

            loadedEditions.addAll(missingEditions)
            loadedSkus.addAll(missingSkus)
            loadedSkus.addAll(discoveredSkus)
        }
    }

    /**
     * Stores [entry] under [sku] / [cardNumber], preferring rows with richer track metadata over
     * Spotify-ID-only fallback entries when multiple editions share the same SKU.
     */
    private fun putPreferredSkuEntry(sku: String, cardNumber: Int, entry: HitsterCatalogEntry) {
        val byCard = skuCache.getOrPut(sku) { mutableMapOf() }
        val existing = byCard[cardNumber]
        if (existing == null || entry.richnessScore() > existing.richnessScore()) {
            byCard[cardNumber] = entry
        }
    }

    private fun HitsterCatalogEntry.richnessScore(): Int {
        var score = 0
        if (!title.isNullOrBlank()) {
            score += 2
        }
        if (!youtubeVideoId.isNullOrBlank()) {
            score += 1
        }
        return score
    }

    private fun String.emptyToNull(): String? = if (isBlank()) null else this

    companion object {
        private const val COLUMN_COUNT = 7
        private const val MIN_RELEASE_YEAR = 1900
        private const val MAX_RELEASE_YEAR = 2099

        // Shared regional base decks used when a country code has no standalone original CSV.
        private val REGIONAL_BASE_FALLBACKS =
            mapOf(
                "at" to listOf("de"),
                "be" to listOf("nl", "fr"),
                "se" to listOf("nordics"),
                "dk" to listOf("nordics"),
                "no" to listOf("nordics"),
                "fi" to listOf("nordics"),
                "ee" to listOf("baltics"),
                "lv" to listOf("baltics"),
                "lt" to listOf("baltics"),
                "sk" to listOf("cz"),
            )
    }
}
