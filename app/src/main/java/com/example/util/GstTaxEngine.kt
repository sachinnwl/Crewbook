package com.example.util

import com.example.data.model.BusinessProfile
import com.example.data.model.GstDebitNote
import com.example.data.model.GstDocStatus
import com.example.data.model.GstDocType
import com.example.data.model.GstDocument
import com.example.data.model.GstFirmBusinessType
import com.example.data.model.GstFirmSettings
import com.example.data.model.GstHsnSummaryRow
import com.example.data.model.GstItem
import com.example.data.model.GstItemType
import com.example.data.model.GstLineItem
import com.example.data.model.GstMonthlySummary
import com.example.data.model.GstOrderStatus
import com.example.data.model.GstParty
import com.example.data.model.GstPartyType
import com.example.data.model.GstPayment
import com.example.data.model.GstPaymentDirection
import com.example.data.model.GstPaymentMode
import com.example.data.model.GstPurchaseBill
import com.example.data.model.GstPurchaseOrder
import com.example.data.model.GstSettings
import com.example.data.model.GstStockMoveType
import com.example.data.model.GstStockMovement
import com.example.data.model.IndianStates
import com.example.data.model.PartyLedgerEntry
import com.example.data.model.PartyLedgerSummary
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToLong

/**
 * Pure deterministic invoice math, GST split (CGST/SGST/UTGST/IGST), numbering,
 * secondary-unit & free-qty stock delta, purchase/debit-note, and JSON sync engine.
 * Mirrors Desktop `web/js/gst-engine.js` 1:1 with zero Android framework dependency.
 */
object GstTaxEngine {

    const val DOC_ID_SETTINGS = "cb_gst_settings"
    const val DOC_ID_PARTIES = "cb_gst_parties"
    const val DOC_ID_ITEMS = "cb_gst_items"
    const val DOC_ID_PAYMENTS = "cb_gst_payments"
    const val DOC_ID_STOCK_LOG = "cb_gst_stock_log"
    const val DOC_ID_PURCHASE_ORDERS = "cb_gst_purchase_orders"
    const val DOC_ID_PURCHASES = "cb_gst_purchases"
    const val DOC_ID_DEBIT_NOTES = "cb_gst_debit_notes"
    const val DOC_PREFIX_DOCS = "cb_gst_docs_"
    const val GST_INTERNAL_PREFIX = "cb_gst_"

    fun isGstInternalDocId(docId: String): Boolean = docId.startsWith(GST_INTERNAL_PREFIX)

    fun round2(value: Double): Double {
        if (!value.isFinite()) return 0.0
        return (value * 100.0).roundToLong() / 100.0
    }

    fun round3(value: Double): Double {
        if (!value.isFinite()) return 0.0
        return (value * 1000.0).roundToLong() / 1000.0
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

    fun formatDisplayDate(isoDate: String, dateFormat: String = "dd-mon-yyyy"): String {
        val clean = isoDate.trim().take(10)
        val p = clean.split("-")
        if (p.size != 3) return clean
        val y = p[0]
        val m = p[1].toIntOrNull() ?: return clean
        val d = p[2].toIntOrNull() ?: return clean
        if (m !in 1..12) return clean
        return when (dateFormat.lowercase(Locale.US)) {
            "dd/mm/yyyy" -> String.format(Locale.US, "%02d/%02d/%s", d, m, y)
            "yyyy-mm-dd" -> clean
            else -> String.format(Locale.US, "%02d-%s-%s", d, MONTHS_SHORT[m - 1], y)
        }
    }

    /** Formats ISO date as uppercase `14 DEC 2026` matching the Executive invoice style. */
    fun formatExecutiveDate(isoDate: String): String {
        val clean = isoDate.trim().take(10)
        val p = clean.split("-")
        if (p.size != 3) return clean.uppercase(Locale.US)
        val y = p[0]
        val m = p[1].toIntOrNull() ?: return clean.uppercase(Locale.US)
        val d = p[2].toIntOrNull() ?: return clean.uppercase(Locale.US)
        if (m !in 1..12) return clean.uppercase(Locale.US)
        return String.format(Locale.US, "%02d %s %s", d, MONTHS_SHORT[m - 1].uppercase(Locale.US), y)
    }

    /** Extracts 10-character PAN from a 15-character GSTIN if explicit PAN is blank. */
    fun derivePanFromGstin(gstin: String): String {
        val g = gstin.trim().uppercase(Locale.US)
        return if (g.length >= 12) g.substring(2, 12) else ""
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

    data class GstinValidation(val valid: Boolean, val message: String, val stateCode: String = "", val checksumOk: Boolean = true)
    data class StockValuation(val totalValue: Double, val goodsCount: Int, val lowStockCount: Int)

    private val GSTIN_REGEX = Regex("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$")
    private const val GSTIN_CHARS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ"

    fun gstinChecksumOk(gstin: String): Boolean {
        val s = gstin.trim().uppercase(Locale.US)
        if (s.length != 15) return false
        var sum = 0
        for (i in 0 until 14) {
            val code = GSTIN_CHARS.indexOf(s[i])
            if (code < 0) return false
            val factor = if (i % 2 == 0) 1 else 2
            val product = code * factor
            sum += (product / 36) + (product % 36)
        }
        val checkIdx = (36 - (sum % 36)) % 36
        return GSTIN_CHARS[checkIdx] == s[14]
    }

    fun validateGstin(gstin: String): GstinValidation {
        val clean = gstin.trim().uppercase(Locale.US)
        if (clean.isEmpty()) return GstinValidation(true, "")
        val prefix = if (clean.length >= 2 && clean[0].isDigit() && clean[1].isDigit()) clean.take(2) else ""
        if (clean.length != 15) {
            return GstinValidation(false, "GSTIN must be 15 characters (${clean.length}/15)", prefix, false)
        }
        if (!GSTIN_REGEX.matches(clean)) {
            return GstinValidation(false, "Invalid GSTIN format (e.g. 27ABCDE1234F1Z5)", prefix, false)
        }
        val state = IndianStates.ALL.firstOrNull { it.code == prefix }
            ?: return GstinValidation(false, "Unknown state code \"$prefix\"", "", false)
        val ck = gstinChecksumOk(clean)
        val msg = if (ck) "Valid · ${state.code} - ${state.name}" else "Format OK (${state.name}) — verify checksum digit"
        return GstinValidation(true, msg, state.code, ck)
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

    fun buildInvoiceShareText(doc: GstDocument, firm: BusinessProfile?, firmSettings: GstFirmSettings): String {
        val firmName = firm?.companyName?.ifBlank { doc.firmName } ?: doc.firmName.ifBlank { "Our Firm" }
        val fmtDate = formatDisplayDate(doc.issueDate, firmSettings.dateFormat)
        val amt = String.format(Locale.US, "%,.2f", doc.grandTotal)
        val due = String.format(Locale.US, "%,.2f", doc.balanceDue)
        return buildString {
            appendLine("*$firmName*")
            appendLine("${doc.docType.label}: *${doc.docNumber.ifBlank { "Draft" }}*")
            if (fmtDate.isNotBlank()) appendLine("Date: $fmtDate")
            if (doc.workDetails.isNotBlank()) appendLine("Work: ${doc.workDetails}")
            appendLine("Total: *₹$amt*")
            if (doc.paidAmount > 0.01 && doc.balanceDue > 0.01) {
                appendLine("Paid: ₹${String.format(Locale.US, "%,.2f", doc.paidAmount)}")
                appendLine("Balance Due: *₹$due*")
            } else if (doc.status == GstDocStatus.PAID) {
                appendLine("Status: *PAID*")
            }
            if (firmSettings.showBankDetails && firmSettings.bankAccountNumber.isNotBlank()) {
                appendLine()
                appendLine("Bank: ${firmSettings.bankName}")
                appendLine("A/c: ${firmSettings.bankAccountNumber}")
                if (firmSettings.bankIfsc.isNotBlank()) appendLine("IFSC: ${firmSettings.bankIfsc}")
            }
            if (firmSettings.upiId.isNotBlank() && doc.balanceDue > 0.01) {
                appendLine("UPI: ${firmSettings.upiId}")
            }
            appendLine()
            append("Thank you for your business!")
        }.trim()
    }

    fun buildEmailSubject(doc: GstDocument, firm: BusinessProfile?): String {
        val firmName = firm?.companyName?.ifBlank { doc.firmName } ?: doc.firmName.ifBlank { "CrewBook" }
        return "${doc.docType.label} ${doc.docNumber} — $firmName"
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

    fun computeStockValuation(items: List<GstItem>, thresholdOverride: Double? = null): StockValuation {
        var total = 0.0
        var count = 0
        var low = 0
        for (it in items) {
            if (it.type != GstItemType.GOODS) continue
            count++
            val qty = it.currentStock.coerceAtLeast(0.0)
            val cost = if (it.purchasePrice > 0.0) it.purchasePrice else it.salePrice
            total += qty * cost
            val th = thresholdOverride ?: it.lowStockThreshold
            if (it.currentStock <= th) low++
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
            absorbedChallanIds = emptyList(),
            stockApplied = emptyMap(),
            paidAmount = 0.0,
            receivedNowAmount = 0.0,
            status = GstDocStatus.DRAFT,
            updatedAtMs = System.currentTimeMillis()
        )
    )

    private fun lineOwnDiscount(line: GstLineItem, taxInclusiveOrNoTax: Boolean): Double {
        val gross = line.quantity.coerceAtLeast(0.0) * line.rate.coerceAtLeast(0.0)
        if (gross <= 0.0) return 0.0
        return if (line.discountType == "fixed") {
            line.discountValue.coerceAtLeast(0.0).coerceAtMost(gross)
        } else {
            val pct = (if (line.discountValue > 0.0) line.discountValue else line.discountPct).coerceIn(0.0, 100.0)
            round2(gross * (pct / 100.0)).coerceAtMost(gross)
        }
    }

    /** Distributes a before-GST whole-bill discount across lines using largest-remainder paise math. */
    fun spreadBillDiscount(
        lines: List<GstLineItem>,
        docType: GstDocType,
        billDiscountType: String,
        billDiscountValue: Double,
        beforeGst: Boolean,
        taxInclusive: Boolean
    ): List<GstLineItem> {
        val clean = lines.map { it.copy(billDiscShare = 0.0) }
        if (!beforeGst || !docType.appliesGst || billDiscountValue <= 0.0) return clean
        val bases = clean.map { l ->
            val g = l.quantity.coerceAtLeast(0.0) * l.rate.coerceAtLeast(0.0)
            (g - lineOwnDiscount(l, taxInclusive || !docType.appliesGst)).coerceAtLeast(0.0)
        }
        val totalBase = bases.sum()
        if (totalBase <= 0.0) return clean
        val target = if (billDiscountType == "percent") {
            totalBase * billDiscountValue.coerceIn(0.0, 100.0) / 100.0
        } else {
            billDiscountValue.coerceAtMost(totalBase)
        }
        val paise = (target * 100.0).roundToLong().coerceAtMost((totalBase * 100.0).toLong())
        val raw = bases.map { b -> paise * b / totalBase }
        val parts = raw.map { floor(it + 1e-9).toLong() }.toMutableList()
        var rem = paise - parts.sum()
        val order = raw.indices.sortedByDescending { raw[it] - parts[it] }
        var k = 0
        while (rem > 0L && k < order.size) {
            val i = order[k]
            if (bases[i] > 0.0) {
                parts[i] += 1L
                rem -= 1L
            }
            k++
        }
        return clean.mapIndexed { idx, l -> l.copy(billDiscShare = parts[idx] / 100.0) }
    }

    fun computeRoundOff(rawTotal: Double, mode: String, manual: Double?): Double {
        if (manual != null && manual.isFinite()) {
            return round2(manual.coerceAtLeast(-round2(rawTotal)))
        }
        val m = mode.lowercase(Locale.US)
        if (m == "none" || m == "off" || m == "exact") return 0.0
        val paise = (rawTotal * 100.0).roundToLong()
        val wholePaise = when (m) {
            "up" -> ceil(paise / 100.0).toLong() * 100L
            "down" -> floor(paise / 100.0).toLong() * 100L
            else -> kotlin.math.round(rawTotal).toLong() * 100L
        }
        return round2((wholePaise - paise) / 100.0)
    }

    fun computeLine(
        line: GstLineItem,
        docType: GstDocType,
        interState: Boolean,
        isTaxInclusive: Boolean = false,
        intraUt: Boolean = false
    ): GstLineItem {
        val qty = if (line.quantity.isFinite() && line.quantity >= 0.0) line.quantity else 0.0
        val rate = if (line.rate.isFinite() && line.rate >= 0.0) line.rate else 0.0
        val gstRate = if (docType.appliesGst) line.gstRate.coerceIn(0.0, 28.0) else 0.0

        val gross = round2(qty * rate)
        val ownDisc = lineOwnDiscount(line, isTaxInclusive || !docType.appliesGst)
        val totalDisc = round2((ownDisc + line.billDiscShare.coerceAtLeast(0.0)).coerceAtMost(gross))
        val netEntered = round2((gross - totalDisc).coerceAtLeast(0.0))
        val taxable = if (isTaxInclusive && docType.appliesGst && gstRate > 0.0) {
            round2(netEntered / (1.0 + gstRate / 100.0))
        } else {
            netEntered
        }

        val cgstRate: Double
        val sgstRate: Double
        val utgstRate: Double
        val igstRate: Double
        val cgstAmt: Double
        val sgstAmt: Double
        val utgstAmt: Double
        val igstAmt: Double

        if (!docType.appliesGst || gstRate <= 0.0) {
            cgstRate = 0.0; sgstRate = 0.0; utgstRate = 0.0; igstRate = 0.0
            cgstAmt = 0.0; sgstAmt = 0.0; utgstAmt = 0.0; igstAmt = 0.0
        } else if (interState) {
            cgstRate = 0.0; sgstRate = 0.0; utgstRate = 0.0; igstRate = gstRate
            cgstAmt = 0.0; sgstAmt = 0.0; utgstAmt = 0.0
            igstAmt = if (isTaxInclusive) round2(netEntered - taxable) else round2(taxable * gstRate / 100.0)
        } else {
            val halfRate = round2(gstRate / 2.0)
            val taxSum = if (isTaxInclusive) round2(netEntered - taxable) else round2(taxable * gstRate / 100.0)
            val taxPaise = (taxSum * 100.0).roundToLong()
            // Exact split rounding matching Free-GST-Billing-Software v1.10.88+
            val firstHalf = ceil(taxPaise / 2.0) / 100.0
            val secondHalf = round2(taxSum - firstHalf)
            cgstRate = halfRate
            cgstAmt = firstHalf
            if (intraUt) {
                sgstRate = 0.0; sgstAmt = 0.0
                utgstRate = halfRate; utgstAmt = secondHalf
            } else {
                sgstRate = halfRate; sgstAmt = secondHalf
                utgstRate = 0.0; utgstAmt = 0.0
            }
            igstRate = 0.0; igstAmt = 0.0
        }

        val total = round2(taxable + cgstAmt + sgstAmt + utgstAmt + igstAmt)
        val effDiscPct = if (gross > 0.0 && line.discountType != "fixed") {
            (if (line.discountValue > 0.0) line.discountValue else line.discountPct).coerceIn(0.0, 100.0)
        } else if (gross > 0.0) {
            round2(ownDisc / gross * 100.0)
        } else 0.0

        return line.copy(
            quantity = qty,
            rate = rate,
            discountPct = effDiscPct,
            gstRate = gstRate,
            grossAmount = gross,
            discountAmount = totalDisc,
            taxableValue = taxable,
            cgstRate = cgstRate,
            cgstAmount = cgstAmt,
            sgstRate = sgstRate,
            sgstAmount = sgstAmt,
            utgstRate = utgstRate,
            utgstAmount = utgstAmt,
            igstRate = igstRate,
            igstAmount = igstAmt,
            lineTotal = total
        )
    }

    fun computeDocumentTotals(doc: GstDocument): GstDocument {
        val sellerState = inferStateCodeFromGstin(doc.firmGstin, doc.firmStateCode)
        val posState = doc.placeOfSupplyCode.trim().padStart(2, '0').ifBlank { sellerState }
        val interState = isInterState(sellerState, posState)
        val intraUt = !interState && IndianStates.isUnionTerritoryWithoutLegislature(sellerState)

        val spreadLines = spreadBillDiscount(
            lines = doc.lines,
            docType = doc.docType,
            billDiscountType = doc.billDiscountType,
            billDiscountValue = doc.billDiscountValue,
            beforeGst = doc.billDiscountBeforeGst,
            taxInclusive = doc.isTaxInclusive
        )
        val computedLines = spreadLines.map { computeLine(it, doc.docType, interState, doc.isTaxInclusive, intraUt) }

        val subtotal = round2(computedLines.sumOf { it.grossAmount })
        val discountTotal = round2(computedLines.sumOf { it.discountAmount })
        val taxableTotal = round2(computedLines.sumOf { it.taxableValue })
        val taxTotal = round2(computedLines.sumOf { it.cgstAmount + it.sgstAmount + it.utgstAmount + it.igstAmount })

        val cgstTotal: Double
        val sgstTotal: Double
        val utgstTotal: Double
        val igstTotal: Double
        if (!doc.docType.appliesGst || taxTotal <= 0.0) {
            cgstTotal = 0.0; sgstTotal = 0.0; utgstTotal = 0.0; igstTotal = 0.0
        } else if (interState) {
            cgstTotal = 0.0; sgstTotal = 0.0; utgstTotal = 0.0; igstTotal = taxTotal
        } else {
            val paise = (taxTotal * 100.0).roundToLong()
            val c = ceil(paise / 2.0) / 100.0
            val o = round2(taxTotal - c)
            cgstTotal = c
            if (intraUt) {
                sgstTotal = 0.0; utgstTotal = o
            } else {
                sgstTotal = o; utgstTotal = 0.0
            }
            igstTotal = 0.0
        }

        val preBillDiscGrand = round2(taxableTotal + cgstTotal + sgstTotal + utgstTotal + igstTotal)
        val afterGstBillDisc = if (!doc.billDiscountBeforeGst && doc.billDiscountValue > 0.0) {
            if (doc.billDiscountType == "percent") {
                round2(preBillDiscGrand * doc.billDiscountValue.coerceIn(0.0, 100.0) / 100.0)
            } else {
                round2(doc.billDiscountValue.coerceAtMost(preBillDiscGrand))
            }
        } else 0.0
        val beforeGstBillDisc = if (doc.billDiscountBeforeGst) round2(computedLines.sumOf { it.billDiscShare }) else 0.0

        val rawGrand = round2((preBillDiscGrand - afterGstBillDisc).coerceAtLeast(0.0))
        val roundOff = computeRoundOff(rawGrand, doc.roundOffMode, doc.roundOffManual)
        val finalGrand = round2((rawGrand + roundOff).coerceAtLeast(0.0))
        val fy = doc.fyKey.ifBlank { financialYearKey(doc.issueDate) }

        val estProfit = round2(
            computedLines.filter { it.purchaseCost > 0.0 }
                .sumOf { it.taxableValue - it.purchaseCost * it.effectiveBaseQty }
        )

        return doc.copy(
            fyKey = fy,
            firmStateCode = sellerState,
            placeOfSupplyCode = posState,
            isInterState = interState,
            isIntraUt = intraUt,
            lines = computedLines,
            subtotal = subtotal,
            discountTotal = discountTotal,
            taxableTotal = taxableTotal,
            cgstTotal = cgstTotal,
            sgstTotal = sgstTotal,
            utgstTotal = utgstTotal,
            igstTotal = igstTotal,
            billDiscountAmount = if (doc.billDiscountBeforeGst) beforeGstBillDisc else afterGstBillDisc,
            roundOff = roundOff,
            grandTotal = finalGrand,
            estimatedProfit = estProfit,
            amountInWords = amountInWordsInr(finalGrand)
        )
    }

    fun computePurchaseTotals(pb: GstPurchaseBill): GstPurchaseBill {
        val interState = isInterState(pb.firmStateCode, pb.vendorStateCode)
        val intraUt = !interState && IndianStates.isUnionTerritoryWithoutLegislature(pb.firmStateCode)
        val lines = pb.lines.map { computeLine(it, GstDocType.TAX_INVOICE, interState, false, intraUt) }
        val taxable = round2(lines.sumOf { it.taxableValue })
        val cgst = round2(lines.sumOf { it.cgstAmount })
        val sgst = round2(lines.sumOf { it.sgstAmount })
        val utgst = round2(lines.sumOf { it.utgstAmount })
        val igst = round2(lines.sumOf { it.igstAmount })
        val raw = round2(taxable + cgst + sgst + utgst + igst)
        val ro = computeRoundOff(raw, "nearest", null)
        return pb.copy(
            fyKey = pb.fyKey.ifBlank { financialYearKey(pb.billDate) },
            isInterState = interState,
            isIntraUt = intraUt,
            lines = lines,
            taxableTotal = taxable,
            cgstTotal = cgst,
            sgstTotal = sgst,
            utgstTotal = utgst,
            igstTotal = igst,
            roundOff = ro,
            grandTotal = round2(raw + ro)
        )
    }

    fun computeDebitNoteTotals(dn: GstDebitNote): GstDebitNote {
        val interState = isInterState(dn.firmStateCode, dn.vendorStateCode)
        val intraUt = !interState && IndianStates.isUnionTerritoryWithoutLegislature(dn.firmStateCode)
        val lines = dn.lines.map { computeLine(it, GstDocType.TAX_INVOICE, interState, false, intraUt) }
        val taxable = round2(lines.sumOf { it.taxableValue })
        val cgst = round2(lines.sumOf { it.cgstAmount })
        val sgst = round2(lines.sumOf { it.sgstAmount })
        val utgst = round2(lines.sumOf { it.utgstAmount })
        val igst = round2(lines.sumOf { it.igstAmount })
        return dn.copy(
            fyKey = dn.fyKey.ifBlank { financialYearKey(dn.issueDate) },
            isInterState = interState,
            lines = lines,
            taxableTotal = taxable,
            cgstTotal = cgst,
            sgstTotal = sgst,
            utgstTotal = utgst,
            igstTotal = igst,
            grandTotal = round2(taxable + cgst + sgst + utgst + igst)
        )
    }

    fun resolveStatus(doc: GstDocument, todayIso: String): GstDocStatus {
        if (doc.status == GstDocStatus.CONVERTED || doc.status == GstDocStatus.CANCELLED) return doc.status
        if (doc.status == GstDocStatus.DRAFT) return GstDocStatus.DRAFT
        if (doc.docType in listOf(
                GstDocType.QUOTATION,
                GstDocType.SALES_ORDER,
                GstDocType.PROFORMA,
                GstDocType.DELIVERY_CHALLAN,
                GstDocType.CREDIT_NOTE
            )
        ) {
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

    private fun buildFormattedDocNumber(
        firmSettings: GstFirmSettings,
        prefix: String,
        docType: GstDocType?,
        fyKey: String,
        seq: Int
    ): String {
        val sep = if (firmSettings.separator == "-") "-" else "/"
        val pad = firmSettings.padDigits.coerceIn(1, 6)
        val seqStr = seq.toString().padStart(pad, '0')
        val brand = firmSettings.brandPrefix.trim().uppercase(Locale.US)
        val head = if (docType == GstDocType.TAX_INVOICE && brand.isNotEmpty()) brand else prefix.trim().uppercase(Locale.US)
        val parts = buildList {
            if (head.isNotEmpty()) add(head)
            if (firmSettings.showFinYear && firmSettings.numberFormatMode != "sequential" && fyKey.isNotBlank()) add(fyKey)
            add(seqStr)
        }
        return parts.joinToString(sep)
    }

    fun peekNextDocNumber(firmSettings: GstFirmSettings, docType: GstDocType, fyKey: String): String {
        val current = firmSettings.countersByFy[fyKey]?.get(docType.name) ?: 0
        val nextSeq = maxOf(current + 1, firmSettings.startNumber.coerceAtLeast(1))
        return buildFormattedDocNumber(firmSettings, firmSettings.prefixFor(docType), docType, fyKey, nextSeq)
    }

    fun nextSeriesNumber(firmSettings: GstFirmSettings, seriesKey: String, prefix: String, fyKey: String): Pair<String, GstFirmSettings> {
        val fyCounters = firmSettings.countersByFy[fyKey]?.toMutableMap() ?: mutableMapOf()
        val current = fyCounters[seriesKey] ?: 0
        val nextSeq = current + 1
        fyCounters[seriesKey] = nextSeq
        val allCounters = firmSettings.countersByFy.toMutableMap()
        allCounters[fyKey] = fyCounters
        val num = buildFormattedDocNumber(firmSettings, prefix, null, fyKey, nextSeq)
        return num to firmSettings.copy(countersByFy = allCounters)
    }

    fun parseTrailingSeq(docNumber: String): Int {
        val match = Regex("(\\d+)\\s*$").find(docNumber.trim()) ?: return 0
        return match.groupValues.getOrNull(1)?.toIntOrNull() ?: 0
    }

    fun raiseCounterIfHigher(
        firmSettings: GstFirmSettings,
        docType: GstDocType,
        fyKey: String,
        typedNumber: String
    ): GstFirmSettings {
        val seq = parseTrailingSeq(typedNumber)
        if (seq <= 0) return firmSettings
        val current = firmSettings.countersByFy[fyKey]?.get(docType.name) ?: 0
        if (seq <= current) return firmSettings
        val fyCounters = firmSettings.countersByFy[fyKey]?.toMutableMap() ?: mutableMapOf()
        fyCounters[docType.name] = seq
        val allCounters = firmSettings.countersByFy.toMutableMap()
        allCounters[fyKey] = fyCounters
        return firmSettings.copy(countersByFy = allCounters)
    }

    fun nextDocNumber(
        firmSettings: GstFirmSettings,
        @Suppress("UNUSED_PARAMETER") firmShortCode: String = "",
        docType: GstDocType,
        fyKey: String
    ): Pair<String, GstFirmSettings> {
        val fyCounters = firmSettings.countersByFy[fyKey]?.toMutableMap() ?: mutableMapOf()
        val current = fyCounters[docType.name] ?: 0
        val nextSeq = maxOf(current + 1, firmSettings.startNumber.coerceAtLeast(1))
        fyCounters[docType.name] = nextSeq

        val allCounters = firmSettings.countersByFy.toMutableMap()
        allCounters[fyKey] = fyCounters

        val number = buildFormattedDocNumber(firmSettings, firmSettings.prefixFor(docType), docType, fyKey, nextSeq)
        return number to firmSettings.copy(countersByFy = allCounters)
    }

    /**
     * Exact base-unit stock effect map including secondary units (`unitFactor`) and free units (`freeQty`).
     * Credit notes only return stock when `returnCondition == "Good"`.
     */
    fun stockEffectMap(doc: GstDocument?, firmIsTrader: Boolean = true): Map<String, Double> {
        if (!firmIsTrader || doc == null || doc.status == GstDocStatus.DRAFT || doc.status == GstDocStatus.CANCELLED) {
            return emptyMap()
        }
        val sign = when {
            doc.docType.affectsStockOut -> -1.0
            doc.docType.affectsStockReturn -> 1.0
            else -> return emptyMap()
        }
        val map = linkedMapOf<String, Double>()
        for (line in doc.lines) {
            if (line.isDeliveryCharge) continue
            if (doc.docType == GstDocType.CREDIT_NOTE && !line.returnCondition.equals("Good", ignoreCase = true)) continue
            val q = line.effectiveStockQty
            if (line.itemId.isNotBlank() && line.itemType == GstItemType.GOODS && q > 0.0) {
                map[line.itemId] = round3((map[line.itemId] ?: 0.0) + sign * q)
            }
        }
        return map
    }

    fun computeStockDeltas(previous: GstDocument?, next: GstDocument?, firmIsTrader: Boolean = true): Map<String, Double> {
        val prevEffect = if (previous?.stockApplied?.isNotEmpty() == true) previous.stockApplied else stockEffectMap(previous, firmIsTrader)
        val nextEffect = stockEffectMap(next, firmIsTrader)
        if (!firmIsTrader && previous?.stockApplied.isNullOrEmpty()) return emptyMap()
        val allIds = prevEffect.keys + nextEffect.keys
        val deltas = linkedMapOf<String, Double>()
        for (id in allIds) {
            val delta = round3((nextEffect[id] ?: 0.0) - (prevEffect[id] ?: 0.0))
            if (abs(delta) > 0.0001) deltas[id] = delta
        }
        return deltas
    }

    fun purchaseStockEffect(lines: List<GstLineItem>): Map<String, Double> {
        val map = linkedMapOf<String, Double>()
        for (line in lines) {
            if (line.isDeliveryCharge || line.itemType != GstItemType.GOODS) continue
            val q = line.effectiveStockQty
            if (line.itemId.isNotBlank() && q > 0.0) {
                map[line.itemId] = round3((map[line.itemId] ?: 0.0) + q)
            }
        }
        return map
    }

    fun debitNoteStockEffect(lines: List<GstLineItem>): Map<String, Double> {
        val map = linkedMapOf<String, Double>()
        for (line in lines) {
            if (line.isDeliveryCharge || line.itemType != GstItemType.GOODS) continue
            val q = line.effectiveStockQty
            if (line.itemId.isNotBlank() && q > 0.0) {
                map[line.itemId] = round3((map[line.itemId] ?: 0.0) - q)
            }
        }
        return map
    }

    fun mapDelta(from: Map<String, Double>, to: Map<String, Double>): Map<String, Double> {
        val out = linkedMapOf<String, Double>()
        for (id in (from.keys + to.keys)) {
            val d = round3((to[id] ?: 0.0) - (from[id] ?: 0.0))
            if (abs(d) > 0.0001) out[id] = d
        }
        return out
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
            stockApplied = emptyMap(),
            status = GstDocStatus.SENT,
            updatedAtMs = System.currentTimeMillis()
        )
    )

    fun convertDocToType(
        src: GstDocument,
        targetType: GstDocType,
        newDocId: String,
        newNumber: String,
        issueDate: String,
        dueDate: String
    ): GstDocument = computeDocumentTotals(
        src.copy(
            id = newDocId,
            docType = targetType,
            docNumber = newNumber,
            fyKey = financialYearKey(issueDate),
            issueDate = issueDate,
            dueDate = dueDate,
            linkedDocId = src.id,
            linkedDocNumber = src.docNumber,
            paidAmount = 0.0,
            stockApplied = emptyMap(),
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
            stockApplied = emptyMap(),
            status = GstDocStatus.SENT,
            notes = reason,
            updatedAtMs = System.currentTimeMillis()
        )
    )

    fun buildPrefillLinesFromPayroll(
        monthLabel: String,
        siteLabel: String,
        workerCount: Int,
        grossWageValue: Double,
        serviceChargePct: Double,
        gstRate: Double = 0.0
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
            val qty = round2(list.sumOf { (s, l) -> s * l.effectiveBaseQty })
            val taxable = round2(list.sumOf { (s, l) -> s * l.taxableValue })
            val cgst = round2(list.sumOf { (s, l) -> s * l.cgstAmount })
            val sgst = round2(list.sumOf { (s, l) -> s * l.sgstAmount })
            val utgst = round2(list.sumOf { (s, l) -> s * l.utgstAmount })
            val igst = round2(list.sumOf { (s, l) -> s * l.igstAmount })
            GstHsnSummaryRow(
                hsnSac = hsn,
                totalQty = qty,
                taxableValue = taxable,
                gstRate = rate,
                cgstAmount = cgst,
                sgstAmount = sgst,
                utgstAmount = utgst,
                igstAmount = igst,
                totalTax = round2(cgst + sgst + utgst + igst)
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
        var utgst = 0.0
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
            utgst += sign * doc.utgstTotal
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
            utgstTotal = round2(utgst),
            igstTotal = round2(igst),
            totalTax = round2(cgst + sgst + utgst + igst),
            grandTotal = round2(grand),
            hsnRows = buildHsnSummary(filtered)
        )
    }

    fun computePartyLedger(
        party: GstParty,
        allDocs: List<GstDocument>,
        allPayments: List<GstPayment>,
        allPurchases: List<GstPurchaseBill> = emptyList(),
        allDebitNotes: List<GstDebitNote> = emptyList()
    ): PartyLedgerSummary {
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
        allDocs.filter {
            it.partyId == party.id &&
                it.docType.affectsReceivable &&
                it.status != GstDocStatus.DRAFT &&
                it.status != GstDocStatus.CANCELLED
        }.forEach { doc ->
            val isCn = doc.docType == GstDocType.CREDIT_NOTE
            rows.add(
                RawRow(
                    date = doc.issueDate,
                    order = 1,
                    ref = doc.docNumber,
                    desc = "${doc.docType.label}${if (doc.workDetails.isNotBlank()) " · ${doc.workDetails.take(40)}" else ""}",
                    debit = if (isCn) 0.0 else round2(doc.grandTotal),
                    credit = if (isCn) round2(doc.grandTotal) else 0.0,
                    isPayment = false,
                    sourceId = doc.id
                )
            )
        }
        allPurchases.filter { it.vendorId == party.id }.forEach { pb ->
            rows.add(
                RawRow(
                    date = pb.billDate,
                    order = 1,
                    ref = pb.billNumber.ifBlank { pb.vendorInvoiceNo },
                    desc = "Purchase Bill${if (pb.vendorInvoiceNo.isNotBlank()) " (${pb.vendorInvoiceNo})" else ""}",
                    debit = 0.0,
                    credit = round2(pb.grandTotal),
                    isPayment = false,
                    sourceId = pb.id
                )
            )
        }
        allDebitNotes.filter { it.vendorId == party.id }.forEach { dn ->
            rows.add(
                RawRow(
                    date = dn.issueDate,
                    order = 1,
                    ref = dn.dnNumber,
                    desc = "Debit Note (Return)",
                    debit = round2(dn.grandTotal),
                    credit = 0.0,
                    isPayment = false,
                    sourceId = dn.id
                )
            )
        }
        allPayments.filter { it.partyId == party.id }.forEach { pay ->
            val isReceipt = pay.direction == GstPaymentDirection.RECEIPT_IN
            rows.add(
                RawRow(
                    date = pay.paymentDate,
                    order = 2,
                    ref = pay.referenceNo.ifBlank { pay.mode.label },
                    desc = "${pay.direction.label} (${pay.mode.label})${if (pay.docNumber.isNotBlank()) " · ${pay.docNumber}" else " · On Account"}",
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

    /**
     * Executive invoice wording: e.g.
     * `Eight Lakh Fifty Four Thousand Seven Hundred And Forty Three Rupees Only`.
     */
    fun amountInWordsExecutive(amount: Double): String {
        if (!amount.isFinite() || amount <= 0.0) return "Zero Rupees Only"
        val rounded = round2(abs(amount))
        val rupees = floor(rounded).toLong()
        val paise = ((rounded - rupees) * 100.0).roundToLong()
        val prefix = if (amount < 0.0) "Minus " else ""
        val rupeeWords = if (rupees == 0L) "Zero" else numberToIndianWordsExecutive(rupees)
        return if (paise > 0L) {
            "$prefix$rupeeWords Rupees And ${numberToIndianWordsExecutive(paise)} Paise Only"
        } else {
            "$prefix$rupeeWords Rupees Only"
        }
    }

    private fun numberToIndianWordsExecutive(num: Long): String {
        var n = num
        val parts = mutableListOf<String>()
        val crores = n / 10_000_000L
        if (crores > 0) {
            parts.add("${numberToIndianWordsExecutive(crores)} Crore")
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
            val h = tail / 100
            val rem = tail % 100
            if (h > 0 && rem > 0) {
                parts.add("${ONES[h]} Hundred And ${twoDigitWords(rem)}")
            } else if (h > 0) {
                parts.add("${ONES[h]} Hundred")
            } else {
                parts.add(twoDigitWords(rem))
            }
        }
        return parts.joinToString(" ").trim()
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

    private fun csvCell(v: String): String {
        val s = if (v.length > 1 && v[0] in charArrayOf('=', '+', '-', '@', '\t', '\r') && !v.matches(Regex("^-?\\d+(\\.\\d+)?$"))) {
            "'$v"
        } else v
        return "\"${s.replace("\"", "\"\"")}\""
    }

    fun buildMonthlyCsv(summary: GstMonthlySummary, docs: List<GstDocument>): String {
        val sb = StringBuilder()
        sb.appendLine("Books Register — ${summary.monthYear}")
        sb.appendLine("Invoices,${summary.invoiceCount},Credit Notes,${summary.creditNoteCount}")
        sb.appendLine("Taxable Value,CGST,SGST,UTGST,IGST,Total Tax,Grand Total")
        sb.appendLine("${summary.taxableTotal},${summary.cgstTotal},${summary.sgstTotal},${summary.utgstTotal},${summary.igstTotal},${summary.totalTax},${summary.grandTotal}")
        sb.appendLine()
        sb.appendLine("Document Register")
        sb.appendLine("Date,Type,Doc Number,Party,GSTIN,Place of Supply,Taxable,CGST,SGST,UTGST,IGST,Grand Total,Paid,Status")
        docs.filter { it.issueDate.startsWith(summary.monthYear) }.sortedBy { it.issueDate }.forEach { d ->
            sb.appendLine(
                listOf(
                    csvCell(d.issueDate), csvCell(d.docType.label), csvCell(d.docNumber),
                    csvCell(d.partyName), csvCell(d.partyGstin), csvCell(d.placeOfSupplyCode),
                    d.taxableTotal, d.cgstTotal, d.sgstTotal, d.utgstTotal, d.igstTotal,
                    d.grandTotal, d.paidAmount, csvCell(d.status.label)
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
        root.put("v", 2)
        root.put("defaultFirmId", s.defaultFirmId)
        root.put("updatedAtMs", s.updatedAtMs)
        val byFirmObj = JSONObject()
        s.byFirm.forEach { (firmId, fs) ->
            val o = JSONObject()
            o.put("firmId", firmId)
            o.put("businessType", fs.businessType.name)
            o.put("stateCode", fs.stateCode)
            o.put("invoicePrefix", fs.invoicePrefix)
            o.put("quotationPrefix", fs.quotationPrefix)
            o.put("soPrefix", fs.soPrefix)
            o.put("proformaPrefix", fs.proformaPrefix)
            o.put("bosPrefix", fs.bosPrefix)
            o.put("creditNotePrefix", fs.creditNotePrefix)
            o.put("challanPrefix", fs.challanPrefix)
            o.put("poPrefix", fs.poPrefix)
            o.put("dnPrefix", fs.dnPrefix)
            o.put("brandPrefix", fs.brandPrefix)
            o.put("separator", fs.separator)
            o.put("showFinYear", fs.showFinYear)
            o.put("numberFormatMode", fs.numberFormatMode)
            o.put("padDigits", fs.padDigits)
            o.put("startNumber", fs.startNumber)
            o.put("dateFormat", fs.dateFormat)
            o.put("pdfTemplate", fs.pdfTemplate)
            o.put("invoiceTheme", fs.invoiceTheme)
            o.put("roundOffMode", fs.roundOffMode)
            o.put("showBankDetails", fs.showBankDetails)
            o.put("showAmountWords", fs.showAmountWords)
            o.put("showTaxInWords", fs.showTaxInWords)
            o.put("showDueDate", fs.showDueDate)
            o.put("showItemUnit", fs.showItemUnit)
            o.put("showTerms", fs.showTerms)
            o.put("showNotes", fs.showNotes)
            o.put("showHsnSummary", fs.showHsnSummary)
            o.put("showDeclaration", fs.showDeclaration)
            o.put("showCustomerSeal", fs.showCustomerSeal)
            o.put("showSystemGeneratedNote", fs.showSystemGeneratedNote)
            o.put("showUpi", fs.showUpi)
            o.put("showRoundOff", fs.showRoundOff)
            o.put("lowStockThreshold", fs.lowStockThreshold)
            o.put("openingCashBalance", fs.openingCashBalance)
            o.put("openingBankBalance", fs.openingBankBalance)
            o.put("openingBalanceDate", fs.openingBalanceDate)
            o.put("bankName", fs.bankName)
            o.put("bankAccountName", fs.bankAccountName)
            o.put("bankAccountNumber", fs.bankAccountNumber)
            o.put("bankAccountType", fs.bankAccountType)
            o.put("bankIfsc", fs.bankIfsc)
            o.put("upiId", fs.upiId)
            o.put("terms", fs.terms)
            o.put("declaration", fs.declaration)
            o.put("signatureLabel", fs.signatureLabel)
            o.put("gstSlabsCsv", fs.gstSlabsCsv)
            o.put("includeLegacySlabs", fs.includeLegacySlabs)
            o.put("defaultGstRate", fs.defaultGstRate)
            o.put("ewayThreshold", fs.ewayThreshold)
            o.put("tds194cIndPct", fs.tds194cIndPct)
            o.put("tds194cCoPct", fs.tds194cCoPct)
            o.put("clientPosJson", fs.clientPosJson)
            o.put("filingChecksJson", fs.filingChecksJson)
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
                    businessType = GstFirmBusinessType.fromName(o.optString("businessType", "SERVICE_PROVIDER")),
                    stateCode = o.optString("stateCode", "27"),
                    invoicePrefix = o.optString("invoicePrefix", "INV"),
                    quotationPrefix = o.optString("quotationPrefix", "QT"),
                    soPrefix = o.optString("soPrefix", "SO"),
                    proformaPrefix = o.optString("proformaPrefix", "EST"),
                    bosPrefix = o.optString("bosPrefix", "BOS"),
                    creditNotePrefix = o.optString("creditNotePrefix", "CN"),
                    challanPrefix = o.optString("challanPrefix", "DC"),
                    poPrefix = o.optString("poPrefix", "PO"),
                    dnPrefix = o.optString("dnPrefix", "DN"),
                    brandPrefix = o.optString("brandPrefix", ""),
                    separator = o.optString("separator", "/").ifBlank { "/" },
                    showFinYear = o.optBoolean("showFinYear", true),
                    numberFormatMode = o.optString("numberFormatMode", "branded"),
                    padDigits = o.optInt("padDigits", 4).coerceIn(1, 6),
                    startNumber = o.optInt("startNumber", 1).coerceAtLeast(1),
                    dateFormat = o.optString("dateFormat", "dd-mon-yyyy"),
                    pdfTemplate = o.optString("pdfTemplate", "executive"),
                    invoiceTheme = o.optString("invoiceTheme", "warm_stone"),
                    roundOffMode = o.optString("roundOffMode", "nearest"),
                    showBankDetails = o.optBoolean("showBankDetails", true),
                    showAmountWords = o.optBoolean("showAmountWords", true),
                    showTaxInWords = o.optBoolean("showTaxInWords", false),
                    showDueDate = o.optBoolean("showDueDate", true),
                    showItemUnit = o.optBoolean("showItemUnit", true),
                    showTerms = o.optBoolean("showTerms", true),
                    showNotes = o.optBoolean("showNotes", true),
                    showHsnSummary = o.optBoolean("showHsnSummary", false),
                    showDeclaration = o.optBoolean("showDeclaration", false),
                    showCustomerSeal = o.optBoolean("showCustomerSeal", false),
                    showSystemGeneratedNote = o.optBoolean("showSystemGeneratedNote", false),
                    showUpi = o.optBoolean("showUpi", false),
                    showRoundOff = o.optBoolean("showRoundOff", true),
                    lowStockThreshold = o.optDouble("lowStockThreshold", 5.0).takeIf { it.isFinite() } ?: 5.0,
                    openingCashBalance = o.optDouble("openingCashBalance", 0.0).takeIf { it.isFinite() } ?: 0.0,
                    openingBankBalance = o.optDouble("openingBankBalance", 0.0).takeIf { it.isFinite() } ?: 0.0,
                    openingBalanceDate = o.optString("openingBalanceDate", ""),
                    bankName = o.optString("bankName", ""),
                    bankAccountName = o.optString("bankAccountName", ""),
                    bankAccountNumber = o.optString("bankAccountNumber", ""),
                    bankAccountType = o.optString("bankAccountType", "CURRENT"),
                    bankIfsc = o.optString("bankIfsc", ""),
                    upiId = o.optString("upiId", ""),
                    terms = o.optString("terms", ""),
                    declaration = o.optString("declaration", "We declare that this invoice shows the actual price of the goods/services described and that all particulars are true and correct."),
                    signatureLabel = o.optString("signatureLabel", "AUTHORIZED SIGNATORY"),
                    gstSlabsCsv = o.optString("gstSlabsCsv", "0,5,18,40").ifBlank { "0,5,18,40" },
                    includeLegacySlabs = o.optBoolean("includeLegacySlabs", false),
                    defaultGstRate = o.optDouble("defaultGstRate", 18.0).takeIf { it.isFinite() && it in 0.0..100.0 } ?: 18.0,
                    ewayThreshold = o.optDouble("ewayThreshold", 50000.0).takeIf { it.isFinite() && it >= 0.0 } ?: 50000.0,
                    tds194cIndPct = o.optDouble("tds194cIndPct", 1.0).takeIf { it.isFinite() && it in 0.0..100.0 } ?: 1.0,
                    tds194cCoPct = o.optDouble("tds194cCoPct", 2.0).takeIf { it.isFinite() && it in 0.0..100.0 } ?: 2.0,
                    clientPosJson = o.optString("clientPosJson", ""),
                    filingChecksJson = o.optString("filingChecksJson", ""),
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
                put("firmId", p.firmId)
                put("type", p.type.name)
                put("name", p.name)
                put("gstin", p.gstin)
                put("stateCode", p.stateCode)
                put("phone", p.phone)
                put("email", p.email)
                put("address", p.address)
                put("shippingAddress", p.shippingAddress)
                put("creditDays", p.creditDays)
                put("creditLimit", p.creditLimit)
                put("openingBalance", p.openingBalance)
                put("openingIsDebit", p.openingIsDebit)
                put("notes", p.notes)
                put("updatedAtMs", p.updatedAtMs)
            })
        }
        return JSONObject().put("v", 2).put("parties", arr).toString()
    }

    fun parseParties(raw: String): List<GstParty> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONObject(raw).optJSONArray("parties") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                GstParty(
                    id = o.optString("id"),
                    firmId = o.optString("firmId"),
                    type = GstPartyType.fromName(o.optString("type")),
                    name = o.optString("name"),
                    gstin = o.optString("gstin"),
                    stateCode = o.optString("stateCode", "27"),
                    phone = o.optString("phone"),
                    email = o.optString("email"),
                    address = o.optString("address"),
                    shippingAddress = o.optString("shippingAddress"),
                    creditDays = o.optInt("creditDays", 30),
                    creditLimit = o.optDouble("creditLimit", 0.0),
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
                put("firmId", it.firmId)
                put("type", it.type.name)
                put("name", it.name)
                put("hsnSac", it.hsnSac)
                put("unit", it.unit)
                put("altUnit", it.altUnit)
                put("unitFactor", it.unitFactor)
                put("skuBarcode", it.skuBarcode)
                put("category", it.category)
                put("brand", it.brand)
                put("mrp", it.mrp)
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
        return JSONObject().put("v", 2).put("items", arr).toString()
    }

    fun parseItems(raw: String): List<GstItem> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONObject(raw).optJSONArray("items") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                GstItem(
                    id = o.optString("id"),
                    firmId = o.optString("firmId"),
                    type = GstItemType.fromName(o.optString("type")),
                    name = o.optString("name"),
                    hsnSac = o.optString("hsnSac"),
                    unit = o.optString("unit", "Nos"),
                    altUnit = o.optString("altUnit"),
                    unitFactor = o.optDouble("unitFactor", 1.0).takeIf { it.isFinite() && it > 0.0 } ?: 1.0,
                    skuBarcode = o.optString("skuBarcode"),
                    category = o.optString("category"),
                    brand = o.optString("brand"),
                    mrp = o.optDouble("mrp", 0.0),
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

    private fun serializeLine(l: GstLineItem): JSONObject = JSONObject().apply {
        put("itemId", l.itemId)
        put("name", l.name)
        put("description", l.description)
        put("itemType", l.itemType.name)
        put("hsnSac", l.hsnSac)
        put("quantity", l.quantity)
        put("unit", l.unit)
        put("baseUnit", l.baseUnit)
        put("altUnitUsed", l.altUnitUsed)
        put("unitFactor", l.unitFactor)
        put("freeQty", l.freeQty)
        put("serialNo", l.serialNo)
        put("returnCondition", l.returnCondition)
        put("rate", l.rate)
        put("discountType", l.discountType)
        put("discountValue", l.discountValue)
        put("discountPct", l.discountPct)
        put("billDiscShare", l.billDiscShare)
        put("purchaseCost", l.purchaseCost)
        put("isDeliveryCharge", l.isDeliveryCharge)
        put("gstRate", l.gstRate)
        put("grossAmount", l.grossAmount)
        put("discountAmount", l.discountAmount)
        put("taxableValue", l.taxableValue)
        put("cgstRate", l.cgstRate)
        put("cgstAmount", l.cgstAmount)
        put("sgstRate", l.sgstRate)
        put("sgstAmount", l.sgstAmount)
        put("utgstRate", l.utgstRate)
        put("utgstAmount", l.utgstAmount)
        put("igstRate", l.igstRate)
        put("igstAmount", l.igstAmount)
        put("lineTotal", l.lineTotal)
    }

    private fun parseLine(lo: JSONObject): GstLineItem = GstLineItem(
        itemId = lo.optString("itemId"),
        name = lo.optString("name"),
        description = lo.optString("description"),
        itemType = GstItemType.fromName(lo.optString("itemType")),
        hsnSac = lo.optString("hsnSac"),
        quantity = lo.optDouble("quantity", 1.0),
        unit = lo.optString("unit", "Nos"),
        baseUnit = lo.optString("baseUnit"),
        altUnitUsed = lo.optBoolean("altUnitUsed", false),
        unitFactor = lo.optDouble("unitFactor", 1.0).takeIf { it.isFinite() && it > 0.0 } ?: 1.0,
        freeQty = lo.optDouble("freeQty", 0.0),
        serialNo = lo.optString("serialNo"),
        returnCondition = lo.optString("returnCondition", "Good").ifBlank { "Good" },
        rate = lo.optDouble("rate", 0.0),
        discountType = lo.optString("discountType", "percent").ifBlank { "percent" },
        discountValue = lo.optDouble("discountValue", 0.0),
        discountPct = lo.optDouble("discountPct", 0.0),
        billDiscShare = lo.optDouble("billDiscShare", 0.0),
        purchaseCost = lo.optDouble("purchaseCost", 0.0),
        isDeliveryCharge = lo.optBoolean("isDeliveryCharge", false),
        gstRate = lo.optDouble("gstRate", 0.0),
        grossAmount = lo.optDouble("grossAmount", 0.0),
        discountAmount = lo.optDouble("discountAmount", 0.0),
        taxableValue = lo.optDouble("taxableValue", 0.0),
        cgstRate = lo.optDouble("cgstRate", 0.0),
        cgstAmount = lo.optDouble("cgstAmount", 0.0),
        sgstRate = lo.optDouble("sgstRate", 0.0),
        sgstAmount = lo.optDouble("sgstAmount", 0.0),
        utgstRate = lo.optDouble("utgstRate", 0.0),
        utgstAmount = lo.optDouble("utgstAmount", 0.0),
        igstRate = lo.optDouble("igstRate", 0.0),
        igstAmount = lo.optDouble("igstAmount", 0.0),
        lineTotal = lo.optDouble("lineTotal", 0.0)
    )

    private fun serializeStockMap(map: Map<String, Double>): JSONObject = JSONObject().apply {
        map.forEach { (k, v) -> put(k, v) }
    }

    private fun parseStockMap(obj: JSONObject?): Map<String, Double> {
        if (obj == null) return emptyMap()
        val out = linkedMapOf<String, Double>()
        obj.keys().forEach { k ->
            val v = obj.optDouble(k, 0.0)
            if (v.isFinite() && abs(v) > 0.0001) out[k] = v
        }
        return out
    }

    fun serializeDocuments(docs: List<GstDocument>): String {
        val arr = JSONArray()
        docs.forEach { d ->
            val linesArr = JSONArray()
            d.lines.forEach { linesArr.put(serializeLine(it)) }
            val chArr = JSONArray()
            d.absorbedChallanIds.forEach { chArr.put(it) }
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
                put("partyEmail", d.partyEmail)
                put("partyAddress", d.partyAddress)
                put("shippingAddress", d.shippingAddress)
                put("placeOfSupplyCode", d.placeOfSupplyCode)
                put("isInterState", d.isInterState)
                put("isIntraUt", d.isIntraUt)
                put("issueDate", d.issueDate)
                put("dueDate", d.dueDate)
                put("linkedDocId", d.linkedDocId)
                put("linkedDocNumber", d.linkedDocNumber)
                put("absorbedChallanIds", chArr)
                put("poNumber", d.poNumber)
                put("buyerOrderDate", d.buyerOrderDate)
                put("deliveryNote", d.deliveryNote)
                put("vehicleNumber", d.vehicleNumber)
                put("transportMode", d.transportMode)
                put("dispatchedThrough", d.dispatchedThrough)
                put("dispatchFrom", d.dispatchFrom)
                put("destination", d.destination)
                put("servicePeriodFrom", d.servicePeriodFrom)
                put("servicePeriodTo", d.servicePeriodTo)
                put("paymentTerms", d.paymentTerms)
                put("deliveryTerms", d.deliveryTerms)
                put("copyLabel", d.copyLabel)
                put("isTaxInclusive", d.isTaxInclusive)
                put("billDiscountType", d.billDiscountType)
                put("billDiscountValue", d.billDiscountValue)
                put("billDiscountBeforeGst", d.billDiscountBeforeGst)
                put("billDiscountAmount", d.billDiscountAmount)
                put("roundOffMode", d.roundOffMode)
                if (d.roundOffManual != null) put("roundOffManual", d.roundOffManual)
                put("lines", linesArr)
                put("stockApplied", serializeStockMap(d.stockApplied))
                put("subtotal", d.subtotal)
                put("discountTotal", d.discountTotal)
                put("taxableTotal", d.taxableTotal)
                put("cgstTotal", d.cgstTotal)
                put("sgstTotal", d.sgstTotal)
                put("utgstTotal", d.utgstTotal)
                put("igstTotal", d.igstTotal)
                put("roundOff", d.roundOff)
                put("grandTotal", d.grandTotal)
                put("paidAmount", d.paidAmount)
                put("receivedNowAmount", d.receivedNowAmount)
                put("receivedNowMode", d.receivedNowMode)
                put("estimatedProfit", d.estimatedProfit)
                put("status", d.status.name)
                put("workDetails", d.workDetails)
                put("notes", d.notes)
                put("customTerms", d.customTerms)
                put("internalNote", d.internalNote)
                put("amountInWords", d.amountInWords)
                put("updatedAtMs", d.updatedAtMs)
            })
        }
        return JSONObject().put("v", 2).put("docs", arr).toString()
    }

    fun parseDocuments(raw: String): List<GstDocument> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONObject(raw).optJSONArray("docs") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val linesArr = o.optJSONArray("lines") ?: JSONArray()
                val lines = (0 until linesArr.length()).mapNotNull { j ->
                    linesArr.optJSONObject(j)?.let { parseLine(it) }
                }
                val chArr = o.optJSONArray("absorbedChallanIds") ?: JSONArray()
                val absorbed = (0 until chArr.length()).mapNotNull { chArr.optString(it).takeIf { s -> s.isNotBlank() } }
                val roManual = if (o.has("roundOffManual") && !o.isNull("roundOffManual")) o.optDouble("roundOffManual") else null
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
                    partyEmail = o.optString("partyEmail"),
                    partyAddress = o.optString("partyAddress"),
                    shippingAddress = o.optString("shippingAddress"),
                    placeOfSupplyCode = o.optString("placeOfSupplyCode", "27"),
                    isInterState = o.optBoolean("isInterState", false),
                    isIntraUt = o.optBoolean("isIntraUt", false),
                    issueDate = o.optString("issueDate"),
                    dueDate = o.optString("dueDate"),
                    linkedDocId = o.optString("linkedDocId"),
                    linkedDocNumber = o.optString("linkedDocNumber"),
                    absorbedChallanIds = absorbed,
                    poNumber = o.optString("poNumber"),
                    buyerOrderDate = o.optString("buyerOrderDate"),
                    deliveryNote = o.optString("deliveryNote"),
                    vehicleNumber = o.optString("vehicleNumber"),
                    transportMode = o.optString("transportMode"),
                    dispatchedThrough = o.optString("dispatchedThrough"),
                    dispatchFrom = o.optString("dispatchFrom"),
                    destination = o.optString("destination"),
                    servicePeriodFrom = o.optString("servicePeriodFrom"),
                    servicePeriodTo = o.optString("servicePeriodTo"),
                    paymentTerms = o.optString("paymentTerms"),
                    deliveryTerms = o.optString("deliveryTerms"),
                    copyLabel = o.optString("copyLabel", "ORIGINAL FOR RECIPIENT"),
                    isTaxInclusive = o.optBoolean("isTaxInclusive", false),
                    billDiscountType = o.optString("billDiscountType", "fixed"),
                    billDiscountValue = o.optDouble("billDiscountValue", 0.0),
                    billDiscountBeforeGst = o.optBoolean("billDiscountBeforeGst", false),
                    billDiscountAmount = o.optDouble("billDiscountAmount", 0.0),
                    roundOffMode = o.optString("roundOffMode", "nearest"),
                    roundOffManual = roManual,
                    lines = lines,
                    stockApplied = parseStockMap(o.optJSONObject("stockApplied")),
                    subtotal = o.optDouble("subtotal", 0.0),
                    discountTotal = o.optDouble("discountTotal", 0.0),
                    taxableTotal = o.optDouble("taxableTotal", 0.0),
                    cgstTotal = o.optDouble("cgstTotal", 0.0),
                    sgstTotal = o.optDouble("sgstTotal", 0.0),
                    utgstTotal = o.optDouble("utgstTotal", 0.0),
                    igstTotal = o.optDouble("igstTotal", 0.0),
                    roundOff = o.optDouble("roundOff", 0.0),
                    grandTotal = o.optDouble("grandTotal", 0.0),
                    paidAmount = o.optDouble("paidAmount", 0.0),
                    receivedNowAmount = o.optDouble("receivedNowAmount", 0.0),
                    receivedNowMode = o.optString("receivedNowMode"),
                    estimatedProfit = o.optDouble("estimatedProfit", 0.0),
                    status = GstDocStatus.fromName(o.optString("status")),
                    workDetails = o.optString("workDetails"),
                    notes = o.optString("notes"),
                    customTerms = o.optString("customTerms"),
                    internalNote = o.optString("internalNote"),
                    amountInWords = o.optString("amountInWords"),
                    updatedAtMs = o.optLong("updatedAtMs", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun serializePurchaseOrders(list: List<GstPurchaseOrder>): String {
        val arr = JSONArray()
        list.forEach { po ->
            val linesArr = JSONArray()
            po.lines.forEach { linesArr.put(serializeLine(it)) }
            arr.put(JSONObject().apply {
                put("id", po.id)
                put("firmId", po.firmId)
                put("poNumber", po.poNumber)
                put("fyKey", po.fyKey)
                put("vendorId", po.vendorId)
                put("vendorName", po.vendorName)
                put("vendorGstin", po.vendorGstin)
                put("vendorStateCode", po.vendorStateCode)
                put("issueDate", po.issueDate)
                put("expectedDate", po.expectedDate)
                put("lines", linesArr)
                put("taxableTotal", po.taxableTotal)
                put("totalTax", po.totalTax)
                put("grandTotal", po.grandTotal)
                put("status", po.status.name)
                put("notes", po.notes)
                put("updatedAtMs", po.updatedAtMs)
            })
        }
        return JSONObject().put("v", 1).put("purchaseOrders", arr).toString()
    }

    fun parsePurchaseOrders(raw: String): List<GstPurchaseOrder> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONObject(raw).optJSONArray("purchaseOrders") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val linesArr = o.optJSONArray("lines") ?: JSONArray()
                val lines = (0 until linesArr.length()).mapNotNull { j -> linesArr.optJSONObject(j)?.let { parseLine(it) } }
                GstPurchaseOrder(
                    id = o.optString("id"),
                    firmId = o.optString("firmId"),
                    poNumber = o.optString("poNumber"),
                    fyKey = o.optString("fyKey"),
                    vendorId = o.optString("vendorId"),
                    vendorName = o.optString("vendorName"),
                    vendorGstin = o.optString("vendorGstin"),
                    vendorStateCode = o.optString("vendorStateCode", "27"),
                    issueDate = o.optString("issueDate"),
                    expectedDate = o.optString("expectedDate"),
                    lines = lines,
                    taxableTotal = o.optDouble("taxableTotal", 0.0),
                    totalTax = o.optDouble("totalTax", 0.0),
                    grandTotal = o.optDouble("grandTotal", 0.0),
                    status = GstOrderStatus.fromName(o.optString("status")),
                    notes = o.optString("notes"),
                    updatedAtMs = o.optLong("updatedAtMs", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun serializePurchases(list: List<GstPurchaseBill>): String {
        val arr = JSONArray()
        list.forEach { pb ->
            val linesArr = JSONArray()
            pb.lines.forEach { linesArr.put(serializeLine(it)) }
            arr.put(JSONObject().apply {
                put("id", pb.id)
                put("firmId", pb.firmId)
                put("billNumber", pb.billNumber)
                put("vendorInvoiceNo", pb.vendorInvoiceNo)
                put("fyKey", pb.fyKey)
                put("vendorId", pb.vendorId)
                put("vendorName", pb.vendorName)
                put("vendorGstin", pb.vendorGstin)
                put("vendorStateCode", pb.vendorStateCode)
                put("firmStateCode", pb.firmStateCode)
                put("isInterState", pb.isInterState)
                put("isIntraUt", pb.isIntraUt)
                put("billDate", pb.billDate)
                put("dueDate", pb.dueDate)
                put("linkedPoId", pb.linkedPoId)
                put("linkedPoNumber", pb.linkedPoNumber)
                put("lines", linesArr)
                put("stockApplied", serializeStockMap(pb.stockApplied))
                put("taxableTotal", pb.taxableTotal)
                put("cgstTotal", pb.cgstTotal)
                put("sgstTotal", pb.sgstTotal)
                put("utgstTotal", pb.utgstTotal)
                put("igstTotal", pb.igstTotal)
                put("roundOff", pb.roundOff)
                put("grandTotal", pb.grandTotal)
                put("paidAmount", pb.paidAmount)
                put("status", pb.status.name)
                put("notes", pb.notes)
                put("updatedAtMs", pb.updatedAtMs)
            })
        }
        return JSONObject().put("v", 1).put("purchases", arr).toString()
    }

    fun parsePurchases(raw: String): List<GstPurchaseBill> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONObject(raw).optJSONArray("purchases") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val linesArr = o.optJSONArray("lines") ?: JSONArray()
                val lines = (0 until linesArr.length()).mapNotNull { j -> linesArr.optJSONObject(j)?.let { parseLine(it) } }
                GstPurchaseBill(
                    id = o.optString("id"),
                    firmId = o.optString("firmId"),
                    billNumber = o.optString("billNumber"),
                    vendorInvoiceNo = o.optString("vendorInvoiceNo"),
                    fyKey = o.optString("fyKey"),
                    vendorId = o.optString("vendorId"),
                    vendorName = o.optString("vendorName"),
                    vendorGstin = o.optString("vendorGstin"),
                    vendorStateCode = o.optString("vendorStateCode", "27"),
                    firmStateCode = o.optString("firmStateCode", "27"),
                    isInterState = o.optBoolean("isInterState", false),
                    isIntraUt = o.optBoolean("isIntraUt", false),
                    billDate = o.optString("billDate"),
                    dueDate = o.optString("dueDate"),
                    linkedPoId = o.optString("linkedPoId"),
                    linkedPoNumber = o.optString("linkedPoNumber"),
                    lines = lines,
                    stockApplied = parseStockMap(o.optJSONObject("stockApplied")),
                    taxableTotal = o.optDouble("taxableTotal", 0.0),
                    cgstTotal = o.optDouble("cgstTotal", 0.0),
                    sgstTotal = o.optDouble("sgstTotal", 0.0),
                    utgstTotal = o.optDouble("utgstTotal", 0.0),
                    igstTotal = o.optDouble("igstTotal", 0.0),
                    roundOff = o.optDouble("roundOff", 0.0),
                    grandTotal = o.optDouble("grandTotal", 0.0),
                    paidAmount = o.optDouble("paidAmount", 0.0),
                    status = GstDocStatus.fromName(o.optString("status", "SENT")),
                    notes = o.optString("notes"),
                    updatedAtMs = o.optLong("updatedAtMs", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun serializeDebitNotes(list: List<GstDebitNote>): String {
        val arr = JSONArray()
        list.forEach { dn ->
            val linesArr = JSONArray()
            dn.lines.forEach { linesArr.put(serializeLine(it)) }
            arr.put(JSONObject().apply {
                put("id", dn.id)
                put("firmId", dn.firmId)
                put("dnNumber", dn.dnNumber)
                put("fyKey", dn.fyKey)
                put("vendorId", dn.vendorId)
                put("vendorName", dn.vendorName)
                put("vendorGstin", dn.vendorGstin)
                put("vendorStateCode", dn.vendorStateCode)
                put("firmStateCode", dn.firmStateCode)
                put("isInterState", dn.isInterState)
                put("issueDate", dn.issueDate)
                put("linkedPurchaseId", dn.linkedPurchaseId)
                put("linkedPurchaseNumber", dn.linkedPurchaseNumber)
                put("reason", dn.reason)
                put("lines", linesArr)
                put("stockApplied", serializeStockMap(dn.stockApplied))
                put("taxableTotal", dn.taxableTotal)
                put("cgstTotal", dn.cgstTotal)
                put("sgstTotal", dn.sgstTotal)
                put("utgstTotal", dn.utgstTotal)
                put("igstTotal", dn.igstTotal)
                put("grandTotal", dn.grandTotal)
                put("updatedAtMs", dn.updatedAtMs)
            })
        }
        return JSONObject().put("v", 1).put("debitNotes", arr).toString()
    }

    fun parseDebitNotes(raw: String): List<GstDebitNote> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONObject(raw).optJSONArray("debitNotes") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val linesArr = o.optJSONArray("lines") ?: JSONArray()
                val lines = (0 until linesArr.length()).mapNotNull { j -> linesArr.optJSONObject(j)?.let { parseLine(it) } }
                GstDebitNote(
                    id = o.optString("id"),
                    firmId = o.optString("firmId"),
                    dnNumber = o.optString("dnNumber"),
                    fyKey = o.optString("fyKey"),
                    vendorId = o.optString("vendorId"),
                    vendorName = o.optString("vendorName"),
                    vendorGstin = o.optString("vendorGstin"),
                    vendorStateCode = o.optString("vendorStateCode", "27"),
                    firmStateCode = o.optString("firmStateCode", "27"),
                    isInterState = o.optBoolean("isInterState", false),
                    issueDate = o.optString("issueDate"),
                    linkedPurchaseId = o.optString("linkedPurchaseId"),
                    linkedPurchaseNumber = o.optString("linkedPurchaseNumber"),
                    reason = o.optString("reason"),
                    lines = lines,
                    stockApplied = parseStockMap(o.optJSONObject("stockApplied")),
                    taxableTotal = o.optDouble("taxableTotal", 0.0),
                    cgstTotal = o.optDouble("cgstTotal", 0.0),
                    sgstTotal = o.optDouble("sgstTotal", 0.0),
                    utgstTotal = o.optDouble("utgstTotal", 0.0),
                    igstTotal = o.optDouble("igstTotal", 0.0),
                    grandTotal = o.optDouble("grandTotal", 0.0),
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
        moves.take(500).forEach { m ->
            arr.put(JSONObject().apply {
                put("id", m.id)
                put("firmId", m.firmId)
                put("itemId", m.itemId)
                put("itemName", m.itemName)
                put("moveType", m.moveType.name)
                put("qtyDelta", m.qtyDelta)
                put("reason", m.reason)
                put("refDocId", m.refDocId)
                put("refDocNumber", m.refDocNumber)
                put("date", m.date)
                put("note", m.note)
                put("timestampMs", m.timestampMs)
            })
        }
        return JSONObject().put("v", 2).put("moves", arr).toString()
    }

    fun parseStockLog(raw: String): List<GstStockMovement> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONObject(raw).optJSONArray("moves") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                GstStockMovement(
                    id = o.optString("id"),
                    firmId = o.optString("firmId"),
                    itemId = o.optString("itemId"),
                    itemName = o.optString("itemName"),
                    moveType = GstStockMoveType.fromName(o.optString("moveType")),
                    qtyDelta = o.optDouble("qtyDelta", 0.0),
                    reason = o.optString("reason"),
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
