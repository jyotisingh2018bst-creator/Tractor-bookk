package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [WorkEntryEntity::class], version = 1, exportSchema = false)
abstract class TractorDatabase : RoomDatabase() {
    abstract fun workDao(): WorkDao

    companion object {
        @Volatile
        private var INSTANCE: TractorDatabase? = null

        fun getDatabase(context: Context): TractorDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    TractorDatabase::class.java,
                    "tractor_book_database"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
