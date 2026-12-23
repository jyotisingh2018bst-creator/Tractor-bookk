package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkDao {
    @Query("SELECT * FROM work_entries ORDER BY date DESC, timestamp DESC")
    fun getAllEntries(): Flow<List<WorkEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntry(entry: WorkEntryEntity): Long

    @Update
    suspend fun updateEntry(entry: WorkEntryEntity)

    @Delete
    suspend fun deleteEntry(entry: WorkEntryEntity)

    @Query("DELETE FROM work_entries")
    suspend fun deleteAll()
}
