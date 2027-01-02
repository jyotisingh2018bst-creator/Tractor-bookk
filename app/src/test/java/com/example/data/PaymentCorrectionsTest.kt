package com.example.data

import org.junit.Assert.*
import org.junit.Test

class PaymentCorrectionsTest {
    private fun work(id:Long,bill:Double,paid:Double) = WorkEntryEntity(
        id=id,farmerName="Farmer",village="Village",mobileNumber="",workType="Kani",
        date=id,durationMinutes=60,ratePerHour=bill,totalBill=bill,paidAmount=paid,paymentMode="Cash",timestamp=id)
    private val a=PaymentEvent("a",500.0,"Cash",100L,"group")
    private val b=PaymentEvent("b",300.0,"Cash",100L,"group")
    private val other=PaymentEvent("other",100.0,"UPI",200L)
    private val entries=listOf(work(1,600.0,600.0),work(2,1000.0,300.0),work(3,500.0,0.0))
    private val histories=mapOf(1L to listOf(a,other),2L to listOf(b))
    private fun receipt()=FarmerPayments.receipts(entries,histories).first { it.parts.any { p->p.event.id=="a" } }

    @Test fun smallerReceiptUpdatesAllPartsAndLeavesOtherPaymentUnchanged() {
        val result=PaymentCorrections.plan(entries,histories,receipt(),55000L,"UPI",300L,"rev")!!.associateBy{it.entryId}
        assertEquals(60000L,result[1L]!!.paidPaise)
        assertEquals(5000L,result[2L]!!.paidPaise)
        assertEquals(other,result[1L]!!.payments.first { it.id=="other" })
        assertEquals(500.0,result[1L]!!.payments.first { it.id=="a" }.amount,0.001)
        assertEquals(50.0,result[2L]!!.payments.single().amount,0.001)
        assertTrue(result.values.flatMap { it.payments }.filter { it.receiptId=="group" }.all{it.mode=="UPI" && it.date==300L && it.revision=="rev"})
        assertEquals(65000L,result.values.sumOf { it.paidPaise })
    }

    @Test fun increaseUsesRemainingDuesAndKeepsReceiptGroup() {
        val result=PaymentCorrections.plan(entries,histories,receipt(),170000L,"Cash",100L,"rev")!!.associateBy{it.entryId}
        assertEquals(60000L,result[1L]!!.paidPaise)
        assertEquals(100000L,result[2L]!!.paidPaise)
        assertEquals(20000L,result[3L]!!.paidPaise)
        assertEquals(1700.0,result.values.flatMap { it.payments }.filter { it.receiptId=="group" }.sumOf { it.amount },0.001)
        assertNull(PaymentCorrections.plan(entries,histories,receipt(),210001L,"Cash",100L,"rev"))
    }

    @Test fun editModeAndDateOnlyRetainsAllocationAndLegacyTotals() {
        val result=PaymentCorrections.plan(entries,histories,receipt(),80000L,"UPI",400L,"rev")!!.associateBy{it.entryId}
        assertEquals(60000L,result[1L]!!.paidPaise)
        assertEquals(30000L,result[2L]!!.paidPaise)
        assertEquals(400L,result[1L]!!.payments.first { it.id=="a" }.date)
        assertEquals("UPI",result[2L]!!.payments.single().mode)
        assertEquals(2,result.size)
    }

    @Test fun staleReceiptRejectsAndDoesNotReplaceOtherPayments() {
        val changed=histories + (1L to listOf(a.copy(revision="another-device"),other))
        assertNull(PaymentCorrections.plan(entries,changed,receipt(),80000L,"Cash",100L,"rev"))
    }

    @Test fun individualPaymentCanBeCorrectedWithLegacyPaidAmountUntouched() {
        val e=work(4,1000.0,400.25)
        val event=PaymentEvent("one",300.25,"Cash",100L)
        val hs=mapOf(4L to listOf(event))
        val r=FarmerPayments.receipts(listOf(e),hs).single()
        val change=PaymentCorrections.plan(listOf(e),hs,r,15050L,"UPI",150L,"rev")!!.single()
        assertEquals(25050L,change.paidPaise)
        assertEquals(150.5,change.payments.single().amount,0.001)
        assertEquals("one",change.payments.single().id)
        assertEquals(change.payments.single(),PaymentEvent.parse(change.payments.single().toMap()))
    }
    @Test fun reductionCanClearOneAllocationWithoutDeletingWork() {
        val result=PaymentCorrections.plan(entries,histories,receipt(),40000L,"Cash",100L,"rev")!!.associateBy{it.entryId}
        assertEquals(50000L,result[1L]!!.paidPaise)
        assertEquals(0L,result[2L]!!.paidPaise)
        assertTrue(result[2L]!!.payments.isEmpty())
    }

    @Test fun explicitDeleteRestoresDueAndKeepsUnrelatedPayment(){
        val result=PaymentCorrections.plan(entries,histories,receipt(),0L,"Cash",100L,"delete",true)!!.associateBy{it.entryId}
        assertEquals(10000L,result[1L]!!.paidPaise)
        assertEquals(listOf(other),result[1L]!!.payments)
        assertEquals(0L,result[2L]!!.paidPaise)
        assertTrue(result[2L]!!.payments.isEmpty())
        assertNull(PaymentCorrections.plan(entries,histories,receipt(),0L,"Cash",100L,"edit"))
        assertNull(PaymentCorrections.plan(entries,histories+(1L to listOf(a.copy(revision="changed"),other)),receipt(),0L,"Cash",100L,"delete",true))
    }
}

