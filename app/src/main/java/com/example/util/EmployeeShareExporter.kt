package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.TextPaint
import android.text.TextUtils
import android.util.Base64
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultFirms
import com.example.data.model.Employee
import com.example.data.model.PayrollFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class EmployeeShareField(
    val label: String,
    val group: String,
    val sensitive: Boolean = false,
    val isRate: Boolean = false
) {
    EMP_CODE("Emp Code", "Identity"),
    FIRM("Firm", "Identity"),
    SITE("Site", "Identity"),
    DESIGNATION("Role / Designation", "Identity"),
    STATUS("Status", "Identity"),
    MOBILE("Mobile No.", "Contact"),
    EMERGENCY("Emergency Contact", "Contact"),
    FATHER_SPOUSE("Father / Spouse", "Personal"),
    BLOOD_GROUP("Blood Group", "Personal"),
    GENDER("Gender", "Personal"),
    DOB("Date of Birth", "Personal"),
    DOJ("Date of Joining", "Personal"),
    ADDRESS("Address", "Personal"),
    UAN("PF UAN", "Statutory"),
    ESIC("ESIC IP", "Statutory"),
    AADHAAR("Aadhaar", "KYC", sensitive = true),
    PAN("PAN", "KYC", sensitive = true),
    BANK_NAME("Bank Name", "Bank"),
    BANK_ACCOUNT("Account No.", "Bank", sensitive = true),
    IFSC("IFSC Code", "Bank"),
    ACTUAL_RATE("Actual Daily Rate", "Rates", isRate = true),
    COMP_RATE("Compliance Rate", "Rates", isRate = true),
    NOTES("Notes", "Other")
}

enum class EmployeeSharePreset(
    val label: String,
    val description: String,
    val fields: Set<EmployeeShareField>,
    val defaultMaskSensitive: Boolean,
    val defaultIncludeRates: Boolean
) {
    GATE_PASS(
        label = "Gate Pass",
        description = "Client entry: name, firm, site, role, phone, dates, blood group & emergency contact",
        fields = setOf(
            EmployeeShareField.EMP_CODE,
            EmployeeShareField.FIRM,
            EmployeeShareField.SITE,
            EmployeeShareField.DESIGNATION,
            EmployeeShareField.MOBILE,
            EmployeeShareField.EMERGENCY,
            EmployeeShareField.FATHER_SPOUSE,
            EmployeeShareField.BLOOD_GROUP,
            EmployeeShareField.DOB,
            EmployeeShareField.DOJ
        ),
        defaultMaskSensitive = true,
        defaultIncludeRates = false
    ),
    HR_PF_ESI(
        label = "HR / PF-ESIC",
        description = "Compliance roster with UAN, ESIC IP, DOB/DOJ, gender & masked KYC",
        fields = setOf(
            EmployeeShareField.EMP_CODE,
            EmployeeShareField.FIRM,
            EmployeeShareField.SITE,
            EmployeeShareField.DESIGNATION,
            EmployeeShareField.STATUS,
            EmployeeShareField.MOBILE,
            EmployeeShareField.GENDER,
            EmployeeShareField.DOB,
            EmployeeShareField.DOJ,
            EmployeeShareField.UAN,
            EmployeeShareField.ESIC,
            EmployeeShareField.AADHAAR,
            EmployeeShareField.PAN
        ),
        defaultMaskSensitive = true,
        defaultIncludeRates = false
    ),
    BANK_PAYOUT(
        label = "Bank / Payout",
        description = "Bank transfer details: name, code, mobile, bank name, A/C & IFSC",
        fields = setOf(
            EmployeeShareField.EMP_CODE,
            EmployeeShareField.FIRM,
            EmployeeShareField.SITE,
            EmployeeShareField.MOBILE,
            EmployeeShareField.BANK_NAME,
            EmployeeShareField.BANK_ACCOUNT,
            EmployeeShareField.IFSC,
            EmployeeShareField.PAN
        ),
        defaultMaskSensitive = false,
        defaultIncludeRates = false
    ),
    FULL(
        label = "Full Record",
        description = "All profile fields (sensitive IDs follow the mask toggle below)",
        fields = EmployeeShareField.entries.filter { !it.isRate }.toSet(),
        defaultMaskSensitive = true,
        defaultIncludeRates = false
    ),
    CUSTOM(
        label = "Custom",
        description = "Choose exact fields to share",
        fields = setOf(
            EmployeeShareField.EMP_CODE,
            EmployeeShareField.FIRM,
            EmployeeShareField.SITE,
            EmployeeShareField.MOBILE,
            EmployeeShareField.UAN,
            EmployeeShareField.ESIC
        ),
        defaultMaskSensitive = true,
        defaultIncludeRates = false
    )
}

data class EmployeeShareOptions(
    val preset: EmployeeSharePreset = EmployeeSharePreset.GATE_PASS,
    val fields: Set<EmployeeShareField> = EmployeeSharePreset.GATE_PASS.fields,
    val maskSensitiveIds: Boolean = true,
    val includeRates: Boolean = false
) {
    val activeFields: List<EmployeeShareField>
        get() = EmployeeShareField.entries.filter { field ->
            if (field.isRate) includeRates && field in fields
            else field in fields
        }

    fun withPreset(next: EmployeeSharePreset): EmployeeShareOptions =
        copy(
            preset = next,
            fields = if (next == EmployeeSharePreset.CUSTOM) fields else next.fields,
            maskSensitiveIds = next.defaultMaskSensitive,
            includeRates = next.defaultIncludeRates
        )
}

object EmployeeShareExporter {
    private const val PDF_DIR_NAME = "salary_slips"
    private const val A4_WIDTH = 595
    private const val A4_HEIGHT = 842
    private const val A4_LANDSCAPE_WIDTH = 842
    private const val A4_LANDSCAPE_HEIGHT = 595

    private val NAVY = Color.parseColor("#0F172A")
    private val NAVY_LIGHT = Color.parseColor("#1E293B")
    private val AMBER = Color.parseColor("#F59E0B")
    private val SLATE_TEXT = Color.parseColor("#334155")
    private val MUTED_TEXT = Color.parseColor("#64748B")
    private val BORDER_COLOR = Color.parseColor("#CBD5E1")
    private val ALT_ROW_COLOR = Color.parseColor("#F8FAFC")
    private val SOFT_BG = Color.parseColor("#F1F5F9")

    fun fieldValue(
        emp: Employee,
        field: EmployeeShareField,
        maskSensitive: Boolean
    ): String = when (field) {
        EmployeeShareField.EMP_CODE -> emp.empCode
        EmployeeShareField.FIRM -> emp.firmName
        EmployeeShareField.SITE -> emp.siteLocation
        EmployeeShareField.DESIGNATION -> emp.designation
        EmployeeShareField.STATUS -> emp.statusEnum.label
        EmployeeShareField.MOBILE -> emp.mobileNumber
        EmployeeShareField.EMERGENCY -> emp.emergencyContact
        EmployeeShareField.FATHER_SPOUSE -> emp.fatherOrSpouseName
        EmployeeShareField.BLOOD_GROUP -> emp.bloodGroup
        EmployeeShareField.GENDER -> emp.gender
        EmployeeShareField.DOB -> emp.dateOfBirth.takeIf { it.isNotBlank() }?.let { PayrollFormatters.formatReadableDate(it) }.orEmpty()
        EmployeeShareField.DOJ -> emp.dateOfJoining.takeIf { it.isNotBlank() }?.let { PayrollFormatters.formatReadableDate(it) }.orEmpty()
        EmployeeShareField.ADDRESS -> emp.address
        EmployeeShareField.UAN -> emp.uanNumber
        EmployeeShareField.ESIC -> emp.esiNumber
        EmployeeShareField.AADHAAR -> when {
            emp.aadhaarNumber.isBlank() -> ""
            maskSensitive -> PayrollFormatters.maskAadhaar(emp.aadhaarNumber)
            else -> PayrollFormatters.formatAadhaarGrouped(emp.aadhaarNumber)
        }
        EmployeeShareField.PAN -> when {
            emp.panNumber.isBlank() -> ""
            maskSensitive -> maskGeneric(emp.panNumber, keepLast = 4)
            else -> emp.panNumber
        }
        EmployeeShareField.BANK_NAME -> emp.bankName
        EmployeeShareField.BANK_ACCOUNT -> when {
            emp.bankAccountNumber.isBlank() -> ""
            maskSensitive -> maskGeneric(emp.bankAccountNumber, keepLast = 4)
            else -> emp.bankAccountNumber
        }
        EmployeeShareField.IFSC -> emp.ifscCode
        EmployeeShareField.ACTUAL_RATE -> if (emp.actualDailyRate > 0.0) "₹${PayrollFormatters.formatNumber(emp.actualDailyRate)}/day" else ""
        EmployeeShareField.COMP_RATE -> if (emp.complianceDailyRate > 0.0) "₹${PayrollFormatters.formatNumber(emp.complianceDailyRate)}/day" else ""
        EmployeeShareField.NOTES -> emp.notes
    }

    private fun maskGeneric(raw: String, keepLast: Int): String {
        val clean = raw.trim()
        if (clean.length <= keepLast) return clean
        val hidden = "X".repeat((clean.length - keepLast).coerceAtMost(8))
        return "$hidden${clean.takeLast(keepLast)}"
    }

    fun formatShareText(
        employees: List<Employee>,
        options: EmployeeShareOptions,
        title: String? = null
    ): String {
        val activeFields = options.activeFields
        val headerDate = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date())
        val sb = StringBuilder()

        if (employees.size == 1) {
            val emp = employees.first()
            sb.appendLine("*${emp.fullName}*")
            if (emp.firmName.isNotBlank()) sb.appendLine(emp.firmName)
            sb.appendLine("────────────────────")
            activeFields.forEach { field ->
                val value = fieldValue(emp, field, options.maskSensitiveIds)
                if (value.isNotBlank()) {
                    sb.appendLine("${field.label}: $value")
                }
            }
            sb.appendLine("────────────────────")
            sb.append("Shared via CrewBook • $headerDate")
        } else {
            val heading = title?.takeIf { it.isNotBlank() }
                ?: "Employee Details List (${employees.size})"
            sb.appendLine("*$heading*")
            sb.appendLine("Preset: ${options.preset.label} • $headerDate")
            sb.appendLine()
            employees.forEachIndexed { idx, emp ->
                sb.appendLine("${idx + 1}. *${emp.fullName}*")
                activeFields.forEach { field ->
                    val value = fieldValue(emp, field, options.maskSensitiveIds)
                    if (value.isNotBlank()) {
                        sb.appendLine("   ${field.label}: $value")
                    }
                }
                if (idx != employees.lastIndex) sb.appendLine()
            }
        }
        return sb.toString().trim()
    }

    fun copyText(context: Context, label: String, text: String) {
        if (text.isBlank()) return
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

    fun shareText(context: Context, text: String, subject: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, subject))
    }

    fun shareFile(context: Context, file: File, mimeType: String, subject: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, subject))
    }

    suspend fun exportCsv(
        context: Context,
        employees: List<Employee>,
        options: EmployeeShareOptions,
        baseName: String = "CrewBook_Employee_Details"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, PDF_DIR_NAME).apply { mkdirs() }
            val safeName = baseName.replace(Regex("[^A-Za-z0-9_-]"), "_").take(50)
            val file = File(dir, "$safeName.csv")
            val activeFields = options.activeFields
            val header = (listOf("Name") + activeFields.map { it.label }).joinToString(",") { csvEscape(it) }
            val rows = employees.joinToString("\n") { emp ->
                (listOf(emp.fullName) + activeFields.map { fieldValue(emp, it, options.maskSensitiveIds) })
                    .joinToString(",") { csvEscape(it) }
            }
            file.writeText("$header\n$rows\n", Charsets.UTF_8)
            file
        }
    }

    suspend fun exportXlsx(
        context: Context,
        employees: List<Employee>,
        options: EmployeeShareOptions,
        title: String,
        baseName: String = "CrewBook_Employee_Details"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, PDF_DIR_NAME).apply { mkdirs() }
            val safeName = baseName.replace(Regex("[^A-Za-z0-9_-]"), "_").take(50)
            val file = File(dir, "$safeName.xlsx")
            val activeFields = options.activeFields
            val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date())

            val rows = mutableListOf<SheetRowData>()
            rows.add(
                SheetRowData(
                    cells = listOf(CellVal.Text("$title (${employees.size} Employees)")),
                    styleIndex = XlsxEngine.STYLE_TITLE
                )
            )
            rows.add(
                SheetRowData(
                    cells = listOf(
                        CellVal.Text("Generated via CrewBook • $dateStr • Preset: ${options.preset.label}" +
                            if (options.maskSensitiveIds) " • Sensitive IDs Masked" else "")
                    ),
                    styleIndex = XlsxEngine.STYLE_NORMAL
                )
            )
            val headerCells = (listOf("Sr", "Employee Name") + activeFields.map { it.label })
                .map { CellVal.Text(it) }
            rows.add(SheetRowData(cells = headerCells, styleIndex = XlsxEngine.STYLE_HEADER))

            employees.forEachIndexed { idx, emp ->
                val dataCells = mutableListOf<CellVal>(
                    CellVal.Num((idx + 1).toDouble()),
                    CellVal.Text(emp.fullName)
                )
                activeFields.forEach { field ->
                    dataCells.add(CellVal.Text(fieldValue(emp, field, options.maskSensitiveIds)))
                }
                rows.add(SheetRowData(cells = dataCells, styleIndex = XlsxEngine.STYLE_NORMAL))
            }

            val widths = buildList {
                add(5.0)
                add(26.0)
                activeFields.forEach { f ->
                    add(
                        when (f) {
                            EmployeeShareField.FIRM, EmployeeShareField.ADDRESS, EmployeeShareField.NOTES -> 28.0
                            EmployeeShareField.BANK_NAME, EmployeeShareField.FATHER_SPOUSE, EmployeeShareField.DESIGNATION -> 22.0
                            EmployeeShareField.BANK_ACCOUNT, EmployeeShareField.AADHAAR, EmployeeShareField.ESIC -> 19.0
                            EmployeeShareField.UAN, EmployeeShareField.MOBILE, EmployeeShareField.EMERGENCY -> 15.0
                            else -> 13.0
                        }
                    )
                }
            }

            XlsxEngine.writeWorkbook(
                file = file,
                sheets = listOf(
                    WorkbookSheet(
                        name = "Employees",
                        rows = rows,
                        columnWidths = widths
                    )
                )
            )
            file
        }
    }

    suspend fun exportProfileOrRosterPdf(
        context: Context,
        employees: List<Employee>,
        options: EmployeeShareOptions,
        firmsById: Map<String, BusinessProfile>,
        title: String
    ): Result<File> = withContext(Dispatchers.IO) {
        if (employees.size == 1) {
            exportSingleProfilePdf(context, employees.first(), options, firmsById[employees.first().firmId])
        } else {
            exportRosterPdf(context, employees, options, title)
        }
    }

    private fun exportSingleProfilePdf(
        context: Context,
        emp: Employee,
        options: EmployeeShareOptions,
        firm: BusinessProfile?
    ): Result<File> = runCatching {
        val dir = File(context.cacheDir, PDF_DIR_NAME).apply { mkdirs() }
        val safeName = emp.fullName.replace(Regex("[^A-Za-z0-9_-]"), "_").take(32)
        val file = File(dir, "Profile_${safeName}.pdf")
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = BORDER_COLOR
            strokeWidth = 1f
        }

        // Header Banner
        fillPaint.color = NAVY
        canvas.drawRect(0f, 0f, A4_WIDTH.toFloat(), 118f, fillPaint)
        fillPaint.color = AMBER
        canvas.drawRect(0f, 114f, A4_WIDTH.toFloat(), 118f, fillPaint)

        textPaint.color = Color.parseColor("#FBBF24")
        textPaint.textSize = 10f
        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val firmTitle = (firm?.companyName?.ifBlank { emp.firmName } ?: emp.firmName).ifBlank { "CREWBOOK" }.uppercase(Locale.US)
        canvas.drawText(firmTitle, 32f, 34f, textPaint)

        textPaint.color = Color.WHITE
        textPaint.textSize = 22f
        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText(emp.fullName, 32f, 64f, textPaint)

        textPaint.color = Color.parseColor("#CBD5E1")
        textPaint.textSize = 11f
        textPaint.typeface = Typeface.DEFAULT
        val subtitle = listOf(emp.designation, emp.siteLocation, emp.empCode)
            .filter { it.isNotBlank() }
            .joinToString("  •  ")
            .ifBlank { "Employee Profile Dossier" }
        canvas.drawText(subtitle, 32f, 84f, textPaint)

        val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date())
        textPaint.textSize = 9.5f
        canvas.drawText("Generated: $dateStr  •  ${options.preset.label}", 32f, 102f, textPaint)

        // Photo thumbnail on header right
        val avatar = decodePhoto(emp.photoBase64)
        if (avatar != null) {
            val rect = RectF(A4_WIDTH - 108f, 20f, A4_WIDTH - 32f, 96f)
            fillPaint.color = Color.WHITE
            canvas.drawRoundRect(rect, 10f, 10f, fillPaint)
            val inner = RectF(rect.left + 3f, rect.top + 3f, rect.right - 3f, rect.bottom - 3f)
            canvas.drawBitmap(avatar, null, inner, null)
            avatar.recycle()
        }

        // Grouped Detail Rows
        val fieldsByGroup = options.activeFields
            .map { it to fieldValue(emp, it, options.maskSensitiveIds) }
            .filter { (_, value) -> value.isNotBlank() }
            .groupBy { (field, _) -> field.group }

        var y = 148f
        fieldsByGroup.forEach { (group, items) ->
            if (y > A4_HEIGHT - 120f) return@forEach
            fillPaint.color = SOFT_BG
            canvas.drawRoundRect(RectF(28f, y, A4_WIDTH - 28f, y + 24f), 6f, 6f, fillPaint)
            textPaint.color = NAVY
            textPaint.textSize = 10.5f
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText(group.uppercase(Locale.US), 40f, y + 16f, textPaint)
            y += 32f

            items.forEachIndexed { idx, (field, value) ->
                if (y > A4_HEIGHT - 64f) return@forEachIndexed
                if (idx % 2 == 1) {
                    fillPaint.color = ALT_ROW_COLOR
                    canvas.drawRect(28f, y - 4f, A4_WIDTH - 28f, y + 18f, fillPaint)
                }
                textPaint.color = MUTED_TEXT
                textPaint.textSize = 10f
                textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                canvas.drawText(field.label, 40f, y + 10f, textPaint)

                textPaint.color = SLATE_TEXT
                textPaint.textSize = 10.5f
                textPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                val tp = TextPaint(textPaint)
                val ellipsized = TextUtils.ellipsize(value, tp, A4_WIDTH - 220f, TextUtils.TruncateAt.END).toString()
                canvas.drawText(ellipsized, 195f, y + 10f, textPaint)
                y += 22f
            }
            canvas.drawLine(28f, y, A4_WIDTH - 28f, y, strokePaint)
            y += 14f
        }

        // Footer
        val footerY = A4_HEIGHT - 28f
        canvas.drawLine(28f, footerY - 14f, A4_WIDTH - 28f, footerY - 14f, strokePaint)
        textPaint.color = MUTED_TEXT
        textPaint.textSize = 8.5f
        textPaint.typeface = Typeface.DEFAULT
        val contactNote = listOf(firm?.phone.orEmpty(), firm?.email.orEmpty()).filter { it.isNotBlank() }.joinToString("  •  ")
        canvas.drawText(
            if (contactNote.isNotBlank()) "Prepared by $firmTitle ($contactNote) via CrewBook"
            else "Prepared via CrewBook",
            32f,
            footerY,
            textPaint
        )

        doc.finishPage(page)
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        file
    }

    private fun exportRosterPdf(
        context: Context,
        employees: List<Employee>,
        options: EmployeeShareOptions,
        title: String
    ): Result<File> = runCatching {
        val dir = File(context.cacheDir, PDF_DIR_NAME).apply { mkdirs() }
        val file = File(dir, "CrewBook_Roster_List.pdf")
        val doc = PdfDocument()

        val selectedFields = options.activeFields.take(8)
        val colCount = selectedFields.size + 2 // Sr + Name + selectedFields
        val margin = 24f
        val tableWidth = A4_LANDSCAPE_WIDTH - margin * 2
        val srWidth = 28f
        val nameWidth = 135f
        val remainingWidth = (tableWidth - srWidth - nameWidth).coerceAtLeast(100f)
        val perFieldWidth = remainingWidth / selectedFields.size.coerceAtLeast(1)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BORDER_COLOR
            strokeWidth = 0.6f
        }
        val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date())
        val rowsPerPage = 21

        val chunks = employees.chunked(rowsPerPage)
        chunks.forEachIndexed { pageIdx, chunk ->
            val pageInfo = PdfDocument.PageInfo.Builder(A4_LANDSCAPE_WIDTH, A4_LANDSCAPE_HEIGHT, pageIdx + 1).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas

            // Header bar
            fillPaint.color = NAVY
            canvas.drawRect(0f, 0f, A4_LANDSCAPE_WIDTH.toFloat(), 62f, fillPaint)
            fillPaint.color = AMBER
            canvas.drawRect(0f, 59f, A4_LANDSCAPE_WIDTH.toFloat(), 62f, fillPaint)

            textPaint.color = Color.WHITE
            textPaint.textSize = 15f
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText(title, margin, 30f, textPaint)

            textPaint.color = Color.parseColor("#CBD5E1")
            textPaint.textSize = 9.5f
            textPaint.typeface = Typeface.DEFAULT
            val truncatedNote = if (options.activeFields.size > selectedFields.size) " (showing first ${selectedFields.size} columns — use Excel for all)" else ""
            canvas.drawText(
                "${employees.size} employees  •  ${options.preset.label}  •  $dateStr$truncatedNote",
                margin,
                48f,
                textPaint
            )

            // Table Header
            var y = 78f
            fillPaint.color = NAVY_LIGHT
            canvas.drawRect(margin, y, A4_LANDSCAPE_WIDTH - margin, y + 24f, fillPaint)
            textPaint.color = Color.WHITE
            textPaint.textSize = 8.2f
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)

            var x = margin + 4f
            canvas.drawText("#", x, y + 15f, textPaint)
            x += srWidth
            canvas.drawText("EMPLOYEE NAME", x, y + 15f, textPaint)
            x += nameWidth
            selectedFields.forEach { field ->
                val tp = TextPaint(textPaint)
                val label = TextUtils.ellipsize(field.label.uppercase(Locale.US), tp, perFieldWidth - 6f, TextUtils.TruncateAt.END).toString()
                canvas.drawText(label, x, y + 15f, textPaint)
                x += perFieldWidth
            }
            y += 24f

            // Data rows
            val rowHeight = 22f
            chunk.forEachIndexed { localIdx, emp ->
                val globalIdx = pageIdx * rowsPerPage + localIdx + 1
                if (localIdx % 2 == 1) {
                    fillPaint.color = ALT_ROW_COLOR
                    canvas.drawRect(margin, y, A4_LANDSCAPE_WIDTH - margin, y + rowHeight, fillPaint)
                }
                textPaint.color = SLATE_TEXT
                textPaint.textSize = 7.8f
                textPaint.typeface = Typeface.DEFAULT
                var cx = margin + 4f
                canvas.drawText(globalIdx.toString(), cx, y + 14f, textPaint)
                cx += srWidth
                textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                val nameTp = TextPaint(textPaint)
                canvas.drawText(
                    TextUtils.ellipsize(emp.fullName, nameTp, nameWidth - 8f, TextUtils.TruncateAt.END).toString(),
                    cx,
                    y + 14f,
                    textPaint
                )
                cx += nameWidth
                textPaint.typeface = Typeface.DEFAULT
                selectedFields.forEach { field ->
                    val raw = fieldValue(emp, field, options.maskSensitiveIds).ifBlank { "-" }
                    val tp = TextPaint(textPaint)
                    canvas.drawText(
                        TextUtils.ellipsize(raw, tp, perFieldWidth - 6f, TextUtils.TruncateAt.END).toString(),
                        cx,
                        y + 14f,
                        textPaint
                    )
                    cx += perFieldWidth
                }
                canvas.drawLine(margin, y + rowHeight, A4_LANDSCAPE_WIDTH - margin, y + rowHeight, linePaint)
                y += rowHeight
            }

            // Footer
            textPaint.color = MUTED_TEXT
            textPaint.textSize = 8f
            canvas.drawText(
                "Page ${pageIdx + 1} of ${chunks.size}  •  Generated via CrewBook ($colCount cols)",
                margin,
                A4_LANDSCAPE_HEIGHT - 16f,
                textPaint
            )
            doc.finishPage(page)
        }

        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        file
    }

    suspend fun exportIdCardsPdf(
        context: Context,
        employees: List<Employee>,
        firmsById: Map<String, BusinessProfile>
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, PDF_DIR_NAME).apply { mkdirs() }
            val file = File(dir, if (employees.size == 1) {
                val safe = employees.first().fullName.replace(Regex("[^A-Za-z0-9_-]"), "_").take(28)
                "ID_Card_$safe.pdf"
            } else {
                "CrewBook_Gate_Pass_IDs.pdf"
            })
            val doc = PdfDocument()
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = NAVY
                strokeWidth = 1.2f
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

            // 2 columns x 3 rows = 6 cards per A4 portrait page
            val cardW = 260f
            val cardH = 228f
            val gapX = 21f
            val gapY = 24f
            val startX = 27f
            val startY = 44f
            val pages = employees.chunked(6)

            pages.forEachIndexed { pageIdx, group ->
                val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageIdx + 1).create()
                val page = doc.startPage(pageInfo)
                val canvas = page.canvas

                textPaint.color = MUTED_TEXT
                textPaint.textSize = 9f
                textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                canvas.drawText(
                    "CREWBOOK WORKER ID & GATE PASS SHEET  •  PAGE ${pageIdx + 1}/${pages.size}",
                    startX,
                    28f,
                    textPaint
                )

                group.forEachIndexed { i, emp ->
                    val col = i % 2
                    val row = i / 2
                    val left = startX + col * (cardW + gapX)
                    val top = startY + row * (cardH + gapY)
                    val cardRect = RectF(left, top, left + cardW, top + cardH)

                    // Card bg + border
                    fillPaint.color = Color.WHITE
                    canvas.drawRoundRect(cardRect, 12f, 12f, fillPaint)
                    canvas.drawRoundRect(cardRect, 12f, 12f, strokePaint)

                    // Header strip
                    canvas.save()
                    val headerRect = RectF(left, top, left + cardW, top + 50f)
                    fillPaint.color = NAVY
                    canvas.drawRoundRect(headerRect, 12f, 12f, fillPaint)
                    canvas.drawRect(left, top + 34f, left + cardW, top + 50f, fillPaint)
                    fillPaint.color = AMBER
                    canvas.drawRect(left, top + 47f, left + cardW, top + 50f, fillPaint)
                    canvas.restore()

                    val firm = firmsById[emp.firmId]
                    val firmName = (firm?.companyName?.ifBlank { emp.firmName } ?: emp.firmName).ifBlank { "CREWBOOK" }
                    val firmShort = firm?.let { DefaultFirms.shortLabelFor(it) } ?: "ID PASS"
                    textPaint.color = Color.parseColor("#FBBF24")
                    textPaint.textSize = 8f
                    textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    canvas.drawText("WORKER GATE PASS  •  $firmShort", left + 12f, top + 18f, textPaint)

                    textPaint.color = Color.WHITE
                    textPaint.textSize = 10.5f
                    val firmTp = TextPaint(textPaint)
                    canvas.drawText(
                        TextUtils.ellipsize(firmName, firmTp, cardW - 24f, TextUtils.TruncateAt.END).toString(),
                        left + 12f,
                        top + 35f,
                        textPaint
                    )

                    // Photo / Initials Box
                    val photoRect = RectF(left + 12f, top + 62f, left + 74f, top + 128f)
                    val bitmap = decodePhoto(emp.photoBase64)
                    if (bitmap != null) {
                        canvas.drawBitmap(bitmap, null, photoRect, null)
                        bitmap.recycle()
                    } else {
                        fillPaint.color = SOFT_BG
                        canvas.drawRoundRect(photoRect, 8f, 8f, fillPaint)
                        val initials = emp.fullName.split(" ").filter { it.isNotBlank() }.take(2)
                            .joinToString("") { it.first().uppercase() }.ifBlank { "?" }
                        textPaint.color = NAVY
                        textPaint.textSize = 20f
                        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        val bounds = Rect()
                        textPaint.getTextBounds(initials, 0, initials.length, bounds)
                        canvas.drawText(
                            initials,
                            photoRect.centerX() - bounds.exactCenterX(),
                            photoRect.centerY() - bounds.exactCenterY(),
                            textPaint
                        )
                    }

                    // Core info right of photo
                    val infoX = left + 84f
                    val infoW = cardW - 96f
                    textPaint.color = NAVY
                    textPaint.textSize = 11.5f
                    textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    val nameTp = TextPaint(textPaint)
                    canvas.drawText(
                        TextUtils.ellipsize(emp.fullName, nameTp, infoW, TextUtils.TruncateAt.END).toString(),
                        infoX,
                        top + 76f,
                        textPaint
                    )

                    textPaint.color = SLATE_TEXT
                    textPaint.textSize = 8.8f
                    textPaint.typeface = Typeface.DEFAULT
                    canvas.drawText(emp.designation.ifBlank { "Manpower Staff" }, infoX, top + 91f, textPaint)
                    if (emp.empCode.isNotBlank()) {
                        textPaint.color = MUTED_TEXT
                        textPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                        canvas.drawText("Code: ${emp.empCode}", infoX, top + 106f, textPaint)
                    }
                    textPaint.color = NAVY
                    textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    canvas.drawText("Site: ${emp.siteLocation.ifBlank { "—" }}", infoX, top + 121f, textPaint)

                    // Bottom rows
                    var dy = top + 148f
                    val pairs = listOfNotNull(
                        "Mobile" to emp.mobileNumber.ifBlank { "—" },
                        emp.bloodGroup.takeIf { it.isNotBlank() }?.let { "Blood Group" to it },
                        emp.emergencyContact.takeIf { it.isNotBlank() }?.let { "Emergency" to it },
                        emp.uanNumber.takeIf { it.isNotBlank() }?.let { "UAN" to it },
                        emp.esiNumber.takeIf { it.isNotBlank() }?.let { "ESIC IP" to it }
                    ).take(4)

                    pairs.forEach { (k, v) ->
                        textPaint.color = MUTED_TEXT
                        textPaint.textSize = 8f
                        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        canvas.drawText(k.uppercase(Locale.US), left + 12f, dy, textPaint)

                        textPaint.color = SLATE_TEXT
                        textPaint.textSize = 8.6f
                        textPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                        canvas.drawText(v, left + 86f, dy, textPaint)
                        dy += 15f
                    }

                    // Bottom sign line
                    val footY = top + cardH - 12f
                    textPaint.color = MUTED_TEXT
                    textPaint.textSize = 7.2f
                    textPaint.typeface = Typeface.DEFAULT
                    canvas.drawText("Authorized Signatory", left + 12f, footY, textPaint)
                    if (!firm?.phone.isNullOrBlank()) {
                        canvas.drawText("Office: ${firm?.phone}", left + cardW - 102f, footY, textPaint)
                    }
                }
                doc.finishPage(page)
            }

            FileOutputStream(file).use { doc.writeTo(it) }
            doc.close()
            file
        }
    }

    private fun decodePhoto(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        return runCatching {
            val clean = base64.substringAfter("base64,", base64)
            val bytes = Base64.decode(clean, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    private fun csvEscape(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return if (escaped.contains(',') || escaped.contains('"') || escaped.contains('\n')) {
            "\"$escaped\""
        } else {
            escaped
        }
    }
}
