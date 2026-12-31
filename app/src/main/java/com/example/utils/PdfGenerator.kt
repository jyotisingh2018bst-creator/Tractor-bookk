package com.example.utils

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import com.example.data.WorkEntryEntity
import com.example.data.quantityLabel
import com.example.data.rateUnit
import com.example.data.isOldDue
import com.example.data.WorkRates
import com.example.data.FarmerPayments
import com.example.data.UpiBill
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfGenerator {
    fun generateFarmerBillPdf(
        context: Context, farmerName: String, village: String,
        entries: List<WorkEntryEntity>, ownerName: String, ownerPhone: String,
        tractorNumber: String, upiId: String = ""
    ): File? {
        val doc=PdfDocument()
        val green=Color.rgb(27,94,32)
        val dark=Color.rgb(30,41,59)
        val yellow=Color.rgb(251,192,45)
        val line=Color.rgb(203,213,225)
        val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        fun rect(c:Canvas,x:Float,y:Float,r:Float,b:Float,color:Int) {
            paint.color=color;paint.style=Paint.Style.FILL;c.drawRect(x,y,r,b,paint)
        }
        fun text(c:Canvas,value:String,x:Float,y:Float,width:Float=520f,size:Float=11f,color:Int=dark,bold:Boolean=false) {
            paint.color=color;paint.textSize=size;paint.isFakeBoldText=bold;paint.style=Paint.Style.FILL
            val clean=value.replace('\n',' ').replace('\r',' ')
            val shown=if(paint.measureText(clean)<=width) clean else {
                val count=paint.breakText(clean,true,(width-paint.measureText("…")).coerceAtLeast(1f),null)
                clean.take(count)+"…"
            }
            c.drawText(shown,x,y,paint)
        }
        val df=SimpleDateFormat("dd/MM/yyyy",Locale.getDefault())
        val generated=SimpleDateFormat("dd MMM yyyy, HH:mm",Locale.getDefault()).format(Date())
        val ordered=entries.sortedWith(compareBy<WorkEntryEntity>{it.date}.thenBy{it.timestamp}.thenBy{it.id})
        var pageNo=0
        var y=0f
        fun begin():PdfDocument.Page {
            val page=doc.startPage(PdfDocument.PageInfo.Builder(595,842,++pageNo).create())
            val c=page.canvas
            rect(c,0f,0f,595f,106f,green);rect(c,0f,106f,595f,110f,yellow)
            text(c,"TRACTOR BOOK • KISAN BILL",36f,36f,523f,21f,Color.WHITE,true)
            text(c,"Owner: ${ownerName.ifBlank{"N/A"}}    Mobile: ${ownerPhone.ifBlank{"N/A"}}",36f,60f,color=Color.WHITE)
            text(c,"Tractor: ${tractorNumber.ifBlank{"N/A"}}",36f,79f,color=Color.WHITE)
            text(c,"Generated: $generated",36f,96f,color=Color.WHITE)
            text(c,"Farmer: $farmerName",36f,135f,260f,13f,green,true)
            text(c,"Village: ${village.ifBlank{"N/A"}}",307f,135f,250f)
            text(c,"Mobile: ${entries.firstOrNull { it.mobileNumber.isNotBlank() }?.mobileNumber ?: "N/A"}",36f,154f)
            y=175f
            return page
        }
        fun header(c:Canvas) {
            rect(c,36f,y,559f,y+24f,Color.rgb(226,232,240))
            listOf("Date" to 42f,"Work type" to 116f,"Qty / Time" to 242f,"Rate" to 327f,"Bill (₹)" to 410f,"Paid (₹)" to 486f).forEach { (label,x)->text(c,label,x,y+16f,100f,10f,dark,true) }
            y+=24f
        }
        fun finish(page:PdfDocument.Page) {
            val c=page.canvas
            rect(c,36f,780f,559f,781f,line)
            text(c,"Tractor Book • Digital farmer ledger",36f,802f,440f,10f)
            text(c,"Page $pageNo",505f,802f,54f,10f)
            doc.finishPage(page)
        }
        fun cash(v:Double)=FarmerPayments.money(v)
        val duePaise=FarmerPayments.due(entries)
        val uri=duePaise?.let { UpiBill.uri(upiId,ownerName,it) }
        val qr=uri?.let {
            runCatching {
                val matrix=QRCodeWriter().encode(it,BarcodeFormat.QR_CODE,600,600,mapOf(EncodeHintType.MARGIN to 4,EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,EncodeHintType.CHARACTER_SET to "UTF-8"))
                val pixels=IntArray(matrix.width*matrix.height) { i -> if(matrix[i%matrix.width,i/matrix.width]) Color.BLACK else Color.WHITE }
                Bitmap.createBitmap(pixels,matrix.width,matrix.height,Bitmap.Config.ARGB_8888)
            }.getOrNull()
        }
        return try {
            var page=begin();header(page.canvas)
            for(e in ordered) {
                if(y+28>768) { finish(page);page=begin();header(page.canvas) }
                val c=page.canvas
                text(c,df.format(Date(e.date)),42f,y+17f,70f,10f)
                text(c,if(e.isOldDue) "Purana Bakaya" else e.workType,116f,y+17f,121f,10f)
                text(c,e.quantityLabel(),242f,y+17f,81f,10f)
                text(c,if(e.isOldDue) "—" else "${WorkRates.format(e.ratePerHour)}/${e.rateUnit()}",327f,y+17f,79f,9f)
                text(c,cash(e.totalBill),410f,y+17f,72f,10f)
                text(c,cash(e.paidAmount),486f,y+17f,69f,10f)
                y+=28f;rect(c,36f,y-1,559f,y,line)
            }
            val summaryHeight=if(qr!=null) 310f else 148f
            if(y+summaryHeight+15>768) { finish(page);page=begin() }
            val c=page.canvas
            y+=12f
            rect(c,36f,y,559f,y+100f,Color.rgb(241,245,249))
            val minutes=entries.sumOf { it.durationMinutes.toLong() }
            val oldDue=entries.filter { it.isOldDue }.sumOf { it.totalBill }
            text(c,"Work time: ${minutes/60}h ${minutes%60}m",48f,y+22f,248f,11f,green,true)
            text(c,"Total bill: ${cash(entries.sumOf { it.totalBill })}",307f,y+22f,240f,12f,green,true)
            text(c,"Bigha: ${WorkRates.format(entries.sumOf { it.areaBigha })}   Trolleys: ${entries.sumOf { it.trolleyCount.toLong() }}",48f,y+44f,248f,11f)
            text(c,"Paid: ${cash(entries.sumOf { it.paidAmount })}",307f,y+44f,240f,12f)
            if(oldDue>0) text(c,"Old dues added: ${cash(oldDue)}",48f,y+66f,248f,11f)
            val dueLabel=duePaise?.let { "₹"+FarmerPayments.format(it) } ?: "Check ledger"
            text(c,"BAKAYA: $dueLabel",307f,y+73f,240f,14f,if((duePaise?:0)>0) Color.rgb(185,28,28) else green,true)
            y+=112f
            when {
                qr!=null && duePaise!=null -> {
                    text(c,"SCAN TO PAY $dueLabel",48f,y+18f,320f,15f,green,true)
                    text(c,"UPI ID: ${upiId.trim()}",48f,y+40f,315f,10f)
                    text(c,"Scan with your UPI app and verify the payee.",48f,y+62f,315f,10f)
                    text(c,"This QR requests the outstanding amount",48f,y+79f,315f,10f)
                    text(c,"as of the PDF generation date.",48f,y+95f,315f,10f)
                    text(c,"Keep your payment receipt.",48f,y+118f,315f,10f)
                    c.drawBitmap(qr,null,Rect(367,y.toInt(),553,y.toInt()+186),Paint().apply{isFilterBitmap=false})
                }
                duePaise==0L -> text(c,"No payment due.",48f,y+20f,500f,12f,green,true)
                duePaise==null -> text(c,"Payment QR unavailable: verify bill amounts.",48f,y+20f,500f,11f)
                !UpiBill.validId(upiId) -> text(c,"Payment QR unavailable: owner must set a valid UPI ID in Settings.",48f,y+20f,500f,11f)
                else -> text(c,"Payment QR could not be generated. Contact the owner.",48f,y+20f,500f,11f)
            }
            finish(page)
            val safe=farmerName.replace(Regex("[^\\p{L}\\p{N}_-]"),"_").take(60).ifBlank{"Kisan"}
            val file=File.createTempFile("TractorBook_${safe}_",".pdf",context.cacheDir)
            FileOutputStream(file).use { doc.writeTo(it) }
            file
        } catch(e:Exception) { null }
        finally { qr?.recycle(); runCatching { doc.close() } }
    }
}
