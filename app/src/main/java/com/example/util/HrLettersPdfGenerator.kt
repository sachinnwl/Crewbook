package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.model.BusinessProfile
import com.example.data.model.Employee
import com.example.data.model.ExitSettlement
import com.example.data.model.PayrollFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

enum class HrLetterType(val label: String, val subtitle: String) {
    OFFER_LETTER("Offer / Appointment Letter", "Formal engagement terms & site posting"),
    EXPERIENCE_CERT("Relieving & Experience Cert.", "Service period, trade & conduct letter"),
    GATE_PASS_REQUEST("Plant Gate Pass Request", "Single or batch worker entry authorization")
}

object HrLettersPdfGenerator {
    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 42f

    private val NAVY = Color.rgb(22, 50, 79)
    private val AMBER = Color.rgb(217, 119, 6)
    private val SLATE = Color.rgb(71, 85, 105)
    private val BORDER = Color.rgb(203, 213, 225)
    private val INK = Color.rgb(15, 23, 42)
    private val SURFACE = Color.rgb(245, 247, 250)

    private fun outputDir(context: Context): File =
        File(context.cacheDir, "salary_slips").apply { mkdirs() }

    private fun safeToken(raw: String, fallback: String = "Doc"): String =
        raw.replace(Regex("[^a-zA-Z0-9]+"), "_").trim('_').ifEmpty { fallback }

    private fun drawLetterhead(canvas: Canvas, profile: BusinessProfile?, titleBadge: String): Float {
        val firmName = profile?.companyName?.ifBlank { "Manpower Contracting Firm" } ?: "Manpower Contracting Firm"
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = NAVY }
        canvas.drawRect(0f, 0f, PAGE_W.toFloat(), 96f, fill)
        fill.color = AMBER
        canvas.drawRect(0f, 96f, PAGE_W.toFloat(), 100f, fill)

        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 18f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(219, 234, 254); textSize = 9.5f }
        canvas.drawText(firmName.uppercase(), MARGIN, 40f, namePaint)
        val addr = profile?.address?.ifBlank { "Registered Office — Industrial Manpower Services" } ?: "Industrial Manpower Services"
        canvas.drawText(addr.take(88), MARGIN, 58f, metaPaint)
        val regLine = buildList {
            if (!profile?.gstNumber.isNullOrBlank()) add("GST: ${profile!!.gstNumber}")
            if (!profile?.panNumber.isNullOrBlank()) add("PAN: ${profile!!.panNumber}")
            if (!profile?.phone.isNullOrBlank()) add("Ph: ${profile!!.phone}")
        }.joinToString("  •  ")
        if (regLine.isNotBlank()) canvas.drawText(regLine, MARGIN, 75f, metaPaint)

        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = NAVY; textSize = 11f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SLATE; textSize = 9.5f }
        canvas.drawText(titleBadge.uppercase(), MARGIN, 128f, badgePaint)
        canvas.drawText("Date: ${PayrollFormatters.formatReadableDate(PayrollFormatters.todayIso())}", PAGE_W - MARGIN - 130f, 128f, datePaint)

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BORDER; strokeWidth = 1f }
        canvas.drawLine(MARGIN, 138f, PAGE_W - MARGIN, 138f, linePaint)
        return 162f
    }

    private fun drawFooter(canvas: Canvas, profile: BusinessProfile?) {
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BORDER; strokeWidth = 0.8f }
        canvas.drawLine(MARGIN, PAGE_H - 120f, PAGE_W - MARGIN, PAGE_H - 120f, linePaint)
        val bold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = NAVY; textSize = 10f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val muted = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SLATE; textSize = 8.5f }
        val firmName = profile?.companyName?.ifBlank { "Authorised Signatory" } ?: "Authorised Signatory"
        canvas.drawText("For $firmName", MARGIN, PAGE_H - 96f, bold)
        canvas.drawText("Authorised Signatory / Manager", MARGIN, PAGE_H - 52f, muted)
        canvas.drawText("Generated via CrewBook • Computer-generated official document", MARGIN, PAGE_H - 26f, muted)
    }

    suspend fun generateLetterPdf(
        context: Context,
        type: HrLetterType,
        profile: BusinessProfile?,
        employees: List<Employee>,
        siteName: String,
        clientCompanyName: String,
        validUntilIso: String,
        dailyRateNote: String
    ): Result<File> = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create()
            val page = doc.startPage(pageInfo)
            val c = page.canvas
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; textSize = 11f }
            val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = NAVY; textSize = 11f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val maxW = PAGE_W - MARGIN * 2

            var y = drawLetterhead(c, profile, type.label)
            val primaryEmp = employees.firstOrNull()

            when (type) {
                HrLetterType.OFFER_LETTER -> {
                    val empName = primaryEmp?.fullName ?: "Employee Name"
                    val code = primaryEmp?.empCode ?: "—"
                    val role = primaryEmp?.designation?.ifBlank { "Site Technician / Worker" } ?: "Worker"
                    val doj = PayrollFormatters.formatReadableDate(primaryEmp?.dateOfJoining?.ifBlank { PayrollFormatters.todayIso() } ?: "")
                    val rate = dailyRateNote.ifBlank {
                        if ((primaryEmp?.actualDailyRate ?: 0.0) > 0.0) "${PayrollFormatters.formatInr(primaryEmp!!.actualDailyRate)} per day"
                        else "As per agreed contract rate card"
                    }

                    c.drawText("To,", MARGIN, y, bodyPaint); y += 18f
                    c.drawText("$empName  (Emp Code: $code)", MARGIN, y, boldPaint); y += 18f
                    if (!primaryEmp?.mobileNumber.isNullOrBlank()) {
                        c.drawText("Mobile: ${primaryEmp!!.mobileNumber}", MARGIN, y, bodyPaint); y += 18f
                    }
                    y += 14f
                    c.drawText("Subject: Offer & Appointment Letter — $role", MARGIN, y, boldPaint); y += 26f

                    val p1 = "Dear $empName,\n\nWe are pleased to appoint you as $role with ${profile?.companyName?.ifBlank { "our organization" }} on a contractual basis deployed at the $siteName site${if (clientCompanyName.isNotBlank()) " ($clientCompanyName)" else ""}, effective from $doj."
                    y = ClraRegisterExporter.drawWrappedText(c, p1, MARGIN, y, maxW, 17f, bodyPaint) + 18f

                    val p2 = "Compensation & Statutory Terms:\n• Wage Rate: $rate\n• Working Hours: 8 hours/day standard shift; overtime payable as per approved site sheet.\n• Statutory Benefits: EPF, ESIC, PT & MLWF applicable as per statutory eligibility rules.\n• Safety Compliance: Mandatory use of issued PPE (helmet, safety shoes, jacket) at site at all times."
                    y = ClraRegisterExporter.drawWrappedText(c, p2, MARGIN, y, maxW, 17f, bodyPaint) + 18f

                    val p3 = "You are required to carry original Aadhaar, PAN, and Bank Passbook details for verification and follow all client plant safety guidelines. This deployment is co-terminus with our site work order."
                    y = ClraRegisterExporter.drawWrappedText(c, p3, MARGIN, y, maxW, 17f, bodyPaint) + 28f

                    c.drawText("Candidate Acceptance Signature: ______________________", MARGIN, y, bodyPaint)
                }

                HrLetterType.EXPERIENCE_CERT -> {
                    val empName = primaryEmp?.fullName ?: "Employee Name"
                    val role = primaryEmp?.designation?.ifBlank { "Site Worker" } ?: "Site Worker"
                    val doj = PayrollFormatters.formatReadableDate(primaryEmp?.dateOfJoining.orEmpty())
                    val doe = PayrollFormatters.formatReadableDate(primaryEmp?.dateOfExit?.ifBlank { PayrollFormatters.todayIso() } ?: "")

                    c.drawText("TO WHOMSOEVER IT MAY CONCERN", MARGIN + 140f, y, boldPaint); y += 34f
                    val p1 = "This is to certify that Mr./Ms. $empName (Employee Code: ${primaryEmp?.empCode ?: "—"}) was employed with ${profile?.companyName?.ifBlank { "our firm" }} as $role and was deployed at our $siteName client site from $doj to $doe."
                    y = ClraRegisterExporter.drawWrappedText(c, p1, MARGIN, y, maxW, 18f, bodyPaint) + 20f

                    val p2 = "During his/her tenure with us, we found him/her to be punctual, hardworking, and sincere in discharging assigned duties. He/She has been relieved from his/her duties upon completion of service formalities, and all dues stand settled as per company records."
                    y = ClraRegisterExporter.drawWrappedText(c, p2, MARGIN, y, maxW, 18f, bodyPaint) + 20f

                    val p3 = "We wish $empName every success in all future endeavors."
                    y = ClraRegisterExporter.drawWrappedText(c, p3, MARGIN, y, maxW, 18f, bodyPaint)
                }

                HrLetterType.GATE_PASS_REQUEST -> {
                    c.drawText("To, The Safety / HR & Security Department", MARGIN, y, boldPaint); y += 18f
                    c.drawText("${clientCompanyName.ifBlank { siteName }} — Plant Gate Office", MARGIN, y, bodyPaint); y += 26f
                    c.drawText("Subject: Request for Plant Gate Pass Entry Authorization (${employees.size} Worker${if (employees.size == 1) "" else "s"})", MARGIN, y, boldPaint); y += 22f
                    val intro = "Dear Sir/Madam, kindly issue/renew plant entry gate passes for the below deployed personnel of ${profile?.companyName?.ifBlank { "our firm" }} at $siteName site${if (validUntilIso.isNotBlank()) " valid up to ${PayrollFormatters.formatReadableDate(validUntilIso)}" else ""}."
                    y = ClraRegisterExporter.drawWrappedText(c, intro, MARGIN, y, maxW, 16f, bodyPaint) + 18f

                    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SURFACE }
                    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = BORDER; strokeWidth = 0.8f }
                    val hdr = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = NAVY; textSize = 9f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    }
                    val cell = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; textSize = 8.5f }
                    c.drawRect(MARGIN, y, PAGE_W - MARGIN, y + 22f, fill)
                    c.drawRect(MARGIN, y, PAGE_W - MARGIN, y + 22f, stroke)
                    c.drawText("Sr", MARGIN + 6f, y + 14f, hdr)
                    c.drawText("Emp Code", MARGIN + 34f, y + 14f, hdr)
                    c.drawText("Worker Name", MARGIN + 104f, y + 14f, hdr)
                    c.drawText("Trade", MARGIN + 264f, y + 14f, hdr)
                    c.drawText("Aadhaar (Last 4)", MARGIN + 364f, y + 14f, hdr)
                    c.drawText("ESIC IP", MARGIN + 448f, y + 14f, hdr)
                    y += 22f

                    employees.take(22).forEachIndexed { idx, emp ->
                        c.drawRect(MARGIN, y, PAGE_W - MARGIN, y + 20f, stroke)
                        c.drawText("${idx + 1}", MARGIN + 6f, y + 13f, cell)
                        c.drawText(emp.empCode.take(10), MARGIN + 34f, y + 13f, cell)
                        c.drawText(emp.fullName.take(26), MARGIN + 104f, y + 13f, cell)
                        c.drawText(emp.designation.take(16), MARGIN + 264f, y + 13f, cell)
                        c.drawText(PayrollFormatters.maskAadhaar(emp.aadhaarNumber).takeLast(9), MARGIN + 364f, y + 13f, cell)
                        c.drawText(emp.esiNumber.take(12), MARGIN + 448f, y + 13f, cell)
                        y += 20f
                    }
                }
            }

            drawFooter(c, profile)
            doc.finishPage(page)

            val label = if (employees.size == 1) safeToken(employees.first().fullName) else "${safeToken(siteName)}_Batch${employees.size}"
            val file = File(outputDir(context), "${safeToken(type.name)}_${label}.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            doc.close()
        }
    }

    suspend fun generateFnfVoucherPdf(
        context: Context,
        settlement: ExitSettlement,
        profile: BusinessProfile?
    ): Result<File> = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create()
            val page = doc.startPage(pageInfo)
            val c = page.canvas
            val maxW = PAGE_W - MARGIN * 2

            var y = drawLetterhead(c, profile, "Full & Final Settlement / No-Dues Voucher")
            val bold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = NAVY; textSize = 11f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; textSize = 10.5f }
            val muted = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SLATE; textSize = 9.5f }
            val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = BORDER; strokeWidth = 0.8f }
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SURFACE }

            c.drawRoundRect(RectF(MARGIN, y, PAGE_W - MARGIN, y + 72f), 8f, 8f, fill)
            c.drawRoundRect(RectF(MARGIN, y, PAGE_W - MARGIN, y + 72f), 8f, 8f, stroke)
            c.drawText("${settlement.employeeName}  (${settlement.empCode})", MARGIN + 14f, y + 24f, bold)
            c.drawText("Site: ${settlement.siteLocation.ifBlank { "—" }}   •   Reason: ${settlement.exitReason}", MARGIN + 14f, y + 44f, text)
            c.drawText("DOJ: ${PayrollFormatters.formatReadableDate(settlement.dateOfJoining)}   •   Exit: ${PayrollFormatters.formatReadableDate(settlement.dateOfExit)}", MARGIN + 14f, y + 60f, muted)
            y += 96f

            fun drawLine(label: String, value: Double, isTotal: Boolean = false) {
                if (isTotal) {
                    c.drawRect(MARGIN, y - 4f, PAGE_W - MARGIN, y + 22f, fill)
                    c.drawText(label, MARGIN + 12f, y + 13f, bold)
                    c.drawText(PayrollFormatters.formatInr(value), PAGE_W - MARGIN - 110f, y + 13f, bold)
                    y += 30f
                } else {
                    c.drawText(label, MARGIN + 12f, y + 12f, text)
                    c.drawText(PayrollFormatters.formatInr(value), PAGE_W - MARGIN - 110f, y + 12f, text)
                    c.drawLine(MARGIN, y + 20f, PAGE_W - MARGIN, y + 20f, stroke)
                    y += 26f
                }
            }

            c.drawText("EARNINGS / PAYABLES", MARGIN, y, bold); y += 18f
            drawLine("Pending Wages", settlement.pendingWages)
            drawLine("Overtime Pay", settlement.otPay)
            drawLine("Bonus / Arrears / Gratuity", settlement.bonusOrArrears)
            val totalEarn = settlement.pendingWages + settlement.otPay + settlement.bonusOrArrears
            drawLine("Total Earnings (A)", totalEarn, isTotal = true)

            y += 10f
            c.drawText("DEDUCTIONS / RECOVERIES", MARGIN, y, bold); y += 18f
            drawLine("Pending Advance Deduction", settlement.advanceDeduction)
            drawLine("Unreturned / Lost PPE Cost", settlement.ppeDeduction)
            drawLine("Statutory Deductions (PF/ESIC/PT)", settlement.statutoryDeduction)
            drawLine("Other Deductions", settlement.otherDeduction)
            val totalDed = settlement.advanceDeduction + settlement.ppeDeduction + settlement.statutoryDeduction + settlement.otherDeduction
            drawLine("Total Deductions (B)", totalDed, isTotal = true)

            y += 10f
            drawLine("NET F&F SETTLEMENT (A - B)", settlement.netSettlement, isTotal = true)
            c.drawText(PayrollFormatters.amountInWordsIndian(settlement.netSettlement), MARGIN + 12f, y + 6f, muted)
            y += 30f
            c.drawText("Status: ${settlement.statusEnum.label}  •  Mode: ${settlement.paymentMode}  •  Paid On: ${PayrollFormatters.formatReadableDate(settlement.paymentDate)}", MARGIN + 12f, y, text)
            if (settlement.remarks.isNotBlank()) {
                y += 20f
                y = ClraRegisterExporter.drawWrappedText(c, "Remarks: ${settlement.remarks}", MARGIN + 12f, y, maxW - 24f, 15f, muted)
            }

            y += 50f
            c.drawText("I confirm full & final receipt of all dues and return of company PPE/gate pass.", MARGIN + 12f, y, muted)
            y += 36f
            c.drawText("Employee Signature: _____________________", MARGIN + 12f, y, text)

            drawFooter(c, profile)
            doc.finishPage(page)

            val file = File(outputDir(context), "FnF_NoDues_${safeToken(settlement.employeeName)}_${settlement.dateOfExit}.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            doc.close()
        }
    }
}
