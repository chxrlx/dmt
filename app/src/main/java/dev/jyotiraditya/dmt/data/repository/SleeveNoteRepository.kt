package dev.jyotiraditya.dmt.data.repository

import dev.jyotiraditya.dmt.core.model.Track
import dev.jyotiraditya.dmt.data.source.local.memory.SleeveNoteDao
import dev.jyotiraditya.dmt.data.source.local.memory.toDomain
import dev.jyotiraditya.dmt.data.source.local.memory.toEntity
import dev.jyotiraditya.dmt.domain.model.Album
import dev.jyotiraditya.dmt.domain.model.SleeveNote
import dev.jyotiraditya.dmt.domain.model.SleeveNoteTarget
import dev.jyotiraditya.dmt.domain.model.albumNoteKey
import dev.jyotiraditya.dmt.domain.model.normalizeSleeveNoteBody
import dev.jyotiraditya.dmt.domain.model.trackNoteKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Stores and observes personal sleeve notes written for albums and individual tracks. */
@Singleton
class SleeveNoteRepository
@Inject
constructor(
    private val dao: SleeveNoteDao,
) {
    fun noteForAlbum(albumId: String): Flow<SleeveNote?> =
        dao.observeByKey(albumNoteKey(albumId)).map { it?.toDomain() }

    fun noteForTrack(track: Track): Flow<SleeveNote?> =
        dao.observeByKey(trackNoteKey(track)).map { it?.toDomain() }

    val allNoteKeys: Flow<Set<String>> =
        dao.observeKeys().map { keys -> keys.toSet() }

    val allNotes: Flow<List<SleeveNote>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    /** Saves an album sleeve note or deletes it when [body] is blank; returns true when saved. */
    suspend fun saveAlbumNote(
        album: Album,
        body: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean = save(
        targetKey = albumNoteKey(album.id),
        targetType = SleeveNoteTarget.ALBUM,
        title = album.name,
        subtitle = album.artist,
        body = body,
        nowMs = nowMs,
    )

    /** Saves a track sleeve note or deletes it when [body] is blank; returns true when saved. */
    suspend fun saveTrackNote(
        track: Track,
        body: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean = save(
        targetKey = trackNoteKey(track),
        targetType = SleeveNoteTarget.TRACK,
        title = track.title,
        subtitle = track.artist,
        body = body,
        nowMs = nowMs,
    )

    suspend fun deleteNote(targetKey: String) {
        dao.deleteByKey(targetKey)
    }

    private suspend fun save(
        targetKey: String,
        targetType: SleeveNoteTarget,
        title: String,
        subtitle: String,
        body: String,
        nowMs: Long,
    ): Boolean {
        val normalized = normalizeSleeveNoteBody(body)
        if (normalized.isEmpty()) {
            dao.deleteByKey(targetKey)
            return false
        }
        dao.upsert(
            SleeveNote(
                targetKey = targetKey,
                targetType = targetType,
                title = title,
                subtitle = subtitle,
                body = normalized,
                updatedAtMs = nowMs,
            ).toEntity(),
        )
        return true
    }
}
