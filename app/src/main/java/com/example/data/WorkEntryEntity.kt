package com.example.data

import androidx.room.Entity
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
    val timestamp: Long = System.currentTimeMillis()
)
