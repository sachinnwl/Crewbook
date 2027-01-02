package com.example.util

import com.example.data.model.BusinessProfile
import com.example.data.model.ClientRaBill
import com.example.data.model.Employee
import com.example.data.model.GstDocStatus
import com.example.data.model.GstDocType
import com.example.data.model.GstDocument
import com.example.data.model.GstFirmSettings
import com.example.data.model.GstItem
import com.example.data.model.GstItemType
import com.example.data.model.GstParty
import com.example.data.model.GstPartyType
import com.example.data.model.GstPayment
import com.example.data.model.GstPaymentDirection
import com.example.data.model.GstPurchaseBill
import com.example.data.model.SalarySlip
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

data class GstSlabOption(
    val rate: Double,
    val label: String = "${rate.toString().removeSuffix(".0")}%",
    val isLegacy: Boolean = false,
    val active: Boolean = true
)

data class StatutoryRuleVersion(
    val id: String = "default_2026_04",
    val effectiveFrom: String = "2026-04", // YYYY-MM
    val label: String = "MH Standard (Apr 2026)",
    val statePreset: String = "MH",
    val pfWageCap: Double = 25000.0,
    val pfEmpPct: Double = 12.0,
    val pfErPct: Double = 12.0,
    val esiWageCap: Double = 21000.0,
    val esiEmpPct: Double = 0.75,
    val esiErPct: Double = 3.25,
    val ptrcEnabled: Boolean = true,
    val ptrcSlabLow: Double = 7500.0,
    val ptrcSlabMid: Double = 10000.0,
    val ptrcSlabMidAmt: Double = 175.0,
    val ptrcSlabHighAmt: Double = 200.0,
    val ptrcFebAmount: Double = 300.0,
    val ptrcFemaleExemption: Double = 25000.0,
    val mlwfEnabled: Boolean = true,
    val mlwfMonthsCsv: String = "06,12",
    val mlwfEmpAmount: Double = 25.0,
    val mlwfErAmount: Double = 75.0,
    val wageCode50Enabled: Boolean = false,
    val wageCodeFloorPct: Double = 50.0
)

data class WageCodeCheck(
    val gross: Double,
    val basicPlusDa: Double,
    val ratioPct: Double,
    val thresholdPct: Double,
    val isBelowFloor: Boolean,
    val addBackAmount: Double,
    val adjustedPfWageBase: Double
)

data class RuleImpactPreview(
    val sampleGross: Double,
    val oldPfEmp: Double,
    val newPfEmp: Double,
    val oldEsiEmp: Double,
    val newEsiEmp: Double,
    val oldNet: Double,
    val newNet: Double,
    val deltaNet: Double,
    val wageCodeCheck: WageCodeCheck
)

data class EwayBillStatus(
    val required: Boolean,
    val ready: Boolean,
    val label: String,
    val value: Double,
    val threshold: Double
)

data class Tds194cResult(
    val baseAmount: Double,
    val partyEntityType: String, // "INDIVIDUAL_HUF" | "COMPANY_FIRM"
    val ratePct: Double,
    val tdsAmount: Double,
    val netReceivable: Double
)

data class GroupFirmPnlRow(
    val firmId: String,
    val firmName: String,
    val isTrader: Boolean,
    val billedFy: Double,
    val collected: Double,
    val overdueAmount: Double,
    val overdueCount: Int,
    val payrollOut: Double,
    val statutoryLiability: Double,
    val netCashPosition: Double,
    val lowStockCount: Int,
    val activeCrewCount: Int,
    val health: String // "GREEN" | "AMBER" | "ROSE"
)

data class GroupPnlSummary(
    val rows: List<GroupFirmPnlRow>,
    val totalBilledFy: Double,
    val totalCollected: Double,
    val totalOverdue: Double,
    val totalPayrollOut: Double,
    val totalStatutory: Double,
    val totalNetCash: Double
)

data class GstrItcSummary(
    val b2bCount: Int,
    val b2cCount: Int,
    val creditNoteCount: Int,
    val outwardTaxable: Double,
    val outputCgst: Double,
    val outputSgst: Double,
    val outputUtgst: Double,
    val outputIgst: Double,
    val totalOutputTax: Double,
    val itcCgst: Double,
    val itcSgst: Double,
    val itcIgst: Double,
    val totalItc: Double,
    val netTaxPayable: Double,
    val creditCarryForward: Double,
    val slabBreakdown: Map<Double, Double>
)

data class ClientContractPo(
    val id: String = "",
    val firmId: String = "",
    val clientName: String = "",
    val partyId: String = "",
    val poNumber: String = "",
    val contractValue: Double = 0.0,
    val startDate: String = "",
    val endDate: String = "",
    val billingCycle: String = "MONTHLY",
    val notes: String = "",
    val active: Boolean = true
)

data class PoUtilizationStatus(
    val po: ClientContractPo,
    val consumedAmount: Double,
    val utilizationPct: Double,
    val daysToExpiry: Long,
    val alertLevel: String // "OK" | "WARN" | "CRITICAL" | "EXPIRED"
)

data class OwnerCalendarItem(
    val key: String,
    val title: String,
    val dueDateIso: String,
    val dayOfMonth: Int,
    val daysLeft: Long,
    val status: String, // "DONE" | "OVERDUE" | "DUE_SOON" | "UPCOMING"
    val routeHint: String
)

data class BankCashSplit(
    val bankIn: Double,
    val cashIn: Double,
    val bankOut: Double,
    val cashOut: Double,
    val netBank: Double,
    val netCash: Double
)

data class WorkerDocExpiryAlert(
    val employeeId: String,
    val employeeName: String,
    val issueLabel: String,
    val severity: String // "CRITICAL" | "WARNING"
)

data class BillingCycleWindow(
    val monthKey: String,
    val startIso: String,
    val endIso: String,
    val label: String // e.g., "24 Nov – 23 Dec"
)

data class DocBackfillResult(
    val newParties: List<GstParty>,
    val newItems: List<GstItem>,
    val mergedParties: List<GstParty>,
    val mergedItems: List<GstItem>
) {
    val hasChanges: Boolean get() = newParties.isNotEmpty() || newItems.isNotEmpty()
}

data class BusinessTask(
    val id: String = "",
    val title: String = "",
    val firmId: String = "", // "" = All / Personal
    val dueDate: String = "", // YYYY-MM-DD
    val dueTime: String = "09:00", // HH:mm
    val repeatMode: String = "NONE", // NONE | DAILY | WEEKLY | MONTHLY_DAY
    val priority: String = "NORMAL", // NORMAL | HIGH
    val soundEnabled: Boolean = true,
    val completed: Boolean = false,
    val completedAtMs: Long = 0L,
    val notes: String = "",
    val updatedAtMs: Long = 0L
)

data class OwnerReminderConfig(
    val soundEnabled: Boolean = true,
    val cycleRemindersEnabled: Boolean = true,
    val morningDigestEnabled: Boolean = true,
    val digestHour: Int = 9,
    val digestMinute: Int = 0,
    val quietHoursStart: Int = 21,
    val quietHoursEnd: Int = 8,
    val billingCycleStartDay: Int = 24,
    val billingCycleEndDay: Int = 23,
    val salaryPayoutDay: Int = 7
)

/**
 * CrewBook v5.5 — Pure shared rule, multi-firm analytics, CA Pack & guardrail engine.
 * Zero Android framework or org.json dependencies. Mirrors `web/js/v55-rules.js` 1:1.
 */
object CrewBookRuleEngine {

    const val DEFAULT_EWAY_THRESHOLD = 50000.0
    const val DEFAULT_TDS_194C_IND_PCT = 1.0
    const val DEFAULT_TDS_194C_CO_PCT = 2.0

    /** GST 2.0 default slab presets: 0%, 5%, 18%, 40% (with legacy 12%, 28% toggleable). */
    val GST_2_0_DEFAULT_SLABS: List<GstSlabOption> = listOf(
        GstSlabOption(0.0, "0% (Nil)", isLegacy = false, active = true),
        GstSlabOption(5.0, "5% (Merit)", isLegacy = false, active = true),
        GstSlabOption(12.0, "12% (Legacy)", isLegacy = true, active = false),
        GstSlabOption(18.0, "18% (Standard)", isLegacy = false, active = true),
        GstSlabOption(28.0, "28% (Legacy)", isLegacy = true, active = false),
        GstSlabOption(40.0, "40% (Demerit)", isLegacy = false, active = true)
    )

    /** Curated Indian state statutory presets for 1-tap rule setup (editable after apply). */
    val STATE_PRESETS: List<StatutoryRuleVersion> = listOf(
        StatutoryRuleVersion(
            id = "preset_mh", effectiveFrom = "2026-04", label = "Maharashtra (MH)", statePreset = "MH",
            ptrcSlabLow = 7500.0, ptrcSlabMid = 10000.0, ptrcSlabMidAmt = 175.0, ptrcSlabHighAmt = 200.0,
            ptrcFebAmount = 300.0, ptrcFemaleExemption = 25000.0,
            mlwfEnabled = true, mlwfMonthsCsv = "06,12", mlwfEmpAmount = 25.0, mlwfErAmount = 75.0
        ),
        StatutoryRuleVersion(
            id = "preset_ka", effectiveFrom = "2026-04", label = "Karnataka (KA)", statePreset = "KA",
            ptrcSlabLow = 24999.0, ptrcSlabMid = 24999.0, ptrcSlabMidAmt = 0.0, ptrcSlabHighAmt = 200.0,
            ptrcFebAmount = 200.0, ptrcFemaleExemption = 0.0,
            mlwfEnabled = true, mlwfMonthsCsv = "12", mlwfEmpAmount = 20.0, mlwfErAmount = 40.0
        ),
        StatutoryRuleVersion(
            id = "preset_gj", effectiveFrom = "2026-04", label = "Gujarat (GJ)", statePreset = "GJ",
            ptrcSlabLow = 12000.0, ptrcSlabMid = 12000.0, ptrcSlabMidAmt = 0.0, ptrcSlabHighAmt = 200.0,
            ptrcFebAmount = 200.0, ptrcFemaleExemption = 0.0,
            mlwfEnabled = true, mlwfMonthsCsv = "06,12", mlwfEmpAmount = 6.0, mlwfErAmount = 12.0
        ),
        StatutoryRuleVersion(
            id = "preset_tn", effectiveFrom = "2026-04", label = "Tamil Nadu (TN)", statePreset = "TN",
            ptrcSlabLow = 21000.0, ptrcSlabMid = 30000.0, ptrcSlabMidAmt = 100.0, ptrcSlabHighAmt = 208.0,
            ptrcFebAmount = 208.0, ptrcFemaleExemption = 0.0,
            mlwfEnabled = true, mlwfMonthsCsv = "12", mlwfEmpAmount = 20.0, mlwfErAmount = 40.0
        ),
        StatutoryRuleVersion(
            id = "preset_wb", effectiveFrom = "2026-04", label = "West Bengal (WB)", statePreset = "WB",
            ptrcSlabLow = 10000.0, ptrcSlabMid = 15000.0, ptrcSlabMidAmt = 110.0, ptrcSlabHighAmt = 200.0,
            ptrcFebAmount = 200.0, ptrcFemaleExemption = 0.0,
            mlwfEnabled = true, mlwfMonthsCsv = "06,12", mlwfEmpAmount = 3.0, mlwfErAmount = 15.0
        )
    )

    fun round2(v: Double): Double =
        if (!v.isFinite()) 0.0 else (v * 100.0).roundToLong() / 100.0

    /**
     * Resolves active GST slab percentages for new drafts, optionally including legacy 12%/28%
     * and always preserving [alwaysIncludeRate] so older locked invoices never lose their slab.
     */
    fun resolveActiveGstSlabs(
        customSlabs: List<Double> = emptyList(),
        includeLegacy: Boolean = false,
        alwaysIncludeRate: Double? = null
    ): List<Double> {
        val base = if (customSlabs.isNotEmpty()) {
            customSlabs.filter { it.isFinite() && it in 0.0..100.0 }
        } else {
            buildList {
                add(0.0); add(5.0)
                if (includeLegacy) add(12.0)
                add(18.0)
                if (includeLegacy) add(28.0)
                add(40.0)
            }
        }
        return (if (alwaysIncludeRate != null && alwaysIncludeRate.isFinite()) base + alwaysIncludeRate else base)
            .map { round2(it) }
            .distinct()
            .sorted()
    }

    fun parseSlabsCsv(csv: String): List<Double> = csv
        .split(",", ";", " ")
        .mapNotNull { it.trim().toDoubleOrNull() }
        .filter { it.isFinite() && it in 0.0..100.0 }
        .map { round2(it) }
        .distinct()
        .sorted()

    /**
     * Effective-dated statutory rule resolver:
     * Picks the latest rule version whose `effectiveFrom` (YYYY-MM) <= [monthYear].
     * Older months always resolve to their own historical version so closed payroll never shifts.
     */
    fun resolveEffectiveStatutoryRule(
        versions: List<StatutoryRuleVersion>,
        monthYear: String,
        fallback: StatutoryRuleVersion = STATE_PRESETS.first()
    ): StatutoryRuleVersion {
        if (versions.isEmpty()) return fallback
        val target = monthYear.trim().take(7)
        val sorted = versions.sortedBy { it.effectiveFrom.trim().take(7) }
        return sorted.lastOrNull { it.effectiveFrom.trim().take(7) <= target } ?: sorted.first()
    }

    /** Evaluates the Indian Wage Code 50% floor rule: (Basic + DA) >= threshold% of gross. */
    fun evaluateWageCode50Pct(
        gross: Double,
        basicPlusDa: Double,
        thresholdPct: Double = 50.0
    ): WageCodeCheck {
        val safeGross = max(0.0, gross)
        val safeBase = max(0.0, basicPlusDa)
        val floor = thresholdPct.coerceIn(0.0, 100.0)
        if (safeGross <= 0.0) {
            return WageCodeCheck(0.0, 0.0, 0.0, floor, false, 0.0, 0.0)
        }
        val ratio = round2((safeBase / safeGross) * 100.0)
        val requiredBase = round2(safeGross * (floor / 100.0))
        val addBack = max(0.0, round2(requiredBase - safeBase))
        val adjusted = round2(safeBase + addBack)
        return WageCodeCheck(
            gross = round2(safeGross),
            basicPlusDa = round2(safeBase),
            ratioPct = ratio,
            thresholdPct = floor,
            isBelowFloor = addBack > 0.5,
            addBackAmount = addBack,
            adjustedPfWageBase = adjusted
        )
    }

    /** Live "What-If" impact preview comparing two statutory rule versions on a sample salary. */
    fun previewRuleImpact(
        sampleGross: Double,
        sampleBasicPlusDa: Double,
        oldRule: StatutoryRuleVersion,
        newRule: StatutoryRuleVersion
    ): RuleImpactPreview {
        val wc = evaluateWageCode50Pct(sampleGross, sampleBasicPlusDa, newRule.wageCodeFloorPct)
        val oldBase = minOf(
            if (oldRule.wageCode50Enabled) evaluateWageCode50Pct(sampleGross, sampleBasicPlusDa, oldRule.wageCodeFloorPct).adjustedPfWageBase else sampleBasicPlusDa,
            oldRule.pfWageCap
        )
        val newBase = minOf(
            if (newRule.wageCode50Enabled) wc.adjustedPfWageBase else sampleBasicPlusDa,
            newRule.pfWageCap
        )
        val oldPf = round2(oldBase * (oldRule.pfEmpPct / 100.0))
        val newPf = round2(newBase * (newRule.pfEmpPct / 100.0))
        val oldEsi = if (sampleGross <= oldRule.esiWageCap) round2(sampleGross * (oldRule.esiEmpPct / 100.0)) else 0.0
        val newEsi = if (sampleGross <= newRule.esiWageCap) round2(sampleGross * (newRule.esiEmpPct / 100.0)) else 0.0
        val oldNet = round2(sampleGross - oldPf - oldEsi)
        val newNet = round2(sampleGross - newPf - newEsi)
        return RuleImpactPreview(
            sampleGross = round2(sampleGross),
            oldPfEmp = oldPf,
            newPfEmp = newPf,
            oldEsiEmp = oldEsi,
            newEsiEmp = newEsi,
            oldNet = oldNet,
            newNet = newNet,
            deltaNet = round2(newNet - oldNet),
            wageCodeCheck = wc
        )
    }

    /** Checks Trader goods consignment against configurable E-Way Bill threshold (default ₹50,000). */
    fun computeEwayBillStatus(
        doc: GstDocument,
        isTraderFirm: Boolean,
        thresholdInr: Double = DEFAULT_EWAY_THRESHOLD
    ): EwayBillStatus {
        val qualifiesType = doc.docType == GstDocType.TAX_INVOICE || doc.docType == GstDocType.DELIVERY_CHALLAN
        if (!isTraderFirm || !qualifiesType || doc.status == GstDocStatus.CANCELLED) {
            return EwayBillStatus(false, true, "", doc.grandTotal, thresholdInr)
        }
        val required = doc.grandTotal >= thresholdInr
        if (!required) {
            return EwayBillStatus(false, true, "", doc.grandTotal, thresholdInr)
        }
        val hasTransport = doc.vehicleNumber.isNotBlank() || doc.dispatchedThrough.isNotBlank() || doc.deliveryNote.isNotBlank()
        return EwayBillStatus(
            required = true,
            ready = hasTransport,
            label = if (hasTransport) "E-Way Ready" else "Needs E-Way / Vehicle #",
            value = round2(doc.grandTotal),
            threshold = thresholdInr
        )
    }

    /** Computes Sec 194C contractor TDS (1% Individual/HUF, 2% Company/Firm, both configurable). */
    fun computeTds194c(
        baseAmount: Double,
        isIndividualOrHuf: Boolean,
        indRatePct: Double = DEFAULT_TDS_194C_IND_PCT,
        coRatePct: Double = DEFAULT_TDS_194C_CO_PCT
    ): Tds194cResult {
        val base = max(0.0, round2(baseAmount))
        val rate = if (isIndividualOrHuf) indRatePct else coRatePct
        val tds = round2(base * (rate / 100.0))
        return Tds194cResult(
            baseAmount = base,
            partyEntityType = if (isIndividualOrHuf) "INDIVIDUAL_HUF" else "COMPANY_FIRM",
            ratePct = rate,
            tdsAmount = tds,
            netReceivable = round2(base - tds)
        )
    }

    /** Read-only consolidated 3-firm Group P&L & Cash rollup (keeps each firm strictly isolated). */
    fun computeGroupPnlRollup(
        firms: List<BusinessProfile>,
        docs: List<GstDocument>,
        payments: List<GstPayment>,
        slips: List<SalarySlip>,
        items: List<GstItem>,
        employees: List<Employee>,
        settingsByFirm: Map<String, GstFirmSettings>,
        todayIso: String
    ): GroupPnlSummary {
        val rows = firms.map { f ->
            val fs = settingsByFirm[f.id]
            val trader = fs?.isTrader == true
            val fDocs = docs.filter { it.firmId == f.id && it.status != GstDocStatus.DRAFT && it.status != GstDocStatus.CANCELLED }
            val billed = round2(fDocs.filter { it.docType.tracksPayment }.sumOf { it.grandTotal })
            val collected = round2(payments.filter { it.firmId == f.id && it.direction == GstPaymentDirection.RECEIPT_IN }.sumOf { it.amount })
            val overdueRows = GstBridgeAndAging.overdueDocsWithDays(fDocs, todayIso)
            val overdueAmt = round2(overdueRows.sumOf { it.balanceDue })
            val fSlips = slips.filter { it.firmId == f.id }
            val actualSlips = fSlips.filter { it.sheetType.equals("ACTUAL", ignoreCase = true) }
            val payroll = round2((if (actualSlips.isNotEmpty()) actualSlips else fSlips).sumOf { it.netPay })
            val compSlips = fSlips.filter { it.sheetType.equals("COMPLIANCE", ignoreCase = true) }
            val statutory = round2(compSlips.sumOf { it.pfDeduction + it.employerPf + it.esiDeduction + it.employerEsic + it.ptrcDeduction + it.mlwfDeduction + it.employerMlwf })
            val lowStock = if (trader) items.count { it.firmId == f.id && it.isLowStock } else 0
            val activeCrew = employees.count { it.firmId == f.id && !it.employmentStatus.equals("INACTIVE", ignoreCase = true) }
            val health = when {
                overdueRows.any { it.overdueDays > 30 } || (trader && lowStock >= 3) -> "ROSE"
                overdueRows.isNotEmpty() || (trader && lowStock > 0) -> "AMBER"
                else -> "GREEN"
            }
            GroupFirmPnlRow(
                firmId = f.id,
                firmName = f.companyName,
                isTrader = trader,
                billedFy = billed,
                collected = collected,
                overdueAmount = overdueAmt,
                overdueCount = overdueRows.size,
                payrollOut = payroll,
                statutoryLiability = statutory,
                netCashPosition = round2(collected - payroll),
                lowStockCount = lowStock,
                activeCrewCount = activeCrew,
                health = health
            )
        }
        return GroupPnlSummary(
            rows = rows,
            totalBilledFy = round2(rows.sumOf { it.billedFy }),
            totalCollected = round2(rows.sumOf { it.collected }),
            totalOverdue = round2(rows.sumOf { it.overdueAmount }),
            totalPayrollOut = round2(rows.sumOf { it.payrollOut }),
            totalStatutory = round2(rows.sumOf { it.statutoryLiability }),
            totalNetCash = round2(rows.sumOf { it.netCashPosition })
        )
    }

    /** Computes GSTR-1 outward summary + GSTR-3B Input Tax Credit (ITC) reconciliation. */
    fun computeGstrSummaryAndItc(
        salesDocs: List<GstDocument>,
        purchaseBills: List<GstPurchaseBill> = emptyList(),
        monthKey: String = ""
    ): GstrItcSummary {
        val mPrefix = monthKey.trim().take(7)
        val filteredSales = salesDocs.filter { d ->
            d.status != GstDocStatus.DRAFT && d.status != GstDocStatus.CANCELLED &&
                (mPrefix.isBlank() || d.issueDate.startsWith(mPrefix))
        }
        var b2b = 0; var b2c = 0; var cn = 0
        var outTaxable = 0.0; var oCgst = 0.0; var oSgst = 0.0; var oUtgst = 0.0; var oIgst = 0.0
        val slabMap = linkedMapOf<Double, Double>()

        filteredSales.forEach { d ->
            val sign = if (d.docType == GstDocType.CREDIT_NOTE) -1.0 else 1.0
            when {
                d.docType == GstDocType.CREDIT_NOTE -> cn++
                d.docType == GstDocType.TAX_INVOICE && d.partyGstin.isNotBlank() -> b2b++
                d.docType == GstDocType.TAX_INVOICE -> b2c++
            }
            if (d.docType != GstDocType.TAX_INVOICE && d.docType != GstDocType.CREDIT_NOTE) return@forEach
            outTaxable += sign * d.taxableTotal
            oCgst += sign * d.cgstTotal
            oSgst += sign * d.sgstTotal
            oUtgst += sign * d.utgstTotal
            oIgst += sign * d.igstTotal
            d.lines.forEach { l ->
                val prev = slabMap[l.gstRate] ?: 0.0
                slabMap[l.gstRate] = round2(prev + sign * l.taxableValue)
            }
        }

        val filteredPurchases = purchaseBills.filter { p ->
            mPrefix.isBlank() || p.billDate.startsWith(mPrefix)
        }
        val itcCgst = round2(filteredPurchases.sumOf { it.cgstTotal })
        val itcSgst = round2(filteredPurchases.sumOf { it.sgstTotal })
        val itcIgst = round2(filteredPurchases.sumOf { it.igstTotal })
        val totalOut = round2(oCgst + oSgst + oUtgst + oIgst)
        val totalItc = round2(itcCgst + itcSgst + itcIgst)
        val diff = round2(totalOut - totalItc)

        return GstrItcSummary(
            b2bCount = b2b,
            b2cCount = b2c,
            creditNoteCount = cn,
            outwardTaxable = round2(outTaxable),
            outputCgst = round2(oCgst),
            outputSgst = round2(oSgst),
            outputUtgst = round2(oUtgst),
            outputIgst = round2(oIgst),
            totalOutputTax = totalOut,
            itcCgst = itcCgst,
            itcSgst = itcSgst,
            itcIgst = itcIgst,
            totalItc = totalItc,
            netTaxPayable = max(0.0, diff),
            creditCarryForward = if (diff < 0.0) abs(diff) else 0.0,
            slabBreakdown = slabMap.toSortedMap()
        )
    }

    /** Generates a clean multi-section CSV CA Pack ready to send on WhatsApp/Email. */
    fun buildCaPackCsv(
        firmName: String,
        monthKey: String,
        salesDocs: List<GstDocument>,
        purchaseBills: List<GstPurchaseBill>,
        slips: List<SalarySlip>
    ): String {
        fun q(s: String): String = "\"${s.replace("\"", "\"\"")}\""
        val mPrefix = monthKey.trim().take(7)
        val gstr = computeGstrSummaryAndItc(salesDocs, purchaseBills, mPrefix)
        val periodDocs = salesDocs.filter {
            it.status != GstDocStatus.DRAFT && it.status != GstDocStatus.CANCELLED &&
                (mPrefix.isBlank() || it.issueDate.startsWith(mPrefix))
        }
        val periodSlips = slips.filter { mPrefix.isBlank() || it.monthYear == mPrefix }
        val pfTotal = round2(periodSlips.sumOf { it.pfDeduction + it.employerPf })
        val esiTotal = round2(periodSlips.sumOf { it.esiDeduction + it.employerEsic })
        val ptTotal = round2(periodSlips.sumOf { it.ptrcDeduction })
        val mlwfTotal = round2(periodSlips.sumOf { it.mlwfDeduction + it.employerMlwf })

        return buildString {
            appendLine("CREWBOOK CA PACK,${q(firmName)},${q(monthKey.ifBlank { "ALL" })}")
            appendLine()
            appendLine("GSTR-3B & ITC SUMMARY")
            appendLine("Metric,Amount (INR)")
            appendLine("B2B Invoices,${gstr.b2bCount}")
            appendLine("B2C Invoices,${gstr.b2cCount}")
            appendLine("Credit Notes,${gstr.creditNoteCount}")
            appendLine("Outward Taxable,${gstr.outwardTaxable}")
            appendLine("Output CGST,${gstr.outputCgst}")
            appendLine("Output SGST,${gstr.outputSgst}")
            appendLine("Output IGST,${gstr.outputIgst}")
            appendLine("Total Output GST,${gstr.totalOutputTax}")
            appendLine("Purchase ITC Claimable,${gstr.totalItc}")
            appendLine("Net GST Payable,${gstr.netTaxPayable}")
            appendLine("ITC Carry Forward,${gstr.creditCarryForward}")
            appendLine()
            appendLine("GSTR-1 OUTWARD REGISTER")
            appendLine("Date,Doc No,Type,Party,GSTIN,Taxable,CGST,SGST,IGST,Grand Total,Status")
            periodDocs.forEach { d ->
                appendLine("${q(d.issueDate)},${q(d.docNumber)},${q(d.docType.shortLabel)},${q(d.partyName)},${q(d.partyGstin)},${round2(d.taxableTotal)},${round2(d.cgstTotal)},${round2(d.sgstTotal)},${round2(d.igstTotal)},${round2(d.grandTotal)},${q(d.status.name)}")
            }
            appendLine()
            appendLine("STATUTORY PAYROLL SUMMARY")
            appendLine("Head,Total Amount (INR)")
            appendLine("EPF (Emp + Er),$pfTotal")
            appendLine("ESIC (Emp + Er),$esiTotal")
            appendLine("PTRC,$ptTotal")
            appendLine("MLWF (Emp + Er),$mlwfTotal")
            appendLine("Grand Statutory Liability,${round2(pfTotal + esiTotal + ptTotal + mlwfTotal)}")
        }
    }

    /** Evaluates PO / Contract utilization % and days to expiry from firm-scoped invoices & RA bills. */
    fun computePoUtilization(
        po: ClientContractPo,
        docs: List<GstDocument>,
        raBills: List<ClientRaBill>,
        todayIso: String
    ): PoUtilizationStatus {
        val normPo = po.poNumber.trim().lowercase(Locale.US)
        val normClient = po.clientName.trim().lowercase(Locale.US)
        val docSum = docs.filter { d ->
            d.firmId == po.firmId && d.status != GstDocStatus.DRAFT && d.status != GstDocStatus.CANCELLED &&
                d.docType.tracksPayment &&
                ((normPo.isNotBlank() && d.poNumber.trim().lowercase(Locale.US) == normPo) ||
                    (po.partyId.isNotBlank() && d.partyId == po.partyId) ||
                    (normClient.isNotBlank() && d.partyName.trim().lowercase(Locale.US) == normClient))
        }.sumOf { it.grandTotal }
        val raSum = raBills.filter { b ->
            b.firmId == po.firmId && normClient.isNotBlank() &&
                b.siteLocation.trim().lowercase(Locale.US) == normClient
        }.sumOf { it.grossWorkValue + it.serviceChargeAmount + it.gstAmount }
        val consumed = round2(max(docSum, raSum))
        val pct = if (po.contractValue > 0.0) round2((consumed / po.contractValue) * 100.0) else 0.0
        val daysLeft = if (po.endDate.isNotBlank()) GstTaxEngine.exactDaysBetween(todayIso, po.endDate) else 999L
        val level = when {
            daysLeft < 0L -> "EXPIRED"
            daysLeft <= 7L || pct >= 100.0 -> "CRITICAL"
            daysLeft <= 30L || pct >= 85.0 -> "WARN"
            else -> "OK"
        }
        return PoUtilizationStatus(po, consumed, pct, daysLeft, level)
    }

    /** Service firms billing cycle window: 24th of previous month through 23rd of [monthKey]. */
    fun computeBillingCycleWindow(
        monthKey: String,
        startDay: Int = 24,
        endDay: Int = 23
    ): BillingCycleWindow {
        val parts = monthKey.trim().split("-")
        val y = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 12
        val prevY = if (m == 1) y - 1 else y
        val prevM = if (m == 1) 12 else m - 1
        val months = listOf("", "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        val safeStart = startDay.coerceIn(1, 28)
        val safeEnd = endDay.coerceIn(1, 28)
        val startIso = String.format(Locale.US, "%04d-%02d-%02d", prevY, prevM, safeStart)
        val endIso = String.format(Locale.US, "%04d-%02d-%02d", y, m, safeEnd)
        val label = "$safeStart ${months.getOrElse(prevM) { "" }} – $safeEnd ${months.getOrElse(m) { "" }}"
        return BillingCycleWindow(monthKey.trim().take(7), startIso, endIso, label)
    }

    /**
     * Owner monthly workflow & statutory calendar (TDS deposit intentionally removed — auto-deducted by clients).
     * Aligned to Service firms' 24th–23rd billing cycle, client payment before 5th, salary payout on 7th,
     * and PF/ESIC consultant + CA GSTR-1 handoff reminders on the 1st and 3rd.
     */
    fun buildMonthlyOwnerCalendar(
        monthKey: String,
        completedKeys: Set<String>,
        todayIso: String
    ): List<OwnerCalendarItem> {
        val parts = monthKey.trim().split("-")
        val y = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 12
        val dueYear = if (m == 12) y + 1 else y
        val dueMonth = if (m == 12) 1 else m + 1
        data class CalDef(val key: String, val title: String, val year: Int, val month: Int, val day: Int, val route: String)
        val items = listOf(
            CalDef("cycle_close_23", "Close 24th–23rd cycle & draft bills", y, m, 23, "billing_hub"),
            CalDef("sal_prep_1", "Salary sheet · Send to PF/ESIC & CA (GSTR-1)", dueYear, dueMonth, 1, "payroll_hub"),
            CalDef("consultant_ca_3", "Final reminder: PF/ESIC & CA GSTR-1 handoff", dueYear, dueMonth, 3, "payroll_hub"),
            CalDef("client_pay_5", "Confirm client payment received (before 5th)", dueYear, dueMonth, 5, "billing_hub"),
            CalDef("salary_pay_7", "Disburse employee salaries (7th payout)", dueYear, dueMonth, 7, "payroll_hub"),
            CalDef("gstr1_11", "GSTR-1 Outward Return", dueYear, dueMonth, 11, "billing_hub"),
            CalDef("epf_15", "EPF Monthly ECR & Challan", dueYear, dueMonth, 15, "compliance_hub"),
            CalDef("esi_15", "ESIC Monthly Contribution", dueYear, dueMonth, 15, "compliance_hub"),
            CalDef("gstr3b_20", "GSTR-3B & ITC Filing", dueYear, dueMonth, 20, "billing_hub")
        )
        return items.map { d ->
            val dueIso = String.format(Locale.US, "%04d-%02d-%02d", d.year, d.month, d.day)
            val daysLeft = GstTaxEngine.exactDaysBetween(todayIso, dueIso)
            val status = when {
                d.key in completedKeys -> "DONE"
                daysLeft < 0L -> "OVERDUE"
                daysLeft <= 3L -> "DUE_SOON"
                else -> "UPCOMING"
            }
            OwnerCalendarItem(d.key, d.title, dueIso, d.day, daysLeft, status, d.route)
        }
    }

    /**
     * Pure idempotent auto-population: extracts missing Parties and Services/Items from existing
     * invoices per firm so Parties and Services tabs stay populated without duplicates or cross-firm leakage.
     */
    fun reconcilePartiesAndItemsFromDocs(
        docs: List<GstDocument>,
        existingParties: List<GstParty>,
        existingItems: List<GstItem>,
        settingsByFirm: Map<String, GstFirmSettings>,
        nowMs: Long = System.currentTimeMillis(),
        targetFirmId: String = ""
    ): DocBackfillResult {
        val partyKeys = existingParties
            .map { "${it.firmId}|${it.name.trim().lowercase(Locale.US)}" }
            .toMutableSet()
        val itemKeys = existingItems
            .map { "${it.firmId}|${it.name.trim().lowercase(Locale.US)}" }
            .toMutableSet()
        val addedParties = mutableListOf<GstParty>()
        val addedItems = mutableListOf<GstItem>()

        docs.filter { d ->
            d.firmId.isNotBlank() &&
                (targetFirmId.isBlank() || d.firmId == targetFirmId) &&
                d.status != GstDocStatus.CANCELLED
        }.sortedByDescending { it.updatedAtMs }.forEach { d ->
            val isTrader = settingsByFirm[d.firmId]?.isTrader == true
            val pName = d.partyName.trim()
            if (pName.isNotEmpty()) {
                val pKey = "${d.firmId}|${pName.lowercase(Locale.US)}"
                if (partyKeys.add(pKey)) {
                    val inferredState = GstTaxEngine.inferStateCodeFromGstin(
                        d.partyGstin,
                        d.placeOfSupplyCode.ifBlank { d.firmStateCode.ifBlank { "27" } }
                    )
                    val partyId = d.partyId.ifBlank { "pty_auto_${UUID.randomUUID().toString().take(8)}" }
                    addedParties.add(
                        GstParty(
                            id = partyId,
                            firmId = d.firmId,
                            type = GstPartyType.CUSTOMER,
                            name = pName,
                            gstin = d.partyGstin.trim().uppercase(Locale.US),
                            stateCode = inferredState,
                            phone = d.partyPhone.trim(),
                            email = d.partyEmail.trim(),
                            address = d.partyAddress.trim(),
                            shippingAddress = d.shippingAddress.trim(),
                            creditDays = 30,
                            updatedAtMs = nowMs
                        )
                    )
                }
            }

            d.lines.forEach { l ->
                val lName = l.name.trim()
                if (lName.isEmpty() || l.isDeliveryCharge) return@forEach
                val iKey = "${d.firmId}|${lName.lowercase(Locale.US)}"
                if (itemKeys.add(iKey)) {
                    val resolvedType = if (!isTrader) GstItemType.SERVICE else l.itemType
                    val itemId = l.itemId.ifBlank { "itm_auto_${UUID.randomUUID().toString().take(8)}" }
                    addedItems.add(
                        GstItem(
                            id = itemId,
                            firmId = d.firmId,
                            type = resolvedType,
                            name = lName,
                            hsnSac = l.hsnSac.trim().ifBlank { if (resolvedType == GstItemType.SERVICE) "998519" else "" },
                            unit = l.unit.trim().ifBlank { if (resolvedType == GstItemType.SERVICE) "Service" else "Nos" },
                            salePrice = round2(l.rate),
                            gstRate = round2(l.gstRate),
                            description = l.description.trim(),
                            updatedAtMs = nowMs
                        )
                    )
                }
            }
        }

        return DocBackfillResult(
            newParties = addedParties,
            newItems = addedItems,
            mergedParties = existingParties + addedParties,
            mergedItems = existingItems + addedItems
        )
    }

    /** Computes the next due date (YYYY-MM-DD) for a repeating BusinessTask. */
    fun computeNextTaskDueDate(currentDueIso: String, repeatMode: String): String {
        val parts = currentDueIso.trim().split("-")
        val y = parts.getOrNull(0)?.toIntOrNull() ?: return currentDueIso
        val m = parts.getOrNull(1)?.toIntOrNull() ?: return currentDueIso
        val d = parts.getOrNull(2)?.toIntOrNull() ?: return currentDueIso
        return when (repeatMode.uppercase(Locale.US)) {
            "DAILY" -> addDaysIsoPure(y, m, d, 1)
            "WEEKLY" -> addDaysIsoPure(y, m, d, 7)
            "MONTHLY_DAY" -> {
                val nextY = if (m == 12) y + 1 else y
                val nextM = if (m == 12) 1 else m + 1
                val maxD = daysInMonth(nextY, nextM)
                String.format(Locale.US, "%04d-%02d-%02d", nextY, nextM, d.coerceAtMost(maxD))
            }
            else -> currentDueIso
        }
    }

    private fun daysInMonth(year: Int, month: Int): Int = when (month) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if ((year % 4 == 0 && year % 100 != 0) || year % 400 == 0) 29 else 28
        else -> 30
    }

    private fun addDaysIsoPure(year: Int, month: Int, day: Int, add: Int): String {
        var y = year; var m = month; var d = day + add
        while (d > daysInMonth(y, m)) {
            d -= daysInMonth(y, m)
            m++; if (m > 12) { m = 1; y++ }
        }
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }

    /** Guardrail: detects duplicate invoice number within the same firm. */
    fun findDuplicateDocNumber(
        existingDocs: List<GstDocument>,
        firmId: String,
        docNumber: String,
        excludeDocId: String = ""
    ): Boolean {
        val clean = docNumber.trim().lowercase(Locale.US)
        if (clean.isBlank()) return false
        return existingDocs.any {
            it.firmId == firmId && it.id != excludeDocId &&
                it.status != GstDocStatus.CANCELLED &&
                it.docNumber.trim().lowercase(Locale.US) == clean
        }
    }

    /** Guardrail: warns if client GSTIN state prefix disagrees with Place of Supply state code. */
    fun checkGstinPosMismatch(partyGstin: String, placeOfSupplyCode: String): String? {
        val g = partyGstin.trim().uppercase(Locale.US)
        val pos = placeOfSupplyCode.trim().padStart(2, '0')
        if (g.length < 2 || !g[0].isDigit() || !g[1].isDigit()) return null
        val gState = g.take(2)
        return if (gState != pos) {
            "GSTIN starts with state $gState, but Place of Supply is $pos."
        } else null
    }

    /** Bank vs Cash split across firm payments for instant liquid cash clarity. */
    fun computeBankCashSplit(payments: List<GstPayment>, firmId: String = ""): BankCashSplit {
        var bIn = 0.0; var cIn = 0.0; var bOut = 0.0; var cOut = 0.0
        payments.filter { firmId.isBlank() || it.firmId == firmId }.forEach { p ->
            val isCash = p.mode == com.example.data.model.GstPaymentMode.CASH
            if (p.direction == GstPaymentDirection.RECEIPT_IN) {
                if (isCash) cIn += p.amount else bIn += p.amount
            } else {
                if (isCash) cOut += p.amount else bOut += p.amount
            }
        }
        return BankCashSplit(
            bankIn = round2(bIn),
            cashIn = round2(cIn),
            bankOut = round2(bOut),
            cashOut = round2(cOut),
            netBank = round2(bIn - bOut),
            netCash = round2(cIn - cOut)
        )
    }

    /** Flags missing statutory/KYC documents on active workers (UAN/ESI/Bank). */
    fun findWorkerComplianceGaps(employees: List<Employee>, firmId: String = ""): List<WorkerDocExpiryAlert> {
        val gaps = mutableListOf<WorkerDocExpiryAlert>()
        employees.filter {
            !it.employmentStatus.equals("INACTIVE", ignoreCase = true) &&
                (firmId.isBlank() || it.firmId == firmId)
        }.forEach { e ->
            if (e.pfApplicable && e.uanNumber.isBlank()) {
                gaps.add(WorkerDocExpiryAlert(e.id, e.fullName, "Missing UAN (PF enabled)", "WARNING"))
            }
            if (e.esicApplicable && e.esiNumber.isBlank()) {
                gaps.add(WorkerDocExpiryAlert(e.id, e.fullName, "Missing ESIC IP #", "WARNING"))
            }
            if (e.bankAccountNumber.isBlank() || e.ifscCode.isBlank()) {
                gaps.add(WorkerDocExpiryAlert(e.id, e.fullName, "Incomplete Bank / IFSC", "CRITICAL"))
            }
        }
        return gaps
    }
}
