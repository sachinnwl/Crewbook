package com.example.util

import com.example.data.model.AdvanceEntry
import com.example.data.model.AdvanceType
import com.example.data.model.AttendanceEntry
import com.example.data.model.ComplianceWageBreakup
import com.example.data.model.DeductionConfig
import com.example.data.model.Employee
import com.example.data.model.PaymentStatus
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySheetType
import com.example.data.model.SalarySlip
import kotlin.math.roundToLong

data class StatutoryBreakdown(
    val pfEmployee: Double = 0.0,
    val pfEmployer: Double = 0.0,
    val esicEmployee: Double = 0.0,
    val esicEmployer: Double = 0.0,
    val esicExemptLowWage: Boolean = false,
    val ptrcEmployee: Double = 0.0,
    val ptrcNote: String = "",
    val mlwfEmployee: Double = 0.0,
    val mlwfEmployer: Double = 0.0,
    val isMlwfCycle: Boolean = false,
    val isFebruaryPtrc: Boolean = false,
    val pfWageBase: Double = 0.0,
    val esicWageBase: Double = 0.0,
    val fiftyPctRuleApplied: Boolean = false
) {
    val totalEmployeeStatutory: Double
        get() = pfEmployee + esicEmployee + ptrcEmployee + mlwfEmployee

    val totalEmployerStatutory: Double
        get() = pfEmployer + esicEmployer + mlwfEmployer
}

data class SalarySheetRow(
    val employee: Employee,
    val attendance: AttendanceEntry,
    val sheetType: SalarySheetType,
    val dailyRate: Double,
    val effectiveOtHourlyRate: Double,
    val totalWorkingDays: Double,
    val presentDays: Double,
    val otDays: Double,
    val otHours: Double,
    val pieceUnits: Double,
    val pieceRate: Double,
    val piecePay: Double,
    val earnedWages: Double,
    val otPay: Double,
    val grossPay: Double,
    val pfDeduction: Double,
    val esicDeduction: Double,
    val ptrcDeduction: Double,
    val mlwfDeduction: Double,
    val employerPf: Double,
    val employerEsic: Double,
    val employerMlwf: Double,
    val pendingAdvanceBalance: Double,
    val advanceDeduction: Double,
    val otherDeduction: Double,
    val advanceCarryForward: Double,
    val totalDeductions: Double,
    val netPay: Double,
    val complianceBreakupDaily: ComplianceWageBreakup = ComplianceWageBreakup(),
    val complianceBreakupEarned: ComplianceWageBreakup = ComplianceWageBreakup()
) {
    fun toSalarySlip(
        monthYear: String,
        paymentDate: String = PayrollFormatters.todayIso(),
        languageCode: String = "EN"
    ): SalarySlip {
        val periodLabel = PayrollFormatters.monthLabelFromKey(monthYear)
        val isCompliance = sheetType == SalarySheetType.COMPLIANCE
        val baseRemarkText = buildList {
            add("${sheetType.shortLabel} Sheet")
            if (employee.siteLocation.isNotBlank()) add("Site: ${employee.siteLocation}")
            if (piecePay > 0.0) add("Piece: ${PayrollFormatters.formatNumber(pieceUnits)} × ₹${PayrollFormatters.formatNumber(pieceRate)}")
            if (advanceCarryForward > 0.0) add("Next Mo. Adv: ₹${advanceCarryForward.roundToLong()}")
            if (attendance.remarks.isNotBlank()) add(ComplianceWageBreakup.stripCompactTag(attendance.remarks))
        }.joinToString(" • ")
        val finalRemarks = if (isCompliance && complianceBreakupEarned.isConfigured) {
            val tag = complianceBreakupEarned.toCompactTag()
            val maxBase = (296 - tag.length).coerceAtLeast(0)
            listOf(baseRemarkText.take(maxBase).trim(' ', '•'), tag).filter { it.isNotEmpty() }.joinToString(" ")
        } else baseRemarkText.take(295)

        val earnedBasicOut = if (isCompliance && complianceBreakupEarned.isConfigured) complianceBreakupEarned.basic else earnedWages
        val earnedHraOut = if (isCompliance && complianceBreakupEarned.isConfigured) complianceBreakupEarned.hra else 0.0
        val earnedConvOut = if (isCompliance && complianceBreakupEarned.isConfigured) complianceBreakupEarned.conveyance else 0.0
        val otherEarnOut = if (isCompliance && complianceBreakupEarned.isConfigured) {
            complianceBreakupEarned.da + complianceBreakupEarned.teaCanteen +
                complianceBreakupEarned.washing + complianceBreakupEarned.leaveWithWages + piecePay
        } else 0.0

        return SalarySlip(
            firmId = employee.firmId,
            firmName = employee.firmName,
            sheetType = sheetType.name,
            employeeId = employee.id,
            employeeName = employee.fullName,
            empCode = employee.empCode,
            designation = employee.designation,
            siteLocation = employee.siteLocation,
            employeeMobile = employee.mobileNumber,
            aadhaarMasked = PayrollFormatters.maskAadhaar(employee.aadhaarNumber),
            panNumber = employee.panNumber,
            bankSummary = PayrollFormatters.buildBankSummary(employee.bankName, employee.bankAccountNumber),
            monthYear = monthYear,
            periodLabel = periodLabel,
            totalWorkingDays = totalWorkingDays,
            daysPresent = presentDays,
            otDays = otDays,
            overtimeHours = otHours,
            dailyRateUsed = dailyRate,
            basicSalary = earnedBasicOut,
            hra = earnedHraOut,
            conveyanceAllowance = earnedConvOut,
            overtimePay = otPay,
            bonus = 0.0,
            otherEarnings = otherEarnOut,
            pfDeduction = pfDeduction,
            esiDeduction = esicDeduction,
            ptrcDeduction = ptrcDeduction,
            mlwfDeduction = mlwfDeduction,
            employerPf = employerPf,
            employerEsic = employerEsic,
            employerMlwf = employerMlwf,
            advanceDeduction = advanceDeduction,
            carryForwardAdvance = advanceCarryForward,
            otherDeductions = otherDeduction,
            grossEarnings = grossPay,
            totalDeductions = totalDeductions,
            netPay = netPay,
            paymentStatus = PaymentStatus.PENDING.name,
            paymentMode = "Bank Transfer",
            paymentDate = paymentDate,
            languageCode = languageCode,
            remarks = finalRemarks
        )
    }
}

data class SalarySheetTotals(
    val employeeCount: Int = 0,
    val totalPresentDays: Double = 0.0,
    val totalOtDays: Double = 0.0,
    val totalOtHours: Double = 0.0,
    val totalPieceUnits: Double = 0.0,
    val totalPiecePay: Double = 0.0,
    val totalEarnedWages: Double = 0.0,
    val totalOtPay: Double = 0.0,
    val totalGross: Double = 0.0,
    val totalPf: Double = 0.0,
    val totalEsic: Double = 0.0,
    val totalPtrc: Double = 0.0,
    val totalMlwf: Double = 0.0,
    val totalEmployerPf: Double = 0.0,
    val totalEmployerEsic: Double = 0.0,
    val totalEmployerMlwf: Double = 0.0,
    val totalAdvance: Double = 0.0,
    val totalOtherDed: Double = 0.0,
    val totalCarryForward: Double = 0.0,
    val totalDeductions: Double = 0.0,
    val totalNetPay: Double = 0.0,
    val totalCompBasic: Double = 0.0,
    val totalCompDa: Double = 0.0,
    val totalCompHra: Double = 0.0,
    val totalCompTeaCanteen: Double = 0.0,
    val totalCompConveyance: Double = 0.0,
    val totalCompWashing: Double = 0.0,
    val totalCompLeaveWithWages: Double = 0.0
)

data class BillingSummary(
    val serviceChargePercent: Double = 0.0,
    val serviceChargeAmount: Double = 0.0,
    val estimatedBillAmount: Double = 0.0,
    val clientBillAmount: Double = 0.0,
    val employerStatutoryCost: Double = 0.0,
    val siteExpensesTotal: Double = 0.0,
    val netProfit: Double = 0.0
)

data class ChallanSummaryLine(
    val code: String,
    val title: String,
    val eligibleWorkers: Int,
    val employeeShare: Double,
    val employerShare: Double,
    val dueDateLabel: String,
    val cycleNote: String
) {
    val totalPayable: Double get() = employeeShare + employerShare
}

object PayrollCalculator {

    /**
     * Extract calendar month number (1..12) from a `yyyy-MM` key.
     */
    fun monthNumberOf(monthYear: String): Int {
        val parts = monthYear.trim().split("-")
        return parts.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 12) ?: 1
    }

    fun isMlwfMonth(monthYear: String): Boolean {
        val m = monthNumberOf(monthYear)
        return m == 6 || m == 12
    }

    fun isFemaleEmployee(gender: String): Boolean {
        val g = gender.trim().lowercase()
        return g.startsWith("f") || g.contains("woman") || g.contains("female")
    }

    /**
     * Computes running pending Advance balance per employee from ledger entries.
     * Balance = Sum(ADVANCE) - Sum(RECOVERY). Clamped to >= 0 for display/auto-pull.
     */
    fun advanceBalanceFor(employeeId: String, advances: List<AdvanceEntry>): Double {
        if (employeeId.isBlank()) return 0.0
        var given = 0.0
        var recovered = 0.0
        advances.forEach { entry ->
            if (entry.employeeId == employeeId) {
                if (entry.typeEnum == AdvanceType.RECOVERY) recovered += entry.amount
                else given += entry.amount
            }
        }
        return (given - recovered).coerceAtLeast(0.0)
    }

    fun advanceBalancesByEmployee(advances: List<AdvanceEntry>): Map<String, Double> {
        val map = mutableMapOf<String, Double>()
        advances.forEach { entry ->
            if (entry.employeeId.isNotBlank()) {
                val delta = if (entry.typeEnum == AdvanceType.RECOVERY) -entry.amount else entry.amount
                map[entry.employeeId] = (map[entry.employeeId] ?: 0.0) + delta
            }
        }
        return map.mapValues { it.value.coerceAtLeast(0.0) }
    }

    /**
     * Single source of truth for **2026 Indian & Maharashtra statutory deductions**:
     * - **EPFO (PF):** 12% employee + 12% employer on earned basic wage, statutory cap **₹25,000/mo** (max ₹3,000 each).
     * - **ESIC:** 0.75% employee + 3.25% employer on gross wages up to **₹21,000/mo**.
     *   Workers earning average daily wage **≤ ₹176/day** are exempt from employee 0.75% (employer still pays 3.25%).
     * - **Maharashtra PTRC:**
     *   - Male: ≤ ₹7,500 Nil; ₹7,501–₹10,000 ₹175; > ₹10,000 ₹200 (**₹300 in February**).
     *   - Female: ≤ ₹25,000 Nil; > ₹25,000 ₹200 (**₹300 in February**).
     * - **Maharashtra MLWF:** Flat **₹25 employee + ₹75 employer** in **June & December** only (₹0 in other 10 months).
     */
    /**
     * Computes exact PF and ESIC wage bases from selected standard + custom compliance components.
     * Supports the Code on Social Security 50% wage floor rule when enabled:
     * if computed base < 50% of total gross pay, it is raised to 50% of total gross pay.
     */
    fun computeStatutoryWageBases(
        config: DeductionConfig,
        earnedBreakup: ComplianceWageBreakup?,
        earnedWagesFallback: Double,
        otPay: Double,
        otherEarnings: Double,
        grossPay: Double
    ): Triple<Double, Double, Boolean> {
        val customDefs = config.customComponentsList()
        val pfSet = config.pfComponentSet()
        val esiSet = config.esiComponentSet()

        fun sumSelected(selected: Set<String>, includeCustom: (com.example.data.model.CustomWageComponent) -> Boolean): Double {
            if (earnedBreakup == null || !earnedBreakup.isConfigured) {
                var s = earnedWagesFallback
                if (selected.contains("otPay")) s += otPay
                if (selected.contains("otherEarnings")) s += otherEarnings
                return s.coerceAtLeast(0.0)
            }
            var s = 0.0
            listOf("basic", "da", "hra", "teaCanteen", "conveyance", "washing", "leaveWithWages").forEach { key ->
                if (selected.contains(key)) s += earnedBreakup.valueForKey(key)
            }
            customDefs.forEach { def ->
                if (includeCustom(def) || selected.contains(def.id)) {
                    s += earnedBreakup.valueForKey(def.id)
                }
            }
            // Include any orphan custom amounts present on employee/skill breakup if user ticked it
            earnedBreakup.customAmounts.forEach { (k, v) ->
                if (customDefs.none { it.id == k } && selected.contains(k) && v.isFinite() && v > 0.0) {
                    s += v
                }
            }
            if (selected.contains("otPay")) s += otPay
            if (selected.contains("otherEarnings")) s += otherEarnings
            return s.coerceAtLeast(0.0)
        }

        var pfBase = sumSelected(pfSet) { it.includeInPf }
        var esiBase = sumSelected(esiSet) { it.includeInEsi }
        var fiftyApplied = false
        if (config.applyFiftyPctWageRule && grossPay > 0.0) {
            val floor = roundRupee(grossPay * 0.5)
            if (pfBase < floor) {
                pfBase = floor
                fiftyApplied = true
            }
            if (esiBase < floor) {
                esiBase = floor
                fiftyApplied = true
            }
        }
        return Triple(pfBase, esiBase, fiftyApplied)
    }

    fun calculateStatutory(
        employee: Employee,
        config: DeductionConfig,
        sheetType: SalarySheetType,
        monthYear: String,
        earnedBasicWages: Double,
        grossPay: Double,
        effectiveDailyRate: Double,
        esicWageOverride: Double? = null,
        fiftyPctRuleApplied: Boolean = false
    ): StatutoryBreakdown {
        val monthNum = monthNumberOf(monthYear)
        val isFeb = monthNum == 2
        val mlwfCycle = monthNum == 6 || monthNum == 12
        val isFemale = isFemaleEmployee(employee.gender)

        // ---- PF (strictly on Compliance working when pfStrictComplianceOnly is enabled) ----
        val pfAllowedOnSheet = !(config.pfStrictComplianceOnly && sheetType == SalarySheetType.ACTUAL)
        val pfPctOverride = if (sheetType == SalarySheetType.ACTUAL) {
            employee.actualPfPctOverride
        } else {
            employee.compPfPctOverride
        }
        val pfEmpPct = if (pfPctOverride >= 0.0) pfPctOverride else config.pfPercent
        val pfErPct = config.pfEmployerPercent.coerceIn(0.0, 100.0)
        val pfBase = if (config.pfWageCap > 0.0) minOf(earnedBasicWages, config.pfWageCap) else earnedBasicWages
        val pfActive = pfAllowedOnSheet && config.pfEnabled && employee.pfApplicable && earnedBasicWages > 0.0
        val pfEmployee = if (pfActive && pfEmpPct > 0.0) roundRupee(pfBase * pfEmpPct / 100.0) else 0.0
        val pfEmployer = if (pfActive && pfErPct > 0.0) roundRupee(pfBase * pfErPct / 100.0) else 0.0

        // ---- ESIC (0.75% emp / 3.25% employer, ₹21,000 ceiling, ≤ ₹176/day exempt for emp share) ----
        val esicWageBase = (esicWageOverride ?: grossPay).coerceAtLeast(0.0)
        val esicPctOverride = if (sheetType == SalarySheetType.ACTUAL) {
            employee.actualEsicPctOverride
        } else {
            employee.compEsicPctOverride
        }
        val esicEmpPct = if (esicPctOverride >= 0.0) esicPctOverride else config.esicPercent
        val esicErPct = config.esicEmployerPercent.coerceIn(0.0, 100.0)
        val esicEligible = config.esicEnabled &&
            employee.esicApplicable &&
            esicWageBase > 0.0 &&
            (config.esicWageCap <= 0.0 || grossPay <= config.esicWageCap)
        val lowWageExempt = config.esicDailyExemptWage > 0.0 &&
            effectiveDailyRate > 0.0 &&
            effectiveDailyRate <= config.esicDailyExemptWage
        val esicEmployee = if (esicEligible && !lowWageExempt && esicEmpPct > 0.0) {
            roundRupee(esicWageBase * esicEmpPct / 100.0)
        } else 0.0
        val esicEmployer = if (esicEligible && esicErPct > 0.0) {
            roundRupee(esicWageBase * esicErPct / 100.0)
        } else 0.0

        // ---- Maharashtra PTRC (Male/Female slabs + February ₹300 adjustment) ----
        val ptrcOverride = if (sheetType == SalarySheetType.ACTUAL) {
            employee.actualPtrcOverride
        } else {
            employee.compPtrcOverride
        }
        val ptrcNote: String
        val ptrcEmployee = if (config.ptrcEnabled && employee.ptrcApplicable && grossPay > 0.0) {
            when {
                ptrcOverride >= 0.0 -> {
                    ptrcNote = "Custom"
                    roundRupee(ptrcOverride)
                }
                config.ptrcMode.equals("FIXED", ignoreCase = true) -> {
                    ptrcNote = "Fixed"
                    roundRupee(config.ptrcFixedAmount)
                }
                isFemale -> {
                    if (grossPay <= config.ptrcFemaleExemption) {
                        ptrcNote = "Female exempt (≤₹${config.ptrcFemaleExemption.roundToLong()})"
                        0.0
                    } else {
                        ptrcNote = if (isFeb) "Female Feb" else "Female >₹${config.ptrcFemaleExemption.roundToLong()}"
                        roundRupee(if (isFeb) config.ptrcFebAmount else config.ptrcSlabHighAmt)
                    }
                }
                grossPay <= config.ptrcSlabLow -> {
                    ptrcNote = "Nil (≤₹${config.ptrcSlabLow.roundToLong()})"
                    0.0
                }
                grossPay <= config.ptrcSlabMid -> {
                    ptrcNote = "Mid slab"
                    roundRupee(config.ptrcSlabMidAmt)
                }
                else -> {
                    ptrcNote = if (isFeb) "Feb ₹${config.ptrcFebAmount.roundToLong()}" else "High slab"
                    roundRupee(if (isFeb) config.ptrcFebAmount else config.ptrcSlabHighAmt)
                }
            }
        } else {
            ptrcNote = if (!employee.ptrcApplicable) "Exempt" else "Off"
            0.0
        }

        // ---- Maharashtra MLWF (Flat ₹25 emp / ₹75 employer in June & December only) ----
        val mlwfOverride = if (sheetType == SalarySheetType.ACTUAL) {
            employee.actualMlwfOverride
        } else {
            employee.compMlwfOverride
        }
        val mlwfActive = config.mlwfEnabled && employee.mlwfApplicable && mlwfCycle && grossPay > 0.0
        val mlwfEmployee = when {
            mlwfOverride >= 0.0 && mlwfCycle -> roundRupee(mlwfOverride)
            mlwfActive -> roundRupee(config.mlwfEmployeeAmount)
            else -> 0.0
        }
        val mlwfEmployer = if (mlwfActive) roundRupee(config.mlwfEmployerAmount) else 0.0

        return StatutoryBreakdown(
            pfEmployee = pfEmployee,
            pfEmployer = pfEmployer,
            esicEmployee = esicEmployee,
            esicEmployer = esicEmployer,
            esicExemptLowWage = esicEligible && lowWageExempt,
            ptrcEmployee = ptrcEmployee,
            ptrcNote = ptrcNote,
            mlwfEmployee = mlwfEmployee,
            mlwfEmployer = mlwfEmployer,
            isMlwfCycle = mlwfCycle,
            isFebruaryPtrc = isFeb,
            pfWageBase = if (pfActive) pfBase else 0.0,
            esicWageBase = if (esicEligible) esicWageBase else 0.0,
            fiftyPctRuleApplied = fiftyPctRuleApplied
        )
    }

    fun calculateRow(
        employee: Employee,
        attendance: AttendanceEntry,
        config: DeductionConfig,
        sheetType: SalarySheetType,
        monthYear: String = attendance.monthYear.ifBlank { PayrollFormatters.currentMonthYear() },
        pendingAdvanceBalance: Double = 0.0,
        complianceBreakup: ComplianceWageBreakup? = null
    ): SalarySheetRow {
        fun safeNonNeg(v: Double, max: Double = Double.MAX_VALUE): Double =
            if (v.isFinite()) v.coerceIn(0.0, max) else 0.0

        val hoursPerDay = if (config.hoursPerDay.isFinite()) config.hoursPerDay.coerceIn(1.0, 24.0) else 8.0
        val otMultiplier = if (config.otMultiplier.isFinite()) config.otMultiplier.coerceIn(0.1, 10.0) else 1.0

        val isCompliance = sheetType == SalarySheetType.COMPLIANCE
        val activeCompBreakupDaily = if (isCompliance && complianceBreakup != null && complianceBreakup.isConfigured) {
            complianceBreakup.sanitized()
        } else if (isCompliance) {
            val baseRate = safeNonNeg(employee.dailyRateFor(sheetType), 500_000.0).takeIf { it > 0.0 }
                ?: if (safeNonNeg(employee.baseMonthlySalary) > 0.0) round2(safeNonNeg(employee.baseMonthlySalary) / 26.0) else 0.0
            ComplianceWageBreakup(basic = baseRate)
        } else ComplianceWageBreakup()

        val configuredDaily = if (isCompliance && complianceBreakup != null && complianceBreakup.isConfigured) {
            activeCompBreakupDaily.total
        } else {
            safeNonNeg(employee.dailyRateFor(sheetType), 500_000.0)
        }
        val dailyRate = when {
            configuredDaily > 0.0 -> configuredDaily
            safeNonNeg(employee.baseMonthlySalary) > 0.0 -> round2(safeNonNeg(employee.baseMonthlySalary) / 26.0)
            else -> 0.0
        }

        val configuredOtHourly = safeNonNeg(employee.otHourlyRateFor(sheetType), 100_000.0)
        val hasHourlyOtRate = configuredOtHourly > 0.0
        val effectiveOtHourly = if (hasHourlyOtRate) {
            configuredOtHourly
        } else {
            round2((dailyRate / hoursPerDay) * otMultiplier)
        }

        val presentDays = safeNonNeg(attendance.presentDays, 31.0)
        val rawOtDays = safeNonNeg(attendance.otDays, 31.0)
        val rawOtHours = safeNonNeg(attendance.otHours, 500.0)

        // Strict single-basis OT resolution (NEVER count both OT days and OT hours together):
        // - If an OT hourly rate is assigned -> calculate strictly on OT Hours (auto-converting OT Days if hours absent).
        // - Otherwise -> calculate strictly on OT Days (auto-converting OT Hours if days absent).
        val effectiveOtHours: Double
        val effectiveOtDays: Double
        val otPay: Double
        if (hasHourlyOtRate) {
            effectiveOtHours = when {
                rawOtHours > 0.0 -> rawOtHours
                rawOtDays > 0.0 -> round2(rawOtDays * hoursPerDay)
                else -> 0.0
            }
            effectiveOtDays = if (rawOtDays > 0.0) rawOtDays else round2(effectiveOtHours / hoursPerDay)
            otPay = if (effectiveOtHours > 0.0) roundRupee(effectiveOtHours * configuredOtHourly) else 0.0
        } else {
            effectiveOtDays = when {
                rawOtDays > 0.0 -> rawOtDays
                rawOtHours > 0.0 -> (rawOtHours / hoursPerDay).coerceIn(0.0, 31.0)
                else -> 0.0
            }
            effectiveOtHours = if (rawOtHours > 0.0) rawOtHours else round2(effectiveOtDays * hoursPerDay)
            otPay = if (effectiveOtDays > 0.0) roundRupee(effectiveOtDays * dailyRate * otMultiplier) else 0.0
        }
        val otDays = effectiveOtDays
        val otHours = effectiveOtHours

        val pieceUnits = safeNonNeg(attendance.pieceUnits, 1_000_000.0)
        val isMolding = employee.department.contains("Molding", ignoreCase = true)
        val effectivePieceRate = when {
            safeNonNeg(attendance.pieceRate) > 0.0 -> safeNonNeg(attendance.pieceRate, 100_000.0)
            isMolding -> AttendanceEntry.DEFAULT_MOLDING_PIECE_RATE
            else -> 0.0
        }
        val piecePay = if (pieceUnits > 0.0 && effectivePieceRate > 0.0) {
            roundRupee(pieceUnits * effectivePieceRate)
        } else 0.0

        val earnedBreakup = if (isCompliance) activeCompBreakupDaily.proRated(presentDays) else ComplianceWageBreakup()
        val earnedWages = if (isCompliance && complianceBreakup != null && complianceBreakup.isConfigured) {
            earnedBreakup.total + piecePay
        } else {
            roundRupee(presentDays * dailyRate) + piecePay
        }
        val grossPay = (earnedWages + otPay).let { if (it.isFinite()) it else 0.0 }

        val (pfWageBase, esiWageBase, fiftyApplied) = computeStatutoryWageBases(
            config = config,
            earnedBreakup = if (isCompliance) earnedBreakup else null,
            earnedWagesFallback = earnedWages,
            otPay = otPay,
            otherEarnings = piecePay,
            grossPay = grossPay
        )

        val statutory = calculateStatutory(
            employee = employee,
            config = config,
            sheetType = sheetType,
            monthYear = monthYear,
            earnedBasicWages = pfWageBase,
            grossPay = grossPay,
            effectiveDailyRate = dailyRate,
            esicWageOverride = esiWageBase,
            fiftyPctRuleApplied = fiftyApplied
        )

        val enteredAdvance = safeNonNeg(
            if (sheetType == SalarySheetType.ACTUAL) attendance.actualAdvance else attendance.complianceAdvance
        )
        val safePendingAdv = safeNonNeg(pendingAdvanceBalance)
        val effectiveAdvance = if (enteredAdvance > 0.0) enteredAdvance else {
            // Auto-pull pending ledger balance (capped to gross minus statutory so net pay isn't negative)
            val available = (grossPay - statutory.totalEmployeeStatutory).coerceAtLeast(0.0)
            minOf(safePendingAdv, available)
        }
        val otherDed = safeNonNeg(
            if (sheetType == SalarySheetType.ACTUAL) attendance.actualOtherDeduction else attendance.complianceOtherDeduction
        )
        val carryForward = when {
            safeNonNeg(attendance.advanceCarryForward) > 0.0 -> safeNonNeg(attendance.advanceCarryForward)
            safePendingAdv > effectiveAdvance -> (safePendingAdv - effectiveAdvance).coerceAtLeast(0.0)
            else -> 0.0
        }

        val totalDeductions = statutory.totalEmployeeStatutory + effectiveAdvance + otherDed
        val netPay = (grossPay - totalDeductions).let { if (it.isFinite()) it else 0.0 }

        return SalarySheetRow(
            employee = employee,
            attendance = attendance,
            sheetType = sheetType,
            dailyRate = dailyRate,
            effectiveOtHourlyRate = effectiveOtHourly,
            totalWorkingDays = attendance.totalWorkingDays,
            presentDays = presentDays,
            otDays = otDays,
            otHours = otHours,
            pieceUnits = pieceUnits,
            pieceRate = effectivePieceRate,
            piecePay = piecePay,
            earnedWages = earnedWages,
            otPay = otPay,
            grossPay = grossPay,
            pfDeduction = statutory.pfEmployee,
            esicDeduction = statutory.esicEmployee,
            ptrcDeduction = statutory.ptrcEmployee,
            mlwfDeduction = statutory.mlwfEmployee,
            employerPf = statutory.pfEmployer,
            employerEsic = statutory.esicEmployer,
            employerMlwf = statutory.mlwfEmployer,
            pendingAdvanceBalance = pendingAdvanceBalance.coerceAtLeast(0.0),
            advanceDeduction = roundRupee(effectiveAdvance),
            otherDeduction = otherDed,
            advanceCarryForward = roundRupee(carryForward),
            totalDeductions = totalDeductions,
            netPay = netPay,
            complianceBreakupDaily = activeCompBreakupDaily,
            complianceBreakupEarned = earnedBreakup
        )
    }

    fun calculateTotals(rows: List<SalarySheetRow>): SalarySheetTotals =
        SalarySheetTotals(
            employeeCount = rows.size,
            totalPresentDays = rows.sumOf { it.presentDays },
            totalOtDays = rows.sumOf { it.otDays },
            totalOtHours = rows.sumOf { it.otHours },
            totalPieceUnits = rows.sumOf { it.pieceUnits },
            totalPiecePay = rows.sumOf { it.piecePay },
            totalEarnedWages = rows.sumOf { it.earnedWages },
            totalOtPay = rows.sumOf { it.otPay },
            totalGross = rows.sumOf { it.grossPay },
            totalPf = rows.sumOf { it.pfDeduction },
            totalEsic = rows.sumOf { it.esicDeduction },
            totalPtrc = rows.sumOf { it.ptrcDeduction },
            totalMlwf = rows.sumOf { it.mlwfDeduction },
            totalEmployerPf = rows.sumOf { it.employerPf },
            totalEmployerEsic = rows.sumOf { it.employerEsic },
            totalEmployerMlwf = rows.sumOf { it.employerMlwf },
            totalAdvance = rows.sumOf { it.advanceDeduction },
            totalOtherDed = rows.sumOf { it.otherDeduction },
            totalCarryForward = rows.sumOf { it.advanceCarryForward },
            totalDeductions = rows.sumOf { it.totalDeductions },
            totalNetPay = rows.sumOf { it.netPay },
            totalCompBasic = rows.sumOf { it.complianceBreakupEarned.basic },
            totalCompDa = rows.sumOf { it.complianceBreakupEarned.da },
            totalCompHra = rows.sumOf { it.complianceBreakupEarned.hra },
            totalCompTeaCanteen = rows.sumOf { it.complianceBreakupEarned.teaCanteen },
            totalCompConveyance = rows.sumOf { it.complianceBreakupEarned.conveyance },
            totalCompWashing = rows.sumOf { it.complianceBreakupEarned.washing },
            totalCompLeaveWithWages = rows.sumOf { it.complianceBreakupEarned.leaveWithWages }
        )

    fun calculateBillingSummary(
        totalGross: Double,
        serviceChargePercent: Double,
        clientBillAmount: Double,
        employerStatutoryCost: Double = 0.0,
        siteExpensesTotal: Double = 0.0
    ): BillingSummary {
        val pct = serviceChargePercent.coerceIn(0.0, 100.0)
        val charge = if (pct > 0.0 && totalGross > 0.0) roundRupee(totalGross * pct / 100.0) else 0.0
        val estimated = totalGross + employerStatutoryCost + charge
        val billed = clientBillAmount.coerceAtLeast(0.0)
        val totalCost = totalGross + employerStatutoryCost + siteExpensesTotal
        val profit = if (billed > 0.0) billed - totalCost else charge - siteExpensesTotal
        return BillingSummary(
            serviceChargePercent = pct,
            serviceChargeAmount = charge,
            estimatedBillAmount = estimated,
            clientBillAmount = billed,
            employerStatutoryCost = employerStatutoryCost,
            siteExpensesTotal = siteExpensesTotal,
            netProfit = profit
        )
    }

    fun buildChallanLines(slips: List<SalarySlip>, monthYear: String): List<ChallanSummaryLine> {
        val monthNum = monthNumberOf(monthYear)
        val pfEligible = slips.count { it.pfDeduction > 0.0 || it.employerPf > 0.0 }
        val esicEligible = slips.count { it.esiDeduction > 0.0 || it.employerEsic > 0.0 }
        val ptrcEligible = slips.count { it.ptrcDeduction > 0.0 }
        val mlwfEligible = slips.count { it.mlwfDeduction > 0.0 || it.employerMlwf > 0.0 }
        val mlwfDue = when (monthNum) {
            6 -> "15 Jul"
            12 -> "15 Jan"
            else -> "Jun / Dec only"
        }
        return listOf(
            ChallanSummaryLine(
                code = "PF",
                title = "EPFO Provident Fund",
                eligibleWorkers = pfEligible,
                employeeShare = slips.sumOf { it.pfDeduction },
                employerShare = slips.sumOf { it.employerPf },
                dueDateLabel = "15th of next month",
                cycleNote = "12% + 12% (cap ₹25,000)"
            ),
            ChallanSummaryLine(
                code = "ESIC",
                title = "ESIC Contribution",
                eligibleWorkers = esicEligible,
                employeeShare = slips.sumOf { it.esiDeduction },
                employerShare = slips.sumOf { it.employerEsic },
                dueDateLabel = "15th of next month",
                cycleNote = "0.75% + 3.25% (≤ ₹21,000)"
            ),
            ChallanSummaryLine(
                code = "PTRC",
                title = "Maharashtra PTRC",
                eligibleWorkers = ptrcEligible,
                employeeShare = slips.sumOf { it.ptrcDeduction },
                employerShare = 0.0,
                dueDateLabel = "15th of next month",
                cycleNote = if (monthNum == 2) "Feb ₹300 slab active" else "Male/Female slab"
            ),
            ChallanSummaryLine(
                code = "MLWF",
                title = "Maharashtra MLWF",
                eligibleWorkers = mlwfEligible,
                employeeShare = slips.sumOf { it.mlwfDeduction },
                employerShare = slips.sumOf { it.employerMlwf },
                dueDateLabel = mlwfDue,
                cycleNote = if (monthNum == 6 || monthNum == 12) "Flat ₹25 + ₹75 cycle" else "No deduction this month"
            )
        )
    }

    private fun roundRupee(value: Double): Double = value.roundToLong().toDouble()

    private fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0
}
