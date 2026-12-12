package dev.jyotiraditya.dmt.data.source.local.memory

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Dedicated Room database for personal musical memory (moments, verses, notes and history). */
@Database(
    entities = [TrackMomentEntity::class, SleeveNoteEntity::class, PlayHistoryEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class UserMemoryDatabase : RoomDatabase() {
    abstract fun trackMoments(): TrackMomentDao

    abstract fun sleeveNotes(): SleeveNoteDao

    abstract fun playHistory(): PlayHistoryDao

    companion object {
        val MIGRATION_1_2: Migration =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `sleeve_notes` (
                            `targetKey` TEXT NOT NULL,
                            `targetType` TEXT NOT NULL,
                            `title` TEXT NOT NULL,
                            `subtitle` TEXT NOT NULL,
                            `body` TEXT NOT NULL,
                            `updatedAtMs` INTEGER NOT NULL,
                            PRIMARY KEY(`targetKey`)
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_sleeve_notes_targetType` ON `sleeve_notes` (`targetType`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_sleeve_notes_updatedAtMs` ON `sleeve_notes` (`updatedAtMs`)",
                    )
                }
            }

        val MIGRATION_2_3: Migration =
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `play_history` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `playedAtMs` INTEGER NOT NULL,
                            `hourOfDay` INTEGER NOT NULL,
                            `trackKey` TEXT NOT NULL,
                            `trackTitle` TEXT NOT NULL,
                            `artistName` TEXT NOT NULL,
                            `albumName` TEXT NOT NULL,
                            `genre` TEXT NOT NULL,
                            `listenedMs` INTEGER NOT NULL,
                            `trackDurationMs` INTEGER NOT NULL,
                            `completed` INTEGER NOT NULL,
                            `qualityTier` TEXT NOT NULL,
                            `outputDeviceId` TEXT NOT NULL,
                            `outputDeviceName` TEXT NOT NULL,
                            `outputDeviceKind` TEXT NOT NULL
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_play_history_playedAtMs` ON `play_history` (`playedAtMs`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_play_history_trackKey` ON `play_history` (`trackKey`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_play_history_artistName` ON `play_history` (`artistName`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_play_history_qualityTier` ON `play_history` (`qualityTier`)",
                    )
                }
            }
    }
}
