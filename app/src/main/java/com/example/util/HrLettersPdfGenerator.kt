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
import com.example.data.model.SalarySheetType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class HrLetterType(val label: String, val subtitle: String) {
    OFFER_LETTER("Offer / Appointment Letter", "Formal engagement terms & site posting"),
    REAPPOINTMENT("Re-appointment Letter", "Revised role, site or renewed terms"),
    PROMOTION("Promotion / Salary Hike", "Skill upgrade & daily wage revision letter"),
    EXPERIENCE_CERT("Relieving & Experience Cert.", "Service period, trade & conduct letter"),
    GATE_PASS_REQUEST("Plant Gate Pass Request", "Single or batch worker entry authorization");

    val isAppointmentFamily: Boolean
        get() = this == OFFER_LETTER || this == REAPPOINTMENT || this == PROMOTION

    companion object {
        fun fromRaw(raw: String?): HrLetterType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OFFER_LETTER
    }
}

data class RateDelta(
    val oldRate: Double,
    val newRate: Double,
    val diff: Double,
    val pct: Double?,
    val formatted: String
)

enum class HrLetterField(val label: String) {
    FULL_NAME("Full Name"),
    EMP_CODE("Employee Code"),
    DESIGNATION("Designation / Trade"),
    SITE("Contract Site"),
    DATE_OF_JOINING("Date of Joining"),
    DATE_OF_EXIT("Date of Exit"),
    MOBILE("Mobile Number"),
    DAILY_RATE("Daily Wage Rate")
}

data class HrLetterReadiness(
    val missingFields: List<HrLetterField>,
    val missingFirmDetails: List<String> = emptyList()
) {
    val isReady: Boolean get() = missingFields.isEmpty()
    val missingCount: Int get() = missingFields.size
}

object HrLettersPdfGenerator {
    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 40f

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

    fun resolveEffectiveDesignation(employee: Employee): String =
        employee.designation.trim().ifBlank { employee.skillLevelName.trim() }

    fun computeRateDelta(oldRate: Double, newRate: Double): RateDelta {
        val safeOld = oldRate.coerceAtLeast(0.0)
        val safeNew = newRate.coerceAtLeast(0.0)
        val diff = safeNew - safeOld
        val pct = if (safeOld > 0.0) (diff / safeOld) * 100.0 else null
        val formatted = when {
            safeOld <= 0.0 && safeNew <= 0.0 -> "No change"
            safeOld <= 0.0 -> "New rate: ${PayrollFormatters.formatInr(safeNew)}/d"
            abs(diff) < 0.01 -> "No change"
            else -> {
                val sign = if (diff > 0.0) "+" else "-"
                val pctStr = pct?.let { " (${sign}${((abs(it) * 10.0).roundToInt() / 10.0)}%)" }.orEmpty()
                "${sign}${PayrollFormatters.formatInr(abs(diff))}/d$pctStr"
            }
        }
        return RateDelta(safeOld, safeNew, diff, pct, formatted)
    }

    fun formatRevisionLogEntry(
        type: HrLetterType,
        effectiveDateIso: String,
        oldSkill: String,
        newSkill: String,
        oldRate: Double,
        newRate: Double,
        rateBasis: SalarySheetType,
        refNo: String = ""
    ): String {
        val dateText = PayrollFormatters.formatReadableDate(
            effectiveDateIso.ifBlank { PayrollFormatters.todayIso() }
        )
        val verb = when (type) {
            HrLetterType.PROMOTION -> "Promoted/Hike"
            HrLetterType.REAPPOINTMENT -> "Re-appointed"
            else -> "Appointed"
        }
        val basisLabel = if (rateBasis == SalarySheetType.COMPLIANCE) "Compliance" else "Actual"
        val fromPart = listOf(
            oldSkill.ifBlank { "—" },
            if (oldRate > 0.0) "${PayrollFormatters.formatInr(oldRate)}/d" else ""
        ).filter { it.isNotBlank() }.joinToString(" ")
        val toPart = listOf(
            newSkill.ifBlank { "—" },
            if (newRate > 0.0) "${PayrollFormatters.formatInr(newRate)}/d $basisLabel" else basisLabel
        ).filter { it.isNotBlank() }.joinToString(" ")
        val refPart = if (refNo.isNotBlank()) " • Ref $refNo" else ""
        return "[$dateText] $verb: $fromPart → $toPart$refPart"
    }

    fun checkReadiness(employee: Employee, type: HrLetterType, profile: BusinessProfile? = null): HrLetterReadiness {
        val missing = mutableListOf<HrLetterField>()
        val effRole = resolveEffectiveDesignation(employee)
        when (type) {
            HrLetterType.OFFER_LETTER,
            HrLetterType.REAPPOINTMENT,
            HrLetterType.PROMOTION -> {
                if (employee.fullName.isBlank()) missing += HrLetterField.FULL_NAME
                if (employee.empCode.isBlank()) missing += HrLetterField.EMP_CODE
                if (effRole.isBlank()) missing += HrLetterField.DESIGNATION
                if (employee.siteLocation.isBlank()) missing += HrLetterField.SITE
                if (employee.dateOfJoining.isBlank()) missing += HrLetterField.DATE_OF_JOINING
                if (employee.mobileNumber.filter { it.isDigit() }.length < 10) missing += HrLetterField.MOBILE
                if (employee.actualDailyRate <= 0.0 && employee.complianceDailyRate <= 0.0) {
                    missing += HrLetterField.DAILY_RATE
                }
            }
            HrLetterType.EXPERIENCE_CERT -> {
                if (employee.fullName.isBlank()) missing += HrLetterField.FULL_NAME
                if (employee.empCode.isBlank()) missing += HrLetterField.EMP_CODE
                if (effRole.isBlank()) missing += HrLetterField.DESIGNATION
                if (employee.siteLocation.isBlank()) missing += HrLetterField.SITE
                if (employee.dateOfJoining.isBlank()) missing += HrLetterField.DATE_OF_JOINING
                if (employee.dateOfExit.isBlank()) missing += HrLetterField.DATE_OF_EXIT
                if (employee.mobileNumber.filter { it.isDigit() }.length < 10) missing += HrLetterField.MOBILE
            }
            HrLetterType.GATE_PASS_REQUEST -> Unit
        }
        val firmMissing = buildList {
            if (profile?.companyName.isNullOrBlank()) add("Firm Name")
            if (profile?.address.isNullOrBlank()) add("Firm Address")
        }
        return HrLetterReadiness(missingFields = missing, missingFirmDetails = firmMissing)
    }

    fun buildRefNumber(type: HrLetterType, profile: BusinessProfile?, emp: Employee?): String {
        val firmCode = profile?.shortCode?.ifBlank { "CB" }?.uppercase(Locale.US) ?: "CB"
        val docCode = when (type) {
            HrLetterType.OFFER_LETTER -> "APT"
            HrLetterType.REAPPOINTMENT -> "REAPT"
            HrLetterType.PROMOTION -> "PRM"
            HrLetterType.EXPERIENCE_CERT -> "EXP"
            HrLetterType.GATE_PASS_REQUEST -> "GPR"
        }
        val today = PayrollFormatters.todayIso().replace("-", "").take(6)
        val empToken = emp?.empCode?.let { safeToken(it, "GEN").take(10).uppercase(Locale.US) } ?: "BATCH"
        return "$firmCode/$docCode/$today/$empToken"
    }

    private fun drawLetterhead(
        canvas: Canvas,
        profile: BusinessProfile?,
        titleBadge: String,
        refNumber: String = ""
    ): Float {
        val firmName = profile?.companyName?.ifBlank { "Manpower Contracting Firm" } ?: "Manpower Contracting Firm"
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = NAVY }
        canvas.drawRect(0f, 0f, PAGE_W.toFloat(), 92f, fill)
        fill.color = AMBER
        canvas.drawRect(0f, 92f, PAGE_W.toFloat(), 96f, fill)

        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 17f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(219, 234, 254); textSize = 9f }
        canvas.drawText(firmName.uppercase(Locale.US).take(54), MARGIN, 38f, namePaint)
        val addr = profile?.address?.ifBlank { "Registered Office — Industrial Manpower Services" } ?: "Industrial Manpower Services"
        canvas.drawText(addr.take(92), MARGIN, 56f, metaPaint)
        val regLine = buildList {
            if (!profile?.gstNumber.isNullOrBlank()) add("GST: ${profile!!.gstNumber}")
            if (!profile?.panNumber.isNullOrBlank()) add("PAN: ${profile!!.panNumber}")
            if (!profile?.phone.isNullOrBlank()) add("Ph: ${profile!!.phone}")
            if (!profile?.email.isNullOrBlank()) add(profile!!.email)
        }.joinToString("  •  ")
        if (regLine.isNotBlank()) canvas.drawText(regLine.take(98), MARGIN, 73f, metaPaint)

        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = NAVY; textSize = 11f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SLATE; textSize = 8.8f; textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(titleBadge.uppercase(Locale.US), MARGIN, 122f, badgePaint)
        val rightX = PAGE_W - MARGIN
        if (refNumber.isNotBlank()) {
            canvas.drawText("Ref: $refNumber", rightX, 114f, datePaint)
            canvas.drawText("Date: ${PayrollFormatters.formatReadableDate(PayrollFormatters.todayIso())}", rightX, 127f, datePaint)
        } else {
            canvas.drawText("Date: ${PayrollFormatters.formatReadableDate(PayrollFormatters.todayIso())}", rightX, 122f, datePaint)
        }

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BORDER; strokeWidth = 1f }
        canvas.drawLine(MARGIN, 136f, PAGE_W - MARGIN, 136f, linePaint)
        return 154f
    }

    private fun drawFooter(
        canvas: Canvas,
        profile: BusinessProfile?,
        showAcceptanceBlock: Boolean = false,
        employeeName: String = ""
    ) {
        val sigTop = PAGE_H - 118f
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BORDER; strokeWidth = 0.8f }
        canvas.drawLine(MARGIN, sigTop, PAGE_W - MARGIN, sigTop, linePaint)

        val bold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = NAVY; textSize = 9.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val muted = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SLATE; textSize = 8.5f }
        val firmName = profile?.companyName?.ifBlank { "Authorised Signatory" } ?: "Authorised Signatory"

        canvas.drawText("For ${firmName.take(40)}", MARGIN, sigTop + 20f, bold)
        canvas.drawText("___________________________", MARGIN, sigTop + 56f, muted)
        canvas.drawText("Authorised Signatory / Manager", MARGIN, sigTop + 70f, muted)

        if (showAcceptanceBlock) {
            val rightStart = PAGE_W - MARGIN - 190f
            canvas.drawText("Accepted & Agreed By", rightStart, sigTop + 20f, bold)
            canvas.drawText("___________________________", rightStart, sigTop + 56f, muted)
            canvas.drawText(employeeName.ifBlank { "Employee Signature & Date" }.take(34), rightStart, sigTop + 70f, muted)
        }

        canvas.drawText(
            "Generated via CrewBook • Official computer-generated HR record",
            MARGIN,
            PAGE_H - 22f,
            muted
        )
    }

    private fun drawSummaryBox(
        canvas: Canvas,
        startY: Float,
        rows: List<Pair<String, String>>
    ): Float {
        val rowH = 19f
        val boxH = rows.size * rowH + 8f
        val boxTop = startY
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SURFACE }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = BORDER; strokeWidth = 0.8f
        }
        val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SLATE; textSize = 9f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; textSize = 9.5f }
        canvas.drawRoundRect(RectF(MARGIN, boxTop, PAGE_W - MARGIN, boxTop + boxH), 6f, 6f, fill)
        canvas.drawRoundRect(RectF(MARGIN, boxTop, PAGE_W - MARGIN, boxTop + boxH), 6f, 6f, stroke)

        var y = boxTop + 16f
        val valX = MARGIN + 150f
        rows.forEachIndexed { idx, (label, value) ->
            canvas.drawText(label, MARGIN + 12f, y, keyPaint)
            canvas.drawText(value.take(66), valX, y, valPaint)
            if (idx < rows.lastIndex) {
                canvas.drawLine(MARGIN + 10f, y + 6f, PAGE_W - MARGIN - 10f, y + 6f, stroke)
            }
            y += rowH
        }
        return boxTop + boxH + 14f
    }

    suspend fun generateLetterPdf(
        context: Context,
        type: HrLetterType,
        profile: BusinessProfile?,
        employees: List<Employee>,
        siteName: String,
        clientCompanyName: String,
        validUntilIso: String,
        dailyRateNote: String,
        customRemarks: String = "",
        rateBasis: SalarySheetType = SalarySheetType.ACTUAL,
        effectiveDateIso: String = "",
        prevSkillName: String = "",
        prevDailyRate: Double = 0.0
    ): Result<File> = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create()
            val page = doc.startPage(pageInfo)
            val c = page.canvas
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; textSize = 9.8f }
            val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; textSize = 9.2f }
            val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = NAVY; textSize = 10.2f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = NAVY; textSize = 9.6f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val maxW = PAGE_W - MARGIN * 2
            val maxContentY = PAGE_H - 130f

            val primaryEmp = employees.firstOrNull()
            val refNumber = buildRefNumber(type, profile, primaryEmp)
            var y = drawLetterhead(c, profile, type.label, refNumber)

            when (type) {
                HrLetterType.OFFER_LETTER,
                HrLetterType.REAPPOINTMENT,
                HrLetterType.PROMOTION -> {
                    val empName = primaryEmp?.fullName?.ifBlank { "Employee Name" } ?: "Employee Name"
                    val code = primaryEmp?.empCode?.ifBlank { "—" } ?: "—"
                    val role = primaryEmp?.let { resolveEffectiveDesignation(it) }?.ifBlank { "Site Technician / Worker" } ?: "Worker"
                    val skillLabel = primaryEmp?.skillLevelName.orEmpty()
                    val effSite = siteName.ifBlank { primaryEmp?.siteLocation.orEmpty() }.ifBlank { "Contract Site" }
                    val firmName = profile?.companyName?.ifBlank { "our organization" } ?: "our organization"
                    val dojIso = primaryEmp?.dateOfJoining?.ifBlank { PayrollFormatters.todayIso() }.orEmpty()
                    val doj = PayrollFormatters.formatReadableDate(dojIso)
                    val effIso = effectiveDateIso.ifBlank { PayrollFormatters.todayIso() }
                    val effDate = PayrollFormatters.formatReadableDate(effIso)
                    val chosenRate = when (rateBasis) {
                        SalarySheetType.COMPLIANCE -> (primaryEmp?.complianceDailyRate?.takeIf { it > 0.0 } ?: primaryEmp?.actualDailyRate ?: 0.0)
                        SalarySheetType.ACTUAL -> (primaryEmp?.actualDailyRate?.takeIf { it > 0.0 } ?: primaryEmp?.complianceDailyRate ?: 0.0)
                    }
                    val basisSuffix = if (rateBasis == SalarySheetType.COMPLIANCE) " (Compliance Rate)" else " (Actual Rate)"
                    val rateText = dailyRateNote.ifBlank {
                        if (chosenRate > 0.0) "${PayrollFormatters.formatInr(chosenRate)} per day$basisSuffix"
                        else "As per agreed contract rate card"
                    }
                    val statutoryParts = buildList {
                        if (primaryEmp?.pfApplicable != false) add("EPF")
                        if (primaryEmp?.esicApplicable != false) add("ESIC")
                        if (primaryEmp?.ptrcApplicable != false) add("PT (PTRC)")
                        if (primaryEmp?.mlwfApplicable != false) add("MLWF")
                    }.ifEmpty { listOf("As applicable by law") }.joinToString(", ")

                    c.drawText("To,", MARGIN, y, bodyPaint); y += 14f
                    c.drawText("$empName  (Emp Code: $code)", MARGIN, y, boldPaint); y += 14f
                    if (!primaryEmp?.mobileNumber.isNullOrBlank()) {
                        c.drawText("Mobile: ${primaryEmp!!.mobileNumber}", MARGIN, y, smallPaint); y += 13f
                    }
                    if (!primaryEmp?.address.isNullOrBlank()) {
                        y = ClraRegisterExporter.drawWrappedText(c, "Address: ${primaryEmp!!.address}", MARGIN, y, maxW, 13f, smallPaint)
                    }
                    y += 10f
                    val subject = when (type) {
                        HrLetterType.PROMOTION -> "Subject: Promotion & Salary Revision Letter — $role"
                        HrLetterType.REAPPOINTMENT -> "Subject: Re-appointment Letter — $role"
                        else -> "Subject: Offer & Appointment Letter — $role"
                    }
                    c.drawText(subject, MARGIN, y, boldPaint); y += 18f

                    val intro = when (type) {
                        HrLetterType.PROMOTION ->
                            "Dear $empName,\nIn recognition of your dedicated service and site performance, we are pleased to inform you that $firmName is promoting/revising your engagement to $role${if (skillLabel.isNotBlank()) " ($skillLabel)" else ""} at $effSite${if (clientCompanyName.isNotBlank()) " ($clientCompanyName)" else ""}, effective from $effDate."
                        HrLetterType.REAPPOINTMENT ->
                            "Dear $empName,\nWith reference to your prior association (Original DOJ: $doj), we are pleased to re-appoint you as $role${if (skillLabel.isNotBlank()) " ($skillLabel)" else ""} with $firmName at $effSite${if (clientCompanyName.isNotBlank()) " ($clientCompanyName)" else ""}, effective from $effDate."
                        else ->
                            "Dear $empName,\nWe are pleased to offer you appointment as $role${if (skillLabel.isNotBlank()) " ($skillLabel)" else ""} with $firmName on a contractual deployment basis at $effSite${if (clientCompanyName.isNotBlank()) " ($clientCompanyName)" else ""}, effective from $doj."
                    }
                    y = ClraRegisterExporter.drawWrappedText(c, intro, MARGIN, y, maxW, 14.5f, bodyPaint) + 12f

                    val summaryRows: List<Pair<String, String>> = buildList {
                        if (type != HrLetterType.OFFER_LETTER && prevSkillName.isNotBlank()) {
                            add("Previous Skill / Role" to prevSkillName)
                        }
                        add((if (type == HrLetterType.OFFER_LETTER) "Designation / Trade" else "Revised Designation / Trade") to role)
                        if (skillLabel.isNotBlank()) {
                            add("Assigned Skill Tier" to skillLabel)
                        }
                        add("Place of Deployment" to (if (clientCompanyName.isNotBlank()) "$effSite ($clientCompanyName)" else effSite))
                        if (type == HrLetterType.OFFER_LETTER) {
                            add("Date of Joining" to doj)
                        } else {
                            add("Original DOJ" to doj)
                            add("Effective Date" to effDate)
                        }
                        if (type != HrLetterType.OFFER_LETTER && prevDailyRate > 0.0) {
                            add("Previous Daily Rate" to "${PayrollFormatters.formatInr(prevDailyRate)} per day")
                        }
                        add((if (type == HrLetterType.OFFER_LETTER) "Daily Wage Rate" else "Revised Daily Rate") to rateText)
                        if (type != HrLetterType.OFFER_LETTER && prevDailyRate > 0.0 && chosenRate > 0.0) {
                            val d = computeRateDelta(prevDailyRate, chosenRate)
                            add("Wage Revision / Delta" to d.formatted)
                        }
                        add("Working Hours / OT" to "8 hrs/day standard shift; OT paid as per approved site sheet")
                        add("Statutory Coverage" to statutoryParts)
                    }
                    y = drawSummaryBox(c, y, summaryRows)

                    val termsTitle = when (type) {
                        HrLetterType.PROMOTION -> "REVISED TERMS & CONDITIONS"
                        HrLetterType.REAPPOINTMENT -> "TERMS OF RE-APPOINTMENT"
                        else -> "STANDARD TERMS & CONDITIONS OF APPOINTMENT"
                    }
                    c.drawText(termsTitle, MARGIN, y, sectionPaint); y += 14f
                    val terms = buildList {
                        if (type == HrLetterType.PROMOTION) {
                            add("1. Effective Revision: The revised skill grade, designation, and daily wage rate stated above shall take effect from $effDate and reflect in subsequent monthly payroll cycles.")
                            add("2. Continuity of Service: All other terms and conditions of your original appointment remain unchanged unless explicitly modified herein.")
                        } else {
                            add("1. Deployment & Duration: Your appointment is project-based and co-terminus with our work order/agreement at the client site. Management may transfer you to another site or client location based on operational requirements.")
                            add("2. Attendance & Payment: Wages are calculated on verified mandays and approved overtime hours/days submitted by the site supervisor and disbursed via bank transfer / approved payroll mode.")
                        }
                        add("3. Document Verification: This engagement is subject to verification of original Aadhaar, PAN, Bank Passbook, and any statutory/skill certificates required by client gate security.")
                        add("4. Safety, PPE & Conduct: You must wear all issued PPE (helmet, safety shoes, reflective jacket, etc.) at all times, follow plant HSE rules, and maintain discipline and punctual attendance.")
                        add("5. Notice & Exit Formalities: Either party may end this engagement with 7 days' notice (or immediate termination for serious misconduct/safety breach). Issued PPE, ID badges, and gate passes must be returned upon exit for Full & Final settlement.")
                        if (customRemarks.isNotBlank()) add("6. Additional Terms: $customRemarks")
                    }
                    for (clause in terms) {
                        if (y > maxContentY) break
                        y = ClraRegisterExporter.drawWrappedText(c, clause, MARGIN, y, maxW, 13.5f, smallPaint) + 6f
                    }
                    if (y + 18f <= maxContentY) {
                        y += 6f
                        ClraRegisterExporter.drawWrappedText(
                            c,
                            "Please sign the duplicate copy of this letter as token of your acceptance of the above terms.",
                            MARGIN, y, maxW, 13.5f, bodyPaint
                        )
                    }
                    drawFooter(c, profile, showAcceptanceBlock = true, employeeName = empName)
                }

                HrLetterType.EXPERIENCE_CERT -> {
                    val empName = primaryEmp?.fullName?.ifBlank { "Employee Name" } ?: "Employee Name"
                    val code = primaryEmp?.empCode?.ifBlank { "—" } ?: "—"
                    val role = primaryEmp?.let { resolveEffectiveDesignation(it) }?.ifBlank { "Site Worker" } ?: "Site Worker"
                    val effSite = siteName.ifBlank { primaryEmp?.siteLocation.orEmpty() }.ifBlank { "Contract Site" }
                    val firmName = profile?.companyName?.ifBlank { "our organization" } ?: "our organization"
                    val doj = PayrollFormatters.formatReadableDate(primaryEmp?.dateOfJoining.orEmpty())
                    val doe = PayrollFormatters.formatReadableDate(
                        primaryEmp?.dateOfExit?.ifBlank { PayrollFormatters.todayIso() }.orEmpty()
                    )

                    val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = NAVY; textSize = 12f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        textAlign = Paint.Align.CENTER
                    }
                    c.drawText("TO WHOMSOEVER IT MAY CONCERN", PAGE_W / 2f, y + 10f, headingPaint)
                    y += 32f

                    val p1 = "This is to certify that Mr./Ms. $empName (Employee Code: $code) was employed with $firmName as $role and was deployed at our $effSite client site${if (clientCompanyName.isNotBlank()) " ($clientCompanyName)" else ""} from $doj to $doe."
                    y = ClraRegisterExporter.drawWrappedText(c, p1, MARGIN, y, maxW, 16f, bodyPaint) + 16f

                    val summaryRows = buildList {
                        add("Employee Name" to empName)
                        add("Employee Code" to code)
                        add("Designation / Trade" to role)
                        add("Site / Client" to (if (clientCompanyName.isNotBlank()) "$effSite ($clientCompanyName)" else effSite))
                        add("Date of Joining" to doj)
                        add("Date of Relieving" to doe)
                        if (!primaryEmp?.mobileNumber.isNullOrBlank()) add("Contact Mobile" to primaryEmp!!.mobileNumber)
                        if (!primaryEmp?.exitReason.isNullOrBlank()) add("Reason for Exit" to primaryEmp!!.exitReason)
                    }
                    y = drawSummaryBox(c, y, summaryRows) + 8f

                    val conductText = customRemarks.ifBlank {
                        "During his/her tenure with us, we found him/her to be punctual, hardworking, and sincere in discharging assigned duties. He/She has been relieved from his/her responsibilities upon completion of all site and exit formalities, and dues stand settled as per company records."
                    }
                    y = ClraRegisterExporter.drawWrappedText(c, conductText, MARGIN, y, maxW, 16f, bodyPaint) + 16f
                    ClraRegisterExporter.drawWrappedText(
                        c,
                        "We thank $empName for his/her contributions and wish him/her every success in all future endeavors.",
                        MARGIN, y, maxW, 16f, bodyPaint
                    )
                    drawFooter(c, profile)
                }

                HrLetterType.GATE_PASS_REQUEST -> {
                    c.drawText("To, The Safety / HR & Security Department", MARGIN, y, boldPaint); y += 16f
                    c.drawText("${clientCompanyName.ifBlank { siteName }} — Plant Gate Office", MARGIN, y, bodyPaint); y += 22f
                    c.drawText(
                        "Subject: Request for Plant Gate Pass Entry Authorization (${employees.size} Worker${if (employees.size == 1) "" else "s"})",
                        MARGIN, y, boldPaint
                    ); y += 20f
                    val intro = "Dear Sir/Madam, kindly issue/renew plant entry gate passes for the below deployed personnel of ${profile?.companyName?.ifBlank { "our firm" }} at $siteName site${if (validUntilIso.isNotBlank()) " valid up to ${PayrollFormatters.formatReadableDate(validUntilIso)}" else ""}."
                    y = ClraRegisterExporter.drawWrappedText(c, intro, MARGIN, y, maxW, 15f, bodyPaint) + 16f

                    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SURFACE }
                    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = BORDER; strokeWidth = 0.8f }
                    val hdr = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = NAVY; textSize = 8.8f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    }
                    val cell = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; textSize = 8.4f }
                    c.drawRect(MARGIN, y, PAGE_W - MARGIN, y + 22f, fill)
                    c.drawRect(MARGIN, y, PAGE_W - MARGIN, y + 22f, stroke)
                    c.drawText("Sr", MARGIN + 6f, y + 14f, hdr)
                    c.drawText("Emp Code", MARGIN + 32f, y + 14f, hdr)
                    c.drawText("Worker Name", MARGIN + 100f, y + 14f, hdr)
                    c.drawText("Trade", MARGIN + 260f, y + 14f, hdr)
                    c.drawText("Aadhaar (Last 4)", MARGIN + 362f, y + 14f, hdr)
                    c.drawText("ESIC IP", MARGIN + 448f, y + 14f, hdr)
                    y += 22f

                    employees.take(24).forEachIndexed { idx, emp ->
                        if (y + 20f > maxContentY) return@forEachIndexed
                        c.drawRect(MARGIN, y, PAGE_W - MARGIN, y + 20f, stroke)
                        c.drawText("${idx + 1}", MARGIN + 6f, y + 13f, cell)
                        c.drawText(emp.empCode.take(10), MARGIN + 32f, y + 13f, cell)
                        c.drawText(emp.fullName.take(26), MARGIN + 100f, y + 13f, cell)
                        c.drawText(emp.designation.take(16), MARGIN + 260f, y + 13f, cell)
                        c.drawText(PayrollFormatters.maskAadhaar(emp.aadhaarNumber).takeLast(9), MARGIN + 362f, y + 13f, cell)
                        c.drawText(emp.esiNumber.take(12), MARGIN + 448f, y + 13f, cell)
                        y += 20f
                    }
                    drawFooter(c, profile)
                }
            }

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
