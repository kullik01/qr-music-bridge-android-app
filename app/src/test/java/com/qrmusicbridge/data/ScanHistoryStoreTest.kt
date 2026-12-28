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
package com.qrmusicbridge.data

import com.qrmusicbridge.domain.model.MatchSource
import com.qrmusicbridge.domain.model.ResolvedTrack
import com.qrmusicbridge.domain.model.ScanHistoryEntry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ScanHistoryStoreTest {

    @get:Rule val tempFolder = TemporaryFolder()

    @Test
    fun loadAndSave_roundTripsEntriesIncludingYearAndRevealState() {
        val file = File(tempFolder.root, "scan_history.json")
        val store = JsonFileScanHistoryStore(file)
        val entries =
            listOf(
                ScanHistoryEntry(
                    id = 101L,
                    scanNumber = 2,
                    scannedAtMillis = 2_000L,
                    track =
                        ResolvedTrack(
                            playbackUrl = "https://music.youtube.com/watch?v=c5DGcQoBC9k",
                            matchSource = MatchSource.YOUTUBE_MUSIC_DIRECT,
                            title = "Wake Me Up Before You Go-Go",
                            artist = "Wham!",
                            spotifyTrackId = "0ikz6tENMONtK6qGkOrU3c",
                            releaseYear = 1984,
                        ),
                    isRevealed = true,
                ),
                ScanHistoryEntry(
                    id = 100L,
                    scanNumber = 1,
                    scannedAtMillis = 1_000L,
                    track =
                        ResolvedTrack(
                            playbackUrl = "https://music.youtube.com/search?q=Africa+Toto",
                            matchSource = MatchSource.YOUTUBE_MUSIC_SEARCH_FALLBACK,
                            title = "Africa",
                            artist = "Toto",
                            spotifyTrackId = "2374M0fQpWi3dLnB54qaLX",
                            releaseYear = null,
                        ),
                    isRevealed = false,
                ),
            )

        store.save(entries)

        val restored = JsonFileScanHistoryStore(file).load()
        assertEquals(entries, restored)
    }

    @Test
    fun load_missingOrCorruptFile_returnsEmptyList() {
        val missing = File(tempFolder.root, "missing.json")
        assertTrue(JsonFileScanHistoryStore(missing).load().isEmpty())

        val corrupt = File(tempFolder.root, "corrupt.json").apply { writeText("{not valid json") }
        assertTrue(JsonFileScanHistoryStore(corrupt).load().isEmpty())
    }

    @Test
    fun save_capsEntriesAtMaximumAndClearDeletesFile() {
        val file = File(tempFolder.root, "scan_history.json")
        val store = JsonFileScanHistoryStore(file)
        val entries =
            (1..120).map { index ->
                ScanHistoryEntry(
                    id = index.toLong(),
                    scanNumber = index,
                    scannedAtMillis = index * 1000L,
                    track =
                        ResolvedTrack(
                            playbackUrl = "https://music.youtube.com/watch?v=vid$index",
                            matchSource = MatchSource.YOUTUBE_MUSIC_DIRECT,
                            title = "Song $index",
                            artist = "Artist $index",
                            spotifyTrackId = "id$index",
                        ),
                )
            }

        store.save(entries)
        assertEquals(100, store.load().size)

        store.clear()
        assertFalse(file.exists())
        assertTrue(store.load().isEmpty())
    }
}
