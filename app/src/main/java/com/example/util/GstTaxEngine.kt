package com.example.util

import com.example.data.model.GstDocStatus
import com.example.data.model.GstDocType
import com.example.data.model.GstDocument
import com.example.data.model.GstFirmSettings
import com.example.data.model.GstHsnSummaryRow
import com.example.data.model.GstItem
import com.example.data.model.GstItemType
import com.example.data.model.GstLineItem
import com.example.data.model.GstMonthlySummary
import com.example.data.model.GstParty
import com.example.data.model.GstPartyType
import com.example.data.model.GstPayment
import com.example.data.model.GstPaymentDirection
import com.example.data.model.GstPaymentMode
import com.example.data.model.GstSettings
import com.example.data.model.GstStockMoveType
import com.example.data.model.GstStockMovement
import com.example.data.model.PartyLedgerEntry
import com.example.data.model.PartyLedgerSummary
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

/**
 * Pure deterministic GST tax, Indian numbering, stock ledger, and JSON sync engine.
 * Zero Android framework dependency so JVM unit tests execute instantaneously.
 */
object GstTaxEngine {

    const val DOC_ID_SETTINGS = "cb_gst_settings"
    const val DOC_ID_PARTIES = "cb_gst_parties"
    const val DOC_ID_ITEMS = "cb_gst_items"
    const val DOC_ID_PAYMENTS = "cb_gst_payments"
    const val DOC_ID_STOCK_LOG = "cb_gst_stock_log"
    const val DOC_PREFIX_DOCS = "cb_gst_docs_"
    const val GST_INTERNAL_PREFIX = "cb_gst_"

    fun isGstInternalDocId(docId: String): Boolean = docId.startsWith(GST_INTERNAL_PREFIX)

    fun round2(value: Double): Double {
        if (!value.isFinite()) return 0.0
        return (value * 100.0).roundToLong() / 100.0
    }

    /** Indian Financial Year key (April-March), e.g. 2026-12-29 -> "2026-27". */
    fun financialYearKey(isoDate: String): String {
        val parts = isoDate.trim().take(10).split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val month = parts.getOrNull(1)?.toIntOrNull() ?: 4
        val startYear = if (month >= 4) year else year - 1
        val endShort = (startYear + 1) % 100
        return String.format(Locale.US, "%04d-%02d", startYear, endShort)
    }

    private val MONTHS_SHORT = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    fun formatDisplayDate(isoDate: String): String {
        val clean = isoDate.trim().take(10)
        val p = clean.split("-")
        if (p.size != 3) return clean
        val y = p[0]
        val m = p[1].toIntOrNull() ?: return clean
        val d = p[2].toIntOrNull() ?: return clean
        if (m !in 1..12) return clean
        return String.format(Locale.US, "%02d %s %s", d, MONTHS_SHORT[m - 1], y)
    }

    fun shardDocIdForFy(fyKey: String): String {
        val clean = fyKey.trim().replace("-", "_").replace(Regex("[^0-9_]"), "")
        return "$DOC_PREFIX_DOCS${clean.ifBlank { "2026_27" }}"
    }

    fun inferStateCodeFromGstin(gstin: String, fallback: String = "27"): String {
        val trimmed = gstin.trim().uppercase(Locale.US)
        if (trimmed.length >= 2 && trimmed[0].isDigit() && trimmed[1].isDigit()) {
            return trimmed.substring(0, 2)
        }
        return fallback.trim().padStart(2, '0').take(2).ifBlank { "27" }
    }

    fun isInterState(sellerStateCode: String, placeOfSupplyCode: String): Boolean {
        val s = sellerStateCode.trim().padStart(2, '0')
        val p = placeOfSupplyCode.trim().padStart(2, '0')
        if (s.isBlank() || p.isBlank()) return false
        return s != p
    }

    data class GstinValidation(val valid: Boolean, val message: String, val stateCode: String = "")
    data class StockValuation(val totalValue: Double, val goodsCount: Int, val lowStockCount: Int)

    private val GSTIN_REGEX = Regex("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$")

    fun validateGstin(gstin: String): GstinValidation {
        val clean = gstin.trim().uppercase(Locale.US)
        if (clean.isEmpty()) return GstinValidation(true, "")
        val prefix = if (clean.length >= 2 && clean[0].isDigit() && clean[1].isDigit()) clean.take(2) else ""
        if (clean.length != 15) {
            return GstinValidation(false, "GSTIN must be 15 characters (${clean.length}/15)", prefix)
        }
        if (!GSTIN_REGEX.matches(clean)) {
            return GstinValidation(false, "Invalid GSTIN format (e.g. 27ABCDE1234F1Z5)", prefix)
        }
        val state = com.example.data.model.IndianStates.ALL.firstOrNull { it.code == prefix }
            ?: return GstinValidation(false, "Unknown state code \"$prefix\"", "")
        return GstinValidation(true, "Valid · ${state.code} - ${state.name}", state.code)
    }

    fun buildUpiPaymentUri(upiId: String, firmName: String, amount: Double, docNumber: String): String {
        val pa = upiId.trim()
        if (pa.isBlank() || !pa.contains("@")) return ""
        val pn = java.net.URLEncoder.encode(firmName.ifBlank { "CrewBook" }.take(40), "UTF-8")
        val tn = java.net.URLEncoder.encode((if (docNumber.isNotBlank()) "Inv $docNumber" else "Invoice Payment").take(40), "UTF-8")
        val am = round2(amount.coerceAtLeast(0.0))
        val amtPart = if (am > 0.0) String.format(Locale.US, "&am=%.2f", am) else ""
        return "upi://pay?pa=${java.net.URLEncoder.encode(pa, "UTF-8")}&pn=$pn$amtPart&tn=$tn&cu=INR"
    }

    /** Exact calendar days difference (toIso - fromIso) using midnight Calendar math. */
    fun exactDaysBetween(fromIso: String, toIso: String): Long {
        fun toMidnightMs(iso: String): Long? {
            val p = iso.trim().take(10).split("-")
            if (p.size != 3) return null
            val y = p[0].toIntOrNull() ?: return null
            val m = p[1].toIntOrNull() ?: return null
            val d = p[2].toIntOrNull() ?: return null
            val cal = Calendar.getInstance(Locale.US).apply {
                clear()
                set(y, (m - 1).coerceIn(0, 11), d.coerceIn(1, 31), 0, 0, 0)
            }
            return cal.timeInMillis
        }
        val f = toMidnightMs(fromIso) ?: return 0L
        val t = toMidnightMs(toIso) ?: return 0L
        return (t - f) / 86_400_000L
    }

    fun computeStockValuation(items: List<GstItem>): StockValuation {
        var total = 0.0
        var count = 0
        var low = 0
        for (it in items) {
            if (it.type != GstItemType.GOODS) continue
            count++
            val qty = it.currentStock.coerceAtLeast(0.0)
            val cost = if (it.purchasePrice > 0.0) it.purchasePrice else it.salePrice
            total += qty * cost
            if (it.isLowStock) low++
        }
        return StockValuation(round2(total), count, low)
    }

    fun duplicateAsDraft(
        doc: GstDocument,
        newDocId: String,
        todayIso: String,
        dueIso: String
    ): GstDocument = computeDocumentTotals(
        doc.copy(
            id = newDocId,
            docNumber = "",
            fyKey = financialYearKey(todayIso),
            issueDate = todayIso,
            dueDate = dueIso,
            linkedDocId = "",
            linkedDocNumber = "",
            paidAmount = 0.0,
            status = GstDocStatus.DRAFT,
            updatedAtMs = System.currentTimeMillis()
        )
    )

    fun computeLine(
        line: GstLineItem,
        docType: GstDocType,
        interState: Boolean,
        isTaxInclusive: Boolean = false
    ): GstLineItem {
        val qty = if (line.quantity.isFinite() && line.quantity >= 0.0) line.quantity else 0.0
        val rate = if (line.rate.isFinite() && line.rate >= 0.0) line.rate else 0.0
        val discPct = line.discountPct.coerceIn(0.0, 100.0)
        val gstRate = if (docType.appliesGst) line.gstRate.coerceIn(0.0, 28.0) else 0.0

        val gross = round2(qty * rate)
        val discount = round2(gross * (discPct / 100.0))
        val netEntered = round2((gross - discount).coerceAtLeast(0.0))
        val taxable = if (isTaxInclusive && docType.appliesGst && gstRate > 0.0) {
            round2(netEntered / (1.0 + gstRate / 100.0))
        } else {
            netEntered
        }

        val cgstRate: Double
        val sgstRate: Double
        val igstRate: Double
        val cgstAmt: Double
        val sgstAmt: Double
        val igstAmt: Double

        if (!docType.appliesGst || gstRate <= 0.0) {
            cgstRate = 0.0; sgstRate = 0.0; igstRate = 0.0
            cgstAmt = 0.0; sgstAmt = 0.0; igstAmt = 0.0
        } else if (interState) {
            cgstRate = 0.0; sgstRate = 0.0; igstRate = gstRate
            cgstAmt = 0.0; sgstAmt = 0.0
            igstAmt = if (isTaxInclusive) round2(netEntered - taxable) else round2(taxable * gstRate / 100.0)
        } else {
            val half = round2(gstRate / 2.0)
            cgstRate = half; sgstRate = half; igstRate = 0.0
            if (isTaxInclusive) {
                val totalTax = round2(netEntered - taxable)
                cgstAmt = round2(totalTax / 2.0)
                sgstAmt = round2(totalTax - cgstAmt)
            } else {
                cgstAmt = round2(taxable * half / 100.0)
                sgstAmt = round2(taxable * half / 100.0)
            }
            igstAmt = 0.0
        }

        val total = round2(taxable + cgstAmt + sgstAmt + igstAmt)
        return line.copy(
            quantity = qty,
            rate = rate,
            discountPct = discPct,
            gstRate = gstRate,
            grossAmount = gross,
            discountAmount = discount,
            taxableValue = taxable,
            cgstRate = cgstRate,
            cgstAmount = cgstAmt,
            sgstRate = sgstRate,
            sgstAmount = sgstAmt,
            igstRate = igstRate,
            igstAmount = igstAmt,
            lineTotal = total
        )
    }

    fun computeDocumentTotals(doc: GstDocument): GstDocument {
        val sellerState = inferStateCodeFromGstin(doc.firmGstin, doc.firmStateCode)
        val posState = doc.placeOfSupplyCode.trim().padStart(2, '0').ifBlank { sellerState }
        val interState = isInterState(sellerState, posState)
        val computedLines = doc.lines.map { computeLine(it, doc.docType, interState, doc.isTaxInclusive) }

        val subtotal = round2(computedLines.sumOf { it.grossAmount })
        val discountTotal = round2(computedLines.sumOf { it.discountAmount })
        val taxableTotal = round2(computedLines.sumOf { it.taxableValue })
        val cgstTotal = round2(computedLines.sumOf { it.cgstAmount })
        val sgstTotal = round2(computedLines.sumOf { it.sgstAmount })
        val igstTotal = round2(computedLines.sumOf { it.igstAmount })

        val rawGrand = round2(taxableTotal + cgstTotal + sgstTotal + igstTotal)
        val roundedGrand = kotlin.math.round(rawGrand)
        val roundOff = round2(roundedGrand - rawGrand)
        val fy = doc.fyKey.ifBlank { financialYearKey(doc.issueDate) }

        return doc.copy(
            fyKey = fy,
            firmStateCode = sellerState,
            placeOfSupplyCode = posState,
            isInterState = interState,
            lines = computedLines,
            subtotal = subtotal,
            discountTotal = discountTotal,
            taxableTotal = taxableTotal,
            cgstTotal = cgstTotal,
            sgstTotal = sgstTotal,
            igstTotal = igstTotal,
            roundOff = roundOff,
            grandTotal = roundedGrand,
            amountInWords = amountInWordsInr(roundedGrand)
        )
    }

    fun resolveStatus(doc: GstDocument, todayIso: String): GstDocStatus {
        if (doc.status == GstDocStatus.CONVERTED || doc.status == GstDocStatus.CANCELLED) return doc.status
        if (doc.status == GstDocStatus.DRAFT) return GstDocStatus.DRAFT
        if (doc.docType == GstDocType.QUOTATION || doc.docType == GstDocType.DELIVERY_CHALLAN || doc.docType == GstDocType.CREDIT_NOTE) {
            return doc.status
        }
        val paid = round2(doc.paidAmount)
        val total = round2(doc.grandTotal)
        return when {
            total > 0.0 && paid >= total - 0.5 -> GstDocStatus.PAID
            paid > 0.01 -> GstDocStatus.PARTIAL
            doc.dueDate.isNotBlank() && todayIso.isNotBlank() && doc.dueDate < todayIso -> GstDocStatus.OVERDUE
            else -> GstDocStatus.SENT
        }
    }

    fun nextDocNumber(
        firmSettings: GstFirmSettings,
        firmShortCode: String,
        docType: GstDocType,
        fyKey: String
    ): Pair<String, GstFirmSettings> {
        val fyCounters = firmSettings.countersByFy[fyKey]?.toMutableMap() ?: mutableMapOf()
        val nextSeq = (fyCounters[docType.name] ?: 0) + 1
        fyCounters[docType.name] = nextSeq

        val allCounters = firmSettings.countersByFy.toMutableMap()
        allCounters[fyKey] = fyCounters

        val prefix = firmSettings.prefixFor(docType).uppercase(Locale.US)
        val code = firmShortCode.trim().uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "").ifBlank { "CB" }
        val number = String.format(Locale.US, "%s/%s/%s/%03d", prefix, code, fyKey, nextSeq)
        return number to firmSettings.copy(countersByFy = allCounters)
    }

    /**
     * Computes stock deltas per itemId (negative = deduct, positive = return)
     * when transitioning from [previous] (null if new) to [next] (null if deleted).
     */
    fun computeStockDeltas(previous: GstDocument?, next: GstDocument?): Map<String, Double> {
        val prevEffect = stockEffectMap(previous)
        val nextEffect = stockEffectMap(next)
        val allIds = prevEffect.keys + nextEffect.keys
        val deltas = linkedMapOf<String, Double>()
        for (id in allIds) {
            val delta = round2((nextEffect[id] ?: 0.0) - (prevEffect[id] ?: 0.0))
            if (abs(delta) > 0.0001) deltas[id] = delta
        }
        return deltas
    }

    private fun stockEffectMap(doc: GstDocument?): Map<String, Double> {
        if (doc == null || doc.status == GstDocStatus.DRAFT || doc.status == GstDocStatus.CANCELLED) {
            return emptyMap()
        }
        val sign = when {
            doc.docType.affectsStockOut -> -1.0
            doc.docType.affectsStockReturn -> 1.0
            else -> return emptyMap()
        }
        val map = linkedMapOf<String, Double>()
        for (line in doc.lines) {
            if (line.itemId.isNotBlank() && line.itemType == GstItemType.GOODS && line.quantity > 0.0) {
                map[line.itemId] = round2((map[line.itemId] ?: 0.0) + sign * line.quantity)
            }
        }
        return map
    }

    fun convertQuotationToInvoice(
        quote: GstDocument,
        newDocId: String,
        invoiceNumber: String,
        issueDate: String,
        dueDate: String
    ): GstDocument = computeDocumentTotals(
        quote.copy(
            id = newDocId,
            docType = GstDocType.TAX_INVOICE,
            docNumber = invoiceNumber,
            fyKey = financialYearKey(issueDate),
            issueDate = issueDate,
            dueDate = dueDate,
            linkedDocId = quote.id,
            linkedDocNumber = quote.docNumber,
            paidAmount = 0.0,
            status = GstDocStatus.SENT,
            updatedAtMs = System.currentTimeMillis()
        )
    )

    fun createCreditNoteFromInvoice(
        invoice: GstDocument,
        newDocId: String,
        cnNumber: String,
        issueDate: String,
        reason: String = "Adjustment / Return against ${invoice.docNumber}"
    ): GstDocument = computeDocumentTotals(
        invoice.copy(
            id = newDocId,
            docType = GstDocType.CREDIT_NOTE,
            docNumber = cnNumber,
            fyKey = financialYearKey(issueDate),
            issueDate = issueDate,
            dueDate = issueDate,
            linkedDocId = invoice.id,
            linkedDocNumber = invoice.docNumber,
            paidAmount = 0.0,
            status = GstDocStatus.SENT,
            notes = reason,
            updatedAtMs = System.currentTimeMillis()
        )
    )

    /** Pre-fills GST invoice line items directly from CrewBook monthly salary sheet totals. */
    fun buildPrefillLinesFromPayroll(
        monthLabel: String,
        siteLabel: String,
        workerCount: Int,
        grossWageValue: Double,
        serviceChargePct: Double,
        gstRate: Double = 18.0
    ): List<GstLineItem> {
        val lines = mutableListOf<GstLineItem>()
        if (grossWageValue > 0.0) {
            lines.add(
                GstLineItem(
                    name = "Manpower Supply Services — $siteLabel ($monthLabel, $workerCount workers)",
                    itemType = GstItemType.SERVICE,
                    hsnSac = "998519",
                    quantity = 1.0,
                    unit = "Month",
                    rate = round2(grossWageValue),
                    gstRate = gstRate
                )
            )
        }
        if (serviceChargePct > 0.0 && grossWageValue > 0.0) {
            val svcAmt = round2(grossWageValue * serviceChargePct / 100.0)
            lines.add(
                GstLineItem(
                    name = "Agency Service Charge (${round2(serviceChargePct)}%)",
                    itemType = GstItemType.SERVICE,
                    hsnSac = "998519",
                    quantity = 1.0,
                    unit = "Month",
                    rate = svcAmt,
                    gstRate = gstRate
                )
            )
        }
        return lines
    }

    fun buildHsnSummary(docs: List<GstDocument>): List<GstHsnSummaryRow> {
        val active = docs.filter {
            it.status != GstDocStatus.DRAFT &&
                it.status != GstDocStatus.CANCELLED &&
                (it.docType == GstDocType.TAX_INVOICE || it.docType == GstDocType.CREDIT_NOTE || it.docType == GstDocType.BILL_OF_SUPPLY)
        }
        val grouped = linkedMapOf<Pair<String, Double>, MutableList<Pair<Double, GstLineItem>>>()
        for (doc in active) {
            val sign = if (doc.docType == GstDocType.CREDIT_NOTE) -1.0 else 1.0
            for (line in doc.lines) {
                val key = (line.hsnSac.trim().ifBlank { "9985" }) to line.gstRate
                grouped.getOrPut(key) { mutableListOf() }.add(sign to line)
            }
        }
        return grouped.entries.map { (key, list) ->
            val (hsn, rate) = key
            val qty = round2(list.sumOf { (s, l) -> s * l.quantity })
            val taxable = round2(list.sumOf { (s, l) -> s * l.taxableValue })
            val cgst = round2(list.sumOf { (s, l) -> s * l.cgstAmount })
            val sgst = round2(list.sumOf { (s, l) -> s * l.sgstAmount })
            val igst = round2(list.sumOf { (s, l) -> s * l.igstAmount })
            GstHsnSummaryRow(
                hsnSac = hsn,
                totalQty = qty,
                taxableValue = taxable,
                gstRate = rate,
                cgstAmount = cgst,
                sgstAmount = sgst,
                igstAmount = igst,
                totalTax = round2(cgst + sgst + igst)
            )
        }.sortedBy { it.hsnSac }
    }

    fun buildMonthlySummary(docs: List<GstDocument>, monthYear: String, firmId: String = ""): GstMonthlySummary {
        val filtered = docs.filter {
            it.issueDate.startsWith(monthYear) &&
                (firmId.isBlank() || it.firmId == firmId) &&
                it.status != GstDocStatus.DRAFT &&
                it.status != GstDocStatus.CANCELLED &&
                (it.docType == GstDocType.TAX_INVOICE || it.docType == GstDocType.CREDIT_NOTE || it.docType == GstDocType.BILL_OF_SUPPLY)
        }
        var taxable = 0.0
        var cgst = 0.0
        var sgst = 0.0
        var igst = 0.0
        var grand = 0.0
        var invCount = 0
        var cnCount = 0
        for (doc in filtered) {
            val sign = if (doc.docType == GstDocType.CREDIT_NOTE) -1.0 else 1.0
            if (doc.docType == GstDocType.CREDIT_NOTE) cnCount++ else invCount++
            taxable += sign * doc.taxableTotal
            cgst += sign * doc.cgstTotal
            sgst += sign * doc.sgstTotal
            igst += sign * doc.igstTotal
            grand += sign * doc.grandTotal
        }
        return GstMonthlySummary(
            monthYear = monthYear,
            invoiceCount = invCount,
            creditNoteCount = cnCount,
            taxableTotal = round2(taxable),
            cgstTotal = round2(cgst),
            sgstTotal = round2(sgst),
            igstTotal = round2(igst),
            totalTax = round2(cgst + sgst + igst),
            grandTotal = round2(grand),
            hsnRows = buildHsnSummary(filtered)
        )
    }

    fun computePartyLedger(
        party: GstParty,
        allDocs: List<GstDocument>,
        allPayments: List<GstPayment>
    ): PartyLedgerSummary {
        val partyDocs = allDocs.filter {
            it.partyId == party.id &&
                it.docType.affectsReceivable &&
                it.status != GstDocStatus.DRAFT &&
                it.status != GstDocStatus.CANCELLED
        }
        val partyPayments = allPayments.filter { it.partyId == party.id }

        data class RawRow(
            val date: String,
            val order: Int,
            val ref: String,
            val desc: String,
            val debit: Double,
            val credit: Double,
            val isPayment: Boolean,
            val sourceId: String
        )

        val rows = mutableListOf<RawRow>()
        if (party.openingBalance > 0.001) {
            rows.add(
                RawRow(
                    date = "0000-01-01",
                    order = 0,
                    ref = "OPENING",
                    desc = "Opening Balance",
                    debit = if (party.openingIsDebit) round2(party.openingBalance) else 0.0,
                    credit = if (!party.openingIsDebit) round2(party.openingBalance) else 0.0,
                    isPayment = false,
                    sourceId = "opening"
                )
            )
        }
        for (doc in partyDocs) {
            val isCn = doc.docType == GstDocType.CREDIT_NOTE
            rows.add(
                RawRow(
                    date = doc.issueDate,
                    order = 1,
                    ref = doc.docNumber,
                    desc = "${doc.docType.label}${if (doc.siteLocation.isNotBlank()) " · ${doc.siteLocation}" else ""}",
                    debit = if (isCn) 0.0 else round2(doc.grandTotal),
                    credit = if (isCn) round2(doc.grandTotal) else 0.0,
                    isPayment = false,
                    sourceId = doc.id
                )
            )
        }
        for (pay in partyPayments) {
            val isReceipt = pay.direction == GstPaymentDirection.RECEIPT_IN
            rows.add(
                RawRow(
                    date = pay.paymentDate,
                    order = 2,
                    ref = pay.referenceNo.ifBlank { pay.mode.label },
                    desc = "${pay.direction.label} (${pay.mode.label})${if (pay.docNumber.isNotBlank()) " · ${pay.docNumber}" else ""}",
                    debit = if (isReceipt) 0.0 else round2(pay.amount),
                    credit = if (isReceipt) round2(pay.amount) else 0.0,
                    isPayment = true,
                    sourceId = pay.id
                )
            )
        }

        val sorted = rows.sortedWith(compareBy({ it.date }, { it.order }, { it.ref }))
        var running = 0.0
        var totalDr = 0.0
        var totalCr = 0.0
        val entries = sorted.map { r ->
            running = round2(running + r.debit - r.credit)
            totalDr += r.debit
            totalCr += r.credit
            PartyLedgerEntry(
                date = if (r.date == "0000-01-01") "Opening" else r.date,
                refNumber = r.ref,
                description = r.desc,
                debit = r.debit,
                credit = r.credit,
                runningBalance = running,
                isPayment = r.isPayment,
                sourceId = r.sourceId
            )
        }
        return PartyLedgerSummary(
            party = party,
            entries = entries,
            totalBilled = round2(totalDr),
            totalCreditsAndPayments = round2(totalCr),
            closingBalance = running
        )
    }

    /** Indian Rupee numbering system (Crore / Lakh / Thousand / Hundred / Paise). */
    fun amountInWordsInr(amount: Double): String {
        if (!amount.isFinite() || amount <= 0.0) return "Rupees Zero Only"
        val rounded = round2(abs(amount))
        val rupees = floor(rounded).toLong()
        val paise = ((rounded - rupees) * 100.0).roundToLong()

        val prefix = if (amount < 0.0) "Minus " else ""
        val rupeeWords = if (rupees == 0L) "Zero" else numberToIndianWords(rupees)
        return if (paise > 0L) {
            "${prefix}Rupees $rupeeWords and ${numberToIndianWords(paise)} Paise Only"
        } else {
            "${prefix}Rupees $rupeeWords Only"
        }
    }

    private val ONES = arrayOf(
        "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
        "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen",
        "Seventeen", "Eighteen", "Nineteen"
    )
    private val TENS = arrayOf(
        "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"
    )

    private fun twoDigitWords(n: Int): String = when {
        n < 20 -> ONES[n]
        n % 10 == 0 -> TENS[n / 10]
        else -> "${TENS[n / 10]} ${ONES[n % 10]}"
    }

    private fun threeDigitWords(n: Int): String {
        val h = n / 100
        val rem = n % 100
        return buildString {
            if (h > 0) append("${ONES[h]} Hundred")
            if (rem > 0) {
                if (isNotEmpty()) append(" ")
                append(twoDigitWords(rem))
            }
        }
    }

    private fun numberToIndianWords(num: Long): String {
        var n = num
        val parts = mutableListOf<String>()
        val crores = n / 10_000_000L
        if (crores > 0) {
            parts.add("${numberToIndianWords(crores)} Crore")
            n %= 10_000_000L
        }
        val lakhs = (n / 100_000L).toInt()
        if (lakhs > 0) {
            parts.add("${twoDigitWords(lakhs)} Lakh")
            n %= 100_000L
        }
        val thousands = (n / 1_000L).toInt()
        if (thousands > 0) {
            parts.add("${twoDigitWords(thousands)} Thousand")
            n %= 1_000L
        }
        val tail = n.toInt()
        if (tail > 0) {
            parts.add(threeDigitWords(tail))
        }
        return parts.joinToString(" ").trim()
    }

    fun buildMonthlyCsv(summary: GstMonthlySummary, docs: List<GstDocument>): String {
        fun csv(v: String): String = "\"${v.replace("\"", "\"\"")}\""
        val sb = StringBuilder()
        sb.appendLine("GST Output Summary — ${summary.monthYear}")
        sb.appendLine("Invoices,${summary.invoiceCount},Credit Notes,${summary.creditNoteCount}")
        sb.appendLine("Taxable Value,CGST,SGST,IGST,Total Tax,Grand Total")
        sb.appendLine("${summary.taxableTotal},${summary.cgstTotal},${summary.sgstTotal},${summary.igstTotal},${summary.totalTax},${summary.grandTotal}")
        sb.appendLine()
        sb.appendLine("HSN/SAC Summary")
        sb.appendLine("HSN/SAC,Qty,GST %,Taxable Value,CGST,SGST,IGST,Total Tax")
        summary.hsnRows.forEach { r ->
            sb.appendLine("${csv(r.hsnSac)},${r.totalQty},${r.gstRate},${r.taxableValue},${r.cgstAmount},${r.sgstAmount},${r.igstAmount},${r.totalTax}")
        }
        sb.appendLine()
        sb.appendLine("Document Register")
        sb.appendLine("Date,Type,Doc Number,Party,GSTIN,Place of Supply,Taxable,CGST,SGST,IGST,Grand Total,Paid,Status")
        docs.filter { it.issueDate.startsWith(summary.monthYear) }.sortedBy { it.issueDate }.forEach { d ->
            sb.appendLine(
                listOf(
                    csv(d.issueDate), csv(d.docType.label), csv(d.docNumber),
                    csv(d.partyName), csv(d.partyGstin), csv(d.placeOfSupplyCode),
                    d.taxableTotal, d.cgstTotal, d.sgstTotal, d.igstTotal,
                    d.grandTotal, d.paidAmount, csv(d.status.label)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    // =========================================================================
    // JSON Serialization (1:1 Schema Parity with Desktop web/js/gst-engine.js)
    // =========================================================================

    fun serializeSettings(s: GstSettings): String {
        val root = JSONObject()
        root.put("v", 1)
        root.put("defaultFirmId", s.defaultFirmId)
        root.put("updatedAtMs", s.updatedAtMs)
        val byFirmObj = JSONObject()
        s.byFirm.forEach { (firmId, fs) ->
            val o = JSONObject()
            o.put("firmId", firmId)
            o.put("stateCode", fs.stateCode)
            o.put("invoicePrefix", fs.invoicePrefix)
            o.put("quotationPrefix", fs.quotationPrefix)
            o.put("bosPrefix", fs.bosPrefix)
            o.put("creditNotePrefix", fs.creditNotePrefix)
            o.put("challanPrefix", fs.challanPrefix)
            o.put("bankName", fs.bankName)
            o.put("bankAccountNumber", fs.bankAccountNumber)
            o.put("bankIfsc", fs.bankIfsc)
            o.put("upiId", fs.upiId)
            o.put("terms", fs.terms)
            val countersObj = JSONObject()
            fs.countersByFy.forEach { (fy, map) ->
                val fyObj = JSONObject()
                map.forEach { (k, v) -> fyObj.put(k, v) }
                countersObj.put(fy, fyObj)
            }
            o.put("countersByFy", countersObj)
            byFirmObj.put(firmId, o)
        }
        root.put("byFirm", byFirmObj)
        return root.toString()
    }

    fun parseSettings(raw: String): GstSettings {
        if (raw.isBlank()) return GstSettings()
        return runCatching {
            val root = JSONObject(raw)
            val byFirmObj = root.optJSONObject("byFirm") ?: JSONObject()
            val byFirm = linkedMapOf<String, GstFirmSettings>()
            byFirmObj.keys().forEach { firmId ->
                val o = byFirmObj.optJSONObject(firmId) ?: return@forEach
                val countersObj = o.optJSONObject("countersByFy") ?: JSONObject()
                val counters = linkedMapOf<String, Map<String, Int>>()
                countersObj.keys().forEach { fy ->
                    val fyObj = countersObj.optJSONObject(fy) ?: return@forEach
                    val m = linkedMapOf<String, Int>()
                    fyObj.keys().forEach { k -> m[k] = fyObj.optInt(k, 0) }
                    counters[fy] = m
                }
                byFirm[firmId] = GstFirmSettings(
                    firmId = firmId,
                    stateCode = o.optString("stateCode", "27"),
                    invoicePrefix = o.optString("invoicePrefix", "INV"),
                    quotationPrefix = o.optString("quotationPrefix", "QT"),
                    bosPrefix = o.optString("bosPrefix", "BOS"),
                    creditNotePrefix = o.optString("creditNotePrefix", "CN"),
                    challanPrefix = o.optString("challanPrefix", "DC"),
                    bankName = o.optString("bankName", ""),
                    bankAccountNumber = o.optString("bankAccountNumber", ""),
                    bankIfsc = o.optString("bankIfsc", ""),
                    upiId = o.optString("upiId", ""),
                    terms = o.optString("terms", ""),
                    countersByFy = counters
                )
            }
            GstSettings(
                defaultFirmId = root.optString("defaultFirmId", "utility"),
                byFirm = byFirm,
                updatedAtMs = root.optLong("updatedAtMs", 0L)
            )
        }.getOrDefault(GstSettings())
    }

    fun serializeParties(parties: List<GstParty>): String {
        val arr = JSONArray()
        parties.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("type", p.type.name)
                put("name", p.name)
                put("gstin", p.gstin)
                put("stateCode", p.stateCode)
                put("phone", p.phone)
                put("email", p.email)
                put("address", p.address)
                put("creditDays", p.creditDays)
                put("openingBalance", p.openingBalance)
                put("openingIsDebit", p.openingIsDebit)
                put("notes", p.notes)
                put("updatedAtMs", p.updatedAtMs)
            })
        }
        return JSONObject().put("v", 1).put("parties", arr).toString()
    }

    fun parseParties(raw: String): List<GstParty> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONObject(raw).optJSONArray("parties") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                GstParty(
                    id = o.optString("id"),
                    type = GstPartyType.fromName(o.optString("type")),
                    name = o.optString("name"),
                    gstin = o.optString("gstin"),
                    stateCode = o.optString("stateCode", "27"),
                    phone = o.optString("phone"),
                    email = o.optString("email"),
                    address = o.optString("address"),
                    creditDays = o.optInt("creditDays", 30),
                    openingBalance = o.optDouble("openingBalance", 0.0),
                    openingIsDebit = o.optBoolean("openingIsDebit", true),
                    notes = o.optString("notes"),
                    updatedAtMs = o.optLong("updatedAtMs", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun serializeItems(items: List<GstItem>): String {
        val arr = JSONArray()
        items.forEach { it ->
            arr.put(JSONObject().apply {
                put("id", it.id)
                put("type", it.type.name)
                put("name", it.name)
                put("hsnSac", it.hsnSac)
                put("unit", it.unit)
                put("salePrice", it.salePrice)
                put("purchasePrice", it.purchasePrice)
                put("gstRate", it.gstRate)
                put("openingStock", it.openingStock)
                put("currentStock", it.currentStock)
                put("lowStockThreshold", it.lowStockThreshold)
                put("description", it.description)
                put("updatedAtMs", it.updatedAtMs)
            })
        }
        return JSONObject().put("v", 1).put("items", arr).toString()
    }

    fun parseItems(raw: String): List<GstItem> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONObject(raw).optJSONArray("items") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                GstItem(
                    id = o.optString("id"),
                    type = GstItemType.fromName(o.optString("type")),
                    name = o.optString("name"),
                    hsnSac = o.optString("hsnSac"),
                    unit = o.optString("unit", "Nos"),
                    salePrice = o.optDouble("salePrice", 0.0),
                    purchasePrice = o.optDouble("purchasePrice", 0.0),
                    gstRate = o.optDouble("gstRate", 18.0),
                    openingStock = o.optDouble("openingStock", 0.0),
                    currentStock = o.optDouble("currentStock", 0.0),
                    lowStockThreshold = o.optDouble("lowStockThreshold", 5.0),
                    description = o.optString("description"),
                    updatedAtMs = o.optLong("updatedAtMs", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun serializeDocuments(docs: List<GstDocument>): String {
        val arr = JSONArray()
        docs.forEach { d ->
            val linesArr = JSONArray()
            d.lines.forEach { l ->
                linesArr.put(JSONObject().apply {
                    put("itemId", l.itemId)
                    put("name", l.name)
                    put("itemType", l.itemType.name)
                    put("hsnSac", l.hsnSac)
                    put("quantity", l.quantity)
                    put("unit", l.unit)
                    put("rate", l.rate)
                    put("discountPct", l.discountPct)
                    put("gstRate", l.gstRate)
                    put("grossAmount", l.grossAmount)
                    put("discountAmount", l.discountAmount)
                    put("taxableValue", l.taxableValue)
                    put("cgstRate", l.cgstRate)
                    put("cgstAmount", l.cgstAmount)
                    put("sgstRate", l.sgstRate)
                    put("sgstAmount", l.sgstAmount)
                    put("igstRate", l.igstRate)
                    put("igstAmount", l.igstAmount)
                    put("lineTotal", l.lineTotal)
                })
            }
            arr.put(JSONObject().apply {
                put("id", d.id)
                put("docType", d.docType.name)
                put("docNumber", d.docNumber)
                put("fyKey", d.fyKey)
                put("firmId", d.firmId)
                put("firmName", d.firmName)
                put("firmGstin", d.firmGstin)
                put("firmStateCode", d.firmStateCode)
                put("siteLocation", d.siteLocation)
                put("partyId", d.partyId)
                put("partyName", d.partyName)
                put("partyGstin", d.partyGstin)
                put("partyPhone", d.partyPhone)
                put("partyAddress", d.partyAddress)
                put("placeOfSupplyCode", d.placeOfSupplyCode)
                put("isInterState", d.isInterState)
                put("issueDate", d.issueDate)
                put("dueDate", d.dueDate)
                put("linkedDocId", d.linkedDocId)
                put("linkedDocNumber", d.linkedDocNumber)
                put("poNumber", d.poNumber)
                put("vehicleNumber", d.vehicleNumber)
                put("transportMode", d.transportMode)
                put("dispatchFrom", d.dispatchFrom)
                put("isTaxInclusive", d.isTaxInclusive)
                put("lines", linesArr)
                put("subtotal", d.subtotal)
                put("discountTotal", d.discountTotal)
                put("taxableTotal", d.taxableTotal)
                put("cgstTotal", d.cgstTotal)
                put("sgstTotal", d.sgstTotal)
                put("igstTotal", d.igstTotal)
                put("roundOff", d.roundOff)
                put("grandTotal", d.grandTotal)
                put("paidAmount", d.paidAmount)
                put("status", d.status.name)
                put("notes", d.notes)
                put("amountInWords", d.amountInWords)
                put("updatedAtMs", d.updatedAtMs)
            })
        }
        return JSONObject().put("v", 1).put("docs", arr).toString()
    }

    fun parseDocuments(raw: String): List<GstDocument> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONObject(raw).optJSONArray("docs") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val linesArr = o.optJSONArray("lines") ?: JSONArray()
                val lines = (0 until linesArr.length()).mapNotNull { j ->
                    val lo = linesArr.optJSONObject(j) ?: return@mapNotNull null
                    GstLineItem(
                        itemId = lo.optString("itemId"),
                        name = lo.optString("name"),
                        itemType = GstItemType.fromName(lo.optString("itemType")),
                        hsnSac = lo.optString("hsnSac"),
                        quantity = lo.optDouble("quantity", 1.0),
                        unit = lo.optString("unit", "Nos"),
                        rate = lo.optDouble("rate", 0.0),
                        discountPct = lo.optDouble("discountPct", 0.0),
                        gstRate = lo.optDouble("gstRate", 18.0),
                        grossAmount = lo.optDouble("grossAmount", 0.0),
                        discountAmount = lo.optDouble("discountAmount", 0.0),
                        taxableValue = lo.optDouble("taxableValue", 0.0),
                        cgstRate = lo.optDouble("cgstRate", 0.0),
                        cgstAmount = lo.optDouble("cgstAmount", 0.0),
                        sgstRate = lo.optDouble("sgstRate", 0.0),
                        sgstAmount = lo.optDouble("sgstAmount", 0.0),
                        igstRate = lo.optDouble("igstRate", 0.0),
                        igstAmount = lo.optDouble("igstAmount", 0.0),
                        lineTotal = lo.optDouble("lineTotal", 0.0)
                    )
                }
                GstDocument(
                    id = o.optString("id"),
                    docType = GstDocType.fromName(o.optString("docType")),
                    docNumber = o.optString("docNumber"),
                    fyKey = o.optString("fyKey"),
                    firmId = o.optString("firmId"),
                    firmName = o.optString("firmName"),
                    firmGstin = o.optString("firmGstin"),
                    firmStateCode = o.optString("firmStateCode", "27"),
                    siteLocation = o.optString("siteLocation"),
                    partyId = o.optString("partyId"),
                    partyName = o.optString("partyName"),
                    partyGstin = o.optString("partyGstin"),
                    partyPhone = o.optString("partyPhone"),
                    partyAddress = o.optString("partyAddress"),
                    placeOfSupplyCode = o.optString("placeOfSupplyCode", "27"),
                    isInterState = o.optBoolean("isInterState", false),
                    issueDate = o.optString("issueDate"),
                    dueDate = o.optString("dueDate"),
                    linkedDocId = o.optString("linkedDocId"),
                    linkedDocNumber = o.optString("linkedDocNumber"),
                    poNumber = o.optString("poNumber"),
                    vehicleNumber = o.optString("vehicleNumber"),
                    transportMode = o.optString("transportMode"),
                    dispatchFrom = o.optString("dispatchFrom"),
                    isTaxInclusive = o.optBoolean("isTaxInclusive", false),
                    lines = lines,
                    subtotal = o.optDouble("subtotal", 0.0),
                    discountTotal = o.optDouble("discountTotal", 0.0),
                    taxableTotal = o.optDouble("taxableTotal", 0.0),
                    cgstTotal = o.optDouble("cgstTotal", 0.0),
                    sgstTotal = o.optDouble("sgstTotal", 0.0),
                    igstTotal = o.optDouble("igstTotal", 0.0),
                    roundOff = o.optDouble("roundOff", 0.0),
                    grandTotal = o.optDouble("grandTotal", 0.0),
                    paidAmount = o.optDouble("paidAmount", 0.0),
                    status = GstDocStatus.fromName(o.optString("status")),
                    notes = o.optString("notes"),
                    amountInWords = o.optString("amountInWords"),
                    updatedAtMs = o.optLong("updatedAtMs", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun serializePayments(payments: List<GstPayment>): String {
        val arr = JSONArray()
        payments.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("partyId", p.partyId)
                put("partyName", p.partyName)
                put("docId", p.docId)
                put("docNumber", p.docNumber)
                put("firmId", p.firmId)
                put("direction", p.direction.name)
                put("amount", p.amount)
                put("mode", p.mode.name)
                put("referenceNo", p.referenceNo)
                put("paymentDate", p.paymentDate)
                put("note", p.note)
                put("updatedAtMs", p.updatedAtMs)
            })
        }
        return JSONObject().put("v", 1).put("payments", arr).toString()
    }

    fun parsePayments(raw: String): List<GstPayment> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONObject(raw).optJSONArray("payments") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                GstPayment(
                    id = o.optString("id"),
                    partyId = o.optString("partyId"),
                    partyName = o.optString("partyName"),
                    docId = o.optString("docId"),
                    docNumber = o.optString("docNumber"),
                    firmId = o.optString("firmId"),
                    direction = GstPaymentDirection.fromName(o.optString("direction")),
                    amount = o.optDouble("amount", 0.0),
                    mode = GstPaymentMode.fromName(o.optString("mode")),
                    referenceNo = o.optString("referenceNo"),
                    paymentDate = o.optString("paymentDate"),
                    note = o.optString("note"),
                    updatedAtMs = o.optLong("updatedAtMs", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun serializeStockLog(moves: List<GstStockMovement>): String {
        val arr = JSONArray()
        moves.take(400).forEach { m ->
            arr.put(JSONObject().apply {
                put("id", m.id)
                put("itemId", m.itemId)
                put("itemName", m.itemName)
                put("moveType", m.moveType.name)
                put("qtyDelta", m.qtyDelta)
                put("refDocId", m.refDocId)
                put("refDocNumber", m.refDocNumber)
                put("date", m.date)
                put("note", m.note)
                put("timestampMs", m.timestampMs)
            })
        }
        return JSONObject().put("v", 1).put("moves", arr).toString()
    }

    fun parseStockLog(raw: String): List<GstStockMovement> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONObject(raw).optJSONArray("moves") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                GstStockMovement(
                    id = o.optString("id"),
                    itemId = o.optString("itemId"),
                    itemName = o.optString("itemName"),
                    moveType = GstStockMoveType.fromName(o.optString("moveType")),
                    qtyDelta = o.optDouble("qtyDelta", 0.0),
                    refDocId = o.optString("refDocId"),
                    refDocNumber = o.optString("refDocNumber"),
                    date = o.optString("date"),
                    note = o.optString("note"),
                    timestampMs = o.optLong("timestampMs", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }
}
