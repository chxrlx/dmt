package dev.jyotiraditya.dmt.data.source.local.memory

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LyricsOffsetDao {
    @Query("SELECT * FROM lyrics_offsets WHERE trackKey = :trackKey LIMIT 1")
    fun observeByTrackKey(trackKey: String): Flow<LyricsOffsetEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LyricsOffsetEntity)

    @Query("DELETE FROM lyrics_offsets WHERE trackKey = :trackKey")
    suspend fun deleteByTrackKey(trackKey: String)
}
