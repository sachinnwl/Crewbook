package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.model.BusinessProfile
import com.example.data.model.ComplianceWageBreakup
import com.example.data.model.PaymentStatus
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySheetType
import com.example.data.model.SalarySlip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object SalarySlipPdfGenerator {
    // A4 size in PostScript points (72 dpi)
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f

    private val NAVY = Color.rgb(22, 50, 79)
    private val AMBER = Color.rgb(217, 119, 6)
    private val EMERALD = Color.rgb(15, 118, 110)
    private val SLATE = Color.rgb(71, 85, 105)
    private val BORDER = Color.rgb(203, 213, 225)
    private val SURFACE = Color.rgb(245, 247, 250)
    private val LIGHT_NAVY = Color.rgb(235, 241, 248)
    private val LIGHT_EMERALD = Color.rgb(224, 245, 241)
    private val LIGHT_AMBER = Color.rgb(254, 243, 199)
    private val INK = Color.rgb(15, 23, 42)

    suspend fun generatePdf(
        context: Context,
        slip: SalarySlip,
        profile: BusinessProfile?,
        fallbackBreakup: ComplianceWageBreakup? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        val document = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
            val page = document.startPage(pageInfo)
            drawSalarySlipPage(page.canvas, slip, profile, fallbackBreakup)
            document.finishPage(page)

            val outputDir = File(context.cacheDir, "salary_slips").apply { mkdirs() }
            val safeName = slip.employeeName.replace(Regex("[^a-zA-Z0-9]+"), "_").trim('_').ifEmpty { "Employee" }
            val safeMonth = slip.monthYear.replace(Regex("[^0-9\\-]"), "").ifEmpty { "Slip" }
            val file = File(outputDir, "SalarySlip_${safeName}_${safeMonth}.pdf")
            FileOutputStream(file).use { out ->
                document.writeTo(out)
            }
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            document.close()
        }
    }

    private fun drawSalarySlipPage(
        canvas: Canvas,
        slip: SalarySlip,
        profile: BusinessProfile?,
        fallbackBreakup: ComplianceWageBreakup? = null
    ) {
        val contentLeft = MARGIN
        val contentRight = PAGE_WIDTH - MARGIN
        val contentWidth = contentRight - contentLeft

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = BORDER
            strokeWidth = 1f
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 19f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(215, 229, 245)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SLATE
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val boldValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK
            textSize = 9.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val monoBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK
            textSize = 10f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        // Outer sheet border
        canvas.drawColor(Color.WHITE)

        // Header banner
        val headerHeight = 96f
        fillPaint.color = NAVY
        canvas.drawRoundRect(RectF(contentLeft, 28f, contentRight, 28f + headerHeight), 10f, 10f, fillPaint)
        // Safety amber top stripe
        fillPaint.color = AMBER
        canvas.drawRect(contentLeft, 28f, contentRight, 34f, fillPaint)

        val companyName = profile?.companyName?.takeIf { it.isNotBlank() }
            ?: slip.firmName.takeIf { it.isNotBlank() }
            ?: "CrewBook Manpower Services"
        canvas.drawText(companyName.take(40), contentLeft + 18f, 60f, titlePaint)

        val companyAddress = profile?.address?.takeIf { it.isNotBlank() }
            ?: "Manpower Supply & Maintenance Contracting"
        canvas.drawText(companyAddress.take(72), contentLeft + 18f, 78f, subHeaderPaint)

        val metaLine = buildList {
            profile?.phone?.takeIf { it.isNotBlank() }?.let { add("Ph: $it") }
            profile?.email?.takeIf { it.isNotBlank() }?.let { add(it) }
            profile?.gstNumber?.takeIf { it.isNotBlank() }?.let { add("GST: $it") }
        }.joinToString("   •   ")
        if (metaLine.isNotBlank()) {
            canvas.drawText(metaLine.take(86), contentLeft + 18f, 95f, subHeaderPaint)
        }

        // Right-side pill: PAYSLIP + Period
        val pillRect = RectF(contentRight - 148f, 48f, contentRight - 16f, 106f)
        fillPaint.color = Color.rgb(32, 69, 107)
        canvas.drawRoundRect(pillRect, 8f, 8f, fillPaint)
        val slipTagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(251, 191, 36)
            textSize = 9f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val periodPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 12f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val lang = SlipLanguage.fromCode(slip.languageCode)
        val lbl = LocalizedText.slipLabels(lang)
        canvas.drawText(lbl.salarySlipTitle, pillRect.centerX(), 68f, slipTagPaint)
        canvas.drawText(slip.periodLabel.uppercase(Locale.US), pillRect.centerX(), 90f, periodPaint)

        var y = 142f

        // Payment Status bar
        val isPaid = slip.paymentStatusEnum == PaymentStatus.PAID
        val badgeBg = if (isPaid) LIGHT_EMERALD else LIGHT_AMBER
        val badgeFg = if (isPaid) EMERALD else AMBER
        fillPaint.color = badgeBg
        canvas.drawRoundRect(RectF(contentLeft, y, contentRight, y + 28f), 6f, 6f, fillPaint)
        val statusTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = badgeFg
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val statusLabel = if (isPaid) lbl.statusPaid else lbl.statusPending
        canvas.drawText("$statusLabel   •   ${slip.sheetTypeEnum.label.uppercase(Locale.US)}", contentLeft + 12f, y + 18f, statusTextPaint)

        val dateInfoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SLATE
            textSize = 9f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val payInfo = buildList {
            if (slip.paymentMode.isNotBlank()) add("Mode: ${slip.paymentMode}")
            if (slip.paymentDate.isNotBlank()) add("Date: ${PayrollFormatters.formatReadableDate(slip.paymentDate)}")
        }.joinToString("   |   ")
        if (payInfo.isNotBlank()) {
            canvas.drawText(payInfo, contentRight - 12f, y + 18f, dateInfoPaint)
        }

        y += 42f

        // Employee Details Box
        val detailsHeight = 104f
        fillPaint.color = SURFACE
        canvas.drawRoundRect(RectF(contentLeft, y, contentRight, y + detailsHeight), 8f, 8f, fillPaint)
        canvas.drawRoundRect(RectF(contentLeft, y, contentRight, y + detailsHeight), 8f, 8f, strokePaint)

        val midX = contentLeft + contentWidth / 2f
        val leftRows = listOf(
            lbl.employeeName to slip.employeeName,
            lbl.designation to slip.designation.ifBlank { "—" },
            lbl.site to slip.siteLocation.ifBlank { "—" },
            lbl.mobile to slip.employeeMobile.ifBlank { "—" }
        )
        val rightRows = listOf(
            lbl.empCode to slip.empCode.ifBlank { "—" },
            "AADHAAR NO." to slip.aadhaarMasked.ifBlank { "—" },
            "PAN NUMBER" to slip.panNumber.ifBlank { "—" },
            "BANK DETAILS" to slip.bankSummary.ifBlank { "—" }
        )

        leftRows.forEachIndexed { idx, (label, value) ->
            val ry = y + 20f + idx * 22f
            canvas.drawText(label, contentLeft + 14f, ry, labelPaint)
            canvas.drawText(value.take(30), contentLeft + 106f, ry, if (idx == 0) boldValuePaint else valuePaint)
        }
        rightRows.forEachIndexed { idx, (label, value) ->
            val ry = y + 20f + idx * 22f
            canvas.drawText(label, midX + 12f, ry, labelPaint)
            canvas.drawText(value.take(26), midX + 94f, ry, monoPaint)
        }

        y += detailsHeight + 14f

        // Attendance Summary Strip
        val stripHeight = 42f
        fillPaint.color = LIGHT_NAVY
        canvas.drawRoundRect(RectF(contentLeft, y, contentRight, y + stripHeight), 8f, 8f, fillPaint)
        val thirdW = contentWidth / 3f
        val otSummary = buildList {
            if (slip.otDays > 0.0) add("${formatDayValue(slip.otDays)}d")
            if (slip.overtimeHours > 0.0) add("${formatDayValue(slip.overtimeHours)}h")
        }.joinToString(" ").ifEmpty { "0 hrs" }
        val attendanceItems = listOf(
            lbl.workingDays to formatDayValue(slip.totalWorkingDays),
            lbl.presentDays to formatDayValue(slip.daysPresent),
            lbl.overtime to otSummary
        )
        val centerLabel = Paint(labelPaint).apply { textAlign = Paint.Align.CENTER }
        val centerVal = Paint(monoBoldPaint).apply {
            textAlign = Paint.Align.CENTER
            textSize = 11f
            color = NAVY
        }
        attendanceItems.forEachIndexed { idx, (lbl, valText) ->
            val cx = contentLeft + thirdW * idx + thirdW / 2f
            canvas.drawText(lbl, cx, y + 16f, centerLabel)
            canvas.drawText(valText, cx, y + 33f, centerVal)
        }

        y += stripHeight + 18f

        // Earnings & Deductions Table — strictly separated Actual vs Compliance
        val isComplianceSlip = slip.sheetTypeEnum == SalarySheetType.COMPLIANCE
        val earnings = if (isComplianceSlip) {
            val bk = slip.complianceEarnedBreakup(fallbackBreakup)
            val breakupRows = listOf(
                "BASIC Wages" to bk.basic,
                "Dearness Allowance (DA)" to bk.da,
                "House Rent Allowance (HRA)" to bk.hra,
                "Tea / Canteen Allowance" to bk.teaCanteen,
                "Conveyance Allowance" to bk.conveyance,
                "Washing Allowance" to bk.washing,
                "Leave with Wages" to bk.leaveWithWages
            ).filterIndexed { idx, p -> p.second > 0.0 || idx == 0 }
            val extraRows = listOf(
                lbl.otPay to slip.overtimePay,
                "Bonus / Incentive" to slip.bonus
            ).filter { it.second > 0.0 }
            breakupRows + extraRows
        } else {
            val mandayLabel = if (slip.dailyRateUsed > 0.0) {
                "Mandays (${formatDayValue(slip.daysPresent)}d × ${formatPlainRs(slip.dailyRateUsed)})"
            } else "Manday Wages (${formatDayValue(slip.daysPresent)}d)"
            val otLabel = buildList {
                if (slip.overtimeHours > 0.0) add("${formatDayValue(slip.overtimeHours)}h")
                if (slip.otDays > 0.0) add("${formatDayValue(slip.otDays)}d")
            }.joinToString(" / ").let { if (it.isNotEmpty()) "${lbl.otPay} ($it)" else lbl.otPay }
            val mandayAmount = if (slip.dailyRateUsed > 0.0 && slip.daysPresent > 0.0) {
                slip.daysPresent * slip.dailyRateUsed
            } else {
                slip.basicSalary + slip.hra + slip.conveyanceAllowance
            }
            listOf(
                mandayLabel to mandayAmount,
                otLabel to slip.overtimePay,
                "Bonus / Incentive" to slip.bonus,
                "Piece / Other Earnings" to slip.otherEarnings
            ).filterIndexed { idx, pair -> pair.second > 0.0 || idx == 0 }
        }

        val deductions = listOf(
            lbl.pf to slip.pfDeduction,
            lbl.esic to slip.esiDeduction,
            lbl.ptrc to slip.ptrcDeduction,
            lbl.mlwf to slip.mlwfDeduction,
            lbl.advanceRecovery to slip.advanceDeduction,
            lbl.otherDeduction to slip.otherDeductions
        ).filter { it.second > 0.0 }.ifEmpty { listOf(lbl.noDeductions to 0.0) }

        val rowCount = maxOf(earnings.size, deductions.size)
        val tableHeaderH = 30f
        val rowH = 26f
        val totalH = 32f
        val tableHeight = tableHeaderH + rowCount * rowH + totalH

        // Table Header
        fillPaint.color = NAVY
        canvas.drawRoundRect(RectF(contentLeft, y, contentRight, y + tableHeaderH), 6f, 6f, fillPaint)
        val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val thRight = Paint(thPaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText(lbl.earnings, contentLeft + 14f, y + 19f, thPaint)
        canvas.drawText(lbl.amount, midX - 12f, y + 19f, thRight)
        canvas.drawText(lbl.deductions, midX + 14f, y + 19f, thPaint)
        canvas.drawText(lbl.amount, contentRight - 14f, y + 19f, thRight)

        val amountRight = Paint(monoPaint).apply { textAlign = Paint.Align.RIGHT }
        val amountBoldRight = Paint(monoBoldPaint).apply { textAlign = Paint.Align.RIGHT }

        for (i in 0 until rowCount) {
            val ry = y + tableHeaderH + i * rowH
            if (i % 2 == 1) {
                fillPaint.color = SURFACE
                canvas.drawRect(contentLeft, ry, contentRight, ry + rowH, fillPaint)
            }
            earnings.getOrNull(i)?.let { (name, amt) ->
                canvas.drawText(name, contentLeft + 14f, ry + 17f, valuePaint)
                canvas.drawText(formatPlainRs(amt), midX - 12f, ry + 17f, amountRight)
            }
            deductions.getOrNull(i)?.let { (name, amt) ->
                canvas.drawText(name, midX + 14f, ry + 17f, valuePaint)
                canvas.drawText(formatPlainRs(amt), contentRight - 14f, ry + 17f, amountRight)
            }
        }

        // Totals Row
        val totY = y + tableHeaderH + rowCount * rowH
        fillPaint.color = LIGHT_NAVY
        canvas.drawRect(contentLeft, totY, contentRight, totY + totalH, fillPaint)
        canvas.drawText(lbl.grossEarnings, contentLeft + 14f, totY + 20f, boldValuePaint)
        canvas.drawText(formatPlainRs(slip.grossEarnings), midX - 12f, totY + 20f, amountBoldRight)
        canvas.drawText(lbl.totalDeductions, midX + 14f, totY + 20f, boldValuePaint)
        canvas.drawText(formatPlainRs(slip.totalDeductions), contentRight - 14f, totY + 20f, amountBoldRight)

        // Vertical divider + outer frame
        canvas.drawLine(midX, y, midX, y + tableHeight, strokePaint)
        canvas.drawRoundRect(RectF(contentLeft, y, contentRight, y + tableHeight), 6f, 6f, strokePaint)

        y += tableHeight + 20f

        // Net Payable Highlight Box
        val netBoxH = 68f
        fillPaint.color = EMERALD
        canvas.drawRoundRect(RectF(contentLeft, y, contentRight, y + netBoxH), 10f, 10f, fillPaint)
        val netLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(204, 251, 241)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val netWords = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val netAmount = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 23f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(lbl.netSalaryPayable, contentLeft + 18f, y + 24f, netLabel)
        val wordsText = PayrollFormatters.amountInWordsIndian(slip.netPay)
        canvas.drawText(wordsText.take(62), contentLeft + 18f, y + 48f, netWords)
        canvas.drawText(formatPlainRs(slip.netPay), contentRight - 18f, y + 40f, netAmount)

        y += netBoxH + 16f

        if (slip.carryForwardAdvance > 0.0) {
            fillPaint.color = LIGHT_AMBER
            canvas.drawRoundRect(RectF(contentLeft, y, contentRight, y + 28f), 6f, 6f, fillPaint)
            canvas.drawText(
                "${lbl.carryForwardNote}: ${formatPlainRs(slip.carryForwardAdvance)}",
                contentLeft + 12f,
                y + 18f,
                Paint(boldValuePaint).apply { color = AMBER; textSize = 9.5f }
            )
            y += 38f
        }

        if (slip.displayRemarks.isNotBlank()) {
            canvas.drawText(lbl.remarks, contentLeft + 4f, y + 10f, labelPaint)
            canvas.drawText(slip.displayRemarks.take(90), contentLeft + 4f, y + 26f, valuePaint)
            y += 44f
        }

        // Signatures Area near bottom
        val sigY = maxOf(y + 42f, PAGE_HEIGHT - 140f)
        canvas.drawLine(contentLeft + 8f, sigY, contentLeft + 168f, sigY, strokePaint)
        canvas.drawLine(contentRight - 168f, sigY, contentRight - 8f, sigY, strokePaint)
        canvas.drawText(lbl.employeeSign, contentLeft + 8f, sigY + 15f, labelPaint)
        canvas.drawText(lbl.authSign, contentRight - 168f, sigY + 15f, labelPaint)
        val ownerText = profile?.ownerName?.takeIf { it.isNotBlank() } ?: companyName
        canvas.drawText(ownerText.take(28), contentRight - 168f, sigY + 30f, valuePaint)

        // Footer
        val footerY = PAGE_HEIGHT - 44f
        canvas.drawLine(contentLeft, footerY - 14f, contentRight, footerY - 14f, strokePaint)
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SLATE
            textSize = 8f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val footerNote = profile?.defaultSlipFooter?.takeIf { it.isNotBlank() }
            ?: "This is a computer-generated salary slip and does not require a physical signature."
        canvas.drawText(footerNote.take(100), PAGE_WIDTH / 2f, footerY, footerPaint)
        val generatedOn = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date())
        canvas.drawText("Generated via CrewBook • $generatedOn", PAGE_WIDTH / 2f, footerY + 13f, footerPaint)
    }

    private fun formatDayValue(value: Double): String =
        if (value % 1.0 == 0.0) value.toInt().toString() else String.format(Locale.US, "%.1f", value)

    private fun formatPlainRs(value: Double): String =
        "Rs. ${String.format(Locale("en", "IN"), "%,.0f", value)}"

    fun sharePdfFile(
        context: Context,
        pdfFile: File,
        employeeName: String,
        periodLabel: String,
        employeeMobile: String = "",
        preferWhatsApp: Boolean = false,
        messageText: String = ""
    ) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        val message = messageText.ifBlank {
            "Dear $employeeName, please find attached your salary slip for $periodLabel."
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Salary Slip - $employeeName ($periodLabel)")
            putExtra(Intent.EXTRA_TEXT, message)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        if (preferWhatsApp) {
            val digits = employeeMobile.filter { it.isDigit() }
            val normalizedPhone = when {
                digits.length == 10 -> "91$digits"
                digits.length > 10 -> digits
                else -> ""
            }
            val waIntent = Intent(shareIntent).apply {
                setPackage("com.whatsapp")
                if (normalizedPhone.isNotBlank()) {
                    putExtra("jid", "$normalizedPhone@s.whatsapp.net")
                }
            }
            try {
                context.startActivity(waIntent)
                return
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, "WhatsApp not found — opening share sheet", Toast.LENGTH_SHORT).show()
            }
        }

        val chooser = Intent.createChooser(shareIntent, "Share Salary Slip PDF")
        context.startActivity(chooser)
    }

    fun previewPdfFile(context: Context, pdfFile: File) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(viewIntent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No PDF viewer app found — use Share instead", Toast.LENGTH_SHORT).show()
        }
    }
}
