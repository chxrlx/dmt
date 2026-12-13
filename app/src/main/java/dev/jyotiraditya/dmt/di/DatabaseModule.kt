package dev.jyotiraditya.dmt.di

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.jyotiraditya.dmt.data.repository.PreferencesRepository
import dev.jyotiraditya.dmt.data.source.local.memory.LyricsOffsetDao
import dev.jyotiraditya.dmt.data.source.local.memory.LyricsTranslationDao
import dev.jyotiraditya.dmt.data.source.local.memory.PlayHistoryDao
import dev.jyotiraditya.dmt.data.source.local.memory.SleeveNoteDao
import dev.jyotiraditya.dmt.data.source.local.memory.TrackMomentDao
import dev.jyotiraditya.dmt.data.source.local.memory.UserMemoryDatabase
import dev.jyotiraditya.dmt.library.MusicLibrary
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @OptIn(UnstableApi::class)
    @Provides
    @Singleton
    fun musicLibrary(
        @ApplicationContext context: Context,
        settingsRepository: PreferencesRepository,
    ): MusicLibrary = MusicLibrary(
        context = context,
        storedGeneration =
            object : MusicLibrary.GenerationStore {
                override suspend fun get(): Long = settingsRepository.libraryGeneration()

                override suspend fun set(generation: Long) =
                    settingsRepository.setLibraryGeneration(generation)
            },
    )

    @Provides
    @Singleton
    fun userMemoryDatabase(@ApplicationContext context: Context): UserMemoryDatabase =
        Room.databaseBuilder(context, UserMemoryDatabase::class.java, "dmt_user_memory.db")
            .addMigrations(
                UserMemoryDatabase.MIGRATION_1_2,
                UserMemoryDatabase.MIGRATION_2_3,
                UserMemoryDatabase.MIGRATION_3_4,
                UserMemoryDatabase.MIGRATION_4_5,
            )
            .build()

    @Provides
    @Singleton
    fun trackMomentDao(db: UserMemoryDatabase): TrackMomentDao = db.trackMoments()

    @Provides
    @Singleton
    fun sleeveNoteDao(db: UserMemoryDatabase): SleeveNoteDao = db.sleeveNotes()

    @Provides
    @Singleton
    fun playHistoryDao(db: UserMemoryDatabase): PlayHistoryDao = db.playHistory()

    @Provides
    @Singleton
    fun lyricsOffsetDao(db: UserMemoryDatabase): LyricsOffsetDao = db.lyricsOffsets()

    @Provides
    @Singleton
    fun lyricsTranslationDao(db: UserMemoryDatabase): LyricsTranslationDao = db.lyricsTranslations()
}
