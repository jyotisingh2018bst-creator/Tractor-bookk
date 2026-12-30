package com.example.data

import java.math.BigDecimal
import java.math.RoundingMode

/** All allocation arithmetic uses integer paise, avoiding split-payment rounding errors. */
object FarmerPayments {
    const val MAX_ALLOCATIONS = 400
    data class Allocation(val entryId: Long, val paise: Long)
    data class Part(val entryId: Long, val event: PaymentEvent)
    data class Receipt(
        val key: String,
        val farmerName: String,
        val village: String,
        val date: Long,
        val mode: String,
        val amount: Double,
        val entryCount: Int,
        val workLabel: String,
        val parts: List<Part> = emptyList()
    )

    fun paise(value: Double): Long? = runCatching {
        BigDecimal.valueOf(value).movePointRight(2).setScale(0,RoundingMode.HALF_UP).longValueExact()
    }.getOrNull()

    fun inputPaise(raw: String): Long? {
        val amount = HisabInput.amount(raw) ?: return null
        return runCatching {
            BigDecimal.valueOf(amount).movePointRight(2).longValueExact().takeIf { it > 0 }
        }.getOrNull()
    }
    fun format(paise: Long): String = BigDecimal.valueOf(paise,2).stripTrailingZeros().toPlainString()
    fun money(amount: Double): String = paise(amount)?.let { "₹" + format(it) } ?: "₹" + WorkRates.format(amount)

    private fun balance(e: WorkEntryEntity): Long =
        Math.subtractExact(paise(e.totalBill) ?: error("Invalid bill"),paise(e.paidAmount) ?: error("Invalid paid amount"))

    /** Net farmer dues account for any earlier excess payments on individual jobs. */
    fun due(entries: List<WorkEntryEntity>): Long? = runCatching {
        entries.fold(0L) { total, e -> Math.addExact(total,balance(e)) }.coerceAtLeast(0)
    }.getOrNull()

    /** Oldest work first; never modify bill/work data. Null means no valid complete plan. */
    fun allocate(entries: List<WorkEntryEntity>, receivedPaise: Long): List<Allocation>? {
        val due = due(entries) ?: return null
        if(receivedPaise <= 0 || receivedPaise > due) return null
        val plan = mutableListOf<Allocation>()
        var left=receivedPaise
        for(e in entries.sortedWith(compareBy<WorkEntryEntity> { it.date }.thenBy { it.timestamp }.thenBy { it.id })) {
            if(left==0L) break
            val part = minOf(balance(e).coerceAtLeast(0),left)
            if(part>0) { plan.add(Allocation(e.id,part)); left-=part }
            if(plan.size>MAX_ALLOCATIONS) return null
        }
        return plan.takeIf { left==0L }
    }

    /** Aggregate split allocations into one receipt. Individual job history still shows its share. */
    fun receipts(entries: List<WorkEntryEntity>, histories: Map<Long,List<PaymentEvent>>): List<Receipt> =
        entries.flatMap { e -> histories[e.id].orEmpty().map { p -> e to p } }
            .groupBy { (e,p) -> Triple(e.farmerName.trim(),e.village.trim(),p.receiptId ?: p.id) }
            .map { (key,parts) ->
                val event=parts.first().second
                val count=parts.map { it.first.id }.distinct().size
                Receipt(
                    key=key.third + ":" + parts.first().first.id,
                    farmerName=key.first,village=key.second,date=event.date,mode=event.mode,
                    amount=parts.sumOf { it.second.amount },entryCount=count,
                    workLabel=if(count>1) "$count हिसाबों में जमा" else parts.first().first.workType,
                    parts=parts.map { (entry,payment) -> Part(entry.id,payment) }
                )
            }.sortedWith(compareByDescending<Receipt> { it.date }.thenBy { it.key })
}
