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

import com.qrmusicbridge.data.ScanHistoryStore
import com.qrmusicbridge.data.TrackResolver
import com.qrmusicbridge.domain.model.MatchSource
import com.qrmusicbridge.domain.model.ResolutionResult
import com.qrmusicbridge.domain.model.ResolvedTrack
import com.qrmusicbridge.domain.model.ScanHistoryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScannerViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private var fakeClockMs = 1_000L

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeClockMs = 1_000L
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun onQrDetected_debouncesSameCodeWithinWindow_andAllowsAfterWindowOrDifferentCode() = runTest {
        val resolver = CountingFakeResolver()
        val viewModel =
            ScannerViewModel(
                trackResolver = resolver,
                clock = { fakeClockMs },
                debounceWindowMs = 5_000L,
            )

        viewModel.onQrDetected("https://open.spotify.com/track/1")
        advanceUntilIdle()
        assertEquals(1, resolver.callCount)

        // Same QR within 5 seconds -> ignored
        fakeClockMs += 2_000L
        viewModel.onQrDetected("https://open.spotify.com/track/1")
        advanceUntilIdle()
        assertEquals(1, resolver.callCount)

        // Different QR within 5 seconds -> accepted
        fakeClockMs += 1_000L
        viewModel.onQrDetected("https://open.spotify.com/track/2")
        advanceUntilIdle()
        assertEquals(2, resolver.callCount)

        // Same QR after window -> accepted
        fakeClockMs += 6_000L
        viewModel.onQrDetected("https://open.spotify.com/track/2")
        advanceUntilIdle()
        assertEquals(3, resolver.callCount)
    }

    @Test
    fun onQrDetected_successKeepsSpoilersHiddenAndReHidesOnNextScan() = runTest {
        val resolver = CountingFakeResolver()
        val viewModel = ScannerViewModel(trackResolver = resolver, clock = { fakeClockMs })

        viewModel.onQrDetected("https://open.spotify.com/track/1")
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLastScanRevealed)
        assertFalse(viewModel.uiState.value.history.single().isRevealed)

        viewModel.onRevealLastScan()
        assertTrue(viewModel.uiState.value.isLastScanRevealed)

        fakeClockMs += 1_000L
        viewModel.onQrDetected("https://open.spotify.com/track/2")
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLastScanRevealed)
        assertEquals(2, viewModel.uiState.value.history.size)
        assertTrue(viewModel.uiState.value.history.all { !it.isRevealed })
    }

    @Test
    fun onToggleHistoryReveal_togglesOnlyTargetedEntry() = runTest {
        val resolver = CountingFakeResolver()
        val viewModel = ScannerViewModel(trackResolver = resolver, clock = { fakeClockMs })

        viewModel.onQrDetected("https://open.spotify.com/track/1")
        advanceUntilIdle()
        fakeClockMs += 1_000L
        viewModel.onQrDetected("https://open.spotify.com/track/2")
        advanceUntilIdle()

        val firstId = viewModel.uiState.value.history[0].id
        val secondId = viewModel.uiState.value.history[1].id

        viewModel.onToggleHistoryReveal(firstId)

        assertTrue(viewModel.uiState.value.history.first { it.id == firstId }.isRevealed)
        assertFalse(viewModel.uiState.value.history.first { it.id == secondId }.isRevealed)
    }

    @Test
    fun onReplayLastScan_emitsLaunchEventWithoutRevealing() = runTest {
        val resolver = CountingFakeResolver()
        val viewModel = ScannerViewModel(trackResolver = resolver, clock = { fakeClockMs })
        val events = mutableListOf<ScannerEvent>()
        val collectJob =
            launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.events.toList(events) }

        viewModel.onQrDetected("https://open.spotify.com/track/1")
        advanceUntilIdle()
        viewModel.onReplayLastScan()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLastScanRevealed)
        assertEquals(2, events.count { it is ScannerEvent.LaunchPlayback })

        collectJob.cancel()
    }

    @Test
    fun onClearHistory_resetsHistoryLastTrackScanNumberAndDebounce() = runTest {
        val resolver = CountingFakeResolver()
        val viewModel =
            ScannerViewModel(
                trackResolver = resolver,
                clock = { fakeClockMs },
                debounceWindowMs = 5_000L,
            )

        viewModel.onQrDetected("https://open.spotify.com/track/1")
        advanceUntilIdle()
        viewModel.onRevealLastScan()
        assertEquals(1, viewModel.uiState.value.history.size)
        assertTrue(viewModel.uiState.value.isLastScanRevealed)

        viewModel.onClearHistory()

        assertTrue(viewModel.uiState.value.history.isEmpty())
        assertEquals(null, viewModel.uiState.value.lastResolvedTrack)
        assertFalse(viewModel.uiState.value.isLastScanRevealed)

        // Same QR immediately after starting a new game is accepted and numbered #1 again.
        viewModel.onQrDetected("https://open.spotify.com/track/1")
        advanceUntilIdle()
        assertEquals(2, resolver.callCount)
        assertEquals(1, viewModel.uiState.value.history.single().scanNumber)
    }

    @Test
    fun onQrDetected_whileHistoryOpen_ignoresFrame() = runTest {
        val resolver = CountingFakeResolver()
        val viewModel = ScannerViewModel(trackResolver = resolver, clock = { fakeClockMs })

        viewModel.onOpenHistory()
        viewModel.onQrDetected("https://open.spotify.com/track/1")
        advanceUntilIdle()

        assertEquals(0, resolver.callCount)
    }

    @Test
    fun onQrDetected_invalidAndNetworkErrors_emitTypedSnackbarAndResetResolving() = runTest {
        val invalidResolver =
            object : TrackResolver {
                override suspend fun resolve(rawQrValue: String): ResolutionResult =
                    ResolutionResult.InvalidMusicLink(rawQrValue)
            }
        val invalidVm = ScannerViewModel(trackResolver = invalidResolver, clock = { fakeClockMs })
        val invalidEvents = mutableListOf<ScannerEvent>()
        val invalidJob =
            launch(UnconfinedTestDispatcher(testScheduler)) {
                invalidVm.events.toList(invalidEvents)
            }

        invalidVm.onQrDetected("not-a-music-link")
        advanceUntilIdle()
        assertFalse(invalidVm.uiState.value.isResolving)
        assertEquals(
            listOf(
                ScannerEvent.QrCaptured,
                ScannerEvent.ShowSnackbar(ScannerMessage.InvalidLink("not-a-music-link")),
            ),
            invalidEvents,
        )
        invalidJob.cancel()

        val errorResolver =
            object : TrackResolver {
                override suspend fun resolve(rawQrValue: String): ResolutionResult =
                    ResolutionResult.NetworkError("Spotify unreachable")
            }
        val errorVm = ScannerViewModel(trackResolver = errorResolver, clock = { fakeClockMs })
        val errorEvents = mutableListOf<ScannerEvent>()
        val errorJob =
            launch(UnconfinedTestDispatcher(testScheduler)) { errorVm.events.toList(errorEvents) }

        errorVm.onQrDetected("https://open.spotify.com/track/1")
        advanceUntilIdle()
        assertFalse(errorVm.uiState.value.isResolving)
        assertEquals(
            listOf(
                ScannerEvent.QrCaptured,
                ScannerEvent.ShowSnackbar(ScannerMessage.NetworkError("Spotify unreachable")),
            ),
            errorEvents,
        )
        errorJob.cancel()
    }

    @Test
    fun onQrDetected_unknownHitsterCard_emitsSpecificSnackbarAndResetsResolving() = runTest {
        val resolver =
            object : TrackResolver {
                override suspend fun resolve(rawQrValue: String): ResolutionResult =
                    ResolutionResult.UnknownHitsterCard(editionLabel = "aaaa9999", cardNumber = 99)
            }
        val viewModel = ScannerViewModel(trackResolver = resolver, clock = { fakeClockMs })
        val events = mutableListOf<ScannerEvent>()
        val collectJob =
            launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.events.toList(events) }

        viewModel.onQrDetected("https://www.hitstergame.com/de/aaaa9999/00099")
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isResolving)
        assertEquals(
            listOf(
                ScannerEvent.QrCaptured,
                ScannerEvent.ShowSnackbar(
                    ScannerMessage.UnknownHitsterCard(editionLabel = "aaaa9999", cardNumber = 99)
                ),
            ),
            events,
        )
        collectJob.cancel()
    }

    @Test
    fun onQrDetected_acceptedScanEmitsQrCapturedOnce_debouncedScanDoesNot() = runTest {
        val resolver = CountingFakeResolver()
        val viewModel =
            ScannerViewModel(
                trackResolver = resolver,
                clock = { fakeClockMs },
                debounceWindowMs = 5_000L,
            )
        val events = mutableListOf<ScannerEvent>()
        val collectJob =
            launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.events.toList(events) }

        viewModel.onQrDetected("https://open.spotify.com/track/1")
        advanceUntilIdle()
        fakeClockMs += 1_000L
        viewModel.onQrDetected("https://open.spotify.com/track/1")
        advanceUntilIdle()

        assertEquals(1, events.count { it is ScannerEvent.QrCaptured })
        assertTrue(events.first() is ScannerEvent.QrCaptured)
        collectJob.cancel()
    }

    @Test
    fun onSharedTextReceived_extractsUrlClosesHistoryAndResolvesWithoutQrHaptic() = runTest {
        val resolver = CountingFakeResolver()
        val viewModel = ScannerViewModel(trackResolver = resolver, clock = { fakeClockMs })
        val events = mutableListOf<ScannerEvent>()
        val collectJob =
            launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.events.toList(events) }

        viewModel.onOpenHistory()
        viewModel.onSharedTextReceived(
            "Check out this track! https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC?si=xyz"
        )
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isHistorySheetOpen)
        assertFalse(viewModel.uiState.value.isLastScanRevealed)
        assertEquals(
            "https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC?si=xyz",
            resolver.lastInput,
        )
        assertEquals(0, events.count { it is ScannerEvent.QrCaptured })
        assertEquals(1, events.count { it is ScannerEvent.LaunchPlayback })
        collectJob.cancel()
    }

    @Test
    fun onSharedTextReceived_textWithoutUrl_emitsInvalidLinkSnackbar() = runTest {
        val resolver = CountingFakeResolver()
        val viewModel = ScannerViewModel(trackResolver = resolver, clock = { fakeClockMs })
        val events = mutableListOf<ScannerEvent>()
        val collectJob =
            launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.events.toList(events) }

        viewModel.onSharedTextReceived("Plain text note without any link")
        advanceUntilIdle()

        assertEquals(0, resolver.callCount)
        assertEquals(listOf(ScannerEvent.ShowSnackbar(ScannerMessage.InvalidLink(null))), events)
        collectJob.cancel()
    }

    @Test
    fun init_restoresPersistedHistory_andClearHistoryClearsStore() = runTest {
        val persistedEntry =
            ScanHistoryEntry(
                id = 500L,
                scanNumber = 4,
                scannedAtMillis = 5_000L,
                track =
                    ResolvedTrack(
                        playbackUrl = "https://music.youtube.com/watch?v=saved",
                        matchSource = MatchSource.YOUTUBE_MUSIC_DIRECT,
                        title = "Saved Song",
                        artist = "Saved Artist",
                        spotifyTrackId = "saved-id",
                        releaseYear = 1999,
                    ),
                isRevealed = true,
            )
        val store = FakeHistoryStore(initial = listOf(persistedEntry))
        val resolver = CountingFakeResolver()
        val viewModel =
            ScannerViewModel(
                trackResolver = resolver,
                historyStore = store,
                clock = { fakeClockMs },
            )

        assertEquals(listOf(persistedEntry), viewModel.uiState.value.history)
        assertEquals(persistedEntry.track, viewModel.uiState.value.lastResolvedTrack)
        assertFalse(viewModel.uiState.value.isLastScanRevealed)

        viewModel.onQrDetected("https://open.spotify.com/track/next")
        advanceUntilIdle()
        assertEquals(5, viewModel.uiState.value.history.first().scanNumber)
        assertEquals(2, store.savedEntries.size)

        viewModel.onClearHistory()
        assertTrue(store.cleared)
        assertTrue(viewModel.uiState.value.history.isEmpty())
    }

    @Test
    fun manualEntry_pausesCameraFramesAndNormalizesHitsterShorthand() = runTest {
        val resolver = CountingFakeResolver()
        val viewModel = ScannerViewModel(trackResolver = resolver, clock = { fakeClockMs })

        viewModel.onOpenManualEntry()
        assertTrue(viewModel.uiState.value.isManualEntryOpen)

        viewModel.onQrDetected("https://open.spotify.com/track/ignored-while-open")
        advanceUntilIdle()
        assertEquals(0, resolver.callCount)

        viewModel.onManualInputSubmitted("de 268")
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isManualEntryOpen)
        assertEquals(1, resolver.callCount)
        assertEquals("https://www.hitstergame.com/de/268", resolver.lastInput)
    }

    private class FakeHistoryStore(initial: List<ScanHistoryEntry> = emptyList()) :
        ScanHistoryStore {
        var savedEntries: List<ScanHistoryEntry> = initial
        var cleared: Boolean = false

        override fun load(): List<ScanHistoryEntry> = savedEntries

        override fun save(entries: List<ScanHistoryEntry>) {
            savedEntries = entries
            cleared = false
        }

        override fun clear() {
            savedEntries = emptyList()
            cleared = true
        }
    }

    private class CountingFakeResolver : TrackResolver {
        var callCount = 0
        var lastInput: String? = null

        override suspend fun resolve(rawQrValue: String): ResolutionResult {
            callCount++
            lastInput = rawQrValue
            return ResolutionResult.Success(
                ResolvedTrack(
                    playbackUrl = "https://music.youtube.com/watch?v=vid$callCount",
                    matchSource = MatchSource.YOUTUBE_MUSIC_DIRECT,
                    title = "Song $callCount",
                    artist = "Artist $callCount",
                    spotifyTrackId = "track$callCount",
                )
            )
        }
    }
}
