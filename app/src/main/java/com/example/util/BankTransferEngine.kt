package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.model.BusinessProfile
import com.example.data.model.Employee
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySheetType
import com.example.data.model.SalarySlip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import kotlin.math.roundToLong

enum class BankExportFormat(
    val label: String,
    val shortLabel: String,
    val extension: String,
    val mimeType: String
) {
    UNIVERSAL_XLSX(
        label = "Universal Excel (.xlsx)",
        shortLabel = "Excel",
        extension = "xlsx",
        mimeType = XlsxEngine.MIME_XLSX
    ),
    UNIVERSAL_CSV(
        label = "Universal CSV",
        shortLabel = "CSV",
        extension = "csv",
        mimeType = "text/csv"
    ),
    HDFC_NEFT(
        label = "HDFC Bank NEFT",
        shortLabel = "HDFC",
        extension = "csv",
        mimeType = "text/csv"
    ),
    ICICI_NEFT(
        label = "ICICI Bank NEFT",
        shortLabel = "ICICI",
        extension = "csv",
        mimeType = "text/csv"
    ),
    SBI_NEFT(
        label = "SBI Bulk NEFT",
        shortLabel = "SBI",
        extension = "csv",
        mimeType = "text/csv"
    )
}

data class BankPayoutRow(
    val slip: SalarySlip,
    val employee: Employee?,
    val beneficiaryName: String,
    val bankName: String,
    val accountNumber: String,
    val ifscCode: String,
    val mobileNumber: String,
    val amount: Double,
    val narration: String,
    val issueReason: String?
) {
    val isReady: Boolean get() = issueReason == null
}

data class ParsedBankRow(
    val rowKey: String,
    val empCode: String,
    val fullName: String,
    val siteLocation: String,
    val uanNumber: String,
    val esiNumber: String,
    val bankName: String,
    val accountNumber: String,
    val ifscCode: String,
    val mobileNumber: String,
    val panNumber: String,
    val aadhaarNumber: String,
    val selected: Boolean = true
) {
    val isIfscValid: Boolean
        get() = ifscCode.isBlank() || BankTransferEngine.isValidIfsc(ifscCode)
}

data class BankFileParseResult(
    val sheets: List<ParsedSheetOption>,
    val selectedSheetIndex: Int,
    val parsedRows: List<ParsedBankRow>,
    val errorHint: String? = null
)

data class BankImportResult(
    val updatedCount: Int,
    val skippedNoChangeCount: Int,
    val unmatchedCount: Int
)

object BankTransferEngine {

    private val IFSC_REGEX = Regex("^[A-Z]{4}0[A-Z0-9]{6}$")

    fun cleanAccountNumber(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        // Handle Excel numeric formatting like "123456789012.0" or scientific notation "1.23456789012E11"
        val expanded = if (trimmed.contains("E", ignoreCase = true) && trimmed.toDoubleOrNull() != null) {
            try {
                java.math.BigDecimal(trimmed).toPlainString().substringBefore('.')
            } catch (_: Exception) {
                trimmed
            }
        } else if (trimmed.endsWith(".0") && trimmed.dropLast(2).all { it.isDigit() }) {
            trimmed.dropLast(2)
        } else {
            trimmed
        }
        return expanded.filter { it.isDigit() }
    }

    fun cleanIfsc(raw: String): String =
        raw.trim().uppercase(Locale.US).filter { it.isLetterOrDigit() }.take(11)

    fun isValidIfsc(raw: String): Boolean =
        IFSC_REGEX.matches(cleanIfsc(raw))

    fun validateForPayout(accountNumber: String, ifscCode: String, amount: Double): String? {
        val acc = cleanAccountNumber(accountNumber)
        val ifsc = cleanIfsc(ifscCode)
        return when {
            amount <= 0.0 -> "Net pay is ₹0"
            acc.isBlank() -> "Missing account no."
            acc.length < 6 -> "Account no. too short"
            ifsc.isBlank() -> "Missing IFSC"
            !IFSC_REGEX.matches(ifsc) -> "Invalid IFSC (11 chars)"
            else -> null
        }
    }

    fun buildPayoutRows(
        slips: List<SalarySlip>,
        employeesById: Map<String, Employee>,
        firmCode: String
    ): List<BankPayoutRow> = slips.map { slip ->
        val emp = employeesById[slip.employeeId]
        val bankName = emp?.bankName.orEmpty().trim()
        val acc = cleanAccountNumber(emp?.bankAccountNumber.orEmpty())
        val ifsc = cleanIfsc(emp?.ifscCode.orEmpty())
        val mobile = emp?.mobileNumber?.ifBlank { slip.employeeMobile }.orEmpty()
        val narration = listOf(firmCode.ifBlank { "SAL" }, slip.monthYear, slip.empCode.ifBlank { slip.employeeName.take(8) })
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .take(30)
        val issue = validateForPayout(acc, ifsc, slip.netPay)
        BankPayoutRow(
            slip = slip,
            employee = emp,
            beneficiaryName = (emp?.fullName ?: slip.employeeName).trim(),
            bankName = bankName,
            accountNumber = acc,
            ifscCode = ifsc,
            mobileNumber = mobile,
            amount = slip.netPay.coerceAtLeast(0.0),
            narration = narration,
            issueReason = issue
        )
    }

    suspend fun exportBankTemplateXlsx(
        context: Context,
        firmLabel: String,
        employees: List<Employee>
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val sorted = employees.sortedWith(
                compareBy(
                    { it.siteLocation.ifBlank { "ZZZ_Unassigned" }.lowercase(Locale.US) },
                    { it.fullName.lowercase(Locale.US) }
                )
            )
            val rows = mutableListOf<SheetRowData>()
            rows.add(
                SheetRowData(
                    cells = listOf(CellVal.Text("$firmLabel — BANK DETAILS IMPORT TEMPLATE")),
                    styleIndex = XlsxEngine.STYLE_TITLE
                )
            )
            rows.add(
                SheetRowData(
                    cells = listOf(CellVal.Text("Fill Bank Name, Account Number (text format to preserve leading zeros), and 11-char IFSC Code. Optional: Mobile, PAN, Aadhaar. Re-import in CrewBook → More → Bank NEFT Payout.")),
                    styleIndex = XlsxEngine.STYLE_NORMAL
                )
            )
            rows.add(
                SheetRowData(
                    cells = listOf(
                        "Emp Code",
                        "Employee Name",
                        "Site / Company",
                        "UAN Number",
                        "ESI Number",
                        "Bank Name",
                        "Account Number",
                        "IFSC Code",
                        "Mobile",
                        "PAN Number",
                        "Aadhaar Number"
                    ).map { CellVal.Text(it) },
                    styleIndex = XlsxEngine.STYLE_HEADER
                )
            )
            sorted.forEach { emp ->
                rows.add(
                    SheetRowData(
                        cells = listOf(
                            CellVal.Text(emp.empCode),
                            CellVal.Text(emp.fullName),
                            CellVal.Text(emp.siteLocation),
                            CellVal.Text(emp.uanNumber),
                            CellVal.Text(emp.esiNumber),
                            CellVal.Text(emp.bankName),
                            CellVal.Text(emp.bankAccountNumber),
                            CellVal.Text(emp.ifscCode),
                            CellVal.Text(emp.mobileNumber),
                            CellVal.Text(emp.panNumber),
                            CellVal.Text(emp.aadhaarNumber)
                        ),
                        styleIndex = XlsxEngine.STYLE_NORMAL
                    )
                )
            }
            val dir = File(context.cacheDir, "salary_slips").apply { mkdirs() }
            val slug = firmLabel.replace(Regex("[^a-zA-Z0-9]+"), "_").trim('_').ifEmpty { "AllFirms" }
            val file = File(dir, "BankDetails_Template_${slug}.xlsx")
            XlsxEngine.writeWorkbook(
                file = file,
                sheets = listOf(
                    WorkbookSheet(
                        name = "Bank Details",
                        rows = rows,
                        columnWidths = listOf(12.0, 26.0, 16.0, 16.0, 15.0, 22.0, 22.0, 15.0, 14.0, 14.0, 18.0)
                    )
                )
            )
            file
        }
    }

    suspend fun exportPayoutFile(
        context: Context,
        firm: BusinessProfile,
        monthYear: String,
        sheetType: SalarySheetType,
        format: BankExportFormat,
        rows: List<BankPayoutRow>
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "salary_slips").apply { mkdirs() }
            val firmSlug = (firm.shortCode.ifBlank { firm.companyName }).replace(Regex("[^a-zA-Z0-9]+"), "_")
            val fileName = "NEFT_${firmSlug}_${sheetType.fileTag}_${format.shortLabel}_${monthYear}.${format.extension}"
            val file = File(dir, fileName)
            val todaySlash = PayrollFormatters.todayIso().split("-").let {
                if (it.size == 3) "${it[2]}/${it[1]}/${it[0]}" else PayrollFormatters.todayIso()
            }

            if (format == BankExportFormat.UNIVERSAL_XLSX) {
                val sheetRows = mutableListOf<SheetRowData>()
                sheetRows.add(
                    SheetRowData(
                        cells = listOf(CellVal.Text("${firm.companyName} — BULK SALARY NEFT PAYOUT (${PayrollFormatters.monthLabelFromKey(monthYear)} • ${sheetType.shortLabel})")),
                        styleIndex = XlsxEngine.STYLE_TITLE
                    )
                )
                sheetRows.add(
                    SheetRowData(
                        cells = listOf(
                            "Sr", "Emp Code", "Beneficiary Name", "Site", "Bank Name",
                            "Account Number", "IFSC Code", "Net Payable (INR)", "Narration", "Mobile"
                        ).map { CellVal.Text(it) },
                        styleIndex = XlsxEngine.STYLE_HEADER
                    )
                )
                rows.forEachIndexed { idx, r ->
                    sheetRows.add(
                        SheetRowData(
                            cells = listOf(
                                CellVal.Num((idx + 1).toDouble()),
                                CellVal.Text(r.slip.empCode),
                                CellVal.Text(r.beneficiaryName),
                                CellVal.Text(r.slip.siteLocation),
                                CellVal.Text(r.bankName),
                                CellVal.Text(r.accountNumber),
                                CellVal.Text(r.ifscCode),
                                CellVal.Num(r.amount.roundToLong().toDouble()),
                                CellVal.Text(r.narration),
                                CellVal.Text(r.mobileNumber)
                            ),
                            styleIndex = XlsxEngine.STYLE_NORMAL
                        )
                    )
                }
                val totalAmt = rows.sumOf { it.amount.roundToLong() }.toDouble()
                sheetRows.add(
                    SheetRowData(
                        cells = listOf(
                            CellVal.Text(""), CellVal.Text(""), CellVal.Text("TOTAL (${rows.size})"),
                            CellVal.Text(""), CellVal.Text(""), CellVal.Text(""), CellVal.Text(""),
                            CellVal.Num(totalAmt), CellVal.Text(""), CellVal.Text("")
                        ),
                        styleIndex = XlsxEngine.STYLE_TOTAL
                    )
                )
                XlsxEngine.writeWorkbook(
                    file = file,
                    sheets = listOf(
                        WorkbookSheet(
                            name = "NEFT $monthYear",
                            rows = sheetRows,
                            columnWidths = listOf(6.0, 12.0, 26.0, 14.0, 20.0, 22.0, 15.0, 16.0, 24.0, 14.0)
                        )
                    )
                )
            } else {
                val csvText = buildString {
                    when (format) {
                        BankExportFormat.UNIVERSAL_CSV -> {
                            appendLine("Sr,Emp Code,Beneficiary Name,Site,Bank Name,Account Number,IFSC Code,Net Payable,Narration,Mobile")
                            rows.forEachIndexed { idx, r ->
                                appendLine(
                                    listOf(
                                        (idx + 1).toString(),
                                        r.slip.empCode,
                                        r.beneficiaryName,
                                        r.slip.siteLocation,
                                        r.bankName,
                                        r.accountNumber,
                                        r.ifscCode,
                                        r.amount.roundToLong().toString(),
                                        r.narration,
                                        r.mobileNumber
                                    ).joinToString(",") { escCsv(it) }
                                )
                            }
                        }
                        BankExportFormat.HDFC_NEFT -> {
                            appendLine("Transaction Type,Beneficiary Code,Beneficiary Account Number,Instrument Amount,Beneficiary Name,Drawee Location,Print Location,Bene Address 1,Bene Address 2,Instruction Ref No,Customer Ref No,Payment Details 1,Value Date,IFSC Code,Beneficiary Bank Name,Beneficiary Email")
                            rows.forEachIndexed { idx, r ->
                                appendLine(
                                    listOf(
                                        "N",
                                        r.slip.empCode.ifBlank { "EMP${idx + 1}" },
                                        r.accountNumber,
                                        r.amount.roundToLong().toString(),
                                        r.beneficiaryName,
                                        "", "", "", "",
                                        "${firm.shortCode.ifBlank { "CB" }}$monthYear${idx + 1}",
                                        r.narration,
                                        r.narration,
                                        todaySlash,
                                        r.ifscCode,
                                        r.bankName,
                                        ""
                                    ).joinToString(",") { escCsv(it) }
                                )
                            }
                        }
                        BankExportFormat.ICICI_NEFT -> {
                            appendLine("Payment Mode,Account Number,Amount,Beneficiary Name,Beneficiary Account Number,IFSC Code,Value Date,Narration,Beneficiary Mobile")
                            rows.forEach { r ->
                                appendLine(
                                    listOf(
                                        "NEFT",
                                        "",
                                        r.amount.roundToLong().toString(),
                                        r.beneficiaryName,
                                        r.accountNumber,
                                        r.ifscCode,
                                        todaySlash,
                                        r.narration,
                                        r.mobileNumber
                                    ).joinToString(",") { escCsv(it) }
                                )
                            }
                        }
                        BankExportFormat.SBI_NEFT -> {
                            appendLine("Beneficiary Name,Beneficiary Account No,IFSC Code,Amount,Payment Type,Value Date,Narration,Mobile")
                            rows.forEach { r ->
                                appendLine(
                                    listOf(
                                        r.beneficiaryName,
                                        r.accountNumber,
                                        r.ifscCode,
                                        r.amount.roundToLong().toString(),
                                        "NEFT",
                                        todaySlash,
                                        r.narration,
                                        r.mobileNumber
                                    ).joinToString(",") { escCsv(it) }
                                )
                            }
                        }
                        BankExportFormat.UNIVERSAL_XLSX -> Unit
                    }
                }
                file.writeText(csvText, Charsets.UTF_8)
            }
            file
        }
    }

    fun shareExportedFile(context: Context, file: File, mimeType: String, subject: String) {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Bank Payout File"))
    }

    fun parseBankFileWithSheets(bytes: ByteArray, fileName: String): BankFileParseResult {
        if (bytes.isEmpty()) {
            return BankFileParseResult(emptyList(), 0, emptyList(), "Selected file is empty.")
        }
        val isLegacyXls = bytes.size >= 8 &&
            bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte() &&
            bytes[2] == 0x11.toByte() && bytes[3] == 0xE0.toByte()
        if (isLegacyXls) {
            return BankFileParseResult(
                emptyList(), 0, emptyList(),
                "Older .xls format detected. Please re-save as .xlsx or .csv in Excel/Google Sheets, or paste rows below."
            )
        }

        val isZip = bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
        val sheets: List<ParsedSheetOption> = if (isZip || fileName.endsWith(".xlsx", true) || fileName.endsWith(".xlsm", true)) {
            runCatching { XlsxEngine.readAllSheetsFromXlsx(ByteArrayInputStream(bytes)) }.getOrElse { err ->
                return BankFileParseResult(
                    emptyList(), 0, emptyList(),
                    "Could not open Excel file (${err.message ?: "invalid .xlsx"})."
                )
            }
        } else {
            val text = bytes.toString(Charsets.UTF_8).trimStart('\uFEFF')
            val rows = XlsxEngine.parseCsvRows(text)
            if (rows.isEmpty()) emptyList() else listOf(ParsedSheetOption(fileName.ifBlank { "CSV" }, rows))
        }

        if (sheets.isEmpty()) {
            return BankFileParseResult(emptyList(), 0, emptyList(), "No worksheets with data found.")
        }

        var bestIdx = 0
        var bestRows: List<ParsedBankRow> = emptyList()
        var bestHeaders: List<String> = emptyList()
        for (i in sheets.indices) {
            val (rows, headers) = mapRawRowsToBankRows(sheets[i].rows)
            if (i == 0) bestHeaders = headers
            if (rows.isNotEmpty()) {
                bestIdx = i
                bestRows = rows
                bestHeaders = headers
                break
            }
        }

        val hint = if (bestRows.isEmpty()) {
            val hPreview = bestHeaders.filter { it.isNotBlank() }.take(6).joinToString(", ")
            if (hPreview.isNotBlank()) {
                "Could not detect Bank Account / IFSC / Name columns. Found: $hPreview."
            } else {
                "No valid bank rows found. Include columns like Employee Name, Bank Name, Account Number, and IFSC Code."
            }
        } else null

        return BankFileParseResult(sheets, bestIdx, bestRows, hint)
    }

    fun parseBankSheetOption(option: ParsedSheetOption): Pair<List<ParsedBankRow>, String?> {
        val (rows, headers) = mapRawRowsToBankRows(option.rows)
        val hint = if (rows.isEmpty()) {
            val hPreview = headers.filter { it.isNotBlank() }.take(6).joinToString(", ")
            if (hPreview.isNotBlank()) "No bank rows detected in \"${option.name}\". Headers: $hPreview."
            else "No valid data rows found in \"${option.name}\"."
        } else null
        return rows to hint
    }

    fun parseBankText(rawText: String): Pair<List<ParsedBankRow>, String?> {
        val cleaned = rawText.trimStart('\uFEFF')
        val rawRows = XlsxEngine.parseCsvRows(cleaned)
        if (rawRows.isEmpty()) return emptyList<ParsedBankRow>() to "Paste rows copied from Excel or Google Sheets (with header row)."
        val (rows, headers) = mapRawRowsToBankRows(rawRows)
        val hint = if (rows.isEmpty()) {
            val hPreview = headers.filter { it.isNotBlank() }.take(6).joinToString(", ")
            "Could not detect Name / Account / IFSC columns. Detected: $hPreview."
        } else null
        return rows to hint
    }

    private fun mapRawRowsToBankRows(rawRows: List<List<String>>): Pair<List<ParsedBankRow>, List<String>> {
        if (rawRows.isEmpty()) return emptyList<ParsedBankRow>() to emptyList()
        val scanLimit = minOf(rawRows.size, 20)
        var headerIdx = -1
        var bestScore = -1
        for (i in 0 until scanLimit) {
            val row = rawRows[i]
            var score = 0
            if (row.any { h -> containsAny(h, "employee name", "worker name", "member name", "beneficiary", "full name", "name") }) score += 2
            if (row.any { h -> containsAny(h, "account", "a/c", "ac no", "acc no", "acct") }) score += 3
            if (row.any { h -> containsAny(h, "ifsc", "ifs code") }) score += 3
            if (row.any { h -> containsAny(h, "bank name", "bank") }) score += 1
            if (row.any { h -> containsAny(h, "emp code", "uan", "esi") }) score += 1
            if (score > bestScore) {
                bestScore = score
                headerIdx = i
            }
        }
        if (headerIdx < 0 || bestScore < 3) {
            val firstNonEmpty = rawRows.firstOrNull { r -> r.any { it.isNotBlank() } }.orEmpty()
            return emptyList<ParsedBankRow>() to firstNonEmpty
        }

        val rawHeaders = rawRows[headerIdx]
        val headers = rawHeaders.map { it.trim().lowercase(Locale.US) }
        fun findCol(predicate: (String) -> Boolean): Int = headers.indexOfFirst(predicate)

        val codeCol = findCol { h ->
            h == "id" || h.contains("emp code") || h.contains("employee code") || h.contains("emp id") || h.endsWith(" code") || h == "code"
        }
        val nameCol = findCol { h ->
            h.contains("employee name") || h.contains("worker name") || h.contains("member name") ||
                h.contains("beneficiary name") || h.contains("account holder") || h.contains("full name") ||
                h == "name" || h.contains("emp name") || h.contains("ip name")
        }
        val siteCol = findCol { h -> h.contains("site") || h.contains("company") || h.contains("location") || h.contains("plant") }
        val uanCol = findCol { h -> h.contains("uan") }
        val esiCol = findCol { h ->
            h.contains("esic") || h.contains("esi no") || h.contains("esi num") || h == "esi" ||
                h.contains("ip number") || h.contains("ip no") || Regex("\\besi\\b").containsMatchIn(h)
        }
        val accountCol = findCol { h ->
            h.contains("account") || h.contains("a/c") || h.contains("ac no") || h.contains("acc no") || h.contains("acct")
        }
        val ifscCol = findCol { h -> h.contains("ifsc") || h.contains("ifs code") }
        val bankCol = findCol { h ->
            h.contains("bank name") || (h.contains("bank") && !h.contains("account") && !h.contains("a/c") && !h.contains("ifsc") && !h.contains("passbook"))
        }
        val mobileCol = findCol { h -> h.contains("mobile") || h.contains("phone") || h.contains("contact") }
        val panCol = findCol { h -> h.contains("pan") }
        val aadhaarCol = findCol { h -> h.contains("aadhaar") || h.contains("aadhar") || h.contains("uid") }

        if (nameCol < 0 && codeCol < 0 && uanCol < 0) {
            return emptyList<ParsedBankRow>() to rawHeaders
        }
        if (accountCol < 0 && ifscCol < 0 && bankCol < 0) {
            return emptyList<ParsedBankRow>() to rawHeaders
        }

        val parsed = rawRows.drop(headerIdx + 1).mapIndexedNotNull { idx, row ->
            fun cell(c: Int): String = if (c in row.indices) row[c].trim() else ""
            val empCode = cell(codeCol)
            val fullName = cell(nameCol)
            val uan = cell(uanCol).filter { it.isDigit() }
            val esi = cell(esiCol).filter { it.isDigit() }.ifBlank { cell(esiCol) }
            if (empCode.isBlank() && fullName.isBlank() && uan.isBlank()) return@mapIndexedNotNull null
            val normLower = fullName.lowercase(Locale.US)
            if (normLower.startsWith("total") || normLower == "employee name") return@mapIndexedNotNull null

            val bankName = cell(bankCol)
            val accountNo = cleanAccountNumber(cell(accountCol))
            val ifsc = cleanIfsc(cell(ifscCol))
            val mobile = cell(mobileCol).filter { it.isDigit() }.takeLast(10)
            val pan = cell(panCol).uppercase(Locale.US).filter { it.isLetterOrDigit() }.take(10)
            val aadhaar = cell(aadhaarCol).filter { it.isDigit() }.take(12)

            if (bankName.isBlank() && accountNo.isBlank() && ifsc.isBlank() && mobile.isBlank() && pan.isBlank() && aadhaar.isBlank()) {
                return@mapIndexedNotNull null
            }

            ParsedBankRow(
                rowKey = "${idx}_${empCode}_${uan}_${fullName}_$accountNo",
                empCode = empCode,
                fullName = fullName,
                siteLocation = cell(siteCol),
                uanNumber = uan,
                esiNumber = esi,
                bankName = bankName,
                accountNumber = accountNo,
                ifscCode = ifsc,
                mobileNumber = mobile,
                panNumber = pan,
                aadhaarNumber = aadhaar
            )
        }
        return parsed to rawHeaders
    }

    private fun containsAny(cell: String, vararg keywords: String): Boolean {
        val low = cell.trim().lowercase(Locale.US)
        if (low.isEmpty()) return false
        return keywords.any { kw -> low.contains(kw) }
    }

    private fun escCsv(value: String): String {
        return if (value.contains(',') || value.contains('"') || value.contains('\n')) {
            "\"${value.replace("\"", "\"\"")}\""
        } else value
    }
}
