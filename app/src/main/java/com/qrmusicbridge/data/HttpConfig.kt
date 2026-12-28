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

import kotlinx.serialization.json.Json

/** Shared HTTP client constants and lenient JSON serializer used across data clients. */
internal object HttpConfig {
    // Standard mobile Chrome User-Agent so Spotify pages and YouTube Music return full HTML/JSON.
    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    val json: Json = Json { ignoreUnknownKeys = true }
}
