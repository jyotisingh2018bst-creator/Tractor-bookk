package com.example.data

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar
import java.util.TimeZone

/** Reports use device-local calendar days, with an inclusive start and exclusive end.
 * Work uses job date; collection uses actual payment event date, not job date. */
object LedgerReports {
    enum class Period { WEEK, MONTH, YEAR }
    data class Window(val start: Long, val endExclusive: Long) {
        init { require(start < endExclusive) }
        fun contains(date: Long) = date >= start && date < endExclusive
    }
    data class WorkBreakdown(val workType: String, val jobs: Int, val minutes: Long,
        val bigha: Double, val trolleys: Long, val billed: Double)
    data class Report(
        val jobs: Int,
        val farmers: Int,
        val minutes: Long,
        val bigha: Double,
        val trolleys: Long,
        val billed: Double,
        val workPaid: Double,
        val workDue: Double,
        val workAdvance: Double,
        val undatedWorkPayments: Double,
        val workTypes: List<WorkBreakdown>,
        val received: Double,
        val cash: Double,
        val online: Double,
        val paymentCount: Int,
        val diesel: Double,
        val dieselLitres: Double,
        val receivedMinusDiesel: Double,
        val oldDuesAdded: Double = 0.0
    )

    fun window(period: Period, offset: Int, now: Long = System.currentTimeMillis(),
        zone: TimeZone = TimeZone.getDefault()): Window {
        val cal = Calendar.getInstance(zone).apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY,0); set(Calendar.MINUTE,0); set(Calendar.SECOND,0); set(Calendar.MILLISECOND,0)
        }
        when (period) {
            Period.WEEK -> {
                // Always Monday through Sunday, even if device locale starts on Sunday.
                val daysSinceMonday=(cal.get(Calendar.DAY_OF_WEEK)-Calendar.MONDAY+7)%7
                cal.add(Calendar.DAY_OF_YEAR,-daysSinceMonday)
                cal.add(Calendar.WEEK_OF_YEAR,offset)
            }
            Period.MONTH -> {
                cal.set(Calendar.DAY_OF_MONTH,1)
                cal.add(Calendar.MONTH,offset)
            }
            Period.YEAR -> {
                cal.set(Calendar.DAY_OF_YEAR,1)
                cal.add(Calendar.YEAR,offset)
            }
        }
        val start=cal.timeInMillis
        when(period) {
            Period.WEEK -> cal.add(Calendar.WEEK_OF_YEAR,1)
            Period.MONTH -> cal.add(Calendar.MONTH,1)
            Period.YEAR -> cal.add(Calendar.YEAR,1)
        }
        return Window(start,cal.timeInMillis)
    }

    private fun money(value: Double): BigDecimal =
        if(value.isFinite()) BigDecimal.valueOf(value).setScale(2,RoundingMode.HALF_UP) else BigDecimal.ZERO
    private fun <T> sumMoney(items: Iterable<T>, value: (T)->Double): BigDecimal =
        items.fold(BigDecimal.ZERO) { sum,item -> sum.add(money(value(item))) }

    private fun <T> sumQuantity(items: Iterable<T>, value: (T)->Double): Double =
        items.fold(BigDecimal.ZERO) { total,item ->
            val amount=value(item)
            if(amount.isFinite()) total.add(BigDecimal.valueOf(amount)) else total
        }.toDouble()

    fun calculate(window: Window, entries: List<WorkEntryEntity>, histories: Map<Long,List<PaymentEvent>>,
        expenses: List<DieselExpense>): Report {
        val records = entries.filter { window.contains(it.date) }
        val work = records.filterNot { it.isOldDue }
        val groups = records.groupBy { it.farmerName.trim() to it.village.trim() }
        val bills = sumMoney(work) { it.totalBill }
        val paid = sumMoney(records) { it.paidAmount }
        val workBalances = groups.values.map { group -> sumMoney(group){it.totalBill}.subtract(sumMoney(group){it.paidAmount}) }
        val due = workBalances.fold(BigDecimal.ZERO) { acc,balance -> acc.add(balance.max(BigDecimal.ZERO)) }
        val advance = workBalances.fold(BigDecimal.ZERO) { acc,balance -> acc.add(balance.negate().max(BigDecimal.ZERO)) }
        val undated = records.fold(BigDecimal.ZERO) { acc,e ->
            acc.add(money(e.paidAmount).subtract(sumMoney(histories[e.id].orEmpty()){it.amount}).max(BigDecimal.ZERO))
        }
        val breakdown = work.groupBy { it.workType }.map { (type,list) ->
            WorkBreakdown(type,list.size,list.sumOf { it.durationMinutes.toLong() },
                sumQuantity(list) { it.areaBigha },list.sumOf { it.trolleyCount.toLong() },sumMoney(list){it.totalBill}.toDouble())
        }.sortedWith(compareByDescending<WorkBreakdown> { it.billed }.thenBy { it.workType })
        val payments = entries.flatMap { e ->
            histories[e.id].orEmpty().filter { p -> p.amount.isFinite() && p.amount>0 && window.contains(p.date) && p.mode in listOf("Cash","UPI") }
                .map { p -> e.id to p }
        }
        val cash=sumMoney(payments.filter { it.second.mode=="Cash" }){it.second.amount}
        val online=sumMoney(payments.filter { it.second.mode=="UPI" }){it.second.amount}
        val received=cash.add(online)
        val paymentCount=payments.map { (id,p) -> p.receiptId?.let { "receipt:$it" } ?: "entry:$id:${p.id}" }.distinct().size
        val dieselEntries=expenses.filter { window.contains(it.date) }
        val diesel=sumMoney(dieselEntries){it.amount}
        return Report(work.size,work.map { it.farmerName.trim() to it.village.trim() }.distinct().size,work.sumOf { it.durationMinutes.toLong() },
            sumQuantity(work) { it.areaBigha },work.sumOf { it.trolleyCount.toLong() },
            bills.toDouble(),paid.toDouble(),due.toDouble(),advance.toDouble(),undated.toDouble(),breakdown,
            received.toDouble(),cash.toDouble(),online.toDouble(),paymentCount,diesel.toDouble(),
            sumQuantity(dieselEntries) { it.liters },received.subtract(diesel).toDouble(),sumMoney(records.filter { it.isOldDue }) { it.totalBill }.toDouble())
    }
}
