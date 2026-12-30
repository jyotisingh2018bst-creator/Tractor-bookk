package com.example.data

import org.junit.Assert.*
import org.junit.Test

class FarmerPaymentsTest {
    private fun entry(id: Long,bill: Double,paid: Double,date: Long = id) = WorkEntryEntity(
        id=id,farmerName="Test Farmer",village="Test Village",mobileNumber="",workType="Rotavator",
        date=date,durationMinutes=60,ratePerHour=bill,totalBill=bill,paidAmount=paid,paymentMode="Cash",timestamp=date
    )

    @Test fun allocatesOldestFirstAndPreservesExactPaise() {
        val old=entry(1,1200.50,200.25)
        val recent=entry(2,900.40,0.0)
        assertEquals(190065L,FarmerPayments.due(listOf(recent,old))!!)
        assertEquals(listOf(FarmerPayments.Allocation(1,100025L),FarmerPayments.Allocation(2,50025L)),
            FarmerPayments.allocate(listOf(recent,old),150050L))
    }

    @Test fun rejectsOverpaymentAndUsesNetDue() {
        val credit=entry(1,100.0,200.0)
        val due=entry(2,1000.0,0.0)
        assertEquals(90000L,FarmerPayments.due(listOf(credit,due))!!)
        assertNull(FarmerPayments.allocate(listOf(credit,due),90001L))
        assertNull(FarmerPayments.allocate(listOf(credit,due),0L))
        assertEquals(listOf(FarmerPayments.Allocation(2,90000L)),FarmerPayments.allocate(listOf(credit,due),90000L))
    }

    @Test fun acceptsHindiDigitsAndAtMostTwoDecimals() {
        assertEquals(120050L,FarmerPayments.inputPaise("१२००.५०")!!)
        assertNull(FarmerPayments.inputPaise("5.123"))
        assertNull(FarmerPayments.inputPaise("-5"))
        assertNull(FarmerPayments.inputPaise("0"))
    }

    @Test fun splitPaymentHasOneReceiptButPerWorkShareRemains() {
        val e1=entry(1,1200.0,1200.0)
        val e2=entry(2,900.0,300.0)
        val a=PaymentEvent("part1",1200.0,"UPI",100L,"receipt1")
        val b=PaymentEvent("part2",300.0,"UPI",100L,"receipt1")
        val history=mapOf(1L to listOf(a),2L to listOf(b))
        val receipts=FarmerPayments.receipts(listOf(e1,e2),history)
        assertEquals(1,receipts.size)
        assertEquals(1500.0,receipts.single().amount,0.001)
        assertEquals(2,receipts.single().entryCount)
        assertEquals(300.0,FarmerPayments.receipts(listOf(e2),history).single().amount,0.001)
        assertEquals(a,PaymentEvent.parse(a.toMap()))
        assertNull(PaymentEvent.parse(a.toMap()-"receiptId")?.receiptId)
    }
}
