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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.qrmusicbridge.data.InMemoryScanHistoryStore
import com.qrmusicbridge.data.ScanHistoryStore
import com.qrmusicbridge.data.TrackResolver
import com.qrmusicbridge.domain.model.ResolutionResult
import com.qrmusicbridge.domain.model.ResolvedTrack
import com.qrmusicbridge.domain.model.ScanHistoryEntry
import com.qrmusicbridge.domain.parser.HitsterUrlParser
import com.qrmusicbridge.domain.parser.SpotifyUrlParser
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Immutable UI snapshot exposed to [ScannerScreen]; song metadata stays hidden by default. */
data class ScannerUiState(
    val isResolving: Boolean = false,
    val isTorchEnabled: Boolean = false,
    val hasFlashUnit: Boolean = false,
    val isHistorySheetOpen: Boolean = false,
    val isManualEntryOpen: Boolean = false,
    val lastScanPulseId: Long = 0L,
    val lastResolvedTrack: ResolvedTrack? = null,
    val isLastScanRevealed: Boolean = false,
    val history: List<ScanHistoryEntry> = emptyList(),
)

/** Typed snackbar payloads mapped to localized strings in [ScannerScreen]. */
sealed interface ScannerMessage {
    data class InvalidLink(val preview: String? = null) : ScannerMessage

    data class UnknownHitsterCard(val editionLabel: String, val cardNumber: Int) : ScannerMessage

    data class NetworkError(val detail: String?) : ScannerMessage
}

/** One-shot side effects (haptic feedback, playback launch, snackbars) emitted to the UI. */
sealed interface ScannerEvent {
    data object QrCaptured : ScannerEvent

    data class LaunchPlayback(val url: String) : ScannerEvent

    data class ShowSnackbar(val message: ScannerMessage) : ScannerEvent
}

/** Coordinates QR debouncing, resolution state, spoiler-free defaults, and scan history. */
class ScannerViewModel(
    private val trackResolver: TrackResolver,
    private val historyStore: ScanHistoryStore = InMemoryScanHistoryStore,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val debounceWindowMs: Long = DEFAULT_DEBOUNCE_WINDOW_MS,
) : ViewModel() {

    private val initialHistory = historyStore.load()

    private val _uiState =
        MutableStateFlow(
            ScannerUiState(
                lastResolvedTrack = initialHistory.firstOrNull()?.track,
                isLastScanRevealed = false,
                history = initialHistory,
            )
        )
    val uiState: StateFlow<ScannerUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ScannerEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<ScannerEvent> = _events.asSharedFlow()

    private var lastScannedRawValue: String? = null
    private var lastScannedTimestampMs: Long = Long.MIN_VALUE
    private var nextScanNumber: Int = (initialHistory.maxOfOrNull { it.scanNumber } ?: 0) + 1

    /**
     * Handles raw QR strings delivered from the camera analyzer.
     *
     * Drops duplicate reads within [debounceWindowMs] so holding a card steady doesn't re-trigger
     * playback, and ignores frames while a lookup is active or an overlay dialog/sheet is open.
     */
    fun onQrDetected(rawValue: String) {
        val candidate = rawValue.trim()
        if (candidate.isEmpty()) {
            return
        }

        val state = _uiState.value
        if (state.isResolving || state.isHistorySheetOpen || state.isManualEntryOpen) {
            return
        }

        val now = clock()
        val elapsedMs = now - lastScannedTimestampMs
        if (candidate == lastScannedRawValue && elapsedMs in 0 until debounceWindowMs) {
            return
        }

        lastScannedRawValue = candidate
        lastScannedTimestampMs = now
        resolveCandidate(candidate = candidate, now = now, emitQrCaptured = true)
    }

    /** Handles links shared into the app via the Android Share Sheet without firing QR haptics. */
    fun onSharedTextReceived(sharedText: String) {
        val payload = SpotifyUrlParser.extractSharedPayload(sharedText)
        if (payload == null) {
            _events.tryEmit(ScannerEvent.ShowSnackbar(ScannerMessage.InvalidLink()))
            return
        }
        if (_uiState.value.isResolving) {
            return
        }

        val now = clock()
        lastScannedRawValue = payload
        lastScannedTimestampMs = now
        _uiState.update { it.copy(isHistorySheetOpen = false) }
        resolveCandidate(candidate = payload, now = now, emitQrCaptured = false)
    }

    /** Opens the manual link / Hitster card-number dialog and pauses camera scans. */
    fun onOpenManualEntry() {
        _uiState.update { it.copy(isManualEntryOpen = true) }
    }

    /** Closes the manual entry dialog and resumes camera scanning. */
    fun onCloseManualEntry() {
        _uiState.update { it.copy(isManualEntryOpen = false) }
    }

    /** Normalizes shorthand Hitster card entries (e.g. `de 268`) or full URLs and resolves them. */
    fun onManualInputSubmitted(rawInput: String) {
        val normalized = HitsterUrlParser.normalizeManualInput(rawInput)
        _uiState.update { it.copy(isManualEntryOpen = false) }
        if (normalized.isEmpty()) {
            _events.tryEmit(ScannerEvent.ShowSnackbar(ScannerMessage.InvalidLink()))
            return
        }
        if (_uiState.value.isResolving) {
            return
        }

        val now = clock()
        lastScannedRawValue = normalized
        lastScannedTimestampMs = now
        resolveCandidate(candidate = normalized, now = now, emitQrCaptured = false)
    }

    private fun resolveCandidate(candidate: String, now: Long, emitQrCaptured: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isResolving = true) }
            if (emitQrCaptured) {
                _events.emit(ScannerEvent.QrCaptured)
            }

            when (val result = trackResolver.resolve(candidate)) {
                is ResolutionResult.Success -> {
                    val scanNumber = nextScanNumber++
                    val entry =
                        ScanHistoryEntry(
                            id = now + scanNumber,
                            scanNumber = scanNumber,
                            scannedAtMillis = now,
                            track = result.track,
                            isRevealed = false,
                        )

                    var updatedHistory: List<ScanHistoryEntry> = emptyList()
                    _uiState.update { current ->
                        updatedHistory = listOf(entry) + current.history
                        current.copy(
                            isResolving = false,
                            lastScanPulseId = current.lastScanPulseId + 1,
                            lastResolvedTrack = result.track,
                            // Always hide spoilers again whenever a new card is scanned.
                            isLastScanRevealed = false,
                            history = updatedHistory,
                        )
                    }
                    historyStore.save(updatedHistory)
                    _events.emit(ScannerEvent.LaunchPlayback(result.track.playbackUrl))
                }

                is ResolutionResult.InvalidMusicLink -> {
                    val preview = result.rawValue.trim().take(48).takeIf { it.isNotEmpty() }
                    _uiState.update { it.copy(isResolving = false) }
                    _events.emit(ScannerEvent.ShowSnackbar(ScannerMessage.InvalidLink(preview)))
                }

                is ResolutionResult.UnknownHitsterCard -> {
                    _uiState.update { it.copy(isResolving = false) }
                    _events.emit(
                        ScannerEvent.ShowSnackbar(
                            ScannerMessage.UnknownHitsterCard(
                                editionLabel = result.editionLabel,
                                cardNumber = result.cardNumber,
                            )
                        )
                    )
                }

                is ResolutionResult.NetworkError -> {
                    _uiState.update { it.copy(isResolving = false) }
                    _events.emit(
                        ScannerEvent.ShowSnackbar(ScannerMessage.NetworkError(result.message))
                    )
                }
            }
        }
    }

    fun onReplayLastScan() {
        val track = _uiState.value.lastResolvedTrack ?: return
        _events.tryEmit(ScannerEvent.LaunchPlayback(track.playbackUrl))
    }

    fun onRevealLastScan() {
        if (_uiState.value.lastResolvedTrack == null) {
            return
        }
        _uiState.update { it.copy(isLastScanRevealed = true) }
    }

    fun onHideLastScan() {
        _uiState.update { it.copy(isLastScanRevealed = false) }
    }

    fun onOpenHistory() {
        _uiState.update { it.copy(isHistorySheetOpen = true) }
    }

    fun onCloseHistory() {
        _uiState.update { it.copy(isHistorySheetOpen = false) }
    }

    /** Resets session history, revealed card state, scan numbering, and duplicate debounce. */
    fun onClearHistory() {
        lastScannedRawValue = null
        lastScannedTimestampMs = Long.MIN_VALUE
        nextScanNumber = 1
        historyStore.clear()
        _uiState.update { current ->
            current.copy(
                lastResolvedTrack = null,
                isLastScanRevealed = false,
                history = emptyList(),
            )
        }
    }

    fun onToggleHistoryReveal(entryId: Long) {
        var updatedHistory: List<ScanHistoryEntry> = emptyList()
        _uiState.update { current ->
            updatedHistory =
                current.history.map { entry ->
                    if (entry.id == entryId) {
                        entry.copy(isRevealed = !entry.isRevealed)
                    } else {
                        entry
                    }
                }
            current.copy(history = updatedHistory)
        }
        historyStore.save(updatedHistory)
    }

    fun onReplayHistoryEntry(entryId: Long) {
        val entry = _uiState.value.history.firstOrNull { it.id == entryId } ?: return
        _events.tryEmit(ScannerEvent.LaunchPlayback(entry.track.playbackUrl))
    }

    fun onToggleTorch() {
        _uiState.update { current ->
            if (!current.hasFlashUnit) {
                current
            } else {
                current.copy(isTorchEnabled = !current.isTorchEnabled)
            }
        }
    }

    fun onFlashAvailabilityChanged(hasFlash: Boolean) {
        _uiState.update { current ->
            current.copy(
                hasFlashUnit = hasFlash,
                isTorchEnabled = if (hasFlash) current.isTorchEnabled else false,
            )
        }
    }

    class Factory(
        private val trackResolver: TrackResolver,
        private val historyStore: ScanHistoryStore = InMemoryScanHistoryStore,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(ScannerViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return ScannerViewModel(trackResolver = trackResolver, historyStore = historyStore) as T
        }
    }

    companion object {
        const val DEFAULT_DEBOUNCE_WINDOW_MS = 5_000L
    }
}
