package com.example.util

import android.content.Context
import android.net.Uri
import com.example.data.model.AdvanceEntry
import com.example.data.model.AdvanceType
import com.example.data.model.AttendanceEntry
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultSites
import com.example.data.model.DefaultSkillLevels
import com.example.data.model.Employee
import com.example.data.model.EmploymentStatus
import com.example.data.model.SalarySheetType
import com.example.data.model.SkillLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale

enum class ImportTabKind(val sheetTitle: String, val shortLabel: String) {
    EMPLOYEES("Employee Details", "Employees"),
    ACTUAL_RATES("Actual Rates", "Actual Rates"),
    COMPLIANCE_RATES("Compliance Rates", "Comp. Rates"),
    ATTENDANCE("Mandays & OT", "Mandays & OT"),
    ADVANCES("Advances", "Advances"),
    BANK("Bank Details", "Bank")
}

enum class ImportRowStatus(val label: String) {
    NEW("NEW"),
    UPDATE("UPDATE"),
    CROSS_FIRM("CROSS FIRM"),
    CROSS_SITE("CROSS SITE"),
    SKIP("SKIP")
}

data class ImportPreviewRow(
    val id: String,
    val tabKind: ImportTabKind,
    val sheetName: String,
    val rowNumber: Int,
    val matchedEmployee: Employee?,
    val displayName: String,
    val status: ImportRowStatus,
    val note: String,
    val fieldDiffs: Map<String, String>,
    val changesSummary: String,
    val rawNumeric: Map<String, Double> = emptyMap(),
    val rawText: Map<String, String> = emptyMap(),
    val selected: Boolean
)

data class ImportWorkbookPlan(
    val fileName: String,
    val targetFirm: BusinessProfile,
    val targetSite: String,
    val targetMonthYear: String,
    val rows: List<ImportPreviewRow>,
    val detectedTabs: List<String>,
    val warning: String? = null
)

data class AllInOneCommitSummary(
    val createdEmployees: Int = 0,
    val updatedEmployees: Int = 0,
    val updatedAttendance: Int = 0,
    val addedAdvances: Int = 0
)

/**
 * Unified 5-tab All-in-One Excel (.xlsx) & CSV Importer/Exporter.
 * Strictly skips blank cells so existing employee/rate/attendance/bank values are never erased.
 */
object AllInOneImportEngine {

    private val EMPLOYEE_HEADERS = listOf(
        "Emp Code", "Full Name", "Designation", "Skill Level", "Department", "Site / Company",
        "Status", "DOJ", "DOB", "Gender", "Father / Spouse Name",
        "Blood Group", "Mobile", "Emergency Contact", "Aadhaar", "PAN",
        "UAN", "ESIC IP", "Bank Name", "Account Number", "IFSC",
        "Address", "Actual Daily Rate", "Actual OT Hourly Rate",
        "Compliance Daily Rate", "Compliance OT Hourly Rate",
        "PF Applicable", "ESIC Applicable", "PTRC Applicable", "MLWF Applicable", "Notes"
    )

    private val ACTUAL_RATE_HEADERS = listOf(
        "Emp Code", "Full Name", "Site / Company", "UAN", "ESIC IP",
        "Skill Level", "Actual Daily Rate", "Actual OT Hourly Rate"
    )

    private val COMPLIANCE_RATE_HEADERS = listOf(
        "Emp Code", "Full Name", "Site / Company", "UAN", "ESIC IP",
        "Skill Level", "Compliance Daily Rate", "Compliance OT Hourly Rate"
    )

    private val ATTENDANCE_HEADERS = listOf(
        "Emp Code", "Full Name", "Site / Company", "UAN", "ESIC IP",
        "Total Working Days", "Present Days", "OT Days", "OT Hours",
        "Piece Units", "Piece Rate", "Remarks"
    )

    private val ADVANCE_HEADERS = listOf(
        "Emp Code", "Full Name", "Site / Company", "Date (YYYY-MM-DD)",
        "Type (ADVANCE/RECOVERY)", "Amount", "Payment Mode", "Note"
    )

    private val BANK_HEADERS = listOf(
        "Emp Code", "Full Name", "Site / Company", "UAN", "ESIC IP",
        "Bank Name", "Account Number", "IFSC"
    )

    suspend fun exportTemplateWorkbook(
        context: Context,
        firm: BusinessProfile,
        siteLocation: String,
        monthYear: String,
        employees: List<Employee>,
        attendanceRecords: List<AttendanceEntry>,
        prefilled: Boolean,
        singleTab: ImportTabKind? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val isSpecificSite = siteLocation.isNotBlank() && siteLocation != DefaultSites.ALL_SITES
            val scopedEmployees = employees.filter { emp ->
                emp.firmId == firm.id &&
                    (!isSpecificSite || emp.siteLocation.equals(siteLocation, ignoreCase = true))
            }.sortedWith(compareBy({ it.siteLocation.lowercase(Locale.US) }, { it.fullName.lowercase(Locale.US) }))

            val attByEmpId = attendanceRecords
                .filter { it.monthYear == monthYear }
                .associateBy { it.employeeId }

            val tabsToBuild = if (singleTab != null) listOf(singleTab) else ImportTabKind.entries
            val sheets = tabsToBuild.map { kind ->
                when (kind) {
                    ImportTabKind.EMPLOYEES -> buildEmployeesSheet(scopedEmployees, prefilled)
                    ImportTabKind.ACTUAL_RATES -> buildSingleRateSheet(scopedEmployees, prefilled, SalarySheetType.ACTUAL)
                    ImportTabKind.COMPLIANCE_RATES -> buildSingleRateSheet(scopedEmployees, prefilled, SalarySheetType.COMPLIANCE)
                    ImportTabKind.ATTENDANCE -> buildAttendanceSheet(scopedEmployees, attByEmpId, prefilled)
                    ImportTabKind.ADVANCES -> buildAdvancesSheet(scopedEmployees, prefilled)
                    ImportTabKind.BANK -> buildBankSheet(scopedEmployees, prefilled)
                }
            }

            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeFirm = firm.shortCode.ifBlank { firm.id }.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val safeSite = if (isSpecificSite) "_" + siteLocation.replace(Regex("[^a-zA-Z0-9_-]"), "_") else "_AllSites"
            val modeTag = if (prefilled) "Prefilled" else "Blank"
            val tabTag = singleTab?.name?.lowercase(Locale.US) ?: "AllInOne_6Tabs"
            val file = File(dir, "CrewBook_${safeFirm}${safeSite}_${monthYear}_${tabTag}_${modeTag}.xlsx")
            XlsxEngine.writeWorkbook(file, sheets)
            file
        }
    }

    private fun buildEmployeesSheet(employees: List<Employee>, prefilled: Boolean): WorkbookSheet {
        val rows = mutableListOf<SheetRowData>()
        rows.add(SheetRowData(EMPLOYEE_HEADERS.map { CellVal.Text(it) }, styleIndex = XlsxEngine.STYLE_HEADER))
        if (prefilled) {
            employees.forEach { e ->
                rows.add(
                    SheetRowData(
                        listOf(
                            CellVal.Text(e.empCode), CellVal.Text(e.fullName), CellVal.Text(e.designation),
                            CellVal.Text(e.skillLevelName),
                            CellVal.Text(e.department), CellVal.Text(e.siteLocation), CellVal.Text(e.employmentStatus),
                            CellVal.Text(e.dateOfJoining), CellVal.Text(e.dateOfBirth), CellVal.Text(e.gender),
                            CellVal.Text(e.fatherOrSpouseName), CellVal.Text(e.bloodGroup), CellVal.Text(e.mobileNumber),
                            CellVal.Text(e.emergencyContact), CellVal.Text(e.aadhaarNumber), CellVal.Text(e.panNumber),
                            CellVal.Text(e.uanNumber), CellVal.Text(e.esiNumber), CellVal.Text(e.bankName),
                            CellVal.Text(e.bankAccountNumber), CellVal.Text(e.ifscCode), CellVal.Text(e.address),
                            optNum(e.actualDailyRate), optNum(e.actualOtHourlyRate),
                            optNum(e.complianceDailyRate), optNum(e.complianceOtHourlyRate),
                            CellVal.Text(if (e.pfApplicable) "YES" else "NO"),
                            CellVal.Text(if (e.esicApplicable) "YES" else "NO"),
                            CellVal.Text(if (e.ptrcApplicable) "YES" else "NO"),
                            CellVal.Text(if (e.mlwfApplicable) "YES" else "NO"),
                            CellVal.Text(e.notes)
                        )
                    )
                )
            }
        }
        return WorkbookSheet(ImportTabKind.EMPLOYEES.sheetTitle, rows, List(EMPLOYEE_HEADERS.size) { 18.0 })
    }

    private fun buildSingleRateSheet(
        employees: List<Employee>,
        prefilled: Boolean,
        sheetType: SalarySheetType
    ): WorkbookSheet {
        val headers = if (sheetType == SalarySheetType.ACTUAL) ACTUAL_RATE_HEADERS else COMPLIANCE_RATE_HEADERS
        val tabTitle = if (sheetType == SalarySheetType.ACTUAL) ImportTabKind.ACTUAL_RATES.sheetTitle else ImportTabKind.COMPLIANCE_RATES.sheetTitle
        val rows = mutableListOf<SheetRowData>()
        rows.add(SheetRowData(headers.map { CellVal.Text(it) }, styleIndex = XlsxEngine.STYLE_HEADER))
        if (prefilled) {
            employees.forEach { e ->
                rows.add(
                    SheetRowData(
                        listOf(
                            CellVal.Text(e.empCode), CellVal.Text(e.fullName), CellVal.Text(e.siteLocation),
                            CellVal.Text(e.uanNumber), CellVal.Text(e.esiNumber),
                            CellVal.Text(e.skillLevelName),
                            optNum(e.dailyRateFor(sheetType)), optNum(e.otHourlyRateFor(sheetType))
                        )
                    )
                )
            }
        }
        return WorkbookSheet(tabTitle, rows, List(headers.size) { 19.0 })
    }

    private fun buildAttendanceSheet(
        employees: List<Employee>,
        attByEmpId: Map<String, AttendanceEntry>,
        prefilled: Boolean
    ): WorkbookSheet {
        val rows = mutableListOf<SheetRowData>()
        rows.add(SheetRowData(ATTENDANCE_HEADERS.map { CellVal.Text(it) }, styleIndex = XlsxEngine.STYLE_HEADER))
        if (prefilled) {
            employees.forEach { e ->
                val a = attByEmpId[e.id]
                rows.add(
                    SheetRowData(
                        listOf(
                            CellVal.Text(e.empCode), CellVal.Text(e.fullName), CellVal.Text(e.siteLocation),
                            CellVal.Text(e.uanNumber), CellVal.Text(e.esiNumber),
                            optNum(a?.totalWorkingDays ?: 26.0),
                            a?.presentDays?.let { CellVal.Num(it) } ?: CellVal.Text(""),
                            a?.otDays?.let { CellVal.Num(it) } ?: CellVal.Text(""),
                            a?.otHours?.let { CellVal.Num(it) } ?: CellVal.Text(""),
                            optNum(a?.pieceUnits ?: 0.0),
                            optNum(a?.pieceRate ?: 0.0),
                            CellVal.Text(a?.remarks.orEmpty())
                        )
                    )
                )
            }
        }
        return WorkbookSheet(ImportTabKind.ATTENDANCE.sheetTitle, rows, List(ATTENDANCE_HEADERS.size) { 17.0 })
    }

    private fun buildAdvancesSheet(employees: List<Employee>, prefilled: Boolean): WorkbookSheet {
        val rows = mutableListOf<SheetRowData>()
        rows.add(SheetRowData(ADVANCE_HEADERS.map { CellVal.Text(it) }, styleIndex = XlsxEngine.STYLE_HEADER))
        if (prefilled) {
            employees.forEach { e ->
                rows.add(
                    SheetRowData(
                        listOf(
                            CellVal.Text(e.empCode), CellVal.Text(e.fullName), CellVal.Text(e.siteLocation),
                            CellVal.Text(""), CellVal.Text("ADVANCE"), CellVal.Text(""), CellVal.Text("Cash"), CellVal.Text("")
                        )
                    )
                )
            }
        }
        return WorkbookSheet(ImportTabKind.ADVANCES.sheetTitle, rows, List(ADVANCE_HEADERS.size) { 18.0 })
    }

    private fun buildBankSheet(employees: List<Employee>, prefilled: Boolean): WorkbookSheet {
        val rows = mutableListOf<SheetRowData>()
        rows.add(SheetRowData(BANK_HEADERS.map { CellVal.Text(it) }, styleIndex = XlsxEngine.STYLE_HEADER))
        if (prefilled) {
            employees.forEach { e ->
                rows.add(
                    SheetRowData(
                        listOf(
                            CellVal.Text(e.empCode), CellVal.Text(e.fullName), CellVal.Text(e.siteLocation),
                            CellVal.Text(e.uanNumber), CellVal.Text(e.esiNumber),
                            CellVal.Text(e.bankName), CellVal.Text(e.bankAccountNumber), CellVal.Text(e.ifscCode)
                        )
                    )
                )
            }
        }
        return WorkbookSheet(ImportTabKind.BANK.sheetTitle, rows, List(BANK_HEADERS.size) { 20.0 })
    }

    private fun optNum(v: Double): CellVal = if (v > 0.0) CellVal.Num(v) else CellVal.Text("")

    suspend fun parseWorkbookUri(
        context: Context,
        uri: Uri,
        targetFirm: BusinessProfile,
        targetSite: String,
        targetMonthYear: String,
        allEmployees: List<Employee>,
        attendanceRecords: List<AttendanceEntry>,
        skillLevels: List<SkillLevel> = emptyList()
    ): Result<ImportWorkbookPlan> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = XlsxEngine.resolveDisplayName(context, uri)
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var n = stream.read(buf)
                while (n > 0) {
                    out.write(buf, 0, n)
                    n = stream.read(buf)
                }
                out.toByteArray()
            } ?: error("Unable to read selected file.")

            val isXlsx = fileName.lowercase(Locale.US).endsWith(".xlsx") ||
                (rawBytes.size >= 4 && rawBytes[0] == 'P'.code.toByte() && rawBytes[1] == 'K'.code.toByte())

            val parsedSheets: List<ParsedSheetOption> = if (isXlsx) {
                rawBytes.inputStream().use { XlsxEngine.readAllSheetsFromXlsx(it) }
            } else {
                val text = rawBytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
                val rows = XlsxEngine.parseCsvRows(text)
                if (rows.isEmpty()) emptyList() else listOf(ParsedSheetOption(fileName.substringBeforeLast('.'), rows))
            }

            require(parsedSheets.isNotEmpty()) { "No readable sheets or rows found in $fileName." }

            val allPreviewRows = mutableListOf<ImportPreviewRow>()
            val detectedNames = mutableListOf<String>()
            val attMap = attendanceRecords
                .filter { it.monthYear == targetMonthYear }
                .associateBy { it.employeeId }

            parsedSheets.forEach { sheet ->
                if (sheet.rows.size < 2) return@forEach
                val headerIdx = findHeaderRowIndex(sheet.rows)
                if (headerIdx < 0 || headerIdx + 1 >= sheet.rows.size) return@forEach
                val headers = sheet.rows[headerIdx].map { normHeader(it) }
                val kind = detectTabKind(sheet.name, headers) ?: return@forEach
                detectedNames.add("${sheet.name} (${kind.shortLabel})")

                for (rIdx in (headerIdx + 1) until sheet.rows.size) {
                    val cells = sheet.rows[rIdx]
                    if (cells.all { it.isBlank() }) continue
                    val map = buildRowMap(headers, cells)
                    val preview = buildPreviewRow(
                        id = "${kind.name}_${sheet.name}_$rIdx",
                        kind = kind,
                        sheetName = sheet.name,
                        rowNumber = rIdx + 1,
                        row = map,
                        targetFirm = targetFirm,
                        targetSite = targetSite,
                        allEmployees = allEmployees,
                        attMap = attMap,
                        skillLevels = skillLevels
                    )
                    if (preview != null) allPreviewRows.add(preview)
                }
            }

            val warning = if (allPreviewRows.isEmpty()) {
                "No recognized CrewBook columns found. Export a template first and fill in any columns you have."
            } else null

            ImportWorkbookPlan(
                fileName = fileName,
                targetFirm = targetFirm,
                targetSite = targetSite,
                targetMonthYear = targetMonthYear,
                rows = allPreviewRows,
                detectedTabs = detectedNames,
                warning = warning
            )
        }
    }

    private fun normHeader(raw: String): String =
        raw.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")

    private fun findHeaderRowIndex(rows: List<List<String>>): Int {
        for (i in 0 until minOf(6, rows.size)) {
            val norms = rows[i].map { normHeader(it) }
            val hasNameOrCode = norms.any {
                it in setOf("fullname", "employeename", "name", "empcode", "code", "uan", "uannumber", "esicip", "esinumber")
            }
            if (hasNameOrCode && norms.count { it.isNotBlank() } >= 2) return i
        }
        return -1
    }

    private fun detectTabKind(sheetName: String, headers: List<String>): ImportTabKind? {
        val sn = sheetName.lowercase(Locale.US)
        return when {
            sn.contains("advance") || sn.contains("kharchi") -> ImportTabKind.ADVANCES
            sn.contains("bank") || sn.contains("neft") -> ImportTabKind.BANK
            sn.contains("manday") || sn.contains("attendance") || sn.contains("ot ") -> ImportTabKind.ATTENDANCE
            sn.contains("compliance") && sn.contains("rate") -> ImportTabKind.COMPLIANCE_RATES
            sn.contains("actual") && sn.contains("rate") -> ImportTabKind.ACTUAL_RATES
            sn.contains("rate") -> {
                val hasComp = headers.any { it.contains("compliance") || it.contains("comprate") }
                val hasAct = headers.any { it.contains("actual") }
                if (hasComp && !hasAct) ImportTabKind.COMPLIANCE_RATES else ImportTabKind.ACTUAL_RATES
            }
            sn.contains("employee") || sn.contains("detail") || sn.contains("roster") -> ImportTabKind.EMPLOYEES
            headers.any { it.contains("presentday") || it.contains("manday") || it == "otdays" || it == "othours" } -> ImportTabKind.ATTENDANCE
            headers.any { it.contains("amount") } && headers.any { it.contains("paymentmode") || it == "type" } -> ImportTabKind.ADVANCES
            headers.any { it.contains("ifsc") || it.contains("accountnumber") } && headers.none { it.contains("aadhaar") || it.contains("designation") } -> ImportTabKind.BANK
            headers.any { it.contains("compliancedailyrate") || it.contains("complianceothourlyrate") } && headers.none { it.contains("actualdailyrate") || it.contains("aadhaar") } -> ImportTabKind.COMPLIANCE_RATES
            headers.any { it.contains("dailyrate") || it.contains("othourlyrate") } && headers.none { it.contains("aadhaar") || it.contains("dob") || it.contains("doj") } -> ImportTabKind.ACTUAL_RATES
            else -> ImportTabKind.EMPLOYEES
        }
    }

    private fun buildRowMap(headers: List<String>, cells: List<String>): Map<String, String> {
        val map = linkedMapOf<String, String>()
        headers.forEachIndexed { idx, h ->
            if (h.isNotBlank()) map[h] = cells.getOrNull(idx)?.trim().orEmpty()
        }
        return map
    }

    private fun pick(row: Map<String, String>, vararg keys: String): String {
        for (k in keys) {
            val v = row[k]?.trim().orEmpty()
            if (v.isNotEmpty()) return v
        }
        return ""
    }

    private fun parseOptDouble(raw: String): Double? {
        val clean = raw.replace(",", "").replace("₹", "").trim()
        if (clean.isEmpty()) return null
        return clean.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    private fun parseOptBool(raw: String): Boolean? {
        val v = raw.trim().lowercase(Locale.US)
        return when (v) {
            "yes", "y", "true", "1", "on", "applicable" -> true
            "no", "n", "false", "0", "off", "exempt" -> false
            else -> null
        }
    }

    private fun matchEmployee(
        row: Map<String, String>,
        allEmployees: List<Employee>,
        targetFirmId: String
    ): Employee? {
        val code = pick(row, "empcode", "code", "employeecode", "id")
        val uan = pick(row, "uan", "uannumber").filter { it.isDigit() }
        val esi = pick(row, "esicip", "esinumber", "esic", "esicnumber", "ipnumber").filter { it.isDigit() }
        val aadhaar = pick(row, "aadhaar", "aadhaarnumber", "aadhar").filter { it.isDigit() }
        val name = pick(row, "fullname", "employeename", "name").lowercase(Locale.US).replace(Regex("\\s+"), " ").trim()

        val orderedPool = allEmployees.sortedBy { if (it.firmId == targetFirmId) 0 else 1 }
        if (code.isNotEmpty()) {
            orderedPool.firstOrNull { it.empCode.equals(code, ignoreCase = true) }?.let { return it }
        }
        if (uan.length >= 10) {
            orderedPool.firstOrNull { it.uanNumber.filter { c -> c.isDigit() } == uan }?.let { return it }
        }
        if (esi.length >= 10) {
            orderedPool.firstOrNull { it.esiNumber.filter { c -> c.isDigit() } == esi }?.let { return it }
        }
        if (aadhaar.length == 12) {
            orderedPool.firstOrNull { it.aadhaarNumber.filter { c -> c.isDigit() } == aadhaar }?.let { return it }
        }
        if (name.length >= 3) {
            orderedPool.firstOrNull {
                it.fullName.lowercase(Locale.US).replace(Regex("\\s+"), " ").trim() == name
            }?.let { return it }
        }
        return null
    }

    private fun buildPreviewRow(
        id: String,
        kind: ImportTabKind,
        sheetName: String,
        rowNumber: Int,
        row: Map<String, String>,
        targetFirm: BusinessProfile,
        targetSite: String,
        allEmployees: List<Employee>,
        attMap: Map<String, AttendanceEntry>,
        skillLevels: List<SkillLevel> = emptyList()
    ): ImportPreviewRow? {
        val rawName = pick(row, "fullname", "employeename", "name")
        val rawCode = pick(row, "empcode", "code", "employeecode")
        val matched = matchEmployee(row, allEmployees, targetFirm.id)
        val displayName = rawName.ifBlank { matched?.fullName ?: rawCode }
        if (displayName.isBlank()) return null

        val isSpecificSite = targetSite.isNotBlank() && targetSite != DefaultSites.ALL_SITES
        val crossFirm = matched != null && matched.firmId != targetFirm.id
        val crossSite = matched != null && isSpecificSite && matched.siteLocation.isNotBlank() &&
            !matched.siteLocation.equals(targetSite, ignoreCase = true)

        when (kind) {
            ImportTabKind.EMPLOYEES, ImportTabKind.ACTUAL_RATES, ImportTabKind.COMPLIANCE_RATES, ImportTabKind.BANK -> {
                val diffs = linkedMapOf<String, String>()
                val nums = linkedMapOf<String, Double>()
                val texts = linkedMapOf<String, String>()

                fun addTextDiff(field: String, label: String, newVal: String, curVal: String) {
                    val v = newVal.trim()
                    if (v.isEmpty()) return // STRICT: skip blank cells!
                    if (!v.equals(curVal.trim(), ignoreCase = false)) {
                        diffs[field] = "$label: ${curVal.ifBlank { "—" }} → $v"
                        texts[field] = v
                    }
                }

                fun addNumDiff(field: String, label: String, raw: String, curVal: Double) {
                    val parsed = parseOptDouble(raw) ?: return // STRICT: skip blank cells!
                    if (matched == null || kotlin.math.abs(parsed - curVal) > 0.001) {
                        diffs[field] = "$label: ${if (curVal > 0) curVal.toString() else "—"} → $parsed"
                        nums[field] = parsed
                    }
                }

                fun addBoolDiff(field: String, label: String, raw: String, curVal: Boolean) {
                    val parsed = parseOptBool(raw) ?: return
                    if (matched == null || parsed != curVal) {
                        diffs[field] = "$label: ${if (curVal) "YES" else "NO"} → ${if (parsed) "YES" else "NO"}"
                        texts[field] = if (parsed) "true" else "false"
                    }
                }

                if (kind == ImportTabKind.EMPLOYEES) {
                    addTextDiff("empCode", "Code", rawCode, matched?.empCode.orEmpty())
                    addTextDiff("fullName", "Name", rawName, matched?.fullName.orEmpty())
                    addTextDiff("designation", "Role", pick(row, "designation", "role", "trade"), matched?.designation.orEmpty())
                    addTextDiff("department", "Dept", pick(row, "department", "dept"), matched?.department.orEmpty())
                    val siteVal = pick(row, "sitecompany", "sitelocation", "site")
                        .ifBlank { if (matched == null && isSpecificSite) targetSite else "" }
                        .let { if (it.isNotBlank()) DefaultSites.canonicalSiteName(it) else "" }
                    addTextDiff("siteLocation", "Site", siteVal, matched?.siteLocation?.takeIf { it.isNotBlank() }?.let { DefaultSites.canonicalSiteName(it) }.orEmpty())
                    val statusRaw = pick(row, "employmentstatus", "status")
                    if (statusRaw.isNotEmpty()) {
                        val normStatus = EmploymentStatus.fromRaw(statusRaw.uppercase(Locale.US)).name
                        addTextDiff("employmentStatus", "Status", normStatus, matched?.employmentStatus.orEmpty())
                    }
                    val dojNorm = com.example.data.model.PayrollFormatters.normalizeDateToIso(pick(row, "doj", "dateofjoining", "joiningdate"))
                    val dobNorm = com.example.data.model.PayrollFormatters.normalizeDateToIso(pick(row, "dob", "dateofbirth", "birthdate"))
                    addTextDiff("dateOfJoining", "DOJ", dojNorm, com.example.data.model.PayrollFormatters.normalizeDateToIso(matched?.dateOfJoining.orEmpty()))
                    addTextDiff("dateOfBirth", "DOB", dobNorm, com.example.data.model.PayrollFormatters.normalizeDateToIso(matched?.dateOfBirth.orEmpty()))
                    addTextDiff("gender", "Gender", pick(row, "gender", "sex"), matched?.gender.orEmpty())
                    addTextDiff("fatherOrSpouseName", "Father/Spouse", pick(row, "fatherspousename", "fathername", "spousename"), matched?.fatherOrSpouseName.orEmpty())
                    addTextDiff("bloodGroup", "Blood", pick(row, "bloodgroup", "blood"), matched?.bloodGroup.orEmpty())
                    addTextDiff("mobileNumber", "Mobile", pick(row, "mobile", "mobilenumber", "phone"), matched?.mobileNumber.orEmpty())
                    addTextDiff("emergencyContact", "Emergency", pick(row, "emergencycontact", "emergency"), matched?.emergencyContact.orEmpty())
                    addTextDiff("aadhaarNumber", "Aadhaar", pick(row, "aadhaar", "aadhaarnumber", "aadhar").filter { it.isDigit() }, matched?.aadhaarNumber.orEmpty())
                    addTextDiff("panNumber", "PAN", pick(row, "pan", "pannumber").uppercase(Locale.US), matched?.panNumber.orEmpty())
                    addTextDiff("uanNumber", "UAN", pick(row, "uan", "uannumber").filter { it.isDigit() }, matched?.uanNumber.orEmpty())
                    addTextDiff("esiNumber", "ESIC", pick(row, "esicip", "esinumber", "esic", "ipnumber").filter { it.isDigit() }, matched?.esiNumber.orEmpty())
                    addTextDiff("address", "Address", pick(row, "address"), matched?.address.orEmpty())
                    addTextDiff("notes", "Notes", pick(row, "notes", "note", "remarks"), matched?.notes.orEmpty())
                    addBoolDiff("pfApplicable", "PF", pick(row, "pfapplicable", "pf"), matched?.pfApplicable ?: true)
                    addBoolDiff("esicApplicable", "ESIC", pick(row, "esicapplicable", "esic"), matched?.esicApplicable ?: true)
                    addBoolDiff("ptrcApplicable", "PTRC", pick(row, "ptrcapplicable", "ptrc"), matched?.ptrcApplicable ?: true)
                    addBoolDiff("mlwfApplicable", "MLWF", pick(row, "mlwfapplicable", "mlwf"), matched?.mlwfApplicable ?: true)
                }

                var skillWarning: String? = null
                if (kind == ImportTabKind.EMPLOYEES || kind == ImportTabKind.ACTUAL_RATES || kind == ImportTabKind.COMPLIANCE_RATES) {
                    val skillRaw = pick(row, "skilllevel", "skill", "skilltier", "category", "grade")
                    val rowSiteForSkill = pick(row, "sitecompany", "sitelocation", "site")
                        .ifBlank { matched?.siteLocation.orEmpty() }
                        .ifBlank { if (isSpecificSite) targetSite else "" }
                    val matchedSkill = skillRaw.takeIf { it.isNotEmpty() }?.let { rawSk ->
                        DefaultSkillLevels.resolveMatch(
                            skills = skillLevels,
                            rawQuery = rawSk,
                            targetFirmId = targetFirm.id,
                            targetSite = rowSiteForSkill
                        )
                    }
                    if (matchedSkill != null) {
                        if (matched == null || matched.skillLevelId != matchedSkill.id || matched.skillLevelName != matchedSkill.name) {
                            diffs["skillLevelName"] = "Skill: ${matched?.skillLevelName?.ifBlank { "—" } ?: "—"} → ${matchedSkill.name}"
                            texts["skillLevelId"] = matchedSkill.id
                            texts["skillLevelName"] = matchedSkill.name
                        }
                    } else if (skillRaw.isNotEmpty()) {
                        skillWarning = "⚠ Unknown skill \"$skillRaw\" ignored for ${targetFirm.shortCode.ifBlank { targetFirm.companyName }}"
                    }

                    val includeActual = kind == ImportTabKind.EMPLOYEES || kind == ImportTabKind.ACTUAL_RATES
                    val includeComp = kind == ImportTabKind.EMPLOYEES || kind == ImportTabKind.COMPLIANCE_RATES

                    if (includeActual) {
                        val rawActDaily = pick(row, "actualdailyrate", "dailyrate", "rate")
                        val rawActOt = pick(row, "actualothourlyrate", "actualotrate", "othourlyrate", "otrate")
                        if (rawActDaily.isNotEmpty()) {
                            addNumDiff("actualDailyRate", "Act Rate", rawActDaily, matched?.actualDailyRate ?: 0.0)
                        } else if (matchedSkill != null && matchedSkill.actualDailyRate > 0.0) {
                            addNumDiff("actualDailyRate", "Act Rate (${matchedSkill.name})", matchedSkill.actualDailyRate.toString(), matched?.actualDailyRate ?: 0.0)
                        }
                        if (rawActOt.isNotEmpty()) {
                            addNumDiff("actualOtHourlyRate", "Act OT/hr", rawActOt, matched?.actualOtHourlyRate ?: 0.0)
                        } else if (matchedSkill != null && matchedSkill.actualOtHourlyRate > 0.0) {
                            addNumDiff("actualOtHourlyRate", "Act OT/hr (${matchedSkill.name})", matchedSkill.actualOtHourlyRate.toString(), matched?.actualOtHourlyRate ?: 0.0)
                        }
                    }
                    if (includeComp) {
                        val rawCompDaily = if (kind == ImportTabKind.COMPLIANCE_RATES) {
                            pick(row, "compliancedailyrate", "comprate", "dailyrate", "rate")
                        } else {
                            pick(row, "compliancedailyrate", "comprate")
                        }
                        val rawCompOt = if (kind == ImportTabKind.COMPLIANCE_RATES) {
                            pick(row, "complianceothourlyrate", "complianceotrate", "othourlyrate", "otrate")
                        } else {
                            pick(row, "complianceothourlyrate", "complianceotrate")
                        }
                        if (rawCompDaily.isNotEmpty()) {
                            addNumDiff("complianceDailyRate", "Comp Rate", rawCompDaily, matched?.complianceDailyRate ?: 0.0)
                        } else if (matchedSkill != null && matchedSkill.complianceDailyRate > 0.0) {
                            addNumDiff("complianceDailyRate", "Comp Rate (${matchedSkill.name})", matchedSkill.complianceDailyRate.toString(), matched?.complianceDailyRate ?: 0.0)
                        }
                        if (rawCompOt.isNotEmpty()) {
                            addNumDiff("complianceOtHourlyRate", "Comp OT/hr", rawCompOt, matched?.complianceOtHourlyRate ?: 0.0)
                        } else if (matchedSkill != null && matchedSkill.complianceOtHourlyRate > 0.0) {
                            addNumDiff("complianceOtHourlyRate", "Comp OT/hr (${matchedSkill.name})", matchedSkill.complianceOtHourlyRate.toString(), matched?.complianceOtHourlyRate ?: 0.0)
                        }
                    }
                }

                if (kind == ImportTabKind.EMPLOYEES || kind == ImportTabKind.BANK) {
                    addTextDiff("bankName", "Bank", pick(row, "bankname", "bank"), matched?.bankName.orEmpty())
                    addTextDiff("bankAccountNumber", "A/C No", pick(row, "accountnumber", "bankaccountnumber", "acno", "accno"), matched?.bankAccountNumber.orEmpty())
                    addTextDiff("ifscCode", "IFSC", pick(row, "ifsccode", "ifsc").uppercase(Locale.US), matched?.ifscCode.orEmpty())
                }

                val status = when {
                    matched == null && kind == ImportTabKind.EMPLOYEES && rawName.isNotBlank() -> ImportRowStatus.NEW
                    matched == null -> ImportRowStatus.SKIP
                    crossFirm -> ImportRowStatus.CROSS_FIRM
                    crossSite -> ImportRowStatus.CROSS_SITE
                    diffs.isEmpty() -> ImportRowStatus.SKIP
                    else -> ImportRowStatus.UPDATE
                }
                val baseNote = when {
                    matched == null && status == ImportRowStatus.NEW -> "Will create new worker under ${targetFirm.shortCode.ifBlank { targetFirm.companyName }}"
                    matched == null -> "Worker not found — add via Employee Details tab first"
                    crossFirm -> "Currently in ${matched.firmName.ifBlank { matched.firmId }}"
                    crossSite -> "Currently at ${matched.siteLocation}"
                    diffs.isEmpty() -> "No changed filled values"
                    else -> "${diffs.size} filled field(s) to update"
                }
                val note = if (skillWarning != null) "$baseNote • $skillWarning" else baseNote
                val summaryText = listOfNotNull(
                    diffs.values.take(4).joinToString(" • ").takeIf { it.isNotBlank() },
                    skillWarning
                ).joinToString(" • ")
                return ImportPreviewRow(
                    id = id,
                    tabKind = kind,
                    sheetName = sheetName,
                    rowNumber = rowNumber,
                    matchedEmployee = matched,
                    displayName = displayName,
                    status = status,
                    note = note,
                    fieldDiffs = diffs,
                    changesSummary = summaryText,
                    rawNumeric = nums,
                    rawText = texts,
                    selected = status == ImportRowStatus.NEW || status == ImportRowStatus.UPDATE
                )
            }

            ImportTabKind.ATTENDANCE -> {
                if (matched == null) {
                    return ImportPreviewRow(
                        id = id, tabKind = kind, sheetName = sheetName, rowNumber = rowNumber,
                        matchedEmployee = null, displayName = displayName,
                        status = ImportRowStatus.SKIP, note = "Worker not matched",
                        fieldDiffs = emptyMap(), changesSummary = "", selected = false
                    )
                }
                val curAtt = attMap[matched.id]
                val nums = linkedMapOf<String, Double>()
                val texts = linkedMapOf<String, String>()
                val diffs = linkedMapOf<String, String>()

                fun addAttNum(field: String, label: String, raw: String, cur: Double) {
                    val v = parseOptDouble(raw) ?: return // STRICT: blank skipped!
                    if (curAtt == null || kotlin.math.abs(v - cur) > 0.001) {
                        nums[field] = v
                        diffs[field] = "$label: $cur → $v"
                    }
                }
                addAttNum("totalWorkingDays", "Work Days", pick(row, "totalworkingdays", "workingdays"), curAtt?.totalWorkingDays ?: 26.0)
                addAttNum("presentDays", "Present", pick(row, "presentdays", "mandays", "present"), curAtt?.presentDays ?: 0.0)
                addAttNum("otDays", "OT Days", pick(row, "otdays"), curAtt?.otDays ?: 0.0)
                addAttNum("otHours", "OT Hrs", pick(row, "othours", "othrs"), curAtt?.otHours ?: 0.0)
                addAttNum("pieceUnits", "Units", pick(row, "pieceunits", "units"), curAtt?.pieceUnits ?: 0.0)
                addAttNum("pieceRate", "Piece Rate", pick(row, "piecerate"), curAtt?.pieceRate ?: 0.0)
                val remarks = pick(row, "remarks", "remark", "note")
                if (remarks.isNotEmpty() && remarks != curAtt?.remarks.orEmpty()) {
                    texts["remarks"] = remarks
                    diffs["remarks"] = "Remarks updated"
                }

                val status = when {
                    crossFirm -> ImportRowStatus.CROSS_FIRM
                    crossSite -> ImportRowStatus.CROSS_SITE
                    diffs.isEmpty() -> ImportRowStatus.SKIP
                    else -> ImportRowStatus.UPDATE
                }
                return ImportPreviewRow(
                    id = id, tabKind = kind, sheetName = sheetName, rowNumber = rowNumber,
                    matchedEmployee = matched, displayName = displayName,
                    status = status,
                    note = when {
                        crossFirm -> "Currently in ${matched.firmName.ifBlank { matched.firmId }}"
                        crossSite -> "Currently at ${matched.siteLocation}"
                        diffs.isEmpty() -> "No changed filled values"
                        else -> "${diffs.size} attendance field(s)"
                    },
                    fieldDiffs = diffs,
                    changesSummary = diffs.values.take(4).joinToString(" • "),
                    rawNumeric = nums, rawText = texts,
                    selected = status == ImportRowStatus.UPDATE
                )
            }

            ImportTabKind.ADVANCES -> {
                val amount = parseOptDouble(pick(row, "amount", "advance", "advanceamount")) ?: return null
                if (amount <= 0.0) return null
                if (matched == null) {
                    return ImportPreviewRow(
                        id = id, tabKind = kind, sheetName = sheetName, rowNumber = rowNumber,
                        matchedEmployee = null, displayName = displayName,
                        status = ImportRowStatus.SKIP, note = "Worker not matched",
                        fieldDiffs = emptyMap(), changesSummary = "", selected = false
                    )
                }
                val entryDate = com.example.data.model.PayrollFormatters.normalizeDateToIso(pick(row, "dateyyyymmdd", "date", "entrydate"))
                val typeRaw = pick(row, "typeadvancerecovery", "type").uppercase(Locale.US)
                val advType = if (typeRaw.contains("REC")) AdvanceType.RECOVERY else AdvanceType.ADVANCE
                val mode = pick(row, "paymentmode", "mode").ifBlank { "Cash" }
                val note = pick(row, "note", "remarks", "remark")
                val status = when {
                    crossFirm -> ImportRowStatus.CROSS_FIRM
                    crossSite -> ImportRowStatus.CROSS_SITE
                    else -> ImportRowStatus.NEW
                }
                return ImportPreviewRow(
                    id = id, tabKind = kind, sheetName = sheetName, rowNumber = rowNumber,
                    matchedEmployee = matched, displayName = displayName,
                    status = status,
                    note = when {
                        crossFirm -> "Currently in ${matched.firmName.ifBlank { matched.firmId }}"
                        crossSite -> "Currently at ${matched.siteLocation}"
                        else -> "${advType.name} • $mode"
                    },
                    fieldDiffs = mapOf("amount" to "${advType.name}: ₹$amount"),
                    changesSummary = "${advType.name} ₹${amount.toLong()} ($mode)${if (entryDate.isNotBlank()) " on $entryDate" else ""}",
                    rawNumeric = mapOf("amount" to amount),
                    rawText = mapOf("entryDate" to entryDate, "type" to advType.name, "paymentMode" to mode, "note" to note),
                    selected = status == ImportRowStatus.NEW
                )
            }
        }
    }
}
