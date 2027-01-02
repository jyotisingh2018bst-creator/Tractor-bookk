package com.example.data

import java.util.UUID

/** One receipt correction, with exact paise arithmetic and no changes to unrelated
 * payments, legacy paid totals, or work details. */
object PaymentCorrections {
    data class Change(val entryId: Long, val paidPaise: Long, val mode: String, val payments: List<PaymentEvent>)

    fun originalPaise(receipt: FarmerPayments.Receipt): Long? = runCatching {
        require(receipt.parts.isNotEmpty())
        receipt.parts.fold(0L) { sum, part ->
            Math.addExact(sum, FarmerPayments.paise(part.event.amount)?.takeIf { it > 0 } ?: error("Invalid payment"))
        }
    }.getOrNull()

    fun plan(
        entries: List<WorkEntryEntity>,
        histories: Map<Long,List<PaymentEvent>>,
        receipt: FarmerPayments.Receipt,
        receivedPaise: Long,
        mode: String,
        date: Long,
        revision: String,
        deleting:Boolean=false
    ): List<Change>? = runCatching {
        require((receivedPaise > 0 && !deleting || receivedPaise==0L && deleting) && mode in listOf("Cash","UPI") && date > 0 && revision.isNotBlank())
        val original = originalPaise(receipt) ?: error("Missing payment")
        val source = receipt.parts.associateBy { it.entryId }
        require(source.size == receipt.parts.size)
        val groupId = receipt.parts.first().event.receiptId
        require(receipt.parts.all { it.event.receiptId == groupId })
        require(groupId != null || source.size == 1)

        val byId = entries.associateBy { it.id }
        require(byId.size == entries.size)
        // Exact original events, including revision, must still be present. A
        // competing edit changes every surviving allocation's revision.
        for ((id, part) in source) {
            val e = byId[id] ?: error("Work record removed")
            require(e.farmerName.trim() == receipt.farmerName && e.village.trim() == receipt.village)
            val events = histories[id].orEmpty()
            require(events.count { it.id == part.event.id } == 1 && events.any { it == part.event })
        }
        val sorted = entries.filter { it.farmerName.trim()==receipt.farmerName && it.village.trim()==receipt.village }
            .sortedWith(compareBy<WorkEntryEntity> { it.date }.thenBy { it.timestamp }.thenBy { it.id })
        val allocated = linkedMapOf<Long,Long>()
        // Keep as much of the previous allocation as possible. When reducing,
        // remove the newest job's share first, rather than rewriting other receipts.
        if (groupId == null) {
            allocated[source.keys.single()] = receivedPaise
        } else {
            var left = minOf(original,receivedPaise)
            for (entry in sorted) {
                val old = source[entry.id]?.event ?: continue
                val share = minOf(left,FarmerPayments.paise(old.amount) ?: error("Invalid old amount"))
                if (share > 0) allocated[entry.id] = share
                left -= share
            }
            require(left == 0L)
            if (receivedPaise > original) {
                val extra = Math.subtractExact(receivedPaise,original)
                val plan = FarmerPayments.allocate(sorted,extra) ?: error("Amount exceeds available dues")
                for (a in plan) allocated[a.entryId] = Math.addExact(allocated[a.entryId] ?: 0L,a.paise)
            }
        }
        val changed = source.keys + allocated.keys
        require(changed.size in 1..FarmerPayments.MAX_ALLOCATIONS)
        require(allocated.values.fold(0L,Math::addExact) == receivedPaise)
        changed.map { id ->
            val entry = byId[id] ?: error("Missing work record")
            val prior = source[id]?.event
            val before = histories[id].orEmpty()
            require(before.map { it.id }.distinct().size == before.size)
            val paid = FarmerPayments.paise(entry.paidAmount) ?: error("Invalid paid total")
            val removed = prior?.let { FarmerPayments.paise(it.amount) ?: error("Invalid payment") } ?: 0L
            val amount = allocated[id] ?: 0L
            val base = Math.subtractExact(paid,removed)
            require(base >= 0L)
            val afterPaid = Math.addExact(base,amount)
            val after = before.filterNot { it.id == prior?.id }.toMutableList()
            if (amount > 0L) {
                val eventId = prior?.id ?: UUID.nameUUIDFromBytes("$revision:$id".toByteArray(Charsets.UTF_8)).toString()
                after.add(PaymentEvent(eventId,amount/100.0,mode,date,groupId,revision))
            }
            val lastMode = after.maxWithOrNull(compareBy<PaymentEvent> { it.date }.thenBy { it.id })?.mode ?: entry.paymentMode
            Change(id,afterPaid,lastMode,after)
        }
    }.getOrNull()
}
