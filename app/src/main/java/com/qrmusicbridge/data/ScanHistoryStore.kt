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
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Persists session scan history across background process kills during long game nights. */
interface ScanHistoryStore {
    fun load(): List<ScanHistoryEntry>

    fun save(entries: List<ScanHistoryEntry>)

    fun clear()
}

/** No-op default store for pure unit tests that do not test disk persistence. */
object InMemoryScanHistoryStore : ScanHistoryStore {
    override fun load(): List<ScanHistoryEntry> = emptyList()

    override fun save(entries: List<ScanHistoryEntry>) = Unit

    override fun clear() = Unit
}

@Serializable
private data class StoredTrack(
    val playbackUrl: String,
    val matchSource: String,
    val title: String,
    val artist: String? = null,
    val spotifyTrackId: String,
    val releaseYear: Int? = null,
)

@Serializable
private data class StoredHistoryEntry(
    val id: Long,
    val scanNumber: Int,
    val scannedAtMillis: Long,
    val track: StoredTrack,
    val isRevealed: Boolean = false,
)

/** Stores up to 100 recent scan entries atomically in a JSON file inside app-private storage. */
class JsonFileScanHistoryStore(private val file: File, private val json: Json = HttpConfig.json) :
    ScanHistoryStore {

    override fun load(): List<ScanHistoryEntry> {
        if (!file.isFile) {
            return emptyList()
        }
        return runCatching {
                val decoded = json.decodeFromString<List<StoredHistoryEntry>>(file.readText())
                decoded.take(MAX_ENTRIES).map { stored ->
                    ScanHistoryEntry(
                        id = stored.id,
                        scanNumber = stored.scanNumber,
                        scannedAtMillis = stored.scannedAtMillis,
                        track =
                            ResolvedTrack(
                                playbackUrl = stored.track.playbackUrl,
                                matchSource =
                                    runCatching { MatchSource.valueOf(stored.track.matchSource) }
                                        .getOrDefault(MatchSource.YOUTUBE_MUSIC_DIRECT),
                                title = stored.track.title,
                                artist = stored.track.artist,
                                spotifyTrackId = stored.track.spotifyTrackId,
                                releaseYear = stored.track.releaseYear,
                            ),
                        isRevealed = stored.isRevealed,
                    )
                }
            }
            .getOrDefault(emptyList())
    }

    override fun save(entries: List<ScanHistoryEntry>) {
        val payload =
            entries.take(MAX_ENTRIES).map { entry ->
                StoredHistoryEntry(
                    id = entry.id,
                    scanNumber = entry.scanNumber,
                    scannedAtMillis = entry.scannedAtMillis,
                    track =
                        StoredTrack(
                            playbackUrl = entry.track.playbackUrl,
                            matchSource = entry.track.matchSource.name,
                            title = entry.track.title,
                            artist = entry.track.artist,
                            spotifyTrackId = entry.track.spotifyTrackId,
                            releaseYear = entry.track.releaseYear,
                        ),
                    isRevealed = entry.isRevealed,
                )
            }
        runCatching {
            file.parentFile?.mkdirs()
            val tempFile = File(file.parentFile, "${file.name}.tmp")
            tempFile.writeText(json.encodeToString(payload))
            if (!tempFile.renameTo(file)) {
                file.writeText(tempFile.readText())
                tempFile.delete()
            }
        }
    }

    override fun clear() {
        runCatching {
            if (file.exists()) {
                file.delete()
            }
        }
    }

    companion object {
        private const val MAX_ENTRIES = 100
    }
}
