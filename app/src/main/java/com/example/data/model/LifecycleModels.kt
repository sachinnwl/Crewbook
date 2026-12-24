package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ExitReason(val label: String) {
    RESIGNED("Resigned"),
    TERMINATED("Terminated"),
    ABSCONDED("Absconded"),
    SITE_CLOSED("Site Closed"),
    CONTRACT_ENDED("Contract Ended"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String): ExitReason =
            entries.firstOrNull {
                it.name.equals(raw, ignoreCase = true) || it.label.equals(raw, ignoreCase = true)
            } ?: RESIGNED
    }
}

@Keep
@IgnoreExtraProperties
data class WorkerTransfer(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeId: String = "",
    val employeeName: String = "",
    val empCode: String = "",
    val fromFirmId: String = "",
    val toFirmId: String = "",
    val fromSite: String = "",
    val toSite: String = "",
    val transferDate: String = "",
    val reason: String = "Client Requirement",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class SettlementStatus(val label: String) {
    PENDING("Pending"),
    SETTLED("Settled");

    companion object {
        fun fromRaw(raw: String): SettlementStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class ExitSettlement(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeId: String = "",
    val employeeName: String = "",
    val empCode: String = "",
    val firmId: String = "",
    val siteLocation: String = "",
    val dateOfJoining: String = "",
    val dateOfExit: String = "",
    val exitReason: String = ExitReason.RESIGNED.label,
    val pendingWages: Double = 0.0,
    val otPay: Double = 0.0,
    val bonusOrArrears: Double = 0.0,
    val advanceDeduction: Double = 0.0,
    val ppeDeduction: Double = 0.0,
    val statutoryDeduction: Double = 0.0,
    val otherDeduction: Double = 0.0,
    val netSettlement: Double = 0.0,
    val settlementStatus: String = SettlementStatus.PENDING.name,
    val paymentDate: String = "",
    val paymentMode: String = "Bank Transfer",
    val settledPpeIdsCsv: String = "",
    val advanceRecoveryLogged: Boolean = false,
    val remarks: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: SettlementStatus
        get() = SettlementStatus.fromRaw(settlementStatus)
}

enum class RaBillStatus(val label: String) {
    DRAFT("Draft"),
    SUBMITTED("Submitted"),
    PARTIAL("Partial"),
    PAID("Paid"),
    OVERDUE("Overdue");

    companion object {
        fun fromRaw(raw: String): RaBillStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SUBMITTED
    }
}

@Keep
@IgnoreExtraProperties
data class ClientRaBill(
    @DocumentId val id: String = "",
    val userId: String = "",
    val firmId: String = "",
    val siteLocation: String = "",
    val monthYear: String = "",
    val billNumber: String = "",
    val billDate: String = "",
    val dueDate: String = "",
    val grossWorkValue: Double = 0.0,
    val serviceChargeAmount: Double = 0.0,
    val gstAmount: Double = 0.0,
    val tdsDeduction: Double = 0.0,
    val retentionDeduction: Double = 0.0,
    val netReceivable: Double = 0.0,
    val receivedAmount: Double = 0.0,
    val receivedDate: String = "",
    val status: String = RaBillStatus.SUBMITTED.name,
    val challanAttached: Boolean = false,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: RaBillStatus
        get() = RaBillStatus.fromRaw(status)

    val balancePending: Double
        get() = (netReceivable - receivedAmount).coerceAtLeast(0.0)

    fun effectiveStatus(todayIso: String = PayrollFormatters.todayIso()): RaBillStatus = when {
        statusEnum == RaBillStatus.DRAFT -> RaBillStatus.DRAFT
        netReceivable > 0.0 && receivedAmount >= netReceivable - 0.5 -> RaBillStatus.PAID
        receivedAmount > 0.0 -> RaBillStatus.PARTIAL
        dueDate.isNotBlank() && dueDate < todayIso -> RaBillStatus.OVERDUE
        else -> statusEnum
    }
}

enum class ComplianceRecordType(val label: String) {
    LABOUR_LICENCE("Labour Licence"),
    WC_POLICY("WC Policy"),
    WORK_ORDER("Work Order / PO"),
    GST_REG("GST / Shops & Est."),
    SAFETY_CERT("Safety Cert."),
    GATE_PASS("Gate Pass"),
    STATUTORY_FILING("Statutory Filing");

    companion object {
        fun fromRaw(raw: String): ComplianceRecordType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LABOUR_LICENCE
    }
}

enum class ComplianceRecordStatus(val label: String) {
    ACTIVE("Active"),
    EXPIRING("Expiring"),
    EXPIRED("Expired"),
    FILED("Filed");

    companion object {
        fun fromRaw(raw: String): ComplianceRecordStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ACTIVE
    }
}

@Keep
@IgnoreExtraProperties
data class ComplianceRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val firmId: String = "",
    val siteLocation: String = "",
    val recordType: String = ComplianceRecordType.LABOUR_LICENCE.name,
    val title: String = "",
    val referenceNumber: String = "",
    val issueDate: String = "",
    val expiryDate: String = "",
    val maxHeadcount: Int = 0,
    val contractValue: Double = 0.0,
    val status: String = ComplianceRecordStatus.ACTIVE.name,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val typeEnum: ComplianceRecordType
        get() = ComplianceRecordType.fromRaw(recordType)

    val statusEnum: ComplianceRecordStatus
        get() = ComplianceRecordStatus.fromRaw(status)
}

enum class IncidentCategory(val label: String) {
    INJURY("Injury"),
    NEAR_MISS("Near Miss"),
    SAFETY_VIOLATION("Safety Violation"),
    CLIENT_COMPLAINT("Client Complaint"),
    PROPERTY_DAMAGE("Property Damage"),
    DISCIPLINARY("Disciplinary");

    companion object {
        fun fromRaw(raw: String): IncidentCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INJURY
    }
}

enum class IncidentSeverity(val label: String) {
    MINOR("Minor"),
    MODERATE("Moderate"),
    MAJOR("Major"),
    CRITICAL("Critical");

    companion object {
        fun fromRaw(raw: String): IncidentSeverity =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MINOR
    }
}

enum class IncidentClaimStatus(val label: String) {
    NA("N/A"),
    PENDING("Pending"),
    FILED("Filed"),
    CLOSED("Closed");

    companion object {
        fun fromRaw(raw: String): IncidentClaimStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NA
    }
}

enum class IncidentStatus(val label: String) {
    OPEN("Open"),
    INVESTIGATING("Investigating"),
    CLOSED("Closed");

    companion object {
        fun fromRaw(raw: String): IncidentStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OPEN
    }
}

@Keep
@IgnoreExtraProperties
data class SiteIncident(
    @DocumentId val id: String = "",
    val userId: String = "",
    val firmId: String = "",
    val siteLocation: String = "",
    val incidentDate: String = "",
    val category: String = IncidentCategory.INJURY.name,
    val severity: String = IncidentSeverity.MINOR.name,
    val employeeIdsCsv: String = "",
    val employeeNamesSummary: String = "",
    val description: String = "",
    val actionTaken: String = "",
    val claimStatus: String = IncidentClaimStatus.NA.name,
    val status: String = IncidentStatus.OPEN.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: IncidentCategory
        get() = IncidentCategory.fromRaw(category)

    val severityEnum: IncidentSeverity
        get() = IncidentSeverity.fromRaw(severity)

    val claimStatusEnum: IncidentClaimStatus
        get() = IncidentClaimStatus.fromRaw(claimStatus)

    val statusEnum: IncidentStatus
        get() = IncidentStatus.fromRaw(status)
}
