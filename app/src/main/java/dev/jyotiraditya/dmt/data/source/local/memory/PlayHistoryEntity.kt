package dev.jyotiraditya.dmt.data.source.local.memory

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.jyotiraditya.dmt.domain.model.OutputDeviceKind
import dev.jyotiraditya.dmt.domain.model.PlayHistoryEntry
import dev.jyotiraditya.dmt.domain.model.QualityTier

/** Room entity recording one local listening session for the Listening Capsule. */
@Entity(
    tableName = "play_history",
    indices = [
        Index("playedAtMs"),
        Index("trackKey"),
        Index("artistName"),
        Index("qualityTier"),
    ],
)
data class PlayHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val playedAtMs: Long,
    val hourOfDay: Int,
    val trackKey: String,
    val trackTitle: String,
    val artistName: String,
    val albumName: String,
    val genre: String,
    val listenedMs: Long,
    val trackDurationMs: Long,
    val completed: Boolean,
    val qualityTier: String,
    val outputDeviceId: String,
    val outputDeviceName: String,
    val outputDeviceKind: String,
)

internal fun PlayHistoryEntity.toDomain(): PlayHistoryEntry = PlayHistoryEntry(
    id = id,
    playedAtMs = playedAtMs,
    hourOfDay = hourOfDay,
    trackKey = trackKey,
    trackTitle = trackTitle,
    artistName = artistName,
    albumName = albumName,
    genre = genre,
    listenedMs = listenedMs,
    trackDurationMs = trackDurationMs,
    completed = completed,
    qualityTier = QualityTier.entries.firstOrNull { it.name == qualityTier } ?: QualityTier.LOSSY,
    outputDeviceId = outputDeviceId,
    outputDeviceName = outputDeviceName,
    outputDeviceKind =
        OutputDeviceKind.entries.firstOrNull { it.name == outputDeviceKind }
            ?: OutputDeviceKind.OTHER,
)

internal fun PlayHistoryEntry.toEntity(): PlayHistoryEntity = PlayHistoryEntity(
    id = id,
    playedAtMs = playedAtMs,
    hourOfDay = hourOfDay,
    trackKey = trackKey,
    trackTitle = trackTitle,
    artistName = artistName,
    albumName = albumName,
    genre = genre,
    listenedMs = listenedMs,
    trackDurationMs = trackDurationMs,
    completed = completed,
    qualityTier = qualityTier.name,
    outputDeviceId = outputDeviceId,
    outputDeviceName = outputDeviceName,
    outputDeviceKind = outputDeviceKind.name,
)
