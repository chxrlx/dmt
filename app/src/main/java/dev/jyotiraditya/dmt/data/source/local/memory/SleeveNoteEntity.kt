package dev.jyotiraditya.dmt.data.source.local.memory

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.jyotiraditya.dmt.domain.model.SleeveNote
import dev.jyotiraditya.dmt.domain.model.SleeveNoteTarget

/** Room entity storing a personal sleeve note keyed by album or track target. */
@Entity(
    tableName = "sleeve_notes",
    indices = [Index("targetType"), Index("updatedAtMs")],
)
data class SleeveNoteEntity(
    @PrimaryKey val targetKey: String,
    val targetType: String,
    val title: String,
    val subtitle: String,
    val body: String,
    val updatedAtMs: Long,
)

internal fun SleeveNoteEntity.toDomain(): SleeveNote = SleeveNote(
    targetKey = targetKey,
    targetType =
        SleeveNoteTarget.entries.firstOrNull { it.name == targetType } ?: SleeveNoteTarget.TRACK,
    title = title,
    subtitle = subtitle,
    body = body,
    updatedAtMs = updatedAtMs,
)

internal fun SleeveNote.toEntity(): SleeveNoteEntity = SleeveNoteEntity(
    targetKey = targetKey,
    targetType = targetType.name,
    title = title,
    subtitle = subtitle,
    body = body,
    updatedAtMs = updatedAtMs,
)
