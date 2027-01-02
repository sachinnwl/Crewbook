package com.example.data.firestore

import android.content.Context
import com.example.R
import com.example.data.model.AdvanceEntry
import com.example.data.model.AdvanceType
import com.example.data.model.AttendanceEntry
import com.example.data.model.BusinessProfile
import com.example.data.model.Candidate
import com.example.data.model.CandidateStage
import com.example.data.model.ComplianceWageBreakup
import com.example.data.model.DeductionConfig
import com.example.data.model.DefaultFirms
import com.example.data.model.DefaultSites
import com.example.data.model.Employee
import com.example.data.model.EmployeeDoc
import com.example.data.model.EmployeeDocType
import com.example.data.model.EmploymentStatus
import com.example.data.model.JobRequisition
import com.example.data.model.MonthlyBilling
import com.example.data.model.PaymentStatus
import com.example.data.model.PayrollFormatters
import com.example.data.model.PpeIssue
import com.example.data.model.PpeStatus
import com.example.data.model.RequisitionStatus
import com.example.data.model.RequisitionUrgency
import com.example.data.model.DefaultSkillLevels
import com.example.data.model.SalarySheetType
import com.example.data.model.SalarySlip
import com.example.data.model.SiteExpense
import com.example.data.model.SkillLevel
import com.example.util.AllInOneCommitSummary
import com.example.util.AttendanceImportEngine
import com.example.util.AttendanceImportResult
import com.example.util.AttendanceUploadMode
import com.example.util.BankImportResult
import com.example.util.BankTransferEngine
import com.example.util.EcrParser
import com.example.util.ImportPreviewRow
import com.example.util.ImportTabKind
import com.example.util.ParsedAttendanceRow
import com.example.util.ParsedBankRow
import com.example.util.ParsedEcrEntry
import com.example.util.ParsedRateRow
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.WriteBatch
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class EcrImportResult(
    val createdCount: Int,
    val updatedCount: Int,
    val skippedCount: Int
)

data class RateImportResult(
    val updatedCount: Int,
    val unmatchedCount: Int
)

class CrewBookRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireMatchingUid(expectedUid: String): String {
        val currentUid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to save your data.")
        check(currentUid == expectedUid) { "Active account changed; please try again." }
        return currentUid
    }

    fun observeFirms(userId: String): Flow<List<BusinessProfile>> =
        db.collection("users").document(userId).collection("profile")
            .snapshots()
            .map { snapshot ->
                val docs = snapshot.toObjects(
                    BusinessProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                val mergedByCanonical = linkedMapOf<String, BusinessProfile>()
                docs.forEach { doc ->
                    if (doc.id == LEGACY_PROFILE_DOC_ID || doc.id == SKILL_REGISTRY_PROFILE_ID || doc.id == AI_BRIEFING_PROFILE_ID || doc.id.startsWith("cb_gst_")) return@forEach
                    val canonicalId = canonicalizeFirmId(doc.id, doc.companyName)
                    val prev = mergedByCanonical[canonicalId]
                    if (prev == null) {
                        mergedByCanonical[canonicalId] = doc.copy(id = canonicalId)
                    } else {
                        val isCurrentCanonical = doc.id == canonicalId
                        val winner = if (isCurrentCanonical) doc else prev
                        val loser = if (isCurrentCanonical) prev else doc
                        mergedByCanonical[canonicalId] = winner.copy(
                            id = canonicalId,
                            companyName = winner.companyName.ifBlank { loser.companyName },
                            shortCode = winner.shortCode.ifBlank { loser.shortCode },
                            ownerName = winner.ownerName.ifBlank { loser.ownerName },
                            phone = winner.phone.ifBlank { loser.phone },
                            email = winner.email.ifBlank { loser.email },
                            address = winner.address.ifBlank { loser.address },
                            gstNumber = winner.gstNumber.ifBlank { loser.gstNumber },
                            panNumber = winner.panNumber.ifBlank { loser.panNumber },
                            sitesCsv = DefaultSites.toCsv(
                                DefaultSites.parseCsv(winner.sitesCsv) + DefaultSites.parseCsv(loser.sitesCsv)
                            ),
                            defaultSlipFooter = winner.defaultSlipFooter.ifBlank { loser.defaultSlipFooter }
                        )
                    }
                }
                val orderedDefaults = DefaultFirms.list.map { defaultFirm ->
                    mergedByCanonical[defaultFirm.id]?.let { existing ->
                        existing.copy(
                            id = defaultFirm.id,
                            companyName = existing.companyName.ifBlank { defaultFirm.companyName },
                            shortCode = existing.shortCode.ifBlank { defaultFirm.shortCode },
                            sitesCsv = DefaultSites.toCsv(
                                DefaultSites.parseCsv(defaultFirm.sitesCsv) + DefaultSites.parseCsv(existing.sitesCsv)
                            )
                        )
                    } ?: defaultFirm.copy(userId = userId)
                }
                val extras = mergedByCanonical.values.filter { doc ->
                    doc.id != DefaultFirms.UTILITY_ID && doc.id != DefaultFirms.VEDANT_ID
                }.distinctBy { it.companyName.trim().lowercase(Locale.US) }
                orderedDefaults + extras
            }
            .catch { error ->
                logIfActiveFirestoreError(error, OperationType.LIST, "users/$userId/profile", userId)
                throw error
            }

    fun observeDeductionConfigs(userId: String): Flow<List<DeductionConfig>> =
        db.collection("users").document(userId).collection("deduction_configs")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    DeductionConfig::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                logIfActiveFirestoreError(error, OperationType.LIST, "users/$userId/deduction_configs", userId)
                throw error
            }

    fun observeAttendance(userId: String): Flow<List<AttendanceEntry>> =
        db.collection("users").document(userId).collection("attendance_entries")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    AttendanceEntry::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                logIfActiveFirestoreError(error, OperationType.LIST, "users/$userId/attendance_entries", userId)
                throw error
            }

    fun observeMonthlyBilling(userId: String): Flow<List<MonthlyBilling>> =
        db.collection("users").document(userId).collection("monthly_billing")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    MonthlyBilling::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                logIfActiveFirestoreError(error, OperationType.LIST, "users/$userId/monthly_billing", userId)
                throw error
            }

    suspend fun ensureDefaultFirmsSeeded(userId: String): Result<Unit> {
        val path = "users/$userId/profile"
        return try {
            val uid = requireMatchingUid(userId)
            val profileCol = db.collection("users").document(uid).collection("profile")
            val existingDocs = profileCol.get().await().documents.map { it.id }.toSet()
            val batch = db.batch()
            var needsCommit = false
            DefaultFirms.list.forEach { firm ->
                if (!existingDocs.contains(firm.id)) {
                    val docRef = profileCol.document(firm.id)
                    batch.set(
                        docRef,
                        mapOf(
                            "userId" to uid,
                            "companyName" to firm.companyName,
                            "shortCode" to firm.shortCode,
                            "ownerName" to "",
                            "phone" to "",
                            "email" to (auth.currentUser?.email.orEmpty()),
                            "address" to "",
                            "gstNumber" to "",
                            "panNumber" to "",
                            "sitesCsv" to firm.sitesCsv,
                            "defaultSlipFooter" to firm.defaultSlipFooter,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    needsCommit = true
                }
            }
            if (needsCommit) {
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeEmployees(userId: String): Flow<List<Employee>> {
        val rawEmployeesFlow = db.collection("users").document(userId).collection("employees")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(Employee::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logIfActiveFirestoreError(error, OperationType.LIST, "users/$userId/employees", userId)
                throw error
            }
        return combine(rawEmployeesFlow, observeSkillRegistry(userId)) { employees, registry ->
            val skillsById = registry.skills.associateBy { it.id }
            employees.map { emp ->
                val regSkillId = registry.assignments[emp.id]
                if (emp.skillLevelId.isBlank() && !regSkillId.isNullOrBlank()) {
                    val resolvedName = skillsById[regSkillId]?.name ?: emp.skillLevelName
                    emp.copy(skillLevelId = regSkillId, skillLevelName = resolvedName)
                } else {
                    emp
                }
            }.sortedWith(
                compareBy(
                    { it.statusEnum.ordinal },
                    { it.siteLocation.ifBlank { "ZZZ" }.lowercase(Locale.US) },
                    { it.fullName.lowercase(Locale.US) }
                )
            )
        }
    }

    fun observeSalarySlips(userId: String): Flow<List<SalarySlip>> =
        db.collection("users").document(userId).collection("salary_slips")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(SalarySlip::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(
                        compareByDescending<SalarySlip> { it.monthYear }
                            .thenByDescending { it.createdAt?.seconds ?: 0L }
                    )
            }
            .catch { error ->
                logIfActiveFirestoreError(error, OperationType.LIST, "users/$userId/salary_slips", userId)
                throw error
            }

    suspend fun saveBusinessProfile(userId: String, firmId: String, profile: BusinessProfile): Result<Unit> {
        val targetId = firmId.ifBlank { DefaultFirms.UTILITY_ID }
        val docPath = "users/$userId/profile/$targetId"
        return try {
            val uid = requireMatchingUid(userId)
            val company = profile.companyName.trim()
            require(company.isNotEmpty() && company.length <= 120) { "Company name is required (max 120 characters)." }

            val docRef = db.collection("users").document(uid).collection("profile").document(targetId)
            val existing = docRef.get().await()

            val updatePayload = mapOf(
                "companyName" to company,
                "shortCode" to profile.shortCode.trim().uppercase(Locale.US).take(12),
                "ownerName" to profile.ownerName.trim().take(100),
                "phone" to profile.phone.trim().take(20),
                "email" to profile.email.trim().take(120),
                "address" to profile.address.trim().take(250),
                "gstNumber" to profile.gstNumber.trim().uppercase(Locale.US).take(20),
                "panNumber" to profile.panNumber.trim().uppercase(Locale.US).take(15),
                "sitesCsv" to DefaultSites.toCsv(DefaultSites.parseCsv(profile.sitesCsv)),
                "defaultSlipFooter" to profile.defaultSlipFooter.trim().take(250),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            if (existing.exists()) {
                docRef.update(updatePayload).await()
            } else {
                val createPayload = updatePayload.toMutableMap().apply {
                    put("userId", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                }
                docRef.set(createPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteBusinessProfile(userId: String, firmId: String): Result<Unit> {
        val targetId = firmId.trim()
        if (targetId.isBlank()) return Result.failure(IllegalArgumentException("Invalid firm ID."))
        val docPath = "users/$userId/profile/$targetId"
        return try {
            val uid = requireMatchingUid(userId)
            db.collection("users").document(uid).collection("profile").document(targetId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addSiteToFirm(userId: String, firm: BusinessProfile, newSite: String): Result<Unit> {
        val clean = DefaultSites.canonicalSiteName(newSite)
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Site name cannot be empty."))
        val targetFirmId = canonicalizeFirmId(firm.id, firm.companyName)
        val updatedSites = (DefaultSites.parseCsv(firm.sitesCsv) + clean).distinctBy { it.lowercase(Locale.US) }
        return saveBusinessProfile(
            userId = userId,
            firmId = targetFirmId,
            profile = firm.copy(id = targetFirmId, sitesCsv = DefaultSites.toCsv(updatedSites))
        )
    }

    suspend fun saveDeductionConfig(userId: String, config: DeductionConfig): Result<Unit> {
        val docId = DeductionConfig.docIdFor(config.firmId, config.sheetTypeEnum)
        val docPath = "users/$userId/deduction_configs/$docId"
        return try {
            val uid = requireMatchingUid(userId)
            val docRef = db.collection("users").document(uid).collection("deduction_configs").document(docId)
            val existing = docRef.get().await()

            val fields = mapOf(
                "firmId" to config.firmId.ifBlank { DefaultFirms.UTILITY_ID },
                "sheetType" to config.sheetTypeEnum.name,
                "pfEnabled" to config.pfEnabled,
                "pfPercent" to config.pfPercent.coerceIn(0.0, 100.0),
                "pfEmployerPercent" to config.pfEmployerPercent.coerceIn(0.0, 100.0),
                "pfWageCap" to config.pfWageCap.coerceAtLeast(0.0),
                "pfStrictComplianceOnly" to config.pfStrictComplianceOnly,
                "pfComponentsCsv" to config.pfComponentsCsv.ifBlank { DeductionConfig.DEFAULT_PF_COMPONENTS },
                "esicEnabled" to config.esicEnabled,
                "esicPercent" to config.esicPercent.coerceIn(0.0, 100.0),
                "esicEmployerPercent" to config.esicEmployerPercent.coerceIn(0.0, 100.0),
                "esicWageCap" to config.esicWageCap.coerceAtLeast(0.0),
                "esicDailyExemptWage" to config.esicDailyExemptWage.coerceAtLeast(0.0),
                "esiComponentsCsv" to config.esiComponentsCsv.ifBlank { DeductionConfig.DEFAULT_ESI_COMPONENTS },
                "applyFiftyPctWageRule" to config.applyFiftyPctWageRule,
                "customComponentsJson" to config.customComponentsJson,
                "ptrcEnabled" to config.ptrcEnabled,
                "ptrcMode" to if (config.ptrcMode.equals("FIXED", ignoreCase = true)) "FIXED" else "SLAB",
                "ptrcFixedAmount" to config.ptrcFixedAmount.coerceAtLeast(0.0),
                "ptrcSlabLow" to config.ptrcSlabLow.coerceAtLeast(0.0),
                "ptrcSlabMid" to config.ptrcSlabMid.coerceAtLeast(0.0),
                "ptrcSlabMidAmt" to config.ptrcSlabMidAmt.coerceAtLeast(0.0),
                "ptrcSlabHighAmt" to config.ptrcSlabHighAmt.coerceAtLeast(0.0),
                "ptrcFebAmount" to config.ptrcFebAmount.coerceAtLeast(0.0),
                "ptrcFemaleExemption" to config.ptrcFemaleExemption.coerceAtLeast(0.0),
                "mlwfEnabled" to config.mlwfEnabled,
                "mlwfEmployeeAmount" to config.mlwfEmployeeAmount.coerceAtLeast(0.0),
                "mlwfEmployerAmount" to config.mlwfEmployerAmount.coerceAtLeast(0.0),
                "hoursPerDay" to config.hoursPerDay.coerceIn(1.0, 24.0),
                "otMultiplier" to config.otMultiplier.coerceIn(0.1, 10.0),
                "serviceChargePercent" to config.serviceChargePercent.coerceIn(0.0, 100.0),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existing.exists()) {
                docRef.update(fields).await()
            } else {
                val createPayload = fields.toMutableMap().apply {
                    put("userId", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                }
                docRef.set(createPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveMonthlyBilling(userId: String, billing: MonthlyBilling): Result<Unit> {
        val docId = MonthlyBilling.docIdFor(billing.firmId, billing.siteLocation, billing.monthYear)
        val docPath = "users/$userId/monthly_billing/$docId"
        return try {
            val uid = requireMatchingUid(userId)
            val docRef = db.collection("users").document(uid).collection("monthly_billing").document(docId)
            val existing = docRef.get().await()
            val fields = mapOf(
                "firmId" to billing.firmId.ifBlank { DefaultFirms.UTILITY_ID },
                "siteLocation" to billing.siteLocation.ifBlank { DefaultSites.ALL_SITES }.take(120),
                "monthYear" to billing.monthYear.trim().take(20),
                "serviceChargePercent" to billing.serviceChargePercent.coerceIn(0.0, 100.0),
                "clientBillAmount" to billing.clientBillAmount.coerceIn(0.0, 100_000_000.0),
                "notes" to billing.notes.trim().take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existing.exists()) {
                docRef.update(fields).await()
            } else {
                val createPayload = fields.toMutableMap().apply {
                    put("userId", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                }
                docRef.set(createPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveAttendanceBatch(
        userId: String,
        entries: List<AttendanceEntry>,
        existingIds: Set<String>
    ): Result<Int> {
        val path = "users/$userId/attendance_entries"
        return try {
            val uid = requireMatchingUid(userId)
            val col = db.collection("users").document(uid).collection("attendance_entries")
            val ops = mutableListOf<(WriteBatch) -> Unit>()

            entries.forEach { entry ->
                if (entry.employeeId.isBlank() || entry.monthYear.isBlank()) return@forEach
                val docId = AttendanceEntry.docIdFor(entry.monthYear, entry.employeeId)
                val ref = col.document(docId)
                val fields = mapOf(
                    "firmId" to entry.firmId.trim().take(128),
                    "firmName" to entry.firmName.trim().take(120),
                    "siteLocation" to entry.siteLocation.trim().take(120),
                    "employeeId" to entry.employeeId.trim().take(128),
                    "employeeName" to entry.employeeName.trim().take(100),
                    "empCode" to entry.empCode.trim().take(32),
                    "monthYear" to entry.monthYear.trim().take(20),
                    "totalWorkingDays" to entry.totalWorkingDays.coerceIn(0.0, 31.0),
                    "presentDays" to entry.presentDays.coerceIn(0.0, 31.0),
                    "otDays" to entry.otDays.coerceIn(0.0, 31.0),
                    "otHours" to entry.otHours.coerceIn(0.0, 500.0),
                    "pieceUnits" to entry.pieceUnits.coerceIn(0.0, 1_000_000.0),
                    "pieceRate" to entry.pieceRate.coerceIn(0.0, 100_000.0),
                    "actualAdvance" to entry.actualAdvance.coerceAtLeast(0.0),
                    "actualOtherDeduction" to entry.actualOtherDeduction.coerceAtLeast(0.0),
                    "complianceAdvance" to entry.complianceAdvance.coerceAtLeast(0.0),
                    "complianceOtherDeduction" to entry.complianceOtherDeduction.coerceAtLeast(0.0),
                    "advanceCarryForward" to entry.advanceCarryForward.coerceIn(0.0, 10_000_000.0),
                    "remarks" to entry.remarks.trim().take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (existingIds.contains(docId)) {
                    ops.add { batch -> batch.update(ref, fields) }
                } else {
                    val createMap = fields.toMutableMap().apply {
                        put("userId", uid)
                        put("createdAt", FieldValue.serverTimestamp())
                    }
                    ops.add { batch -> batch.set(ref, createMap) }
                }
            }

            ops.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { it(batch) }
                batch.commit().await()
            }
            Result.success(ops.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveEmployee(userId: String, employee: Employee): Result<String> {
        val isCreate = employee.id.isBlank()
        var docPath = "users/$userId/employees/${employee.id}"
        return try {
            val uid = requireMatchingUid(userId)
            val name = employee.fullName.trim()
            require(name.isNotEmpty() && name.length <= 100) { "Employee full name is required (max 100 characters)." }
            require(employee.baseMonthlySalary in 0.0..10_000_000.0) { "Basic salary must be between 0 and 1,00,00,000." }
            require(employee.photoBase64.length <= 80_000) { "Photo thumbnail is too large." }

            val status = EmploymentStatus.fromRaw(employee.employmentStatus).name
            val collectionRef = db.collection("users").document(uid).collection("employees")
            val docRef = if (isCreate) collectionRef.document() else collectionRef.document(employee.id)
            docPath = docRef.path

            val fields = mapOf(
                "firmId" to employee.firmId.trim().take(128),
                "firmName" to employee.firmName.trim().take(120),
                "empCode" to employee.empCode.trim().take(32),
                "fullName" to name,
                "designation" to employee.designation.trim().take(80),
                "department" to employee.department.trim().take(80),
                "siteLocation" to employee.siteLocation.trim().take(120),
                "employmentStatus" to status,
                "dateOfJoining" to com.example.data.model.PayrollFormatters.normalizeDateToIso(employee.dateOfJoining).take(20),
                "dateOfBirth" to com.example.data.model.PayrollFormatters.normalizeDateToIso(employee.dateOfBirth).take(20),
                "gender" to employee.gender.trim().take(20),
                "mobileNumber" to employee.mobileNumber.trim().take(20),
                "emergencyContact" to employee.emergencyContact.trim().take(20),
                "aadhaarNumber" to employee.aadhaarNumber.filter { it.isDigit() }.take(12),
                "panNumber" to employee.panNumber.trim().uppercase(Locale.US).take(15),
                "uanNumber" to employee.uanNumber.filter { it.isDigit() }.take(20),
                "esiNumber" to employee.esiNumber.trim().take(25),
                "bankName" to employee.bankName.trim().take(80),
                "bankAccountNumber" to employee.bankAccountNumber.trim().take(30),
                "ifscCode" to employee.ifscCode.trim().uppercase(Locale.US).take(15),
                "address" to employee.address.trim().take(250),
                "baseMonthlySalary" to employee.baseMonthlySalary,
                "hraAmount" to employee.hraAmount,
                "otherAllowance" to employee.otherAllowance,
                "actualDailyRate" to employee.actualDailyRate.coerceIn(0.0, 500_000.0),
                "actualOtHourlyRate" to employee.actualOtHourlyRate.coerceIn(0.0, 100_000.0),
                "complianceDailyRate" to employee.complianceDailyRate.coerceIn(0.0, 500_000.0),
                "complianceOtHourlyRate" to employee.complianceOtHourlyRate.coerceIn(0.0, 100_000.0),
                "pfApplicable" to employee.pfApplicable,
                "esicApplicable" to employee.esicApplicable,
                "ptrcApplicable" to employee.ptrcApplicable,
                "mlwfApplicable" to employee.mlwfApplicable,
                "actualPfPctOverride" to employee.actualPfPctOverride,
                "actualEsicPctOverride" to employee.actualEsicPctOverride,
                "actualPtrcOverride" to employee.actualPtrcOverride,
                "actualMlwfOverride" to employee.actualMlwfOverride,
                "compPfPctOverride" to employee.compPfPctOverride,
                "compEsicPctOverride" to employee.compEsicPctOverride,
                "compPtrcOverride" to employee.compPtrcOverride,
                "compMlwfOverride" to employee.compMlwfOverride,
                "photoBase64" to employee.photoBase64,
                "notes" to employee.notes.trim().take(500),
                "isPinned" to employee.isPinned,
                "bloodGroup" to employee.bloodGroup.trim().uppercase(Locale.US).take(10),
                "fatherOrSpouseName" to employee.fatherOrSpouseName.trim().take(100),
                "skillLevelId" to employee.skillLevelId.trim().take(128),
                "skillLevelName" to employee.skillLevelName.trim().take(60),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            var fellBackForSkill = false
            try {
                if (isCreate) {
                    val createPayload = fields.toMutableMap().apply {
                        put("userId", uid)
                        put("createdAt", FieldValue.serverTimestamp())
                    }
                    docRef.set(createPayload).await()
                } else {
                    docRef.update(fields).await()
                }
            } catch (writeErr: Exception) {
                if (!isPermissionDenied(writeErr)) throw writeErr
                fellBackForSkill = true
                val safeFields = fields.toMutableMap().apply {
                    remove("skillLevelId")
                    remove("skillLevelName")
                }
                if (isCreate) {
                    safeFields["userId"] = uid
                    safeFields["createdAt"] = FieldValue.serverTimestamp()
                    docRef.set(safeFields).await()
                } else {
                    docRef.update(safeFields).await()
                }
            }
            if (fellBackForSkill || employee.skillLevelId.isNotBlank()) {
                runCatching {
                    updateSkillRegistryAssignments(uid, mapOf(docRef.id to employee.skillLevelId.trim()))
                }
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun importEcrEmployees(
        userId: String,
        targetFirm: BusinessProfile,
        targetSiteLocation: String,
        entries: List<ParsedEcrEntry>,
        existingEmployees: List<Employee>,
        updateDuplicates: Boolean,
        importGrossWagesAsBase: Boolean
    ): Result<EcrImportResult> {
        val path = "users/$userId/employees"
        return try {
            val uid = requireMatchingUid(userId)
            val empCol = db.collection("users").document(uid).collection("employees")
            val cleanSite = targetSiteLocation.trim().take(120)

            val firmEmployees = existingEmployees.filter {
                it.firmId == targetFirm.id ||
                    (it.firmId.isBlank() && it.firmName.equals(targetFirm.companyName, ignoreCase = true))
            }
            val byUan = firmEmployees.filter { it.uanNumber.isNotBlank() }.associateBy { it.uanNumber }.toMutableMap()
            val byEsi = firmEmployees.filter { it.esiNumber.isNotBlank() }.associateBy { it.esiNumber }.toMutableMap()
            val byName = firmEmployees.associateBy { EcrParser.normalizeName(it.fullName) }.toMutableMap()

            val prefix = targetFirm.shortCode.trim().uppercase(Locale.US).ifEmpty { "CB" }
            var nextNumber = (firmEmployees
                .filter { it.empCode.startsWith(prefix, ignoreCase = true) }
                .mapNotNull { it.empCode.filter { ch -> ch.isDigit() }.toIntOrNull() }
                .maxOrNull() ?: 0) + 1

            var created = 0
            var updated = 0
            var skipped = 0
            val operations = mutableListOf<(WriteBatch) -> Unit>()

            entries.filter { it.selected && it.fullName.isNotBlank() }.forEach { entry ->
                val normName = EcrParser.normalizeName(entry.fullName)
                val match = (if (entry.uanNumber.isNotBlank()) byUan[entry.uanNumber] else null)
                    ?: (if (entry.esiNumber.isNotBlank()) byEsi[entry.esiNumber] else null)
                    ?: byName[normName]

                if (match != null) {
                    if (!updateDuplicates) {
                        skipped++
                        return@forEach
                    }
                    val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
                    if (entry.uanNumber.isNotBlank() && match.uanNumber != entry.uanNumber) {
                        updates["uanNumber"] = entry.uanNumber.take(20)
                    }
                    if (entry.esiNumber.isNotBlank() && match.esiNumber != entry.esiNumber) {
                        updates["esiNumber"] = entry.esiNumber.take(25)
                    }
                    if (entry.dateOfBirth.isNotBlank() && match.dateOfBirth.isBlank()) {
                        updates["dateOfBirth"] = entry.dateOfBirth.take(20)
                    }
                    if (entry.dateOfJoining.isNotBlank() && match.dateOfJoining.isBlank()) {
                        updates["dateOfJoining"] = entry.dateOfJoining.take(20)
                    }
                    if (entry.gender.isNotBlank() && match.gender.isBlank()) {
                        updates["gender"] = entry.gender.take(20)
                    }
                    if (entry.mobileNumber.isNotBlank() && match.mobileNumber.isBlank()) {
                        updates["mobileNumber"] = entry.mobileNumber.take(20)
                    }
                    if (entry.ifscCode.isNotBlank() && match.ifscCode.isBlank()) {
                        updates["ifscCode"] = entry.ifscCode.take(15)
                    }
                    if (cleanSite.isNotBlank() && match.siteLocation.isBlank()) {
                        updates["siteLocation"] = cleanSite
                    }
                    if (importGrossWagesAsBase && entry.grossWages > 0.0 && match.baseMonthlySalary == 0.0) {
                        updates["baseMonthlySalary"] = entry.grossWages.coerceAtMost(10_000_000.0)
                    }
                    if (match.firmId.isBlank()) {
                        updates["firmId"] = targetFirm.id.take(128)
                        updates["firmName"] = targetFirm.companyName.take(120)
                    }
                    if (updates.size > 1) {
                        val docRef = empCol.document(match.id)
                        operations.add { batch -> batch.update(docRef, updates) }
                        updated++
                    } else {
                        skipped++
                    }
                } else {
                    val empCode = "%s-%03d".format(Locale.US, prefix, nextNumber++)
                    val docRef = empCol.document()
                    val basePay = if (importGrossWagesAsBase && entry.grossWages > 0.0) {
                        entry.grossWages.coerceAtMost(10_000_000.0)
                    } else 0.0
                    val payload = mapOf(
                        "userId" to uid,
                        "firmId" to targetFirm.id.take(128),
                        "firmName" to targetFirm.companyName.take(120),
                        "empCode" to empCode,
                        "fullName" to entry.fullName.trim().take(100),
                        "designation" to "",
                        "department" to "",
                        "siteLocation" to cleanSite,
                        "employmentStatus" to EmploymentStatus.ACTIVE.name,
                        "dateOfJoining" to entry.dateOfJoining.take(20),
                        "dateOfBirth" to entry.dateOfBirth.take(20),
                        "gender" to entry.gender.take(20),
                        "mobileNumber" to entry.mobileNumber.take(20),
                        "emergencyContact" to "",
                        "aadhaarNumber" to "",
                        "panNumber" to "",
                        "uanNumber" to entry.uanNumber.filter { it.isDigit() }.take(20),
                        "esiNumber" to entry.esiNumber.trim().take(25),
                        "bankName" to "",
                        "bankAccountNumber" to "",
                        "ifscCode" to entry.ifscCode.take(15),
                        "address" to "",
                        "baseMonthlySalary" to basePay,
                        "hraAmount" to 0.0,
                        "otherAllowance" to 0.0,
                        "actualDailyRate" to 0.0,
                        "actualOtHourlyRate" to 0.0,
                        "complianceDailyRate" to 0.0,
                        "complianceOtHourlyRate" to 0.0,
                        "pfApplicable" to true,
                        "esicApplicable" to true,
                        "ptrcApplicable" to true,
                        "actualPfPctOverride" to -1.0,
                        "actualEsicPctOverride" to -1.0,
                        "actualPtrcOverride" to -1.0,
                        "compPfPctOverride" to -1.0,
                        "compEsicPctOverride" to -1.0,
                        "compPtrcOverride" to -1.0,
                        "photoBase64" to "",
                        "notes" to "Imported from ${entry.source}",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    operations.add { batch -> batch.set(docRef, payload) }
                    val synthetic = Employee(
                        id = docRef.id,
                        firmId = targetFirm.id,
                        siteLocation = cleanSite,
                        fullName = entry.fullName,
                        uanNumber = entry.uanNumber,
                        esiNumber = entry.esiNumber
                    )
                    if (entry.uanNumber.isNotBlank()) byUan[entry.uanNumber] = synthetic
                    if (entry.esiNumber.isNotBlank()) byEsi[entry.esiNumber] = synthetic
                    byName[normName] = synthetic
                    created++
                }
            }

            operations.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { it(batch) }
                batch.commit().await()
            }

            Result.success(EcrImportResult(created, updated, skipped))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun importRateSheet(
        userId: String,
        targetFirmId: String,
        sheetType: SalarySheetType,
        rows: List<ParsedRateRow>,
        existingEmployees: List<Employee>,
        targetSite: String = com.example.data.model.DefaultSites.ALL_SITES,
        skillLevels: List<SkillLevel> = emptyList()
    ): Result<RateImportResult> {
        val path = "users/$userId/employees"
        return try {
            val uid = requireMatchingUid(userId)
            val empCol = db.collection("users").document(uid).collection("employees")
            val isSpecificSite = targetSite.isNotBlank() && targetSite != com.example.data.model.DefaultSites.ALL_SITES
            val firmEmps = existingEmployees.filter { emp ->
                val firmMatch = targetFirmId == DefaultFirms.ALL_FIRMS_ID || emp.firmId == targetFirmId
                val siteMatch = !isSpecificSite || emp.siteLocation.trim().equals(targetSite.trim(), ignoreCase = true)
                firmMatch && siteMatch
            }
            val byCode = firmEmps.filter { it.empCode.isNotBlank() }.associateBy { it.empCode.trim().uppercase(Locale.US) }
            val byUan = firmEmps.filter { it.uanNumber.isNotBlank() }.associateBy { it.uanNumber.trim() }
            val byEsi = firmEmps.filter { it.esiNumber.isNotBlank() }.associateBy { it.esiNumber.trim() }
            val byName = firmEmps.associateBy { EcrParser.normalizeName(it.fullName) }

            val skillByKey = mutableMapOf<String, SkillLevel>()
            skillLevels.forEach { sk ->
                skillByKey[DefaultSkillLevels.normalizeKey(sk.name)] = sk
                if (sk.shortCode.isNotBlank()) skillByKey[DefaultSkillLevels.normalizeKey(sk.shortCode)] = sk
            }

            var updated = 0
            var unmatched = 0
            val pendingUpdates = mutableListOf<Pair<String, Map<String, Any>>>()
            val pendingSkillAssignments = mutableMapOf<String, String>()

            rows.filter { it.selected }.forEach { r ->
                val emp = (if (r.empCode.isNotBlank()) byCode[r.empCode.trim().uppercase(Locale.US)] else null)
                    ?: (if (r.uanNumber.isNotBlank()) byUan[r.uanNumber.trim()] else null)
                    ?: (if (r.esiNumber.isNotBlank()) byEsi[r.esiNumber.trim()] else null)
                    ?: (if (r.fullName.isNotBlank()) byName[EcrParser.normalizeName(r.fullName)] else null)

                if (emp == null) {
                    unmatched++
                    return@forEach
                }

                val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
                if (r.siteLocation.isNotBlank()) {
                    updates["siteLocation"] = DefaultSites.canonicalSiteName(r.siteLocation).take(120)
                }

                val matchedSkill = r.skillLevelName.trim().takeIf { it.isNotEmpty() }?.let { rawSkill ->
                    skillByKey[DefaultSkillLevels.normalizeKey(rawSkill)]
                }
                if (matchedSkill != null) {
                    updates["skillLevelId"] = matchedSkill.id
                    updates["skillLevelName"] = matchedSkill.name.take(60)
                    pendingSkillAssignments[emp.id] = matchedSkill.id
                }

                val effectiveDaily = r.dailyRate ?: matchedSkill?.dailyRateFor(sheetType)?.takeIf { it > 0.0 }
                val effectiveOt = r.otHourlyRate ?: matchedSkill?.otHourlyRateFor(sheetType)?.takeIf { it > 0.0 }

                if (sheetType == SalarySheetType.ACTUAL) {
                    effectiveDaily?.let { updates["actualDailyRate"] = it.coerceIn(0.0, 500_000.0) }
                    effectiveOt?.let { updates["actualOtHourlyRate"] = it.coerceIn(0.0, 100_000.0) }
                } else {
                    effectiveDaily?.let { updates["complianceDailyRate"] = it.coerceIn(0.0, 500_000.0) }
                    effectiveOt?.let { updates["complianceOtHourlyRate"] = it.coerceIn(0.0, 100_000.0) }
                }

                if (updates.size > 1) {
                    pendingUpdates.add(emp.id to updates)
                    updated++
                }
            }

            try {
                pendingUpdates.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { (empId, upd) -> batch.update(empCol.document(empId), upd) }
                    batch.commit().await()
                }
            } catch (writeErr: Exception) {
                if (!isPermissionDenied(writeErr)) throw writeErr
                pendingUpdates.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { (empId, upd) ->
                        val safe = upd.toMutableMap().apply {
                            remove("skillLevelId")
                            remove("skillLevelName")
                        }
                        if (safe.size > 1) batch.update(empCol.document(empId), safe)
                    }
                    batch.commit().await()
                }
            }
            if (pendingSkillAssignments.isNotEmpty()) {
                runCatching { updateSkillRegistryAssignments(uid, pendingSkillAssignments) }
            }
            Result.success(RateImportResult(updated, unmatched))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteEmployee(userId: String, employeeId: String): Result<Unit> {
        val docPath = "users/$userId/employees/$employeeId"
        return try {
            val uid = requireMatchingUid(userId)
            require(employeeId.isNotBlank()) { "Employee ID is required." }
            db.collection("users").document(uid)
                .collection("employees").document(employeeId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun assignSiteBatch(
        userId: String,
        employeeIds: List<String>,
        targetSite: String,
        targetFirm: BusinessProfile? = null
    ): Result<Int> {
        val uniqueIds = employeeIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (uniqueIds.isEmpty()) {
            return Result.failure(IllegalArgumentException("Select at least one employee."))
        }
        val cleanSite = targetSite.trim().take(120)
        val path = "users/$userId/employees"
        return try {
            val uid = requireMatchingUid(userId)
            val collectionRef = db.collection("users").document(uid).collection("employees")
            val updates = mutableMapOf<String, Any>(
                "siteLocation" to cleanSite,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (targetFirm != null) {
                updates["firmId"] = targetFirm.id.trim().take(128)
                updates["firmName"] = targetFirm.companyName.trim().take(120)
            }
            uniqueIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { empId ->
                    batch.update(collectionRef.document(empId), updates)
                }
                batch.commit().await()
            }
            Result.success(uniqueIds.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleEmployeePinned(
        userId: String,
        employeeId: String,
        isPinned: Boolean
    ): Result<Unit> {
        val docPath = "users/$userId/employees/$employeeId"
        return try {
            val uid = requireMatchingUid(userId)
            require(employeeId.isNotBlank()) { "Employee ID is required." }
            db.collection("users").document(uid)
                .collection("employees").document(employeeId)
                .update(
                    mapOf(
                        "isPinned" to isPinned,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveSalarySlip(userId: String, slip: SalarySlip): Result<SalarySlip> {
        val isCreate = slip.id.isBlank()
        var docPath = "users/$userId/salary_slips/${slip.id}"
        return try {
            val uid = requireMatchingUid(userId)
            require(slip.employeeId.isNotBlank()) { "Please select an employee." }
            require(slip.employeeName.trim().isNotEmpty()) { "Employee name is required." }
            require(slip.monthYear.trim().length in 4..20) { "Invalid payroll month." }
            require(slip.periodLabel.trim().length in 3..40) { "Invalid payroll period label." }
            require(slip.totalWorkingDays in 0.0..31.0) { "Working days must be between 0 and 31." }
            require(slip.daysPresent in 0.0..31.0) { "Days present must be between 0 and 31." }
            require(slip.netPay in -10_000_000.0..50_000_000.0) { "Net pay is out of allowed bounds." }

            val status = PaymentStatus.fromRaw(slip.paymentStatus).name
            val collectionRef = db.collection("users").document(uid).collection("salary_slips")
            val docRef = if (isCreate) collectionRef.document() else collectionRef.document(slip.id)
            docPath = docRef.path

            val fields = buildSlipFields(slip, status)

            if (isCreate) {
                val createPayload = fields.toMutableMap().apply {
                    put("userId", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                }
                docRef.set(createPayload).await()
            } else {
                docRef.update(fields).await()
            }
            Result.success(slip.copy(id = docRef.id, userId = uid, paymentStatus = status))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveSalarySlipsBatch(
        userId: String,
        slips: List<SalarySlip>,
        existingSlips: List<SalarySlip>
    ): Result<Int> {
        val path = "users/$userId/salary_slips"
        return try {
            val uid = requireMatchingUid(userId)
            val col = db.collection("users").document(uid).collection("salary_slips")
            val existingByKey = existingSlips.associateBy {
                "${it.monthYear}_${it.sheetType}_${it.employeeId}"
            }
            val ops = mutableListOf<(WriteBatch) -> Unit>()
            slips.forEach { slip ->
                if (slip.employeeId.isBlank() || slip.monthYear.isBlank()) return@forEach
                val key = "${slip.monthYear}_${slip.sheetType}_${slip.employeeId}"
                val match = existingByKey[key]
                val status = match?.paymentStatus ?: PaymentStatus.fromRaw(slip.paymentStatus).name
                val fields = buildSlipFields(slip, status)
                if (match != null) {
                    val ref = col.document(match.id)
                    ops.add { batch -> batch.update(ref, fields) }
                } else {
                    val docId = "${slip.monthYear.replace(Regex("[^0-9\\-]"), "")}_${slip.sheetType}_${slip.employeeId}"
                    val ref = col.document(docId)
                    val createPayload = fields.toMutableMap().apply {
                        put("userId", uid)
                        put("createdAt", FieldValue.serverTimestamp())
                    }
                    ops.add { batch -> batch.set(ref, createPayload) }
                }
            }
            ops.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { it(batch) }
                batch.commit().await()
            }
            Result.success(ops.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun buildSlipFields(slip: SalarySlip, status: String): Map<String, Any> = mapOf(
        "firmId" to slip.firmId.trim().take(128),
        "firmName" to slip.firmName.trim().take(120),
        "sheetType" to slip.sheetTypeEnum.name,
        "employeeId" to slip.employeeId.trim().take(128),
        "employeeName" to slip.employeeName.trim().take(100),
        "empCode" to slip.empCode.trim().take(32),
        "designation" to slip.designation.trim().take(80),
        "siteLocation" to slip.siteLocation.trim().take(120),
        "employeeMobile" to slip.employeeMobile.trim().take(20),
        "aadhaarMasked" to slip.aadhaarMasked.trim().take(24),
        "panNumber" to slip.panNumber.trim().uppercase(Locale.US).take(15),
        "bankSummary" to slip.bankSummary.trim().take(120),
        "monthYear" to slip.monthYear.trim().take(20),
        "periodLabel" to slip.periodLabel.trim().take(40),
        "totalWorkingDays" to slip.totalWorkingDays.coerceIn(0.0, 31.0),
        "daysPresent" to slip.daysPresent.coerceIn(0.0, 31.0),
        "otDays" to slip.otDays.coerceIn(0.0, 31.0),
        "overtimeHours" to slip.overtimeHours.coerceIn(0.0, 500.0),
        "dailyRateUsed" to slip.dailyRateUsed.coerceAtLeast(0.0),
        "basicSalary" to slip.basicSalary.coerceIn(0.0, 10_000_000.0),
        "hra" to slip.hra.coerceIn(0.0, 10_000_000.0),
        "conveyanceAllowance" to slip.conveyanceAllowance.coerceIn(0.0, 10_000_000.0),
        "overtimePay" to slip.overtimePay.coerceIn(0.0, 10_000_000.0),
        "bonus" to slip.bonus.coerceIn(0.0, 10_000_000.0),
        "otherEarnings" to slip.otherEarnings.coerceIn(0.0, 10_000_000.0),
        "pfDeduction" to slip.pfDeduction.coerceIn(0.0, 10_000_000.0),
        "esiDeduction" to slip.esiDeduction.coerceIn(0.0, 10_000_000.0),
        "ptrcDeduction" to slip.ptrcDeduction.coerceIn(0.0, 100_000.0),
        "mlwfDeduction" to slip.mlwfDeduction.coerceIn(0.0, 100_000.0),
        "employerPf" to slip.employerPf.coerceIn(0.0, 10_000_000.0),
        "employerEsic" to slip.employerEsic.coerceIn(0.0, 10_000_000.0),
        "employerMlwf" to slip.employerMlwf.coerceIn(0.0, 100_000.0),
        "advanceDeduction" to slip.advanceDeduction.coerceIn(0.0, 10_000_000.0),
        "carryForwardAdvance" to slip.carryForwardAdvance.coerceIn(0.0, 10_000_000.0),
        "otherDeductions" to slip.otherDeductions.coerceIn(0.0, 10_000_000.0),
        "grossEarnings" to slip.grossEarnings.coerceIn(0.0, 50_000_000.0),
        "totalDeductions" to slip.totalDeductions.coerceIn(0.0, 50_000_000.0),
        "netPay" to slip.netPay,
        "paymentStatus" to status,
        "paymentMode" to slip.paymentMode.trim().take(30),
        "paymentDate" to slip.paymentDate.trim().take(20),
        "languageCode" to slip.languageCode.trim().uppercase(Locale.US).take(5).ifBlank { "EN" },
        "remarks" to slip.remarks.trim().take(300),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    suspend fun updateSalarySlipStatus(userId: String, slipId: String, newStatus: PaymentStatus): Result<Unit> {
        val docPath = "users/$userId/salary_slips/$slipId"
        return try {
            val uid = requireMatchingUid(userId)
            require(slipId.isNotBlank()) { "Slip ID is required." }
            db.collection("users").document(uid)
                .collection("salary_slips").document(slipId)
                .update(
                    mapOf(
                        "paymentStatus" to newStatus.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markSlipsPaidBatch(
        userId: String,
        slipIds: List<String>,
        paymentDate: String,
        paymentMode: String
    ): Result<Int> {
        val uniqueIds = slipIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (uniqueIds.isEmpty()) {
            return Result.failure(IllegalArgumentException("Select at least one salary slip."))
        }
        val path = "users/$userId/salary_slips"
        return try {
            val uid = requireMatchingUid(userId)
            val col = db.collection("users").document(uid).collection("salary_slips")
            val updates = mapOf(
                "paymentStatus" to PaymentStatus.PAID.name,
                "paymentDate" to paymentDate.trim().take(20),
                "paymentMode" to paymentMode.trim().take(30),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            uniqueIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { slipId ->
                    batch.update(col.document(slipId), updates)
                }
                batch.commit().await()
            }
            Result.success(uniqueIds.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSalarySlip(userId: String, slipId: String): Result<Unit> {
        val docPath = "users/$userId/salary_slips/$slipId"
        return try {
            val uid = requireMatchingUid(userId)
            require(slipId.isNotBlank()) { "Slip ID is required." }
            db.collection("users").document(uid)
                .collection("salary_slips").document(slipId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- Advance Ledger ----

    fun observeAdvances(userId: String): Flow<List<AdvanceEntry>> =
        db.collection("users").document(userId).collection("advances")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(AdvanceEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(compareByDescending<AdvanceEntry> { it.entryDate }.thenBy { it.employeeName })
            }
            .catch { error ->
                logIfActiveFirestoreError(error, OperationType.LIST, "users/$userId/advances", userId)
                throw error
            }

    suspend fun saveAdvanceEntry(userId: String, entry: AdvanceEntry): Result<AdvanceEntry> {
        val isCreate = entry.id.isBlank()
        var docPath = "users/$userId/advances"
        return try {
            val uid = requireMatchingUid(userId)
            require(entry.employeeId.isNotBlank()) { "Please select an employee." }
            require(entry.amount in 0.01..10_000_000.0) { "Amount must be greater than zero." }
            val col = db.collection("users").document(uid).collection("advances")
            val docRef = if (isCreate) col.document() else col.document(entry.id)
            docPath = docRef.path
            val safeType = AdvanceType.fromRaw(entry.type).name
            val fields = mapOf(
                "employeeId" to entry.employeeId.trim().take(128),
                "employeeName" to entry.employeeName.trim().take(100),
                "firmId" to entry.firmId.trim().take(128),
                "siteLocation" to entry.siteLocation.trim().take(120),
                "monthYear" to entry.monthYear.trim().take(20),
                "entryDate" to entry.entryDate.trim().take(20),
                "type" to safeType,
                "amount" to entry.amount,
                "paymentMode" to entry.paymentMode.trim().take(30).ifBlank { "Cash" },
                "sourceSlipId" to entry.sourceSlipId.trim().take(128),
                "note" to entry.note.trim().take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isCreate) {
                docRef.set(fields + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
            } else {
                docRef.update(fields).await()
            }
            Result.success(entry.copy(id = docRef.id, userId = uid, type = safeType))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAdvanceEntry(userId: String, advanceId: String): Result<Unit> {
        val docPath = "users/$userId/advances/$advanceId"
        return try {
            val uid = requireMatchingUid(userId)
            db.collection("users").document(uid).collection("advances").document(advanceId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- Site Expenses (for true Net Profit tracking) ----

    fun observeSiteExpenses(userId: String): Flow<List<SiteExpense>> =
        db.collection("users").document(userId).collection("site_expenses")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(SiteExpense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.expenseDate }
            }
            .catch { error ->
                logIfActiveFirestoreError(error, OperationType.LIST, "users/$userId/site_expenses", userId)
                throw error
            }

    suspend fun saveSiteExpense(userId: String, expense: SiteExpense): Result<Unit> {
        val isCreate = expense.id.isBlank()
        var docPath = "users/$userId/site_expenses"
        return try {
            val uid = requireMatchingUid(userId)
            require(expense.amount in 0.01..100_000_000.0) { "Amount must be greater than zero." }
            val col = db.collection("users").document(uid).collection("site_expenses")
            val docRef = if (isCreate) col.document() else col.document(expense.id)
            docPath = docRef.path
            val fields = mapOf(
                "firmId" to expense.firmId.trim().take(128).ifBlank { DefaultFirms.UTILITY_ID },
                "siteLocation" to expense.siteLocation.trim().take(120),
                "monthYear" to expense.monthYear.trim().take(20),
                "expenseDate" to expense.expenseDate.trim().take(20),
                "category" to expense.category.trim().take(40).ifBlank { "Misc" },
                "amount" to expense.amount,
                "note" to expense.note.trim().take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isCreate) {
                docRef.set(fields + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
            } else {
                docRef.update(fields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSiteExpense(userId: String, expenseId: String): Result<Unit> {
        val docPath = "users/$userId/site_expenses/$expenseId"
        return try {
            val uid = requireMatchingUid(userId)
            db.collection("users").document(uid).collection("site_expenses").document(expenseId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- Worker Document Vault (Aadhaar, PAN, Bank Passbook) ----

    fun observeEmployeeDocs(userId: String): Flow<List<EmployeeDoc>> =
        db.collection("users").document(userId).collection("employee_docs")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(EmployeeDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logIfActiveFirestoreError(error, OperationType.LIST, "users/$userId/employee_docs", userId)
                throw error
            }

    suspend fun saveEmployeeDoc(
        userId: String,
        employeeId: String,
        docType: EmployeeDocType,
        imageBase64: String,
        note: String = ""
    ): Result<Unit> {
        val docId = EmployeeDoc.docIdFor(employeeId, docType)
        val docPath = "users/$userId/employee_docs/$docId"
        return try {
            val uid = requireMatchingUid(userId)
            require(imageBase64.length <= 250_000) { "Document image is too large. Please try another photo." }
            val ref = db.collection("users").document(uid).collection("employee_docs").document(docId)
            val existing = ref.get().await()
            val fields = mapOf(
                "employeeId" to employeeId.trim().take(128),
                "docType" to docType.name,
                "imageBase64" to imageBase64,
                "note" to note.trim().take(200),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existing.exists()) {
                ref.update(fields).await()
            } else {
                ref.set(fields + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteEmployeeDoc(userId: String, employeeId: String, docType: EmployeeDocType): Result<Unit> {
        val docId = EmployeeDoc.docIdFor(employeeId, docType)
        val docPath = "users/$userId/employee_docs/$docId"
        return try {
            val uid = requireMatchingUid(userId)
            db.collection("users").document(uid).collection("employee_docs").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- PPE & Uniform Issue Log ----

    fun observePpeIssues(userId: String): Flow<List<PpeIssue>> =
        db.collection("users").document(userId).collection("ppe_issues")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(PpeIssue::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(compareByDescending<PpeIssue> { it.issueDate }.thenBy { it.employeeName })
            }
            .catch { error ->
                logIfActiveFirestoreError(error, OperationType.LIST, "users/$userId/ppe_issues", userId)
                throw error
            }

    suspend fun savePpeIssue(userId: String, issue: PpeIssue): Result<PpeIssue> {
        val isCreate = issue.id.isBlank()
        var docPath = "users/$userId/ppe_issues"
        return try {
            val uid = requireMatchingUid(userId)
            require(issue.employeeId.isNotBlank()) { "Please select an employee." }
            require(issue.category.trim().isNotEmpty()) { "Please choose an item category." }
            val safeQty = issue.quantity.coerceIn(1, 1000)
            val safeCost = issue.unitCost.coerceIn(0.0, 1_000_000.0)
            val safeStatus = PpeStatus.fromRaw(issue.status).name
            val col = db.collection("users").document(uid).collection("ppe_issues")
            val docRef = if (isCreate) col.document() else col.document(issue.id)
            docPath = docRef.path
            val fields = mapOf(
                "firmId" to issue.firmId.trim().take(128).ifBlank { DefaultFirms.UTILITY_ID },
                "employeeId" to issue.employeeId.trim().take(128),
                "employeeName" to issue.employeeName.trim().take(100),
                "siteLocation" to issue.siteLocation.trim().take(120),
                "category" to issue.category.trim().take(60),
                "itemLabel" to issue.itemLabel.trim().take(120),
                "quantity" to safeQty,
                "unitCost" to safeCost,
                "issueDate" to issue.issueDate.trim().take(20),
                "returnDate" to issue.returnDate.trim().take(20),
                "status" to safeStatus,
                "note" to issue.note.trim().take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isCreate) {
                docRef.set(fields + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
            } else {
                docRef.update(fields).await()
            }
            Result.success(issue.copy(id = docRef.id, userId = uid, quantity = safeQty, unitCost = safeCost, status = safeStatus))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePpeIssue(userId: String, issueId: String): Result<Unit> {
        val docPath = "users/$userId/ppe_issues/$issueId"
        return try {
            val uid = requireMatchingUid(userId)
            db.collection("users").document(uid).collection("ppe_issues").document(issueId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- Client Hiring Board: Job Requisitions ----

    fun observeJobRequisitions(userId: String): Flow<List<JobRequisition>> =
        db.collection("users").document(userId).collection("job_requisitions")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(JobRequisition::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(
                        compareBy<JobRequisition> {
                            when (it.statusEnum) {
                                RequisitionStatus.OPEN -> 0
                                RequisitionStatus.FILLED -> 1
                                RequisitionStatus.CLOSED -> 2
                            }
                        }.thenBy { if (it.urgencyEnum == RequisitionUrgency.URGENT) 0 else 1 }
                            .thenBy { it.targetDate.ifBlank { "9999-99-99" } }
                    )
            }
            .catch { error ->
                logIfActiveFirestoreError(error, OperationType.LIST, "users/$userId/job_requisitions", userId)
                throw error
            }

    suspend fun saveJobRequisition(userId: String, req: JobRequisition): Result<JobRequisition> {
        val isCreate = req.id.isBlank()
        var docPath = "users/$userId/job_requisitions"
        return try {
            val uid = requireMatchingUid(userId)
            require(req.roleTrade.trim().isNotEmpty()) { "Role / trade is required." }
            val safeNeeded = req.headcountNeeded.coerceIn(1, 5000)
            val safeFilled = req.headcountFilled.coerceIn(0, 5000)
            val safeBudget = req.dailyRateBudget.coerceIn(0.0, 500_000.0)
            val safeUrgency = RequisitionUrgency.fromRaw(req.urgency).name
            val safeStatus = RequisitionStatus.fromRaw(req.status).name
            val col = db.collection("users").document(uid).collection("job_requisitions")
            val docRef = if (isCreate) col.document() else col.document(req.id)
            docPath = docRef.path
            val fields = mapOf(
                "firmId" to req.firmId.trim().take(128).ifBlank { DefaultFirms.UTILITY_ID },
                "siteLocation" to req.siteLocation.trim().take(120),
                "roleTrade" to req.roleTrade.trim().take(100),
                "headcountNeeded" to safeNeeded,
                "headcountFilled" to safeFilled,
                "dailyRateBudget" to safeBudget,
                "urgency" to safeUrgency,
                "targetDate" to req.targetDate.trim().take(20),
                "status" to safeStatus,
                "note" to req.note.trim().take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isCreate) {
                docRef.set(fields + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
            } else {
                docRef.update(fields).await()
            }
            Result.success(
                req.copy(
                    id = docRef.id,
                    userId = uid,
                    headcountNeeded = safeNeeded,
                    headcountFilled = safeFilled,
                    dailyRateBudget = safeBudget,
                    urgency = safeUrgency,
                    status = safeStatus
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteJobRequisition(userId: String, reqId: String): Result<Unit> {
        val docPath = "users/$userId/job_requisitions/$reqId"
        return try {
            val uid = requireMatchingUid(userId)
            db.collection("users").document(uid).collection("job_requisitions").document(reqId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- Client Hiring Board: Candidates ----

    fun observeCandidates(userId: String): Flow<List<Candidate>> =
        db.collection("users").document(userId).collection("candidates")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(Candidate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(
                        compareBy<Candidate> {
                            when (it.stageEnum) {
                                CandidateStage.SELECTED -> 0
                                CandidateStage.SCREENED -> 1
                                CandidateStage.NEW -> 2
                                CandidateStage.HIRED -> 3
                                CandidateStage.REJECTED -> 4
                            }
                        }.thenBy { it.fullName.lowercase(Locale.US) }
                    )
            }
            .catch { error ->
                logIfActiveFirestoreError(error, OperationType.LIST, "users/$userId/candidates", userId)
                throw error
            }

    suspend fun saveCandidate(userId: String, candidate: Candidate): Result<Candidate> {
        val isCreate = candidate.id.isBlank()
        var docPath = "users/$userId/candidates"
        return try {
            val uid = requireMatchingUid(userId)
            require(candidate.fullName.trim().isNotEmpty()) { "Candidate name is required." }
            val safeStage = CandidateStage.fromRaw(candidate.stage).name
            val safeRate = candidate.expectedDailyRate.coerceIn(0.0, 500_000.0)
            val col = db.collection("users").document(uid).collection("candidates")
            val docRef = if (isCreate) col.document() else col.document(candidate.id)
            docPath = docRef.path
            val fields = mapOf(
                "firmId" to candidate.firmId.trim().take(128).ifBlank { DefaultFirms.UTILITY_ID },
                "requisitionId" to candidate.requisitionId.trim().take(128),
                "fullName" to candidate.fullName.trim().take(100),
                "mobileNumber" to candidate.mobileNumber.trim().take(20),
                "skillTrade" to candidate.skillTrade.trim().take(80),
                "preferredSite" to candidate.preferredSite.trim().take(120),
                "expectedDailyRate" to safeRate,
                "kycReady" to candidate.kycReady,
                "stage" to safeStage,
                "hiredEmployeeId" to candidate.hiredEmployeeId.trim().take(128),
                "note" to candidate.note.trim().take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isCreate) {
                docRef.set(fields + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
            } else {
                docRef.update(fields).await()
            }
            Result.success(candidate.copy(id = docRef.id, userId = uid, stage = safeStage, expectedDailyRate = safeRate))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCandidate(userId: String, candidateId: String): Result<Unit> {
        val docPath = "users/$userId/candidates/$candidateId"
        return try {
            val uid = requireMatchingUid(userId)
            db.collection("users").document(uid).collection("candidates").document(candidateId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- Bulk Bank Details Excel / CSV Import ----

    suspend fun importBankDetailsBatch(
        userId: String,
        targetFirmId: String,
        rows: List<ParsedBankRow>,
        existingEmployees: List<Employee>,
        onlyFillBlanks: Boolean = true
    ): Result<BankImportResult> {
        val path = "users/$userId/employees"
        return try {
            val uid = requireMatchingUid(userId)
            val empCol = db.collection("users").document(uid).collection("employees")
            val pool = existingEmployees.filter {
                targetFirmId == DefaultFirms.ALL_FIRMS_ID || it.firmId == targetFirmId
            }
            val byCode = pool.filter { it.empCode.isNotBlank() }.associateBy { it.empCode.trim().uppercase(Locale.US) }
            val byUan = pool.filter { it.uanNumber.isNotBlank() }.associateBy { it.uanNumber.trim() }
            val byEsi = pool.filter { it.esiNumber.isNotBlank() }.associateBy { it.esiNumber.trim() }
            val byName = pool.associateBy { EcrParser.normalizeName(it.fullName) }

            var updated = 0
            var skippedNoChange = 0
            var unmatched = 0
            val ops = mutableListOf<(WriteBatch) -> Unit>()

            rows.filter { it.selected }.forEach { r ->
                val emp = (if (r.empCode.isNotBlank()) byCode[r.empCode.trim().uppercase(Locale.US)] else null)
                    ?: (if (r.uanNumber.isNotBlank()) byUan[r.uanNumber.trim()] else null)
                    ?: (if (r.esiNumber.isNotBlank()) byEsi[r.esiNumber.trim()] else null)
                    ?: (if (r.fullName.isNotBlank()) byName[EcrParser.normalizeName(r.fullName)] else null)

                if (emp == null) {
                    unmatched++
                    return@forEach
                }

                val updates = mutableMapOf<String, Any>()
                fun applyIfAllowed(field: String, incoming: String, existing: String) {
                    if (incoming.isBlank()) return
                    if (onlyFillBlanks && existing.isNotBlank()) return
                    if (incoming == existing.trim()) return
                    updates[field] = incoming
                }

                applyIfAllowed("bankName", r.bankName.trim().take(100), emp.bankName)
                applyIfAllowed("bankAccountNumber", BankTransferEngine.cleanAccountNumber(r.accountNumber).take(32), emp.bankAccountNumber)
                val cleanIfsc = BankTransferEngine.cleanIfsc(r.ifscCode)
                if (cleanIfsc.isNotBlank() && BankTransferEngine.isValidIfsc(cleanIfsc)) {
                    applyIfAllowed("ifscCode", cleanIfsc, emp.ifscCode)
                }
                applyIfAllowed("mobileNumber", r.mobileNumber.filter { it.isDigit() }.takeLast(10), emp.mobileNumber)
                applyIfAllowed("panNumber", r.panNumber.trim().uppercase(Locale.US).take(15), emp.panNumber)
                applyIfAllowed("aadhaarNumber", r.aadhaarNumber.filter { it.isDigit() }.take(12), emp.aadhaarNumber)

                if (updates.isNotEmpty()) {
                    updates["updatedAt"] = FieldValue.serverTimestamp()
                    val docRef = empCol.document(emp.id)
                    ops.add { batch -> batch.update(docRef, updates) }
                    updated++
                } else {
                    skippedNoChange++
                }
            }

            ops.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { it(batch) }
                batch.commit().await()
            }

            Result.success(BankImportResult(updatedCount = updated, skippedNoChangeCount = skippedNoChange, unmatchedCount = unmatched))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // ---- Bulk Mandays & OT Days Upload (separate column-safe batch writes per firm & month) ----

    suspend fun importAttendanceColumnBatch(
        userId: String,
        targetFirm: BusinessProfile,
        monthYear: String,
        mode: AttendanceUploadMode,
        rows: List<ParsedAttendanceRow>,
        existingEmployees: List<Employee>,
        existingAttendance: List<AttendanceEntry>,
        hoursPerDay: Double,
        treatAmbiguousOtAsHours: Boolean = false,
        targetSite: String = com.example.data.model.DefaultSites.ALL_SITES
    ): Result<AttendanceImportResult> {
        val path = "users/$userId/attendance_entries"
        return try {
            val uid = requireMatchingUid(userId)
            val cleanMonth = monthYear.trim().take(20)
            require(cleanMonth.length >= 4) { "Please select a valid month." }

            val col = db.collection("users").document(uid).collection("attendance_entries")
            val isSpecificSite = targetSite.isNotBlank() && targetSite != com.example.data.model.DefaultSites.ALL_SITES
            val firmEmps = existingEmployees.filter { emp ->
                emp.firmId == targetFirm.id &&
                    (!isSpecificSite || emp.siteLocation.trim().equals(targetSite.trim(), ignoreCase = true))
            }
            val existingByEmpId = existingAttendance
                .filter { it.monthYear == cleanMonth }
                .associateBy { it.employeeId }

            var updated = 0
            var created = 0
            var skippedNoChange = 0
            var unmatched = 0
            val ops = mutableListOf<(WriteBatch) -> Unit>()

            rows.filter { it.selected }.forEach { r ->
                val emp = AttendanceImportEngine.matchEmployeeForRow(r, firmEmps)?.employee

                if (emp == null) {
                    unmatched++
                    return@forEach
                }

                val docId = AttendanceEntry.docIdFor(cleanMonth, emp.id)
                val existing = existingByEmpId[emp.id]
                val ref = col.document(docId)

                if (mode == AttendanceUploadMode.MANDAYS) {
                    val newPresent = r.mandays?.coerceIn(0.0, 31.0)
                    val newWorking = r.workingDays?.coerceIn(0.0, 31.0)
                    if (newPresent == null && newWorking == null) {
                        skippedNoChange++
                        return@forEach
                    }

                    if (existing != null) {
                        val updates = mutableMapOf<String, Any>()
                        if (newPresent != null && kotlin.math.abs(newPresent - existing.presentDays) > 0.0001) {
                            updates["presentDays"] = newPresent
                        }
                        if (newWorking != null && kotlin.math.abs(newWorking - existing.totalWorkingDays) > 0.0001) {
                            updates["totalWorkingDays"] = newWorking
                        }
                        if (updates.isNotEmpty()) {
                            updates["firmId"] = emp.firmId.trim().take(128)
                            updates["firmName"] = emp.firmName.trim().take(120)
                            updates["siteLocation"] = emp.siteLocation.trim().take(120)
                            updates["employeeName"] = emp.fullName.trim().take(100)
                            updates["empCode"] = emp.empCode.trim().take(32)
                            updates["updatedAt"] = FieldValue.serverTimestamp()
                            ops.add { batch -> batch.update(ref, updates) }
                            updated++
                        } else {
                            skippedNoChange++
                        }
                    } else {
                        val createMap = mapOf(
                            "userId" to uid,
                            "firmId" to emp.firmId.trim().take(128),
                            "firmName" to emp.firmName.trim().take(120),
                            "siteLocation" to emp.siteLocation.trim().take(120),
                            "employeeId" to emp.id.trim().take(128),
                            "employeeName" to emp.fullName.trim().take(100),
                            "empCode" to emp.empCode.trim().take(32),
                            "monthYear" to cleanMonth,
                            "totalWorkingDays" to (newWorking ?: 26.0),
                            "presentDays" to (newPresent ?: 0.0),
                            "otDays" to 0.0,
                            "otHours" to 0.0,
                            "pieceUnits" to 0.0,
                            "pieceRate" to 0.0,
                            "actualAdvance" to 0.0,
                            "actualOtherDeduction" to 0.0,
                            "complianceAdvance" to 0.0,
                            "complianceOtherDeduction" to 0.0,
                            "advanceCarryForward" to 0.0,
                            "remarks" to "",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        ops.add { batch -> batch.set(ref, createMap) }
                        created++
                    }
                } else {
                    val otPair = AttendanceImportEngine.resolveOtPair(r, hoursPerDay, treatAmbiguousOtAsHours)
                    if (otPair == null) {
                        skippedNoChange++
                        return@forEach
                    }
                    val (newOtDays, newOtHours) = otPair
                    if (existing != null) {
                        val changed = kotlin.math.abs(newOtDays - existing.otDays) > 0.0001 ||
                            kotlin.math.abs(newOtHours - existing.otHours) > 0.0001
                        if (changed) {
                            val updates = mapOf(
                                "firmId" to emp.firmId.trim().take(128),
                                "firmName" to emp.firmName.trim().take(120),
                                "siteLocation" to emp.siteLocation.trim().take(120),
                                "employeeName" to emp.fullName.trim().take(100),
                                "empCode" to emp.empCode.trim().take(32),
                                "otDays" to newOtDays.coerceIn(0.0, 31.0),
                                "otHours" to newOtHours.coerceIn(0.0, 500.0),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                            ops.add { batch -> batch.update(ref, updates) }
                            updated++
                        } else {
                            skippedNoChange++
                        }
                    } else {
                        val createMap = mapOf(
                            "userId" to uid,
                            "firmId" to emp.firmId.trim().take(128),
                            "firmName" to emp.firmName.trim().take(120),
                            "siteLocation" to emp.siteLocation.trim().take(120),
                            "employeeId" to emp.id.trim().take(128),
                            "employeeName" to emp.fullName.trim().take(100),
                            "empCode" to emp.empCode.trim().take(32),
                            "monthYear" to cleanMonth,
                            "totalWorkingDays" to 26.0,
                            "presentDays" to 0.0,
                            "otDays" to newOtDays.coerceIn(0.0, 31.0),
                            "otHours" to newOtHours.coerceIn(0.0, 500.0),
                            "pieceUnits" to 0.0,
                            "pieceRate" to 0.0,
                            "actualAdvance" to 0.0,
                            "actualOtherDeduction" to 0.0,
                            "complianceAdvance" to 0.0,
                            "complianceOtherDeduction" to 0.0,
                            "advanceCarryForward" to 0.0,
                            "remarks" to "",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        ops.add { batch -> batch.set(ref, createMap) }
                        created++
                    }
                }
            }

            ops.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { it(batch) }
                batch.commit().await()
            }

            Result.success(
                AttendanceImportResult(
                    updatedCount = updated,
                    createdCount = created,
                    skippedNoChangeCount = skippedNoChange,
                    unmatchedCount = unmatched
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * One-shot auto-cleanup for duplicate legacy firm IDs (utility_engineering -> utility_eng,
     * vedant_engineering -> vedant_eng): merges metadata into canonical docs, remaps all
     * linked firm-scoped documents, and deletes duplicate profile records.
     */
    suspend fun cleanupLegacyDuplicateFirms(userId: String): Result<Int> {
        val path = "users/$userId/profile"
        return try {
            val uid = requireMatchingUid(userId)
            val userRef = db.collection("users").document(uid)
            val profileCol = userRef.collection("profile")
            val profileSnap = profileCol.get().await()
            val ops = mutableListOf<(WriteBatch) -> Unit>()
            var remappedCount = 0

            val legacyDocs = profileSnap.documents.filter { doc ->
                val rawId = doc.id
                if (rawId == DefaultFirms.UTILITY_ID || rawId == DefaultFirms.VEDANT_ID) return@filter false
                val name = doc.getString("companyName").orEmpty()
                val canonical = canonicalizeFirmId(rawId, name)
                canonical != rawId && (canonical == DefaultFirms.UTILITY_ID || canonical == DefaultFirms.VEDANT_ID)
            }

            if (legacyDocs.isEmpty()) {
                return Result.success(0)
            }

            val canonicalMap = profileSnap.documents
                .filter { it.id == DefaultFirms.UTILITY_ID || it.id == DefaultFirms.VEDANT_ID }
                .associateBy { it.id }
                .toMutableMap()

            legacyDocs.forEach { legacy ->
                val name = legacy.getString("companyName").orEmpty()
                val targetId = canonicalizeFirmId(legacy.id, name)
                val targetDoc = canonicalMap[targetId]
                val targetRef = profileCol.document(targetId)
                val defaultFirm = DefaultFirms.list.first { it.id == targetId }

                val mergedSites = DefaultSites.toCsv(
                    DefaultSites.parseCsv(defaultFirm.sitesCsv) +
                        DefaultSites.parseCsv(targetDoc?.getString("sitesCsv").orEmpty()) +
                        DefaultSites.parseCsv(legacy.getString("sitesCsv").orEmpty())
                )
                val mergePayload = mapOf(
                    "userId" to uid,
                    "companyName" to (targetDoc?.getString("companyName")?.takeIf { it.isNotBlank() }
                        ?: name.ifBlank { defaultFirm.companyName }),
                    "shortCode" to (targetDoc?.getString("shortCode")?.takeIf { it.isNotBlank() }
                        ?: legacy.getString("shortCode")?.takeIf { it.isNotBlank() } ?: defaultFirm.shortCode),
                    "ownerName" to (targetDoc?.getString("ownerName")?.takeIf { it.isNotBlank() }
                        ?: legacy.getString("ownerName").orEmpty()),
                    "phone" to (targetDoc?.getString("phone")?.takeIf { it.isNotBlank() }
                        ?: legacy.getString("phone").orEmpty()),
                    "email" to (targetDoc?.getString("email")?.takeIf { it.isNotBlank() }
                        ?: legacy.getString("email").orEmpty()),
                    "address" to (targetDoc?.getString("address")?.takeIf { it.isNotBlank() }
                        ?: legacy.getString("address").orEmpty()),
                    "gstNumber" to (targetDoc?.getString("gstNumber")?.takeIf { it.isNotBlank() }
                        ?: legacy.getString("gstNumber").orEmpty()),
                    "panNumber" to (targetDoc?.getString("panNumber")?.takeIf { it.isNotBlank() }
                        ?: legacy.getString("panNumber").orEmpty()),
                    "sitesCsv" to mergedSites,
                    "defaultSlipFooter" to (targetDoc?.getString("defaultSlipFooter")?.takeIf { it.isNotBlank() }
                        ?: legacy.getString("defaultSlipFooter")?.takeIf { it.isNotBlank() }
                        ?: defaultFirm.defaultSlipFooter),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ops.add { b -> b.set(targetRef, mergePayload, com.google.firebase.firestore.SetOptions.merge()) }
                ops.add { b -> b.delete(legacy.reference) }
                remappedCount++
            }

            // Remap firmId across all firm-scoped collections
            FIRM_SCOPED_COLLECTIONS.forEach { colName ->
                val snap = userRef.collection(colName).get().await()
                snap.documents.forEach { doc ->
                    val rawFirm = doc.getString("firmId").orEmpty()
                    val canonical = LEGACY_FIRM_ID_MAP[rawFirm] ?: return@forEach
                    if (canonical != rawFirm) {
                        val defaultName = DefaultFirms.list.firstOrNull { it.id == canonical }?.companyName.orEmpty()
                        val updates = mutableMapOf<String, Any>(
                            "firmId" to canonical,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (doc.contains("firmName") && defaultName.isNotEmpty()) {
                            updates["firmName"] = defaultName
                        }
                        ops.add { b -> b.update(doc.reference, updates) }
                        remappedCount++
                    }
                }
            }

            // Remap worker_transfers (fromFirmId / toFirmId)
            val transfersSnap = userRef.collection("worker_transfers").get().await()
            transfersSnap.documents.forEach { doc ->
                val fromOld = doc.getString("fromFirmId").orEmpty()
                val toOld = doc.getString("toFirmId").orEmpty()
                val fromNew = LEGACY_FIRM_ID_MAP[fromOld] ?: fromOld
                val toNew = LEGACY_FIRM_ID_MAP[toOld] ?: toOld
                if (fromNew != fromOld || toNew != toOld) {
                    ops.add { b ->
                        b.update(
                            doc.reference,
                            mapOf(
                                "fromFirmId" to fromNew,
                                "toFirmId" to toNew,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    remappedCount++
                }
            }

            // Remap deduction_configs doc IDs if legacy ID exists
            val dedCol = userRef.collection("deduction_configs")
            val dedSnap = dedCol.get().await()
            val dedIds = dedSnap.documents.map { it.id }.toSet()
            dedSnap.documents.forEach { doc ->
                val rawFirm = doc.getString("firmId").orEmpty()
                val canonical = LEGACY_FIRM_ID_MAP[rawFirm] ?: return@forEach
                if (canonical != rawFirm) {
                    val sheetType = doc.getString("sheetType").orEmpty().ifBlank { SalarySheetType.COMPLIANCE.name }
                    val newId = "${canonical}_$sheetType"
                    if (!dedIds.contains(newId)) {
                        val copyData = doc.data?.toMutableMap() ?: mutableMapOf()
                        copyData["firmId"] = canonical
                        copyData["updatedAt"] = FieldValue.serverTimestamp()
                        ops.add { b -> b.set(dedCol.document(newId), copyData) }
                    }
                    ops.add { b -> b.delete(doc.reference) }
                    remappedCount++
                }
            }

            ops.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { it(batch) }
                batch.commit().await()
            }
            Result.success(remappedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Normalizes all sites to canonical Title Case (merging EVEREST / Everest / everest -> Everest)
     * across firm profiles and firm-scoped collections, while skipping cb_skill_registry and legacy docs.
     */
    suspend fun cleanDuplicateSitesAndVerifyFirms(userId: String): Result<Int> {
        val path = "users/$userId/profile"
        return try {
            val uid = requireMatchingUid(userId)
            val userRef = db.collection("users").document(uid)
            val profileSnap = userRef.collection("profile").get().await()
            val ops = mutableListOf<(WriteBatch) -> Unit>()
            var fixedCount = 0

            profileSnap.documents.forEach { doc ->
                val rawId = doc.id
                if (rawId == SKILL_REGISTRY_PROFILE_ID || rawId == LEGACY_PROFILE_DOC_ID || rawId == AI_BRIEFING_PROFILE_ID || rawId.startsWith("cb_gst_") || LEGACY_FIRM_ID_MAP.containsKey(rawId)) {
                    return@forEach
                }
                val rawCsv = doc.getString("sitesCsv").orEmpty()
                val cleanCsv = DefaultSites.toCsv(DefaultSites.parseCsv(rawCsv))
                if (cleanCsv.isNotBlank() && cleanCsv != rawCsv.trim()) {
                    ops.add { b ->
                        b.update(
                            doc.reference,
                            mapOf(
                                "sitesCsv" to cleanCsv,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    fixedCount++
                }
            }

            FIRM_SCOPED_COLLECTIONS.forEach { colName ->
                val snap = userRef.collection(colName).get().await()
                snap.documents.forEach { doc ->
                    val updates = mutableMapOf<String, Any>()
                    val rawSite = doc.getString("siteLocation").orEmpty()
                    if (rawSite.isNotBlank()) {
                        val canonSite = DefaultSites.canonicalSiteName(rawSite)
                        if (canonSite.isNotBlank() && canonSite != rawSite) {
                            updates["siteLocation"] = canonSite
                        }
                    }
                    if (colName == "candidates") {
                        val rawPref = doc.getString("preferredSite").orEmpty()
                        if (rawPref.isNotBlank()) {
                            val canonPref = DefaultSites.canonicalSiteName(rawPref)
                            if (canonPref.isNotBlank() && canonPref != rawPref) {
                                updates["preferredSite"] = canonPref
                            }
                        }
                    }
                    if (colName == "employees") {
                        val rawFirm = doc.getString("firmId").orEmpty()
                        val rawFirmName = doc.getString("firmName").orEmpty()
                        if (rawFirm.isNotBlank()) {
                            val canonFirm = canonicalizeFirmId(rawFirm, rawFirmName)
                            if (canonFirm != rawFirm) {
                                updates["firmId"] = canonFirm
                                DefaultFirms.list.firstOrNull { it.id == canonFirm }?.companyName?.let {
                                    updates["firmName"] = it
                                }
                            }
                        }
                    }
                    if (updates.isNotEmpty()) {
                        updates["updatedAt"] = FieldValue.serverTimestamp()
                        ops.add { b -> b.update(doc.reference, updates) }
                        fixedCount++
                    }
                }
            }

            val trSnap = userRef.collection("worker_transfers").get().await()
            trSnap.documents.forEach { doc ->
                val updates = mutableMapOf<String, Any>()
                val rawFrom = doc.getString("fromSite").orEmpty()
                if (rawFrom.isNotBlank()) {
                    val canonFrom = DefaultSites.canonicalSiteName(rawFrom)
                    if (canonFrom.isNotBlank() && canonFrom != rawFrom) updates["fromSite"] = canonFrom
                }
                val rawTo = doc.getString("toSite").orEmpty()
                if (rawTo.isNotBlank()) {
                    val canonTo = DefaultSites.canonicalSiteName(rawTo)
                    if (canonTo.isNotBlank() && canonTo != rawTo) updates["toSite"] = canonTo
                }
                if (updates.isNotEmpty()) {
                    updates["updatedAt"] = FieldValue.serverTimestamp()
                    ops.add { b -> b.update(doc.reference, updates) }
                    fixedCount++
                }
            }

            ops.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { it(batch) }
                batch.commit().await()
            }
            Result.success(fixedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Partial update for applying checked OCR fields onto an existing employee without touching other fields.
     */
    suspend fun updateEmployeeFields(
        userId: String,
        employeeId: String,
        fields: Map<String, String>
    ): Result<Unit> {
        val path = "users/$userId/employees/$employeeId"
        return try {
            val uid = requireMatchingUid(userId)
            val updates = mutableMapOf<String, Any>()
            val allowed = setOf(
                "fullName", "fatherOrSpouseName", "dateOfBirth", "gender",
                "aadhaarNumber", "panNumber", "bankName", "bankAccountNumber",
                "ifscCode", "address", "mobileNumber", "emergencyContact", "bloodGroup"
            )
            fields.forEach { (k, raw) ->
                if (k !in allowed) return@forEach
                val v = raw.trim()
                if (v.isEmpty()) return@forEach
                updates[k] = when (k) {
                    "panNumber", "ifscCode", "bloodGroup" -> v.uppercase(Locale.US)
                    "aadhaarNumber" -> v.filter { it.isDigit() }.take(12)
                    "dateOfBirth" -> com.example.data.model.PayrollFormatters.normalizeDateToIso(v).take(20)
                    else -> v.take(250)
                }
            }
            if (updates.isEmpty()) return Result.success(Unit)
            updates["updatedAt"] = FieldValue.serverTimestamp()
            db.collection("users").document(uid)
                .collection("employees").document(employeeId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Applies selected rows from the central 5-tab All-in-One Importer in Firestore batches.
     * Blank cells are never present in row maps, so existing non-empty fields stay protected.
     */
    suspend fun applyAllInOneImport(
        userId: String,
        targetFirm: BusinessProfile,
        targetSite: String,
        targetMonthYear: String,
        rows: List<ImportPreviewRow>
    ): Result<AllInOneCommitSummary> {
        val path = "users/$userId"
        return try {
            val uid = requireMatchingUid(userId)
            val userRef = db.collection("users").document(uid)
            val empCol = userRef.collection("employees")
            val attCol = userRef.collection("attendance_entries")
            val advCol = userRef.collection("advances")

            val attIds = rows
                .filter { it.tabKind == ImportTabKind.ATTENDANCE && it.matchedEmployee != null }
                .map { AttendanceEntry.docIdFor(targetMonthYear, it.matchedEmployee!!.id) }
                .toSet()
            val existingAttIds = if (attIds.isNotEmpty()) {
                attCol.get().await().documents.map { it.id }.toSet()
            } else emptySet()

            // Load existing employees for sequential per-firm Employee Code generation when blank
            val existingEmployeesForCodes = empCol.get().await().toObjects(Employee::class.java).toMutableList()
            // Load firm hoursPerDay from deduction_configs (default 8.0)
            val firmHoursPerDay = runCatching {
                val cfgDocs = userRef.collection("deduction_configs").get().await()
                val match = cfgDocs.documents.firstOrNull {
                    it.getString("firmId") == targetFirm.id && (it.getDouble("hoursPerDay") ?: 0.0) > 0.0
                } ?: cfgDocs.documents.firstOrNull { (it.getDouble("hoursPerDay") ?: 0.0) > 0.0 }
                (match?.getDouble("hoursPerDay") ?: 8.0).coerceIn(1.0, 24.0)
            }.getOrDefault(8.0)

            val ops = mutableListOf<(WriteBatch) -> Unit>()
            val safeFallbackOps = mutableListOf<(WriteBatch) -> Unit>()
            val pendingSkillAssign = mutableMapOf<String, String>()
            var createdEmp = 0
            var updatedEmp = 0
            var updatedAtt = 0
            var addedAdv = 0
            val defaultSite = if (targetSite != DefaultSites.ALL_SITES) DefaultSites.canonicalSiteName(targetSite) else ""

            rows.forEach { row ->
                when (row.tabKind) {
                    ImportTabKind.EMPLOYEES, ImportTabKind.ACTUAL_RATES, ImportTabKind.COMPLIANCE_RATES, ImportTabKind.BANK -> {
                        val existing = row.matchedEmployee
                        val payload = mutableMapOf<String, Any>()
                        row.rawText.forEach { (k, v) ->
                            val clean = v.trim()
                            if (clean.isEmpty()) return@forEach
                            when (k) {
                                "pfApplicable", "esicApplicable", "ptrcApplicable", "mlwfApplicable" ->
                                    payload[k] = clean.equals("true", ignoreCase = true)
                                "siteLocation" ->
                                    payload[k] = DefaultSites.canonicalSiteName(clean).take(120)
                                else -> payload[k] = clean.take(250)
                            }
                        }
                        row.rawNumeric.forEach { (k, v) ->
                            payload[k] = v.coerceAtLeast(0.0)
                        }
                        val skillIdVal = (payload["skillLevelId"] as? String).orEmpty().trim()
                        if (existing != null) {
                            if (payload.isNotEmpty()) {
                                payload["updatedAt"] = FieldValue.serverTimestamp()
                                val ref = empCol.document(existing.id)
                                val safePayload = payload.toMutableMap().apply {
                                    remove("skillLevelId")
                                    remove("skillLevelName")
                                }
                                ops.add { b -> b.update(ref, payload) }
                                if (safePayload.size > 1) safeFallbackOps.add { b -> b.update(ref, safePayload) }
                                if (skillIdVal.isNotEmpty()) pendingSkillAssign[existing.id] = skillIdVal
                                updatedEmp++
                            }
                        } else if (row.tabKind == ImportTabKind.EMPLOYEES) {
                            val newName = (payload["fullName"] as? String).orEmpty().ifBlank { row.displayName }
                            if (newName.isNotBlank()) {
                                if ((payload["empCode"] as? String).orEmpty().isBlank()) {
                                    val generatedCode = PayrollFormatters.generateNextEmpCodeForFirm(
                                        allEmployees = existingEmployeesForCodes,
                                        firmId = targetFirm.id,
                                        firmShortCode = targetFirm.shortCode,
                                        firmName = targetFirm.companyName
                                    )
                                    payload["empCode"] = generatedCode
                                    existingEmployeesForCodes.add(
                                        Employee(
                                            id = "pending_$createdEmp",
                                            firmId = targetFirm.id,
                                            empCode = generatedCode,
                                            fullName = newName
                                        )
                                    )
                                }
                                payload["userId"] = uid
                                payload["firmId"] = targetFirm.id
                                payload["firmName"] = targetFirm.companyName
                                payload["fullName"] = newName
                                payload.putIfAbsent("siteLocation", defaultSite)
                                payload.putIfAbsent("employmentStatus", EmploymentStatus.ACTIVE.name)
                                payload["createdAt"] = FieldValue.serverTimestamp()
                                payload["updatedAt"] = FieldValue.serverTimestamp()
                                val ref = empCol.document()
                                val safePayload = payload.toMutableMap().apply {
                                    remove("skillLevelId")
                                    remove("skillLevelName")
                                }
                                ops.add { b -> b.set(ref, payload) }
                                safeFallbackOps.add { b -> b.set(ref, safePayload) }
                                if (skillIdVal.isNotEmpty()) pendingSkillAssign[ref.id] = skillIdVal
                                createdEmp++
                            }
                        }
                    }

                    ImportTabKind.ATTENDANCE -> {
                        val emp = row.matchedEmployee ?: return@forEach
                        val docId = AttendanceEntry.docIdFor(targetMonthYear, emp.id)
                        val ref = attCol.document(docId)
                        val cleanEmpSite = DefaultSites.canonicalSiteName(emp.siteLocation)
                        val otDaysVal = row.rawNumeric["otDays"]
                        val explicitOtHours = row.rawNumeric["otHours"]
                        val resolvedOtHours = when {
                            explicitOtHours != null -> explicitOtHours.coerceAtLeast(0.0)
                            otDaysVal != null -> (otDaysVal.coerceAtLeast(0.0) * firmHoursPerDay)
                            else -> null
                        }
                        if (existingAttIds.contains(docId)) {
                            val updates = mutableMapOf<String, Any>(
                                "firmId" to emp.firmId,
                                "firmName" to emp.firmName,
                                "siteLocation" to cleanEmpSite,
                                "employeeName" to emp.fullName,
                                "empCode" to emp.empCode,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                            row.rawNumeric.forEach { (k, v) -> updates[k] = v.coerceAtLeast(0.0) }
                            if (explicitOtHours == null && resolvedOtHours != null) {
                                updates["otHours"] = resolvedOtHours
                            }
                            row.rawText["remarks"]?.takeIf { it.isNotBlank() }?.let { updates["remarks"] = it.take(250) }
                            val op: (WriteBatch) -> Unit = { b -> b.update(ref, updates) }
                            ops.add(op)
                            safeFallbackOps.add(op)
                            updatedAtt++
                        } else {
                            val createMap = mutableMapOf<String, Any>(
                                "userId" to uid,
                                "firmId" to emp.firmId,
                                "firmName" to emp.firmName,
                                "siteLocation" to cleanEmpSite,
                                "employeeId" to emp.id,
                                "employeeName" to emp.fullName,
                                "empCode" to emp.empCode,
                                "monthYear" to targetMonthYear,
                                "totalWorkingDays" to (row.rawNumeric["totalWorkingDays"] ?: 26.0),
                                "presentDays" to (row.rawNumeric["presentDays"] ?: 0.0),
                                "otDays" to (otDaysVal ?: 0.0),
                                "otHours" to (resolvedOtHours ?: 0.0),
                                "pieceUnits" to (row.rawNumeric["pieceUnits"] ?: 0.0),
                                "pieceRate" to (row.rawNumeric["pieceRate"] ?: 0.0),
                                "actualAdvance" to 0.0,
                                "actualOtherDeduction" to 0.0,
                                "complianceAdvance" to 0.0,
                                "complianceOtherDeduction" to 0.0,
                                "advanceCarryForward" to 0.0,
                                "remarks" to row.rawText["remarks"].orEmpty(),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                            val op: (WriteBatch) -> Unit = { b -> b.set(ref, createMap) }
                            ops.add(op)
                            safeFallbackOps.add(op)
                            updatedAtt++
                        }
                    }

                    ImportTabKind.ADVANCES -> {
                        val emp = row.matchedEmployee ?: return@forEach
                        val amount = row.rawNumeric["amount"] ?: return@forEach
                        if (amount <= 0.0) return@forEach
                        val advDate = row.rawText["entryDate"].orEmpty()
                            .ifBlank { java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date()) }
                        val advMonth = if (Regex("^\\d{4}-\\d{2}").containsMatchIn(advDate)) advDate.take(7) else targetMonthYear
                        val advType = row.rawText["type"].orEmpty().ifBlank { AdvanceType.ADVANCE.name }
                        val payMode = row.rawText["paymentMode"].orEmpty().ifBlank { "Cash" }
                        val ref = advCol.document()
                        val createMap = mapOf(
                            "userId" to uid,
                            "employeeId" to emp.id,
                            "employeeName" to emp.fullName,
                            "firmId" to emp.firmId,
                            "siteLocation" to DefaultSites.canonicalSiteName(emp.siteLocation),
                            "monthYear" to advMonth,
                            "entryDate" to advDate,
                            "type" to advType,
                            "amount" to amount,
                            "paymentMode" to payMode,
                            "sourceSlipId" to "",
                            "note" to row.rawText["note"].orEmpty(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        val op: (WriteBatch) -> Unit = { b -> b.set(ref, createMap) }
                        ops.add(op)
                        safeFallbackOps.add(op)
                        addedAdv++
                    }
                }
            }

            try {
                ops.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { it(batch) }
                    batch.commit().await()
                }
            } catch (writeErr: Exception) {
                if (!isPermissionDenied(writeErr)) throw writeErr
                safeFallbackOps.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { it(batch) }
                    batch.commit().await()
                }
            }
            if (pendingSkillAssign.isNotEmpty()) {
                runCatching { updateSkillRegistryAssignments(uid, pendingSkillAssign) }
            }

            Result.success(
                AllInOneCommitSummary(
                    createdEmployees = createdEmp,
                    updatedEmployees = updatedEmp,
                    updatedAttendance = updatedAtt,
                    addedAdvances = addedAdv
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // ---- Worker Skill Levels & Standard Rate Cards (with Live Permission-Free Cloud Registry Fallback) ----
    private data class SkillRegistryPayload(
        val skills: List<SkillLevel> = emptyList(),
        val assignments: Map<String, String> = emptyMap(),
        val empCompBreakups: Map<String, ComplianceWageBreakup> = emptyMap()
    )

    private fun parseBreakupJson(obj: JSONObject?): ComplianceWageBreakup {
        if (obj == null) return ComplianceWageBreakup()
        fun d(k: String): Double = obj.optDouble(k, 0.0).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        val customObj = obj.optJSONObject("customAmounts")
        val customMap = mutableMapOf<String, Double>()
        if (customObj != null) {
            val ks = customObj.keys()
            while (ks.hasNext()) {
                val key = ks.next()
                val valNum = customObj.optDouble(key, 0.0)
                if (key.isNotBlank() && valNum.isFinite() && valNum > 0.0) customMap[key] = valNum
            }
        }
        return ComplianceWageBreakup(
            basic = d("basic"),
            da = d("da"),
            hra = d("hra"),
            teaCanteen = d("teaCanteen"),
            conveyance = d("conveyance"),
            washing = d("washing"),
            leaveWithWages = d("leaveWithWages"),
            customAmounts = customMap
        ).sanitized()
    }

    private fun breakupToJson(bk: ComplianceWageBreakup): JSONObject {
        val s = bk.sanitized()
        return JSONObject().apply {
            put("basic", s.basic)
            put("da", s.da)
            put("hra", s.hra)
            put("teaCanteen", s.teaCanteen)
            put("conveyance", s.conveyance)
            put("washing", s.washing)
            put("leaveWithWages", s.leaveWithWages)
            if (s.customAmounts.isNotEmpty()) {
                val cObj = JSONObject()
                s.customAmounts.forEach { (k, v) -> if (k.isNotBlank() && v > 0.0) cObj.put(k, v) }
                put("customAmounts", cObj)
            }
        }
    }

    private fun parseSkillRegistryJson(rawJson: String): SkillRegistryPayload {
        if (rawJson.isBlank()) return SkillRegistryPayload()
        return runCatching {
            val root = JSONObject(rawJson)
            val skillsArr = root.optJSONArray("skills") ?: JSONArray()
            val skills = buildList {
                for (i in 0 until skillsArr.length()) {
                    val obj = skillsArr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").trim()
                    val name = obj.optString("name", "").trim()
                    if (id.isEmpty() || name.isEmpty()) continue
                    val nestedBreakup = obj.optJSONObject("complianceBreakup")?.let { parseBreakupJson(it) }
                    val flatCustomObj = obj.optJSONObject("compCustomAmounts")
                    val flatCustomMap = mutableMapOf<String, Double>()
                    if (flatCustomObj != null) {
                        val ks = flatCustomObj.keys()
                        while (ks.hasNext()) {
                            val key = ks.next()
                            val valNum = flatCustomObj.optDouble(key, 0.0)
                            if (key.isNotBlank() && valNum.isFinite() && valNum > 0.0) flatCustomMap[key] = valNum
                        }
                    }
                    val flatBreakup = ComplianceWageBreakup(
                        basic = obj.optDouble("compBasic", 0.0).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                        da = obj.optDouble("compDa", 0.0).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                        hra = obj.optDouble("compHra", 0.0).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                        teaCanteen = obj.optDouble("compTeaCanteen", 0.0).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                        conveyance = obj.optDouble("compConveyance", 0.0).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                        washing = obj.optDouble("compWashing", 0.0).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                        leaveWithWages = obj.optDouble("compLeaveWithWages", 0.0).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                        customAmounts = flatCustomMap
                    ).sanitized()
                    val finalBreakup = if (nestedBreakup != null && nestedBreakup.isConfigured) nestedBreakup else flatBreakup
                    add(
                        SkillLevel(
                            id = id,
                            firmId = obj.optString("firmId", "").trim(),
                            siteLocation = obj.optString("siteLocation", "").trim()
                                .takeIf { it.isNotEmpty() && !it.equals(DefaultSites.ALL_SITES, true) }
                                ?.let { DefaultSites.canonicalSiteName(it) }.orEmpty(),
                            name = name,
                            shortCode = obj.optString("shortCode", "").trim(),
                            actualDailyRate = obj.optDouble("actualDailyRate", 0.0).takeIf { it.isFinite() } ?: 0.0,
                            actualOtHourlyRate = obj.optDouble("actualOtHourlyRate", 0.0).takeIf { it.isFinite() } ?: 0.0,
                            complianceDailyRate = obj.optDouble("complianceDailyRate", 0.0).takeIf { it.isFinite() } ?: 0.0,
                            complianceOtHourlyRate = obj.optDouble("complianceOtHourlyRate", 0.0).takeIf { it.isFinite() } ?: 0.0,
                            complianceBreakup = finalBreakup,
                            sortOrder = obj.optInt("sortOrder", 0),
                            notes = obj.optString("notes", "").trim()
                        )
                    )
                }
            }
            val assignObj = root.optJSONObject("assignments") ?: JSONObject()
            val assignments = mutableMapOf<String, String>()
            val keys = assignObj.keys()
            while (keys.hasNext()) {
                val empId = keys.next()
                val skillId = assignObj.optString(empId, "").trim()
                if (empId.isNotBlank() && skillId.isNotBlank()) {
                    assignments[empId] = skillId
                }
            }
            val empBkObj = root.optJSONObject("empCompBreakups") ?: JSONObject()
            val empCompBreakups = mutableMapOf<String, ComplianceWageBreakup>()
            val bkKeys = empBkObj.keys()
            while (bkKeys.hasNext()) {
                val empId = bkKeys.next()
                val bk = parseBreakupJson(empBkObj.optJSONObject(empId))
                if (empId.isNotBlank() && bk.isConfigured) {
                    empCompBreakups[empId] = bk
                }
            }
            SkillRegistryPayload(skills = skills, assignments = assignments, empCompBreakups = empCompBreakups)
        }.getOrElse { SkillRegistryPayload() }
    }

    private fun serializeSkillRegistry(payload: SkillRegistryPayload): String {
        val root = JSONObject()
        root.put("v", 3)
        val arr = JSONArray()
        payload.skills.sortedWith(compareBy({ it.firmId }, { it.siteLocation }, { it.sortOrder }, { it.name.lowercase(Locale.US) })).forEach { sk ->
            val bk = sk.complianceBreakup.sanitized()
            arr.put(
                JSONObject().apply {
                    put("id", sk.id)
                    put("firmId", sk.firmId.trim())
                    put("siteLocation", sk.siteLocation.trim())
                    put("name", sk.name)
                    put("shortCode", sk.shortCode)
                    put("actualDailyRate", sk.actualDailyRate.coerceIn(0.0, 500_000.0))
                    put("actualOtHourlyRate", sk.actualOtHourlyRate.coerceIn(0.0, 100_000.0))
                    put("complianceDailyRate", sk.complianceDailyRate.coerceIn(0.0, 500_000.0))
                    put("complianceOtHourlyRate", sk.complianceOtHourlyRate.coerceIn(0.0, 100_000.0))
                    put("compBasic", bk.basic)
                    put("compDa", bk.da)
                    put("compHra", bk.hra)
                    put("compTeaCanteen", bk.teaCanteen)
                    put("compConveyance", bk.conveyance)
                    put("compWashing", bk.washing)
                    put("compLeaveWithWages", bk.leaveWithWages)
                    if (bk.customAmounts.isNotEmpty()) {
                        val cObj = JSONObject()
                        bk.customAmounts.forEach { (k, v) -> if (k.isNotBlank() && v > 0.0) cObj.put(k, v) }
                        put("compCustomAmounts", cObj)
                    }
                    put("sortOrder", sk.sortOrder)
                    put("notes", sk.notes)
                }
            )
        }
        root.put("skills", arr)
        val assignObj = JSONObject()
        payload.assignments.forEach { (empId, skillId) ->
            if (empId.isNotBlank() && skillId.isNotBlank()) assignObj.put(empId, skillId)
        }
        root.put("assignments", assignObj)
        val empBkObj = JSONObject()
        payload.empCompBreakups.forEach { (empId, bk) ->
            val clean = bk.sanitized()
            if (empId.isNotBlank() && clean.isConfigured) {
                empBkObj.put(empId, breakupToJson(clean))
            }
        }
        root.put("empCompBreakups", empBkObj)
        return root.toString()
    }

    fun observeEmployeeComplianceBreakups(userId: String): Flow<Map<String, ComplianceWageBreakup>> =
        observeSkillRegistry(userId).map { it.empCompBreakups }

    suspend fun saveEmployeeComplianceBreakup(
        userId: String,
        employeeId: String,
        breakup: ComplianceWageBreakup
    ): Result<Unit> = try {
        val uid = requireMatchingUid(userId)
        val cleanId = employeeId.trim()
        require(cleanId.isNotEmpty()) { "Employee ID is required." }
        val current = readSkillRegistry(uid)
        val next = current.empCompBreakups.toMutableMap()
        val sanitized = breakup.sanitized()
        if (sanitized.isConfigured) next[cleanId] = sanitized else next.remove(cleanId)
        writeSkillRegistry(uid, current.copy(empCompBreakups = next))
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/$userId/profile/$SKILL_REGISTRY_PROFILE_ID")
        Result.failure(e)
    }

    private fun observeSkillRegistry(userId: String): Flow<SkillRegistryPayload> =
        db.collection("users").document(userId)
            .collection("profile").document(SKILL_REGISTRY_PROFILE_ID)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) SkillRegistryPayload()
                else parseSkillRegistryJson(snap.getString("defaultSlipFooter").orEmpty())
            }
            .catch { emit(SkillRegistryPayload()) }

    private suspend fun readSkillRegistry(userId: String): SkillRegistryPayload {
        val snap = db.collection("users").document(userId)
            .collection("profile").document(SKILL_REGISTRY_PROFILE_ID)
            .get().await()
        if (!snap.exists()) return SkillRegistryPayload()
        return parseSkillRegistryJson(snap.getString("defaultSlipFooter").orEmpty())
    }

    private suspend fun writeSkillRegistry(userId: String, payload: SkillRegistryPayload) {
        val docRef = db.collection("users").document(userId)
            .collection("profile").document(SKILL_REGISTRY_PROFILE_ID)
        val existing = docRef.get().await()
        val json = serializeSkillRegistry(payload)
        if (existing.exists()) {
            docRef.update(
                mapOf(
                    "companyName" to "Skill Registry",
                    "shortCode" to "SKL",
                    "sitesCsv" to "",
                    "defaultSlipFooter" to json,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            docRef.set(
                mapOf(
                    "userId" to userId,
                    "companyName" to "Skill Registry",
                    "shortCode" to "SKL",
                    "ownerName" to "",
                    "phone" to "",
                    "email" to "",
                    "address" to "",
                    "gstNumber" to "",
                    "panNumber" to "",
                    "sitesCsv" to "",
                    "defaultSlipFooter" to json,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    fun observeAiBriefing(userId: String): Flow<String> =
        db.collection("users").document(userId)
            .collection("profile").document(AI_BRIEFING_PROFILE_ID)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) "" else snap.getString("defaultSlipFooter").orEmpty()
            }
            .catch { emit("") }

    suspend fun saveAiBriefing(userId: String, json: String): Result<Unit> = try {
        val uid = requireMatchingUid(userId)
        val docRef = db.collection("users").document(uid)
            .collection("profile").document(AI_BRIEFING_PROFILE_ID)
        val existing = docRef.get().await()
        if (existing.exists()) {
            docRef.update(
                mapOf(
                    "companyName" to "AI Briefing",
                    "shortCode" to "AI",
                    "sitesCsv" to "",
                    "defaultSlipFooter" to json,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "companyName" to "AI Briefing",
                    "shortCode" to "AI",
                    "ownerName" to "",
                    "phone" to "",
                    "email" to "",
                    "address" to "",
                    "gstNumber" to "",
                    "panNumber" to "",
                    "sitesCsv" to "",
                    "defaultSlipFooter" to json,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/$userId/profile/$AI_BRIEFING_PROFILE_ID")
        Result.failure(e)
    }

    private suspend fun updateSkillRegistryAssignments(userId: String, changes: Map<String, String>) {
        if (changes.isEmpty()) return
        val current = readSkillRegistry(userId)
        val nextAssign = current.assignments.toMutableMap()
        changes.forEach { (empId, skillId) ->
            if (empId.isBlank()) return@forEach
            if (skillId.isBlank()) nextAssign.remove(empId) else nextAssign[empId] = skillId
        }
        writeSkillRegistry(userId, current.copy(assignments = nextAssign))
    }

    fun observeSkillLevels(userId: String): Flow<List<SkillLevel>> {
        val nativeFlow = db.collection("users").document(userId).collection("skill_levels")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    SkillLevel::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                if (isPermissionDenied(error)) {
                    emit(emptyList())
                } else {
                    logIfActiveFirestoreError(error, OperationType.LIST, "users/$userId/skill_levels", userId)
                    emit(emptyList())
                }
            }
        return combine(nativeFlow, observeSkillRegistry(userId)) { nativeList, registry ->
            val merged = linkedMapOf<String, SkillLevel>()
            nativeList.forEach { merged[it.id] = it }
            registry.skills.forEach { merged[it.id] = it }
            merged.values.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase(Locale.US) }))
        }
    }

    suspend fun saveSkillLevel(userId: String, skill: SkillLevel): Result<String> {
        val isCreate = skill.id.isBlank()
        var docPath = "users/$userId/skill_levels/${skill.id}"
        return try {
            val uid = requireMatchingUid(userId)
            val cleanName = skill.name.trim().take(60)
            require(cleanName.isNotEmpty()) { "Skill level name is required." }
            val resolvedId = if (isCreate) {
                "sk_${System.currentTimeMillis()}_${(100..999).random()}"
            } else {
                skill.id.trim()
            }
            val cleanFirmId = skill.firmId.trim().takeUnless { it == DefaultFirms.ALL_FIRMS_ID }.orEmpty()
            val cleanSite = skill.siteLocation.trim()
                .takeIf { it.isNotEmpty() && !it.equals(DefaultSites.ALL_SITES, true) }
                ?.let { DefaultSites.canonicalSiteName(it) }.orEmpty()
            val cleanBreakup = skill.complianceBreakup.sanitized()
            val resolvedCompDaily = if (cleanBreakup.isConfigured) cleanBreakup.total else skill.complianceDailyRate.coerceIn(0.0, 500_000.0)
            val normalizedSkill = skill.copy(
                id = resolvedId,
                firmId = cleanFirmId,
                siteLocation = cleanSite,
                name = cleanName,
                shortCode = skill.shortCode.trim().uppercase(Locale.US).take(12),
                actualDailyRate = skill.actualDailyRate.coerceIn(0.0, 500_000.0),
                actualOtHourlyRate = skill.actualOtHourlyRate.coerceIn(0.0, 100_000.0),
                complianceDailyRate = resolvedCompDaily,
                complianceOtHourlyRate = skill.complianceOtHourlyRate.coerceIn(0.0, 100_000.0),
                complianceBreakup = cleanBreakup,
                sortOrder = skill.sortOrder.coerceIn(0, 10_000),
                notes = skill.notes.trim().take(250)
            )
            // Always persist firm/site-scoped skills in cb_skill_registry so zero permission errors
            // occur against live rules (which don't yet include firmId/siteLocation on skill_levels).
            val currentRegistry = readSkillRegistry(uid)
            val updatedList = currentRegistry.skills.filterNot { it.id == resolvedId } + normalizedSkill
            writeSkillRegistry(uid, currentRegistry.copy(skills = updatedList))
            // Best-effort mirror to native collection only for legacy unscoped skills
            if (!normalizedSkill.isFirmSpecific && !normalizedSkill.isSiteSpecific) {
                runCatching {
                    val docRef = db.collection("users").document(uid).collection("skill_levels").document(resolvedId)
                    val fields = mapOf(
                        "name" to normalizedSkill.name,
                        "shortCode" to normalizedSkill.shortCode,
                        "actualDailyRate" to normalizedSkill.actualDailyRate,
                        "actualOtHourlyRate" to normalizedSkill.actualOtHourlyRate,
                        "complianceDailyRate" to normalizedSkill.complianceDailyRate,
                        "complianceOtHourlyRate" to normalizedSkill.complianceOtHourlyRate,
                        "sortOrder" to normalizedSkill.sortOrder,
                        "notes" to normalizedSkill.notes,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (isCreate) {
                        docRef.set(fields + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
                    } else {
                        val existing = docRef.get().await()
                        if (existing.exists()) docRef.update(fields).await()
                        else docRef.set(fields + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
                    }
                }
            }
            Result.success(resolvedId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSkillLevel(userId: String, skillId: String): Result<Unit> {
        val docPath = "users/$userId/skill_levels/$skillId"
        return try {
            val uid = requireMatchingUid(userId)
            require(skillId.isNotBlank()) { "Skill level ID is required." }
            var nativeDeleted = false
            try {
                db.collection("users").document(uid)
                    .collection("skill_levels").document(skillId)
                    .delete().await()
                nativeDeleted = true
            } catch (delErr: Exception) {
                if (!isPermissionDenied(delErr)) throw delErr
            }
            // Always clean out of registry if present
            val current = readSkillRegistry(uid)
            val nextSkills = current.skills.filterNot { it.id == skillId }
            val nextAssign = current.assignments.filterValues { it != skillId }
            if (nextSkills.size != current.skills.size || nextAssign.size != current.assignments.size || !nativeDeleted) {
                writeSkillRegistry(uid, current.copy(skills = nextSkills, assignments = nextAssign))
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun seedDefaultSkillLevels(
        userId: String,
        firmId: String = "",
        siteLocation: String = ""
    ): Result<Int> {
        val path = "users/$userId/profile/$SKILL_REGISTRY_PROFILE_ID"
        return try {
            val uid = requireMatchingUid(userId)
            val cleanFirmId = firmId.trim().takeUnless { it == DefaultFirms.ALL_FIRMS_ID }.orEmpty()
            val cleanSite = siteLocation.trim()
                .takeIf { it.isNotEmpty() && !it.equals(DefaultSites.ALL_SITES, true) }
                ?.let { DefaultSites.canonicalSiteName(it) }.orEmpty()
            val current = readSkillRegistry(uid)
            val existingIds = current.skills.map { it.id }.toSet()
            val existingNamesInScope = current.skills
                .filter { it.firmId == cleanFirmId && it.siteLocation.equals(cleanSite, ignoreCase = true) }
                .map { DefaultSkillLevels.normalizeKey(it.name) }
                .toSet()
            val toAdd = DefaultSkillLevels.starters.mapNotNull { preset ->
                val scopedId = DefaultSkillLevels.scopedIdForPreset(preset.id, cleanFirmId, cleanSite)
                val nameKey = DefaultSkillLevels.normalizeKey(preset.name)
                if (existingIds.contains(scopedId) || existingNamesInScope.contains(nameKey)) null
                else preset.copy(id = scopedId, firmId = cleanFirmId, siteLocation = cleanSite)
            }
            if (toAdd.isNotEmpty()) {
                writeSkillRegistry(uid, current.copy(skills = current.skills + toAdd))
            }
            Result.success(toAdd.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun assignSkillLevelBatch(
        userId: String,
        employeeIds: List<String>,
        skill: SkillLevel,
        applyActualRates: Boolean = true,
        applyComplianceRates: Boolean = true,
        updateDesignation: Boolean = false
    ): Result<Int> {
        val uniqueIds = employeeIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (uniqueIds.isEmpty()) {
            return Result.failure(IllegalArgumentException("Select at least one employee."))
        }
        val path = "users/$userId/employees"
        return try {
            val uid = requireMatchingUid(userId)
            val empCol = db.collection("users").document(uid).collection("employees")
            val rateUpdates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (updateDesignation && skill.name.isNotBlank()) {
                rateUpdates["designation"] = skill.name.trim().take(80)
            }
            if (applyActualRates) {
                if (skill.actualDailyRate > 0.0) rateUpdates["actualDailyRate"] = skill.actualDailyRate.coerceIn(0.0, 500_000.0)
                if (skill.actualOtHourlyRate > 0.0) rateUpdates["actualOtHourlyRate"] = skill.actualOtHourlyRate.coerceIn(0.0, 100_000.0)
            }
            if (applyComplianceRates) {
                if (skill.complianceDailyRate > 0.0) rateUpdates["complianceDailyRate"] = skill.complianceDailyRate.coerceIn(0.0, 500_000.0)
                if (skill.complianceOtHourlyRate > 0.0) rateUpdates["complianceOtHourlyRate"] = skill.complianceOtHourlyRate.coerceIn(0.0, 100_000.0)
            }
            val fullUpdates = rateUpdates.toMutableMap().apply {
                put("skillLevelId", skill.id.trim().take(128))
                put("skillLevelName", skill.name.trim().take(60))
            }
            try {
                uniqueIds.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { empId -> batch.update(empCol.document(empId), fullUpdates) }
                    batch.commit().await()
                }
            } catch (writeErr: Exception) {
                if (!isPermissionDenied(writeErr)) throw writeErr
                // Live Firestore rules do not yet allow skillLevelId/skillLevelName on employees;
                // persist numeric rates on employees directly and store mappings in cb_skill_registry.
                if (rateUpdates.size > 1) {
                    uniqueIds.chunked(400).forEach { chunk ->
                        val batch = db.batch()
                        chunk.forEach { empId -> batch.update(empCol.document(empId), rateUpdates) }
                        batch.commit().await()
                    }
                }
            }
            runCatching {
                val cur = readSkillRegistry(uid)
                val nextAssign = cur.assignments.toMutableMap()
                val nextEmpBk = cur.empCompBreakups.toMutableMap()
                val skillBk = skill.complianceBreakup.sanitized()
                uniqueIds.forEach { empId ->
                    nextAssign[empId] = skill.id.trim()
                    if (applyComplianceRates) {
                        if (skillBk.isConfigured) nextEmpBk[empId] = skillBk
                        else nextEmpBk.remove(empId)
                    }
                }
                writeSkillRegistry(uid, cur.copy(assignments = nextAssign, empCompBreakups = nextEmpBk))
            }
            Result.success(uniqueIds.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun logIfActiveFirestoreError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    companion object {
        const val LEGACY_PROFILE_DOC_ID = "business"
        const val SKILL_REGISTRY_PROFILE_ID = "cb_skill_registry"
        const val AI_BRIEFING_PROFILE_ID = "cb_ai_briefing"

        fun isPermissionDenied(error: Throwable?): Boolean {
            if (error == null) return false
            return generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .any { it.code == FirebaseFirestoreException.Code.PERMISSION_DENIED }
        }

        val LEGACY_FIRM_ID_MAP: Map<String, String> = mapOf(
            "utility_engineering" to DefaultFirms.UTILITY_ID,
            "vedant_engineering" to DefaultFirms.VEDANT_ID,
            "utility" to DefaultFirms.UTILITY_ID,
            "vedant" to DefaultFirms.VEDANT_ID
        )

        private val FIRM_SCOPED_COLLECTIONS = listOf(
            "employees", "attendance_entries", "salary_slips", "advances",
            "site_expenses", "ppe_issues", "job_requisitions", "candidates",
            "monthly_billing", "client_ra_bills", "compliance_records",
            "site_incidents", "exit_settlements"
        )

        fun canonicalizeFirmId(rawId: String, companyName: String = ""): String {
            LEGACY_FIRM_ID_MAP[rawId]?.let { return it }
            val norm = companyName.trim().lowercase(Locale.US)
            return when {
                norm.contains("utility engineering") -> DefaultFirms.UTILITY_ID
                norm.contains("vedant engineering") -> DefaultFirms.VEDANT_ID
                else -> rawId
            }
        }
    }
}
