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
package com.qrmusicbridge.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val NightBackground = Color(0xFF0E1014)
val NightSurface = Color(0xFF171A21)
val NightSurfaceVariant = Color(0xFF21252F)
val NightOutline = Color(0xFF333947)
val NightTextPrimary = Color(0xFFE8EBF2)
val NightTextSecondary = Color(0xFF9AA3B5)

val AccentIndigo = Color(0xFF8B9CFF)
val AccentIndigoContainer = Color(0xFF282F52)
val AccentEmerald = Color(0xFF34D399)
val AccentAmber = Color(0xFFF5B851)
val AccentError = Color(0xFFF87171)
val ScrimColor = Color(0x99000000)

private val GameNightColorScheme =
    darkColorScheme(
        primary = AccentIndigo,
        onPrimary = NightBackground,
        primaryContainer = AccentIndigoContainer,
        onPrimaryContainer = NightTextPrimary,
        secondary = AccentEmerald,
        onSecondary = NightBackground,
        tertiary = AccentAmber,
        background = NightBackground,
        onBackground = NightTextPrimary,
        surface = NightSurface,
        onSurface = NightTextPrimary,
        surfaceVariant = NightSurfaceVariant,
        onSurfaceVariant = NightTextSecondary,
        outline = NightOutline,
        error = AccentError,
        onError = NightBackground,
    )

@Composable
fun QrMusicBridgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = GameNightColorScheme, content = content)
}
