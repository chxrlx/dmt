package dev.jyotiraditya.dmt.data.source.local.memory

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SleeveNoteDao {
    @Query("SELECT * FROM sleeve_notes WHERE targetKey = :targetKey LIMIT 1")
    fun observeByKey(targetKey: String): Flow<SleeveNoteEntity?>

    @Query("SELECT * FROM sleeve_notes ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<SleeveNoteEntity>>

    @Query("SELECT targetKey FROM sleeve_notes")
    fun observeKeys(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SleeveNoteEntity)

    @Query("DELETE FROM sleeve_notes WHERE targetKey = :targetKey")
    suspend fun deleteByKey(targetKey: String)
}
