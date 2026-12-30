package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.model.BusinessProfile
import com.example.data.model.GstDocument
import com.example.data.model.GstFirmSettings
import com.example.data.model.GstMonthlySummary
import com.example.data.model.IndianStates
import com.example.data.model.PartyLedgerSummary
import com.example.data.model.PayrollFormatters
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * Generates formal A4 GST Documents (Tax Invoice, Quotation, Bill of Supply,
 * Credit Note, Delivery Challan) and Party Account Statements using native PdfDocument.
 */
object GstPdfGenerator {

    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 32f
    private const val CONTENT_W = PAGE_W - MARGIN * 2f

    private val EMERALD = Color.parseColor("#059669")
    private val EMERALD_BG = Color.parseColor("#ECFDF5")
    private val INK = Color.parseColor("#0F172A")
    private val MUTED = Color.parseColor("#475569")
    private val LINE = Color.parseColor("#CBD5E1")
    private val SUBTLE_BG = Color.parseColor("#F8FAFC")

    fun generateDocumentPdf(
        context: Context,
        doc: GstDocument,
        firm: BusinessProfile?,
        firmSettings: GstFirmSettings
    ): File {
        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create()
        val page = pdf.startPage(pageInfo)
        val canvas = page.canvas

        var y = MARGIN
        val borderPaint = paint(LINE, 0.8f, Paint.Style.STROKE)
        val fillSubtle = paint(SUBTLE_BG, 0f, Paint.Style.FILL)
        val fillEmerald = paint(EMERALD_BG, 0f, Paint.Style.FILL)
        val headPaint = textPaint(INK, 14f, bold = true)
        val brandPaint = textPaint(EMERALD, 11f, bold = true)
        val titlePaint = textPaint(Color.WHITE, 12f, bold = true)
        val boldPaint = textPaint(INK, 8.5f, bold = true)
        val bodyPaint = textPaint(INK, 8.2f, bold = false)
        val mutedPaint = textPaint(MUTED, 7.6f, bold = false)
        val smallBold = textPaint(INK, 7.5f, bold = true)
        val monoPaint = textPaint(INK, 8f, bold = false, mono = true)
        val monoBold = textPaint(INK, 8.3f, bold = true, mono = true)

        // Outer frame
        val frameTop = y
        canvas.drawRect(RectF(MARGIN, y, MARGIN + CONTENT_W, y + 72f), fillEmerald)

        // Firm letterhead left
        val firmName = firm?.companyName?.ifBlank { doc.firmName } ?: doc.firmName.ifBlank { "CrewBook Firm" }
        canvas.drawText(firmName.uppercase(Locale.US), MARGIN + 12f, y + 20f, headPaint)
        val firmAddr = firm?.address.orEmpty().ifBlank { "India" }.take(86)
        canvas.drawText(firmAddr, MARGIN + 12f, y + 34f, mutedPaint)
        val gstinLine = buildString {
            val g = firm?.gstNumber?.ifBlank { doc.firmGstin } ?: doc.firmGstin
            if (g.isNotBlank()) append("GSTIN: $g  ")
            val pan = firm?.panNumber.orEmpty()
            if (pan.isNotBlank()) append("PAN: $pan  ")
            append("State: ${IndianStates.labelForCode(doc.firmStateCode)}")
        }
        canvas.drawText(gstinLine, MARGIN + 12f, y + 47f, smallBold)
        val contactLine = listOfNotNull(
            firm?.phone?.takeIf { it.isNotBlank() }?.let { "Ph: $it" },
            firm?.email?.takeIf { it.isNotBlank() }
        ).joinToString("  ·  ")
        if (contactLine.isNotBlank()) {
            canvas.drawText(contactLine, MARGIN + 12f, y + 60f, mutedPaint)
        }

        // Document title pill right
        val badgeW = 166f
        val badgeRect = RectF(MARGIN + CONTENT_W - badgeW - 10f, y + 12f, MARGIN + CONTENT_W - 10f, y + 38f)
        canvas.drawRoundRect(badgeRect, 5f, 5f, paint(EMERALD, 0f, Paint.Style.FILL))
        val docTitle = doc.docType.label.uppercase(Locale.US)
        val tw = titlePaint.measureText(docTitle)
        canvas.drawText(docTitle, badgeRect.centerX() - tw / 2f, badgeRect.centerY() + 4f, titlePaint)
        val copyTag = if (doc.docType.appliesGst) "ORIGINAL FOR RECIPIENT" else "COMMERCIAL DOCUMENT"
        val cw = mutedPaint.measureText(copyTag)
        canvas.drawText(copyTag, badgeRect.centerX() - cw / 2f, y + 53f, mutedPaint)

        y += 72f
        canvas.drawLine(MARGIN, y, MARGIN + CONTENT_W, y, borderPaint)

        // Meta row: Bill To (left) | Invoice Meta (right)
        val midX = MARGIN + CONTENT_W * 0.56f
        val metaH = 82f
        canvas.drawLine(midX, y, midX, y + metaH, borderPaint)

        // Left: Buyer
        canvas.drawText("BILL TO / PARTY", MARGIN + 10f, y + 14f, brandPaint.apply { textSize = 7.6f })
        canvas.drawText(doc.partyName.ifBlank { "—" }.take(46), MARGIN + 10f, y + 28f, boldPaint)
        val partyAddrLines = wrapText(doc.partyAddress.ifBlank { "—" }, 48, 2)
        partyAddrLines.forEachIndexed { idx, line ->
            canvas.drawText(line, MARGIN + 10f, y + 40f + idx * 10.5f, mutedPaint)
        }
        val buyerMeta = buildString {
            if (doc.partyGstin.isNotBlank()) append("GSTIN: ${doc.partyGstin}   ")
            if (doc.partyPhone.isNotBlank()) append("Ph: ${doc.partyPhone}")
        }
        if (buyerMeta.isNotBlank()) {
            canvas.drawText(buyerMeta, MARGIN + 10f, y + 63f, smallBold)
        }
        canvas.drawText(
            "Place of Supply: ${IndianStates.labelForCode(doc.placeOfSupplyCode)} (${if (doc.isInterState) "Inter-State IGST" else "Intra-State CGST+SGST"})",
            MARGIN + 10f, y + 75f, mutedPaint
        )

        // Right: Invoice Meta
        val mx = midX + 10f
        fun metaPair(label: String, value: String, py: Float) {
            canvas.drawText(label, mx, py, mutedPaint)
            val vw = monoBold.measureText(value)
            canvas.drawText(value, MARGIN + CONTENT_W - 10f - vw, py, monoBold)
        }
        metaPair("${doc.docType.shortLabel} No.", doc.docNumber.ifBlank { "DRAFT" }, y + 16f)
        metaPair("Issue Date", GstTaxEngine.formatDisplayDate(doc.issueDate).ifBlank { doc.issueDate }, y + 29f)
        metaPair("Due Date", GstTaxEngine.formatDisplayDate(doc.dueDate).ifBlank { "—" }, y + 42f)
        if (doc.siteLocation.isNotBlank()) metaPair("Site", doc.siteLocation.take(20), y + 55f)
        val extraRef = listOfNotNull(
            doc.poNumber.takeIf { it.isNotBlank() }?.let { "PO: $it" },
            doc.vehicleNumber.takeIf { it.isNotBlank() }?.let { "Veh: $it" },
            doc.transportMode.takeIf { it.isNotBlank() },
            doc.dispatchFrom.takeIf { it.isNotBlank() }?.let { "From: $it" }
        ).joinToString(" · ")
        if (extraRef.isNotBlank()) metaPair("Dispatch", extraRef.take(24), y + 68f)
        else if (doc.linkedDocNumber.isNotBlank()) metaPair("Ref Doc", doc.linkedDocNumber.take(18), y + 68f)

        y += metaH
        canvas.drawLine(MARGIN, y, MARGIN + CONTENT_W, y, borderPaint)

        // Items Table Header
        val hdrH = 22f
        canvas.drawRect(RectF(MARGIN, y, MARGIN + CONTENT_W, y + hdrH), paint(INK, 0f, Paint.Style.FILL))
        val thPaint = textPaint(Color.WHITE, 7.2f, bold = true)
        val colSr = MARGIN + 6f
        val colDesc = MARGIN + 26f
        val colHsn = MARGIN + 205f
        val colQty = MARGIN + 258f
        val colRate = MARGIN + 306f
        val colDisc = MARGIN + 362f
        val colTax = MARGIN + 402f
        val colAmt = MARGIN + CONTENT_W - 8f

        canvas.drawText("#", colSr, y + 14f, thPaint)
        canvas.drawText("ITEM / DESCRIPTION", colDesc, y + 14f, thPaint)
        canvas.drawText("HSN/SAC", colHsn, y + 14f, thPaint)
        canvas.drawText("QTY", colQty, y + 14f, thPaint)
        canvas.drawText(if (doc.isTaxInclusive) "RATE(I)" else "RATE", colRate, y + 14f, thPaint)
        canvas.drawText("DISC", colDisc, y + 14f, thPaint)
        canvas.drawText(if (doc.docType.appliesGst) "GST %" else "TAX", colTax, y + 14f, thPaint)
        drawRight(canvas, "TOTAL (₹)", colAmt, y + 14f, thPaint)

        y += hdrH

        // Rows
        val maxRows = doc.lines.take(18)
        maxRows.forEachIndexed { idx, line ->
            val rowH = 24f
            if (idx % 2 == 1) {
                canvas.drawRect(RectF(MARGIN, y, MARGIN + CONTENT_W, y + rowH), fillSubtle)
            }
            canvas.drawText("${idx + 1}", colSr, y + 15f, monoPaint)
            canvas.drawText(line.name.take(36), colDesc, y + 15f, bodyPaint)
            canvas.drawText(line.hsnSac.ifBlank { "—" }.take(8), colHsn, y + 15f, monoPaint)
            canvas.drawText("${trimQty(line.quantity)} ${line.unit.take(4)}", colQty, y + 15f, monoPaint)
            canvas.drawText(formatPlain(line.rate), colRate, y + 15f, monoPaint)
            canvas.drawText(if (line.discountPct > 0.0) "${trimQty(line.discountPct)}%" else "—", colDisc, y + 15f, monoPaint)
            canvas.drawText(if (doc.docType.appliesGst) "${trimQty(line.gstRate)}%" else "0%", colTax, y + 15f, monoPaint)
            drawRight(canvas, formatPlain(line.lineTotal), colAmt, y + 15f, monoBold)
            y += rowH
            canvas.drawLine(MARGIN, y, MARGIN + CONTENT_W, y, borderPaint)
        }

        if (doc.lines.size > 18) {
            canvas.drawText("... +${doc.lines.size - 18} additional item(s)", colDesc, y + 12f, mutedPaint)
            y += 18f
        }

        // Totals + Bank Details side by side
        val totalsTop = y.coerceAtLeast(frameTop + 290f)
        if (totalsTop > y) {
            canvas.drawLine(MARGIN, totalsTop, MARGIN + CONTENT_W, totalsTop, borderPaint)
            y = totalsTop
        }

        val leftW = CONTENT_W * 0.54f
        val splitX = MARGIN + leftW
        val boxH = 122f
        canvas.drawLine(splitX, y, splitX, y + boxH, borderPaint)

        // Left: Amount in words + Bank details
        canvas.drawText("AMOUNT IN WORDS", MARGIN + 10f, y + 14f, brandPaint.apply { textSize = 7.2f })
        wrapText(doc.amountInWords.ifBlank { GstTaxEngine.amountInWordsInr(doc.grandTotal) }, 48, 2).forEachIndexed { idx, l ->
            canvas.drawText(l, MARGIN + 10f, y + 26f + idx * 10.5f, boldPaint)
        }

        var by = y + 58f
        if (firmSettings.bankName.isNotBlank() || firmSettings.bankAccountNumber.isNotBlank() || firmSettings.upiId.isNotBlank()) {
            canvas.drawText("BANK & PAYMENT DETAILS", MARGIN + 10f, by, brandPaint.apply { textSize = 7.2f })
            by += 11f
            if (firmSettings.bankName.isNotBlank()) {
                canvas.drawText("Bank: ${firmSettings.bankName}", MARGIN + 10f, by, bodyPaint); by += 10.5f
            }
            if (firmSettings.bankAccountNumber.isNotBlank()) {
                canvas.drawText("A/c: ${firmSettings.bankAccountNumber}  IFSC: ${firmSettings.bankIfsc}", MARGIN + 10f, by, monoPaint); by += 10.5f
            }
            if (firmSettings.upiId.isNotBlank()) {
                canvas.drawText("UPI ID: ${firmSettings.upiId}", MARGIN + 10f, by, monoBold); by += 10.5f
                val dueAmt = if (doc.balanceDue > 0.5) doc.balanceDue else doc.grandTotal
                val upiPill = RectF(MARGIN + 10f, by - 2f, MARGIN + 224f, by + 16f)
                canvas.drawRoundRect(upiPill, 4f, 4f, fillEmerald)
                canvas.drawText(
                    "UPI PAY · ₹ ${formatPlain(dueAmt)} · Ref ${doc.docNumber.ifBlank { "INV" }.take(14)}",
                    MARGIN + 16f, by + 10f,
                    textPaint(EMERALD, 6.9f, bold = true, mono = true)
                )
            }
        }

        // Right: Totals
        var ty = y + 15f
        fun totalRow(label: String, value: String, bold: Boolean = false, accent: Boolean = false) {
            val lp = if (bold) boldPaint else mutedPaint
            val vp = if (accent) textPaint(EMERALD, 10.5f, bold = true, mono = true) else if (bold) monoBold else monoPaint
            canvas.drawText(label, splitX + 10f, ty, lp)
            drawRight(canvas, value, MARGIN + CONTENT_W - 10f, ty, vp)
            ty += if (accent) 18f else 13.5f
        }
        totalRow("Subtotal", "₹ ${formatPlain(doc.subtotal)}")
        if (doc.discountTotal > 0.0) totalRow("Discount", "- ₹ ${formatPlain(doc.discountTotal)}")
        totalRow("Taxable Value", "₹ ${formatPlain(doc.taxableTotal)}", bold = true)
        if (doc.docType.appliesGst) {
            if (doc.isInterState) {
                totalRow("IGST", "₹ ${formatPlain(doc.igstTotal)}")
            } else {
                totalRow("CGST", "₹ ${formatPlain(doc.cgstTotal)}")
                totalRow("SGST", "₹ ${formatPlain(doc.sgstTotal)}")
            }
        }
        if (kotlin.math.abs(doc.roundOff) > 0.001) {
            totalRow("Round Off", String.format(Locale.US, "%+.2f", doc.roundOff))
        }
        canvas.drawLine(splitX, ty - 7f, MARGIN + CONTENT_W, ty - 7f, borderPaint)
        canvas.drawRect(RectF(splitX, ty - 6f, MARGIN + CONTENT_W, ty + 16f), fillEmerald)
        ty += 8f
        totalRow("GRAND TOTAL", "₹ ${formatPlain(doc.grandTotal)}", bold = true, accent = true)
        if (doc.paidAmount > 0.0) {
            totalRow("Paid", "₹ ${formatPlain(doc.paidAmount)}")
            totalRow("Balance Due", "₹ ${formatPlain(doc.balanceDue)}", bold = true)
        }

        y += boxH
        canvas.drawLine(MARGIN, y, MARGIN + CONTENT_W, y, borderPaint)

        // HSN/SAC Summary Table (compact)
        val hsnRows = GstTaxEngine.buildHsnSummary(listOf(doc))
        if (doc.docType.appliesGst && hsnRows.isNotEmpty() && y + 70f < PAGE_H - 120f) {
            canvas.drawRect(RectF(MARGIN, y, MARGIN + CONTENT_W, y + 17f), fillSubtle)
            canvas.drawText("HSN/SAC TAX SUMMARY", MARGIN + 10f, y + 12f, smallBold)
            drawRight(canvas, "TAXABLE", MARGIN + 230f, y + 12f, smallBold)
            drawRight(canvas, "CGST", MARGIN + 315f, y + 12f, smallBold)
            drawRight(canvas, "SGST", MARGIN + 395f, y + 12f, smallBold)
            drawRight(canvas, "IGST", MARGIN + 465f, y + 12f, smallBold)
            drawRight(canvas, "TOTAL TAX", MARGIN + CONTENT_W - 10f, y + 12f, smallBold)
            y += 17f
            hsnRows.take(6).forEach { r ->
                canvas.drawText("${r.hsnSac} (${trimQty(r.gstRate)}%)", MARGIN + 10f, y + 12f, monoPaint)
                drawRight(canvas, formatPlain(r.taxableValue), MARGIN + 230f, y + 12f, monoPaint)
                drawRight(canvas, formatPlain(r.cgstAmount), MARGIN + 315f, y + 12f, monoPaint)
                drawRight(canvas, formatPlain(r.sgstAmount), MARGIN + 395f, y + 12f, monoPaint)
                drawRight(canvas, formatPlain(r.igstAmount), MARGIN + 465f, y + 12f, monoPaint)
                drawRight(canvas, formatPlain(r.totalTax), MARGIN + CONTENT_W - 10f, y + 12f, monoBold)
                y += 15f
            }
            canvas.drawLine(MARGIN, y, MARGIN + CONTENT_W, y, borderPaint)
        }

        // Terms & Signatures
        val sigH = 88f
        canvas.drawLine(splitX, y, splitX, y + sigH, borderPaint)
        canvas.drawText("TERMS & CONDITIONS", MARGIN + 10f, y + 14f, brandPaint.apply { textSize = 7.2f })
        val termLines = (doc.notes.takeIf { it.isNotBlank() }?.let { "Note: $it\n" }.orEmpty() + firmSettings.terms)
            .lines().filter { it.isNotBlank() }.take(5)
        termLines.forEachIndexed { idx, line ->
            canvas.drawText(line.take(56), MARGIN + 10f, y + 26f + idx * 10.5f, mutedPaint)
        }

        val authTitle = "For $firmName"
        drawRight(canvas, authTitle.take(36), MARGIN + CONTENT_W - 10f, y + 18f, boldPaint)
        canvas.drawLine(splitX + 60f, y + 64f, MARGIN + CONTENT_W - 14f, y + 64f, borderPaint)
        drawRight(canvas, "Authorised Signatory", MARGIN + CONTENT_W - 14f, y + 76f, mutedPaint)

        y += sigH
        canvas.drawRect(RectF(MARGIN, frameTop, MARGIN + CONTENT_W, y), borderPaint)

        val footer = "Generated by CrewBook GST Billing"
        val fw = mutedPaint.measureText(footer)
        canvas.drawText(footer, PAGE_W / 2f - fw / 2f, PAGE_H - 18f, mutedPaint)

        pdf.finishPage(page)
        val outDir = File(context.cacheDir, "gst_pdfs").apply { mkdirs() }
        val safeName = doc.docNumber.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { doc.id.ifBlank { "doc" } }
        val outFile = File(outDir, "CrewBook_${safeName}.pdf")
        FileOutputStream(outFile).use { pdf.writeTo(it) }
        pdf.close()
        return outFile
    }

    fun generatePartyStatementPdf(
        context: Context,
        ledger: PartyLedgerSummary,
        firmName: String
    ): File {
        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create()
        val page = pdf.startPage(pageInfo)
        val canvas = page.canvas

        val borderPaint = paint(LINE, 0.8f, Paint.Style.STROKE)
        val headPaint = textPaint(INK, 14f, bold = true)
        val boldPaint = textPaint(INK, 8.5f, bold = true)
        val mutedPaint = textPaint(MUTED, 7.6f, bold = false)
        val monoPaint = textPaint(INK, 7.8f, bold = false, mono = true)
        val monoBold = textPaint(INK, 8f, bold = true, mono = true)

        var y = MARGIN
        canvas.drawRect(RectF(MARGIN, y, MARGIN + CONTENT_W, y + 54f), paint(EMERALD_BG, 0f, Paint.Style.FILL))
        canvas.drawText("ACCOUNT STATEMENT / LEDGER", MARGIN + 12f, y + 20f, headPaint)
        canvas.drawText("$firmName  ·  Party: ${ledger.party.name}", MARGIN + 12f, y + 35f, boldPaint)
        val balTag = if (ledger.closingBalance >= 0) "Receivable (Dr): ₹ ${formatPlain(ledger.closingBalance)}" else "Payable / Adv (Cr): ₹ ${formatPlain(-ledger.closingBalance)}"
        drawRight(canvas, balTag, MARGIN + CONTENT_W - 12f, y + 35f, textPaint(EMERALD, 9.5f, bold = true, mono = true))
        y += 64f

        canvas.drawRect(RectF(MARGIN, y, MARGIN + CONTENT_W, y + 20f), paint(INK, 0f, Paint.Style.FILL))
        val th = textPaint(Color.WHITE, 7.2f, bold = true)
        canvas.drawText("DATE", MARGIN + 6f, y + 13f, th)
        canvas.drawText("REF NO.", MARGIN + 72f, y + 13f, th)
        canvas.drawText("DESCRIPTION", MARGIN + 162f, y + 13f, th)
        drawRight(canvas, "DEBIT (₹)", MARGIN + 380f, y + 13f, th)
        drawRight(canvas, "CREDIT (₹)", MARGIN + 455f, y + 13f, th)
        drawRight(canvas, "BALANCE (₹)", MARGIN + CONTENT_W - 8f, y + 13f, th)
        y += 20f

        ledger.entries.take(30).forEachIndexed { idx, e ->
            if (idx % 2 == 1) {
                canvas.drawRect(RectF(MARGIN, y, MARGIN + CONTENT_W, y + 18f), paint(SUBTLE_BG, 0f, Paint.Style.FILL))
            }
            canvas.drawText(e.date.take(10), MARGIN + 6f, y + 12f, monoPaint)
            canvas.drawText(e.refNumber.take(16), MARGIN + 72f, y + 12f, monoPaint)
            canvas.drawText(e.description.take(30), MARGIN + 162f, y + 12f, mutedPaint)
            drawRight(canvas, if (e.debit > 0) formatPlain(e.debit) else "—", MARGIN + 380f, y + 12f, monoPaint)
            drawRight(canvas, if (e.credit > 0) formatPlain(e.credit) else "—", MARGIN + 455f, y + 12f, monoPaint)
            drawRight(canvas, formatPlain(e.runningBalance), MARGIN + CONTENT_W - 8f, y + 12f, monoBold)
            y += 18f
            canvas.drawLine(MARGIN, y, MARGIN + CONTENT_W, y, borderPaint)
        }

        pdf.finishPage(page)
        val outDir = File(context.cacheDir, "gst_pdfs").apply { mkdirs() }
        val safeParty = ledger.party.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "party" }
        val outFile = File(outDir, "Ledger_${safeParty}.pdf")
        FileOutputStream(outFile).use { pdf.writeTo(it) }
        pdf.close()
        return outFile
    }

    fun writeCsvExport(context: Context, summary: GstMonthlySummary, csvContent: String): File {
        val outDir = File(context.cacheDir, "gst_exports").apply { mkdirs() }
        val outFile = File(outDir, "CrewBook_GST_${summary.monthYear}.csv")
        outFile.writeText(csvContent)
        return outFile
    }

    private fun paint(color: Int, strokeW: Float, style: Paint.Style) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        this.strokeWidth = strokeW
        this.style = style
    }

    private fun textPaint(color: Int, sizeSp: Float, bold: Boolean, mono: Boolean = false) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textSize = sizeSp
            this.typeface = when {
                mono && bold -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                mono -> Typeface.MONOSPACE
                bold -> Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                else -> Typeface.DEFAULT
            }
        }

    private fun drawRight(canvas: Canvas, text: String, rightX: Float, y: Float, paint: Paint) {
        canvas.drawText(text, rightX - paint.measureText(text), y, paint)
    }

    private fun formatPlain(v: Double): String = String.format(Locale.US, "%,.2f", v)

    private fun trimQty(v: Double): String =
        if (v == v.toLong().toDouble()) v.toLong().toString() else String.format(Locale.US, "%.2f", v)

    private fun wrapText(text: String, maxChars: Int, maxLines: Int): List<String> {
        val words = text.replace("\n", " ").trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (w in words) {
            if (current.isEmpty()) {
                current.append(w)
            } else if (current.length + 1 + w.length <= maxChars) {
                current.append(' ').append(w)
            } else {
                lines.add(current.toString())
                if (lines.size >= maxLines) return lines
                current = StringBuilder(w)
            }
        }
        if (current.isNotEmpty() && lines.size < maxLines) lines.add(current.toString())
        return lines
    }
}
