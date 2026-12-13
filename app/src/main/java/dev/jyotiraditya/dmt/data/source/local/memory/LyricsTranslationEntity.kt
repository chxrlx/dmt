package dev.jyotiraditya.dmt.data.source.local.memory

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.jyotiraditya.dmt.domain.model.LinkedLyricsTranslation

/** Room entity storing a user-linked secondary `.lrc` translation keyed per track. */
@Entity(
    tableName = "lyrics_translations",
    indices = [Index("updatedAtMs")],
)
data class LyricsTranslationEntity(
    @PrimaryKey val trackKey: String,
    val fileName: String,
    val rawContent: String,
    val updatedAtMs: Long,
)

internal fun LyricsTranslationEntity.toDomain(): LinkedLyricsTranslation = LinkedLyricsTranslation(
    trackKey = trackKey,
    fileName = fileName,
    rawContent = rawContent,
    updatedAtMs = updatedAtMs,
)
