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
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySheetType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

object SalarySheetPdfGenerator {
    // Landscape A4 in PostScript points (72 dpi)
    private const val PAGE_WIDTH = 842
    private const val PAGE_HEIGHT = 595
    private const val MARGIN = 24f

    private val NAVY = Color.rgb(22, 50, 79)
    private val AMBER = Color.rgb(180, 83, 9)
    private val EMERALD = Color.rgb(15, 118, 110)
    private val SLATE = Color.rgb(71, 85, 105)
    private val BORDER = Color.rgb(203, 213, 225)
    private val SURFACE = Color.rgb(248, 250, 252)
    private val LIGHT_BLUE = Color.rgb(235, 241, 248)
    private val INK = Color.rgb(15, 23, 42)

    private data class ColumnSpec(
        val title: String,
        val width: Float,
        val align: Paint.Align = Paint.Align.LEFT
    )

    private val actualColumns = listOf(
        ColumnSpec("Sr", 20f, Paint.Align.CENTER),
        ColumnSpec("Code", 42f, Paint.Align.LEFT),
        ColumnSpec("Employee Name", 106f, Paint.Align.LEFT),
        ColumnSpec("Site", 48f, Paint.Align.LEFT),
        ColumnSpec("Days", 34f, Paint.Align.RIGHT),
        ColumnSpec("Rate/d", 36f, Paint.Align.RIGHT),
        ColumnSpec("Wage", 48f, Paint.Align.RIGHT),
        ColumnSpec("OT", 34f, Paint.Align.RIGHT),
        ColumnSpec("OT Rt", 34f, Paint.Align.RIGHT),
        ColumnSpec("OT Pay", 42f, Paint.Align.RIGHT),
        ColumnSpec("Gross", 48f, Paint.Align.RIGHT),
        ColumnSpec("PF", 34f, Paint.Align.RIGHT),
        ColumnSpec("ESIC", 32f, Paint.Align.RIGHT),
        ColumnSpec("PT", 30f, Paint.Align.RIGHT),
        ColumnSpec("MLWF", 30f, Paint.Align.RIGHT),
        ColumnSpec("Adv/Oth", 40f, Paint.Align.RIGHT),
        ColumnSpec("Tot Ded", 40f, Paint.Align.RIGHT),
        ColumnSpec("Net Pay", 50f, Paint.Align.RIGHT),
        ColumnSpec("Sign", 46f, Paint.Align.CENTER)
    )
    // Sum = 794pt exact

    private val complianceColumns = listOf(
        ColumnSpec("Sr", 18f, Paint.Align.CENTER),
        ColumnSpec("Code", 38f, Paint.Align.LEFT),
        ColumnSpec("Employee Name", 90f, Paint.Align.LEFT),
        ColumnSpec("Days", 28f, Paint.Align.RIGHT),
        ColumnSpec("BASIC", 40f, Paint.Align.RIGHT),
        ColumnSpec("DA", 36f, Paint.Align.RIGHT),
        ColumnSpec("HRA", 36f, Paint.Align.RIGHT),
        ColumnSpec("Tea/Cnt", 36f, Paint.Align.RIGHT),
        ColumnSpec("Conv", 36f, Paint.Align.RIGHT),
        ColumnSpec("Wash", 34f, Paint.Align.RIGHT),
        ColumnSpec("LWW", 36f, Paint.Align.RIGHT),
        ColumnSpec("OT", 36f, Paint.Align.RIGHT),
        ColumnSpec("Gross", 44f, Paint.Align.RIGHT),
        ColumnSpec("PF", 34f, Paint.Align.RIGHT),
        ColumnSpec("ESIC", 32f, Paint.Align.RIGHT),
        ColumnSpec("PT", 28f, Paint.Align.RIGHT),
        ColumnSpec("MLWF", 28f, Paint.Align.RIGHT),
        ColumnSpec("Adv/Oth", 38f, Paint.Align.RIGHT),
        ColumnSpec("Tot Ded", 40f, Paint.Align.RIGHT),
        ColumnSpec("Net Pay", 46f, Paint.Align.RIGHT),
        ColumnSpec("Sign", 40f, Paint.Align.CENTER)
    )
    // Sum = 794pt exact

    suspend fun generatePdf(
        context: Context,
        firm: BusinessProfile,
        siteLabel: String,
        monthYear: String,
        sheetType: SalarySheetType,
        rows: List<SalarySheetRow>,
        totals: SalarySheetTotals,
        serviceChargePercent: Double = 0.0,
        clientBillAmount: Double = 0.0
    ): Result<File> = withContext(Dispatchers.IO) {
        val document = PdfDocument()
        try {
            val periodLabel = PayrollFormatters.monthLabelFromKey(monthYear)
            val rowsPerPageFirst = 18
            val rowsPerPageNext = 21
            val chunks = mutableListOf<List<Pair<Int, SalarySheetRow>>>()
            val indexed = rows.mapIndexed { idx, row -> (idx + 1) to row }
            if (indexed.isEmpty()) {
                chunks.add(emptyList())
            } else {
                var pos = 0
                var first = true
                while (pos < indexed.size) {
                    val takeCount = if (first) rowsPerPageFirst else rowsPerPageNext
                    chunks.add(indexed.subList(pos, minOf(pos + takeCount, indexed.size)))
                    pos += takeCount
                    first = false
                }
            }

            val totalPages = chunks.size
            chunks.forEachIndexed { pageIdx, chunk ->
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageIdx + 1).create()
                val page = document.startPage(pageInfo)
                drawSheetPage(
                    canvas = page.canvas,
                    firm = firm,
                    siteLabel = siteLabel,
                    periodLabel = periodLabel,
                    sheetType = sheetType,
                    chunk = chunk,
                    totals = totals,
                    isLastPage = pageIdx == totalPages - 1,
                    pageNumber = pageIdx + 1,
                    totalPages = totalPages,
                    serviceChargePercent = serviceChargePercent,
                    clientBillAmount = clientBillAmount
                )
                document.finishPage(page)
            }

            val dir = File(context.cacheDir, "salary_slips").apply { mkdirs() }
            val firmSlug = (firm.shortCode.ifBlank { firm.companyName }).replace(Regex("[^a-zA-Z0-9]+"), "_")
            val siteSlug = siteLabel.replace(Regex("[^a-zA-Z0-9]+"), "_").trim('_').ifEmpty { "AllSites" }
            val file = File(dir, "SalarySheet_${firmSlug}_${siteSlug}_${sheetType.fileTag}_${monthYear}.pdf")
            FileOutputStream(file).use { out -> document.writeTo(out) }
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            document.close()
        }
    }

    private fun drawSheetPage(
        canvas: Canvas,
        firm: BusinessProfile,
        siteLabel: String,
        periodLabel: String,
        sheetType: SalarySheetType,
        chunk: List<Pair<Int, SalarySheetRow>>,
        totals: SalarySheetTotals,
        isLastPage: Boolean,
        pageNumber: Int,
        totalPages: Int,
        serviceChargePercent: Double,
        clientBillAmount: Double
    ) {
        val isCompliance = sheetType == SalarySheetType.COMPLIANCE
        val activeColumns = if (isCompliance) complianceColumns else actualColumns

        canvas.drawColor(Color.WHITE)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = BORDER
            strokeWidth = 0.7f
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 14f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(219, 234, 254)
            textSize = 8.5f
        }
        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK
            textSize = if (isCompliance) 6.4f else 6.8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val boldCellPaint = Paint(cellPaint).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (isCompliance) 6.4f else 6.8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val accentColor = if (isCompliance) EMERALD else AMBER

        // Top Header Banner
        var y = 18f
        val bannerH = if (pageNumber == 1) 58f else 36f
        fillPaint.color = NAVY
        canvas.drawRoundRect(RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + bannerH), 6f, 6f, fillPaint)
        fillPaint.color = accentColor
        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 4f, fillPaint)

        canvas.drawText(firm.companyName.take(48), MARGIN + 12f, y + 22f, titlePaint)
        if (pageNumber == 1) {
            val addr = firm.address.ifBlank { "Manpower Supply & Maintenance Services" }
            canvas.drawText(addr.take(90), MARGIN + 12f, y + 36f, subPaint)
            val meta = buildList {
                if (firm.gstNumber.isNotBlank()) add("GST: ${firm.gstNumber}")
                if (firm.phone.isNotBlank()) add("Ph: ${firm.phone}")
                add("Site / Company: $siteLabel")
                add("Month: $periodLabel")
            }.joinToString("   •   ")
            canvas.drawText(meta.take(110), MARGIN + 12f, y + 49f, subPaint)
        } else {
            canvas.drawText("$siteLabel  •  $periodLabel  •  Page $pageNumber of $totalPages", MARGIN + 12f, y + 31f, subPaint)
        }

        // Right-side Sheet Type Badge
        val badgeW = 190f
        val badgeRect = RectF(PAGE_WIDTH - MARGIN - badgeW - 10f, y + 10f, PAGE_WIDTH - MARGIN - 10f, y + bannerH - 8f)
        fillPaint.color = accentColor
        canvas.drawRoundRect(badgeRect, 5f, 5f, fillPaint)
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(sheetType.label.uppercase(Locale.US), badgeRect.centerX(), badgeRect.centerY() + 3f, badgePaint)

        y += bannerH + 10f

        // Table Header
        val headerH = 22f
        val rowH = 21f
        fillPaint.color = NAVY
        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + headerH, fillPaint)

        var x = MARGIN
        activeColumns.forEach { col ->
            headerPaint.textAlign = col.align
            val tx = when (col.align) {
                Paint.Align.LEFT -> x + 2.5f
                Paint.Align.RIGHT -> x + col.width - 2.5f
                Paint.Align.CENTER -> x + col.width / 2f
            }
            canvas.drawText(col.title, tx, y + 14f, headerPaint)
            x += col.width
        }
        y += headerH

        // Data Rows
        chunk.forEachIndexed { idx, (sr, r) ->
            if (idx % 2 == 1) {
                fillPaint.color = SURFACE
                canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + rowH, fillPaint)
            }
            val otStr = buildList {
                if (r.otDays > 0) add("${fmtNum(r.otDays)}d")
                if (r.otHours > 0) add("${fmtNum(r.otHours)}h")
            }.joinToString(" ").ifEmpty { "0" }
            val values = if (isCompliance) {
                val b = r.complianceBreakupEarned
                listOf(
                    sr.toString(),
                    r.employee.empCode.ifBlank { "—" }.take(8),
                    r.employee.fullName.take(19),
                    fmtNum(r.presentDays),
                    fmtAmt(b.basic),
                    fmtAmt(b.da),
                    fmtAmt(b.hra),
                    fmtAmt(b.teaCanteen),
                    fmtAmt(b.conveyance),
                    fmtAmt(b.washing),
                    fmtAmt(b.leaveWithWages),
                    fmtAmt(r.otPay),
                    fmtAmt(r.grossPay),
                    fmtAmt(r.pfDeduction),
                    fmtAmt(r.esicDeduction),
                    fmtAmt(r.ptrcDeduction),
                    fmtAmt(r.mlwfDeduction),
                    fmtAmt(r.advanceDeduction + r.otherDeduction),
                    fmtAmt(r.totalDeductions),
                    fmtAmt(r.netPay),
                    ""
                )
            } else {
                listOf(
                    sr.toString(),
                    r.employee.empCode.ifBlank { "—" }.take(9),
                    r.employee.fullName.take(22),
                    r.employee.siteLocation.ifBlank { "—" }.take(10),
                    fmtNum(r.presentDays),
                    fmtAmt(r.dailyRate),
                    fmtAmt(r.earnedWages),
                    otStr.take(8),
                    fmtAmt(r.effectiveOtHourlyRate),
                    fmtAmt(r.otPay),
                    fmtAmt(r.grossPay),
                    fmtAmt(r.pfDeduction),
                    fmtAmt(r.esicDeduction),
                    fmtAmt(r.ptrcDeduction),
                    fmtAmt(r.mlwfDeduction),
                    fmtAmt(r.advanceDeduction + r.otherDeduction),
                    fmtAmt(r.totalDeductions),
                    fmtAmt(r.netPay),
                    ""
                )
            }

            val netColIdx = if (isCompliance) 19 else 17
            x = MARGIN
            activeColumns.forEachIndexed { cIdx, col ->
                val p = if (cIdx == 2 || cIdx == netColIdx) boldCellPaint else cellPaint
                p.textAlign = col.align
                val tx = when (col.align) {
                    Paint.Align.LEFT -> x + 2.5f
                    Paint.Align.RIGHT -> x + col.width - 2.5f
                    Paint.Align.CENTER -> x + col.width / 2f
                }
                canvas.drawText(values[cIdx], tx, y + 14f, p)
                canvas.drawLine(x, y, x, y + rowH, strokePaint)
                x += col.width
            }
            canvas.drawLine(x, y, x, y + rowH, strokePaint)
            canvas.drawLine(MARGIN, y + rowH, PAGE_WIDTH - MARGIN, y + rowH, strokePaint)
            y += rowH
        }

        // Totals Row on Last Page
        if (isLastPage) {
            val totH = 24f
            fillPaint.color = LIGHT_BLUE
            canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + totH, fillPaint)
            val totValues = if (isCompliance) {
                listOf(
                    "", "", "TOTAL (${totals.employeeCount})",
                    fmtNum(totals.totalPresentDays),
                    fmtAmt(totals.totalCompBasic),
                    fmtAmt(totals.totalCompDa),
                    fmtAmt(totals.totalCompHra),
                    fmtAmt(totals.totalCompTeaCanteen),
                    fmtAmt(totals.totalCompConveyance),
                    fmtAmt(totals.totalCompWashing),
                    fmtAmt(totals.totalCompLeaveWithWages),
                    fmtAmt(totals.totalOtPay),
                    fmtAmt(totals.totalGross),
                    fmtAmt(totals.totalPf),
                    fmtAmt(totals.totalEsic),
                    fmtAmt(totals.totalPtrc),
                    fmtAmt(totals.totalMlwf),
                    fmtAmt(totals.totalAdvance + totals.totalOtherDed),
                    fmtAmt(totals.totalDeductions),
                    fmtAmt(totals.totalNetPay),
                    ""
                )
            } else {
                listOf(
                    "", "", "TOTAL (${totals.employeeCount})", "",
                    fmtNum(totals.totalPresentDays), "",
                    fmtAmt(totals.totalEarnedWages),
                    fmtNum(totals.totalOtHours) + "h", "",
                    fmtAmt(totals.totalOtPay),
                    fmtAmt(totals.totalGross),
                    fmtAmt(totals.totalPf),
                    fmtAmt(totals.totalEsic),
                    fmtAmt(totals.totalPtrc),
                    fmtAmt(totals.totalMlwf),
                    fmtAmt(totals.totalAdvance + totals.totalOtherDed),
                    fmtAmt(totals.totalDeductions),
                    fmtAmt(totals.totalNetPay),
                    ""
                )
            }
            x = MARGIN
            activeColumns.forEachIndexed { cIdx, col ->
                boldCellPaint.textAlign = col.align
                val tx = when (col.align) {
                    Paint.Align.LEFT -> x + 2.5f
                    Paint.Align.RIGHT -> x + col.width - 2.5f
                    Paint.Align.CENTER -> x + col.width / 2f
                }
                canvas.drawText(totValues[cIdx], tx, y + 15f, boldCellPaint)
                canvas.drawLine(x, y, x, y + totH, strokePaint)
                x += col.width
            }
            canvas.drawLine(x, y, x, y + totH, strokePaint)
            canvas.drawLine(MARGIN, y + totH, PAGE_WIDTH - MARGIN, y + totH, strokePaint)
            y += totH + 10f

            // Optional Billing, Piece-Rate & Carry-Forward Strip
            val billing = PayrollCalculator.calculateBillingSummary(
                totalGross = totals.totalGross,
                serviceChargePercent = serviceChargePercent,
                clientBillAmount = clientBillAmount
            )
            val summaryParts = buildList {
                if (totals.totalPiecePay > 0.0) {
                    add("Piece-Rate Total: ${fmtNum(totals.totalPieceUnits)} units (₹${fmtAmt(totals.totalPiecePay)})")
                }
                if (billing.serviceChargePercent > 0.0) {
                    add("Service Charge @${fmtNum(billing.serviceChargePercent)}%: ₹${fmtAmt(billing.serviceChargeAmount)}   |   Est. Bill: ₹${fmtAmt(billing.estimatedBillAmount)}")
                }
                if (billing.clientBillAmount > 0.0) {
                    add("Client Bill: ₹${fmtAmt(billing.clientBillAmount)}   |   Net Profit: ₹${fmtAmt(billing.netProfit)}")
                }
                if (totals.totalCarryForward > 0.0) {
                    add("Next Mo. Adv Carry-Fwd: ₹${fmtAmt(totals.totalCarryForward)}")
                }
            }
            if (summaryParts.isNotEmpty() && y + 26f < PAGE_HEIGHT - 60f) {
                fillPaint.color = SURFACE
                val boxRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 24f)
                canvas.drawRoundRect(boxRect, 4f, 4f, fillPaint)
                canvas.drawRoundRect(boxRect, 4f, 4f, strokePaint)
                val infoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = NAVY
                    textSize = 7.4f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                canvas.drawText(summaryParts.joinToString("     •     ").take(145), MARGIN + 8f, y + 15f, infoPaint)
                y += 32f
            }

            // Signatures footer
            val sigLineY = maxOf(y + 18f, PAGE_HEIGHT - 54f)
            canvas.drawLine(MARGIN + 10f, sigLineY, MARGIN + 170f, sigLineY, strokePaint)
            canvas.drawLine(PAGE_WIDTH - MARGIN - 170f, sigLineY, PAGE_WIDTH - MARGIN - 10f, sigLineY, strokePaint)
            val sigLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = SLATE
                textSize = 7.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            canvas.drawText("PREPARED BY / SITE SUPERVISOR", MARGIN + 10f, sigLineY + 12f, sigLabelPaint)
            canvas.drawText("AUTHORIZED SIGNATORY (${firm.shortCode.ifBlank { "FIRM" }})", PAGE_WIDTH - MARGIN - 170f, sigLineY + 12f, sigLabelPaint)
        }

        // Page Footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SLATE
            textSize = 7f
            textAlign = Paint.Align.CENTER
        }
        val stamp = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date())
        canvas.drawText(
            "CrewBook • ${sheetType.label} • $siteLabel • $periodLabel • Page $pageNumber of $totalPages • $stamp",
            PAGE_WIDTH / 2f,
            PAGE_HEIGHT - 16f,
            footerPaint
        )
    }

    private fun fmtAmt(v: Double): String =
        if (v == 0.0) "0" else String.format(Locale("en", "IN"), "%,d", v.roundToLong())

    private fun fmtNum(v: Double): String =
        if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.US, "%.1f", v)

    fun shareSheetPdf(context: Context, pdfFile: File, subject: String, body: String) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Salary Sheet PDF"))
    }

    fun previewSheetPdf(context: Context, pdfFile: File) {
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
