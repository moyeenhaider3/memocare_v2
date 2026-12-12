package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.ConfirmationLog
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfGenerator {
    fun generateAndSharePdf(
        context: Context,
        logs: List<ConfirmationLog>,
        patientName: String = "",
        caregiverName: String = "",
        dateRangeLabel: String = "All Recorded Dates"
    ) {
        if (logs.isEmpty()) return

        val doneCount = logs.count { it.action.equals("DONE", ignoreCase = true) }
        val skippedCount = logs.count { it.action.equals("SKIPPED", ignoreCase = true) }
        val missedCount = logs.count { it.action.equals("MISSED", ignoreCase = true) }
        val snoozedCount = logs.count { it.action.equals("SNOOZED", ignoreCase = true) }
        val actionable = doneCount + skippedCount + missedCount
        val adherenceRate = if (actionable > 0) (doneCount * 100 / actionable) else 100

        // Per-medication breakdown
        data class MedStat(val name: String, val done: Int, val skippedOrMissed: Int, val rate: Int)
        val medStats = logs.groupBy { it.reminderName }.map { (name, items) ->
            val d = items.count { it.action.equals("DONE", ignoreCase = true) }
            val sm = items.count { it.action.equals("SKIPPED", true) || it.action.equals("MISSED", true) }
            val total = d + sm
            val rate = if (total > 0) (d * 100 / total) else 100
            MedStat(name, d, sm, rate)
        }.sortedByDescending { it.done + it.skippedOrMissed }

        val pdfDocument = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842

        val primaryTeal = Color.parseColor("#155E63")
        val darkInk = Color.parseColor("#1E2A2B")
        val mutedInk = Color.parseColor("#526163")
        val warmBg = Color.parseColor("#FAF6F0")
        val borderColor = Color.parseColor("#DFD8CC")
        val sageGreen = Color.parseColor("#357A54")

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryTeal
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInk
            textSize = 9.5f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryTeal
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkInk
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkInk
            textSize = 8.8f
        }
        val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInk
            textSize = 7.8f
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInk
            textSize = 7.8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
        }
        val bannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = warmBg }
        val heroCardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primaryTeal }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderColor
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val altRowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F7F5F0") }

        val doneBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E3F1E8") }
        val doneFg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D4A31")
            textSize = 7.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val skipBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FBEAE8") }
        val skipFg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B83B32")
            textSize = 7.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val snoozeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FBF0E4") }
        val snoozeFg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#7D4214")
            textSize = 7.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val generatedAt = SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()).format(Date())
        val logSdf = SimpleDateFormat("MMM dd, h:mm a", Locale.getDefault())

        var pageNumber = 1
        var currentPage = pdfDocument.startPage(
            PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        )
        var canvas = currentPage.canvas

        fun drawHeader(c: Canvas, pageNum: Int) {
            c.drawRoundRect(32f, 28f, pageWidth - 32f, 94f, 10f, 10f, bannerPaint)
            c.drawRoundRect(32f, 28f, pageWidth - 32f, 94f, 10f, 10f, borderPaint)

            // Clean vector checkmark emblem
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = sageGreen }
            c.drawCircle(58f, 61f, 14f, badgePaint)
            val checkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                strokeWidth = 2.6f
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            }
            c.drawLine(52f, 61f, 56.5f, 65.5f, checkPaint)
            c.drawLine(56.5f, 65.5f, 64.5f, 56f, checkPaint)

            c.drawText("MEMOCARE CARE & ADHERENCE REPORT", 82f, 50f, titlePaint)
            val patientLine = buildString {
                if (patientName.isNotBlank()) append("Patient: $patientName   ")
                if (caregiverName.isNotBlank()) append("Helper: $caregiverName   ")
                append("Period: $dateRangeLabel")
            }
            c.drawText(truncate(patientLine, 74), 82f, 67f, subtitlePaint)
            c.drawText("Generated: $generatedAt", 82f, 82f, notePaint)
            c.drawText("Page $pageNum", pageWidth - 78f, 50f, subtitlePaint)
        }

        fun drawFooter(c: Canvas) {
            c.drawLine(32f, pageHeight - 54f, pageWidth - 32f, pageHeight - 54f, borderPaint)
            c.drawText(
                "MemoCare Care Companion — Personal adherence summary for family & healthcare discussions.",
                32f,
                pageHeight - 36f,
                footerPaint
            )
        }

        fun nextPage(): Float {
            drawFooter(canvas)
            pdfDocument.finishPage(currentPage)
            pageNumber++
            currentPage = pdfDocument.startPage(
                PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            )
            canvas = currentPage.canvas
            drawHeader(canvas, pageNumber)
            return 116f
        }

        drawHeader(canvas, pageNumber)
        var yPos = 112f

        // Hero Adherence Summary Banner with Vector Circular Progress Ring (no emoji)
        canvas.drawRoundRect(32f, yPos, pageWidth - 32f, yPos + 84f, 14f, 14f, heroCardPaint)
        val whiteTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val whiteBody = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E6F4F3")
            textSize = 9.5f
        }
        canvas.drawText("ADHERENCE OVERVIEW ($dateRangeLabel)", 50f, yPos + 24f, whiteTitle)
        canvas.drawText(
            "Completed: $doneCount   •   Skipped: $skippedCount   •   Missed: $missedCount   •   Snoozed: $snoozedCount",
            50f,
            yPos + 46f,
            whiteBody
        )
        canvas.drawText("Total recorded entries: ${logs.size}", 50f, yPos + 64f, whiteBody)

        // Vector Ring Gauge on Right
        val ringCenterX = pageWidth - 82f
        val ringCenterY = yPos + 42f
        val ringRect = RectF(ringCenterX - 24f, ringCenterY - 24f, ringCenterX + 24f, ringCenterY + 24f)
        val ringTrack = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#30FFFFFF")
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        val ringProgress = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8DD1A8")
            style = Paint.Style.STROKE
            strokeWidth = 6f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawArc(ringRect, 0f, 360f, false, ringTrack)
        canvas.drawArc(ringRect, -90f, 360f * (adherenceRate / 100f), false, ringProgress)
        val pctText = "$adherenceRate%"
        val pctWidth = whiteTitle.measureText(pctText)
        canvas.drawText(pctText, ringCenterX - pctWidth / 2f, ringCenterY + 4f, whiteTitle)

        yPos += 106f

        // Per-Medication Summary Table
        if (medStats.isNotEmpty()) {
            canvas.drawText("SUMMARY BY REMINDER", 32f, yPos, sectionPaint)
            yPos += 14f
            canvas.drawLine(32f, yPos, pageWidth - 32f, yPos, borderPaint)
            yPos += 15f
            canvas.drawText("Reminder", 40f, yPos, headerPaint)
            canvas.drawText("Done", 330f, yPos, headerPaint)
            canvas.drawText("Skipped/Missed", 390f, yPos, headerPaint)
            canvas.drawText("Adherence", 495f, yPos, headerPaint)
            yPos += 7f
            canvas.drawLine(32f, yPos, pageWidth - 32f, yPos, borderPaint)
            yPos += 16f

            medStats.forEachIndexed { idx, stat ->
                if (yPos > pageHeight - 88f) {
                    yPos = nextPage()
                }
                if (idx % 2 == 1) {
                    canvas.drawRect(32f, yPos - 11f, pageWidth - 32f, yPos + 6f, altRowPaint)
                }
                canvas.drawText(truncate(stat.name, 42), 40f, yPos, bodyPaint)
                canvas.drawText(stat.done.toString(), 335f, yPos, bodyPaint)
                canvas.drawText(stat.skippedOrMissed.toString(), 420f, yPos, bodyPaint)
                canvas.drawText("${stat.rate}%", 502f, yPos, headerPaint)
                yPos += 19f
            }
            yPos += 12f
        }

        // Chronological Log Section
        if (yPos > pageHeight - 130f) {
            yPos = nextPage()
        }

        fun drawChronoHeaders(y: Float): Float {
            canvas.drawText("CHRONOLOGICAL CARE LOG", 32f, y, sectionPaint)
            val lineY = y + 10f
            canvas.drawLine(32f, lineY, pageWidth - 32f, lineY, borderPaint)
            val hY = lineY + 15f
            canvas.drawText("Reminder & Note", 40f, hY, headerPaint)
            canvas.drawText("Status", 360f, hY, headerPaint)
            canvas.drawText("Date & Time", 448f, hY, headerPaint)
            canvas.drawLine(32f, hY + 7f, pageWidth - 32f, hY + 7f, borderPaint)
            return hY + 22f
        }

        yPos = drawChronoHeaders(yPos)

        logs.forEachIndexed { idx, log ->
            val hasNote = log.notes.isNotBlank()
            val rowHeight = if (hasNote) 30f else 20f
            if (yPos + rowHeight > pageHeight - 66f) {
                yPos = nextPage()
                yPos = drawChronoHeaders(yPos)
            }

            if (idx % 2 == 1) {
                canvas.drawRect(32f, yPos - 12f, pageWidth - 32f, yPos + rowHeight - 14f, altRowPaint)
            }

            canvas.drawText(truncate(log.reminderName, 44), 40f, yPos, bodyPaint)
            if (hasNote) {
                canvas.drawText(truncate("Note: ${log.notes}", 52), 40f, yPos + 11f, notePaint)
            }

            val status = log.action.uppercase(Locale.US)
            val (pillBg, pillFg) = when (status) {
                "DONE" -> doneBg to doneFg
                "SKIPPED", "MISSED" -> skipBg to skipFg
                else -> snoozeBg to snoozeFg
            }
            canvas.drawRoundRect(356f, yPos - 10f, 424f, yPos + 4f, 6f, 6f, pillBg)
            val tw = pillFg.measureText(status)
            canvas.drawText(status, 356f + (68f - tw) / 2f, yPos - 0.5f, pillFg)

            canvas.drawText(logSdf.format(Date(log.actionedAt)), 448f, yPos, bodyPaint)
            yPos += rowHeight
        }

        drawFooter(canvas)
        pdfDocument.finishPage(currentPage)

        try {
            val cacheDir = File(context.cacheDir, "compliance_pdfs").apply { mkdirs() }
            val pdfFile = File(cacheDir, "memocare_compliance_report.pdf")
            FileOutputStream(pdfFile).use { out ->
                pdfDocument.writeTo(out)
                out.flush()
            }
            val uri = FileProvider.getUriForFile(
                context,
                "io.github.moyeenhaider3.memocare.fileprovider",
                pdfFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "MemoCare Adherence Report ($dateRangeLabel)")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Attached is the MemoCare adherence report ($dateRangeLabel) with $adherenceRate% completion."
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share Care Report (PDF)"))
        } catch (e: Exception) {
            android.widget.Toast.makeText(
                context,
                "Could not export PDF: ${e.localizedMessage}",
                android.widget.Toast.LENGTH_LONG
            ).show()
        } finally {
            pdfDocument.close()
        }
    }

    private fun truncate(text: String, maxLen: Int): String {
        return if (text.length <= maxLen) text else text.take(maxLen - 3) + "..."
    }
}
