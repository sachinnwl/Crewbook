package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.model.AdvanceEntry
import com.example.data.model.AdvanceType
import com.example.data.model.BusinessProfile
import com.example.data.model.Employee
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySheetType
import com.example.data.model.SiteIncident
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil

enum class ClraFormType(val code: String, val title: String, val subtitle: String) {
    FORM_XIII("Form XIII", "Register of Workmen Employed", "Contract Labour (R&A) Rule 75"),
    FORM_XVII("Form XVII", "Register of Wages", "Rule 78(1)(a)(i) — Earned Wages & Deductions"),
    FORM_XXII("Form XXII", "Register of Advances", "Rule 78(1)(a)(ii) — Advances & Recoveries"),
    FORM_XXIII("Form XXIII", "Register of Overtime", "Rule 78(1)(a)(iii) — Extra Hours & OT Pay")
}

object ClraRegisterExporter {

    private val NAVY = Color.rgb(22, 50, 79)
    private val LIGHT_NAVY = Color.rgb(235, 241, 248)
    private val BORDER = Color.rgb(203, 213, 225)
    private val SURFACE = Color.rgb(248, 250, 252)
    private val INK = Color.rgb(15, 23, 42)
    private val SLATE = Color.rgb(71, 85, 105)

    private fun outputDir(context: Context): File =
        File(context.cacheDir, "salary_slips").apply { mkdirs() }

    private fun safeToken(raw: String, fallback: String = "All"): String =
        raw.replace(Regex("[^a-zA-Z0-9]+"), "_").trim('_').ifEmpty { fallback }

    fun buildSheetForForm(
        formType: ClraFormType,
        profile: BusinessProfile?,
        siteLabel: String,
        monthYear: String,
        employees: List<Employee>,
        salaryRows: List<SalarySheetRow>,
        advances: List<AdvanceEntry>
    ): WorkbookSheet {
        val firmName = profile?.companyName?.ifBlank { "CrewBook Manpower Firm" } ?: "CrewBook Manpower Firm"
        val period = PayrollFormatters.monthLabelFromKey(monthYear)
        val rows = mutableListOf<SheetRowData>()
        rows.add(SheetRowData(listOf(CellVal.Text("$firmName — ${formType.code}: ${formType.title}")), XlsxEngine.STYLE_TITLE))
        rows.add(SheetRowData(listOf(CellVal.Text("Site: $siteLabel  |  Period: $period  |  ${formType.subtitle}")), XlsxEngine.STYLE_NORMAL))

        val widths: List<Double>
        when (formType) {
            ClraFormType.FORM_XIII -> {
                widths = listOf(6.0, 11.0, 24.0, 18.0, 10.0, 18.0, 14.0, 14.0, 16.0, 16.0, 12.0)
                rows.add(
                    SheetRowData(
                        listOf("Sr", "Emp Code", "Worker Name", "Father / Spouse", "Gender", "Designation", "DOJ", "DOE", "UAN", "ESIC IP", "Status")
                            .map { CellVal.Text(it) },
                        XlsxEngine.STYLE_HEADER
                    )
                )
                employees.forEachIndexed { idx, emp ->
                    rows.add(
                        SheetRowData(
                            listOf(
                                CellVal.Num((idx + 1).toDouble()),
                                CellVal.Text(emp.empCode),
                                CellVal.Text(emp.fullName),
                                CellVal.Text(emp.fatherOrSpouseName),
                                CellVal.Text(emp.gender),
                                CellVal.Text(emp.designation),
                                CellVal.Text(emp.dateOfJoining),
                                CellVal.Text(emp.dateOfExit),
                                CellVal.Text(emp.uanNumber),
                                CellVal.Text(emp.esiNumber),
                                CellVal.Text(emp.statusEnum.label)
                            )
                        )
                    )
                }
            }

            ClraFormType.FORM_XVII -> {
                widths = listOf(6.0, 11.0, 22.0, 14.0, 10.0, 10.0, 12.0, 12.0, 12.0, 10.0, 10.0, 10.0, 11.0, 12.0)
                rows.add(
                    SheetRowData(
                        listOf("Sr", "Code", "Name", "Designation", "Days", "Daily Rate", "Earned", "OT Pay", "Gross", "PF", "ESIC", "PT", "Advance", "Net Pay")
                            .map { CellVal.Text(it) },
                        XlsxEngine.STYLE_HEADER
                    )
                )
                salaryRows.forEachIndexed { idx, r ->
                    rows.add(
                        SheetRowData(
                            listOf(
                                CellVal.Num((idx + 1).toDouble()),
                                CellVal.Text(r.employee.empCode),
                                CellVal.Text(r.employee.fullName),
                                CellVal.Text(r.employee.designation),
                                CellVal.Num(r.presentDays),
                                CellVal.Num(r.dailyRate),
                                CellVal.Num(r.earnedWages),
                                CellVal.Num(r.otPay),
                                CellVal.Num(r.grossPay),
                                CellVal.Num(r.pfDeduction),
                                CellVal.Num(r.esicDeduction),
                                CellVal.Num(r.ptrcDeduction),
                                CellVal.Num(r.advanceDeduction),
                                CellVal.Num(r.netPay)
                            )
                        )
                    )
                }
                rows.add(
                    SheetRowData(
                        listOf(
                            CellVal.Text(""), CellVal.Text("TOTAL"), CellVal.Text("${salaryRows.size} Workers"),
                            CellVal.Text(""), CellVal.Num(salaryRows.sumOf { it.presentDays }), CellVal.Text(""),
                            CellVal.Num(salaryRows.sumOf { it.earnedWages }), CellVal.Num(salaryRows.sumOf { it.otPay }),
                            CellVal.Num(salaryRows.sumOf { it.grossPay }), CellVal.Num(salaryRows.sumOf { it.pfDeduction }),
                            CellVal.Num(salaryRows.sumOf { it.esicDeduction }), CellVal.Num(salaryRows.sumOf { it.ptrcDeduction }),
                            CellVal.Num(salaryRows.sumOf { it.advanceDeduction }), CellVal.Num(salaryRows.sumOf { it.netPay })
                        ),
                        XlsxEngine.STYLE_TOTAL
                    )
                )
            }

            ClraFormType.FORM_XXII -> {
                widths = listOf(6.0, 22.0, 14.0, 13.0, 13.0, 13.0, 14.0, 24.0)
                rows.add(
                    SheetRowData(
                        listOf("Sr", "Worker Name", "Site", "Date", "Type", "Amount", "Mode", "Purpose / Note")
                            .map { CellVal.Text(it) },
                        XlsxEngine.STYLE_HEADER
                    )
                )
                advances.forEachIndexed { idx, adv ->
                    rows.add(
                        SheetRowData(
                            listOf(
                                CellVal.Num((idx + 1).toDouble()),
                                CellVal.Text(adv.employeeName),
                                CellVal.Text(adv.siteLocation),
                                CellVal.Text(adv.entryDate),
                                CellVal.Text(adv.typeEnum.label),
                                CellVal.Num(adv.amount),
                                CellVal.Text(adv.paymentMode),
                                CellVal.Text(adv.note)
                            )
                        )
                    )
                }
                val given = advances.filter { it.typeEnum == AdvanceType.ADVANCE }.sumOf { it.amount }
                val rec = advances.filter { it.typeEnum == AdvanceType.RECOVERY }.sumOf { it.amount }
                rows.add(
                    SheetRowData(
                        listOf(
                            CellVal.Text(""), CellVal.Text("TOTAL GIVEN"), CellVal.Num(given),
                            CellVal.Text("RECOVERED"), CellVal.Num(rec),
                            CellVal.Text("NET"), CellVal.Num(given - rec), CellVal.Text("")
                        ),
                        XlsxEngine.STYLE_TOTAL
                    )
                )
            }

            ClraFormType.FORM_XXIII -> {
                widths = listOf(6.0, 11.0, 22.0, 16.0, 10.0, 10.0, 12.0, 13.0, 14.0)
                rows.add(
                    SheetRowData(
                        listOf("Sr", "Code", "Worker Name", "Designation", "OT Days", "OT Hrs", "OT Rate/Hr", "OT Earnings", "Site")
                            .map { CellVal.Text(it) },
                        XlsxEngine.STYLE_HEADER
                    )
                )
                val otRows = salaryRows.filter { it.otDays > 0.0 || it.otHours > 0.0 || it.otPay > 0.0 }
                otRows.forEachIndexed { idx, r ->
                    rows.add(
                        SheetRowData(
                            listOf(
                                CellVal.Num((idx + 1).toDouble()),
                                CellVal.Text(r.employee.empCode),
                                CellVal.Text(r.employee.fullName),
                                CellVal.Text(r.employee.designation),
                                CellVal.Num(r.otDays),
                                CellVal.Num(r.otHours),
                                CellVal.Num(r.effectiveOtHourlyRate),
                                CellVal.Num(r.otPay),
                                CellVal.Text(r.employee.siteLocation)
                            )
                        )
                    )
                }
                rows.add(
                    SheetRowData(
                        listOf(
                            CellVal.Text(""), CellVal.Text("TOTAL"), CellVal.Text("${otRows.size} Workers"),
                            CellVal.Text(""), CellVal.Num(otRows.sumOf { it.otDays }),
                            CellVal.Num(otRows.sumOf { it.otHours }), CellVal.Text(""),
                            CellVal.Num(otRows.sumOf { it.otPay }), CellVal.Text("")
                        ),
                        XlsxEngine.STYLE_TOTAL
                    )
                )
            }
        }
        return WorkbookSheet(
            name = formType.code.replace(" ", "_"),
            rows = rows,
            columnWidths = widths
        )
    }

    suspend fun exportFormXlsx(
        context: Context,
        formType: ClraFormType,
        profile: BusinessProfile?,
        siteLabel: String,
        monthYear: String,
        sheetType: SalarySheetType,
        employees: List<Employee>,
        salaryRows: List<SalarySheetRow>,
        advances: List<AdvanceEntry>
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val sheet = buildSheetForForm(formType, profile, siteLabel, monthYear, employees, salaryRows, advances)
            val fileName = "${safeToken(formType.code)}_${safeToken(siteLabel)}_${monthYear}_${sheetType.shortLabel}.xlsx"
            val file = File(outputDir(context), fileName)
            XlsxEngine.writeWorkbook(file, listOf(sheet))
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportFullAuditPackXlsx(
        context: Context,
        profile: BusinessProfile?,
        siteLabel: String,
        monthYear: String,
        employees: List<Employee>,
        salaryRows: List<SalarySheetRow>,
        advances: List<AdvanceEntry>
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val sheets = ClraFormType.entries.map {
                buildSheetForForm(it, profile, siteLabel, monthYear, employees, salaryRows, advances)
            }
            val fileName = "CLRA_AuditPack_${safeToken(siteLabel)}_${monthYear}.xlsx"
            val file = File(outputDir(context), fileName)
            XlsxEngine.writeWorkbook(file, sheets)
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportFormPdf(
        context: Context,
        formType: ClraFormType,
        profile: BusinessProfile?,
        siteLabel: String,
        monthYear: String,
        employees: List<Employee>,
        salaryRows: List<SalarySheetRow>,
        advances: List<AdvanceEntry>
    ): Result<File> = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        try {
            val pageW = 842 // A4 Landscape
            val pageH = 595
            val margin = 28f
            val rowH = 19f
            val maxRowsPerPage = 22

            val headers: List<String>
            val colRatios: List<Float>
            val body: List<List<String>>
            when (formType) {
                ClraFormType.FORM_XIII -> {
                    headers = listOf("Sr", "Code", "Worker Name", "Designation", "DOJ", "UAN", "ESIC IP", "Status")
                    colRatios = listOf(0.05f, 0.09f, 0.22f, 0.16f, 0.11f, 0.14f, 0.13f, 0.10f)
                    body = employees.mapIndexed { i, e ->
                        listOf("${i + 1}", e.empCode, e.fullName, e.designation, e.dateOfJoining, e.uanNumber, e.esiNumber, e.statusEnum.label)
                    }
                }
                ClraFormType.FORM_XVII -> {
                    headers = listOf("Sr", "Code", "Worker Name", "Days", "Rate", "Earned", "OT Pay", "Gross", "Ded.", "Net Pay")
                    colRatios = listOf(0.05f, 0.09f, 0.23f, 0.07f, 0.08f, 0.10f, 0.09f, 0.10f, 0.09f, 0.10f)
                    body = salaryRows.mapIndexed { i, r ->
                        listOf(
                            "${i + 1}", r.employee.empCode, r.employee.fullName,
                            PayrollFormatters.formatNumber(r.presentDays),
                            PayrollFormatters.formatNumber(r.dailyRate),
                            PayrollFormatters.formatInr(r.earnedWages),
                            PayrollFormatters.formatInr(r.otPay),
                            PayrollFormatters.formatInr(r.grossPay),
                            PayrollFormatters.formatInr(r.totalDeductions),
                            PayrollFormatters.formatInr(r.netPay)
                        )
                    }
                }
                ClraFormType.FORM_XXII -> {
                    headers = listOf("Sr", "Worker Name", "Site", "Date", "Type", "Amount", "Mode", "Note")
                    colRatios = listOf(0.05f, 0.21f, 0.13f, 0.11f, 0.12f, 0.11f, 0.10f, 0.17f)
                    body = advances.mapIndexed { i, a ->
                        listOf("${i + 1}", a.employeeName, a.siteLocation, a.entryDate, a.typeEnum.label, PayrollFormatters.formatInr(a.amount), a.paymentMode, a.note)
                    }
                }
                ClraFormType.FORM_XXIII -> {
                    headers = listOf("Sr", "Code", "Worker Name", "Designation", "OT Days", "OT Hrs", "Rate/Hr", "OT Pay")
                    colRatios = listOf(0.06f, 0.10f, 0.25f, 0.18f, 0.10f, 0.10f, 0.10f, 0.11f)
                    body = salaryRows.filter { it.otDays > 0 || it.otHours > 0 || it.otPay > 0 }.mapIndexed { i, r ->
                        listOf(
                            "${i + 1}", r.employee.empCode, r.employee.fullName, r.employee.designation,
                            PayrollFormatters.formatNumber(r.otDays),
                            PayrollFormatters.formatNumber(r.otHours),
                            PayrollFormatters.formatNumber(r.effectiveOtHourlyRate),
                            PayrollFormatters.formatInr(r.otPay)
                        )
                    }
                }
            }

            val totalPages = ceil(body.size.coerceAtLeast(1) / maxRowsPerPage.toDouble()).toInt()
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; color = BORDER; strokeWidth = 0.7f
            }
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE; textSize = 13f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(219, 234, 254); textSize = 8.5f
            }
            val hdrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = NAVY; textSize = 8f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = INK; textSize = 7.6f
            }
            val contentW = pageW - margin * 2
            val firmName = profile?.companyName?.ifBlank { "CrewBook Manpower Firm" } ?: "CrewBook Manpower Firm"
            val period = PayrollFormatters.monthLabelFromKey(monthYear)

            for (p in 0 until totalPages) {
                val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, p + 1).create()
                val page = doc.startPage(pageInfo)
                val canvas = page.canvas

                fillPaint.color = NAVY
                canvas.drawRoundRect(RectF(margin, margin, pageW - margin, margin + 46f), 6f, 6f, fillPaint)
                canvas.drawText("$firmName  —  ${formType.code}: ${formType.title}", margin + 12f, margin + 20f, titlePaint)
                canvas.drawText("Site: $siteLabel  |  Month: $period  |  ${formType.subtitle}  |  Page ${p + 1}/$totalPages", margin + 12f, margin + 35f, subPaint)

                var y = margin + 58f
                fillPaint.color = LIGHT_NAVY
                canvas.drawRect(margin, y, pageW - margin, y + 22f, fillPaint)
                canvas.drawRect(margin, y, pageW - margin, y + 22f, strokePaint)

                var x = margin
                headers.forEachIndexed { i, h ->
                    val cw = contentW * colRatios[i]
                    canvas.drawText(h, x + 4f, y + 14f, hdrPaint)
                    x += cw
                }
                y += 22f

                val slice = body.drop(p * maxRowsPerPage).take(maxRowsPerPage)
                if (slice.isEmpty()) {
                    canvas.drawText("No records for this selection.", margin + 8f, y + 16f, cellPaint)
                } else {
                    slice.forEachIndexed { rIdx, row ->
                        if (rIdx % 2 == 1) {
                            fillPaint.color = SURFACE
                            canvas.drawRect(margin, y, pageW - margin, y + rowH, fillPaint)
                        }
                        canvas.drawRect(margin, y, pageW - margin, y + rowH, strokePaint)
                        var cx = margin
                        row.forEachIndexed { i, value ->
                            val cw = contentW * colRatios[i]
                            val maxChars = ((cw - 6f) / 4.2f).toInt().coerceAtLeast(3)
                            val txt = if (value.length > maxChars) value.take(maxChars - 1) + "…" else value
                            canvas.drawText(txt, cx + 4f, y + 13f, cellPaint)
                            cx += cw
                        }
                        y += rowH
                    }
                }

                val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SLATE; textSize = 7.5f }
                canvas.drawText("Generated by CrewBook • Signature of Contractor / Authorised Representative: ______________________", margin, pageH - 18f, footPaint)
                doc.finishPage(page)
            }

            val fileName = "${safeToken(formType.code)}_${safeToken(siteLabel)}_${monthYear}.pdf"
            val file = File(outputDir(context), fileName)
            FileOutputStream(file).use { doc.writeTo(it) }
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            doc.close()
        }
    }

    suspend fun exportBonusGratuityXlsx(
        context: Context,
        fyLabel: String,
        bonusRows: List<BonusEligibilityRow>,
        gratuityRows: List<GratuityEligibilityRow>
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val bRows = mutableListOf<SheetRowData>()
            bRows.add(SheetRowData(listOf(CellVal.Text("Statutory Bonus Sheet — $fyLabel")), XlsxEngine.STYLE_TITLE))
            bRows.add(
                SheetRowData(
                    listOf("Code", "Name", "Site", "Days Worked", "Annual Wages", "Eligible", "Bonus %", "Bonus Amount").map { CellVal.Text(it) },
                    XlsxEngine.STYLE_HEADER
                )
            )
            bonusRows.forEach { r ->
                bRows.add(
                    SheetRowData(
                        listOf(
                            CellVal.Text(r.employee.empCode),
                            CellVal.Text(r.employee.fullName),
                            CellVal.Text(r.employee.siteLocation),
                            CellVal.Num(r.daysWorked),
                            CellVal.Num(r.annualWages),
                            CellVal.Text(if (r.eligible) "Yes" else "No"),
                            CellVal.Num(r.bonusPercent),
                            CellVal.Num(r.bonusAmount)
                        )
                    )
                )
            }
            val gRows = mutableListOf<SheetRowData>()
            gRows.add(SheetRowData(listOf(CellVal.Text("Gratuity Eligibility Register (15/26 Formula)")), XlsxEngine.STYLE_TITLE))
            gRows.add(
                SheetRowData(
                    listOf("Code", "Name", "Site", "DOJ", "Years", "Last Monthly Wage", "Eligible", "Gratuity Amount").map { CellVal.Text(it) },
                    XlsxEngine.STYLE_HEADER
                )
            )
            gratuityRows.forEach { r ->
                gRows.add(
                    SheetRowData(
                        listOf(
                            CellVal.Text(r.employee.empCode),
                            CellVal.Text(r.employee.fullName),
                            CellVal.Text(r.employee.siteLocation),
                            CellVal.Text(r.employee.dateOfJoining),
                            CellVal.Num(r.serviceYears),
                            CellVal.Num(r.lastMonthlyWage),
                            CellVal.Text(if (r.eligible) "Yes" else "No"),
                            CellVal.Num(r.gratuityAmount)
                        )
                    )
                )
            }
            val file = File(outputDir(context), "Bonus_Gratuity_${safeToken(fyLabel)}.xlsx")
            XlsxEngine.writeWorkbook(
                file,
                listOf(
                    WorkbookSheet("Bonus", bRows, listOf(11.0, 22.0, 14.0, 12.0, 14.0, 9.0, 9.0, 14.0)),
                    WorkbookSheet("Gratuity", gRows, listOf(11.0, 22.0, 14.0, 12.0, 9.0, 15.0, 9.0, 14.0))
                )
            )
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportIncidentPdf(
        context: Context,
        profile: BusinessProfile?,
        incident: SiteIncident
    ): Result<File> = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = doc.startPage(pageInfo)
            val c = page.canvas
            val margin = 36f
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = NAVY }
            c.drawRoundRect(RectF(margin, margin, 595 - margin, margin + 66f), 8f, 8f, fill)
            val whiteBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE; textSize = 16f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val whiteSub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(219, 234, 254); textSize = 10f }
            c.drawText(profile?.companyName?.ifBlank { "CrewBook HSE Report" } ?: "CrewBook HSE Report", margin + 16f, margin + 28f, whiteBold)
            c.drawText("Site Safety Incident / HSE Report  •  Site: ${incident.siteLocation.ifBlank { "General" }}", margin + 16f, margin + 48f, whiteSub)

            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = SLATE; textSize = 9.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; textSize = 11f }

            var y = margin + 96f
            val pairs = listOf(
                "Incident Date" to PayrollFormatters.formatReadableDate(incident.incidentDate),
                "Category" to incident.categoryEnum.label,
                "Severity" to incident.severityEnum.label,
                "Status" to incident.statusEnum.label,
                "ESIC / WC Claim" to incident.claimStatusEnum.label,
                "Worker(s) Involved" to incident.employeeNamesSummary.ifBlank { "Not specified" }
            )
            pairs.forEach { (k, v) ->
                c.drawText(k.uppercase(), margin, y, labelPaint)
                c.drawText(v, margin + 160f, y, bodyPaint)
                y += 26f
            }
            y += 14f
            c.drawText("DESCRIPTION", margin, y, labelPaint)
            y += 18f
            y = drawWrappedText(c, incident.description.ifBlank { "—" }, margin, y, 520f, 16f, bodyPaint)
            y += 22f
            c.drawText("CORRECTIVE ACTION TAKEN", margin, y, labelPaint)
            y += 18f
            y = drawWrappedText(c, incident.actionTaken.ifBlank { "Pending review" }, margin, y, 520f, 16f, bodyPaint)

            y += 56f
            c.drawText("Site Supervisor Signature: ___________________", margin, y, bodyPaint)
            c.drawText("Authorised Manager: ___________________", margin + 280f, y, bodyPaint)

            doc.finishPage(page)
            val file = File(outputDir(context), "HSE_Incident_${safeToken(incident.siteLocation)}_${incident.incidentDate}.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            doc.close()
        }
    }

    internal fun drawWrappedText(
        canvas: Canvas,
        text: String,
        x: Float,
        startY: Float,
        maxWidth: Float,
        lineHeight: Float,
        paint: Paint
    ): Float {
        var y = startY
        text.split("\n").forEach { para ->
            val words = para.split(" ")
            var line = ""
            words.forEach { w ->
                val test = if (line.isEmpty()) w else "$line $w"
                if (paint.measureText(test) > maxWidth && line.isNotEmpty()) {
                    canvas.drawText(line, x, y, paint)
                    y += lineHeight
                    line = w
                } else {
                    line = test
                }
            }
            if (line.isNotEmpty()) {
                canvas.drawText(line, x, y, paint)
                y += lineHeight
            }
        }
        return y
    }
}
