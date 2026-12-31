package com.example.data

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.Decoder

class OldDueAndUpiTest {
    private val zone=TimeZone.getTimeZone("Asia/Kolkata")
    private fun at(day:Int,hour:Int)=Calendar.getInstance(zone).apply { clear();set(2026,11,day,hour,0,0) }.timeInMillis
    private fun entry(id:Long, date:Long, bill:Double, paid:Double=0.0,old:Boolean=false)=WorkEntryEntity(
        id=id,farmerName="A",village="V",mobileNumber="",workType=if(old) WorkRates.OLD_DUE else "Rotavator",
        date=date,durationMinutes=if(old) 0 else 60,ratePerHour=bill,totalBill=bill,paidAmount=paid,paymentMode="Cash",timestamp=date)
    @Test fun oldDueFixedAmountNotTimerWork() {
        val t=WorkRates.OLD_DUE
        assertTrue(t in WorkRates.entryTypes)
        assertFalse(t in WorkRates.types)
        assertEquals(t,WorkRates.resolveType(t,""))
        assertFalse(WorkRates.validCustomName(t))
        assertTrue(WorkRates.validQuantity(t,0,0,0.0))
        assertFalse(WorkRates.validQuantity(t,60,0,0.0))
        assertFalse(WorkRates.validQuantity(t,0,1,0.0))
        assertFalse(WorkRates.validQuantity(t,0,0,1.0))
        assertEquals(3250.50,WorkRates.entryBill(t,0,3250.50),0.001)
        assertTrue(WorkRates.entryBill(t,0,0.0).isNaN())
    }
    @Test fun exactOutstandingQrCanBeDecoded() {
        val a=entry(1,at(29,3),1000.25,250.0)
        val b=entry(2,at(29,5),2500.0,50.0,true)
        val due=FarmerPayments.due(listOf(a,b))!!
        assertEquals(320025L,due)
        val uri=UpiBill.uri(" owner@upi ","Rahul & Raj",due)!!
        assertEquals("upi://pay?pa=owner%40upi&pn=Rahul%20%26%20Raj&am=3200.25&cu=INR&tn=Tractor%20Book%20outstanding%20bill",uri)
        val matrix=QRCodeWriter().encode(uri,BarcodeFormat.QR_CODE,0,0,mapOf(com.google.zxing.EncodeHintType.MARGIN to 0))
        assertEquals(uri,Decoder().decode(matrix).text)
        assertNull(UpiBill.uri("", "Rahul",due))
        assertNull(UpiBill.uri("owner@upi","Rahul",0L))
    }
    @Test fun groupDatesAndKeepOldDueSeparateInReport() {
        val prior=entry(1,at(29,23),1000.0)
        val first=entry(2,at(30,0),1200.0)
        val old=entry(3,at(30,22),2500.0,400.0,true)
        val days=DailyLedger.group(listOf(prior,first,old),zone)
        assertEquals(2,days.size)
        assertEquals(at(30,0),days.first().date)
        assertEquals(listOf(3L,2L),days.first().entries.map { it.id })
        assertEquals(1,days.first().jobs)
        assertEquals(1200.0,days.first().billed,0.001)
        assertEquals(2500.0,days.first().oldDues,0.001)
        assertEquals(3300.0,days.first().due,0.001)
        val r=LedgerReports.calculate(LedgerReports.window(LedgerReports.Period.MONTH,0,at(30,23),zone),
            listOf(prior,first,old),mapOf(3L to listOf(PaymentEvent("p",400.0,"UPI",at(30,23)))),emptyList())
        assertEquals(2,r.jobs)
        assertEquals(2200.0,r.billed,0.001)
        assertEquals(2500.0,r.oldDuesAdded,0.001)
        assertEquals(4300.0,r.workDue,0.001)
        assertEquals(400.0,r.received,0.001)
    }
}
