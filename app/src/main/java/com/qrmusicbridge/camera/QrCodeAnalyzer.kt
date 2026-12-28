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

import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlin.math.abs

/** Pure-Kotlin representation of an ML Kit QR detection for JVM-testable reticle filtering. */
internal data class DetectedQrCandidate(
    val rawValue: String,
    val centerX: Float?,
    val centerY: Float?,
)

/**
 * Filters detected QR codes to the center scan reticle so neighboring cards sitting on the table do
 * not trigger accidental scans.
 */
internal object QrReticleFilter {

    // Slightly wider than the visual 0.64f reticle cutout to stay forgiving during quick hand
    // scans.
    private const val RETICLE_WINDOW_RATIO = 0.74f

    fun selectBestInReticle(
        candidates: List<DetectedQrCandidate>,
        frameWidth: Int,
        frameHeight: Int,
    ): String? {
        val valid = candidates.filter { it.rawValue.isNotBlank() }
        if (valid.isEmpty()) {
            return null
        }

        val boxed = valid.filter { it.centerX != null && it.centerY != null }
        if (boxed.isEmpty()) {
            return valid.first().rawValue
        }

        if (frameWidth <= 0 || frameHeight <= 0) {
            return boxed.first().rawValue
        }

        val frameCenterX = frameWidth / 2f
        val frameCenterY = frameHeight / 2f
        val halfWindow = (minOf(frameWidth, frameHeight) * RETICLE_WINDOW_RATIO) / 2f

        return boxed
            .filter { candidate ->
                abs(candidate.centerX!! - frameCenterX) <= halfWindow &&
                    abs(candidate.centerY!! - frameCenterY) <= halfWindow
            }
            .minByOrNull { candidate ->
                val dx = candidate.centerX!! - frameCenterX
                val dy = candidate.centerY!! - frameCenterY
                dx * dx + dy * dy
            }
            ?.rawValue
    }
}

/** CameraX analyzer configured exclusively for `FORMAT_QR_CODE` for low-latency scanning. */
class QrCodeAnalyzer(private val onQrDetected: (String) -> Unit) : ImageAnalysis.Analyzer {

    private val scanner =
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        )

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        val rotation = imageProxy.imageInfo.rotationDegrees
        val inputImage = InputImage.fromMediaImage(mediaImage, rotation)

        // ML Kit returns bounding boxes in upright (post-rotation) coordinates, so swap frame
        // dimensions for 90° / 270° camera sensors before checking the center reticle window.
        val uprightWidth =
            if (rotation == 90 || rotation == 270) imageProxy.height else imageProxy.width
        val uprightHeight =
            if (rotation == 90 || rotation == 270) imageProxy.width else imageProxy.height

        // Always close the ImageProxy in addOnCompleteListener so CameraX can deliver new frames.
        scanner
            .process(inputImage)
            .addOnSuccessListener { barcodes ->
                val candidates =
                    barcodes.mapNotNull { barcode ->
                        val raw =
                            barcode.rawValue?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        val box = barcode.boundingBox
                        DetectedQrCandidate(
                            rawValue = raw,
                            centerX = box?.exactCenterX(),
                            centerY = box?.exactCenterY(),
                        )
                    }
                QrReticleFilter.selectBestInReticle(candidates, uprightWidth, uprightHeight)
                    ?.let(onQrDetected)
            }
            .addOnCompleteListener { imageProxy.close() }
    }

    fun close() {
        scanner.close()
    }
}
