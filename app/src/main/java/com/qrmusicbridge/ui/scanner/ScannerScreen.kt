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
package com.qrmusicbridge.ui.scanner

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qrmusicbridge.R
import com.qrmusicbridge.camera.CameraPreview
import com.qrmusicbridge.domain.model.MatchSource
import com.qrmusicbridge.domain.model.ResolvedTrack
import com.qrmusicbridge.playback.PlaybackLauncher
import com.qrmusicbridge.ui.theme.AppIcons
import com.qrmusicbridge.ui.theme.ScrimColor
import kotlinx.coroutines.delay

/**
 * Main spoiler-free scanner screen combining the live CameraX preview, rounded reticle overlay,
 * flashlight/history toolbar, and bottom playback/reveal card.
 */
@Composable
fun ScannerScreen(viewModel: ScannerViewModel, playbackLauncher: PlaybackLauncher) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var showLaunchPulse by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.lastScanPulseId) {
        if (uiState.lastScanPulseId > 0L) {
            showLaunchPulse = true
            delay(1_200L)
            showLaunchPulse = false
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                ScannerEvent.QrCaptured -> {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }

                is ScannerEvent.LaunchPlayback -> {
                    val launched = playbackLauncher.openTrack(event.url)
                    if (!launched) {
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.error_open_playback)
                        )
                    }
                }

                is ScannerEvent.ShowSnackbar -> {
                    val text =
                        when (val message = event.message) {
                            is ScannerMessage.InvalidLink ->
                                if (message.preview != null) {
                                    context.getString(
                                        R.string.error_invalid_link_detail,
                                        message.preview,
                                    )
                                } else {
                                    context.getString(R.string.error_invalid_link)
                                }
                            is ScannerMessage.UnknownHitsterCard ->
                                context.getString(
                                    R.string.error_unknown_hitster_card,
                                    message.editionLabel,
                                    message.cardNumber,
                                )
                            is ScannerMessage.NetworkError ->
                                message.detail?.takeIf { it.isNotBlank() }
                                    ?: context.getString(R.string.error_network)
                        }
                    snackbarHostState.showSnackbar(text)
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        CameraPermissionGate {
            Box(modifier = Modifier.fillMaxSize()) {
                CameraPreview(
                    isTorchEnabled = uiState.isTorchEnabled,
                    onQrDetected = viewModel::onQrDetected,
                    onFlashAvailabilityChanged = viewModel::onFlashAvailabilityChanged,
                    modifier = Modifier.fillMaxSize(),
                )

                ScannerReticleOverlay(
                    isResolving = uiState.isResolving,
                    showLaunchPulse = showLaunchPulse,
                    modifier = Modifier.fillMaxSize(),
                )

                TopScannerBar(
                    hasFlashUnit = uiState.hasFlashUnit,
                    isTorchEnabled = uiState.isTorchEnabled,
                    historyCount = uiState.history.size,
                    onToggleTorch = viewModel::onToggleTorch,
                    onOpenManualEntry = viewModel::onOpenManualEntry,
                    onOpenHistory = viewModel::onOpenHistory,
                    modifier =
                        Modifier.align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                )

                BottomStatusArea(
                    isResolving = uiState.isResolving,
                    lastTrack = uiState.lastResolvedTrack,
                    isLastScanRevealed = uiState.isLastScanRevealed,
                    onReplay = viewModel::onReplayLastScan,
                    onReveal = viewModel::onRevealLastScan,
                    onHide = viewModel::onHideLastScan,
                    modifier =
                        Modifier.align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 20.dp),
                )

                if (uiState.isHistorySheetOpen) {
                    ScanHistorySheet(
                        entries = uiState.history,
                        onToggleReveal = viewModel::onToggleHistoryReveal,
                        onReplayEntry = viewModel::onReplayHistoryEntry,
                        onClearHistory = viewModel::onClearHistory,
                        onDismiss = viewModel::onCloseHistory,
                    )
                }

                if (uiState.isManualEntryOpen) {
                    ManualEntryDialog(
                        onSubmit = viewModel::onManualInputSubmitted,
                        onDismiss = viewModel::onCloseManualEntry,
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier =
                Modifier.align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 68.dp, start = 16.dp, end = 16.dp),
        )
    }
}

@Composable
private fun TopScannerBar(
    hasFlashUnit: Boolean,
    isTorchEnabled: Boolean,
    historyCount: Int,
    onToggleTorch: () -> Unit,
    onOpenManualEntry: () -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hasFlashUnit) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                shape = CircleShape,
            ) {
                IconButton(onClick = onToggleTorch) {
                    val icon = if (isTorchEnabled) AppIcons.FlashOn else AppIcons.FlashOff
                    val label = if (isTorchEnabled) R.string.torch_off else R.string.torch_on
                    val tint =
                        if (isTorchEnabled) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    Icon(
                        imageVector = icon,
                        contentDescription = stringResource(label),
                        tint = tint,
                    )
                }
            }
        } else {
            Spacer(modifier = Modifier.size(48.dp))
        }

        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.weight(1f, fill = false).padding(horizontal = 8.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.app_logo),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                )
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                shape = CircleShape,
            ) {
                IconButton(onClick = onOpenManualEntry) {
                    Icon(
                        imageVector = AppIcons.Keyboard,
                        contentDescription = stringResource(R.string.open_manual_entry),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                shape = CircleShape,
            ) {
                IconButton(onClick = onOpenHistory) {
                    BadgedBox(
                        badge = {
                            if (historyCount > 0) {
                                Badge(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ) {
                                    Text(text = historyCount.coerceAtMost(99).toString())
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = AppIcons.History,
                            contentDescription = stringResource(R.string.open_history),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

/** Fallback dialog for damaged/glossy QR cards: accepts Hitster shorthand or any music URL. */
@Composable
private fun ManualEntryDialog(onSubmit: (String) -> Unit, onDismiss: () -> Unit) {
    var input by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.manual_entry_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.manual_entry_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text(stringResource(R.string.manual_entry_placeholder)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions =
                        KeyboardActions(onGo = { if (input.isNotBlank()) onSubmit(input) }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSubmit(input) }, enabled = input.isNotBlank()) {
                Text(stringResource(R.string.manual_entry_play))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.reveal_dialog_cancel)) }
        },
    )
}

@Composable
private fun ScannerReticleOverlay(
    isResolving: Boolean,
    showLaunchPulse: Boolean,
    modifier: Modifier = Modifier,
) {
    val targetColor =
        when {
            showLaunchPulse -> MaterialTheme.colorScheme.secondary
            isResolving -> MaterialTheme.colorScheme.tertiary
            else -> MaterialTheme.colorScheme.primary
        }
    val frameColor by
        animateColorAsState(
            targetValue = targetColor,
            animationSpec = tween(durationMillis = 220),
            label = "reticleColor",
        )

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val boxSize = (size.minDimension * 0.64f).coerceAtMost(300.dp.toPx())
            val left = (size.width - boxSize) / 2f
            val top = (size.height - boxSize) / 2f - 28.dp.toPx()
            val right = left + boxSize
            val bottom = top + boxSize
            // Share one corner radius across the scrim cutout, subtle frame, and glowing corner
            // brackets so all rounded corners align pixel-for-pixel.
            val radius = 20.dp.toPx()
            val diameter = radius * 2f

            val fullPath = Path().apply { addRect(Rect(Offset.Zero, size)) }
            val cutoutPath =
                Path().apply {
                    addRoundRect(
                        RoundRect(
                            rect = Rect(Offset(left, top), Size(boxSize, boxSize)),
                            cornerRadius = CornerRadius(radius, radius),
                        )
                    )
                }
            val scrimPath = Path.combine(PathOperation.Difference, fullPath, cutoutPath)
            drawPath(path = scrimPath, color = ScrimColor)

            // Draw the subtle full rounded border around the cutout window.
            drawRoundRect(
                color = frameColor.copy(alpha = 0.25f),
                topLeft = Offset(left, top),
                size = Size(boxSize, boxSize),
                cornerRadius = CornerRadius(radius, radius),
                style = Stroke(width = 1.5.dp.toPx()),
            )

            // Each corner bracket is a single continuous stroke: straight leg -> 90° circular arc
            // matching the cutout's exact corner Rect -> straight leg.
            val bracketLen = 36.dp.toPx()
            val bracketStroke = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            val cornerBrackets =
                listOf(
                    // Top-left corner (180° -> 270°)
                    Path().apply {
                        moveTo(left, top + bracketLen)
                        lineTo(left, top + radius)
                        arcTo(
                            rect = Rect(left, top, left + diameter, top + diameter),
                            startAngleDegrees = 180f,
                            sweepAngleDegrees = 90f,
                            forceMoveTo = false,
                        )
                        lineTo(left + bracketLen, top)
                    },
                    // Top-right corner (270° -> 360°)
                    Path().apply {
                        moveTo(right - bracketLen, top)
                        lineTo(right - radius, top)
                        arcTo(
                            rect = Rect(right - diameter, top, right, top + diameter),
                            startAngleDegrees = 270f,
                            sweepAngleDegrees = 90f,
                            forceMoveTo = false,
                        )
                        lineTo(right, top + bracketLen)
                    },
                    // Bottom-right corner (0° -> 90°)
                    Path().apply {
                        moveTo(right, bottom - bracketLen)
                        lineTo(right, bottom - radius)
                        arcTo(
                            rect = Rect(right - diameter, bottom - diameter, right, bottom),
                            startAngleDegrees = 0f,
                            sweepAngleDegrees = 90f,
                            forceMoveTo = false,
                        )
                        lineTo(right - bracketLen, bottom)
                    },
                    // Bottom-left corner (90° -> 180°)
                    Path().apply {
                        moveTo(left + bracketLen, bottom)
                        lineTo(left + radius, bottom)
                        arcTo(
                            rect = Rect(left, bottom - diameter, left + diameter, bottom),
                            startAngleDegrees = 90f,
                            sweepAngleDegrees = 90f,
                            forceMoveTo = false,
                        )
                        lineTo(left, bottom - bracketLen)
                    },
                )

            cornerBrackets.forEach { path ->
                drawPath(path = path, color = frameColor, style = bracketStroke)
            }
        }

        if (isResolving) {
            Box(
                modifier = Modifier.fillMaxSize().padding(bottom = 56.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.scanner_resolving),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomStatusArea(
    isResolving: Boolean,
    lastTrack: ResolvedTrack?,
    isLastScanRevealed: Boolean,
    onReplay: () -> Unit,
    onReveal: () -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(24.dp),
        tonalElevation = 4.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        if (lastTrack == null) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val hintRes = if (isResolving) R.string.scanner_resolving else R.string.scanner_hint
                Text(
                    text = stringResource(hintRes),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        } else {
            val statusText =
                when (lastTrack.matchSource) {
                    MatchSource.YOUTUBE_MUSIC_DIRECT ->
                        stringResource(R.string.status_launched_direct)
                    MatchSource.YOUTUBE_MUSIC_SEARCH_FALLBACK ->
                        stringResource(R.string.status_launched_search)
                }
            val dotColor =
                if (lastTrack.matchSource == MatchSource.YOUTUBE_MUSIC_DIRECT) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.tertiary
                }

            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier =
                            Modifier.size(8.dp).background(color = dotColor, shape = CircleShape)
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                if (isLastScanRevealed) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(
                                text = lastTrack.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val artistLabel =
                                lastTrack.artist ?: stringResource(R.string.unknown_artist)
                            val subtitle =
                                if (lastTrack.releaseYear != null) {
                                    "$artistLabel · ${lastTrack.releaseYear}"
                                } else {
                                    artistLabel
                                }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.status_ready),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onReplay,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.action_replay))
                    }

                    if (isLastScanRevealed) {
                        OutlinedButton(
                            onClick = onHide,
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(24.dp),
                        ) {
                            Icon(
                                imageVector = AppIcons.VisibilityOff,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = stringResource(R.string.action_hide))
                        }
                    } else {
                        RevealHoldButton(
                            onRevealConfirmed = onReveal,
                            modifier = Modifier.weight(1.25f),
                        )
                    }
                }
            }
        }
    }
}
