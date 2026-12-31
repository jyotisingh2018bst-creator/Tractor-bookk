package com.example.data

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class LedgerReportsTest {
    private val india=TimeZone.getTimeZone("Asia/Kolkata")
    private fun at(y:Int,m:Int,d:Int,h:Int=0,zone:TimeZone=india): Long =
        Calendar.getInstance(zone).apply { clear(); set(y,m-1,d,h,0,0) }.timeInMillis
    private fun work(id:Long,date:Long,bill:Double,paid:Double,farmer:String="A",minutes:Int=60,
        bigha:Double=0.0,trolley:Int=0,type:String="Rotavator") = WorkEntryEntity(
        id=id,farmerName=farmer,village="Village",mobileNumber="",workType=type,date=date,
        durationMinutes=minutes,ratePerHour=bill,totalBill=bill,paidAmount=paid,paymentMode="Cash",
        timestamp=date,trolleyCount=trolley,areaBigha=bigha
    )

    @Test fun mondayWeekCrossesYearAndIncludesSunday() {
        val w=LedgerReports.window(LedgerReports.Period.WEEK,0,at(2026,12,31,13),india)
        assertEquals(at(2026,12,28),w.start)
        assertEquals(at(2027,1,4),w.endExclusive)
        assertTrue(w.contains(at(2027,1,3,23)))
        assertFalse(w.contains(at(2027,1,4)))
        assertEquals(at(2026,12,21),LedgerReports.window(LedgerReports.Period.WEEK,-1,at(2026,12,31),india).start)
        assertEquals(at(2026,12,28),LedgerReports.window(LedgerReports.Period.WEEK,0,at(2027,1,3),india).start)
    }

    @Test fun monthAndYearNavigationUseCalendarBoundaries() {
        val feb=LedgerReports.window(LedgerReports.Period.MONTH,0,at(2024,2,29,15),india)
        assertEquals(at(2024,2,1),feb.start)
        assertEquals(at(2024,3,1),feb.endExclusive)
        val prev=LedgerReports.window(LedgerReports.Period.MONTH,-1,at(2027,1,12),india)
        assertEquals(at(2026,12,1),prev.start)
        assertEquals(at(2027,1,1),prev.endExclusive)
        val year=LedgerReports.window(LedgerReports.Period.YEAR,-1,at(2027,1,2),india)
        assertEquals(at(2026,1,1),year.start)
        assertEquals(at(2027,1,1),year.endExclusive)
    }

    @Test fun localCalendarUsesDaylightSavingBoundaries() {
        val ny=TimeZone.getTimeZone("America/New_York")
        val week=LedgerReports.window(LedgerReports.Period.WEEK,0,at(2026,3,8,12,ny),ny)
        assertEquals(at(2026,3,2,0,ny),week.start)
        assertEquals(at(2026,3,9,0,ny),week.endExclusive)
        assertEquals(167L*3600000L,week.endExclusive-week.start)
    }

    @Test fun reportsUseWorkDateAndPaymentDateSeparatelyAndCountSplitReceiptOnce() {
        val w=LedgerReports.window(LedgerReports.Period.MONTH,0,at(2026,12,31),india)
        val old=work(1,at(2026,11,20),1000.0,600.0)
        val a=work(2,at(2026,12,2),1200.0,300.0)
        val b=work(3,at(2026,12,15),800.0,100.0,minutes=0,trolley=2,type="Trolley")
        val c=work(4,at(2026,12,20),500.0,50.0,farmer="B",minutes=0,bigha=1.5,type="Kani")
        val next=work(5,at(2027,1,1),1000.0,100.0)
        val histories=mapOf(
            1L to listOf(PaymentEvent("p1",400.0,"Cash",at(2026,12,2),"r"),PaymentEvent("p2",200.0,"UPI",at(2026,11,30))),
            2L to listOf(PaymentEvent("p3",300.0,"Cash",at(2026,12,2),"r")),
            3L to listOf(PaymentEvent("p4",100.0,"UPI",at(2027,1,1))),
            5L to listOf(PaymentEvent("p5",100.0,"UPI",at(2026,12,28)))
        )
        val diesel=listOf(DieselExpense(1,at(2026,12,2),200.0,2.0,""),DieselExpense(2,at(2027,1,1),50.0,0.5,""))
        val r=LedgerReports.calculate(w,listOf(old,a,b,c,next),histories,diesel)
        assertEquals(3,r.jobs)
        assertEquals(2,r.farmers)
        assertEquals(60L,r.minutes)
        assertEquals(2L,r.trolleys)
        assertEquals(1.5,r.bigha,0.001)
        assertEquals(2500.0,r.billed,0.001)
        assertEquals(450.0,r.workPaid,0.001)
        assertEquals(2050.0,r.workDue,0.001)
        assertEquals(50.0,r.undatedWorkPayments,0.001)
        assertEquals(700.0,r.cash,0.001)
        assertEquals(100.0,r.online,0.001)
        assertEquals(800.0,r.received,0.001)
        assertEquals(2,r.paymentCount)
        assertEquals(200.0,r.diesel,0.001)
        assertEquals(2.0,r.dieselLitres,0.001)
        assertEquals(600.0,r.receivedMinusDiesel,0.001)
        assertEquals(3,r.workTypes.size)
    }

    @Test fun creditsFromDifferentFarmersDoNotHideOutstandingDues() {
        val now=at(2026,12,3)
        val w=LedgerReports.window(LedgerReports.Period.YEAR,0,now,india)
        val r=LedgerReports.calculate(w,listOf(work(1,now,100.0,150.0),work(2,now,200.0,50.25,farmer="B")),emptyMap(),emptyList())
        assertEquals(149.75,r.workDue,0.001)
        assertEquals(50.0,r.workAdvance,0.001)
        assertEquals(0.0,r.received,0.001)
        assertEquals(200.25,r.undatedWorkPayments,0.001)
    }

    @Test fun emptyPeriodAndDieselOnlyAreValid() {
        val now=at(2026,12,3)
        val w=LedgerReports.window(LedgerReports.Period.WEEK,0,now,india)
        val r=LedgerReports.calculate(w,emptyList(),emptyMap(),listOf(DieselExpense(1,now,55.25,0.0,"")))
        assertEquals(0,r.jobs)
        assertEquals(0,r.paymentCount)
        assertEquals(-55.25,r.receivedMinusDiesel,0.001)
    }
}
