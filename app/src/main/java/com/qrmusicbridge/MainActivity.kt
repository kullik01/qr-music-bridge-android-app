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

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.qrmusicbridge.ui.scanner.ScannerScreen
import com.qrmusicbridge.ui.scanner.ScannerViewModel
import com.qrmusicbridge.ui.theme.QrMusicBridgeTheme
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * Single-activity host for the edge-to-edge scanner UI and Android Share Sheet entry point.
 *
 * Uses a conflated [Channel] so `ACTION_SEND` Spotify links arriving via either cold start
 * (`onCreate`) or warm relaunch (`onNewIntent`, `singleTop`) are buffered safely until the Compose
 * tree starts collecting from [ScannerViewModel].
 */
class MainActivity : ComponentActivity() {

    private val sharedTextChannel = Channel<String>(capacity = Channel.CONFLATED)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Force dark system bars so the full-bleed camera viewfinder stays glare-free in dim rooms.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        // Only consume the launch intent on initial creation to avoid re-playing on rotation.
        if (savedInstanceState == null) {
            extractSharedText(intent)?.let { sharedTextChannel.trySend(it) }
        }

        val app = application as QrMusicBridgeApp

        setContent {
            QrMusicBridgeTheme {
                val viewModel: ScannerViewModel =
                    viewModel(
                        factory =
                            ScannerViewModel.Factory(
                                trackResolver = app.trackResolver,
                                historyStore = app.scanHistoryStore,
                            )
                    )

                LaunchedEffect(viewModel) {
                    sharedTextChannel.receiveAsFlow().collect { text ->
                        viewModel.onSharedTextReceived(text)
                    }
                }

                ScannerScreen(viewModel = viewModel, playbackLauncher = app.playbackLauncher)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractSharedText(intent)?.let { sharedTextChannel.trySend(it) }
    }

    private fun extractSharedText(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_SEND || intent.type != "text/plain") {
            return null
        }
        return intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }
    }
}
