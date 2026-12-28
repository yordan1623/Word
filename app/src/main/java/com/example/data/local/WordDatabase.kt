package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DocumentEntity::class,
        DocumentRevisionEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class WordDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao
    abstract fun revisionDao(): DocumentRevisionDao

    companion object {
        private const val DB_NAME = "word_studio_local.db"

        @Volatile
        private var instance: WordDatabase? = null

        fun getInstance(context: Context): WordDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    WordDatabase::class.java,
                    DB_NAME
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }

        fun createInMemory(context: Context): WordDatabase {
            return Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                WordDatabase::class.java
            ).allowMainThreadQueries()
                .build()
        }
    }
}
