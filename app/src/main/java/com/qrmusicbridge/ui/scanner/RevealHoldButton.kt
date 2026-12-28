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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.qrmusicbridge.R
import com.qrmusicbridge.ui.theme.AppIcons
import kotlinx.coroutines.launch

/**
 * Press-and-hold (~1.2s) reveal control to prevent accidental spoilers while passing the phone,
 * with a tap-and-confirm dialog fallback for accessibility services (TalkBack / Switch Access).
 */
@Composable
fun RevealHoldButton(
    onRevealConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
    holdDurationMs: Int = 1_200,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val progress = remember { Animatable(0f) }
    var showConfirmDialog by remember { mutableStateOf(false) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.outline
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val labelColor = MaterialTheme.colorScheme.onSurface
    val holdLabel = stringResource(R.string.action_reveal_hold)

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = { Text(stringResource(R.string.reveal_dialog_title)) },
            text = { Text(stringResource(R.string.reveal_dialog_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmDialog = false
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onRevealConfirmed()
                    }
                ) {
                    Text(stringResource(R.string.reveal_dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text(stringResource(R.string.reveal_dialog_cancel))
                }
            },
        )
    }

    Box(
        modifier =
            modifier
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(surfaceVariant)
                .border(1.dp, trackColor, RoundedCornerShape(24.dp))
                .semantics {
                    role = Role.Button
                    onClick(label = holdLabel) {
                        showConfirmDialog = true
                        true
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            // Run the circular fill animation to completion; releasing early
                            // cancels the reveal and rewinds smoothly to avoid accidental spoilers.
                            var completed = false
                            val job =
                                scope.launch {
                                    progress.snapTo(0f)
                                    progress.animateTo(
                                        targetValue = 1f,
                                        animationSpec =
                                            tween(
                                                durationMillis = holdDurationMs,
                                                easing = LinearEasing,
                                            ),
                                    )
                                    completed = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onRevealConfirmed()
                                }
                            tryAwaitRelease()
                            if (!completed) {
                                job.cancel()
                                scope.launch { progress.animateTo(0f, tween(150)) }
                            } else {
                                scope.launch { progress.snapTo(0f) }
                            }
                        }
                    )
                }
                .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Box(modifier = Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.size(22.dp)) {
                    val stroke = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(
                        color = trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = stroke,
                    )
                    if (progress.value > 0f) {
                        drawArc(
                            color = primaryColor,
                            startAngle = -90f,
                            sweepAngle = 360f * progress.value,
                            useCenter = false,
                            style = stroke,
                        )
                    }
                }
                Icon(
                    imageVector = AppIcons.Visibility,
                    contentDescription = null,
                    tint = if (progress.value > 0f) primaryColor else labelColor,
                    modifier = Modifier.size(13.dp),
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = holdLabel, style = MaterialTheme.typography.labelLarge, color = labelColor)
        }
    }
}
