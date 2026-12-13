package dev.jyotiraditya.dmt.data.repository

import dev.jyotiraditya.dmt.core.model.Track
import dev.jyotiraditya.dmt.data.source.local.memory.LyricsOffsetDao
import dev.jyotiraditya.dmt.data.source.local.memory.LyricsOffsetEntity
import dev.jyotiraditya.dmt.domain.model.clampLyricsOffsetMs
import dev.jyotiraditya.dmt.domain.model.trackMemoryKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Stores and observes per-track lyric synchronization offsets (in milliseconds). */
@Singleton
class LyricsOffsetRepository
@Inject
constructor(
    private val dao: LyricsOffsetDao,
) {
    fun offsetForTrack(track: Track): Flow<Long> =
        dao.observeByTrackKey(trackMemoryKey(track)).map { entity ->
            clampLyricsOffsetMs(entity?.offsetMs ?: 0L)
        }

    /** Saves [offsetMs] for [track], or removes the entry when clamped value is `0`. */
    suspend fun setOffset(
        track: Track,
        offsetMs: Long,
        nowMs: Long = System.currentTimeMillis(),
    ): Long {
        val clamped = clampLyricsOffsetMs(offsetMs)
        val key = trackMemoryKey(track)
        if (clamped == 0L) {
            dao.deleteByTrackKey(key)
        } else {
            dao.upsert(
                LyricsOffsetEntity(
                    trackKey = key,
                    offsetMs = clamped,
                    updatedAtMs = nowMs,
                ),
            )
        }
        return clamped
    }

    suspend fun nudgeOffset(
        track: Track,
        currentOffsetMs: Long,
        deltaMs: Long,
        nowMs: Long = System.currentTimeMillis(),
    ): Long = setOffset(track = track, offsetMs = currentOffsetMs + deltaMs, nowMs = nowMs)

    suspend fun resetOffset(track: Track) {
        dao.deleteByTrackKey(trackMemoryKey(track))
    }
}
