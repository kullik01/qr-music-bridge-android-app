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

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.qrmusicbridge.R
import com.qrmusicbridge.domain.model.MatchSource
import com.qrmusicbridge.domain.model.ScanHistoryEntry
import com.qrmusicbridge.ui.theme.AppIcons
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Modal bottom sheet listing past scans for the current session with spoiler masking.
 *
 * Track titles and artists stay blurred (API 31+) or masked behind placeholder bars (API 26–30)
 * until a row is explicitly tapped, and screen readers hear only [R.string.history_hidden_label].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanHistorySheet(
    entries: List<ScanHistoryEntry>,
    onToggleReveal: (Long) -> Unit,
    onReplayEntry: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.history_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                if (entries.isNotEmpty()) {
                    TextButton(onClick = onClearHistory) {
                        Text(text = stringResource(R.string.action_clear_history))
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            if (entries.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                    items(entries, key = { it.id }) { entry ->
                        HistoryRow(
                            entry = entry,
                            formattedTime = timeFormatter.format(Date(entry.scannedAtMillis)),
                            onToggleReveal = { onToggleReveal(entry.id) },
                            onReplay = { onReplayEntry(entry.id) },
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(
    entry: ScanHistoryEntry,
    formattedTime: String,
    onToggleReveal: () -> Unit,
    onReplay: () -> Unit,
) {
    val matchLabel =
        when (entry.track.matchSource) {
            MatchSource.YOUTUBE_MUSIC_DIRECT -> stringResource(R.string.history_match_direct)
            MatchSource.YOUTUBE_MUSIC_SEARCH_FALLBACK ->
                stringResource(R.string.history_match_search)
        }
    val hiddenLabel = stringResource(R.string.history_hidden_label)
    val artistLabel = entry.track.artist ?: stringResource(R.string.unknown_artist)
    val detailLabel =
        if (entry.track.releaseYear != null) {
            "$artistLabel · ${entry.track.releaseYear}"
        } else {
            artistLabel
        }

    Row(
        modifier =
            Modifier.fillMaxWidth().clickable(onClick = onToggleReveal).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text =
                    stringResource(
                        R.string.history_entry_meta,
                        entry.scanNumber,
                        formattedTime,
                        matchLabel,
                    ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(6.dp))

            if (entry.isRevealed) {
                Text(
                    text = entry.track.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = detailLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                SpoilerMaskedContent(
                    title = entry.track.title,
                    artist = detailLabel,
                    hiddenContentDescription = hiddenLabel,
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        val revealIcon = if (entry.isRevealed) AppIcons.VisibilityOff else AppIcons.Visibility
        Icon(
            imageVector = revealIcon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        IconButton(onClick = onReplay) {
            Icon(
                imageVector = AppIcons.PlayArrow,
                contentDescription = stringResource(R.string.action_replay),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun SpoilerMaskedContent(title: String, artist: String, hiddenContentDescription: String) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Column(
            modifier =
                Modifier.clearAndSetSemantics { contentDescription = hiddenContentDescription }
                    .blur(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    } else {
        // Fallback for API 26-30 where Modifier.blur is a no-op.
        Column(
            modifier =
                Modifier.clearAndSetSemantics { contentDescription = hiddenContentDescription }
                    .fillMaxWidth(0.75f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(16.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
            )
            Box(
                modifier =
                    Modifier.fillMaxWidth(0.6f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            )
        }
    }
}
