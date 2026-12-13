package dev.jyotiraditya.dmt.data.source.local.memory

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Room entity storing a per-track lyric synchronization offset (in milliseconds). */
@Entity(
    tableName = "lyrics_offsets",
    indices = [Index("updatedAtMs")],
)
data class LyricsOffsetEntity(
    @PrimaryKey val trackKey: String,
    val offsetMs: Long,
    val updatedAtMs: Long,
)
