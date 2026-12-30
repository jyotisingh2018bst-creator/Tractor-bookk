package com.example.data

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.PrimaryKey

@Entity(tableName = "work_entries")
data class WorkEntryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val farmerName: String,
    val village: String,
    val mobileNumber: String,
    val workType: String, // Rotavator, Cultivator, Harrow, Trolley, Plough, Thresher, Custom
    val date: Long, // epoch millis
    val durationMinutes: Int,
    val ratePerHour: Double,
    val totalBill: Double,
    val paidAmount: Double,
    val paymentMode: String, // Cash, UPI, Pending
    val notes: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    // Zero identifies legacy/hourly work; positive values are explicit trolley units.
    @ColumnInfo(defaultValue = "0") val trolleyCount: Int = 0,
    @ColumnInfo(defaultValue = "''") val fieldPhoto: String = "",
    @ColumnInfo(defaultValue = "''") val fieldLocation: String = ""
)


// Keep presentation consistent without adding extra Room fields.
val WorkEntryEntity.isCountedTrolley: Boolean get() = workType == "Trolley" && trolleyCount > 0
fun WorkEntryEntity.quantityLabel(): String = if (isCountedTrolley) "$trolleyCount trolley" else "${durationMinutes / 60}h ${durationMinutes % 60}m"
fun WorkEntryEntity.rateUnit(): String = if (isCountedTrolley) "trolley" else "hr"
