package com.example.util

import android.content.Context
import com.example.data.model.AttendanceEntry
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultSites
import com.example.data.model.Employee
import com.example.data.model.PayrollFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import kotlin.math.roundToLong

enum class AttendanceUploadMode(
    val label: String,
    val shortLabel: String,
    val fileTag: String,
    val columnTitle: String
) {
    MANDAYS(
        label = "Mandays (Present Days)",
        shortLabel = "Mandays",
        fileTag = "Mandays",
        columnTitle = "Mandays"
    ),
    OT_DAYS(
        label = "OT Days",
        shortLabel = "OT Days",
        fileTag = "OTDays",
        columnTitle = "OT Days"
    );

    companion object {
        fun fromRaw(raw: String?): AttendanceUploadMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MANDAYS
    }
}

data class ParsedAttendanceRow(
    val rowKey: String,
    val empCode: String,
    val fullName: String,
    val siteLocation: String,
    val uanNumber: String,
    val esiNumber: String,
    val mandays: Double?,
    val workingDays: Double?,
    val otDays: Double?,
    val otHours: Double?,
    val ambiguousOtValue: Double? = null,
    val selected: Boolean = true
)

data class AttendanceFileParseResult(
    val sheets: List<ParsedSheetOption>,
    val selectedSheetIndex: Int,
    val parsedRows: List<ParsedAttendanceRow>,
    val detectedHeaders: List<String> = emptyList(),
    val hasAmbiguousOtColumn: Boolean = false,
    val errorHint: String? = null
)

data class AttendanceImportResult(
    val updatedCount: Int,
    val createdCount: Int,
    val skippedNoChangeCount: Int,
    val unmatchedCount: Int
)

enum class EmployeeMatchKind(val badge: String, val isFuzzy: Boolean = false) {
    EXACT_ID("Matched", false),
    EXACT_NAME("Matched", false),
    REVERSED_NAME("Matched (order)", true),
    TOKEN_SUBSET("Matched (partial)", true),
    FUZZY_TYPO("Typo match", true)
}

data class EmployeeMatchResult(
    val employee: Employee,
    val kind: EmployeeMatchKind,
    val score: Double = 1.0,
    val note: String = ""
)

object AttendanceImportEngine {

    private val NAME_TITLES = setOf(
        "MR", "MRS", "MS", "MISS", "SHRI", "SHREE", "SMT", "SRI", "DR", "MD", "MOHD", "MUHAMMAD", "LATE", "KU", "KUM", "ER"
    )

    fun normalizePersonName(raw: String): String {
        val cleaned = raw
            .replace('\u00A0', ' ')
            .uppercase(Locale.US)
            .replace(Regex("[^A-Z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isEmpty()) return ""
        val tokens = cleaned.split(" ").filter { it.isNotBlank() }
        val stripped = tokens.dropWhile { it in NAME_TITLES }
        return (if (stripped.isNotEmpty()) stripped else tokens).joinToString(" ")
    }

    fun compactNameKey(raw: String): String =
        normalizePersonName(raw).replace(" ", "")

    private fun sortedTokenKey(normalized: String): String =
        normalized.split(" ").filter { it.isNotBlank() }.sorted().joinToString(" ")

    /** Damerau-Levenshtein distance (handles insertions, deletions, substitutions, and adjacent transpositions). */
    fun damerauLevenshtein(a: String, b: String): Int {
        val n = a.length
        val m = b.length
        if (n == 0) return m
        if (m == 0) return n
        val d = Array(n + 1) { IntArray(m + 1) }
        for (i in 0..n) d[i][0] = i
        for (j in 0..m) d[0][j] = j
        for (i in 1..n) {
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var v = minOf(
                    d[i - 1][j] + 1,
                    d[i][j - 1] + 1,
                    d[i - 1][j - 1] + cost
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    v = minOf(v, d[i - 2][j - 2] + 1)
                }
                d[i][j] = v
            }
        }
        return d[n][m]
    }

    fun nameSimilarity(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        val maxLen = maxOf(a.length, b.length)
        val dist = damerauLevenshtein(a, b)
        return (1.0 - dist.toDouble() / maxLen.toDouble()).coerceIn(0.0, 1.0)
    }

    /**
     * Multi-tier employee matcher with typo tolerance:
     * 1) Exact Emp Code / UAN / ESI
     * 2) Exact normalized name (titles/punctuation/spaces stripped)
     * 3) Reversed token order ("KUMAR RAMESH" <-> "RAMESH KUMAR")
     * 4) Unique partial/subset token match (middle name omitted or initial)
     * 5) Unique fuzzy Damerau-Levenshtein typo match (1-2 char typos / transpositions)
     */
    fun matchEmployeeForRow(row: ParsedAttendanceRow, candidates: List<Employee>): EmployeeMatchResult? {
        if (candidates.isEmpty()) return null

        // 1. Exact IDs
        val code = row.empCode.trim().uppercase(Locale.US)
        if (code.isNotBlank()) {
            val hits = candidates.filter { it.empCode.trim().equals(code, ignoreCase = true) }
            if (hits.size == 1) return EmployeeMatchResult(hits[0], EmployeeMatchKind.EXACT_ID, 1.0)
        }
        val uan = row.uanNumber.filter { it.isDigit() }
        if (uan.isNotBlank()) {
            val hits = candidates.filter { it.uanNumber.filter { c -> c.isDigit() } == uan }
            if (hits.size == 1) return EmployeeMatchResult(hits[0], EmployeeMatchKind.EXACT_ID, 1.0)
        }
        val esi = row.esiNumber.filter { it.isDigit() }
        if (esi.isNotBlank()) {
            val hits = candidates.filter { it.esiNumber.filter { c -> c.isDigit() } == esi }
            if (hits.size == 1) return EmployeeMatchResult(hits[0], EmployeeMatchKind.EXACT_ID, 1.0)
        }

        val queryNorm = normalizePersonName(row.fullName)
        if (queryNorm.isEmpty()) return null
        val queryCompact = queryNorm.replace(" ", "")
        val queryTokens = queryNorm.split(" ").filter { it.isNotBlank() }
        val querySorted = sortedTokenKey(queryNorm)

        // 2. Exact normalized name
        val exactHits = candidates.filter { compactNameKey(it.fullName) == queryCompact }
        if (exactHits.size == 1) return EmployeeMatchResult(exactHits[0], EmployeeMatchKind.EXACT_NAME, 1.0)
        if (exactHits.size > 1) return EmployeeMatchResult(exactHits[0], EmployeeMatchKind.EXACT_NAME, 0.99, "Duplicate name in list")

        // 3. Token-sorted match ("SURNAME FIRST" vs "FIRST SURNAME")
        if (queryTokens.size >= 2) {
            val revHits = candidates.filter { sortedTokenKey(normalizePersonName(it.fullName)) == querySorted }
            if (revHits.size == 1) {
                return EmployeeMatchResult(
                    revHits[0],
                    EmployeeMatchKind.REVERSED_NAME,
                    0.96,
                    "~order matched \"${row.fullName.trim()}\""
                )
            }
        }

        // 4. Token subset / missing middle name (e.g. "Ramesh Yadav" <-> "Ramesh Kumar Yadav")
        if (queryTokens.size >= 2) {
            val subHits = candidates.filter { emp ->
                val empTokens = normalizePersonName(emp.fullName).split(" ").filter { it.isNotBlank() }
                if (empTokens.size < 2) false
                else {
                    val shorter = if (queryTokens.size <= empTokens.size) queryTokens else empTokens
                    val longer = if (queryTokens.size <= empTokens.size) empTokens else queryTokens
                    shorter.all { st ->
                        longer.any { lt -> lt == st || (st.length == 1 && lt.startsWith(st)) }
                    } && shorter.first() == longer.first()
                }
            }
            if (subHits.size == 1) {
                return EmployeeMatchResult(
                    subHits[0],
                    EmployeeMatchKind.TOKEN_SUBSET,
                    0.90,
                    "~matched \"${row.fullName.trim()}\""
                )
            }
        }

        // 5. Fuzzy Damerau-Levenshtein typo tolerance (also compares token-sorted forms)
        val scored = candidates.mapNotNull { emp ->
            val candNorm = normalizePersonName(emp.fullName)
            if (candNorm.isEmpty()) return@mapNotNull null
            val candCompact = candNorm.replace(" ", "")
            val candSorted = sortedTokenKey(candNorm)

            val simDirect = nameSimilarity(queryCompact, candCompact)
            val simSorted = nameSimilarity(querySorted.replace(" ", ""), candSorted.replace(" ", ""))
            val bestSim = maxOf(simDirect, simSorted)
            val distDirect = damerauLevenshtein(queryCompact, candCompact)
            val distSorted = damerauLevenshtein(querySorted.replace(" ", ""), candSorted.replace(" ", ""))
            val bestDist = minOf(distDirect, distSorted)
            val maxAllowedDist = when {
                minOf(queryCompact.length, candCompact.length) <= 4 -> 1
                minOf(queryCompact.length, candCompact.length) <= 8 -> 2
                else -> 3
            }

            if (bestDist <= maxAllowedDist && bestSim >= 0.76) emp to bestSim else null
        }.sortedByDescending { it.second }

        val best = scored.firstOrNull() ?: return null
        val runnerUp = scored.getOrNull(1)
        // Guard against ambiguous near-ties (allow only when clearly separated or exact winner)
        if (runnerUp != null && (best.second - runnerUp.second) < 0.06 && best.second < 0.92) {
            return null
        }
        return EmployeeMatchResult(
            employee = best.first,
            kind = EmployeeMatchKind.FUZZY_TYPO,
            score = best.second,
            note = "~typo matched \"${row.fullName.trim()}\" (${(best.second * 100).toInt()}%)"
        )
    }

    suspend fun exportTemplateXlsx(
        context: Context,
        firm: BusinessProfile,
        monthYear: String,
        mode: AttendanceUploadMode,
        employees: List<Employee>,
        existingAttendance: List<AttendanceEntry>,
        siteLocation: String = DefaultSites.ALL_SITES
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val monthLabel = PayrollFormatters.monthLabelFromKey(monthYear)
            val isSpecificSite = siteLocation.isNotBlank() && siteLocation != DefaultSites.ALL_SITES
            val scopeLabel = if (isSpecificSite) "${firm.companyName} ($siteLocation)" else firm.companyName
            val savedByEmp = existingAttendance
                .filter { it.monthYear == monthYear }
                .associateBy { it.employeeId }

            val sorted = employees.sortedWith(
                compareBy(
                    { it.siteLocation.ifBlank { "ZZZ_Unassigned" }.lowercase(Locale.US) },
                    { it.fullName.lowercase(Locale.US) }
                )
            )

            val rows = mutableListOf<SheetRowData>()
            rows.add(
                SheetRowData(
                    cells = listOf(
                        CellVal.Text("$scopeLabel — ${mode.label.uppercase(Locale.US)} ($monthLabel)")
                    ),
                    styleIndex = XlsxEngine.STYLE_TITLE
                )
            )
            val siteHint = if (isSpecificSite) " for site $siteLocation" else ""
            val instruction = if (mode == AttendanceUploadMode.MANDAYS) {
                "Enter Mandays (Present Days, 0–31) and optional Working Days for $monthLabel$siteHint. Do NOT change Emp Code or Name. Re-upload under Mandays Upload for $monthLabel."
            } else {
                "Enter OT Days (0–31) OR OT Hours (optional) for $monthLabel$siteHint. If both are blank, existing OT stays unchanged. Re-upload under OT Days Upload for $monthLabel."
            }
            rows.add(
                SheetRowData(
                    cells = listOf(CellVal.Text(instruction)),
                    styleIndex = XlsxEngine.STYLE_NORMAL
                )
            )

            val headers = if (mode == AttendanceUploadMode.MANDAYS) {
                listOf(
                    "Emp Code",
                    "Employee Name",
                    "Site / Company",
                    "UAN Number",
                    "ESI Number",
                    "Working Days",
                    "Mandays (Present Days)"
                )
            } else {
                listOf(
                    "Emp Code",
                    "Employee Name",
                    "Site / Company",
                    "UAN Number",
                    "ESI Number",
                    "OT Days",
                    "OT Hours (Optional)"
                )
            }
            rows.add(
                SheetRowData(
                    cells = headers.map { CellVal.Text(it) },
                    styleIndex = XlsxEngine.STYLE_HEADER
                )
            )

            sorted.forEach { emp ->
                val saved = savedByEmp[emp.id]
                val extraCells = if (mode == AttendanceUploadMode.MANDAYS) {
                    val working = saved?.totalWorkingDays?.takeIf { it > 0.0 } ?: 26.0
                    val present = saved?.presentDays ?: 0.0
                    listOf(
                        CellVal.Num(working),
                        if (present > 0.0) CellVal.Num(present) else CellVal.Text("")
                    )
                } else {
                    val otDays = saved?.otDays ?: 0.0
                    val otHrs = saved?.otHours ?: 0.0
                    listOf(
                        if (otDays > 0.0) CellVal.Num(otDays) else CellVal.Text(""),
                        if (otHrs > 0.0) CellVal.Num(otHrs) else CellVal.Text("")
                    )
                }

                rows.add(
                    SheetRowData(
                        cells = listOf(
                            CellVal.Text(emp.empCode),
                            CellVal.Text(emp.fullName),
                            CellVal.Text(emp.siteLocation),
                            CellVal.Text(emp.uanNumber),
                            CellVal.Text(emp.esiNumber)
                        ) + extraCells,
                        styleIndex = XlsxEngine.STYLE_NORMAL
                    )
                )
            }

            val dir = File(context.cacheDir, "salary_slips").apply { mkdirs() }
            val firmSlug = (firm.shortCode.ifBlank { firm.companyName }).replace(Regex("[^a-zA-Z0-9]+"), "_")
            val siteSlug = if (isSpecificSite) {
                "_" + siteLocation.replace(Regex("[^a-zA-Z0-9]+"), "_").trim('_')
            } else ""
            val file = File(dir, "${mode.fileTag}_${firmSlug}${siteSlug}_${monthYear}.xlsx")
            val tabName = if (isSpecificSite) {
                "${siteLocation.take(14)} ${mode.shortLabel}".take(31)
            } else {
                "${mode.shortLabel} $monthYear".take(31)
            }
            XlsxEngine.writeWorkbook(
                file = file,
                sheets = listOf(
                    WorkbookSheet(
                        name = tabName,
                        rows = rows,
                        columnWidths = listOf(12.0, 26.0, 18.0, 16.0, 15.0, 16.0, 22.0)
                    )
                )
            )
            file
        }
    }

    fun parseFileWithSheets(
        bytes: ByteArray,
        fileName: String,
        mode: AttendanceUploadMode
    ): AttendanceFileParseResult {
        if (bytes.isEmpty()) {
            return AttendanceFileParseResult(emptyList(), 0, emptyList(), errorHint = "Selected file is empty.")
        }

        val isLegacyXls = bytes.size >= 8 &&
            bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte() &&
            bytes[2] == 0x11.toByte() && bytes[3] == 0xE0.toByte()
        if (isLegacyXls) {
            return AttendanceFileParseResult(
                emptyList(), 0, emptyList(),
                errorHint = "Older .xls format detected. Please re-save as .xlsx or .csv in Excel/Google Sheets, or paste rows below."
            )
        }

        val isZip = bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
        val sheets: List<ParsedSheetOption> = if (
            isZip || fileName.endsWith(".xlsx", ignoreCase = true) || fileName.endsWith(".xlsm", ignoreCase = true)
        ) {
            runCatching { XlsxEngine.readAllSheetsFromXlsx(ByteArrayInputStream(bytes)) }.getOrElse { err ->
                return AttendanceFileParseResult(
                    emptyList(), 0, emptyList(),
                    errorHint = "Could not open Excel file (${err.message ?: "invalid .xlsx"}). Try re-saving as .xlsx or .csv."
                )
            }
        } else {
            val text = bytes.toString(Charsets.UTF_8).trimStart('\uFEFF')
            val rows = XlsxEngine.parseCsvRows(text)
            if (rows.isEmpty()) emptyList() else listOf(ParsedSheetOption(fileName.ifBlank { "CSV" }, rows))
        }

        if (sheets.isEmpty()) {
            return AttendanceFileParseResult(emptyList(), 0, emptyList(), errorHint = "No worksheets with data found.")
        }

        var bestIdx = 0
        var bestRows: List<ParsedAttendanceRow> = emptyList()
        var bestHeaders: List<String> = emptyList()
        var bestAmbiguous = false
        for (i in sheets.indices) {
            val (rows, headers, ambiguous) = mapRawRows(sheets[i].rows, mode)
            if (i == 0) bestHeaders = headers
            if (rows.isNotEmpty()) {
                bestIdx = i
                bestRows = rows
                bestHeaders = headers
                bestAmbiguous = ambiguous
                break
            }
        }

        val hint = if (bestRows.isEmpty()) {
            buildMissingColumnHint(mode, bestHeaders)
        } else null

        return AttendanceFileParseResult(
            sheets = sheets,
            selectedSheetIndex = bestIdx,
            parsedRows = bestRows,
            detectedHeaders = bestHeaders,
            hasAmbiguousOtColumn = bestAmbiguous,
            errorHint = hint
        )
    }

    fun parseSheetOption(
        option: ParsedSheetOption,
        mode: AttendanceUploadMode
    ): Triple<List<ParsedAttendanceRow>, Boolean, String?> {
        val (rows, headers, ambiguous) = mapRawRows(option.rows, mode)
        val hint = if (rows.isEmpty()) buildMissingColumnHint(mode, headers, option.name) else null
        return Triple(rows, ambiguous, hint)
    }

    fun parseText(
        rawText: String,
        mode: AttendanceUploadMode
    ): Triple<List<ParsedAttendanceRow>, Boolean, String?> {
        val cleaned = rawText.trimStart('\uFEFF')
        val rawRows = XlsxEngine.parseCsvRows(cleaned)
        if (rawRows.isEmpty()) {
            val sample = if (mode == AttendanceUploadMode.MANDAYS) {
                "Paste rows copied from Excel or Sheets (with header: Employee Name, Mandays)."
            } else {
                "Paste rows copied from Excel or Sheets (with header: Employee Name, OT Days)."
            }
            return Triple(emptyList(), false, sample)
        }
        val (rows, headers, ambiguous) = mapRawRows(rawRows, mode)
        val hint = if (rows.isEmpty()) buildMissingColumnHint(mode, headers) else null
        return Triple(rows, ambiguous, hint)
    }

    fun resolveOtPair(
        row: ParsedAttendanceRow,
        hoursPerDay: Double,
        treatAmbiguousAsHours: Boolean
    ): Pair<Double, Double>? {
        val safeHpd = hoursPerDay.coerceIn(1.0, 24.0)
        return when {
            row.otDays != null && row.otHours != null -> {
                round3(row.otDays.coerceIn(0.0, 31.0)) to round2(row.otHours.coerceIn(0.0, 500.0))
            }
            row.otDays != null -> {
                val days = row.otDays.coerceIn(0.0, 31.0)
                round3(days) to round2((days * safeHpd).coerceIn(0.0, 500.0))
            }
            row.otHours != null -> {
                val hrs = row.otHours.coerceIn(0.0, 500.0)
                round3((hrs / safeHpd).coerceIn(0.0, 31.0)) to round2(hrs)
            }
            row.ambiguousOtValue != null -> {
                if (treatAmbiguousAsHours) {
                    val hrs = row.ambiguousOtValue.coerceIn(0.0, 500.0)
                    round3((hrs / safeHpd).coerceIn(0.0, 31.0)) to round2(hrs)
                } else {
                    val days = row.ambiguousOtValue.coerceIn(0.0, 31.0)
                    round3(days) to round2((days * safeHpd).coerceIn(0.0, 500.0))
                }
            }
            else -> null
        }
    }

    private data class MappedResult(
        val rows: List<ParsedAttendanceRow>,
        val headers: List<String>,
        val hasAmbiguousOtColumn: Boolean
    )

    private fun mapRawRows(rawRows: List<List<String>>, mode: AttendanceUploadMode): MappedResult {
        if (rawRows.isEmpty()) return MappedResult(emptyList(), emptyList(), false)

        val scanLimit = minOf(rawRows.size, 20)
        var headerIdx = -1
        var bestScore = -1
        for (i in 0 until scanLimit) {
            val row = rawRows[i]
            var score = 0
            if (row.any { containsAny(it, "employee name", "worker name", "member name", "ip name", "full name", "emp name", "name") }) score += 3
            if (row.any { containsAny(it, "emp code", "employee code", "emp id", "code", "uan", "esi", "esic") }) score += 1
            if (mode == AttendanceUploadMode.MANDAYS) {
                if (row.any { isMandaysHeader(it.trim().lowercase(Locale.US)) }) score += 4
                if (row.any { isWorkingDaysHeader(it.trim().lowercase(Locale.US)) }) score += 1
            } else {
                if (row.any { isOtDaysHeader(it.trim().lowercase(Locale.US)) }) score += 4
                if (row.any { isOtHoursHeader(it.trim().lowercase(Locale.US)) }) score += 4
                if (row.any { isAmbiguousOtHeader(it.trim().lowercase(Locale.US)) }) score += 3
            }
            if (score > bestScore) {
                bestScore = score
                headerIdx = i
            }
        }

        if (headerIdx < 0 || bestScore < 3) {
            val firstNonEmpty = rawRows.firstOrNull { r -> r.any { it.isNotBlank() } }.orEmpty()
            return MappedResult(emptyList(), firstNonEmpty, false)
        }

        val rawHeaders = rawRows[headerIdx]
        val headers = rawHeaders.map { it.trim().lowercase(Locale.US) }
        fun findCol(predicate: (String) -> Boolean): Int = headers.indexOfFirst(predicate)

        val codeCol = findCol { h ->
            h == "id" || h.contains("emp code") || h.contains("employee code") || h.contains("emp id") || h.endsWith(" code") || h == "code"
        }
        val nameCol = findCol { h ->
            h.contains("employee name") || h.contains("worker name") || h.contains("member name") ||
                h.contains("ip name") || h.contains("full name") || h == "name" || h.contains("emp name")
        }
        val siteCol = findCol { h ->
            h.contains("site") || h.contains("company") || h.contains("location") || h.contains("plant")
        }
        val uanCol = findCol { h -> h.contains("uan") }
        val esiCol = findCol { h ->
            h.contains("esic") || h.contains("esi no") || h.contains("esi num") || h == "esi" ||
                h.contains("ip number") || h.contains("ip no") || Regex("\\besi\\b").containsMatchIn(h)
        }

        val workingDaysCol = if (mode == AttendanceUploadMode.MANDAYS) findCol { isWorkingDaysHeader(it) } else -1
        val mandaysCol = if (mode == AttendanceUploadMode.MANDAYS) findCol { isMandaysHeader(it) } else -1

        val otDaysCol = if (mode == AttendanceUploadMode.OT_DAYS) findCol { isOtDaysHeader(it) } else -1
        val otHoursCol = if (mode == AttendanceUploadMode.OT_DAYS) findCol { isOtHoursHeader(it) } else -1
        val ambiguousOtCol = if (mode == AttendanceUploadMode.OT_DAYS && otDaysCol < 0 && otHoursCol < 0) {
            findCol { isAmbiguousOtHeader(it) }
        } else -1

        if (nameCol < 0 && codeCol < 0 && uanCol < 0) {
            return MappedResult(emptyList(), rawHeaders, false)
        }
        if (mode == AttendanceUploadMode.MANDAYS && mandaysCol < 0) {
            return MappedResult(emptyList(), rawHeaders, false)
        }
        if (mode == AttendanceUploadMode.OT_DAYS && otDaysCol < 0 && otHoursCol < 0 && ambiguousOtCol < 0) {
            return MappedResult(emptyList(), rawHeaders, false)
        }

        val parsed = rawRows.drop(headerIdx + 1).mapIndexedNotNull { idx, row ->
            fun cell(c: Int): String = if (c in row.indices) row[c].trim() else ""
            val empCode = cell(codeCol)
            val fullName = cell(nameCol)
            val uan = cell(uanCol).filter { it.isDigit() }
            val esi = cell(esiCol).filter { it.isDigit() }.ifBlank { cell(esiCol) }
            if (empCode.isBlank() && fullName.isBlank() && uan.isBlank()) return@mapIndexedNotNull null
            val normLower = fullName.lowercase(Locale.US)
            if (normLower.startsWith("total") || normLower.startsWith("grand total") || normLower == "employee name") {
                return@mapIndexedNotNull null
            }

            val mandays = if (mandaysCol >= 0) parseNum(cell(mandaysCol))?.coerceIn(0.0, 31.0) else null
            val workingDays = if (workingDaysCol >= 0) parseNum(cell(workingDaysCol))?.coerceIn(0.0, 31.0) else null
            val otDays = if (otDaysCol >= 0) parseNum(cell(otDaysCol))?.coerceIn(0.0, 31.0) else null
            val otHours = if (otHoursCol >= 0) parseNum(cell(otHoursCol))?.coerceIn(0.0, 500.0) else null
            val ambiguousOt = if (ambiguousOtCol >= 0) parseNum(cell(ambiguousOtCol))?.coerceAtLeast(0.0) else null

            val hasValue = if (mode == AttendanceUploadMode.MANDAYS) {
                mandays != null || workingDays != null
            } else {
                otDays != null || otHours != null || ambiguousOt != null
            }
            if (!hasValue) return@mapIndexedNotNull null

            ParsedAttendanceRow(
                rowKey = "${idx}_${empCode}_${uan}_$fullName",
                empCode = empCode,
                fullName = fullName,
                siteLocation = cell(siteCol),
                uanNumber = uan,
                esiNumber = esi,
                mandays = mandays,
                workingDays = workingDays,
                otDays = otDays,
                otHours = otHours,
                ambiguousOtValue = ambiguousOt
            )
        }

        return MappedResult(parsed, rawHeaders, hasAmbiguousOtColumn = ambiguousOtCol >= 0)
    }

    private fun isWorkingDaysHeader(h: String): Boolean {
        if (h.contains("ot") || h.contains("overtime") || h.contains("present") || h.contains("manday") || h.contains("man day") || h.contains("man-day")) return false
        return h.contains("working day") || h.contains("total day") || h.contains("month day") || h == "wd" || h.contains("w.days")
    }

    private fun isMandaysHeader(h: String): Boolean {
        val isOt = h.contains("ot") || h.contains("overtime") || h.contains("rate") || h.contains("wage") || h.contains("pay") || h.contains("amt") || h.contains("amount")
        val isWorking = isWorkingDaysHeader(h)
        if (isOt || isWorking) return false
        return h.contains("manday") || h.contains("man day") || h.contains("man-day") || h.contains("mandy") ||
            h.contains("present") || h == "p. days" || h == "p days" || h == "p.days" || h == "pday" || h == "pdays" ||
            h.contains("days worked") || h.contains("worked days") || h.contains("payable days") ||
            h.contains("paid days") || h.contains("duty days") || h.contains("attendance") || h.contains("att days") ||
            h == "days" || h == "man_days" || h == "mandys" || h == "md"
    }

    private fun isOtDaysHeader(h: String): Boolean {
        val isMoney = h.contains("rate") || h.contains("pay") || h.contains("amt") || h.contains("amount") || h.contains("wage") || h.contains("/hr") || h.contains("/hour")
        val isId = h.contains("code") || h.contains("id") || h.contains("date")
        if (isMoney || isId) return false
        return (h.contains("ot") || h.contains("o.t") || h.contains("overtime") || h.contains("over time") || h.contains("extra")) &&
            (h.contains("day") || h.contains("shift") || h.contains("(d)") || Regex("\\bdays?\\b").containsMatchIn(h)) &&
            !(h.contains("hr") || h.contains("hour") || h.contains("hrs"))
    }

    private fun isOtHoursHeader(h: String): Boolean {
        val isMoney = h.contains("rate") || h.contains("pay") || h.contains("amt") || h.contains("amount") || h.contains("wage") || h.contains("/hr") || h.contains("/hour") || h.contains("per hour")
        if (isMoney) return false
        return (h.contains("ot") || h.contains("o.t") || h.contains("overtime") || h.contains("over time") || h.contains("extra")) &&
            (h.contains("hr") || h.contains("hour") || h.contains("hrs"))
    }

    private fun isAmbiguousOtHeader(h: String): Boolean {
        val isMoney = h.contains("rate") || h.contains("pay") || h.contains("amt") || h.contains("amount") || h.contains("wage") || h.contains("/hr") || h.contains("/hour") || h.contains("per hour")
        if (isMoney) return false
        return h == "ot" || h == "o.t" || h == "o.t." || h == "overtime" || h == "over time" || h == "total ot" || h == "ot qty" || h == "ot count" || h == "o/t"
    }

    private fun buildMissingColumnHint(
        mode: AttendanceUploadMode,
        headers: List<String>,
        sheetName: String? = null
    ): String {
        val hPreview = headers.filter { it.isNotBlank() }.take(6).joinToString(", ")
        val where = if (!sheetName.isNullOrBlank()) " in \"$sheetName\"" else ""
        val expected = if (mode == AttendanceUploadMode.MANDAYS) {
            "Employee Name and Mandays / Present Days"
        } else {
            "Employee Name and OT Days (or OT Hours)"
        }
        return if (hPreview.isNotBlank()) {
            "Could not find $expected columns$where. Found headers: $hPreview."
        } else {
            "No valid rows found$where. Include $expected columns, or export the firm template above."
        }
    }

    private fun containsAny(cell: String, vararg keywords: String): Boolean {
        val low = cell.trim().lowercase(Locale.US)
        if (low.isEmpty()) return false
        return keywords.any { kw -> low.contains(kw) }
    }

    private fun parseNum(raw: String): Double? {
        val cleaned = raw
            .replace(",", "")
            .replace("days", "", ignoreCase = true)
            .replace("day", "", ignoreCase = true)
            .replace("hrs", "", ignoreCase = true)
            .replace("hr", "", ignoreCase = true)
            .trim()
        if (cleaned.isEmpty() || cleaned == "-" || cleaned.equals("N/A", ignoreCase = true)) return null
        return cleaned.toDoubleOrNull()
    }

    private fun round2(v: Double): Double = (v * 100.0).roundToLong() / 100.0
    private fun round3(v: Double): Double = (v * 1000.0).roundToLong() / 1000.0
}
