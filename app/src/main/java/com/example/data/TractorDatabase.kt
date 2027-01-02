package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [WorkEntryEntity::class], version = 5, exportSchema = false)
abstract class TractorDatabase : RoomDatabase() {
    abstract fun workDao(): WorkDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1,2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE work_entries ADD COLUMN trolleyCount INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2,3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE work_entries ADD COLUMN fieldPhoto TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE work_entries ADD COLUMN fieldLocation TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3,4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE work_entries ADD COLUMN areaBigha REAL NOT NULL DEFAULT 0.0")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4,5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE work_entries ADD COLUMN deletedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE work_entries ADD COLUMN tractorId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE work_entries ADD COLUMN driverId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE work_entries ADD COLUMN customerSignature TEXT NOT NULL DEFAULT ''")
            }
        }
        @Volatile
        private var INSTANCE: TractorDatabase? = null

        fun getDatabase(context: Context): TractorDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    TractorDatabase::class.java,
                    "tractor_book_database"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
