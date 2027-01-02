package com.example.data
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Calendar
import java.util.TimeZone
import java.util.zip.ZipInputStream
class BusinessFeaturesTest{
    @Test fun gpsAreaAndSelfCrossing(){
        val p=listOf(FieldAreaMath.Point(26.0,82.0,3f),FieldAreaMath.Point(26.0,82.001,3f),FieldAreaMath.Point(26.001,82.001,3f),FieldAreaMath.Point(26.001,82.0,3f))
        val a=FieldAreaMath.squareMeters(p)!!
        assertTrue(a in 10000.0..13000.0)
        assertEquals(a/2500,FieldAreaMath.bigha(a,2500.0)!!,0.00001)
        assertNull(FieldAreaMath.squareMeters(listOf(p[0],p[2],p[1],p[3])))
        assertNull(FieldAreaMath.squareMeters(p.map{it.copy(accuracy=40f)}))
    }
    @Test fun businessRoundTripAndProfit(){
        val date=1700000000000L
        val record=BusinessRecord("cost1","cost","Salary",date=date,amount=500.0)
        assertEquals(record,BusinessRecord.parse(record.toMap()))
        val e=WorkEntryEntity(id=1,farmerName="A",village="V",mobileNumber="",workType="Rotavator",date=date,durationMinutes=60,ratePerHour=1000.0,totalBill=1000.0,paidAmount=800.0,paymentMode="Cash")
        val p=BusinessAnalytics.profit(LedgerReports.Window(date-1,date+1),listOf(e),mapOf(1L to listOf(PaymentEvent("p",800.0,"Cash",date))),listOf(DieselExpense(2,date,100.0,1.0,"")),listOf(record))
        assertEquals(200.0,p.net,0.001);assertEquals(1000.0,p.billed,0.001)
    }
    @Test fun seasonAndExcel(){
        val tz=TimeZone.getTimeZone("Asia/Kolkata")
        val w=BusinessAnalytics.season(2026,true,tz)
        val start=Calendar.getInstance(tz).apply{timeInMillis=w.start}
        assertEquals(Calendar.OCTOBER,start.get(Calendar.MONTH))
        val end=Calendar.getInstance(tz).apply{timeInMillis=w.endExclusive}
        assertEquals(2027,end.get(Calendar.YEAR));assertEquals(Calendar.APRIL,end.get(Calendar.MONTH))
        val out=ByteArrayOutputStream()
        LedgerWorkbook.write(out,emptyList(),emptyMap(),emptyList(),listOf(BusinessRecord("t1","tractor","A & B")))
        val files=mutableMapOf<String,String>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use{z->while(true){val e=z.nextEntry?:break;files[e.name]=z.readBytes().toString(Charsets.UTF_8);z.closeEntry()}}
        assertTrue(files.keys.contains("xl/worksheets/sheet4.xml"));assertTrue(files["xl/worksheets/sheet4.xml"]!!.contains("A &amp; B"))
    }

    @Test fun dieselFromPriceAndAmountAndLegacyRoundTrip(){
        val l=DieselExpense.calculateLiters(1000.0,92.5)!!
        assertEquals(10.81081081,l,0.000001)
        assertNull(DieselExpense.calculateLiters(1000.0,0.0))
        assertNull(DieselExpense.calculateLiters(Double.NaN,90.0))
        val e=DieselExpense(1L,2L,1000.0,l,"",92.5)
        assertEquals(e,DieselExpense.parse(e.toMap()))
        assertEquals(0.0,DieselExpense.parse(e.toMap()-"ratePerLiter")!!.ratePerLiter,0.0)
    }
    @Test fun defaultsIndianCountryCodeAndPreservesInternational(){
        assertEquals("+91",PhoneNumbers.display(""))
        assertEquals("",PhoneNumbers.saved("+91"))
        assertEquals("+919876543210",PhoneNumbers.saved("9876543210"))
        assertEquals("919876543210",PhoneNumbers.whatsapp("919876543210"))
        assertEquals("447700900123",PhoneNumbers.whatsapp("+44 7700 900123"))
        assertNull(PhoneNumbers.whatsapp("+91 1234"))
    }
}

