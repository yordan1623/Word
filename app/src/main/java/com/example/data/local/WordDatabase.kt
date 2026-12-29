package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        DocumentEntity::class,
        DocumentRevisionEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class WordDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao
    abstract fun revisionDao(): DocumentRevisionDao

    companion object {
        private const val DB_NAME = "word_studio_local.db"

        /**
         * Non-destructive migration from v2 -> v3 preserving all existing documents and revision history.
         * Adds the `academicFormat` metadata column used for APA 7 / Vancouver badges without wiping user data.
         */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE documents ADD COLUMN academicFormat TEXT NOT NULL DEFAULT 'NONE'"
                )
            }
        }

        @Volatile
        private var instance: WordDatabase? = null

        fun getInstance(context: Context): WordDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    WordDatabase::class.java,
                    DB_NAME
                ).addMigrations(MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }

        fun createInMemory(context: Context): WordDatabase {
            return Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                WordDatabase::class.java
            ).addMigrations(MIGRATION_2_3)
                .allowMainThreadQueries()
                .build()
        }
    }
}
