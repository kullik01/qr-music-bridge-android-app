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

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Lightweight vector icons replacing the multi-megabyte `material-icons-extended` dependency. */
object AppIcons {

    val FlashOn: ImageVector by lazy {
        materialIcon(name = "FlashOn", paths = listOf("M7,2v11h3v9l7,-12h-4l4,-8z"))
    }

    val FlashOff: ImageVector by lazy {
        materialIcon(
            name = "FlashOff",
            paths =
                listOf(
                    "M3.27,3L2,4.27l5,5V13h3v9l3.58,-6.14L17.73,20L19,18.73L3.27,3z" +
                        " M17,10h-4l4,-8H7v2.18l8.46,8.46L17,10z"
                ),
        )
    }

    val History: ImageVector by lazy {
        materialIcon(
            name = "History",
            paths =
                listOf(
                    "M13,3c-4.97,0 -9,4.03 -9,9H1l3.89,3.89l0.07,0.14L9,12H6c0,-3.87 3.13,-7" +
                        " 7,-7s7,3.13 7,7s-3.13,7 -7,7c-1.93,0 -3.68,-0.79 -4.94,-2.06" +
                        "l-1.42,1.42C8.27,19.99 10.51,21 13,21c4.97,0 9,-4.03 9,-9S17.97,3" +
                        " 13,3z M12,8v5l4.28,2.54l0.72,-1.21l-3.5,-2.08V8H12z"
                ),
        )
    }

    val PlayArrow: ImageVector by lazy {
        materialIcon(name = "PlayArrow", paths = listOf("M8,5v14l11,-7z"))
    }

    val Keyboard: ImageVector by lazy {
        materialIcon(
            name = "Keyboard",
            paths =
                listOf(
                    "M20,5H4c-1.1,0 -1.99,0.9 -1.99,2L2,17c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9" +
                        " 2,-2V7c0,-1.1 -0.9,-2 -2,-2zM11,8h2v2h-2V8zM11,11h2v2h-2v-2z" +
                        "M8,8h2v2H8V8zM8,11h2v2H8v-2zM7,13H5v-2h2v2zM7,10H5V8h2v2z" +
                        "M16,17H8v-2h8v2zM16,13h-2v-2h2v2zM16,10h-2V8h2v2z" +
                        "M19,13h-2v-2h2v2zM19,10h-2V8h2v2z"
                ),
        )
    }

    val Visibility: ImageVector by lazy {
        materialIcon(
            name = "Visibility",
            paths =
                listOf(
                    "M12,4.5C7,4.5 2.73,7.61 1,12c1.73,4.39 6,7.5 11,7.5s9.27,-3.11" +
                        " 11,-7.5c-1.73,-4.39 -6,-7.5 -11,-7.5z M12,17c-2.76,0 -5,-2.24" +
                        " -5,-5s2.24,-5 5,-5s5,2.24 5,5s-2.24,5 -5,5z M12,9c-1.66,0 -3,1.34" +
                        " -3,3s1.34,3 3,3s3,-1.34 3,-3s-1.34,-3 -3,-3z"
                ),
        )
    }

    val VisibilityOff: ImageVector by lazy {
        materialIcon(
            name = "VisibilityOff",
            paths =
                listOf(
                    "M12,7c2.76,0 5,2.24 5,5c0,0.65 -0.13,1.26 -0.36,1.83l2.92,2.92" +
                        "c1.51,-1.26 2.7,-2.89 3.43,-4.75c-1.73,-4.39 -6,-7.5 -11,-7.5" +
                        "c-1.4,0 -2.74,0.25 -3.98,0.7l2.16,2.16C10.74,7.13 11.35,7 12,7z" +
                        " M2,4.27l2.28,2.28l0.46,0.46C3.08,8.3 1.78,10.02 1,12c1.73,4.39" +
                        " 6,7.5 11,7.5c1.55,0 3.03,-0.3 4.38,-0.84l0.42,0.42L19.73,22" +
                        "L21,20.73L3.27,3L2,4.27z M7.53,9.8l1.55,1.55c-0.05,0.21 -0.08,0.43" +
                        " -0.08,0.65c0,1.66 1.34,3 3,3c0.22,0 0.44,-0.03 0.65,-0.08l1.55,1.55" +
                        "c-0.67,0.33 -1.41,0.53 -2.2,0.53c-2.76,0 -5,-2.24 -5,-5c0,-0.79" +
                        " 0.2,-1.53 0.53,-2.2z M11.84,9.02l3.15,3.15l0.02,-0.16" +
                        "c0,-1.66 -1.34,-3 -3,-3l-0.17,0.01z"
                ),
        )
    }

    private fun materialIcon(name: String, paths: List<String>): ImageVector {
        val builder =
            ImageVector.Builder(
                name = name,
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            )
        val fillBrush = SolidColor(Color.Black)
        for (pathString in paths) {
            builder.addPath(pathData = addPathNodes(pathString), fill = fillBrush)
        }
        return builder.build()
    }
}
