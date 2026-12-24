package com.example.utils

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Environment
import com.example.data.WorkEntryEntity
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfGenerator {
    fun generateFarmerBillPdf(
        context: Context,
        farmerName: String,
        village: String,
        entries: List<WorkEntryEntity>,
        ownerName: String,
        ownerPhone: String,
        tractorNumber: String
    ): File? {
        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // A4 size
        val page = pdfDocument.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val titlePaint = Paint().apply {
            color = android.graphics.Color.parseColor("#1B5E20") // Forest Green
            textSize = 20f
            isFakeBoldText = true
        }
        val subtitlePaint = Paint().apply {
            color = android.graphics.Color.parseColor("#1E293B")
            textSize = 11f
        }
        val headerPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#FBC02D") // Harvest Yellow
            style = Paint.Style.FILL
        }
        val rowPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#1E293B")
            textSize = 11f
        }
        val boldRowPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#1B5E20")
            textSize = 12f
            isFakeBoldText = true
        }
        val linePaint = Paint().apply {
            color = android.graphics.Color.parseColor("#CBD5E1")
            strokeWidth = 1f
        }

        // Draw top banner background
        canvas.drawRect(0f, 0f, 595f, 110f, headerPaint)
        canvas.drawRect(0f, 0f, 595f, 102f, Paint().apply { color = android.graphics.Color.parseColor("#1B5E20") })

        canvas.drawText("TRACTOR BOOK - PROFESSIONAL KISAN BILL", 36f, 35f, titlePaint.apply { color = android.graphics.Color.WHITE })
        canvas.drawText("Contractor / Owner: $ownerName | Mobile: $ownerPhone", 36f, 60f, subtitlePaint.apply { color = android.graphics.Color.parseColor("#FBC02D") })
        canvas.drawText("Tractor Number: $tractorNumber", 36f, 80f, subtitlePaint.apply { color = android.graphics.Color.WHITE })
        canvas.drawText("Date: ${SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())}", 36f, 98f, subtitlePaint.apply { color = android.graphics.Color.WHITE })

        // Farmer Info Section
        var y = 140f
        canvas.drawText("Bill To (Kisan Details):", 36f, y, boldRowPaint)
        y += 20f
        canvas.drawText("Name: $farmerName", 36f, y, rowPaint)
        canvas.drawText("Village: ${village.ifEmpty { "N/A" }}", 300f, y, rowPaint)
        y += 20f
        val mobile = entries.firstOrNull()?.mobileNumber ?: "N/A"
        canvas.drawText("Mobile: $mobile", 36f, y, rowPaint)

        y += 35f
        // Table Header
        canvas.drawRect(36f, y, 559f, y + 24f, Paint().apply { color = android.graphics.Color.parseColor("#E2E8F0") })
        val tableHeaderPaint = Paint().apply { color = android.graphics.Color.parseColor("#1E293B"); textSize = 11f; isFakeBoldText = true }
        canvas.drawText("Date", 46f, y + 16f, tableHeaderPaint)
        canvas.drawText("Work Type", 130f, y + 16f, tableHeaderPaint)
        canvas.drawText("Time", 260f, y + 16f, tableHeaderPaint)
        canvas.drawText("Rate", 340f, y + 16f, tableHeaderPaint)
        canvas.drawText("Total (₹)", 420f, y + 16f, tableHeaderPaint)
        canvas.drawText("Paid (₹)", 495f, y + 16f, tableHeaderPaint)

        y += 30f
        val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        var totalBillSum = 0.0
        var totalPaidSum = 0.0
        var totalMinutesSum = 0

        for (entry in entries) {
            totalBillSum += entry.totalBill
            totalPaidSum += entry.paidAmount
            totalMinutesSum += entry.durationMinutes

            val hours = entry.durationMinutes / 60
            val mins = entry.durationMinutes % 60
            val timeStr = if (hours > 0) "${hours}h ${mins}m" else "${mins}m"

            canvas.drawText(dateFormat.format(Date(entry.date)), 46f, y, rowPaint)
            canvas.drawText(entry.workType, 130f, y, rowPaint)
            canvas.drawText(timeStr, 260f, y, rowPaint)
            canvas.drawText("₹${entry.ratePerHour}", 340f, y, rowPaint)
            canvas.drawText("₹${entry.totalBill}", 420f, y, rowPaint)
            canvas.drawText("₹${entry.paidAmount}", 495f, y, rowPaint)

            y += 22f
            canvas.drawLine(36f, y - 6f, 559f, y - 6f, linePaint)
            y += 8f
        }

        val totalBakaya = totalBillSum - totalPaidSum
        val totalHours = totalMinutesSum / 60
        val totalMins = totalMinutesSum % 60

        // Summary Box
        y += 10f
        canvas.drawRect(36f, y, 559f, y + 80f, Paint().apply { color = android.graphics.Color.parseColor("#F1F5F9"); style = Paint.Style.FILL })
        canvas.drawRect(36f, y, 559f, y + 80f, Paint().apply { color = android.graphics.Color.parseColor("#CBD5E1"); style = Paint.Style.STROKE; strokeWidth = 1f })

        y += 25f
        canvas.drawText("Total Time: ${totalHours}h ${totalMins}m", 50f, y, boldRowPaint)
        canvas.drawText("Total Bill: ₹$totalBillSum", 350f, y, boldRowPaint)
        y += 25f
        canvas.drawText("Total Paid: ₹$totalPaidSum", 50f, y, rowPaint)
        canvas.drawText("Bakaya: ₹$totalBakaya", 350f, y, Paint().apply { color = if (totalBakaya > 0) android.graphics.Color.RED else android.graphics.Color.parseColor("#1B5E20"); textSize = 13f; isFakeBoldText = true })

        // Footer
        canvas.drawText("Authorized Signature / Tractor Book Digital Bill", 36f, 780f, subtitlePaint)
        canvas.drawText("Thank you for your business! Tractor Book App", 36f, 800f, subtitlePaint)

        pdfDocument.finishPage(page)

        val docsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
        if (!docsDir.exists()) docsDir.mkdirs()
        val file = File(docsDir, "TractorBook_${farmerName.replace(" ", "_")}_Bill.pdf")
        return try {
            pdfDocument.writeTo(FileOutputStream(file))
            pdfDocument.close()
            file
        } catch (e: Exception) {
            e.printStackTrace()
            pdfDocument.close()
            null
        }
    }
}
