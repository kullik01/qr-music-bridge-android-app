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
import com.qrmusicbridge.data.OkHttpRedirectResolver
import com.qrmusicbridge.data.OkHttpSpotifyMetadataClient
import com.qrmusicbridge.data.OkHttpYouTubeMusicSearchClient
import com.qrmusicbridge.data.TrackResolver
import com.qrmusicbridge.data.TrackResolverRepository
import com.qrmusicbridge.playback.PlaybackLauncher
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/** Application-scoped manual dependency container for the scanner pipeline. */
class QrMusicBridgeApp : Application() {

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    val trackResolver: TrackResolver by lazy {
        TrackResolverRepository(
            redirectResolver = OkHttpRedirectResolver(client = okHttpClient),
            spotifyMetadataClient = OkHttpSpotifyMetadataClient(client = okHttpClient),
            youTubeMusicSearchClient = OkHttpYouTubeMusicSearchClient(client = okHttpClient),
        )
    }

    val playbackLauncher: PlaybackLauncher by lazy { PlaybackLauncher(applicationContext) }
}
