package com.example.util

import com.example.data.model.AdvanceEntry
import com.example.data.model.AdvanceType
import com.example.data.model.AttendanceEntry
import com.example.data.model.ComplianceRecord
import com.example.data.model.ComplianceRecordStatus
import com.example.data.model.ComplianceRecordType
import com.example.data.model.Employee
import com.example.data.model.PayrollFormatters
import com.example.data.model.PpeIssue
import com.example.data.model.PpeStatus
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.round

data class StatutoryDeadline(
    val id: String,
    val title: String,
    val subtitle: String,
    val dueDateIso: String,
    val daysRemaining: Long,
    val isFiled: Boolean,
    val category: String
)

data class BonusEligibilityRow(
    val employee: Employee,
    val financialYear: String,
    val daysWorked: Double,
    val annualWages: Double,
    val eligible: Boolean,
    val bonusPercent: Double,
    val bonusAmount: Double
)

data class GratuityEligibilityRow(
    val employee: Employee,
    val serviceYears: Double,
    val roundedYears: Int,
    val lastMonthlyWage: Double,
    val eligible: Boolean,
    val gratuityAmount: Double
)

data class FnfAutoPrefill(
    val advanceBalance: Double,
    val unreturnedPpeItems: List<PpeIssue>,
    val unreturnedPpeValue: Double
)

object LifecycleAndStatutoryEngine {

    private val isoFormat get() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun daysBetweenToday(targetIso: String, todayIso: String = PayrollFormatters.todayIso()): Long? {
        if (targetIso.isBlank()) return null
        return try {
            val today = isoFormat.parse(todayIso) ?: return null
            val target = isoFormat.parse(targetIso) ?: return null
            TimeUnit.MILLISECONDS.toDays(target.time - today.time)
        } catch (_: Exception) {
            null
        }
    }

    fun effectiveComplianceStatus(
        record: ComplianceRecord,
        todayIso: String = PayrollFormatters.todayIso()
    ): ComplianceRecordStatus {
        if (record.statusEnum == ComplianceRecordStatus.FILED) return ComplianceRecordStatus.FILED
        val days = daysBetweenToday(record.expiryDate, todayIso) ?: return record.statusEnum
        return when {
            days < 0 -> ComplianceRecordStatus.EXPIRED
            days <= 30 -> ComplianceRecordStatus.EXPIRING
            else -> ComplianceRecordStatus.ACTIVE
        }
    }

    /**
     * Generates recurring Indian monthly statutory deadlines for the given yyyy-MM month.
     */
    fun buildStatutoryCalendar(
        monthYear: String,
        records: List<ComplianceRecord>,
        todayIso: String = PayrollFormatters.todayIso()
    ): List<StatutoryDeadline> {
        val parts = monthYear.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: Calendar.getInstance().get(Calendar.YEAR)
        val month = (parts.getOrNull(1)?.toIntOrNull() ?: (Calendar.getInstance().get(Calendar.MONTH) + 1))
            .coerceIn(1, 12)
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val lastDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val monthPrefix = "%04d-%02d".format(Locale.US, year, month)
        val filedRefs = records
            .filter {
                it.typeEnum == ComplianceRecordType.STATUTORY_FILING &&
                    it.statusEnum == ComplianceRecordStatus.FILED
            }
            .map { it.referenceNumber.trim().uppercase(Locale.US) }
            .toSet()

        fun makeItem(key: String, day: Int, title: String, subtitle: String, cat: String): StatutoryDeadline {
            val due = "$monthPrefix-%02d".format(Locale.US, day.coerceIn(1, lastDay))
            val refKey = "${key}_$monthPrefix".uppercase(Locale.US)
            return StatutoryDeadline(
                id = refKey,
                title = title,
                subtitle = subtitle,
                dueDateIso = due,
                daysRemaining = daysBetweenToday(due, todayIso) ?: 0L,
                isFiled = filedRefs.contains(refKey),
                category = cat
            )
        }

        val items = mutableListOf(
            makeItem("WAGES", 7, "Salary / Wage Disbursement", "Payment of Wages Act (<1000 workers)", "Wages"),
            makeItem("TDS", 7, "TDS Challan Deposit", "Monthly contractor/salary TDS deposit", "Tax"),
            makeItem("EPF", 15, "EPFO ECR Filing & Payment", "Monthly PF challan (12% + 12%)", "EPFO"),
            makeItem("ESIC", 15, "ESIC Contribution Payment", "Monthly ESIC challan (0.75% + 3.25%)", "ESIC"),
            makeItem("PT", lastDay, "Maharashtra PTRC Return", "Monthly Professional Tax payment", "PT")
        )
        if (month == 6 || month == 12) {
            items.add(
                makeItem("MLWF", if (month == 6) 15 else 15, "MLWF Half-Yearly Return", "Labour Welfare Fund (Jun/Dec)", "MLWF")
            )
        }
        return items.sortedBy { it.dueDateIso }
    }

    fun calculateFnfPrefill(
        employeeId: String,
        advances: List<AdvanceEntry>,
        ppeIssues: List<PpeIssue>
    ): FnfAutoPrefill {
        val empAdvances = advances.filter { it.employeeId == employeeId }
        val given = empAdvances.filter { it.typeEnum == AdvanceType.ADVANCE }.sumOf { it.amount }
        val recovered = empAdvances.filter { it.typeEnum == AdvanceType.RECOVERY }.sumOf { it.amount }
        val pendingAdvance = (given - recovered).coerceAtLeast(0.0)
        val unreturnedPpe = ppeIssues.filter {
            it.employeeId == employeeId && it.statusEnum == PpeStatus.ISSUED
        }
        return FnfAutoPrefill(
            advanceBalance = round2(pendingAdvance),
            unreturnedPpeItems = unreturnedPpe,
            unreturnedPpeValue = round2(unreturnedPpe.sumOf { it.totalCost })
        )
    }

    fun currentFinancialYearStart(): Int {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        return if (month >= 4) year else year - 1
    }

    fun fyLabel(startYear: Int): String = "FY $startYear-${(startYear + 1) % 100}"

    fun fyMonths(startYear: Int): Set<String> = buildSet {
        for (m in 4..12) add("%04d-%02d".format(Locale.US, startYear, m))
        for (m in 1..3) add("%04d-%02d".format(Locale.US, startYear + 1, m))
    }

    fun calculateBonusTable(
        employees: List<Employee>,
        attendance: List<AttendanceEntry>,
        fyStartYear: Int,
        bonusPercent: Double
    ): List<BonusEligibilityRow> {
        val months = fyMonths(fyStartYear)
        val pct = bonusPercent.coerceIn(8.33, 20.0)
        val label = fyLabel(fyStartYear)
        return employees.map { emp ->
            val empAtt = attendance.filter { it.employeeId == emp.id && it.monthYear in months }
            val daysWorked = empAtt.sumOf { it.presentDays }
            val dailyRate = when {
                emp.complianceDailyRate > 0.0 -> emp.complianceDailyRate
                emp.actualDailyRate > 0.0 -> emp.actualDailyRate
                emp.baseMonthlySalary > 0.0 -> emp.baseMonthlySalary / 26.0
                else -> 0.0
            }
            val annualWages = round2(daysWorked * dailyRate)
            // Payment of Bonus Act: minimum 30 working days in FY
            val eligible = daysWorked >= 30.0 && annualWages > 0.0
            val bonusAmt = if (eligible) round2(annualWages * (pct / 100.0)) else 0.0
            BonusEligibilityRow(
                employee = emp,
                financialYear = label,
                daysWorked = round2(daysWorked),
                annualWages = annualWages,
                eligible = eligible,
                bonusPercent = pct,
                bonusAmount = bonusAmt
            )
        }.sortedByDescending { it.bonusAmount }
    }

    fun calculateGratuityTable(
        employees: List<Employee>,
        fixedTermOneYearRule: Boolean,
        asOfIso: String = PayrollFormatters.todayIso()
    ): List<GratuityEligibilityRow> {
        val minYears = if (fixedTermOneYearRule) 1.0 else 5.0
        return employees.map { emp ->
            val serviceDays = if (emp.dateOfJoining.isNotBlank()) {
                val endIso = emp.dateOfExit.ifBlank { asOfIso }
                daysBetweenToday(endIso, emp.dateOfJoining) ?: 0L
            } else 0L
            val serviceYears = (serviceDays.coerceAtLeast(0L) / 365.25)
            // Gratuity Act rounding: >= 6 months rounded up to next year
            val fullYears = serviceYears.toInt()
            val remainder = serviceYears - fullYears
            val roundedYears = if (remainder >= 0.5) fullYears + 1 else fullYears
            val lastMonthlyWage = when {
                emp.baseMonthlySalary > 0.0 -> emp.baseMonthlySalary
                emp.complianceDailyRate > 0.0 -> emp.complianceDailyRate * 26.0
                emp.actualDailyRate > 0.0 -> emp.actualDailyRate * 26.0
                else -> 0.0
            }
            val eligible = serviceYears >= minYears && lastMonthlyWage > 0.0
            val amount = if (eligible && roundedYears >= 1) {
                round2((lastMonthlyWage * 15.0 * max(1, roundedYears)) / 26.0)
            } else 0.0
            GratuityEligibilityRow(
                employee = emp,
                serviceYears = round2(serviceYears),
                roundedYears = roundedYears,
                lastMonthlyWage = round2(lastMonthlyWage),
                eligible = eligible,
                gratuityAmount = amount
            )
        }.sortedByDescending { it.serviceYears }
    }

    private fun round2(v: Double): Double = round(v * 100.0) / 100.0
}
