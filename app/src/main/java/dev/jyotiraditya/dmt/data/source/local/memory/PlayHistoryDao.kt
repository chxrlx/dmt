package dev.jyotiraditya.dmt.data.source.local.memory

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PlayHistoryDao {
    @Insert
    suspend fun insert(entity: PlayHistoryEntity): Long

    @Query("SELECT * FROM play_history ORDER BY playedAtMs DESC")
    fun observeAll(): Flow<List<PlayHistoryEntity>>
}
