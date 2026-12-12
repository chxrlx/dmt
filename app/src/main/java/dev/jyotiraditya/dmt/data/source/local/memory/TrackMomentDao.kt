package dev.jyotiraditya.dmt.data.source.local.memory

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackMomentDao {
    @Query("SELECT * FROM track_moments WHERE trackKey = :trackKey ORDER BY positionMs ASC, createdAtMs DESC")
    fun observeForTrack(trackKey: String): Flow<List<TrackMomentEntity>>

    @Query("SELECT * FROM track_moments ORDER BY createdAtMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<TrackMomentEntity>>

    @Insert
    suspend fun insert(entity: TrackMomentEntity): Long

    @Query("DELETE FROM track_moments WHERE id = :id")
    suspend fun deleteById(id: Long)
}
