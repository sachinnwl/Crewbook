package com.example.util

import com.example.data.model.BusinessProfile
import com.example.data.model.ClientRaBill
import com.example.data.model.GstDocStatus
import com.example.data.model.GstDocType
import com.example.data.model.GstDocument
import com.example.data.model.GstFirmSettings
import com.example.data.model.GstItem
import com.example.data.model.GstItemType
import com.example.data.model.GstLineItem
import com.example.data.model.GstParty
import com.example.data.model.PayrollFormatters
import java.net.URLEncoder
import java.util.Calendar
import java.util.Locale

data class AgingBuckets4(
    val bucket0To30: Double = 0.0,
    val bucket31To60: Double = 0.0,
    val bucket61To90: Double = 0.0,
    val bucket90Plus: Double = 0.0
) {
    val total: Double
        get() = GstTaxEngine.round2(bucket0To30 + bucket31To60 + bucket61To90 + bucket90Plus)
}

data class OverdueInvoiceRow(
    val doc: GstDocument,
    val overdueDays: Long,
    val balanceDue: Double,
    val bucketKey: String // "0_30" | "31_60" | "61_90" | "90_plus"
)

data class ItemMarginInfo(
    val unitMargin: Double,
    val marginPct: Double,
    val isNegative: Boolean,
    val hasCost: Boolean
)

data class CatalogMarginSummary(
    val goodsCount: Int = 0,
    val pricedCount: Int = 0,
    val avgMarginPct: Double = 0.0,
    val totalCostValue: Double = 0.0,
    val totalRetailValue: Double = 0.0,
    val totalPotentialProfit: Double = 0.0,
    val lowStockCount: Int = 0,
    val negativeMarginCount: Int = 0
)

/**
 * CrewBook v5.4 pure business logic:
 * - Salary Sheet / RA Bill -> GST Tax Invoice bridge (SAC 998519)
 * - Monthly Repeat / Clone Invoice (term-preserving due date + month-name bump)
 * - 4-bucket Aging (0–30, 31–60, 61–90, 90+)
 * - WhatsApp + UPI overdue payment reminders
 * - Trader Item Margin & Low-Stock summary
 * - Smart empty-module visibility helper
 *
 * Mirrors `web/js/v54-bridges.js` 1:1. Zero Android framework or org.json dependency.
 */
object GstBridgeAndAging {

    const val MANPOWER_SAC = "998519"

    private val FULL_MONTHS = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )
    private val SHORT_MONTHS = listOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )

    private val MONTH_YEAR_REGEX = Regex(
        """\b(January|February|March|April|May|June|July|August|September|October|November|December|Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)([\s\-/]+)([12]\d{3})\b""",
        RegexOption.IGNORE_CASE
    )

    /** Advances month-year mentions (e.g. "December 2026" -> "January 2027") preserving case & separator. */
    fun bumpMonthInText(text: String, stepMonths: Int = 1): String {
        if (text.isBlank() || stepMonths == 0) return text
        return MONTH_YEAR_REGEX.replace(text) { m ->
            val rawMonth = m.groupValues[1]
            val sep = m.groupValues[2]
            val year = m.groupValues[3].toIntOrNull() ?: return@replace m.value
            val lower = rawMonth.lowercase(Locale.US)
            val fullIdx = FULL_MONTHS.indexOfFirst { it.lowercase(Locale.US) == lower }
            val shortIdx = if (fullIdx < 0) {
                SHORT_MONTHS.indexOfFirst { it.lowercase(Locale.US) == lower || (lower == "sept" && it == "Sep") }
            } else -1
            val idx = if (fullIdx >= 0) fullIdx else shortIdx
            if (idx < 0) return@replace m.value

            val total = year * 12 + idx + stepMonths
            val nextYear = Math.floorDiv(total, 12)
            val nextMonthIdx = ((total % 12) + 12) % 12
            val baseName = if (fullIdx >= 0) FULL_MONTHS[nextMonthIdx] else SHORT_MONTHS[nextMonthIdx]
            val styled = when {
                rawMonth == rawMonth.uppercase(Locale.US) -> baseName.uppercase(Locale.US)
                rawMonth == rawMonth.lowercase(Locale.US) -> baseName.lowercase(Locale.US)
                else -> baseName
            }
            "$styled$sep$nextYear"
        }
    }

    /** Adds signed calendar days to an ISO date string (yyyy-MM-dd). */
    fun addDaysIso(isoDate: String, days: Int): String {
        val parts = isoDate.trim().take(10).split("-")
        val y = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 1
        val d = parts.getOrNull(2)?.toIntOrNull() ?: 1
        val cal = Calendar.getInstance(Locale.US).apply {
            clear()
            set(y, (m - 1).coerceIn(0, 11), d.coerceIn(1, 31), 0, 0, 0)
            add(Calendar.DAY_OF_MONTH, days)
        }
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    /**
     * Clones an existing invoice for next month's billing cycle:
     * - Clears document number so the next sequential number is assigned on save
     * - Sets issue date to [todayIso] and preserves original payment term days
     * - Advances Month-Year labels in work summary and line descriptions
     */
    fun cloneInvoiceForNextCycle(
        src: GstDocument,
        todayIso: String,
        fallbackDueDays: Int = 30
    ): GstDocument {
        val rawTerm = if (src.issueDate.isNotBlank() && src.dueDate.isNotBlank()) {
            GstTaxEngine.exactDaysBetween(src.issueDate, src.dueDate).toInt()
        } else fallbackDueDays
        val termDays = if (rawTerm in 1..180) rawTerm else fallbackDueDays
        val dueIso = addDaysIso(todayIso, termDays)

        val bumpedWork = bumpMonthInText(src.workDetails, 1)
        val bumpedLines = src.lines.map { l ->
            l.copy(
                name = bumpMonthInText(l.name, 1),
                description = bumpMonthInText(l.description, 1)
            )
        }
        return GstTaxEngine.duplicateAsDraft(
            doc = src.copy(
                workDetails = bumpedWork,
                lines = bumpedLines,
                notes = bumpMonthInText(src.notes, 1)
            ),
            newDocId = "",
            todayIso = todayIso,
            dueIso = dueIso
        )
    }

    /** Builds a pre-filled Tax Invoice draft from a Client RA Bill (SAC 998519). */
    fun buildTaxInvoiceFromRaBill(
        bill: ClientRaBill,
        firm: BusinessProfile?,
        firmSettings: GstFirmSettings,
        parties: List<GstParty>,
        todayIso: String,
        dueDays: Int = 30
    ): GstDocument {
        val firmId = bill.firmId.ifBlank { firm?.id.orEmpty() }
        val clientLabel = bill.siteLocation.ifBlank { "Contract Site" }
        val matchedParty = parties.firstOrNull { p ->
            (p.firmId.isBlank() || p.firmId == firmId) &&
                p.name.trim().equals(clientLabel.trim(), ignoreCase = true)
        }
        val firmState = GstTaxEngine.inferStateCodeFromGstin(firm?.gstNumber.orEmpty(), firmSettings.stateCode)
        val posState = matchedParty?.stateCode?.ifBlank { firmState } ?: firmState
        val monthLabel = PayrollFormatters.monthLabelFromKey(bill.monthYear).ifBlank { bill.monthYear }
        val baseTotal = GstTaxEngine.round2((bill.grossWorkValue + bill.serviceChargeAmount).coerceAtLeast(0.0))
        val gstPct = if (baseTotal > 0.0 && bill.gstAmount > 0.0) {
            GstTaxEngine.round2((bill.gstAmount / baseTotal) * 100.0)
        } else 18.0
        val desc = buildString {
            append("RA Bill ${bill.billNumber.ifBlank { "" }}".trim())
            if (bill.siteLocation.isNotBlank()) append(" · Site: ${bill.siteLocation}")
            if (monthLabel.isNotBlank()) append(" ($monthLabel)")
            if (bill.serviceChargeAmount > 0.0) append(" · Incl. service charge ₹${GstTaxEngine.round2(bill.serviceChargeAmount)}")
        }
        val line = GstLineItem(
            name = "MANPOWER SUPPLY CHARGES — ${clientLabel.uppercase(Locale.US)}",
            description = desc,
            hsnSac = MANPOWER_SAC,
            quantity = 1.0,
            unit = "Month",
            rate = baseTotal,
            gstRate = gstPct.coerceIn(0.0, 28.0)
        )
        return GstTaxEngine.computeDocumentTotals(
            GstDocument(
                docType = GstDocType.TAX_INVOICE,
                firmId = firmId,
                firmName = firm?.companyName.orEmpty(),
                firmGstin = firm?.gstNumber.orEmpty(),
                firmStateCode = firmState,
                partyId = matchedParty?.id.orEmpty(),
                partyName = matchedParty?.name ?: clientLabel,
                partyGstin = matchedParty?.gstin.orEmpty(),
                partyPhone = matchedParty?.phone.orEmpty(),
                partyEmail = matchedParty?.email.orEmpty(),
                partyAddress = matchedParty?.address.orEmpty(),
                placeOfSupplyCode = posState,
                issueDate = todayIso,
                dueDate = bill.dueDate.ifBlank { addDaysIso(todayIso, dueDays) },
                workDetails = "Manpower Supply — $clientLabel ($monthLabel)",
                siteLocation = bill.siteLocation,
                lines = listOf(line),
                notes = "Ref: RA Bill ${bill.billNumber} · ${bill.monthYear}",
                customTerms = firmSettings.terms,
                status = GstDocStatus.DRAFT
            )
        )
    }

    /** Builds a pre-filled Tax Invoice draft directly from a Salary Sheet summary (SAC 998519). */
    fun buildTaxInvoiceFromSalarySheet(
        firm: BusinessProfile?,
        firmSettings: GstFirmSettings,
        site: String,
        monthKey: String,
        workerCount: Int,
        totalMandays: Double,
        wagesTotal: Double,
        statutoryTotal: Double = 0.0,
        serviceChargePct: Double = 0.0,
        gstRatePct: Double = 18.0,
        clientParty: GstParty? = null,
        todayIso: String,
        isCompliance: Boolean = true,
        dueDays: Int = 30
    ): GstDocument {
        val firmState = GstTaxEngine.inferStateCodeFromGstin(firm?.gstNumber.orEmpty(), firmSettings.stateCode)
        val posState = clientParty?.stateCode?.ifBlank { firmState } ?: firmState
        val monthLabel = PayrollFormatters.monthLabelFromKey(monthKey).ifBlank { monthKey }
        val baseTotal = GstTaxEngine.round2((wagesTotal + statutoryTotal).coerceAtLeast(0.0))
        val siteClean = site.ifBlank { "All Sites" }
        val mdText = if (totalMandays > 0.0) "${GstTaxEngine.round2(totalMandays)} mandays" else ""
        val summaryParts = listOfNotNull(
            "$workerCount workers".takeIf { workerCount > 0 },
            mdText.takeIf { it.isNotBlank() },
            if (isCompliance) "Compliance sheet attached" else "Actual wage summary attached"
        ).joinToString(" · ")

        val lines = mutableListOf(
            GstLineItem(
                name = "MANPOWER SUPPLY FOR ${siteClean.uppercase(Locale.US)} — ${monthLabel.uppercase(Locale.US)}",
                description = summaryParts,
                hsnSac = MANPOWER_SAC,
                quantity = 1.0,
                unit = "Month",
                rate = baseTotal,
                gstRate = gstRatePct.coerceIn(0.0, 28.0)
            )
        )
        if (serviceChargePct > 0.0 && baseTotal > 0.0) {
            val scAmt = GstTaxEngine.round2(baseTotal * (serviceChargePct / 100.0))
            lines.add(
                GstLineItem(
                    name = "CONTRACTOR SERVICE CHARGES (${serviceChargePct.toString().removeSuffix(".0")}%)",
                    description = "On manpower billing base of ₹$baseTotal",
                    hsnSac = MANPOWER_SAC,
                    quantity = 1.0,
                    unit = "Lot",
                    rate = scAmt,
                    gstRate = gstRatePct.coerceIn(0.0, 28.0)
                )
            )
        }
        return GstTaxEngine.computeDocumentTotals(
            GstDocument(
                docType = GstDocType.TAX_INVOICE,
                firmId = firm?.id.orEmpty(),
                firmName = firm?.companyName.orEmpty(),
                firmGstin = firm?.gstNumber.orEmpty(),
                firmStateCode = firmState,
                partyId = clientParty?.id.orEmpty(),
                partyName = clientParty?.name ?: siteClean,
                partyGstin = clientParty?.gstin.orEmpty(),
                partyPhone = clientParty?.phone.orEmpty(),
                partyEmail = clientParty?.email.orEmpty(),
                partyAddress = clientParty?.address.orEmpty(),
                placeOfSupplyCode = posState,
                issueDate = todayIso,
                dueDate = addDaysIso(todayIso, dueDays),
                workDetails = "Manpower Supply — $siteClean ($monthLabel)",
                siteLocation = siteClean,
                lines = lines,
                notes = "Bill summary, attendance sheet & payroll register attached ($monthLabel).",
                customTerms = firmSettings.terms,
                status = GstDocStatus.DRAFT
            )
        )
    }

    /** Computes standard 4-bucket receivable aging: 0–30, 31–60, 61–90, and 90+ days. */
    fun compute4BucketAging(docs: List<GstDocument>, todayIso: String): AgingBuckets4 {
        var b0 = 0.0
        var b31 = 0.0
        var b61 = 0.0
        var b90 = 0.0
        docs.forEach { d ->
            if (d.status == GstDocStatus.DRAFT || d.status == GstDocStatus.CANCELLED) return@forEach
            if (!d.docType.tracksPayment || d.docType == GstDocType.CREDIT_NOTE) return@forEach
            val due = d.balanceDue
            if (due <= 0.5) return@forEach
            val age = GstTaxEngine.exactDaysBetween(d.dueDate.ifBlank { d.issueDate }, todayIso).coerceAtLeast(0L)
            when {
                age <= 30L -> b0 += due
                age <= 60L -> b31 += due
                age <= 90L -> b61 += due
                else -> b90 += due
            }
        }
        return AgingBuckets4(
            bucket0To30 = GstTaxEngine.round2(b0),
            bucket31To60 = GstTaxEngine.round2(b31),
            bucket61To90 = GstTaxEngine.round2(b61),
            bucket90Plus = GstTaxEngine.round2(b90)
        )
    }

    fun bucketKeyForDays(daysPastDue: Long): String = when {
        daysPastDue <= 30L -> "0_30"
        daysPastDue <= 60L -> "31_60"
        daysPastDue <= 90L -> "61_90"
        else -> "90_plus"
    }

    /** Lists unpaid overdue invoices sorted by most overdue first. */
    fun overdueDocsWithDays(docs: List<GstDocument>, todayIso: String): List<OverdueInvoiceRow> =
        docs.mapNotNull { d ->
            if (d.status == GstDocStatus.DRAFT || d.status == GstDocStatus.CANCELLED) return@mapNotNull null
            if (!d.docType.tracksPayment || d.docType == GstDocType.CREDIT_NOTE) return@mapNotNull null
            val bal = d.balanceDue
            if (bal <= 0.5) return@mapNotNull null
            val refDate = d.dueDate.ifBlank { d.issueDate }
            if (refDate.isBlank()) return@mapNotNull null
            val overdueDays = GstTaxEngine.exactDaysBetween(refDate, todayIso)
            if (overdueDays <= 0L) return@mapNotNull null
            OverdueInvoiceRow(
                doc = d,
                overdueDays = overdueDays,
                balanceDue = GstTaxEngine.round2(bal),
                bucketKey = bucketKeyForDays(overdueDays)
            )
        }.sortedWith(compareByDescending<OverdueInvoiceRow> { it.overdueDays }.thenByDescending { it.balanceDue })

    /** Formats a polite WhatsApp overdue payment reminder including UPI ID + clickable pay link. */
    fun buildWhatsAppOverdueMessage(
        doc: GstDocument,
        firmName: String,
        upiId: String,
        todayIso: String
    ): String {
        val refDate = doc.dueDate.ifBlank { doc.issueDate }
        val overdueDays = GstTaxEngine.exactDaysBetween(refDate, todayIso).coerceAtLeast(0L)
        val amt = PayrollFormatters.formatInr(doc.balanceDue, showDecimals = true)
        val upiClean = upiId.trim()
        val upiLink = if (upiClean.contains("@")) {
            GstTaxEngine.buildUpiPaymentUri(upiClean, firmName, doc.balanceDue, doc.docNumber)
        } else ""
        return buildString {
            appendLine("Hello ${doc.partyName.ifBlank { "Sir/Madam" }},")
            appendLine()
            if (overdueDays > 0L) {
                appendLine("Friendly payment reminder from *$firmName*: Invoice *${doc.docNumber.ifBlank { doc.docType.shortLabel }}* for *$amt* is overdue by *$overdueDays day${if (overdueDays == 1L) "" else "s"}* (Due: ${GstTaxEngine.formatDisplayDate(refDate)}).")
            } else {
                appendLine("Friendly payment reminder from *$firmName*: Invoice *${doc.docNumber.ifBlank { doc.docType.shortLabel }}* has a pending balance of *$amt*.")
            }
            if (upiClean.contains("@")) {
                appendLine()
                appendLine("Pay via UPI: *$upiClean*")
                if (upiLink.isNotBlank()) appendLine(upiLink)
            }
            appendLine()
            append("Please share payment confirmation once done. Thank you!")
        }.trim()
    }

    /** Formats a polite party-level WhatsApp balance reminder with optional UPI link. */
    fun buildPartyWhatsAppReminderMessage(
        partyName: String,
        balanceDue: Double,
        firmName: String,
        upiId: String,
        overdueDays: Long = 0L
    ): String {
        val amt = PayrollFormatters.formatInr(balanceDue.coerceAtLeast(0.0), showDecimals = true)
        val upiClean = upiId.trim()
        val upiLink = if (upiClean.contains("@")) {
            GstTaxEngine.buildUpiPaymentUri(upiClean, firmName, balanceDue, "Balance")
        } else ""
        return buildString {
            appendLine("Hello ${partyName.ifBlank { "Sir/Madam" }},")
            appendLine()
            val overdueNote = if (overdueDays > 0L) " (oldest overdue: $overdueDays days)" else ""
            appendLine("Friendly payment reminder from *$firmName*: your total outstanding balance is *$amt*$overdueNote.")
            if (upiClean.contains("@")) {
                appendLine()
                appendLine("Pay via UPI: *$upiClean*")
                if (upiLink.isNotBlank()) appendLine(upiLink)
            }
            appendLine()
            append("Please share payment confirmation once settled. Thank you!")
        }.trim()
    }

    fun buildWhatsAppDeepLink(phone: String, message: String): String {
        val digits = phone.filter { it.isDigit() }
        val encoded = URLEncoder.encode(message, "UTF-8")
        return when {
            digits.length == 10 -> "https://wa.me/91$digits?text=$encoded"
            digits.length >= 11 -> "https://wa.me/$digits?text=$encoded"
            else -> "https://wa.me/?text=$encoded"
        }
    }

    /** Unit margin ₹ & % for Trader items (sale vs. purchase price). */
    fun computeItemMargin(item: GstItem): ItemMarginInfo {
        if (item.purchasePrice <= 0.0 || item.salePrice <= 0.0) {
            return ItemMarginInfo(0.0, 0.0, isNegative = false, hasCost = false)
        }
        val margin = GstTaxEngine.round2(item.salePrice - item.purchasePrice)
        val pct = GstTaxEngine.round2((margin / item.salePrice) * 100.0)
        return ItemMarginInfo(
            unitMargin = margin,
            marginPct = pct,
            isNegative = margin < -0.009,
            hasCost = true
        )
    }

    /** Compact catalog-level margin and low-stock summary for Trader firms. */
    fun computeCatalogMarginSummary(items: List<GstItem>): CatalogMarginSummary {
        var goodsCount = 0
        var pricedCount = 0
        var pctSum = 0.0
        var totalCost = 0.0
        var totalRetail = 0.0
        var lowCount = 0
        var negCount = 0

        items.forEach { it ->
            if (it.type != GstItemType.GOODS) return@forEach
            goodsCount++
            val qty = it.currentStock.coerceAtLeast(0.0)
            val costUnit = if (it.purchasePrice > 0.0) it.purchasePrice else it.salePrice
            totalCost += qty * costUnit
            totalRetail += qty * it.salePrice.coerceAtLeast(0.0)
            if (it.isLowStock) lowCount++
            val m = computeItemMargin(it)
            if (m.hasCost) {
                pricedCount++
                pctSum += m.marginPct
                if (m.isNegative) negCount++
            }
        }
        val costR = GstTaxEngine.round2(totalCost)
        val retailR = GstTaxEngine.round2(totalRetail)
        return CatalogMarginSummary(
            goodsCount = goodsCount,
            pricedCount = pricedCount,
            avgMarginPct = if (pricedCount > 0) GstTaxEngine.round2(pctSum / pricedCount) else 0.0,
            totalCostValue = costR,
            totalRetailValue = retailR,
            totalPotentialProfit = GstTaxEngine.round2(retailR - costR),
            lowStockCount = lowCount,
            negativeMarginCount = negCount
        )
    }

    /** Smart empty-module hiding: show optional HR/Safety tab when it has records or is activated. */
    fun shouldShowOptionalModule(recordCount: Int, explicitlyEnabled: Boolean): Boolean =
        recordCount > 0 || explicitlyEnabled
}
