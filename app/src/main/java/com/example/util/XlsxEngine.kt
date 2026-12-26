package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import androidx.core.content.FileProvider
import com.example.data.model.BusinessProfile
import com.example.data.model.Employee
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySheetType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

sealed class CellVal {
    data class Text(val value: String) : CellVal()
    data class Num(val value: Double) : CellVal()
}

data class SheetRowData(
    val cells: List<CellVal>,
    val styleIndex: Int = 0
)

data class WorkbookSheet(
    val name: String,
    val rows: List<SheetRowData>,
    val columnWidths: List<Double> = emptyList()
)

data class ParsedRateRow(
    val rowKey: String,
    val empCode: String,
    val fullName: String,
    val siteLocation: String,
    val uanNumber: String,
    val esiNumber: String,
    val dailyRate: Double?,
    val otHourlyRate: Double?,
    val pfPctOverride: Double?,
    val esicPctOverride: Double?,
    val ptrcOverride: Double?,
    val pfApplicable: Boolean?,
    val esicApplicable: Boolean?,
    val ptrcApplicable: Boolean?,
    val selected: Boolean = true,
    val skillLevelName: String = ""
)

data class ParsedSheetOption(
    val name: String,
    val rows: List<List<String>>
)

data class RateFileParseResult(
    val sheets: List<ParsedSheetOption>,
    val selectedSheetIndex: Int,
    val parsedRows: List<ParsedRateRow>,
    val detectedHeaders: List<String> = emptyList(),
    val errorHint: String? = null
)

object XlsxEngine {
    const val STYLE_NORMAL = 0
    const val STYLE_HEADER = 1
    const val STYLE_TITLE = 2
    const val STYLE_TOTAL = 3
    const val STYLE_NUMBER = 4

    const val MIME_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    suspend fun exportRateTemplateXlsx(
        context: Context,
        firm: BusinessProfile,
        employees: List<Employee>,
        sheetType: SalarySheetType,
        siteLocation: String = com.example.data.model.DefaultSites.ALL_SITES
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val isSpecificSite = siteLocation.isNotBlank() && siteLocation != com.example.data.model.DefaultSites.ALL_SITES
            val scopeLabel = if (isSpecificSite) "${firm.companyName} ($siteLocation)" else firm.companyName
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
                        CellVal.Text("$scopeLabel — ${sheetType.label.uppercase(Locale.US)} RATE SHEET")
                    ),
                    styleIndex = STYLE_TITLE
                )
            )
            rows.add(
                SheetRowData(
                    cells = listOf(
                        CellVal.Text("Fill Daily Wage Rate (INR) and optional OT Hourly Rate. Do NOT change Emp Code or Name. Save & import back into CrewBook (${sheetType.shortLabel}) to sync rates across Profiles, Salary Sheets & Slips.")
                    ),
                    styleIndex = STYLE_NORMAL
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
                        "Designation",
                        "Skill Level",
                        "Daily Wage Rate (INR)",
                        "OT Hourly Rate (Optional)"
                    ).map { CellVal.Text(it) },
                    styleIndex = STYLE_HEADER
                )
            )

            sorted.forEach { emp ->
                val daily = emp.dailyRateFor(sheetType)
                val otHr = emp.otHourlyRateFor(sheetType)

                rows.add(
                    SheetRowData(
                        cells = listOf(
                            CellVal.Text(emp.empCode),
                            CellVal.Text(emp.fullName),
                            CellVal.Text(emp.siteLocation),
                            CellVal.Text(emp.uanNumber),
                            CellVal.Text(emp.esiNumber),
                            CellVal.Text(emp.designation),
                            CellVal.Text(emp.skillLevelName),
                            if (daily > 0.0) CellVal.Num(daily) else CellVal.Text(""),
                            if (otHr > 0.0) CellVal.Num(otHr) else CellVal.Text("")
                        ),
                        styleIndex = STYLE_NORMAL
                    )
                )
            }

            val dir = File(context.cacheDir, "salary_slips").apply { mkdirs() }
            val firmSlug = (firm.shortCode.ifBlank { firm.companyName }).replace(Regex("[^a-zA-Z0-9]+"), "_")
            val siteSlug = if (isSpecificSite) {
                "_" + siteLocation.replace(Regex("[^a-zA-Z0-9]+"), "_").trim('_')
            } else ""
            val file = File(dir, "RateSheet_${firmSlug}${siteSlug}_${sheetType.fileTag}.xlsx")
            val tabName = if (isSpecificSite) "${siteLocation.take(15)} Rates".take(31) else "${sheetType.shortLabel} Rates"
            writeWorkbook(
                file = file,
                sheets = listOf(
                    WorkbookSheet(
                        name = tabName,
                        rows = rows,
                        columnWidths = listOf(12.0, 26.0, 18.0, 16.0, 15.0, 16.0, 16.0, 22.0, 22.0)
                    )
                )
            )
            file
        }
    }

    suspend fun exportSalarySheetXlsx(
        context: Context,
        firm: BusinessProfile,
        siteLabel: String,
        monthYear: String,
        sheetType: SalarySheetType,
        rowsData: List<SalarySheetRow>,
        totals: SalarySheetTotals,
        serviceChargePercent: Double = 0.0,
        clientBillAmount: Double = 0.0
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val periodLabel = PayrollFormatters.monthLabelFromKey(monthYear)
            val rows = mutableListOf<SheetRowData>()
            rows.add(
                SheetRowData(
                    cells = listOf(
                        CellVal.Text("${firm.companyName} — ${sheetType.label.uppercase(Locale.US)}")
                    ),
                    styleIndex = STYLE_TITLE
                )
            )
            rows.add(
                SheetRowData(
                    cells = listOf(
                        CellVal.Text("Site / Company: $siteLabel    |    Month: $periodLabel    |    Employees: ${totals.employeeCount}")
                    ),
                    styleIndex = STYLE_NORMAL
                )
            )
            val isCompliance = sheetType == SalarySheetType.COMPLIANCE
            rows.add(
                SheetRowData(
                    cells = if (isCompliance) {
                        listOf(
                            "Sr",
                            "Emp Code",
                            "Employee Name",
                            "Site",
                            "UAN",
                            "ESI No.",
                            "Present Days",
                            "BASIC",
                            "DA",
                            "HRA",
                            "Tea / Canteen",
                            "Conveyance",
                            "Washing",
                            "Leave w/ Wages",
                            "OT Days",
                            "OT Hours",
                            "OT Pay",
                            "Gross Total",
                            "PF",
                            "ESIC",
                            "PT",
                            "MLWF",
                            "Advance",
                            "Other Ded",
                            "Total Ded",
                            "Final Net Payment",
                            "Bank / Account"
                        ).map { CellVal.Text(it) }
                    } else {
                        listOf(
                            "Sr",
                            "Emp Code",
                            "Employee Name",
                            "Site",
                            "Mandays",
                            "Manday Rate",
                            "Manday Wage",
                            "OT Days",
                            "OT Hours",
                            "OT Rate/Hr",
                            "OT Pay",
                            "Gross Total",
                            "PF",
                            "ESIC",
                            "PT",
                            "MLWF",
                            "Advance",
                            "Other Ded",
                            "Total Ded",
                            "Final Net Salary",
                            "Bank Name",
                            "Account No.",
                            "IFSC Code"
                        ).map { CellVal.Text(it) }
                    },
                    styleIndex = STYLE_HEADER
                )
            )

            rowsData.forEachIndexed { index, r ->
                rows.add(
                    SheetRowData(
                        cells = if (isCompliance) {
                            val b = r.complianceBreakupEarned
                            listOf(
                                CellVal.Num((index + 1).toDouble()),
                                CellVal.Text(r.employee.empCode),
                                CellVal.Text(r.employee.fullName),
                                CellVal.Text(r.employee.siteLocation),
                                CellVal.Text(r.employee.uanNumber),
                                CellVal.Text(r.employee.esiNumber),
                                CellVal.Num(r.presentDays),
                                CellVal.Num(b.basic),
                                CellVal.Num(b.da),
                                CellVal.Num(b.hra),
                                CellVal.Num(b.teaCanteen),
                                CellVal.Num(b.conveyance),
                                CellVal.Num(b.washing),
                                CellVal.Num(b.leaveWithWages),
                                CellVal.Num(r.otDays),
                                CellVal.Num(r.otHours),
                                CellVal.Num(r.otPay),
                                CellVal.Num(r.grossPay),
                                CellVal.Num(r.pfDeduction),
                                CellVal.Num(r.esicDeduction),
                                CellVal.Num(r.ptrcDeduction),
                                CellVal.Num(r.mlwfDeduction),
                                CellVal.Num(r.advanceDeduction),
                                CellVal.Num(r.otherDeduction),
                                CellVal.Num(r.totalDeductions),
                                CellVal.Num(r.netPay),
                                CellVal.Text(PayrollFormatters.buildBankSummary(r.employee.bankName, r.employee.bankAccountNumber))
                            )
                        } else {
                            listOf(
                                CellVal.Num((index + 1).toDouble()),
                                CellVal.Text(r.employee.empCode),
                                CellVal.Text(r.employee.fullName),
                                CellVal.Text(r.employee.siteLocation),
                                CellVal.Num(r.presentDays),
                                CellVal.Num(r.dailyRate),
                                CellVal.Num(r.earnedWages),
                                CellVal.Num(r.otDays),
                                CellVal.Num(r.otHours),
                                CellVal.Num(r.effectiveOtHourlyRate),
                                CellVal.Num(r.otPay),
                                CellVal.Num(r.grossPay),
                                CellVal.Num(r.pfDeduction),
                                CellVal.Num(r.esicDeduction),
                                CellVal.Num(r.ptrcDeduction),
                                CellVal.Num(r.mlwfDeduction),
                                CellVal.Num(r.advanceDeduction),
                                CellVal.Num(r.otherDeduction),
                                CellVal.Num(r.totalDeductions),
                                CellVal.Num(r.netPay),
                                CellVal.Text(r.employee.bankName),
                                CellVal.Text(r.employee.bankAccountNumber),
                                CellVal.Text(r.employee.ifscCode)
                            )
                        },
                        styleIndex = STYLE_NORMAL
                    )
                )
            }

            rows.add(
                SheetRowData(
                    cells = if (isCompliance) {
                        listOf(
                            CellVal.Text(""),
                            CellVal.Text(""),
                            CellVal.Text("TOTAL (${totals.employeeCount})"),
                            CellVal.Text(""),
                            CellVal.Text(""),
                            CellVal.Text(""),
                            CellVal.Num(totals.totalPresentDays),
                            CellVal.Num(totals.totalCompBasic),
                            CellVal.Num(totals.totalCompDa),
                            CellVal.Num(totals.totalCompHra),
                            CellVal.Num(totals.totalCompTeaCanteen),
                            CellVal.Num(totals.totalCompConveyance),
                            CellVal.Num(totals.totalCompWashing),
                            CellVal.Num(totals.totalCompLeaveWithWages),
                            CellVal.Num(totals.totalOtDays),
                            CellVal.Num(totals.totalOtHours),
                            CellVal.Num(totals.totalOtPay),
                            CellVal.Num(totals.totalGross),
                            CellVal.Num(totals.totalPf),
                            CellVal.Num(totals.totalEsic),
                            CellVal.Num(totals.totalPtrc),
                            CellVal.Num(totals.totalMlwf),
                            CellVal.Num(totals.totalAdvance),
                            CellVal.Num(totals.totalOtherDed),
                            CellVal.Num(totals.totalDeductions),
                            CellVal.Num(totals.totalNetPay),
                            CellVal.Text("")
                        )
                    } else {
                        listOf(
                            CellVal.Text(""),
                            CellVal.Text(""),
                            CellVal.Text("TOTAL (${totals.employeeCount})"),
                            CellVal.Text(""),
                            CellVal.Num(totals.totalPresentDays),
                            CellVal.Text(""),
                            CellVal.Num(totals.totalEarnedWages),
                            CellVal.Num(totals.totalOtDays),
                            CellVal.Num(totals.totalOtHours),
                            CellVal.Text(""),
                            CellVal.Num(totals.totalOtPay),
                            CellVal.Num(totals.totalGross),
                            CellVal.Num(totals.totalPf),
                            CellVal.Num(totals.totalEsic),
                            CellVal.Num(totals.totalPtrc),
                            CellVal.Num(totals.totalMlwf),
                            CellVal.Num(totals.totalAdvance),
                            CellVal.Num(totals.totalOtherDed),
                            CellVal.Num(totals.totalDeductions),
                            CellVal.Num(totals.totalNetPay),
                            CellVal.Text(""),
                            CellVal.Text(""),
                            CellVal.Text("")
                        )
                    },
                    styleIndex = STYLE_TOTAL
                )
            )

            val billing = PayrollCalculator.calculateBillingSummary(
                totalGross = totals.totalGross,
                serviceChargePercent = serviceChargePercent,
                clientBillAmount = clientBillAmount
            )
            if (billing.serviceChargePercent > 0.0 || billing.clientBillAmount > 0.0) {
                rows.add(SheetRowData(cells = listOf(CellVal.Text("")), styleIndex = STYLE_NORMAL))
                rows.add(
                    SheetRowData(
                        cells = listOf(CellVal.Text("CONTRACTOR BILLING & PROFIT SUMMARY")),
                        styleIndex = STYLE_HEADER
                    )
                )
                if (billing.serviceChargePercent > 0.0) {
                    rows.add(
                        SheetRowData(
                            cells = listOf(
                                CellVal.Text("Contractor Service Charge @${PayrollFormatters.formatNumber(billing.serviceChargePercent)}%"),
                                CellVal.Num(billing.serviceChargeAmount)
                            ),
                            styleIndex = STYLE_NORMAL
                        )
                    )
                    rows.add(
                        SheetRowData(
                            cells = listOf(
                                CellVal.Text("Estimated Billable (Gross + Service Charge)"),
                                CellVal.Num(billing.estimatedBillAmount)
                            ),
                            styleIndex = STYLE_TOTAL
                        )
                    )
                }
                if (billing.clientBillAmount > 0.0) {
                    rows.add(
                        SheetRowData(
                            cells = listOf(
                                CellVal.Text("Client Bill Amount"),
                                CellVal.Num(billing.clientBillAmount)
                            ),
                            styleIndex = STYLE_NORMAL
                        )
                    )
                    rows.add(
                        SheetRowData(
                            cells = listOf(
                                CellVal.Text("Net Contractor Margin (Bill − Gross Wages)"),
                                CellVal.Num(billing.netProfit)
                            ),
                            styleIndex = STYLE_TOTAL
                        )
                    )
                }
            }

            val dir = File(context.cacheDir, "salary_slips").apply { mkdirs() }
            val firmSlug = (firm.shortCode.ifBlank { firm.companyName }).replace(Regex("[^a-zA-Z0-9]+"), "_")
            val siteSlug = siteLabel.replace(Regex("[^a-zA-Z0-9]+"), "_").trim('_').ifEmpty { "AllSites" }
            val file = File(dir, "SalarySheet_${firmSlug}_${siteSlug}_${sheetType.fileTag}_${monthYear}.xlsx")
            writeWorkbook(
                file = file,
                sheets = listOf(
                    WorkbookSheet(
                        name = "${sheetType.shortLabel} $monthYear",
                        rows = rows,
                        columnWidths = if (isCompliance) {
                            listOf(
                                6.0, 12.0, 24.0, 14.0, 15.0, 14.0, 12.0,
                                12.0, 11.0, 11.0, 13.0, 12.0, 11.0, 14.0,
                                10.0, 10.0, 12.0, 14.0, 10.0, 10.0, 10.0, 10.0,
                                11.0, 11.0, 12.0, 15.0, 22.0
                            )
                        } else {
                            listOf(
                                6.0, 12.0, 24.0, 14.0, 10.0, 12.0, 14.0,
                                10.0, 10.0, 11.0, 12.0, 14.0, 10.0, 10.0,
                                10.0, 10.0, 11.0, 11.0, 12.0, 15.0, 18.0, 18.0, 14.0
                            )
                        }
                    )
                )
            )
            file
        }
    }

    fun shareXlsxFile(
        context: Context,
        xlsxFile: File,
        subject: String,
        body: String
    ) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            xlsxFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = MIME_XLSX
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Excel File"))
    }

    fun resolveDisplayName(context: Context, uri: Uri, fallback: String = "RateSheet.xlsx"): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
                } else null
            } ?: uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: fallback
        } catch (_: Exception) {
            uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: fallback
        }
    }

    fun parseRateFile(bytes: ByteArray, fileName: String): List<ParsedRateRow> =
        parseRateFileWithSheets(bytes, fileName).parsedRows

    fun parseRateFileWithSheets(bytes: ByteArray, fileName: String): RateFileParseResult {
        if (bytes.isEmpty()) {
            return RateFileParseResult(
                sheets = emptyList(),
                selectedSheetIndex = 0,
                parsedRows = emptyList(),
                errorHint = "Selected file is empty."
            )
        }

        // Detect legacy binary Excel (.xls / OLE2 compound document)
        val isLegacyXls = bytes.size >= 8 &&
            bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte() &&
            bytes[2] == 0x11.toByte() && bytes[3] == 0xE0.toByte()
        if (isLegacyXls) {
            return RateFileParseResult(
                sheets = emptyList(),
                selectedSheetIndex = 0,
                parsedRows = emptyList(),
                errorHint = "This is an older .xls format file. Please open it in Excel or Google Sheets and save as .xlsx (Excel Workbook) or .csv, or copy-paste the rows below."
            )
        }

        val isZip = bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
        val sheets: List<ParsedSheetOption> = if (isZip || fileName.endsWith(".xlsx", ignoreCase = true) || fileName.endsWith(".xlsm", ignoreCase = true)) {
            val loaded = runCatching { readAllSheetsFromXlsx(ByteArrayInputStream(bytes)) }.getOrElse { err ->
                return RateFileParseResult(
                    sheets = emptyList(),
                    selectedSheetIndex = 0,
                    parsedRows = emptyList(),
                    errorHint = "Could not open Excel file (${err.message ?: "invalid .xlsx"}). Try re-saving as .xlsx or .csv, or paste rows below."
                )
            }
            loaded
        } else {
            val text = bytes.toString(Charsets.UTF_8).trimStart('\uFEFF')
            val rows = parseCsvRows(text)
            if (rows.isEmpty()) emptyList() else listOf(ParsedSheetOption(name = fileName.ifBlank { "CSV" }, rows = rows))
        }

        if (sheets.isEmpty()) {
            return RateFileParseResult(
                sheets = emptyList(),
                selectedSheetIndex = 0,
                parsedRows = emptyList(),
                errorHint = "No worksheets with data were found in this file."
            )
        }

        // Automatically select the first sheet that yields parsed rate rows
        var bestIdx = 0
        var bestRows: List<ParsedRateRow> = emptyList()
        var bestHeaders: List<String> = emptyList()
        for (i in sheets.indices) {
            val (rows, headers) = mapRawRowsToRateRowsDetailed(sheets[i].rows)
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
                "Could not find Name + Rate columns. Detected headers: $hPreview. Make sure the sheet has columns like 'Employee Name' and 'Daily Wage Rate' (or copy-paste rows below)."
            } else {
                "No valid rate rows found. Make sure the sheet contains Employee Name and Daily Wage Rate columns, or export the template from step 2."
            }
        } else null

        return RateFileParseResult(
            sheets = sheets,
            selectedSheetIndex = bestIdx,
            parsedRows = bestRows,
            detectedHeaders = bestHeaders,
            errorHint = hint
        )
    }

    fun parseRateSheetOption(option: ParsedSheetOption): Pair<List<ParsedRateRow>, String?> {
        val (rows, headers) = mapRawRowsToRateRowsDetailed(option.rows)
        val hint = if (rows.isEmpty()) {
            val hPreview = headers.filter { it.isNotBlank() }.take(6).joinToString(", ")
            if (hPreview.isNotBlank()) {
                "No rate rows detected in \"${option.name}\". Headers found: $hPreview."
            } else {
                "No valid data rows found in \"${option.name}\"."
            }
        } else null
        return rows to hint
    }

    fun parseRateText(rawText: String): Pair<List<ParsedRateRow>, String?> {
        val cleaned = rawText.trimStart('\uFEFF')
        val rawRows = parseCsvRows(cleaned)
        if (rawRows.isEmpty()) return emptyList<ParsedRateRow>() to "Paste rows copied from Excel or Google Sheets (with header row)."
        val (rows, headers) = mapRawRowsToRateRowsDetailed(rawRows)
        val hint = if (rows.isEmpty()) {
            val hPreview = headers.filter { it.isNotBlank() }.take(6).joinToString(", ")
            "Could not detect Employee Name / Rate columns. Detected: $hPreview."
        } else null
        return rows to hint
    }

    private fun mapRawRowsToRateRowsDetailed(rawRows: List<List<String>>): Pair<List<ParsedRateRow>, List<String>> {
        if (rawRows.isEmpty()) return emptyList<ParsedRateRow>() to emptyList()
        val scanLimit = minOf(rawRows.size, 20)
        var headerIdx = -1
        var bestScore = -1
        for (i in 0 until scanLimit) {
            val row = rawRows[i]
            val joined = row.joinToString(" ").lowercase(Locale.US)
            var score = 0
            if (row.any { cellMatches(it, "employee name", "worker name", "ip name", "member name", "full name", "name") }) score += 3
            if (row.any { cellMatches(it, "daily wage", "daily rate", "day rate", "per day", "wage rate", "rate", "daily", "salary") }) score += 2
            if (row.any { cellMatches(it, "emp code", "employee code", "code", "sr no", "s.no") }) score += 1
            if (row.any { cellMatches(it, "uan", "esi", "esic", "site", "company") }) score += 1
            if (score > bestScore) {
                bestScore = score
                headerIdx = i
            }
        }
        if (headerIdx < 0 || bestScore < 2) {
            val firstNonEmpty = rawRows.firstOrNull { r -> r.any { it.isNotBlank() } }.orEmpty()
            return emptyList<ParsedRateRow>() to firstNonEmpty
        }

        val rawHeaders = rawRows[headerIdx]
        val headers = rawHeaders.map { it.trim().lowercase(Locale.US) }

        fun findCol(predicate: (String) -> Boolean): Int =
            headers.indexOfFirst { predicate(it) }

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
        val otCol = findCol { h ->
            h.contains("ot hourly") || h.contains("ot rate") || h.contains("overtime rate") ||
                h.contains("ot/hr") || h.contains("ot/hour") || h.contains("ot per hour") ||
                h.contains("ot hr") || h.contains("ot hour") || h.contains("overtime hourly") ||
                h.contains("ot wage") || h.contains("overtime/hr") || h.contains("overtime/hour")
        }
        val dailyCol = headers.indexOfFirst { h ->
            val isOt = h.contains("ot ") || h.startsWith("ot/") || h.contains("ot_") || h.contains("overtime")
            val isPct = h.contains("%") || h.contains("override")
            !isOt && !isPct && (
                h.contains("daily wage") || h.contains("daily rate") || h.contains("day rate") ||
                    h.contains("per day") || h.contains("wage rate") || h.contains("daily salary") ||
                    h.contains("day wage") || h.contains("rate") || h.contains("daily")
                )
        }
        val pfOvCol = findCol { h -> h.contains("pf %") || h.contains("pf override") || h.contains("pf pct") }
        val esiOvCol = findCol { h -> h.contains("esic %") || h.contains("esi %") || h.contains("esic override") || h.contains("esi override") }
        val ptOvCol = findCol { h ->
            h.contains("ptrc amt") || h.contains("ptrc override") || h.contains("pt amt") ||
                h.contains("pt override") || (h.contains("ptrc") && !h.contains("applicable"))
        }
        val pfAppCol = findCol { h -> h.contains("pf applicable") || h == "pf?" || h == "pf (y/n)" }
        val esiAppCol = findCol { h -> h.contains("esic applicable") || h.contains("esi applicable") || h == "esic?" || h == "esi?" }
        val ptAppCol = findCol { h -> h.contains("ptrc applicable") || h.contains("pt applicable") || h == "ptrc?" }
        val skillCol = findCol { h ->
            h.contains("skill level") || h == "skill" || h.contains("skill tier") || h == "category" || h == "grade"
        }

        if (nameCol < 0 && codeCol < 0 && uanCol < 0) {
            return emptyList<ParsedRateRow>() to rawHeaders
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

            val site = cell(siteCol)
            val daily = parseNum(cell(dailyCol))
            val otHr = parseNum(cell(otCol))
            val pfOv = parseNum(cell(pfOvCol))
            val esiOv = parseNum(cell(esiOvCol))
            val ptOv = parseNum(cell(ptOvCol))
            val pfApp = parseBool(cell(pfAppCol))
            val esiApp = parseBool(cell(esiAppCol))
            val ptApp = parseBool(cell(ptAppCol))
            val skillName = cell(skillCol)

            ParsedRateRow(
                rowKey = "${idx}_${empCode}_${uan}_$fullName",
                empCode = empCode,
                fullName = fullName,
                siteLocation = site,
                uanNumber = uan,
                esiNumber = esi,
                dailyRate = daily,
                otHourlyRate = otHr,
                pfPctOverride = pfOv,
                esicPctOverride = esiOv,
                ptrcOverride = ptOv,
                pfApplicable = pfApp,
                esicApplicable = esiApp,
                ptrcApplicable = ptApp,
                skillLevelName = skillName
            )
        }
        return parsed to rawHeaders
    }

    private fun cellMatches(cell: String, vararg keywords: String): Boolean {
        val low = cell.trim().lowercase(Locale.US)
        if (low.isEmpty()) return false
        return keywords.any { kw -> low.contains(kw) }
    }

    private fun parseNum(raw: String): Double? {
        val cleaned = raw
            .replace(",", "")
            .replace("₹", "")
            .replace("INR", "", ignoreCase = true)
            .replace("Rs.", "", ignoreCase = true)
            .replace("Rs", "", ignoreCase = true)
            .replace("/-", "")
            .replace("%", "")
            .trim()
        if (cleaned.isEmpty() || cleaned == "-" || cleaned.equals("N/A", ignoreCase = true)) return null
        return cleaned.toDoubleOrNull()
    }

    private fun parseBool(raw: String): Boolean? = when (raw.trim().uppercase(Locale.US)) {
        "Y", "YES", "TRUE", "1" -> true
        "N", "NO", "FALSE", "0" -> false
        else -> null
    }

    internal fun parseCsvRows(text: String): List<List<String>> {
        val lines = text.lines().map { it.trimEnd('\r') }.filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()
        val sample = lines.take(10)
        val tabCount = sample.sumOf { l -> l.count { it == '\t' } }
        val commaCount = sample.sumOf { l -> l.count { it == ',' } }
        val semiCount = sample.sumOf { l -> l.count { it == ';' } }
        val pipeCount = sample.sumOf { l -> l.count { it == '|' } }
        val delim = when {
            tabCount >= commaCount && tabCount > 0 -> '\t'
            semiCount > commaCount && semiCount > 0 -> ';'
            pipeCount > commaCount && pipeCount > 0 -> '|'
            else -> ','
        }
        return lines.map { line -> splitDelimited(line, delim) }
    }

    private fun splitDelimited(line: String, delim: Char): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delim && !inQuotes -> {
                    out.add(sb.toString().trim())
                    sb.clear()
                }
                else -> sb.append(ch)
            }
            i++
        }
        out.add(sb.toString().trim())
        return out
    }

    internal fun writeWorkbook(file: File, sheets: List<WorkbookSheet>) {
        val nsMain = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
        val nsRelDoc = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        val nsRelPkg = "http://schemas.openxmlformats.org/package/2006/relationships"
        val nsTypes = "http://schemas.openxmlformats.org/package/2006/content-types"

        ZipOutputStream(FileOutputStream(file)).use { zip ->
            fun putXml(entryName: String, content: String) {
                zip.putNextEntry(ZipEntry(entryName))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            val sheetOverrides = sheets.indices.joinToString("") { i ->
                "<Override PartName=\"/xl/worksheets/sheet${i + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
            }
            putXml(
                "[Content_Types].xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Types xmlns=\"$nsTypes\">" +
                    "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
                    "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                    "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
                    "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>" +
                    sheetOverrides +
                    "</Types>"
            )

            putXml(
                "_rels/.rels",
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"$nsRelPkg\">" +
                    "<Relationship Id=\"rId1\" Type=\"$nsRelDoc/officeDocument\" Target=\"xl/workbook.xml\"/>" +
                    "</Relationships>"
            )

            val wbSheetsXml = sheets.mapIndexed { i, sh ->
                val cleanName = escXml(sh.name.replace(Regex("[\\\\/*?:\\[\\]]"), " ").take(31).ifBlank { "Sheet${i + 1}" })
                "<sheet name=\"$cleanName\" sheetId=\"${i + 1}\" r:id=\"rId${i + 1}\"/>"
            }.joinToString("")
            putXml(
                "xl/workbook.xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?><workbook xmlns=\"$nsMain\" xmlns:r=\"$nsRelDoc\">" +
                    "<sheets>$wbSheetsXml</sheets></workbook>"
            )

            val wbRelsXml = sheets.indices.joinToString("") { i ->
                "<Relationship Id=\"rId${i + 1}\" Type=\"$nsRelDoc/worksheet\" Target=\"worksheets/sheet${i + 1}.xml\"/>"
            } + "<Relationship Id=\"rId${sheets.size + 1}\" Type=\"$nsRelDoc/styles\" Target=\"styles.xml\"/>"
            putXml(
                "xl/_rels/workbook.xml.rels",
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"$nsRelPkg\">$wbRelsXml</Relationships>"
            )

            val stylesXml = buildString {
                append("<?xml version=\"1.0\" encoding=\"UTF-8\"?><styleSheet xmlns=\"$nsMain\">")
                append("<numFmts count=\"1\"><numFmt numFmtId=\"164\" formatCode=\"#,##0.00\"/></numFmts>")
                append("<fonts count=\"4\">")
                append("<font><sz val=\"10\"/><name val=\"Calibri\"/></font>")
                append("<font><b/><sz val=\"10\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font>")
                append("<font><b/><sz val=\"13\"/><color rgb=\"FF16324F\"/><name val=\"Calibri\"/></font>")
                append("<font><b/><sz val=\"10\"/><color rgb=\"FF0F172A\"/><name val=\"Calibri\"/></font>")
                append("</fonts>")
                append("<fills count=\"4\">")
                append("<fill><patternFill patternType=\"none\"/></fill>")
                append("<fill><patternFill patternType=\"gray125\"/></fill>")
                append("<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF16324F\"/></patternFill></fill>")
                append("<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFEBF1F8\"/></patternFill></fill>")
                append("</fills>")
                append("<borders count=\"2\">")
                append("<border><left/><right/><top/><bottom/><diagonal/></border>")
                append("<border><left style=\"thin\"><color rgb=\"FFCBD5E1\"/></left><right style=\"thin\"><color rgb=\"FFCBD5E1\"/></right><top style=\"thin\"><color rgb=\"FFCBD5E1\"/></top><bottom style=\"thin\"><color rgb=\"FFCBD5E1\"/></bottom><diagonal/></border>")
                append("</borders>")
                append("<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>")
                append("<cellXfs count=\"5\">")
                append("<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" applyBorder=\"1\"/>")
                append("<xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"1\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\"/>")
                append("<xf numFmtId=\"0\" fontId=\"2\" fillId=\"0\" borderId=\"0\" applyFont=\"1\"/>")
                append("<xf numFmtId=\"164\" fontId=\"3\" fillId=\"3\" borderId=\"1\" applyNumberFormat=\"1\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\"/>")
                append("<xf numFmtId=\"164\" fontId=\"0\" fillId=\"0\" borderId=\"1\" applyNumberFormat=\"1\" applyBorder=\"1\"/>")
                append("</cellXfs></styleSheet>")
            }
            putXml("xl/styles.xml", stylesXml)

            sheets.forEachIndexed { idx, sh ->
                val sb = StringBuilder()
                sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?><worksheet xmlns=\"$nsMain\">")
                if (sh.columnWidths.isNotEmpty()) {
                    sb.append("<cols>")
                    sh.columnWidths.forEachIndexed { c, w ->
                        sb.append("<col min=\"${c + 1}\" max=\"${c + 1}\" width=\"$w\" customWidth=\"1\"/>")
                    }
                    sb.append("</cols>")
                }
                sb.append("<sheetData>")
                sh.rows.forEachIndexed { rIdx, row ->
                    val rNum = rIdx + 1
                    sb.append("<row r=\"$rNum\">")
                    row.cells.forEachIndexed { cIdx, cell ->
                        val ref = "${colLetter(cIdx)}$rNum"
                        when (cell) {
                            is CellVal.Text -> {
                                sb.append("<c r=\"$ref\" s=\"${row.styleIndex}\" t=\"inlineStr\"><is><t>${escXml(cell.value)}</t></is></c>")
                            }
                            is CellVal.Num -> {
                                val style = if (row.styleIndex == STYLE_NORMAL) STYLE_NUMBER else row.styleIndex
                                sb.append("<c r=\"$ref\" s=\"$style\"><v>${cell.value}</v></c>")
                            }
                        }
                    }
                    sb.append("</row>")
                }
                sb.append("</sheetData></worksheet>")
                putXml("xl/worksheets/sheet${idx + 1}.xml", sb.toString())
            }
        }
    }

    internal fun readAllSheetsFromXlsx(inputStream: InputStream): List<ParsedSheetOption> {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(inputStream).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val normPath = entry.name.replace('\\', '/').trimStart('/').lowercase(Locale.US)
                if (normPath == "xl/sharedstrings.xml" ||
                    normPath == "xl/workbook.xml" ||
                    normPath == "xl/_rels/workbook.xml.rels" ||
                    (normPath.startsWith("xl/worksheets/") && normPath.endsWith(".xml"))
                ) {
                    entries[normPath] = readZipEntryBytes(zip)
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        val sharedStrings = entries["xl/sharedstrings.xml"]?.let { parseSharedStrings(it) }.orEmpty()
        val relTargets = entries["xl/_rels/workbook.xml.rels"]?.let { parseWorkbookRels(it) }.orEmpty()
        val orderedSheets = entries["xl/workbook.xml"]?.let { parseWorkbookSheetOrder(it, relTargets) }.orEmpty()

        val result = mutableListOf<ParsedSheetOption>()
        if (orderedSheets.isNotEmpty()) {
            orderedSheets.forEach { (sheetName, targetPath) ->
                val sheetBytes = entries[targetPath.lowercase(Locale.US)]
                if (sheetBytes != null) {
                    val rows = parseWorksheetXml(sheetBytes, sharedStrings)
                    if (rows.isNotEmpty()) {
                        result.add(ParsedSheetOption(name = sheetName, rows = rows))
                    }
                }
            }
        }
        if (result.isEmpty()) {
            entries.keys
                .filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
                .sortedBy { path -> path.filter { it.isDigit() }.toIntOrNull() ?: 999 }
                .forEachIndexed { idx, key ->
                    val rows = parseWorksheetXml(entries[key]!!, sharedStrings)
                    if (rows.isNotEmpty()) {
                        result.add(ParsedSheetOption(name = "Sheet ${idx + 1}", rows = rows))
                    }
                }
        }
        return result
    }

    private fun parseWorkbookRels(bytes: ByteArray): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && localTagName(parser.name) == "Relationship") {
                val id = parser.getAttributeValue(null, "Id").orEmpty()
                val rawTarget = parser.getAttributeValue(null, "Target").orEmpty().replace('\\', '/')
                val normalized = when {
                    rawTarget.startsWith("/") -> rawTarget.trimStart('/')
                    rawTarget.startsWith("xl/", ignoreCase = true) -> rawTarget
                    else -> "xl/${rawTarget.trimStart('.', '/')}"
                }
                if (id.isNotBlank() && normalized.isNotBlank()) {
                    map[id] = normalized
                }
            }
            event = parser.next()
        }
        return map
    }

    private fun parseWorkbookSheetOrder(bytes: ByteArray, relTargets: Map<String, String>): List<Pair<String, String>> {
        val result = mutableListOf<Pair<String, String>>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && localTagName(parser.name) == "sheet") {
                val name = parser.getAttributeValue(null, "name").orEmpty().ifBlank { "Sheet ${result.size + 1}" }
                val rId = parser.getAttributeValue(null, "r:id")
                    ?: parser.getAttributeValue("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id")
                    ?: (0 until parser.attributeCount).firstNotNullOfOrNull { idx ->
                        if (localTagName(parser.getAttributeName(idx)) == "id") parser.getAttributeValue(idx) else null
                    }
                    .orEmpty()
                val target = relTargets[rId]
                if (!target.isNullOrBlank()) {
                    result.add(name to target)
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun localTagName(name: String?): String =
        name?.substringAfter(':') ?: ""

    private fun readZipEntryBytes(zip: ZipInputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var len = zip.read(buf)
        while (len > 0) {
            out.write(buf, 0, len)
            len = zip.read(buf)
        }
        return out.toByteArray()
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val result = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var inSi = false
        var inT = false
        var inPhonetic = false
        val current = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            val tag = localTagName(parser.name)
            when (event) {
                XmlPullParser.START_TAG -> when (tag) {
                    "si" -> { inSi = true; current.clear() }
                    "rPh" -> inPhonetic = true
                    "t" -> if (inSi && !inPhonetic) inT = true
                }
                XmlPullParser.TEXT -> if (inT && !inPhonetic) current.append(parser.text)
                XmlPullParser.END_TAG -> when (tag) {
                    "t" -> inT = false
                    "rPh" -> inPhonetic = false
                    "si" -> { inSi = false; result.add(current.toString()) }
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun parseWorksheetXml(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")

        var currentRow = mutableMapOf<Int, String>()
        var maxCol = -1
        var nextSequentialCol = 0
        var cellCol = 0
        var cellType = ""
        var inValue = false
        var inInlineT = false
        val textBuf = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            val tag = localTagName(parser.name)
            when (event) {
                XmlPullParser.START_TAG -> when (tag) {
                    "row" -> {
                        currentRow = mutableMapOf()
                        maxCol = -1
                        nextSequentialCol = 0
                    }
                    "c" -> {
                        val ref = parser.getAttributeValue(null, "r").orEmpty()
                        cellCol = if (ref.isNotBlank()) colIndexFromRef(ref) else nextSequentialCol
                        nextSequentialCol = cellCol + 1
                        cellType = parser.getAttributeValue(null, "t").orEmpty()
                        textBuf.clear()
                    }
                    "v" -> inValue = true
                    "t" -> inInlineT = true
                }
                XmlPullParser.TEXT -> {
                    if (inValue || inInlineT) textBuf.append(parser.text)
                }
                XmlPullParser.END_TAG -> when (tag) {
                    "v" -> inValue = false
                    "t" -> inInlineT = false
                    "c" -> {
                        val rawVal = textBuf.toString()
                        val resolved = if (cellType == "s") {
                            rawVal.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                        } else rawVal
                        currentRow[cellCol] = resolved
                        if (cellCol > maxCol) maxCol = cellCol
                    }
                    "row" -> {
                        if (maxCol >= 0) {
                            rows.add((0..maxCol).map { currentRow[it].orEmpty() })
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun colLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.insert(0, ('A'.code + (n % 26)).toChar())
            n = (n / 26) - 1
        }
        return sb.toString()
    }

    private fun colIndexFromRef(ref: String): Int {
        var idx = 0
        for (ch in ref) {
            if (ch.isLetter()) {
                idx = idx * 26 + (ch.uppercaseChar() - 'A' + 1)
            } else break
        }
        return (idx - 1).coerceAtLeast(0)
    }

    private fun escXml(s: String): String =
        s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
}
