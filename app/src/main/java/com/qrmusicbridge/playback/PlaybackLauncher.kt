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
package com.qrmusicbridge.playback

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

/** Opens resolved URLs in YouTube Music, falling back cleanly to the default browser. */
class PlaybackLauncher(private val context: Context) {

    /**
     * Launches [url] directly in the YouTube Music app when installed, falling back to the system
     * browser handler if unavailable. Returns `false` only when no app can handle HTTPS links.
     */
    fun openTrack(url: String): Boolean {
        val uri = url.toUri()

        // NEW_TASK is required when starting an external activity from application context.
        val ytMusicIntent =
            Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(YOUTUBE_MUSIC_PACKAGE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

        return try {
            context.startActivity(ytMusicIntent)
            true
        } catch (_: ActivityNotFoundException) {
            val browserIntent =
                Intent(Intent.ACTION_VIEW, uri).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            try {
                context.startActivity(browserIntent)
                true
            } catch (_: ActivityNotFoundException) {
                false
            }
        }
    }

    companion object {
        const val YOUTUBE_MUSIC_PACKAGE = "com.google.android.apps.youtube.music"
    }
}
