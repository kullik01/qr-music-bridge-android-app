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
package com.qrmusicbridge.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QrReticleFilterTest {

    @Test
    fun selectBestInReticle_acceptsCenteredCodeAndRejectsNeighborOnTable() {
        val candidates =
            listOf(
                DetectedQrCandidate(
                    rawValue = "https://www.hitstergame.com/de/00001",
                    centerX = 40f,
                    centerY = 40f,
                ),
                DetectedQrCandidate(
                    rawValue = "https://www.hitstergame.com/de/00268",
                    centerX = 500f,
                    centerY = 500f,
                ),
            )

        val selected =
            QrReticleFilter.selectBestInReticle(
                candidates = candidates,
                frameWidth = 1000,
                frameHeight = 1000,
            )

        assertEquals("https://www.hitstergame.com/de/00268", selected)
    }

    @Test
    fun selectBestInReticle_onlyOutsideReticle_returnsNull() {
        val candidates =
            listOf(
                DetectedQrCandidate(
                    rawValue = "https://www.hitstergame.com/de/00099",
                    centerX = 950f,
                    centerY = 950f,
                )
            )

        assertNull(
            QrReticleFilter.selectBestInReticle(
                candidates = candidates,
                frameWidth = 1000,
                frameHeight = 1000,
            )
        )
    }

    @Test
    fun selectBestInReticle_multipleInsideReticle_picksClosestToCenter() {
        val candidates =
            listOf(
                DetectedQrCandidate(rawValue = "off-center", centerX = 650f, centerY = 650f),
                DetectedQrCandidate(rawValue = "center", centerX = 510f, centerY = 490f),
            )

        assertEquals(
            "center",
            QrReticleFilter.selectBestInReticle(
                candidates = candidates,
                frameWidth = 1000,
                frameHeight = 1000,
            ),
        )
    }

    @Test
    fun selectBestInReticle_rotatedFrame_usesUprightDimensions() {
        // Upright 720x1280 frame has center (360, 640) and reticle half-size ~266px.
        val candidates =
            listOf(
                DetectedQrCandidate(rawValue = "target", centerX = 370f, centerY = 630f),
                DetectedQrCandidate(rawValue = "edge-card", centerX = 60f, centerY = 640f),
            )

        assertEquals(
            "target",
            QrReticleFilter.selectBestInReticle(
                candidates = candidates,
                frameWidth = 720,
                frameHeight = 1280,
            ),
        )
    }

    @Test
    fun selectBestInReticle_noBoundingBox_fallsBackToFirstUnboxedCandidate() {
        val candidates =
            listOf(DetectedQrCandidate(rawValue = "unboxed", centerX = null, centerY = null))

        assertEquals(
            "unboxed",
            QrReticleFilter.selectBestInReticle(
                candidates = candidates,
                frameWidth = 1000,
                frameHeight = 1000,
            ),
        )
    }
}
