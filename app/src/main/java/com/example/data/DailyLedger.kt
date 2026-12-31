package com.example.data

import java.util.Calendar
import java.util.TimeZone

object DailyLedger {
    data class Day(val date: Long, val entries: List<WorkEntryEntity>) {
        val jobs get() = entries.count { !it.isOldDue }
        val minutes get() = entries.sumOf { it.durationMinutes.toLong() }
        val bigha get() = entries.sumOf { it.areaBigha }
        val trolleys get() = entries.sumOf { it.trolleyCount.toLong() }
        val billed get() = entries.filterNot { it.isOldDue }.sumOf { it.totalBill }
        val oldDues get() = entries.filter { it.isOldDue }.sumOf { it.totalBill }
        val paid get() = entries.sumOf { it.paidAmount }
        val due get() = entries.groupBy { it.farmerName.trim() to it.village.trim() }.values.sumOf { (FarmerPayments.due(it) ?: 0L)/100.0 }
    }
    fun dayStart(date: Long, zone: TimeZone = TimeZone.getDefault()) =
        Calendar.getInstance(zone).apply {
            timeInMillis=date
            set(Calendar.HOUR_OF_DAY,0);set(Calendar.MINUTE,0);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0)
        }.timeInMillis
    fun group(entries: List<WorkEntryEntity>, zone: TimeZone=TimeZone.getDefault()): List<Day> =
        entries.groupBy { dayStart(it.date,zone) }.toSortedMap(reverseOrder()).map { (date, records) ->
            Day(date,records.sortedWith(compareByDescending<WorkEntryEntity>{it.date}.thenByDescending{it.timestamp}.thenBy{it.id}))
        }
}
