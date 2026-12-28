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
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Parses QR URLs printed on physical Hitster game cards without touching `hitstergame.com`.
 *
 * Official Hitster domains sit behind a Cloudflare challenge that blocks non-browser clients, and
 * physical cards commonly omit the URL scheme (`www.hitstergame.com/de/00268`) to keep QR codes
 * compact. Newer editions also use hyphenated `<country>-<sku>` segments (e.g. `de-aaaa0012`) or
 * Nordics `/resources/songs/<id>` paths. Recognizing all of these locally lets the app look cards
 * up directly in the bundled offline catalog instead of failing validation.
 */
object HitsterUrlParser {

    private val CARD_NUMBER_REGEX = Regex("""^\d{1,6}$""")
    private val SKU_REGEX = Regex("""^[a-z]{4}\d{4}$""", RegexOption.IGNORE_CASE)
    private val COUNTRY_SKU_REGEX =
        Regex("""^([a-z]{2,8})-([a-z]{4}\d{4})$""", RegexOption.IGNORE_CASE)
    private val COUNTRY_OR_LOCALE_REGEX =
        Regex("""^[a-z]{2,8}(?:-[a-z]{2})?$""", RegexOption.IGNORE_CASE)
    private val MANUAL_TOKEN_SPLIT_REGEX = Regex("""[\s/]+""")

    /**
     * Converts shorthand manual entries (such as `"de 268"`, `"de #268"`, `"de/aaaa0015 3"`, or
     * `"aaaa0015 #3"`) into canonical `https://www.hitstergame.com/...` URLs. Full links are
     * returned trimmed unchanged so Spotify, YouTube, and Hitster URLs share the same resolver.
     */
    fun normalizeManualInput(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty() || trimmed.contains("://") || trimmed.contains('.')) {
            return trimmed
        }

        val tokens =
            trimmed
                .split(MANUAL_TOKEN_SPLIT_REGEX)
                .map { it.trim().trimStart('#') }
                .filter { it.isNotEmpty() }

        if (tokens.size == 2) {
            val first = tokens[0].lowercase()
            val number = tokens[1]
            if (CARD_NUMBER_REGEX.matches(number) && (number.toIntOrNull() ?: 0) > 0) {
                if (SKU_REGEX.matches(first) || COUNTRY_OR_LOCALE_REGEX.matches(first)) {
                    return "https://www.hitstergame.com/$first/$number"
                }
            }
        } else if (tokens.size == 3) {
            val country = tokens[0].lowercase()
            val sku = tokens[1].lowercase()
            val number = tokens[2]
            if (
                COUNTRY_OR_LOCALE_REGEX.matches(country) &&
                    SKU_REGEX.matches(sku) &&
                    CARD_NUMBER_REGEX.matches(number) &&
                    (number.toIntOrNull() ?: 0) > 0
            ) {
                return "https://www.hitstergame.com/$country/$sku/$number"
            }
        }

        return trimmed
    }

    // Optional path prefixes that appear on Hitster card decks (e.g. Nordics `/resources/songs/`).
    private val FILLER_SEGMENTS =
        setOf("gameset", "card", "qr", "resources", "songs", "song", "tracks", "track")

    // Maps regional locale tags and legacy aliases to the canonical edition codes used in the
    // bundled catalog asset.
    private val COUNTRY_ALIASES =
        mapOf(
            "uk" to "gb",
            "en" to "gb",
            "en-gb" to "gb",
            "en-us" to "us",
            "usa" to "us",
            "en-au" to "au",
            "en-nz" to "nz",
            "en-ca" to "ca",
            "fr-ca" to "ca",
            "de-de" to "de",
            "de-ch" to "ch",
            "de-at" to "at",
            "nl-nl" to "nl",
            "nl-be" to "be",
            "fr-be" to "be",
            "fr-fr" to "fr",
            "es-es" to "es",
            "es-mx" to "mx",
            "es-ar" to "ar",
            "es-cl" to "cl",
            "pt-br" to "br",
            "pt-pt" to "pt",
            "zh-hk" to "hk",
            "zh-tw" to "tw",
        )

    /**
     * Extracts a [HitsterCard] from a Hitster QR link (with or without `http://` / `https://`), or
     * returns `null` if the input is not a recognized card URL.
     */
    fun parseCard(rawInput: String): HitsterCard? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return null
        }

        val url = normalizeCandidateUrl(trimmed).toHttpUrlOrNull() ?: return null
        if (url.scheme != "http" && url.scheme != "https") {
            return null
        }

        // Strict domain suffix check ensures arbitrary scheme-less text never matches.
        val host = url.host.lowercase()
        val isHitsterGame = host == "hitstergame.com" || host.endsWith(".hitstergame.com")
        val isHitsterNordics = host == "hitsternordics.com" || host.endsWith(".hitsternordics.com")
        if (!isHitsterGame && !isHitsterNordics) {
            return null
        }

        val segments = url.pathSegments.filter { it.isNotEmpty() }
        if (segments.isEmpty()) {
            return null
        }

        // The last path segment must be a positive numeric card index (e.g. "00268" -> 268).
        val lastSegment = segments.last()
        if (!CARD_NUMBER_REGEX.matches(lastSegment)) {
            return null
        }
        val cardNumber = lastSegment.toIntOrNull()?.takeIf { it > 0 } ?: return null

        var country: String? = null
        var sku: String? = null

        for (rawSegment in segments.dropLast(1)) {
            val segment = rawSegment.lowercase()
            val countrySkuMatch = COUNTRY_SKU_REGEX.matchEntire(segment)
            when {
                segment in FILLER_SEGMENTS -> Unit
                countrySkuMatch != null -> {
                    if (country != null || sku != null) {
                        return null
                    }
                    country = normalizeCountry(countrySkuMatch.groupValues[1])
                    sku = countrySkuMatch.groupValues[2]
                }
                SKU_REGEX.matches(segment) -> {
                    if (sku != null) {
                        return null
                    }
                    sku = segment
                }
                COUNTRY_OR_LOCALE_REGEX.matches(segment) -> {
                    if (country != null) {
                        return null
                    }
                    country = normalizeCountry(segment)
                }
                else -> return null
            }
        }

        // hitsternordics.com cards omit the country prefix for the shared Nordics base deck.
        if (isHitsterNordics && country == null && sku == null) {
            country = "nordics"
        }

        if (country == null && sku == null) {
            return null
        }

        return HitsterCard(country = country, sku = sku, cardNumber = cardNumber)
    }

    /** Prepends `https://` to scheme-less single-token strings like `www.hitstergame.com/...`. */
    private fun normalizeCandidateUrl(trimmed: String): String {
        val hasScheme = trimmed.contains("://")
        val hasWhitespace = trimmed.any { it.isWhitespace() }
        return if (!hasScheme && !hasWhitespace) "https://$trimmed" else trimmed
    }

    private fun normalizeCountry(rawToken: String): String {
        COUNTRY_ALIASES[rawToken]?.let {
            return it
        }
        val dashIndex = rawToken.indexOf('-')
        if (dashIndex > 0) {
            val language = rawToken.substring(0, dashIndex)
            val region = rawToken.substring(dashIndex + 1)
            return if (language == region) language else region
        }
        return rawToken
    }
}
