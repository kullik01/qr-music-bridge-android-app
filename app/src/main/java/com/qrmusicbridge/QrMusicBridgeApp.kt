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
package com.qrmusicbridge

import android.app.Application
import com.qrmusicbridge.data.GzipTsvHitsterCatalog
import com.qrmusicbridge.data.HitsterCatalog
import com.qrmusicbridge.data.JsonFileScanHistoryStore
import com.qrmusicbridge.data.OkHttpRedirectResolver
import com.qrmusicbridge.data.OkHttpSpotifyMetadataClient
import com.qrmusicbridge.data.OkHttpYouTubeMetadataClient
import com.qrmusicbridge.data.OkHttpYouTubeMusicSearchClient
import com.qrmusicbridge.data.ScanHistoryStore
import com.qrmusicbridge.data.TrackResolver
import com.qrmusicbridge.data.TrackResolverRepository
import com.qrmusicbridge.playback.PlaybackLauncher
import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/**
 * Application-scoped manual dependency container for the scanner pipeline.
 *
 * Keeping wiring flat here avoids DI framework overhead for a single-screen utility while still
 * allowing every network/catalog dependency to be swapped cleanly in JVM unit tests.
 */
class QrMusicBridgeApp : Application() {

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    /** Offline Hitster card database bundled inside `app/src/main/assets/hitster_catalog.dat`. */
    val hitsterCatalog: HitsterCatalog by lazy {
        GzipTsvHitsterCatalog(openStream = { assets.open(HITSTER_CATALOG_ASSET) })
    }

    /** Persists session scan history in app-private storage across background process kills. */
    val scanHistoryStore: ScanHistoryStore by lazy {
        JsonFileScanHistoryStore(File(filesDir, SCAN_HISTORY_FILE))
    }

    val trackResolver: TrackResolver by lazy {
        TrackResolverRepository(
            redirectResolver = OkHttpRedirectResolver(client = okHttpClient),
            spotifyMetadataClient = OkHttpSpotifyMetadataClient(client = okHttpClient),
            youTubeMusicSearchClient = OkHttpYouTubeMusicSearchClient(client = okHttpClient),
            hitsterCatalog = hitsterCatalog,
            youTubeMetadataClient = OkHttpYouTubeMetadataClient(client = okHttpClient),
        )
    }

    val playbackLauncher: PlaybackLauncher by lazy { PlaybackLauncher(applicationContext) }

    companion object {
        private const val HITSTER_CATALOG_ASSET = "hitster_catalog.dat"
        private const val SCAN_HISTORY_FILE = "scan_history.json"
    }
}
