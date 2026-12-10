package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CustomPhraseEntity::class,
        PhraseObservationEntity::class,
        ClipboardClipEntity::class,
        PersonalWordEntity::class,
        PersonalBigramEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class BornoDatabase : RoomDatabase() {
    abstract fun customPhraseDao(): CustomPhraseDao
    abstract fun clipboardClipDao(): ClipboardClipDao
    abstract fun personalDictionaryDao(): PersonalDictionaryDao

    companion object {
        @Volatile
        private var INSTANCE: BornoDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE custom_phrases ADD COLUMN isAutoLearned INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS phrase_observations (
                        normalizedPhrase TEXT NOT NULL PRIMARY KEY,
                        rawShortcut TEXT NOT NULL,
                        category TEXT NOT NULL,
                        count INTEGER NOT NULL DEFAULT 1,
                        promoted INTEGER NOT NULL DEFAULT 0,
                        lastSeenAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS clipboard_clips (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        text TEXT NOT NULL,
                        isPinned INTEGER NOT NULL DEFAULT 0,
                        isSensitive INTEGER NOT NULL DEFAULT 0,
                        timestampMs INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS personal_words (
                        normalizedWord TEXT NOT NULL PRIMARY KEY,
                        displayWord TEXT NOT NULL,
                        frequency INTEGER NOT NULL DEFAULT 1,
                        isCustomWord INTEGER NOT NULL DEFAULT 0,
                        lastUsedAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS personal_bigrams (
                        contextKey TEXT NOT NULL,
                        nextWord TEXT NOT NULL,
                        count INTEGER NOT NULL DEFAULT 1,
                        lastUsedAt INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(contextKey, nextWord)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): BornoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BornoDatabase::class.java,
                    "bornokey_db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
