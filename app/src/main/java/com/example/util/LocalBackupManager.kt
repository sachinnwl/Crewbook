package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.data.firestore.CrewBookRepository
import com.example.data.firestore.GstBillingRepository
import com.example.data.model.AdvanceEntry
import com.example.data.model.AttendanceEntry
import com.example.data.model.BusinessProfile
import com.example.data.model.ComplianceWageBreakup
import com.example.data.model.DeductionConfig
import com.example.data.model.Employee
import com.example.data.model.EmployeeDoc
import com.example.data.model.EmployeeDocType
import com.example.data.model.GstBillingSnapshot
import com.example.data.model.MonthlyBilling
import com.example.data.model.SalarySlip
import com.example.data.model.SiteExpense
import com.example.data.model.SkillLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LocalBackupMeta(
    val lastBackupAtMs: Long = 0L,
    val lastBackupBytes: Long = 0L,
    val lastBackupRecords: Int = 0
)

data class BackupPreview(
    val appVersion: String,
    val versionCode: Int,
    val createdAtMs: Long,
    val userEmail: String,
    val includePhotos: Boolean,
    val firmCount: Int,
    val skillCount: Int,
    val employeeCount: Int,
    val attendanceCount: Int,
    val slipCount: Int,
    val advanceCount: Int,
    val expenseCount: Int,
    val billingCount: Int,
    val deductionCount: Int,
    val docCount: Int,
    val hasGstBackup: Boolean,
    val rawJson: String
) {
    val totalCoreRecords: Int
        get() = firmCount + skillCount + employeeCount + attendanceCount +
            slipCount + advanceCount + expenseCount + billingCount + deductionCount + docCount
}

object LocalBackupManager {

    private const val PREFS_NAME = "crewbook_local_backup_prefs"
    private const val KEY_LAST_AT = "last_backup_at_ms"
    private const val KEY_LAST_BYTES = "last_backup_bytes"
    private const val KEY_LAST_RECORDS = "last_backup_records"
    private const val FORMAT_ID = "crewbook_full_backup"
    private const val SCHEMA_VERSION = 1

    fun suggestedFileName(): String {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return "CrewBook-Backup-v${BuildConfig.VERSION_NAME}-$date.json"
    }

    fun getLastBackupMeta(context: Context): LocalBackupMeta {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return LocalBackupMeta(
            lastBackupAtMs = prefs.getLong(KEY_LAST_AT, 0L),
            lastBackupBytes = prefs.getLong(KEY_LAST_BYTES, 0L),
            lastBackupRecords = prefs.getInt(KEY_LAST_RECORDS, 0)
        )
    }

    fun recordBackupSaved(context: Context, sizeBytes: Long, recordCount: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putLong(KEY_LAST_AT, System.currentTimeMillis())
            .putLong(KEY_LAST_BYTES, sizeBytes)
            .putInt(KEY_LAST_RECORDS, recordCount)
            .apply()
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        return if (bytes < 1024L * 1024L) {
            String.format(Locale.US, "%.0f KB", (bytes / 1024.0).coerceAtLeast(1.0))
        } else {
            String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
        }
    }

    fun buildBackupJson(
        userEmail: String,
        firms: List<BusinessProfile>,
        skillLevels: List<SkillLevel>,
        deductionConfigs: List<DeductionConfig>,
        employees: List<Employee>,
        attendance: List<AttendanceEntry>,
        salarySlips: List<SalarySlip>,
        advances: List<AdvanceEntry>,
        siteExpenses: List<SiteExpense>,
        monthlyBillings: List<MonthlyBilling>,
        employeeDocs: List<EmployeeDoc>,
        gstSnapshot: GstBillingSnapshot,
        gstRepo: GstBillingRepository,
        includePhotos: Boolean
    ): Pair<String, Int> {
        val root = JSONObject()
        val nowMs = System.currentTimeMillis()
        val docsToInclude = if (includePhotos) employeeDocs else emptyList()

        root.put(
            "meta",
            JSONObject().apply {
                put("format", FORMAT_ID)
                put("schemaVersion", SCHEMA_VERSION)
                put("appVersion", BuildConfig.VERSION_NAME)
                put("versionCode", BuildConfig.VERSION_CODE)
                put("createdAtMs", nowMs)
                put("userEmail", userEmail)
                put("includePhotos", includePhotos)
            }
        )

        root.put("firms", JSONArray().apply {
            firms.forEach { f ->
                put(JSONObject().apply {
                    put("id", f.id)
                    put("companyName", f.companyName)
                    put("shortCode", f.shortCode)
                    put("ownerName", f.ownerName)
                    put("phone", f.phone)
                    put("email", f.email)
                    put("address", f.address)
                    put("gstNumber", f.gstNumber)
                    put("panNumber", f.panNumber)
                    put("sitesCsv", f.sitesCsv)
                    put("defaultSlipFooter", f.defaultSlipFooter)
                })
            }
        })

        root.put("skillLevels", JSONArray().apply {
            skillLevels.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id)
                    put("firmId", s.firmId)
                    put("siteLocation", s.siteLocation)
                    put("name", s.name)
                    put("shortCode", s.shortCode)
                    put("actualDailyRate", s.actualDailyRate)
                    put("actualOtHourlyRate", s.actualOtHourlyRate)
                    put("complianceDailyRate", s.complianceDailyRate)
                    put("complianceOtHourlyRate", s.complianceOtHourlyRate)
                    put("sortOrder", s.sortOrder)
                    put("notes", s.notes)
                    put("compBasic", s.complianceBreakup.basic)
                    put("compDa", s.complianceBreakup.da)
                    put("compHra", s.complianceBreakup.hra)
                    put("compTeaCanteen", s.complianceBreakup.teaCanteen)
                    put("compConveyance", s.complianceBreakup.conveyance)
                    put("compWashing", s.complianceBreakup.washing)
                    put("compLeaveWithWages", s.complianceBreakup.leaveWithWages)
                })
            }
        })

        root.put("deductionConfigs", JSONArray().apply {
            deductionConfigs.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id)
                    put("firmId", c.firmId)
                    put("sheetType", c.sheetType)
                    put("pfEnabled", c.pfEnabled)
                    put("pfPercent", c.pfPercent)
                    put("pfEmployerPercent", c.pfEmployerPercent)
                    put("pfWageCap", c.pfWageCap)
                    put("esicEnabled", c.esicEnabled)
                    put("esicPercent", c.esicPercent)
                    put("esicEmployerPercent", c.esicEmployerPercent)
                    put("esicWageCap", c.esicWageCap)
                    put("esicDailyExemptWage", c.esicDailyExemptWage)
                    put("ptrcEnabled", c.ptrcEnabled)
                    put("ptrcMode", c.ptrcMode)
                    put("ptrcFixedAmount", c.ptrcFixedAmount)
                    put("ptrcSlabLow", c.ptrcSlabLow)
                    put("ptrcSlabMid", c.ptrcSlabMid)
                    put("ptrcSlabMidAmt", c.ptrcSlabMidAmt)
                    put("ptrcSlabHighAmt", c.ptrcSlabHighAmt)
                    put("ptrcFebAmount", c.ptrcFebAmount)
                    put("ptrcFemaleExemption", c.ptrcFemaleExemption)
                    put("mlwfEnabled", c.mlwfEnabled)
                    put("mlwfEmployeeAmount", c.mlwfEmployeeAmount)
                    put("mlwfEmployerAmount", c.mlwfEmployerAmount)
                    put("hoursPerDay", c.hoursPerDay)
                    put("otMultiplier", c.otMultiplier)
                    put("serviceChargePercent", c.serviceChargePercent)
                })
            }
        })

        root.put("employees", JSONArray().apply {
            employees.forEach { e ->
                put(JSONObject().apply {
                    put("id", e.id)
                    put("firmId", e.firmId)
                    put("firmName", e.firmName)
                    put("empCode", e.empCode)
                    put("fullName", e.fullName)
                    put("designation", e.designation)
                    put("department", e.department)
                    put("siteLocation", e.siteLocation)
                    put("employmentStatus", e.employmentStatus)
                    put("dateOfJoining", e.dateOfJoining)
                    put("dateOfBirth", e.dateOfBirth)
                    put("gender", e.gender)
                    put("mobileNumber", e.mobileNumber)
                    put("emergencyContact", e.emergencyContact)
                    put("aadhaarNumber", e.aadhaarNumber)
                    put("panNumber", e.panNumber)
                    put("uanNumber", e.uanNumber)
                    put("esiNumber", e.esiNumber)
                    put("bankName", e.bankName)
                    put("bankAccountNumber", e.bankAccountNumber)
                    put("ifscCode", e.ifscCode)
                    put("address", e.address)
                    put("baseMonthlySalary", e.baseMonthlySalary)
                    put("hraAmount", e.hraAmount)
                    put("otherAllowance", e.otherAllowance)
                    put("actualDailyRate", e.actualDailyRate)
                    put("actualOtHourlyRate", e.actualOtHourlyRate)
                    put("complianceDailyRate", e.complianceDailyRate)
                    put("complianceOtHourlyRate", e.complianceOtHourlyRate)
                    put("pfApplicable", e.pfApplicable)
                    put("esicApplicable", e.esicApplicable)
                    put("ptrcApplicable", e.ptrcApplicable)
                    put("mlwfApplicable", e.mlwfApplicable)
                    put("actualPfPctOverride", e.actualPfPctOverride)
                    put("actualEsicPctOverride", e.actualEsicPctOverride)
                    put("actualPtrcOverride", e.actualPtrcOverride)
                    put("actualMlwfOverride", e.actualMlwfOverride)
                    put("compPfPctOverride", e.compPfPctOverride)
                    put("compEsicPctOverride", e.compEsicPctOverride)
                    put("compPtrcOverride", e.compPtrcOverride)
                    put("compMlwfOverride", e.compMlwfOverride)
                    put("photoBase64", if (includePhotos) e.photoBase64 else "")
                    put("notes", e.notes)
                    put("isPinned", e.isPinned)
                    put("bloodGroup", e.bloodGroup)
                    put("fatherOrSpouseName", e.fatherOrSpouseName)
                    put("dateOfExit", e.dateOfExit)
                    put("exitReason", e.exitReason)
                    put("epfoExitMarked", e.epfoExitMarked)
                    put("epfoExitDate", e.epfoExitDate)
                    put("esicExitMarked", e.esicExitMarked)
                    put("esicExitDate", e.esicExitDate)
                    put("lastTransferDate", e.lastTransferDate)
                    put("skillLevelId", e.skillLevelId)
                    put("skillLevelName", e.skillLevelName)
                })
            }
        })

        root.put("attendance", JSONArray().apply {
            attendance.forEach { a ->
                put(JSONObject().apply {
                    put("id", a.id)
                    put("firmId", a.firmId)
                    put("firmName", a.firmName)
                    put("siteLocation", a.siteLocation)
                    put("employeeId", a.employeeId)
                    put("employeeName", a.employeeName)
                    put("empCode", a.empCode)
                    put("monthYear", a.monthYear)
                    put("totalWorkingDays", a.totalWorkingDays)
                    put("presentDays", a.presentDays)
                    put("otDays", a.otDays)
                    put("otHours", a.otHours)
                    put("pieceUnits", a.pieceUnits)
                    put("pieceRate", a.pieceRate)
                    put("actualAdvance", a.actualAdvance)
                    put("actualOtherDeduction", a.actualOtherDeduction)
                    put("complianceAdvance", a.complianceAdvance)
                    put("complianceOtherDeduction", a.complianceOtherDeduction)
                    put("advanceCarryForward", a.advanceCarryForward)
                    put("remarks", a.remarks)
                })
            }
        })

        root.put("salarySlips", JSONArray().apply {
            salarySlips.forEach { sl ->
                put(JSONObject().apply {
                    put("id", sl.id)
                    put("firmId", sl.firmId)
                    put("firmName", sl.firmName)
                    put("sheetType", sl.sheetType)
                    put("employeeId", sl.employeeId)
                    put("employeeName", sl.employeeName)
                    put("empCode", sl.empCode)
                    put("designation", sl.designation)
                    put("siteLocation", sl.siteLocation)
                    put("employeeMobile", sl.employeeMobile)
                    put("aadhaarMasked", sl.aadhaarMasked)
                    put("panNumber", sl.panNumber)
                    put("bankSummary", sl.bankSummary)
                    put("monthYear", sl.monthYear)
                    put("periodLabel", sl.periodLabel)
                    put("totalWorkingDays", sl.totalWorkingDays)
                    put("daysPresent", sl.daysPresent)
                    put("otDays", sl.otDays)
                    put("overtimeHours", sl.overtimeHours)
                    put("dailyRateUsed", sl.dailyRateUsed)
                    put("basicSalary", sl.basicSalary)
                    put("hra", sl.hra)
                    put("conveyanceAllowance", sl.conveyanceAllowance)
                    put("overtimePay", sl.overtimePay)
                    put("bonus", sl.bonus)
                    put("otherEarnings", sl.otherEarnings)
                    put("pfDeduction", sl.pfDeduction)
                    put("esiDeduction", sl.esiDeduction)
                    put("ptrcDeduction", sl.ptrcDeduction)
                    put("mlwfDeduction", sl.mlwfDeduction)
                    put("employerPf", sl.employerPf)
                    put("employerEsic", sl.employerEsic)
                    put("employerMlwf", sl.employerMlwf)
                    put("advanceDeduction", sl.advanceDeduction)
                    put("carryForwardAdvance", sl.carryForwardAdvance)
                    put("otherDeductions", sl.otherDeductions)
                    put("grossEarnings", sl.grossEarnings)
                    put("totalDeductions", sl.totalDeductions)
                    put("netPay", sl.netPay)
                    put("paymentStatus", sl.paymentStatus)
                    put("paymentMode", sl.paymentMode)
                    put("paymentDate", sl.paymentDate)
                    put("languageCode", sl.languageCode)
                    put("remarks", sl.remarks)
                })
            }
        })

        root.put("advances", JSONArray().apply {
            advances.forEach { ad ->
                put(JSONObject().apply {
                    put("id", ad.id)
                    put("employeeId", ad.employeeId)
                    put("employeeName", ad.employeeName)
                    put("firmId", ad.firmId)
                    put("siteLocation", ad.siteLocation)
                    put("monthYear", ad.monthYear)
                    put("entryDate", ad.entryDate)
                    put("type", ad.type)
                    put("amount", ad.amount)
                    put("paymentMode", ad.paymentMode)
                    put("sourceSlipId", ad.sourceSlipId)
                    put("note", ad.note)
                })
            }
        })

        root.put("siteExpenses", JSONArray().apply {
            siteExpenses.forEach { ex ->
                put(JSONObject().apply {
                    put("id", ex.id)
                    put("firmId", ex.firmId)
                    put("siteLocation", ex.siteLocation)
                    put("monthYear", ex.monthYear)
                    put("expenseDate", ex.expenseDate)
                    put("category", ex.category)
                    put("amount", ex.amount)
                    put("note", ex.note)
                })
            }
        })

        root.put("monthlyBillings", JSONArray().apply {
            monthlyBillings.forEach { mb ->
                put(JSONObject().apply {
                    put("id", mb.id)
                    put("firmId", mb.firmId)
                    put("siteLocation", mb.siteLocation)
                    put("monthYear", mb.monthYear)
                    put("serviceChargePercent", mb.serviceChargePercent)
                    put("clientBillAmount", mb.clientBillAmount)
                    put("notes", mb.notes)
                })
            }
        })

        root.put("employeeDocs", JSONArray().apply {
            docsToInclude.forEach { d ->
                put(JSONObject().apply {
                    put("id", d.id)
                    put("employeeId", d.employeeId)
                    put("docType", d.docType)
                    put("imageBase64", d.imageBase64)
                    put("note", d.note)
                })
            }
        })

        root.put("gstBillingJson", gstRepo.exportBackupJson(gstSnapshot))

        val totalRecords = firms.size + skillLevels.size + deductionConfigs.size +
            employees.size + attendance.size + salarySlips.size + advances.size +
            siteExpenses.size + monthlyBillings.size + docsToInclude.size +
            gstSnapshot.documents.size + gstSnapshot.parties.size + gstSnapshot.items.size
        return root.toString() to totalRecords
    }

    suspend fun writeBackupToUri(context: Context, uri: Uri, jsonText: String): Result<Long> =
        withContext(Dispatchers.IO) {
            try {
                val bytes = jsonText.toByteArray(Charsets.UTF_8)
                val out = context.contentResolver.openOutputStream(uri, "wt")
                    ?: return@withContext Result.failure(IllegalStateException("Could not open selected location."))
                out.use {
                    it.write(bytes)
                    it.flush()
                }
                Result.success(bytes.size.toLong())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun readBackupFromUri(context: Context, uri: Uri): Result<BackupPreview> =
        withContext(Dispatchers.IO) {
            try {
                val input = context.contentResolver.openInputStream(uri)
                    ?: return@withContext Result.failure(IllegalStateException("Could not read selected file."))
                val raw = input.bufferedReader(Charsets.UTF_8).use { it.readText() }
                parsePreview(raw)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun parsePreview(rawJson: String): Result<BackupPreview> {
        return try {
            val root = JSONObject(rawJson)
            val meta = root.optJSONObject("meta")
                ?: return Result.failure(IllegalArgumentException("Not a valid CrewBook full backup file."))
            if (meta.optString("format") != FORMAT_ID) {
                return Result.failure(IllegalArgumentException("Unsupported backup format. Select a CrewBook-Backup JSON file."))
            }
            val gstRaw = root.optString("gstBillingJson", "")
            Result.success(
                BackupPreview(
                    appVersion = meta.optString("appVersion", "?"),
                    versionCode = meta.optInt("versionCode", 0),
                    createdAtMs = meta.optLong("createdAtMs", 0L),
                    userEmail = meta.optString("userEmail", ""),
                    includePhotos = meta.optBoolean("includePhotos", false),
                    firmCount = root.optJSONArray("firms")?.length() ?: 0,
                    skillCount = root.optJSONArray("skillLevels")?.length() ?: 0,
                    employeeCount = root.optJSONArray("employees")?.length() ?: 0,
                    attendanceCount = root.optJSONArray("attendance")?.length() ?: 0,
                    slipCount = root.optJSONArray("salarySlips")?.length() ?: 0,
                    advanceCount = root.optJSONArray("advances")?.length() ?: 0,
                    expenseCount = root.optJSONArray("siteExpenses")?.length() ?: 0,
                    billingCount = root.optJSONArray("monthlyBillings")?.length() ?: 0,
                    deductionCount = root.optJSONArray("deductionConfigs")?.length() ?: 0,
                    docCount = root.optJSONArray("employeeDocs")?.length() ?: 0,
                    hasGstBackup = gstRaw.isNotBlank(),
                    rawJson = rawJson
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Backup file could not be read: ${e.message}"))
        }
    }

    suspend fun restoreBackup(
        userId: String,
        preview: BackupPreview,
        repo: CrewBookRepository,
        gstRepo: GstBillingRepository,
        existingAttendanceIds: Set<String>
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val root = JSONObject(preview.rawJson)
            var restored = 0

            root.optJSONArray("firms")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").trim()
                    if (id.isEmpty()) continue
                    val res = repo.saveBusinessProfile(
                        userId, id,
                        BusinessProfile(
                            id = id,
                            userId = userId,
                            companyName = o.optString("companyName"),
                            shortCode = o.optString("shortCode"),
                            ownerName = o.optString("ownerName"),
                            phone = o.optString("phone"),
                            email = o.optString("email"),
                            address = o.optString("address"),
                            gstNumber = o.optString("gstNumber"),
                            panNumber = o.optString("panNumber"),
                            sitesCsv = o.optString("sitesCsv"),
                            defaultSlipFooter = o.optString("defaultSlipFooter")
                        )
                    )
                    if (res.isSuccess) restored++
                }
            }

            root.optJSONArray("skillLevels")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val res = repo.saveSkillLevel(
                        userId,
                        SkillLevel(
                            id = o.optString("id"),
                            userId = userId,
                            firmId = o.optString("firmId"),
                            siteLocation = o.optString("siteLocation"),
                            name = o.optString("name"),
                            shortCode = o.optString("shortCode"),
                            actualDailyRate = o.optDouble("actualDailyRate", 0.0),
                            actualOtHourlyRate = o.optDouble("actualOtHourlyRate", 0.0),
                            complianceDailyRate = o.optDouble("complianceDailyRate", 0.0),
                            complianceOtHourlyRate = o.optDouble("complianceOtHourlyRate", 0.0),
                            sortOrder = o.optInt("sortOrder", 0),
                            notes = o.optString("notes"),
                            complianceBreakup = ComplianceWageBreakup(
                                basic = o.optDouble("compBasic", 0.0),
                                da = o.optDouble("compDa", 0.0),
                                hra = o.optDouble("compHra", 0.0),
                                teaCanteen = o.optDouble("compTeaCanteen", 0.0),
                                conveyance = o.optDouble("compConveyance", 0.0),
                                washing = o.optDouble("compWashing", 0.0),
                                leaveWithWages = o.optDouble("compLeaveWithWages", 0.0)
                            )
                        )
                    )
                    if (res.isSuccess) restored++
                }
            }

            root.optJSONArray("deductionConfigs")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val res = repo.saveDeductionConfig(
                        userId,
                        DeductionConfig(
                            id = o.optString("id"),
                            userId = userId,
                            firmId = o.optString("firmId"),
                            sheetType = o.optString("sheetType"),
                            pfEnabled = o.optBoolean("pfEnabled", true),
                            pfPercent = o.optDouble("pfPercent", 12.0),
                            pfEmployerPercent = o.optDouble("pfEmployerPercent", 12.0),
                            pfWageCap = o.optDouble("pfWageCap", 25000.0),
                            esicEnabled = o.optBoolean("esicEnabled", true),
                            esicPercent = o.optDouble("esicPercent", 0.75),
                            esicEmployerPercent = o.optDouble("esicEmployerPercent", 3.25),
                            esicWageCap = o.optDouble("esicWageCap", 21000.0),
                            esicDailyExemptWage = o.optDouble("esicDailyExemptWage", 176.0),
                            ptrcEnabled = o.optBoolean("ptrcEnabled", true),
                            ptrcMode = o.optString("ptrcMode", "SLAB"),
                            ptrcFixedAmount = o.optDouble("ptrcFixedAmount", 200.0),
                            ptrcSlabLow = o.optDouble("ptrcSlabLow", 7500.0),
                            ptrcSlabMid = o.optDouble("ptrcSlabMid", 10000.0),
                            ptrcSlabMidAmt = o.optDouble("ptrcSlabMidAmt", 175.0),
                            ptrcSlabHighAmt = o.optDouble("ptrcSlabHighAmt", 200.0),
                            ptrcFebAmount = o.optDouble("ptrcFebAmount", 300.0),
                            ptrcFemaleExemption = o.optDouble("ptrcFemaleExemption", 25000.0),
                            mlwfEnabled = o.optBoolean("mlwfEnabled", true),
                            mlwfEmployeeAmount = o.optDouble("mlwfEmployeeAmount", 25.0),
                            mlwfEmployerAmount = o.optDouble("mlwfEmployerAmount", 75.0),
                            hoursPerDay = o.optDouble("hoursPerDay", 8.0),
                            otMultiplier = o.optDouble("otMultiplier", 1.0),
                            serviceChargePercent = o.optDouble("serviceChargePercent", 0.0)
                        )
                    )
                    if (res.isSuccess) restored++
                }
            }

            root.optJSONArray("employees")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val res = repo.saveEmployee(
                        userId,
                        Employee(
                            id = o.optString("id"),
                            userId = userId,
                            firmId = o.optString("firmId"),
                            firmName = o.optString("firmName"),
                            empCode = o.optString("empCode"),
                            fullName = o.optString("fullName"),
                            designation = o.optString("designation"),
                            department = o.optString("department"),
                            siteLocation = o.optString("siteLocation"),
                            employmentStatus = o.optString("employmentStatus", "ACTIVE"),
                            dateOfJoining = o.optString("dateOfJoining"),
                            dateOfBirth = o.optString("dateOfBirth"),
                            gender = o.optString("gender"),
                            mobileNumber = o.optString("mobileNumber"),
                            emergencyContact = o.optString("emergencyContact"),
                            aadhaarNumber = o.optString("aadhaarNumber"),
                            panNumber = o.optString("panNumber"),
                            uanNumber = o.optString("uanNumber"),
                            esiNumber = o.optString("esiNumber"),
                            bankName = o.optString("bankName"),
                            bankAccountNumber = o.optString("bankAccountNumber"),
                            ifscCode = o.optString("ifscCode"),
                            address = o.optString("address"),
                            baseMonthlySalary = o.optDouble("baseMonthlySalary", 0.0),
                            hraAmount = o.optDouble("hraAmount", 0.0),
                            otherAllowance = o.optDouble("otherAllowance", 0.0),
                            actualDailyRate = o.optDouble("actualDailyRate", 0.0),
                            actualOtHourlyRate = o.optDouble("actualOtHourlyRate", 0.0),
                            complianceDailyRate = o.optDouble("complianceDailyRate", 0.0),
                            complianceOtHourlyRate = o.optDouble("complianceOtHourlyRate", 0.0),
                            pfApplicable = o.optBoolean("pfApplicable", true),
                            esicApplicable = o.optBoolean("esicApplicable", true),
                            ptrcApplicable = o.optBoolean("ptrcApplicable", true),
                            mlwfApplicable = o.optBoolean("mlwfApplicable", true),
                            actualPfPctOverride = o.optDouble("actualPfPctOverride", -1.0),
                            actualEsicPctOverride = o.optDouble("actualEsicPctOverride", -1.0),
                            actualPtrcOverride = o.optDouble("actualPtrcOverride", -1.0),
                            actualMlwfOverride = o.optDouble("actualMlwfOverride", -1.0),
                            compPfPctOverride = o.optDouble("compPfPctOverride", -1.0),
                            compEsicPctOverride = o.optDouble("compEsicPctOverride", -1.0),
                            compPtrcOverride = o.optDouble("compPtrcOverride", -1.0),
                            compMlwfOverride = o.optDouble("compMlwfOverride", -1.0),
                            photoBase64 = o.optString("photoBase64"),
                            notes = o.optString("notes"),
                            isPinned = o.optBoolean("isPinned", false),
                            bloodGroup = o.optString("bloodGroup"),
                            fatherOrSpouseName = o.optString("fatherOrSpouseName"),
                            dateOfExit = o.optString("dateOfExit"),
                            exitReason = o.optString("exitReason"),
                            epfoExitMarked = o.optBoolean("epfoExitMarked", false),
                            epfoExitDate = o.optString("epfoExitDate"),
                            esicExitMarked = o.optBoolean("esicExitMarked", false),
                            esicExitDate = o.optString("esicExitDate"),
                            lastTransferDate = o.optString("lastTransferDate"),
                            skillLevelId = o.optString("skillLevelId"),
                            skillLevelName = o.optString("skillLevelName")
                        )
                    )
                    if (res.isSuccess) restored++
                }
            }

            root.optJSONArray("attendance")?.let { arr ->
                val batch = mutableListOf<AttendanceEntry>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    batch.add(
                        AttendanceEntry(
                            id = o.optString("id"),
                            userId = userId,
                            firmId = o.optString("firmId"),
                            firmName = o.optString("firmName"),
                            siteLocation = o.optString("siteLocation"),
                            employeeId = o.optString("employeeId"),
                            employeeName = o.optString("employeeName"),
                            empCode = o.optString("empCode"),
                            monthYear = o.optString("monthYear"),
                            totalWorkingDays = o.optDouble("totalWorkingDays", 26.0),
                            presentDays = o.optDouble("presentDays", 0.0),
                            otDays = o.optDouble("otDays", 0.0),
                            otHours = o.optDouble("otHours", 0.0),
                            pieceUnits = o.optDouble("pieceUnits", 0.0),
                            pieceRate = o.optDouble("pieceRate", 0.0),
                            actualAdvance = o.optDouble("actualAdvance", 0.0),
                            actualOtherDeduction = o.optDouble("actualOtherDeduction", 0.0),
                            complianceAdvance = o.optDouble("complianceAdvance", 0.0),
                            complianceOtherDeduction = o.optDouble("complianceOtherDeduction", 0.0),
                            advanceCarryForward = o.optDouble("advanceCarryForward", 0.0),
                            remarks = o.optString("remarks")
                        )
                    )
                }
                if (batch.isNotEmpty()) {
                    repo.saveAttendanceBatch(userId, batch, existingAttendanceIds)
                        .onSuccess { count -> restored += count }
                }
            }

            root.optJSONArray("salarySlips")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val res = repo.saveSalarySlip(
                        userId,
                        SalarySlip(
                            id = o.optString("id"),
                            userId = userId,
                            firmId = o.optString("firmId"),
                            firmName = o.optString("firmName"),
                            sheetType = o.optString("sheetType", "ACTUAL"),
                            employeeId = o.optString("employeeId"),
                            employeeName = o.optString("employeeName"),
                            empCode = o.optString("empCode"),
                            designation = o.optString("designation"),
                            siteLocation = o.optString("siteLocation"),
                            employeeMobile = o.optString("employeeMobile"),
                            aadhaarMasked = o.optString("aadhaarMasked"),
                            panNumber = o.optString("panNumber"),
                            bankSummary = o.optString("bankSummary"),
                            monthYear = o.optString("monthYear"),
                            periodLabel = o.optString("periodLabel"),
                            totalWorkingDays = o.optDouble("totalWorkingDays", 30.0),
                            daysPresent = o.optDouble("daysPresent", 30.0),
                            otDays = o.optDouble("otDays", 0.0),
                            overtimeHours = o.optDouble("overtimeHours", 0.0),
                            dailyRateUsed = o.optDouble("dailyRateUsed", 0.0),
                            basicSalary = o.optDouble("basicSalary", 0.0),
                            hra = o.optDouble("hra", 0.0),
                            conveyanceAllowance = o.optDouble("conveyanceAllowance", 0.0),
                            overtimePay = o.optDouble("overtimePay", 0.0),
                            bonus = o.optDouble("bonus", 0.0),
                            otherEarnings = o.optDouble("otherEarnings", 0.0),
                            pfDeduction = o.optDouble("pfDeduction", 0.0),
                            esiDeduction = o.optDouble("esiDeduction", 0.0),
                            ptrcDeduction = o.optDouble("ptrcDeduction", 0.0),
                            mlwfDeduction = o.optDouble("mlwfDeduction", 0.0),
                            employerPf = o.optDouble("employerPf", 0.0),
                            employerEsic = o.optDouble("employerEsic", 0.0),
                            employerMlwf = o.optDouble("employerMlwf", 0.0),
                            advanceDeduction = o.optDouble("advanceDeduction", 0.0),
                            carryForwardAdvance = o.optDouble("carryForwardAdvance", 0.0),
                            otherDeductions = o.optDouble("otherDeductions", 0.0),
                            grossEarnings = o.optDouble("grossEarnings", 0.0),
                            totalDeductions = o.optDouble("totalDeductions", 0.0),
                            netPay = o.optDouble("netPay", 0.0),
                            paymentStatus = o.optString("paymentStatus", "PAID"),
                            paymentMode = o.optString("paymentMode", "Bank Transfer"),
                            paymentDate = o.optString("paymentDate"),
                            languageCode = o.optString("languageCode", "EN"),
                            remarks = o.optString("remarks")
                        )
                    )
                    if (res.isSuccess) restored++
                }
            }

            root.optJSONArray("advances")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val res = repo.saveAdvanceEntry(
                        userId,
                        AdvanceEntry(
                            id = o.optString("id"),
                            userId = userId,
                            employeeId = o.optString("employeeId"),
                            employeeName = o.optString("employeeName"),
                            firmId = o.optString("firmId"),
                            siteLocation = o.optString("siteLocation"),
                            monthYear = o.optString("monthYear"),
                            entryDate = o.optString("entryDate"),
                            type = o.optString("type", "ADVANCE"),
                            amount = o.optDouble("amount", 0.0),
                            paymentMode = o.optString("paymentMode", "Cash"),
                            sourceSlipId = o.optString("sourceSlipId"),
                            note = o.optString("note")
                        )
                    )
                    if (res.isSuccess) restored++
                }
            }

            root.optJSONArray("siteExpenses")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val res = repo.saveSiteExpense(
                        userId,
                        SiteExpense(
                            id = o.optString("id"),
                            userId = userId,
                            firmId = o.optString("firmId"),
                            siteLocation = o.optString("siteLocation"),
                            monthYear = o.optString("monthYear"),
                            expenseDate = o.optString("expenseDate"),
                            category = o.optString("category", "Misc"),
                            amount = o.optDouble("amount", 0.0),
                            note = o.optString("note")
                        )
                    )
                    if (res.isSuccess) restored++
                }
            }

            root.optJSONArray("monthlyBillings")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val res = repo.saveMonthlyBilling(
                        userId,
                        MonthlyBilling(
                            id = o.optString("id"),
                            userId = userId,
                            firmId = o.optString("firmId"),
                            siteLocation = o.optString("siteLocation"),
                            monthYear = o.optString("monthYear"),
                            serviceChargePercent = o.optDouble("serviceChargePercent", 0.0),
                            clientBillAmount = o.optDouble("clientBillAmount", 0.0),
                            notes = o.optString("notes")
                        )
                    )
                    if (res.isSuccess) restored++
                }
            }

            root.optJSONArray("employeeDocs")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val b64 = o.optString("imageBase64")
                    if (b64.isBlank()) continue
                    val res = repo.saveEmployeeDoc(
                        userId = userId,
                        employeeId = o.optString("employeeId"),
                        docType = EmployeeDocType.fromRaw(o.optString("docType")),
                        imageBase64 = b64,
                        note = o.optString("note")
                    )
                    if (res.isSuccess) restored++
                }
            }

            val gstJson = root.optString("gstBillingJson", "")
            if (gstJson.isNotBlank()) {
                gstRepo.importBackupJson(userId, gstJson).onSuccess { count ->
                    restored += count
                }
            }

            Result.success(restored)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun shareBackupFile(context: Context, jsonText: String, fileName: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val dir = File(context.cacheDir, "backups").apply { mkdirs() }
                val file = File(dir, fileName)
                file.writeText(jsonText, Charsets.UTF_8)
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, fileName)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                withContext(Dispatchers.Main) {
                    context.startActivity(
                        Intent.createChooser(intent, "Save or Share CrewBook Backup")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
