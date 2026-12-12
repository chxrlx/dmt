package dev.jyotiraditya.dmt.data.source.local.memory

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.jyotiraditya.dmt.domain.model.TrackMoment

/** Room entity storing a user-bookmarked moment, A-B fragment or lyric verse. */
@Entity(
    tableName = "track_moments",
    indices = [Index("trackKey"), Index("createdAtMs")],
)
data class TrackMomentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val trackKey: String,
    val trackTitle: String,
    val artistName: String,
    val albumName: String,
    val positionMs: Long,
    val endMs: Long? = null,
    val label: String,
    val quote: String = "",
    val isVerse: Boolean = false,
    val createdAtMs: Long = 0L,
)

internal fun TrackMomentEntity.toDomain(): TrackMoment = TrackMoment(
    id = id,
    trackKey = trackKey,
    trackTitle = trackTitle,
    artistName = artistName,
    albumName = albumName,
    positionMs = positionMs,
    endMs = endMs,
    label = label,
    quote = quote,
    isVerse = isVerse,
    createdAtMs = createdAtMs,
)

internal fun TrackMoment.toEntity(): TrackMomentEntity = TrackMomentEntity(
    id = id,
    trackKey = trackKey,
    trackTitle = trackTitle,
    artistName = artistName,
    albumName = albumName,
    positionMs = positionMs,
    endMs = endMs,
    label = label,
    quote = quote,
    isVerse = isVerse,
    createdAtMs = createdAtMs,
)
