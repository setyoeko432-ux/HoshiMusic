package com.naomi.hoshimusic.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [SongEntity::class, LyricsCacheEntity::class, TranslationOverrideEntity::class, SongAiTags::class, ListeningHistoryEntity::class], 
    version = 14, 
    exportSchema = true
)
abstract class HoshiDatabase : RoomDatabase() {
    abstract fun musicDao(): MusicDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun translationOverrideDao(): TranslationOverrideDao
    abstract fun aiTagsDao(): AiTagsDao
    abstract fun listeningHistoryDao(): ListeningHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: HoshiDatabase? = null

        // [FIX-BUG6] Add missing migration steps for version gaps that caused
        // IllegalStateException crashes on devices upgrading from early builds.
        // These are intentional no-ops: the schema did not change between these
        // versions, but Room requires a registered Migration for every hop.
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) { /* no schema change */ }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) { /* no schema change */ }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) { /* no schema change */ }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) { /* no schema change */ }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE songs ADD COLUMN metadataScanStatus TEXT NOT NULL DEFAULT 'PENDING'")
                db.execSQL("ALTER TABLE songs ADD COLUMN metadataFailureReason TEXT")
                db.execSQL("ALTER TABLE songs ADD COLUMN metadataScannedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Bridge the gap from V10 (Standard Player) to V11 (Workbench support)
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `translation_overrides` (
                        `mediaId` TEXT NOT NULL, 
                        `timestampMs` INTEGER NOT NULL, 
                        `correctedText` TEXT NOT NULL, 
                        `lastUpdatedMs` INTEGER NOT NULL, 
                        PRIMARY KEY(`mediaId`, `timestampMs`)
                    )
                """.trimIndent())
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE songs ADD COLUMN container TEXT")
                db.execSQL("ALTER TABLE songs ADD COLUMN codec TEXT")
                db.execSQL("ALTER TABLE songs ADD COLUMN detectionSource TEXT NOT NULL DEFAULT 'UNKNOWN'")
                db.execSQL("ALTER TABLE songs ADD COLUMN isFormatVerified INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE songs ADD COLUMN detectedLanguage TEXT NOT NULL DEFAULT 'UNKNOWN'")
                db.execSQL("ALTER TABLE songs ADD COLUMN romanizedTitle TEXT")
                db.execSQL("ALTER TABLE songs ADD COLUMN romanizedArtist TEXT")
                db.execSQL("ALTER TABLE songs ADD COLUMN languageOverride TEXT")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE songs ADD COLUMN analyzedGainDb REAL")
                db.execSQL("ALTER TABLE songs ADD COLUMN analyzedPeakDb REAL")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Tambah kolom status analisis loudness dengan default 'PENDING'
                db.execSQL("ALTER TABLE songs ADD COLUMN analysisStatus TEXT NOT NULL DEFAULT 'PENDING'")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Add indices for performance optimization
                db.execSQL("CREATE INDEX IF NOT EXISTS index_translation_overrides_mediaId ON translation_overrides(mediaId)")
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `song_ai_tags` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `songMediaId` TEXT NOT NULL,
                        `predictedGenre` TEXT,
                        `genreConfidence` REAL,
                        `bpmDetected` INTEGER,
                        `keyDetected` TEXT,
                        `modelVersion` TEXT DEFAULT '1.0.0',
                        `analysisStatus` TEXT NOT NULL DEFAULT 'PENDING',
                        `analyzedAtMs` INTEGER NOT NULL DEFAULT 0,
                        `isOffline` INTEGER NOT NULL DEFAULT 1,
                        FOREIGN KEY(`songMediaId`) REFERENCES `songs`(`mediaId`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_ai_tags_songMediaId` ON `song_ai_tags` (`songMediaId`)")
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `listening_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `mediaId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `genre` TEXT NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `playedAtMs` INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_history_playedAtMs` ON `listening_history` (`playedAtMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_history_mediaId` ON `listening_history` (`mediaId`)")
            }
        }

        fun getDatabase(context: Context): HoshiDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    HoshiDatabase::class.java,
                    "hoshi_music_db"
                )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14)
                // Hapus destructive migration untuk melindungi statistik pengguna
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
