package com.example.util

import com.example.data.model.AttendanceEntry
import com.example.data.model.DeductionConfig
import com.example.data.model.Employee
import com.example.data.model.PaymentStatus
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySheetType
import com.example.data.model.SalarySlip
import kotlin.math.roundToLong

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
    val advanceDeduction: Double,
    val otherDeduction: Double,
    val advanceCarryForward: Double,
    val totalDeductions: Double,
    val netPay: Double
) {
    fun toSalarySlip(monthYear: String, paymentDate: String = PayrollFormatters.todayIso()): SalarySlip {
        val periodLabel = PayrollFormatters.monthLabelFromKey(monthYear)
        val remarkText = buildList {
            add("${sheetType.shortLabel} Sheet")
            if (employee.siteLocation.isNotBlank()) add("Site: ${employee.siteLocation}")
            if (piecePay > 0.0) add("Piece: ${PayrollFormatters.formatNumber(pieceUnits)} × ₹${PayrollFormatters.formatNumber(pieceRate)}")
            if (advanceCarryForward > 0.0) add("Next Mo. Adv: ₹${advanceCarryForward.roundToLong()}")
            if (attendance.remarks.isNotBlank()) add(attendance.remarks)
        }.joinToString(" • ")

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
            basicSalary = earnedWages,
            hra = 0.0,
            conveyanceAllowance = 0.0,
            overtimePay = otPay,
            bonus = 0.0,
            otherEarnings = 0.0,
            pfDeduction = pfDeduction,
            esiDeduction = esicDeduction,
            ptrcDeduction = ptrcDeduction,
            advanceDeduction = advanceDeduction,
            otherDeductions = otherDeduction,
            grossEarnings = grossPay,
            totalDeductions = totalDeductions,
            netPay = netPay,
            paymentStatus = PaymentStatus.PENDING.name,
            paymentMode = "Bank Transfer",
            paymentDate = paymentDate,
            remarks = remarkText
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
    val totalAdvance: Double = 0.0,
    val totalOtherDed: Double = 0.0,
    val totalCarryForward: Double = 0.0,
    val totalDeductions: Double = 0.0,
    val totalNetPay: Double = 0.0
)

data class BillingSummary(
    val serviceChargePercent: Double = 0.0,
    val serviceChargeAmount: Double = 0.0,
    val estimatedBillAmount: Double = 0.0,
    val clientBillAmount: Double = 0.0,
    val netProfit: Double = 0.0
)

object PayrollCalculator {

    fun calculateRow(
        employee: Employee,
        attendance: AttendanceEntry,
        config: DeductionConfig,
        sheetType: SalarySheetType
    ): SalarySheetRow {
        val hoursPerDay = config.hoursPerDay.coerceIn(1.0, 24.0)
        val otMultiplier = config.otMultiplier.coerceIn(0.1, 10.0)

        val configuredDaily = employee.dailyRateFor(sheetType)
        val dailyRate = when {
            configuredDaily > 0.0 -> configuredDaily
            employee.baseMonthlySalary > 0.0 -> round2(employee.baseMonthlySalary / 26.0)
            else -> 0.0
        }

        val configuredOtHourly = employee.otHourlyRateFor(sheetType)
        val effectiveOtHourly = if (configuredOtHourly > 0.0) {
            configuredOtHourly
        } else {
            round2((dailyRate / hoursPerDay) * otMultiplier)
        }

        val presentDays = attendance.presentDays.coerceIn(0.0, 31.0)
        val otDays = attendance.otDays.coerceIn(0.0, 31.0)
        val otHours = attendance.otHours.coerceIn(0.0, 500.0)

        val pieceUnits = attendance.pieceUnits.coerceIn(0.0, 1_000_000.0)
        val isMolding = employee.department.contains("Molding", ignoreCase = true)
        val effectivePieceRate = when {
            attendance.pieceRate > 0.0 -> attendance.pieceRate
            isMolding -> AttendanceEntry.DEFAULT_MOLDING_PIECE_RATE
            else -> 0.0
        }
        val piecePay = if (pieceUnits > 0.0 && effectivePieceRate > 0.0) {
            roundRupee(pieceUnits * effectivePieceRate)
        } else 0.0

        val earnedWages = roundRupee(presentDays * dailyRate) + piecePay
        val otPay = when {
            configuredOtHourly > 0.0 && otHours > 0.0 -> roundRupee(otHours * configuredOtHourly)
            otDays > 0.0 && otHours > 0.0 && kotlin.math.abs(otHours - otDays * hoursPerDay) <= 0.08 ->
                roundRupee(otDays * dailyRate * otMultiplier)
            otHours > 0.0 -> roundRupee(otHours * effectiveOtHourly)
            otDays > 0.0 -> roundRupee(otDays * dailyRate * otMultiplier)
            else -> 0.0
        }
        val grossPay = earnedWages + otPay

        val pfPctOverride = if (sheetType == SalarySheetType.ACTUAL) {
            employee.actualPfPctOverride
        } else {
            employee.compPfPctOverride
        }
        val pfPct = if (pfPctOverride >= 0.0) pfPctOverride else config.pfPercent
        val pfDeduction = if (config.pfEnabled && employee.pfApplicable && pfPct > 0.0 && earnedWages > 0.0) {
            val pfBase = if (config.pfWageCap > 0.0) minOf(earnedWages, config.pfWageCap) else earnedWages
            roundRupee(pfBase * pfPct / 100.0)
        } else 0.0

        val esicPctOverride = if (sheetType == SalarySheetType.ACTUAL) {
            employee.actualEsicPctOverride
        } else {
            employee.compEsicPctOverride
        }
        val esicPct = if (esicPctOverride >= 0.0) esicPctOverride else config.esicPercent
        val esicDeduction = if (config.esicEnabled && employee.esicApplicable && esicPct > 0.0 && grossPay > 0.0) {
            val eligible = config.esicWageCap <= 0.0 || grossPay <= config.esicWageCap
            if (eligible) roundRupee(grossPay * esicPct / 100.0) else 0.0
        } else 0.0

        val ptrcOverride = if (sheetType == SalarySheetType.ACTUAL) {
            employee.actualPtrcOverride
        } else {
            employee.compPtrcOverride
        }
        val ptrcDeduction = if (config.ptrcEnabled && employee.ptrcApplicable && grossPay > 0.0) {
            when {
                ptrcOverride >= 0.0 -> roundRupee(ptrcOverride)
                config.ptrcMode.equals("FIXED", ignoreCase = true) -> roundRupee(config.ptrcFixedAmount)
                grossPay <= config.ptrcSlabLow -> 0.0
                grossPay <= config.ptrcSlabMid -> roundRupee(config.ptrcSlabMidAmt)
                else -> roundRupee(config.ptrcSlabHighAmt)
            }
        } else 0.0

        val advance = if (sheetType == SalarySheetType.ACTUAL) attendance.actualAdvance else attendance.complianceAdvance
        val otherDed = if (sheetType == SalarySheetType.ACTUAL) attendance.actualOtherDeduction else attendance.complianceOtherDeduction
        val totalDeductions = pfDeduction + esicDeduction + ptrcDeduction + advance + otherDed
        val netPay = grossPay - totalDeductions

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
            pfDeduction = pfDeduction,
            esicDeduction = esicDeduction,
            ptrcDeduction = ptrcDeduction,
            advanceDeduction = advance,
            otherDeduction = otherDed,
            advanceCarryForward = attendance.advanceCarryForward.coerceAtLeast(0.0),
            totalDeductions = totalDeductions,
            netPay = netPay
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
            totalAdvance = rows.sumOf { it.advanceDeduction },
            totalOtherDed = rows.sumOf { it.otherDeduction },
            totalCarryForward = rows.sumOf { it.advanceCarryForward },
            totalDeductions = rows.sumOf { it.totalDeductions },
            totalNetPay = rows.sumOf { it.netPay }
        )

    fun calculateBillingSummary(
        totalGross: Double,
        serviceChargePercent: Double,
        clientBillAmount: Double
    ): BillingSummary {
        val pct = serviceChargePercent.coerceIn(0.0, 100.0)
        val charge = if (pct > 0.0 && totalGross > 0.0) roundRupee(totalGross * pct / 100.0) else 0.0
        val estimated = totalGross + charge
        val billed = clientBillAmount.coerceAtLeast(0.0)
        val profit = if (billed > 0.0) billed - totalGross else charge
        return BillingSummary(
            serviceChargePercent = pct,
            serviceChargeAmount = charge,
            estimatedBillAmount = estimated,
            clientBillAmount = billed,
            netProfit = profit
        )
    }

    private fun roundRupee(value: Double): Double = value.roundToLong().toDouble()

    private fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0
}
