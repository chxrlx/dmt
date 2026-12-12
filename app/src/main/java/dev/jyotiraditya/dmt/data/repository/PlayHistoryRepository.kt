package dev.jyotiraditya.dmt.data.repository

import dev.jyotiraditya.dmt.data.source.local.memory.PlayHistoryDao
import dev.jyotiraditya.dmt.data.source.local.memory.toDomain
import dev.jyotiraditya.dmt.data.source.local.memory.toEntity
import dev.jyotiraditya.dmt.domain.model.PlayHistoryEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Stores and observes local play history sessions for the Listening Capsule. */
@Singleton
class PlayHistoryRepository
@Inject
constructor(
    private val dao: PlayHistoryDao,
) {
    val allHistory: Flow<List<PlayHistoryEntry>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    suspend fun record(entry: PlayHistoryEntry) {
        dao.insert(entry.toEntity())
    }
}
