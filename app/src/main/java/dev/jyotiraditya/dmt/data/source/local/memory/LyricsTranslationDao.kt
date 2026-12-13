package dev.jyotiraditya.dmt.data.source.local.memory

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LyricsTranslationDao {
    @Query("SELECT * FROM lyrics_translations WHERE trackKey = :trackKey LIMIT 1")
    fun observeByTrackKey(trackKey: String): Flow<LyricsTranslationEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LyricsTranslationEntity)

    @Query("DELETE FROM lyrics_translations WHERE trackKey = :trackKey")
    suspend fun deleteByTrackKey(trackKey: String)
}
