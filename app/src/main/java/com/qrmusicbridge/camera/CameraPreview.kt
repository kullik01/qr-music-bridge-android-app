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

import android.util.Log
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.ViewGroup
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Full-bleed CameraX preview bound to the back camera and lifecycle owner.
 *
 * Supports tap-to-focus (AF/AE metering with automatic reset after 3 seconds) and pinch-to-zoom
 * (clamped to `4x` for crisp glossy-card reads). Uses `STRATEGY_KEEP_ONLY_LATEST` on a single
 * background executor so slow frames are dropped instead of queuing behind ML Kit.
 */
@Composable
fun CameraPreview(
    isTorchEnabled: Boolean,
    onQrDetected: (String) -> Unit,
    onFlashAvailabilityChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnQrDetected by rememberUpdatedState(onQrDetected)
    val currentOnFlashAvailabilityChanged by rememberUpdatedState(onFlashAvailabilityChanged)

    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val analyzer = remember { QrCodeAnalyzer { value -> currentOnQrDetected(value) } }

    val previewView =
        remember(context) {
            PreviewView(context).apply {
                layoutParams =
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                scaleType = PreviewView.ScaleType.FILL_CENTER
                // COMPATIBLE (TextureView) composes reliably under translucent Compose overlays.
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            }
        }

    // Wire pinch-to-zoom and tap-to-focus whenever the camera binds or rebinds.
    DisposableEffect(previewView, boundCamera) {
        val camera = boundCamera
        if (camera == null) {
            previewView.setOnTouchListener(null)
            return@DisposableEffect onDispose {}
        }

        val scaleDetector =
            ScaleGestureDetector(
                context,
                object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    override fun onScale(detector: ScaleGestureDetector): Boolean {
                        val zoomState = camera.cameraInfo.zoomState.value ?: return false
                        val maxZoom = minOf(zoomState.maxZoomRatio, MAX_ZOOM_RATIO)
                        val targetZoom =
                            (zoomState.zoomRatio * detector.scaleFactor).coerceIn(
                                zoomState.minZoomRatio,
                                maxZoom,
                            )
                        camera.cameraControl.setZoomRatio(targetZoom)
                        return true
                    }
                },
            )

        previewView.setOnTouchListener { view, event ->
            scaleDetector.onTouchEvent(event)
            if (!scaleDetector.isInProgress && event.action == MotionEvent.ACTION_UP) {
                val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                val action =
                    FocusMeteringAction.Builder(
                            point,
                            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE,
                        )
                        .setAutoCancelDuration(3, TimeUnit.SECONDS)
                        .build()
                camera.cameraControl.startFocusAndMetering(action)
                view.performClick()
            }
            true
        }

        onDispose { previewView.setOnTouchListener(null) }
    }

    LaunchedEffect(boundCamera, isTorchEnabled) {
        val camera = boundCamera ?: return@LaunchedEffect
        if (camera.cameraInfo.hasFlashUnit()) {
            camera.cameraControl.enableTorch(isTorchEnabled)
        }
    }

    DisposableEffect(lifecycleOwner, previewView) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)

        cameraProviderFuture.addListener(
            {
                try {
                    val cameraProvider = cameraProviderFuture.get()
                    val preview =
                        Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }

                    val imageAnalysis =
                        ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also { analysis -> analysis.setAnalyzer(analysisExecutor, analyzer) }

                    cameraProvider.unbindAll()
                    val camera =
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            imageAnalysis,
                        )
                    boundCamera = camera
                    currentOnFlashAvailabilityChanged(camera.cameraInfo.hasFlashUnit())
                    if (camera.cameraInfo.hasFlashUnit()) {
                        camera.cameraControl.enableTorch(isTorchEnabled)
                    }
                } catch (e: Exception) {
                    Log.e("CameraPreview", "Failed to bind camera use cases", e)
                    currentOnFlashAvailabilityChanged(false)
                }
            },
            mainExecutor,
        )

        onDispose {
            try {
                cameraProviderFuture.get().unbindAll()
            } catch (_: Exception) {
                // CameraProvider may not have finished initializing yet.
            }
            boundCamera = null
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            analyzer.close()
            analysisExecutor.shutdown()
        }
    }

    AndroidView(factory = { previewView }, modifier = modifier)
}

private const val MAX_ZOOM_RATIO = 4f
