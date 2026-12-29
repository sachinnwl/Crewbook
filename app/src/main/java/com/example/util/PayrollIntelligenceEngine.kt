package com.example.util

import com.example.data.model.AdvanceEntry
import com.example.data.model.AttendanceEntry
import com.example.data.model.BusinessProfile
import com.example.data.model.DeductionConfig
import com.example.data.model.DefaultFirms
import com.example.data.model.DefaultSites
import com.example.data.model.Employee
import com.example.data.model.EmploymentStatus
import com.example.data.model.JobRequisition
import com.example.data.model.MonthlyBilling
import com.example.data.model.PaymentStatus
import com.example.data.model.PayrollFormatters
import com.example.data.model.PpeIssue
import com.example.data.model.PpeStatus
import com.example.data.model.RequisitionStatus
import com.example.data.model.ClientRaBill
import com.example.data.model.ComplianceRecord
import com.example.data.model.ComplianceRecordStatus
import com.example.data.model.ExitSettlement
import com.example.data.model.IncidentSeverity
import com.example.data.model.IncidentStatus
import com.example.data.model.RaBillStatus
import com.example.data.model.SalarySheetType
import com.example.data.model.SalarySlip
import com.example.data.model.SettlementStatus
import com.example.data.model.SiteExpense
import com.example.data.model.SiteIncident
import com.example.data.model.SkillLevel
import com.example.data.model.DefaultSkillLevels
import java.util.Locale
import kotlin.math.abs

enum class StepStatus {
    DONE,
    IN_PROGRESS,
    BLOCKED,
    OPTIONAL
}

enum class PayrollStepKey(val title: String, val shortTitle: String) {
    RATES("Rates", "Rates"),
    MANDAYS("Mandays", "Days"),
    OT("OT Days", "OT"),
    SHEET("Sheet", "Sheet"),
    SLIPS("Slips", "Slips"),
    NEFT("NEFT", "NEFT")
}

data class PayrollCloseStep(
    val key: PayrollStepKey,
    val title: String,
    val metricLabel: String,
    val progress: Float,
    val doneCount: Int,
    val totalCount: Int,
    val status: StepStatus,
    val firmId: String,
    val siteLocation: String,
    val monthYear: String
)

enum class AnomalySeverity(val label: String, val rank: Int) {
    CRITICAL("Critical", 0),
    WARNING("Review", 1),
    INFO("Info", 2)
}

enum class AnomalyActionType {
    OPEN_RATE_SHEETS,
    OPEN_MANDAYS_UPLOAD,
    OPEN_OT_UPLOAD,
    OPEN_SALARY_SHEETS,
    OPEN_SLIPS,
    OPEN_BANK_PAYOUT,
    OPEN_EMPLOYEES,
    OPEN_ADVANCES,
    OPEN_SITE_PROFIT,
    OPEN_PPE_LOG,
    OPEN_HIRING_BOARD,
    OPEN_SITE_COMMAND,
    OPEN_LIFECYCLE,
    OPEN_RA_BILLS,
    OPEN_COMPLIANCE,
    OPEN_INCIDENTS,
    SYNC_SKILL_RATES
}

data class SkillDriftItem(
    val employee: Employee,
    val skill: SkillLevel,
    val reasons: List<String>,
    val updatedEmployee: Employee
)

data class AffectedWorker(
    val employeeId: String,
    val fullName: String,
    val empCode: String,
    val siteLocation: String,
    val firmName: String,
    val reason: String
)

data class PayrollAnomaly(
    val id: String,
    val severity: AnomalySeverity,
    val title: String,
    val subtitle: String,
    val actionLabel: String,
    val actionType: AnomalyActionType,
    val firmId: String,
    val siteLocation: String,
    val monthYear: String,
    val affectedWorkers: List<AffectedWorker> = emptyList()
)

data class SiteCommandSnapshot(
    val firm: BusinessProfile,
    val siteLocation: String,
    val monthYear: String,
    val sheetType: SalarySheetType,
    val activeCrew: Int,
    val totalCrew: Int,
    val mandaysFilled: Int,
    val otWorkersCount: Int,
    val totalMandays: Double,
    val totalOtDays: Double,
    val ratesConfiguredCount: Int,
    val slipsGeneratedCount: Int,
    val slipsPaidCount: Int,
    val slipsPendingCount: Int,
    val bankReadyCount: Int,
    val bankMissingCount: Int,
    val estimatedWages: Double,
    val estimatedDeductions: Double,
    val estimatedNetPay: Double,
    val employerStatutory: Double,
    val clientBillAmount: Double,
    val serviceChargePercent: Double,
    val siteExpensesTotal: Double,
    val netProfit: Double,
    val advanceOutstanding: Double,
    val unpaidSlipsAmount: Double,
    val paidSlipsAmount: Double,
    val unreturnedPpeCount: Int,
    val openHiringSeats: Int,
    val attendanceProgress: Float,
    val slipsProgress: Float,
    val paidProgress: Float,
    val overallCloseProgress: Float,
    val steps: List<PayrollCloseStep>,
    val anomalies: List<PayrollAnomaly>,
    val activeEmployees: List<Employee>
)

data class SiteHubRow(
    val firmId: String,
    val firmShortCode: String,
    val siteLocation: String,
    val activeCrew: Int,
    val mandaysFilled: Int,
    val readinessProgress: Float,
    val estimatedNetPay: Double,
    val criticalCount: Int,
    val warningCount: Int
)

object PayrollIntelligenceEngine {

    private fun matchesFirm(itemFirmId: String, targetFirmId: String): Boolean =
        targetFirmId == DefaultFirms.ALL_FIRMS_ID || itemFirmId == targetFirmId

    private fun matchesSite(itemSite: String, targetSite: String): Boolean =
        targetSite == DefaultSites.ALL_SITES ||
            itemSite.trim().equals(targetSite.trim(), ignoreCase = true)

    fun computeCloseSteps(
        firmId: String,
        siteLocation: String,
        monthYear: String,
        sheetType: SalarySheetType = SalarySheetType.ACTUAL,
        employees: List<Employee>,
        attendanceRecords: List<AttendanceEntry>,
        slips: List<SalarySlip>,
        deductionConfigs: List<DeductionConfig> = emptyList(),
        advances: List<AdvanceEntry> = emptyList()
    ): List<PayrollCloseStep> {
        val activeCrew = employees.filter {
            it.statusEnum != EmploymentStatus.INACTIVE &&
                matchesFirm(it.firmId, firmId) &&
                matchesSite(it.siteLocation, siteLocation)
        }
        val activeIds = activeCrew.mapTo(HashSet()) { it.id }
        val total = activeCrew.size

        val ratesSet = activeCrew.count { it.dailyRateFor(sheetType) > 0.0 }
        val rateProgress = if (total == 0) 0f else ratesSet.toFloat() / total

        val monthAtt = attendanceRecords.filter {
            it.monthYear == monthYear && it.employeeId in activeIds
        }
        val attByEmp = monthAtt.associateBy { it.employeeId }
        val mandaysFilled = activeCrew.count { (attByEmp[it.id]?.presentDays ?: 0.0) > 0.0 }
        val mandaysProgress = if (total == 0) 0f else mandaysFilled.toFloat() / total

        val otWorkers = activeCrew.count {
            val a = attByEmp[it.id]
            (a?.otDays ?: 0.0) > 0.0 || (a?.otHours ?: 0.0) > 0.0
        }
        val otProgress = if (otWorkers > 0) 1f else if (mandaysFilled > 0) 0.5f else 0f

        val configByFirm = deductionConfigs.associateBy { "${it.firmId}|${it.sheetType}" }
        val advBal = PayrollCalculator.advanceBalancesByEmployee(advances)
        var estNetTotal = 0.0
        activeCrew.forEach { emp ->
            val att = attByEmp[emp.id]
            if (att != null && att.presentDays > 0.0) {
                val cfg = configByFirm["${emp.firmId}|${sheetType.name}"]
                    ?: DeductionConfig.defaultFor(emp.firmId, sheetType)
                val row = PayrollCalculator.calculateRow(
                    employee = emp,
                    attendance = att,
                    sheetType = sheetType,
                    config = cfg,
                    monthYear = monthYear,
                    pendingAdvanceBalance = advBal[emp.id] ?: 0.0
                )
                estNetTotal += row.netPay
            }
        }
        val sheetReady = mandaysFilled
        val sheetProgress = mandaysProgress

        val monthSlips = slips.filter {
            it.monthYear == monthYear &&
                matchesFirm(it.firmId, firmId) &&
                matchesSite(it.siteLocation, siteLocation) &&
                it.sheetTypeEnum == sheetType
        }
        val slipEmpIds = monthSlips.mapTo(HashSet()) { it.employeeId }
        val slipsDone = slipEmpIds.count { it in activeIds }.coerceAtMost(total)
        val slipsProgress = if (total == 0) 0f else slipsDone.toFloat() / total

        val paidCount = monthSlips.count { it.paymentStatusEnum == PaymentStatus.PAID }
        val slipsTotal = monthSlips.size
        val neftProgress = if (slipsTotal == 0) 0f else paidCount.toFloat() / slipsTotal

        val resolvedFirmId = if (firmId == DefaultFirms.ALL_FIRMS_ID) {
            activeCrew.firstOrNull()?.firmId ?: DefaultFirms.UTILITY_ID
        } else firmId

        return listOf(
            PayrollCloseStep(
                key = PayrollStepKey.RATES,
                title = "Rates",
                metricLabel = "$ratesSet/$total",
                progress = rateProgress,
                doneCount = ratesSet,
                totalCount = total,
                status = when {
                    total == 0 -> StepStatus.OPTIONAL
                    ratesSet == total -> StepStatus.DONE
                    ratesSet == 0 -> StepStatus.BLOCKED
                    else -> StepStatus.IN_PROGRESS
                },
                firmId = resolvedFirmId,
                siteLocation = siteLocation,
                monthYear = monthYear
            ),
            PayrollCloseStep(
                key = PayrollStepKey.MANDAYS,
                title = "Mandays",
                metricLabel = "$mandaysFilled/$total",
                progress = mandaysProgress,
                doneCount = mandaysFilled,
                totalCount = total,
                status = when {
                    total == 0 -> StepStatus.OPTIONAL
                    mandaysFilled == total -> StepStatus.DONE
                    mandaysFilled == 0 -> StepStatus.BLOCKED
                    else -> StepStatus.IN_PROGRESS
                },
                firmId = resolvedFirmId,
                siteLocation = siteLocation,
                monthYear = monthYear
            ),
            PayrollCloseStep(
                key = PayrollStepKey.OT,
                title = "OT Days",
                metricLabel = if (otWorkers > 0) "$otWorkers wkr" else "None",
                progress = otProgress,
                doneCount = otWorkers,
                totalCount = total,
                status = if (otWorkers > 0) StepStatus.DONE else StepStatus.OPTIONAL,
                firmId = resolvedFirmId,
                siteLocation = siteLocation,
                monthYear = monthYear
            ),
            PayrollCloseStep(
                key = PayrollStepKey.SHEET,
                title = "Sheet",
                metricLabel = if (estNetTotal > 0.0) shortInr(estNetTotal) else "$sheetReady/$total",
                progress = sheetProgress,
                doneCount = sheetReady,
                totalCount = total,
                status = when {
                    total == 0 -> StepStatus.OPTIONAL
                    sheetReady == total && ratesSet == total -> StepStatus.DONE
                    sheetReady > 0 -> StepStatus.IN_PROGRESS
                    else -> StepStatus.BLOCKED
                },
                firmId = resolvedFirmId,
                siteLocation = siteLocation,
                monthYear = monthYear
            ),
            PayrollCloseStep(
                key = PayrollStepKey.SLIPS,
                title = "Slips",
                metricLabel = "$slipsDone/$total",
                progress = slipsProgress,
                doneCount = slipsDone,
                totalCount = total,
                status = when {
                    total == 0 -> StepStatus.OPTIONAL
                    slipsDone == total -> StepStatus.DONE
                    slipsDone > 0 -> StepStatus.IN_PROGRESS
                    else -> StepStatus.BLOCKED
                },
                firmId = resolvedFirmId,
                siteLocation = siteLocation,
                monthYear = monthYear
            ),
            PayrollCloseStep(
                key = PayrollStepKey.NEFT,
                title = "NEFT",
                metricLabel = "$paidCount/$slipsTotal",
                progress = neftProgress,
                doneCount = paidCount,
                totalCount = slipsTotal,
                status = when {
                    slipsTotal == 0 -> StepStatus.OPTIONAL
                    paidCount == slipsTotal -> StepStatus.DONE
                    paidCount > 0 -> StepStatus.IN_PROGRESS
                    else -> StepStatus.BLOCKED
                },
                firmId = resolvedFirmId,
                siteLocation = siteLocation,
                monthYear = monthYear
            )
        )
    }

    fun detectAnomalies(
        firmId: String,
        siteLocation: String,
        monthYear: String,
        sheetType: SalarySheetType = SalarySheetType.ACTUAL,
        employees: List<Employee>,
        attendanceRecords: List<AttendanceEntry>,
        slips: List<SalarySlip>,
        advances: List<AdvanceEntry>,
        monthlyBillings: List<MonthlyBilling>,
        ppeIssues: List<PpeIssue>,
        jobRequisitions: List<JobRequisition>
    ): List<PayrollAnomaly> {
        val alerts = mutableListOf<PayrollAnomaly>()
        val scopeLabel = if (siteLocation == DefaultSites.ALL_SITES) "this scope" else siteLocation
        val targetFirmForNav = if (firmId == DefaultFirms.ALL_FIRMS_ID) {
            employees.firstOrNull { it.statusEnum != EmploymentStatus.INACTIVE }?.firmId ?: DefaultFirms.UTILITY_ID
        } else firmId

        val activeCrew = employees.filter {
            it.statusEnum != EmploymentStatus.INACTIVE &&
                matchesFirm(it.firmId, firmId) &&
                matchesSite(it.siteLocation, siteLocation)
        }
        val activeIds = activeCrew.mapTo(HashSet()) { it.id }
        val empById = activeCrew.associateBy { it.id }

        val monthAtt = attendanceRecords.filter {
            it.monthYear == monthYear && it.employeeId in activeIds
        }
        val attByEmp = monthAtt.associateBy { it.employeeId }

        // 1. Critical: Missing Daily Rates
        val zeroRateEmps = activeCrew.filter { it.dailyRateFor(sheetType) <= 0.0 }
        if (zeroRateEmps.isNotEmpty()) {
            val firstFirm = zeroRateEmps.first().firmId.ifBlank { targetFirmForNav }
            alerts += PayrollAnomaly(
                id = "zero_rates_${firmId}_${siteLocation}_${sheetType.name}",
                severity = AnomalySeverity.CRITICAL,
                title = "${zeroRateEmps.size} crew missing ${sheetType.shortLabel} daily rate",
                subtitle = "Tap to see which workers need rates in $scopeLabel",
                actionLabel = "Sync Rates",
                actionType = AnomalyActionType.OPEN_RATE_SHEETS,
                firmId = firstFirm,
                siteLocation = siteLocation,
                monthYear = monthYear,
                affectedWorkers = zeroRateEmps.map { emp ->
                    AffectedWorker(
                        employeeId = emp.id,
                        fullName = emp.fullName,
                        empCode = emp.empCode,
                        siteLocation = emp.siteLocation,
                        firmName = emp.firmName,
                        reason = "Missing ${sheetType.shortLabel} daily rate"
                    )
                }
            )
        }

        // 2. Critical: Missing Mandays
        val missingDaysEmps = activeCrew.filter { (attByEmp[it.id]?.presentDays ?: 0.0) <= 0.0 }
        if (missingDaysEmps.isNotEmpty() && activeCrew.isNotEmpty()) {
            val firstFirm = missingDaysEmps.first().firmId.ifBlank { targetFirmForNav }
            val monthLbl = PayrollFormatters.monthLabelFromKey(monthYear)
            alerts += PayrollAnomaly(
                id = "missing_days_${firmId}_${siteLocation}_$monthYear",
                severity = if (attByEmp.isEmpty()) AnomalySeverity.WARNING else AnomalySeverity.CRITICAL,
                title = "${missingDaysEmps.size} of ${activeCrew.size} crew missing mandays",
                subtitle = "$monthLbl attendance incomplete in $scopeLabel",
                actionLabel = "Upload Days",
                actionType = AnomalyActionType.OPEN_MANDAYS_UPLOAD,
                firmId = firstFirm,
                siteLocation = siteLocation,
                monthYear = monthYear,
                affectedWorkers = missingDaysEmps.map { emp ->
                    AffectedWorker(
                        employeeId = emp.id,
                        fullName = emp.fullName,
                        empCode = emp.empCode,
                        siteLocation = emp.siteLocation,
                        firmName = emp.firmName,
                        reason = "0 days logged for $monthLbl"
                    )
                }
            )
        }

        // 3. Critical: Pending Slips missing/invalid Bank Account or IFSC
        val scopedSlips = slips.filter {
            it.monthYear == monthYear &&
                matchesFirm(it.firmId, firmId) &&
                matchesSite(it.siteLocation, siteLocation)
        }
        val pendingSlips = scopedSlips.filter { it.paymentStatusEnum == PaymentStatus.PENDING }
        val bankIssuePairs = pendingSlips.mapNotNull { slip ->
            val emp = empById[slip.employeeId] ?: employees.firstOrNull { it.id == slip.employeeId }
            val reason = BankTransferEngine.validateForPayout(
                emp?.bankAccountNumber.orEmpty(),
                emp?.ifscCode.orEmpty(),
                slip.netPay
            )
            if (reason != null) (slip to emp) to reason else null
        }
        if (bankIssuePairs.isNotEmpty()) {
            val firstFirm = bankIssuePairs.first().first.first.firmId.ifBlank { targetFirmForNav }
            alerts += PayrollAnomaly(
                id = "bank_issues_${firmId}_${siteLocation}_$monthYear",
                severity = AnomalySeverity.CRITICAL,
                title = "${bankIssuePairs.size} pending slips blocked for NEFT",
                subtitle = "Missing or invalid account number / IFSC",
                actionLabel = "Fix Bank",
                actionType = AnomalyActionType.OPEN_BANK_PAYOUT,
                firmId = firstFirm,
                siteLocation = siteLocation,
                monthYear = monthYear,
                affectedWorkers = bankIssuePairs.map { (pair, reason) ->
                    val (slip, emp) = pair
                    AffectedWorker(
                        employeeId = emp?.id ?: slip.employeeId,
                        fullName = emp?.fullName ?: slip.employeeName,
                        empCode = emp?.empCode ?: slip.empCode,
                        siteLocation = emp?.siteLocation ?: slip.siteLocation,
                        firmName = emp?.firmName ?: slip.firmName,
                        reason = reason
                    )
                }
            )
        }

        // 4. Warning: OT Spikes
        val otSpikes = activeCrew.filter { emp ->
            val a = attByEmp[emp.id] ?: return@filter false
            a.otDays > 10.0 || a.otHours > 80.0 || (a.presentDays > 0.0 && a.otDays > a.presentDays)
        }
        if (otSpikes.isNotEmpty()) {
            val firstFirm = otSpikes.first().firmId.ifBlank { targetFirmForNav }
            val sampleNames = otSpikes.take(2).joinToString(", ") { it.fullName.substringBefore(" ") }
            alerts += PayrollAnomaly(
                id = "ot_spike_${firmId}_${siteLocation}_$monthYear",
                severity = AnomalySeverity.WARNING,
                title = "Unusual OT spike for ${otSpikes.size} worker${if (otSpikes.size == 1) "" else "s"}",
                subtitle = "Check $sampleNames (OT > 10d or > present days)",
                actionLabel = "Review OT",
                actionType = AnomalyActionType.OPEN_SALARY_SHEETS,
                firmId = firstFirm,
                siteLocation = siteLocation,
                monthYear = monthYear,
                affectedWorkers = otSpikes.map { emp ->
                    val a = attByEmp[emp.id]
                    AffectedWorker(
                        employeeId = emp.id,
                        fullName = emp.fullName,
                        empCode = emp.empCode,
                        siteLocation = emp.siteLocation,
                        firmName = emp.firmName,
                        reason = "OT: ${PayrollFormatters.formatNumber(a?.otDays ?: 0.0)}d / ${PayrollFormatters.formatNumber(a?.otHours ?: 0.0)}h (Present: ${PayrollFormatters.formatNumber(a?.presentDays ?: 0.0)}d)"
                    )
                }
            )
        }

        // 5. Warning: High Pending Advance (> 50% of estimated monthly gross)
        val advBalances = PayrollCalculator.advanceBalancesByEmployee(advances)
        val highAdvEmps = activeCrew.filter { emp ->
            val bal = advBalances[emp.id] ?: 0.0
            if (bal <= 0.0) return@filter false
            val rate = emp.dailyRateFor(sheetType)
            if (rate <= 0.0) return@filter false
            val attDays = attByEmp[emp.id]?.presentDays?.takeIf { it > 0.0 } ?: 26.0
            bal > (rate * attDays * 0.5)
        }
        if (highAdvEmps.isNotEmpty()) {
            alerts += PayrollAnomaly(
                id = "high_adv_${firmId}_${siteLocation}_$monthYear",
                severity = AnomalySeverity.WARNING,
                title = "${highAdvEmps.size} crew have high advance (>50% wage)",
                subtitle = "Verify recovery or carry-forward before payout",
                actionLabel = "Advance",
                actionType = AnomalyActionType.OPEN_ADVANCES,
                firmId = targetFirmForNav,
                siteLocation = siteLocation,
                monthYear = monthYear,
                affectedWorkers = highAdvEmps.map { emp ->
                    AffectedWorker(
                        employeeId = emp.id,
                        fullName = emp.fullName,
                        empCode = emp.empCode,
                        siteLocation = emp.siteLocation,
                        firmName = emp.firmName,
                        reason = "Advance bal: ${PayrollFormatters.formatInr(advBalances[emp.id] ?: 0.0)}"
                    )
                }
            )
        }

        // 6. Warning: Duplicate Emp Code / UAN / Aadhaar within same firm
        val dupWorkers = findDuplicatesInScope(activeCrew)
        val dupCount = countDuplicatesInScope(activeCrew)
        if (dupCount > 0) {
            alerts += PayrollAnomaly(
                id = "dups_${firmId}_$siteLocation",
                severity = AnomalySeverity.WARNING,
                title = "$dupCount duplicate ID record${if (dupCount == 1) "" else "s"} detected",
                subtitle = "Matching Emp Code, UAN, or Aadhaar within the same firm",
                actionLabel = "Audit Crew",
                actionType = AnomalyActionType.OPEN_EMPLOYEES,
                firmId = targetFirmForNav,
                siteLocation = siteLocation,
                monthYear = monthYear,
                affectedWorkers = dupWorkers
            )
        }

        // 7. Warning: Unbilled active contract site
        if (activeCrew.isNotEmpty() && firmId != DefaultFirms.ALL_FIRMS_ID) {
            val activeBilling = monthlyBillings.firstOrNull {
                it.firmId == firmId &&
                    it.monthYear == monthYear &&
                    it.siteLocation.equals(siteLocation, ignoreCase = true)
            }
            if ((activeBilling?.clientBillAmount ?: 0.0) <= 0.0) {
                alerts += PayrollAnomaly(
                    id = "unbilled_${firmId}_${siteLocation}_$monthYear",
                    severity = AnomalySeverity.WARNING,
                    title = "Client bill not entered for ${PayrollFormatters.monthLabelFromKey(monthYear)}",
                    subtitle = "Add RA bill amount to track real net profit for $scopeLabel",
                    actionLabel = "Site Profit",
                    actionType = AnomalyActionType.OPEN_SITE_PROFIT,
                    firmId = firmId,
                    siteLocation = siteLocation,
                    monthYear = monthYear
                )
            }
        }

        // 8. Info: Pending Unpaid Slips
        if (pendingSlips.isNotEmpty()) {
            val pendingSum = pendingSlips.sumOf { it.netPay }
            alerts += PayrollAnomaly(
                id = "unpaid_slips_${firmId}_${siteLocation}_$monthYear",
                severity = AnomalySeverity.INFO,
                title = "${pendingSlips.size} unpaid slips (${PayrollFormatters.formatInr(pendingSum)})",
                subtitle = "Ready to mark paid or release via Bank NEFT",
                actionLabel = "Open Slips",
                actionType = AnomalyActionType.OPEN_SLIPS,
                firmId = targetFirmForNav,
                siteLocation = siteLocation,
                monthYear = monthYear,
                affectedWorkers = pendingSlips.map { slip ->
                    val emp = empById[slip.employeeId] ?: employees.firstOrNull { it.id == slip.employeeId }
                    AffectedWorker(
                        employeeId = emp?.id ?: slip.employeeId,
                        fullName = emp?.fullName ?: slip.employeeName,
                        empCode = emp?.empCode ?: slip.empCode,
                        siteLocation = emp?.siteLocation ?: slip.siteLocation,
                        firmName = emp?.firmName ?: slip.firmName,
                        reason = "Unpaid: ${PayrollFormatters.formatInr(slip.netPay)}"
                    )
                }
            )
        }

        // 9. Info: Unreturned PPE
        val unreturnedPpeItems = ppeIssues.filter {
            it.statusEnum == PpeStatus.ISSUED &&
                matchesFirm(it.firmId, firmId) &&
                matchesSite(it.siteLocation, siteLocation)
        }
        val unreturnedPpe = unreturnedPpeItems.sumOf { it.quantity.coerceAtLeast(1) }
        if (unreturnedPpe > 0) {
            alerts += PayrollAnomaly(
                id = "ppe_out_${firmId}_$siteLocation",
                severity = AnomalySeverity.INFO,
                title = "$unreturnedPpe PPE / uniform items currently issued",
                subtitle = "Track returns before worker exits in $scopeLabel",
                actionLabel = "PPE Log",
                actionType = AnomalyActionType.OPEN_PPE_LOG,
                firmId = targetFirmForNav,
                siteLocation = siteLocation,
                monthYear = monthYear,
                affectedWorkers = unreturnedPpeItems.groupBy { it.employeeId }.map { (empId, items) ->
                    val emp = empById[empId] ?: employees.firstOrNull { it.id == empId }
                    val summary = items.joinToString(", ") {
                        "${it.itemLabel.ifBlank { it.category }} (x${it.quantity.coerceAtLeast(1)})"
                    }
                    AffectedWorker(
                        employeeId = emp?.id ?: empId,
                        fullName = emp?.fullName ?: items.first().employeeName,
                        empCode = emp?.empCode.orEmpty(),
                        siteLocation = emp?.siteLocation ?: items.first().siteLocation,
                        firmName = emp?.firmName.orEmpty(),
                        reason = summary
                    )
                }
            )
        }

        // 10. Info: Open Hiring Seats
        val openSeats = jobRequisitions.filter {
            it.statusEnum == RequisitionStatus.OPEN &&
                matchesFirm(it.firmId, firmId) &&
                matchesSite(it.siteLocation, siteLocation)
        }.sumOf { it.remainingCount }
        if (openSeats > 0) {
            alerts += PayrollAnomaly(
                id = "hiring_open_${firmId}_$siteLocation",
                severity = AnomalySeverity.INFO,
                title = "$openSeats open manpower seat${if (openSeats == 1) "" else "s"} needed",
                subtitle = "Active hiring requisitions waiting to be filled",
                actionLabel = "Hiring",
                actionType = AnomalyActionType.OPEN_HIRING_BOARD,
                firmId = targetFirmForNav,
                siteLocation = siteLocation,
                monthYear = monthYear
            )
        }

        return alerts.sortedBy { it.severity.rank }
    }

    fun detectSkillRateDrifts(
        employees: List<Employee>,
        skillLevels: List<SkillLevel>,
        firmId: String = DefaultFirms.ALL_FIRMS_ID,
        siteLocation: String = DefaultSites.ALL_SITES
    ): List<SkillDriftItem> {
        if (skillLevels.isEmpty()) return emptyList()
        val skillsById = skillLevels.associateBy { it.id }
        val activeCrew = employees.filter {
            it.statusEnum != EmploymentStatus.INACTIVE &&
                matchesFirm(it.firmId, firmId) &&
                matchesSite(it.siteLocation, siteLocation)
        }
        return activeCrew.mapNotNull { emp ->
            val sk = emp.skillLevelId.takeIf { it.isNotBlank() }?.let { skillsById[it] }
                ?: emp.skillLevelName.takeIf { it.isNotBlank() }?.let {
                    DefaultSkillLevels.resolveMatch(skillLevels, it, emp.firmId, emp.siteLocation)
                }
                ?: return@mapNotNull null

            val reasons = mutableListOf<String>()
            var nextActDaily = emp.actualDailyRate
            var nextActOt = emp.actualOtHourlyRate
            var nextCompDaily = emp.complianceDailyRate
            var nextCompOt = emp.complianceOtHourlyRate

            if (sk.actualDailyRate > 0.0 && abs(emp.actualDailyRate - sk.actualDailyRate) > 0.50) {
                reasons += "Actual ${PayrollFormatters.formatInr(emp.actualDailyRate)} → ${PayrollFormatters.formatInr(sk.actualDailyRate)}"
                nextActDaily = sk.actualDailyRate
                if (sk.actualOtHourlyRate > 0.0) nextActOt = sk.actualOtHourlyRate
            }
            if (sk.complianceDailyRate > 0.0 && abs(emp.complianceDailyRate - sk.complianceDailyRate) > 0.50) {
                reasons += "Comp ${PayrollFormatters.formatInr(emp.complianceDailyRate)} → ${PayrollFormatters.formatInr(sk.complianceDailyRate)}"
                nextCompDaily = sk.complianceDailyRate
                if (sk.complianceOtHourlyRate > 0.0) nextCompOt = sk.complianceOtHourlyRate
            }
            if (reasons.isEmpty()) return@mapNotNull null
            SkillDriftItem(
                employee = emp,
                skill = sk,
                reasons = reasons,
                updatedEmployee = emp.copy(
                    actualDailyRate = nextActDaily,
                    actualOtHourlyRate = nextActOt,
                    complianceDailyRate = nextCompDaily,
                    complianceOtHourlyRate = nextCompOt
                )
            )
        }
    }

    fun buildSkillAlerts(
        employees: List<Employee>,
        skillLevels: List<SkillLevel>,
        firmId: String = DefaultFirms.ALL_FIRMS_ID,
        siteLocation: String = DefaultSites.ALL_SITES,
        monthYear: String = PayrollFormatters.currentMonthYear()
    ): List<PayrollAnomaly> {
        if (skillLevels.isEmpty()) return emptyList()
        val alerts = mutableListOf<PayrollAnomaly>()
        val targetFirmForNav = if (firmId == DefaultFirms.ALL_FIRMS_ID) {
            employees.firstOrNull { it.statusEnum != EmploymentStatus.INACTIVE }?.firmId ?: DefaultFirms.UTILITY_ID
        } else firmId

        val drifts = detectSkillRateDrifts(employees, skillLevels, firmId, siteLocation)
        if (drifts.isNotEmpty()) {
            alerts += PayrollAnomaly(
                id = "skill_drift_${firmId}_$siteLocation",
                severity = AnomalySeverity.WARNING,
                title = "${drifts.size} worker${if (drifts.size == 1) "" else "s"} drifted from Skill Rate",
                subtitle = "Rates differ by > ₹0.50 from linked Skill Level card",
                actionLabel = "Sync All (${drifts.size})",
                actionType = AnomalyActionType.SYNC_SKILL_RATES,
                firmId = targetFirmForNav,
                siteLocation = siteLocation,
                monthYear = monthYear,
                affectedWorkers = drifts.map { d ->
                    AffectedWorker(
                        employeeId = d.employee.id,
                        fullName = d.employee.fullName,
                        empCode = d.employee.empCode,
                        siteLocation = d.employee.siteLocation,
                        firmName = d.employee.firmName,
                        reason = "${d.skill.name}: ${d.reasons.joinToString(" • ")}"
                    )
                }
            )
        }

        val activeCrew = employees.filter {
            it.statusEnum != EmploymentStatus.INACTIVE &&
                matchesFirm(it.firmId, firmId) &&
                matchesSite(it.siteLocation, siteLocation)
        }
        val missingSkill = activeCrew.filter { it.skillLevelId.isBlank() && it.skillLevelName.isBlank() }
        if (missingSkill.isNotEmpty()) {
            alerts += PayrollAnomaly(
                id = "missing_skill_${firmId}_$siteLocation",
                severity = AnomalySeverity.INFO,
                title = "${missingSkill.size} active worker${if (missingSkill.size == 1) "" else "s"} missing Skill Level",
                subtitle = "Link a Skill tier so rates & HR letters auto-sync",
                actionLabel = "Assign Skills",
                actionType = AnomalyActionType.OPEN_EMPLOYEES,
                firmId = targetFirmForNav,
                siteLocation = siteLocation,
                monthYear = monthYear,
                affectedWorkers = missingSkill.map { emp ->
                    AffectedWorker(
                        employeeId = emp.id,
                        fullName = emp.fullName,
                        empCode = emp.empCode,
                        siteLocation = emp.siteLocation,
                        firmName = emp.firmName,
                        reason = emp.designation.ifBlank { "No Skill or Trade" }
                    )
                }
            )
        }
        return alerts
    }

    fun buildSiteSnapshot(
        firm: BusinessProfile,
        siteLocation: String,
        monthYear: String,
        sheetType: SalarySheetType,
        employees: List<Employee>,
        attendanceRecords: List<AttendanceEntry>,
        slips: List<SalarySlip>,
        deductionConfigs: List<DeductionConfig>,
        advances: List<AdvanceEntry>,
        monthlyBillings: List<MonthlyBilling>,
        siteExpenses: List<SiteExpense>,
        ppeIssues: List<PpeIssue>,
        jobRequisitions: List<JobRequisition>
    ): SiteCommandSnapshot {
        val siteEmps = employees.filter {
            it.firmId == firm.id &&
                it.siteLocation.trim().equals(siteLocation.trim(), ignoreCase = true)
        }
        val activeEmps = siteEmps.filter { it.statusEnum != EmploymentStatus.INACTIVE }
            .sortedBy { it.fullName.lowercase(Locale.US) }
        val activeIds = activeEmps.mapTo(HashSet()) { it.id }

        val monthAtt = attendanceRecords.filter {
            it.monthYear == monthYear && it.employeeId in activeIds
        }
        val attByEmp = monthAtt.associateBy { it.employeeId }
        val advBalances = PayrollCalculator.advanceBalancesByEmployee(advances)
        val config = deductionConfigs.firstOrNull {
            it.firmId == firm.id && it.sheetType == sheetType.name
        } ?: DeductionConfig.defaultFor(firm.id, sheetType)

        val rows = activeEmps.map { emp ->
            val att = attByEmp[emp.id] ?: AttendanceEntry(
                firmId = firm.id,
                firmName = firm.companyName,
                siteLocation = siteLocation,
                employeeId = emp.id,
                employeeName = emp.fullName,
                empCode = emp.empCode,
                monthYear = monthYear
            )
            PayrollCalculator.calculateRow(
                employee = emp,
                attendance = att,
                sheetType = sheetType,
                config = config,
                monthYear = monthYear,
                pendingAdvanceBalance = advBalances[emp.id] ?: 0.0
            )
        }
        val totals = PayrollCalculator.calculateTotals(rows)
        val employerStat = totals.totalEmployerPf + totals.totalEmployerEsic + totals.totalEmployerMlwf

        val siteSlips = slips.filter {
            it.firmId == firm.id &&
                it.siteLocation.trim().equals(siteLocation.trim(), ignoreCase = true) &&
                it.monthYear == monthYear &&
                it.sheetTypeEnum == sheetType
        }
        val paidSlips = siteSlips.filter { it.paymentStatusEnum == PaymentStatus.PAID }
        val pendingSlips = siteSlips.filter { it.paymentStatusEnum == PaymentStatus.PENDING }
        val empById = siteEmps.associateBy { it.id }

        var bankReady = 0
        var bankMissing = 0
        pendingSlips.forEach { s ->
            val e = empById[s.employeeId]
            val err = BankTransferEngine.validateForPayout(
                e?.bankAccountNumber.orEmpty(),
                e?.ifscCode.orEmpty(),
                s.netPay
            )
            if (err == null) bankReady++ else bankMissing++
        }

        val billing = monthlyBillings.firstOrNull {
            it.firmId == firm.id &&
                it.monthYear == monthYear &&
                it.siteLocation.trim().equals(siteLocation.trim(), ignoreCase = true)
        }
        val expensesTotal = siteExpenses.filter {
            it.firmId == firm.id &&
                it.monthYear == monthYear &&
                it.siteLocation.trim().equals(siteLocation.trim(), ignoreCase = true)
        }.sumOf { it.amount }

        val billSummary = PayrollCalculator.calculateBillingSummary(
            totalGross = totals.totalGross,
            serviceChargePercent = billing?.serviceChargePercent ?: 0.0,
            clientBillAmount = billing?.clientBillAmount ?: 0.0,
            employerStatutoryCost = employerStat,
            siteExpensesTotal = expensesTotal
        )

        val steps = computeCloseSteps(
            firmId = firm.id,
            siteLocation = siteLocation,
            monthYear = monthYear,
            sheetType = sheetType,
            employees = employees,
            attendanceRecords = attendanceRecords,
            slips = slips,
            deductionConfigs = deductionConfigs,
            advances = advances
        )
        val anomalies = detectAnomalies(
            firmId = firm.id,
            siteLocation = siteLocation,
            monthYear = monthYear,
            sheetType = sheetType,
            employees = employees,
            attendanceRecords = attendanceRecords,
            slips = slips,
            advances = advances,
            monthlyBillings = monthlyBillings,
            ppeIssues = ppeIssues,
            jobRequisitions = jobRequisitions
        )

        val activeCount = activeEmps.size
        val mandaysFilled = activeEmps.count { (attByEmp[it.id]?.presentDays ?: 0.0) > 0.0 }
        val otWorkers = activeEmps.count {
            val a = attByEmp[it.id]
            (a?.otDays ?: 0.0) > 0.0 || (a?.otHours ?: 0.0) > 0.0
        }
        val ratesSet = activeEmps.count { it.dailyRateFor(sheetType) > 0.0 }

        val attProgress = if (activeCount == 0) 0f else mandaysFilled.toFloat() / activeCount
        val slipEmpCount = siteSlips.map { it.employeeId }.distinct().count { it in activeIds }
        val slipsProg = if (activeCount == 0) 0f else slipEmpCount.toFloat() / activeCount
        val paidProg = if (siteSlips.isEmpty()) 0f else paidSlips.size.toFloat() / siteSlips.size

        val overall = if (activeCount == 0) 0f else (
            (if (ratesSet == activeCount) 1f else ratesSet.toFloat() / activeCount) * 0.2f +
                attProgress * 0.3f +
                slipsProg * 0.25f +
                paidProg * 0.25f
            ).coerceIn(0f, 1f)

        val advOutstanding = activeEmps.sumOf { advBalances[it.id] ?: 0.0 }
        val unreturnedPpe = ppeIssues.filter {
            it.statusEnum == PpeStatus.ISSUED &&
                it.firmId == firm.id &&
                it.siteLocation.trim().equals(siteLocation.trim(), ignoreCase = true)
        }.sumOf { it.quantity.coerceAtLeast(1) }
        val openSeats = jobRequisitions.filter {
            it.statusEnum == RequisitionStatus.OPEN &&
                it.firmId == firm.id &&
                it.siteLocation.trim().equals(siteLocation.trim(), ignoreCase = true)
        }.sumOf { it.remainingCount }

        return SiteCommandSnapshot(
            firm = firm,
            siteLocation = siteLocation,
            monthYear = monthYear,
            sheetType = sheetType,
            activeCrew = activeCount,
            totalCrew = siteEmps.size,
            mandaysFilled = mandaysFilled,
            otWorkersCount = otWorkers,
            totalMandays = totals.totalPresentDays,
            totalOtDays = totals.totalOtDays,
            ratesConfiguredCount = ratesSet,
            slipsGeneratedCount = siteSlips.size,
            slipsPaidCount = paidSlips.size,
            slipsPendingCount = pendingSlips.size,
            bankReadyCount = bankReady,
            bankMissingCount = bankMissing,
            estimatedWages = totals.totalGross,
            estimatedDeductions = totals.totalDeductions,
            estimatedNetPay = totals.totalNetPay,
            employerStatutory = employerStat,
            clientBillAmount = billSummary.clientBillAmount,
            serviceChargePercent = billSummary.serviceChargePercent,
            siteExpensesTotal = expensesTotal,
            netProfit = billSummary.netProfit,
            advanceOutstanding = advOutstanding,
            unpaidSlipsAmount = pendingSlips.sumOf { it.netPay },
            paidSlipsAmount = paidSlips.sumOf { it.netPay },
            unreturnedPpeCount = unreturnedPpe,
            openHiringSeats = openSeats,
            attendanceProgress = attProgress,
            slipsProgress = slipsProg,
            paidProgress = paidProg,
            overallCloseProgress = overall,
            steps = steps,
            anomalies = anomalies,
            activeEmployees = activeEmps
        )
    }

    fun buildSiteHubRows(
        firms: List<BusinessProfile>,
        selectedFirmId: String,
        monthYear: String,
        employees: List<Employee>,
        attendanceRecords: List<AttendanceEntry>,
        slips: List<SalarySlip>,
        deductionConfigs: List<DeductionConfig>,
        advances: List<AdvanceEntry>,
        monthlyBillings: List<MonthlyBilling>,
        ppeIssues: List<PpeIssue>,
        jobRequisitions: List<JobRequisition>
    ): List<SiteHubRow> {
        val scopedFirms = firms.filter { selectedFirmId == DefaultFirms.ALL_FIRMS_ID || it.id == selectedFirmId }
        val result = mutableListOf<SiteHubRow>()
        val advBal = PayrollCalculator.advanceBalancesByEmployee(advances)
        val cfgMap = deductionConfigs.associateBy { "${it.firmId}|${it.sheetType}" }

        scopedFirms.forEach { firm ->
            val sites = DefaultSites.sitesForFirm(firm, employees)
            sites.forEach { site ->
                val crew = employees.filter {
                    it.statusEnum != EmploymentStatus.INACTIVE &&
                        it.firmId == firm.id &&
                        it.siteLocation.trim().equals(site.trim(), ignoreCase = true)
                }
                if (crew.isEmpty()) return@forEach
                val ids = crew.mapTo(HashSet()) { it.id }
                val attMap = attendanceRecords
                    .filter { it.monthYear == monthYear && it.employeeId in ids }
                    .associateBy { it.employeeId }
                val filled = crew.count { (attMap[it.id]?.presentDays ?: 0.0) > 0.0 }
                val cfg = cfgMap["${firm.id}|${SalarySheetType.ACTUAL.name}"]
                    ?: DeductionConfig.defaultFor(firm.id, SalarySheetType.ACTUAL)
                var netEst = 0.0
                crew.forEach { emp ->
                    val att = attMap[emp.id]
                    if (att != null && att.presentDays > 0.0) {
                        netEst += PayrollCalculator.calculateRow(
                            emp, att, cfg, SalarySheetType.ACTUAL, monthYear, advBal[emp.id] ?: 0.0
                        ).netPay
                    }
                }
                val alerts = detectAnomalies(
                    firmId = firm.id,
                    siteLocation = site,
                    monthYear = monthYear,
                    sheetType = SalarySheetType.ACTUAL,
                    employees = employees,
                    attendanceRecords = attendanceRecords,
                    slips = slips,
                    advances = advances,
                    monthlyBillings = monthlyBillings,
                    ppeIssues = ppeIssues,
                    jobRequisitions = jobRequisitions
                )
                result += SiteHubRow(
                    firmId = firm.id,
                    firmShortCode = DefaultFirms.shortLabelFor(firm),
                    siteLocation = site,
                    activeCrew = crew.size,
                    mandaysFilled = filled,
                    readinessProgress = filled.toFloat() / crew.size,
                    estimatedNetPay = netEst,
                    criticalCount = alerts.count { it.severity == AnomalySeverity.CRITICAL },
                    warningCount = alerts.count { it.severity == AnomalySeverity.WARNING }
                )
            }
        }
        return result.sortedWith(compareByDescending<SiteHubRow> { it.criticalCount }.thenByDescending { it.activeCrew })
    }

    private fun countDuplicatesInScope(employees: List<Employee>): Int {
        var count = 0
        employees.groupBy { it.firmId }.values.forEach { firmEmps ->
            val dupCodes = firmEmps.map { it.empCode.trim().uppercase(Locale.US) }
                .filter { it.isNotEmpty() }.groupingBy { it }.eachCount().count { it.value > 1 }
            val dupUans = firmEmps.map { it.uanNumber.trim() }
                .filter { it.length >= 8 }.groupingBy { it }.eachCount().count { it.value > 1 }
            val dupAadhaar = firmEmps.map { it.aadhaarNumber.filter(Char::isDigit) }
                .filter { it.length == 12 }.groupingBy { it }.eachCount().count { it.value > 1 }
            count += dupCodes + dupUans + dupAadhaar
        }
        return count
    }

    private fun findDuplicatesInScope(employees: List<Employee>): List<AffectedWorker> {
        val reasonsByEmpId = linkedMapOf<String, MutableList<String>>()
        val empById = employees.associateBy { it.id }

        fun markDup(group: List<Employee>, reason: String) {
            group.forEach { emp ->
                val list = reasonsByEmpId.getOrPut(emp.id) { mutableListOf() }
                if (reason !in list) list += reason
            }
        }

        employees.groupBy { it.firmId }.values.forEach { firmEmps ->
            firmEmps.groupBy { it.empCode.trim().uppercase(Locale.US) }
                .filter { it.key.isNotEmpty() && it.value.size > 1 }
                .forEach { (code, group) -> markDup(group, "Duplicate Emp Code ($code)") }
            firmEmps.groupBy { it.uanNumber.trim() }
                .filter { it.key.length >= 8 && it.value.size > 1 }
                .forEach { (uan, group) -> markDup(group, "Duplicate UAN ($uan)") }
            firmEmps.groupBy { it.aadhaarNumber.filter(Char::isDigit) }
                .filter { it.key.length == 12 && it.value.size > 1 }
                .forEach { (_, group) -> markDup(group, "Duplicate Aadhaar") }
        }

        return reasonsByEmpId.mapNotNull { (empId, reasons) ->
            val emp = empById[empId] ?: return@mapNotNull null
            AffectedWorker(
                employeeId = emp.id,
                fullName = emp.fullName,
                empCode = emp.empCode,
                siteLocation = emp.siteLocation,
                firmName = emp.firmName,
                reason = reasons.joinToString(" • ")
            )
        }
    }

    fun buildOperationalAlerts(
        firmId: String,
        monthYear: String,
        employees: List<Employee>,
        settlements: List<ExitSettlement>,
        raBills: List<ClientRaBill>,
        complianceRecords: List<ComplianceRecord>,
        incidents: List<SiteIncident>
    ): List<PayrollAnomaly> = buildList {
        val firmFilter: (String) -> Boolean = { id ->
            firmId == DefaultFirms.ALL_FIRMS_ID || firmId.isBlank() || id == firmId
        }
        val portalPendingEmps = employees.filter { emp ->
            firmFilter(emp.firmId) &&
                (emp.statusEnum == EmploymentStatus.INACTIVE || emp.dateOfExit.isNotBlank()) &&
                ((emp.uanNumber.isNotBlank() && !emp.epfoExitMarked) ||
                    (emp.esiNumber.isNotBlank() && !emp.esicExitMarked))
        }
        if (portalPendingEmps.isNotEmpty()) {
            add(
                PayrollAnomaly(
                    id = "op_portal_exits_$firmId",
                    severity = AnomalySeverity.WARNING,
                    title = "${portalPendingEmps.size} EPFO/ESIC exit${if (portalPendingEmps.size == 1) "" else "s"} pending",
                    subtitle = "Mark date of exit on EPFO/ESIC portals to stay compliant",
                    actionLabel = "Lifecycle",
                    actionType = AnomalyActionType.OPEN_LIFECYCLE,
                    firmId = firmId,
                    siteLocation = DefaultSites.ALL_SITES,
                    monthYear = monthYear,
                    affectedWorkers = portalPendingEmps.map { emp ->
                        val pending = buildList {
                            if (emp.uanNumber.isNotBlank() && !emp.epfoExitMarked) add("EPFO pending")
                            if (emp.esiNumber.isNotBlank() && !emp.esicExitMarked) add("ESIC pending")
                        }.joinToString(" • ")
                        AffectedWorker(
                            employeeId = emp.id,
                            fullName = emp.fullName,
                            empCode = emp.empCode,
                            siteLocation = emp.siteLocation,
                            firmName = emp.firmName,
                            reason = pending
                        )
                    }
                )
            )
        }
        val pendingFnfList = settlements.filter { firmFilter(it.firmId) && it.statusEnum == SettlementStatus.PENDING }
        if (pendingFnfList.isNotEmpty()) {
            val empById = employees.associateBy { it.id }
            add(
                PayrollAnomaly(
                    id = "op_fnf_pending_$firmId",
                    severity = AnomalySeverity.WARNING,
                    title = "${pendingFnfList.size} F&F settlement${if (pendingFnfList.size == 1) "" else "s"} open",
                    subtitle = "Review pending dues, advance & PPE recovery",
                    actionLabel = "Settle F&F",
                    actionType = AnomalyActionType.OPEN_LIFECYCLE,
                    firmId = firmId,
                    siteLocation = DefaultSites.ALL_SITES,
                    monthYear = monthYear,
                    affectedWorkers = pendingFnfList.map { st ->
                        val emp = empById[st.employeeId]
                        AffectedWorker(
                            employeeId = st.employeeId,
                            fullName = emp?.fullName ?: st.employeeName,
                            empCode = emp?.empCode ?: st.empCode,
                            siteLocation = emp?.siteLocation ?: st.siteLocation,
                            firmName = emp?.firmName.orEmpty(),
                            reason = "Net F&F ${PayrollFormatters.formatInr(st.netSettlement)}"
                        )
                    }
                )
            )
        }
        val overdueBills = raBills.filter { firmFilter(it.firmId) && it.effectiveStatus() == RaBillStatus.OVERDUE }
        if (overdueBills.isNotEmpty()) {
            add(
                PayrollAnomaly(
                    id = "op_ra_overdue_$firmId",
                    severity = AnomalySeverity.CRITICAL,
                    title = "${overdueBills.size} RA bill${if (overdueBills.size == 1) "" else "s"} overdue",
                    subtitle = "${shortInr(overdueBills.sumOf { it.balancePending })} pending client collection",
                    actionLabel = "RA Bills",
                    actionType = AnomalyActionType.OPEN_RA_BILLS,
                    firmId = firmId,
                    siteLocation = DefaultSites.ALL_SITES,
                    monthYear = monthYear
                )
            )
        }
        val expiringDocs = complianceRecords.count { rec ->
            firmFilter(rec.firmId) &&
                LifecycleAndStatutoryEngine.effectiveComplianceStatus(rec) in setOf(
                    ComplianceRecordStatus.EXPIRING, ComplianceRecordStatus.EXPIRED
                )
        }
        if (expiringDocs > 0) {
            add(
                PayrollAnomaly(
                    id = "op_compliance_exp_$firmId",
                    severity = AnomalySeverity.WARNING,
                    title = "$expiringDocs licence/WC polic${if (expiringDocs == 1) "y" else "ies"} expiring",
                    subtitle = "Due within 30 days or already expired",
                    actionLabel = "Renew",
                    actionType = AnomalyActionType.OPEN_COMPLIANCE,
                    firmId = firmId,
                    siteLocation = DefaultSites.ALL_SITES,
                    monthYear = monthYear
                )
            )
        }
        val severeIncidents = incidents.count { inc ->
            firmFilter(inc.firmId) &&
                inc.statusEnum != IncidentStatus.CLOSED &&
                inc.severityEnum in setOf(IncidentSeverity.MAJOR, IncidentSeverity.CRITICAL)
        }
        if (severeIncidents > 0) {
            add(
                PayrollAnomaly(
                    id = "op_incidents_open_$firmId",
                    severity = AnomalySeverity.CRITICAL,
                    title = "$severeIncidents major safety incident${if (severeIncidents == 1) "" else "s"} open",
                    subtitle = "Check corrective action & ESIC/WC claim status",
                    actionLabel = "HSE Log",
                    actionType = AnomalyActionType.OPEN_INCIDENTS,
                    firmId = firmId,
                    siteLocation = DefaultSites.ALL_SITES,
                    monthYear = monthYear
                )
            )
        }
    }

    private fun shortInr(amount: Double): String = when {
        amount >= 100_000.0 -> "₹${String.format(Locale.US, "%.1f", amount / 100_000.0)}L"
        amount >= 1_000.0 -> "₹${String.format(Locale.US, "%.0f", amount / 1_000.0)}k"
        else -> PayrollFormatters.formatInr(amount)
    }
}
