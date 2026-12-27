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

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.qrmusicbridge.ui.scanner.ScannerScreen
import com.qrmusicbridge.ui.scanner.ScannerViewModel
import com.qrmusicbridge.ui.theme.QrMusicBridgeTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        val app = application as QrMusicBridgeApp

        setContent {
            QrMusicBridgeTheme {
                val viewModel: ScannerViewModel =
                    viewModel(factory = ScannerViewModel.Factory(trackResolver = app.trackResolver))
                ScannerScreen(viewModel = viewModel, playbackLauncher = app.playbackLauncher)
            }
        }
    }
}
