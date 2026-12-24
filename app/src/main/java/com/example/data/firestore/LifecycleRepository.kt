package com.example.data.firestore

import android.content.Context
import com.example.R
import com.example.data.model.AdvanceEntry
import com.example.data.model.AdvanceType
import com.example.data.model.ClientRaBill
import com.example.data.model.ComplianceRecord
import com.example.data.model.Employee
import com.example.data.model.EmploymentStatus
import com.example.data.model.ExitSettlement
import com.example.data.model.PpeStatus
import com.example.data.model.SiteIncident
import com.example.data.model.WorkerTransfer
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class LifecycleRepository(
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

    private fun userRoot(userId: String) = db.collection("users").document(userId)

    fun observeTransfers(userId: String): Flow<List<WorkerTransfer>> =
        userRoot(userId).collection("worker_transfers")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    WorkerTransfer::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.transferDate }
            }
            .catch { error ->
                logIfActiveFirestoreError(error, OperationType.LIST, "users/$userId/worker_transfers", userId)
                throw error
            }

    fun observeExitSettlements(userId: String): Flow<List<ExitSettlement>> =
        userRoot(userId).collection("exit_settlements")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    ExitSettlement::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.dateOfExit }
            }
            .catch { error ->
                logIfActiveFirestoreError(error, OperationType.LIST, "users/$userId/exit_settlements", userId)
                throw error
            }

    fun observeRaBills(userId: String): Flow<List<ClientRaBill>> =
        userRoot(userId).collection("client_ra_bills")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    ClientRaBill::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.billDate.ifBlank { it.monthYear } }
            }
            .catch { error ->
                logIfActiveFirestoreError(error, OperationType.LIST, "users/$userId/client_ra_bills", userId)
                throw error
            }

    fun observeComplianceRecords(userId: String): Flow<List<ComplianceRecord>> =
        userRoot(userId).collection("compliance_records")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    ComplianceRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.expiryDate.ifBlank { "9999-12-31" } }
            }
            .catch { error ->
                logIfActiveFirestoreError(error, OperationType.LIST, "users/$userId/compliance_records", userId)
                throw error
            }

    fun observeSiteIncidents(userId: String): Flow<List<SiteIncident>> =
        userRoot(userId).collection("site_incidents")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    SiteIncident::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.incidentDate }
            }
            .catch { error ->
                logIfActiveFirestoreError(error, OperationType.LIST, "users/$userId/site_incidents", userId)
                throw error
            }

    suspend fun transferEmployeeAtomic(
        userId: String,
        employee: Employee,
        toFirmId: String,
        toFirmName: String,
        toSite: String,
        transferDate: String,
        reason: String,
        note: String
    ): Result<String> {
        val path = "users/$userId/worker_transfers"
        return try {
            val uid = requireMatchingUid(userId)
            val transferRef = userRoot(uid).collection("worker_transfers").document()
            val empRef = userRoot(uid).collection("employees").document(employee.id)
            val cleanToSite = toSite.trim().take(120)
            val cleanToFirmId = toFirmId.trim().take(128)
            val cleanToFirmName = toFirmName.trim().take(120)
            val cleanDate = transferDate.trim().take(20)

            val transferMap = mapOf(
                "userId" to uid,
                "employeeId" to employee.id,
                "employeeName" to employee.fullName.trim().take(100),
                "empCode" to employee.empCode.trim().take(32),
                "fromFirmId" to employee.firmId.trim().take(128),
                "toFirmId" to cleanToFirmId,
                "fromSite" to employee.siteLocation.trim().take(120),
                "toSite" to cleanToSite,
                "transferDate" to cleanDate,
                "reason" to reason.trim().take(160),
                "note" to note.trim().take(400),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val empUpdates = mapOf(
                "firmId" to cleanToFirmId,
                "firmName" to cleanToFirmName,
                "siteLocation" to cleanToSite,
                "lastTransferDate" to cleanDate,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            db.batch().apply {
                set(transferRef, transferMap)
                update(empRef, empUpdates)
            }.commit().await()
            Result.success(transferRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun togglePortalExitStatus(
        userId: String,
        employeeId: String,
        isEpfo: Boolean,
        marked: Boolean,
        dateIso: String
    ): Result<Unit> {
        val path = "users/$userId/employees/$employeeId"
        return try {
            val uid = requireMatchingUid(userId)
            val updates = if (isEpfo) {
                mapOf(
                    "epfoExitMarked" to marked,
                    "epfoExitDate" to if (marked) dateIso.trim().take(20) else "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                mapOf(
                    "esicExitMarked" to marked,
                    "esicExitDate" to if (marked) dateIso.trim().take(20) else "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            userRoot(uid).collection("employees").document(employeeId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveExitSettlementAtomic(
        userId: String,
        settlement: ExitSettlement,
        markEmployeeInactive: Boolean,
        logAdvanceRecovery: Boolean,
        markPpeSettledIds: List<String>
    ): Result<String> {
        val path = "users/$userId/exit_settlements"
        return try {
            val uid = requireMatchingUid(userId)
            val isNew = settlement.id.isBlank()
            val ref = if (isNew) {
                userRoot(uid).collection("exit_settlements").document()
            } else {
                userRoot(uid).collection("exit_settlements").document(settlement.id)
            }
            val shouldLogRecovery = logAdvanceRecovery &&
                settlement.advanceDeduction > 0.01 &&
                !settlement.advanceRecoveryLogged

            val payload = hashMapOf<String, Any>(
                "employeeId" to settlement.employeeId.trim().take(128),
                "employeeName" to settlement.employeeName.trim().take(100),
                "empCode" to settlement.empCode.trim().take(32),
                "firmId" to settlement.firmId.trim().take(128),
                "siteLocation" to settlement.siteLocation.trim().take(120),
                "dateOfJoining" to settlement.dateOfJoining.trim().take(20),
                "dateOfExit" to settlement.dateOfExit.trim().take(20),
                "exitReason" to settlement.exitReason.trim().take(60),
                "pendingWages" to settlement.pendingWages.coerceIn(0.0, 10_000_000.0),
                "otPay" to settlement.otPay.coerceIn(0.0, 10_000_000.0),
                "bonusOrArrears" to settlement.bonusOrArrears.coerceIn(0.0, 10_000_000.0),
                "advanceDeduction" to settlement.advanceDeduction.coerceIn(0.0, 10_000_000.0),
                "ppeDeduction" to settlement.ppeDeduction.coerceIn(0.0, 10_000_000.0),
                "statutoryDeduction" to settlement.statutoryDeduction.coerceIn(0.0, 10_000_000.0),
                "otherDeduction" to settlement.otherDeduction.coerceIn(0.0, 10_000_000.0),
                "netSettlement" to settlement.netSettlement.coerceIn(-10_000_000.0, 50_000_000.0),
                "settlementStatus" to settlement.statusEnum.name,
                "paymentDate" to settlement.paymentDate.trim().take(20),
                "paymentMode" to settlement.paymentMode.trim().take(40),
                "settledPpeIdsCsv" to markPpeSettledIds.joinToString(",").ifBlank { settlement.settledPpeIdsCsv }.take(500),
                "advanceRecoveryLogged" to (settlement.advanceRecoveryLogged || shouldLogRecovery),
                "remarks" to settlement.remarks.trim().take(500),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                payload["userId"] = uid
                payload["createdAt"] = FieldValue.serverTimestamp()
            }

            val batch = db.batch()
            if (isNew) {
                batch.set(ref, payload)
            } else {
                batch.update(ref, payload)
            }

            if (markEmployeeInactive && settlement.employeeId.isNotBlank()) {
                val empRef = userRoot(uid).collection("employees").document(settlement.employeeId)
                batch.update(
                    empRef,
                    mapOf(
                        "employmentStatus" to EmploymentStatus.INACTIVE.name,
                        "dateOfExit" to settlement.dateOfExit.trim().take(20),
                        "exitReason" to settlement.exitReason.trim().take(60),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (shouldLogRecovery && settlement.employeeId.isNotBlank()) {
                val advRef = userRoot(uid).collection("advances").document()
                val monthKey = settlement.dateOfExit.take(7).ifBlank {
                    com.example.data.model.PayrollFormatters.currentMonthYear()
                }
                batch.set(
                    advRef,
                    mapOf(
                        "userId" to uid,
                        "employeeId" to settlement.employeeId.trim().take(128),
                        "employeeName" to settlement.employeeName.trim().take(100),
                        "firmId" to settlement.firmId.trim().take(128),
                        "siteLocation" to settlement.siteLocation.trim().take(120),
                        "monthYear" to monthKey,
                        "entryDate" to settlement.dateOfExit.trim().take(20),
                        "type" to AdvanceType.RECOVERY.name,
                        "amount" to settlement.advanceDeduction.coerceIn(0.01, 10_000_000.0),
                        "paymentMode" to "F&F Deduction",
                        "sourceSlipId" to ref.id,
                        "note" to "Recovered via F&F Settlement".take(300),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            markPpeSettledIds.distinct().filter { it.isNotBlank() }.forEach { ppeId ->
                val ppeRef = userRoot(uid).collection("ppe_issues").document(ppeId)
                batch.update(
                    ppeRef,
                    mapOf(
                        "status" to PpeStatus.LOST.name,
                        "returnDate" to settlement.dateOfExit.trim().take(20),
                        "note" to "Deducted in F&F Settlement".take(300),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteExitSettlement(userId: String, settlementId: String): Result<Unit> =
        deleteDoc(userId, "exit_settlements", settlementId)

    suspend fun saveRaBill(userId: String, bill: ClientRaBill): Result<String> {
        val path = "users/$userId/client_ra_bills"
        return try {
            val uid = requireMatchingUid(userId)
            val isNew = bill.id.isBlank()
            val ref = if (isNew) {
                userRoot(uid).collection("client_ra_bills").document()
            } else {
                userRoot(uid).collection("client_ra_bills").document(bill.id)
            }
            val payload = hashMapOf<String, Any>(
                "firmId" to bill.firmId.trim().take(128),
                "siteLocation" to bill.siteLocation.trim().take(120),
                "monthYear" to bill.monthYear.trim().take(20),
                "billNumber" to bill.billNumber.trim().take(60),
                "billDate" to bill.billDate.trim().take(20),
                "dueDate" to bill.dueDate.trim().take(20),
                "grossWorkValue" to bill.grossWorkValue.coerceIn(0.0, 500_000_000.0),
                "serviceChargeAmount" to bill.serviceChargeAmount.coerceIn(0.0, 500_000_000.0),
                "gstAmount" to bill.gstAmount.coerceIn(0.0, 500_000_000.0),
                "tdsDeduction" to bill.tdsDeduction.coerceIn(0.0, 500_000_000.0),
                "retentionDeduction" to bill.retentionDeduction.coerceIn(0.0, 500_000_000.0),
                "netReceivable" to bill.netReceivable.coerceIn(0.0, 500_000_000.0),
                "receivedAmount" to bill.receivedAmount.coerceIn(0.0, 500_000_000.0),
                "receivedDate" to bill.receivedDate.trim().take(20),
                "status" to bill.statusEnum.name,
                "challanAttached" to bill.challanAttached,
                "notes" to bill.notes.trim().take(500),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                payload["userId"] = uid
                payload["createdAt"] = FieldValue.serverTimestamp()
                ref.set(payload).await()
            } else {
                ref.update(payload).await()
            }
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteRaBill(userId: String, billId: String): Result<Unit> =
        deleteDoc(userId, "client_ra_bills", billId)

    suspend fun saveComplianceRecord(userId: String, record: ComplianceRecord): Result<String> {
        val path = "users/$userId/compliance_records"
        return try {
            val uid = requireMatchingUid(userId)
            val isNew = record.id.isBlank()
            val ref = if (isNew) {
                userRoot(uid).collection("compliance_records").document()
            } else {
                userRoot(uid).collection("compliance_records").document(record.id)
            }
            val payload = hashMapOf<String, Any>(
                "firmId" to record.firmId.trim().take(128),
                "siteLocation" to record.siteLocation.trim().take(120),
                "recordType" to record.typeEnum.name,
                "title" to record.title.trim().take(160),
                "referenceNumber" to record.referenceNumber.trim().take(80),
                "issueDate" to record.issueDate.trim().take(20),
                "expiryDate" to record.expiryDate.trim().take(20),
                "maxHeadcount" to record.maxHeadcount.coerceIn(0, 100_000),
                "contractValue" to record.contractValue.coerceIn(0.0, 1_000_000_000.0),
                "status" to record.statusEnum.name,
                "note" to record.note.trim().take(500),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                payload["userId"] = uid
                payload["createdAt"] = FieldValue.serverTimestamp()
                ref.set(payload).await()
            } else {
                ref.update(payload).await()
            }
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteComplianceRecord(userId: String, recordId: String): Result<Unit> =
        deleteDoc(userId, "compliance_records", recordId)

    suspend fun saveSiteIncident(userId: String, incident: SiteIncident): Result<String> {
        val path = "users/$userId/site_incidents"
        return try {
            val uid = requireMatchingUid(userId)
            val isNew = incident.id.isBlank()
            val ref = if (isNew) {
                userRoot(uid).collection("site_incidents").document()
            } else {
                userRoot(uid).collection("site_incidents").document(incident.id)
            }
            val payload = hashMapOf<String, Any>(
                "firmId" to incident.firmId.trim().take(128),
                "siteLocation" to incident.siteLocation.trim().take(120),
                "incidentDate" to incident.incidentDate.trim().take(20),
                "category" to incident.categoryEnum.name,
                "severity" to incident.severityEnum.name,
                "employeeIdsCsv" to incident.employeeIdsCsv.trim().take(500),
                "employeeNamesSummary" to incident.employeeNamesSummary.trim().take(300),
                "description" to incident.description.trim().take(1000),
                "actionTaken" to incident.actionTaken.trim().take(1000),
                "claimStatus" to incident.claimStatusEnum.name,
                "status" to incident.statusEnum.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                payload["userId"] = uid
                payload["createdAt"] = FieldValue.serverTimestamp()
                ref.set(payload).await()
            } else {
                ref.update(payload).await()
            }
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSiteIncident(userId: String, incidentId: String): Result<Unit> =
        deleteDoc(userId, "site_incidents", incidentId)

    suspend fun saveBulkAdvances(userId: String, entries: List<AdvanceEntry>): Result<Int> {
        val path = "users/$userId/advances"
        return try {
            val uid = requireMatchingUid(userId)
            val validEntries = entries.filter { it.employeeId.isNotBlank() && it.amount >= 0.01 }
            if (validEntries.isEmpty()) return Result.success(0)

            val ops = validEntries.map { entry ->
                val ref = userRoot(uid).collection("advances").document()
                val data = mapOf(
                    "userId" to uid,
                    "employeeId" to entry.employeeId.trim().take(128),
                    "employeeName" to entry.employeeName.trim().take(100),
                    "firmId" to entry.firmId.trim().take(128),
                    "siteLocation" to entry.siteLocation.trim().take(120),
                    "monthYear" to entry.monthYear.trim().take(20),
                    "entryDate" to entry.entryDate.trim().take(20),
                    "type" to entry.typeEnum.name,
                    "amount" to entry.amount.coerceIn(0.01, 10_000_000.0),
                    "paymentMode" to entry.paymentMode.trim().take(40),
                    "sourceSlipId" to entry.sourceSlipId.trim().take(128),
                    "note" to entry.note.trim().take(300),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val op: (WriteBatch) -> Unit = { batch -> batch.set(ref, data) }
                op
            }
            ops.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { it(batch) }
                batch.commit().await()
            }
            Result.success(validEntries.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun deleteDoc(userId: String, collection: String, docId: String): Result<Unit> {
        val path = "users/$userId/$collection/$docId"
        return try {
            val uid = requireMatchingUid(userId)
            userRoot(uid).collection(collection).document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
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
}
