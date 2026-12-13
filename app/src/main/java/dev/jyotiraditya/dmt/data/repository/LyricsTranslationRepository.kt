package dev.jyotiraditya.dmt.data.repository

import dev.jyotiraditya.dmt.core.model.Track
import dev.jyotiraditya.dmt.data.source.local.memory.LyricsTranslationDao
import dev.jyotiraditya.dmt.data.source.local.memory.LyricsTranslationEntity
import dev.jyotiraditya.dmt.data.source.local.memory.toDomain
import dev.jyotiraditya.dmt.domain.model.LinkedLyricsTranslation
import dev.jyotiraditya.dmt.domain.model.trackMemoryKey
import dev.jyotiraditya.lyrics.LyricsParser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Stores and observes secondary `.lrc` translations linked to individual tracks. */
@Singleton
class LyricsTranslationRepository
@Inject
constructor(
    private val dao: LyricsTranslationDao,
) {
    fun translationForTrack(track: Track): Flow<LinkedLyricsTranslation?> =
        dao.observeByTrackKey(trackMemoryKey(track)).map { it?.toDomain() }

    /**
     * Parses [rawContent] as lyrics and links it to [track] if it holds at least one singable line.
     * Returns `true` when saved.
     */
    suspend fun linkTranslation(
        track: Track,
        fileName: String,
        rawContent: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val parsed = LyricsParser.parse(rawContent) ?: return false
        if (parsed.lines.none { !it.interlude && it.text.isNotBlank() }) return false
        dao.upsert(
            LyricsTranslationEntity(
                trackKey = trackMemoryKey(track),
                fileName = fileName.trim().ifBlank { "translation.lrc" },
                rawContent = rawContent,
                updatedAtMs = nowMs,
            ),
        )
        return true
    }

    suspend fun unlinkTranslation(track: Track) {
        dao.deleteByTrackKey(trackMemoryKey(track))
    }
}
