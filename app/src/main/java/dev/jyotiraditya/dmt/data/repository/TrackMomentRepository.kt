package dev.jyotiraditya.dmt.data.repository

import dev.jyotiraditya.dmt.core.model.Track
import dev.jyotiraditya.dmt.data.source.local.memory.TrackMomentDao
import dev.jyotiraditya.dmt.data.source.local.memory.toDomain
import dev.jyotiraditya.dmt.data.source.local.memory.toEntity
import dev.jyotiraditya.dmt.domain.model.TrackMoment
import dev.jyotiraditya.dmt.domain.model.trackMemoryKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Stores and observes personal bookmarked moments, A-B loops and saved verses in Room. */
@Singleton
class TrackMomentRepository
@Inject
constructor(
    private val dao: TrackMomentDao,
) {
    fun momentsForTrack(track: Track): Flow<List<TrackMoment>> =
        dao.observeForTrack(trackMemoryKey(track)).map { rows -> rows.map { it.toDomain() } }

    fun recentMoments(limit: Int = 50): Flow<List<TrackMoment>> =
        dao.observeRecent(limit).map { rows -> rows.map { it.toDomain() } }

    suspend fun saveMoment(
        track: Track,
        positionMs: Long,
        endMs: Long? = null,
        label: String,
        quote: String = "",
        isVerse: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): Long {
        val cleanedEnd = endMs?.takeIf { it > positionMs }
        val moment =
            TrackMoment(
                trackKey = trackMemoryKey(track),
                trackTitle = track.title,
                artistName = track.artist,
                albumName = track.album,
                positionMs = positionMs.coerceAtLeast(0L),
                endMs = cleanedEnd,
                label = label.trim(),
                quote = quote.trim(),
                isVerse = isVerse,
                createdAtMs = nowMs,
            )
        return dao.insert(moment.toEntity())
    }

    suspend fun deleteMoment(id: Long) {
        dao.deleteById(id)
    }
}
