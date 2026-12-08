package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [CustomPhraseEntity::class, PhraseObservationEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class BornoDatabase : RoomDatabase() {
    abstract fun customPhraseDao(): CustomPhraseDao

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

        fun getInstance(context: Context): BornoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BornoDatabase::class.java,
                    "bornokey_db",
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
