package com.example.util

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.model.BusinessProfile
import com.example.data.model.GstDocStatus
import com.example.data.model.GstDocType
import com.example.data.model.GstDocument
import com.example.data.model.GstFirmSettings
import com.example.data.model.GstInvoiceLayout
import com.example.data.model.GstInvoiceThemePalette
import com.example.data.model.GstLineItem
import com.example.data.model.IndianStates
import java.util.Locale

internal data class PdfThemeColors(
    val primary: Int,
    val primaryDark: Int,
    val softBg: Int,
    val paleBg: Int,
    val border: Int,
    val softBorder: Int,
    val ink: Int,
    val body: Int,
    val muted: Int,
    val white: Int = Color.WHITE,
    val danger: Int = Color.parseColor("#DC2626")
) {
    companion object {
        fun from(p: GstInvoiceThemePalette) = PdfThemeColors(
            primary = Color.parseColor(p.primaryHex),
            primaryDark = Color.parseColor(p.primaryDarkHex),
            softBg = Color.parseColor(p.softBgHex),
            paleBg = Color.parseColor("#FAFAF9"),
            border = Color.parseColor(p.borderHex),
            softBorder = Color.parseColor("#E7E5E4"),
            ink = Color.parseColor(p.inkHex),
            body = Color.parseColor("#44403C"),
            muted = Color.parseColor("#78716C")
        )
    }
}

internal object GstPdfLayouts {
    const val PAGE_W = 595
    const val PAGE_H = 842
    const val MARGIN = 30f
    const val CONTENT_W = PAGE_W - MARGIN * 2f
    private const val FOOTER_GUARD = 38f

    private class Pager(val pdf: PdfDocument, val c: PdfThemeColors, val layout: GstInvoiceLayout, val doc: GstDocument) {
        var pageNum = 0
        lateinit var page: PdfDocument.Page
        lateinit var canvas: Canvas
        var y = MARGIN

        fun startNewPage(drawWatermark: Boolean = true) {
            if (pageNum > 0) pdf.finishPage(page)
            pageNum++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
            canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            y = MARGIN
            if (drawWatermark && doc.status == GstDocStatus.CANCELLED) {
                drawCancelledWatermark(canvas, c)
            }
            if (layout == GstInvoiceLayout.BOXED || layout == GstInvoiceLayout.CLASSIC || layout == GstInvoiceLayout.TALLY) {
                canvas.drawRect(
                    RectF(MARGIN, MARGIN, MARGIN + CONTENT_W, PAGE_H - MARGIN),
                    stroke(if (layout == GstInvoiceLayout.TALLY) c.ink else c.border, if (layout == GstInvoiceLayout.TALLY) 1.0f else 0.8f)
                )
            }
        }

        fun ensureSpace(needed: Float, onNewPage: (() -> Unit)? = null) {
            if (y + needed > PAGE_H - FOOTER_GUARD) {
                startNewPage()
                y = MARGIN + 8f
                onNewPage?.invoke()
            }
        }

        fun finish() {
            pdf.finishPage(page)
        }
    }

    fun renderDocument(
        pdf: PdfDocument,
        doc: GstDocument,
        firm: BusinessProfile?,
        fs: GstFirmSettings,
        copyLabelOverride: String?
    ) {
        val layout = fs.layout
        val c = PdfThemeColors.from(fs.themePalette)
        val pager = Pager(pdf, c, layout, doc)
        pager.startNewPage()

        val dateFmt = fs.dateFormat.ifBlank { "dd-mon-yyyy" }
        val hasAnyTax = doc.docType.appliesGst && (doc.totalTax > 0.001 || doc.lines.any { it.gstRate > 0.001 })
        val hasAnyDiscount = doc.discountTotal > 0.001 || doc.lines.any { it.discountAmount > 0.001 || it.discountValue > 0.001 }
        val hasHsn = doc.lines.any { it.hsnSac.isNotBlank() }

        val firmName = firm?.companyName?.ifBlank { doc.firmName } ?: doc.firmName.ifBlank { "Your Business" }
        val sellerGstin = firm?.gstNumber?.ifBlank { doc.firmGstin } ?: doc.firmGstin
        val sellerPan = firm?.panNumber.orEmpty()
        val docTitle = when {
            doc.docType == GstDocType.TAX_INVOICE && !hasAnyTax -> "INVOICE"
            else -> doc.docType.label.uppercase(Locale.US)
        }
        val showCopyStamp = doc.docType.showsCopyStamp &&
            (copyLabelOverride ?: doc.copyLabel).isNotBlank()
        val copyLabel = (copyLabelOverride ?: doc.copyLabel).uppercase(Locale.US)

        // 1. Header per layout
        pager.y = when (layout) {
            GstInvoiceLayout.MODERN -> drawModernHeader(pager.canvas, c, doc, firm, firmName, sellerGstin, sellerPan, docTitle, copyLabel, showCopyStamp, dateFmt, fs)
            GstInvoiceLayout.TALLY -> drawTallyHeader(pager.canvas, c, doc, firm, firmName, sellerGstin, sellerPan, docTitle, copyLabel, showCopyStamp, dateFmt, fs)
            GstInvoiceLayout.CLASSIC -> drawClassicHeader(pager.canvas, c, doc, firm, firmName, sellerGstin, sellerPan, docTitle, copyLabel, showCopyStamp, dateFmt, fs)
            GstInvoiceLayout.BOXED -> drawBoxedHeader(pager.canvas, c, doc, firm, firmName, sellerGstin, sellerPan, docTitle, copyLabel, showCopyStamp, dateFmt, fs)
            GstInvoiceLayout.MINIMAL -> drawMinimalHeader(pager.canvas, c, doc, firm, firmName, sellerGstin, sellerPan, docTitle, copyLabel, showCopyStamp, dateFmt, fs)
        }

        // 2. Party / Shipping / Order & Dispatch block
        pager.y = drawPartyAndDispatchBlock(pager.canvas, pager.y, c, layout, doc, dateFmt)

        // 3. Work Details band (if present)
        if (doc.workDetails.isNotBlank()) {
            val lines = wrapText(doc.workDetails, 98, 4)
            val bandH = 16f + lines.size * 10.5f + 6f
            pager.ensureSpace(bandH)
            val x0 = MARGIN + if (layout == GstInvoiceLayout.MINIMAL) 0f else 0f
            pager.canvas.drawRect(RectF(x0, pager.y, MARGIN + CONTENT_W, pager.y + bandH), fill(c.softBg))
            pager.canvas.drawLine(x0, pager.y + bandH, MARGIN + CONTENT_W, pager.y + bandH, stroke(c.softBorder, 0.7f))
            pager.canvas.drawText("WORK / SERVICE DETAILS", x0 + 10f, pager.y + 11f, txt(c.muted, 6.6f, bold = true).apply { letterSpacing = 0.08f })
            var wy = pager.y + 22f
            lines.forEach { l ->
                pager.canvas.drawText(l, x0 + 10f, wy, txt(c.ink, 7.8f, bold = false))
                wy += 10.5f
            }
            pager.y += bandH
        }

        // 4. Line Items Table with multi-page overflow support
        val cols = buildColumns(hasHsn, hasAnyDiscount, hasAnyTax, fs.showItemUnit)
        val drawHeader = {
            pager.y = drawTableHeader(pager.canvas, pager.y, c, layout, cols)
        }
        drawHeader()

        doc.lines.forEachIndexed { idx, line ->
            val descLines = if (line.description.isNotBlank()) wrapText(line.description, 44, 3) else emptyList()
            val nameLines = wrapText(line.name.ifBlank { "Item" }, 38, 2)
            val extraMeta = buildLineMeta(line)
            val metaLineCount = if (extraMeta.isNotBlank()) 1 else 0
            val rowH = 9f + nameLines.size * 10f + descLines.size * 8.6f + metaLineCount * 8.5f + 6f

            pager.ensureSpace(rowH + 6f) {
                drawHeader()
            }
            drawLineRow(pager.canvas, pager.y, rowH, idx, line, nameLines, descLines, extraMeta, c, layout, cols, hasAnyTax, fs.showItemUnit)
            pager.y += rowH
        }

        // Total row line
        pager.canvas.drawLine(MARGIN, pager.y, MARGIN + CONTENT_W, pager.y, stroke(if (layout == GstInvoiceLayout.MINIMAL) c.primary else c.ink, 1.0f))

        // 5. Bottom Block: Left (Amount in Words, Tax in Words, Bank, UPI, Notes, Terms, Declaration) | Right (Totals)
        val effTerms = doc.customTerms.ifBlank { fs.terms }.trim()
        val estBottomH = 148f + (if (fs.showHsnSummary && hasAnyTax) 68f else 0f)
        pager.ensureSpace(estBottomH.coerceAtMost(240f))
        pager.y = drawTotalsAndBankSection(pager.canvas, pager.y, c, layout, doc, fs, hasAnyTax)

        // 6. Optional HSN Summary Table
        if (fs.showHsnSummary && hasAnyTax) {
            val hsnRows = GstTaxEngine.buildHsnSummary(listOf(doc))
            if (hsnRows.isNotEmpty()) {
                val hsnH = 28f + hsnRows.size * 14f + 8f
                pager.ensureSpace(hsnH)
                pager.y = drawHsnSummaryTable(pager.canvas, pager.y, c, layout, hsnRows, doc.isInterState, doc.isIntraUt)
            }
        }

        // 7. Footer: Notes, Terms, Declaration + Customer Seal / Authorised Signatory
        val footerNeed = 88f + (if (fs.showDeclaration) 28f else 0f)
        pager.ensureSpace(footerNeed)
        drawFooterSection(pager.canvas, pager.y, c, layout, doc, fs, firmName, effTerms)

        // 8. System note & page numbers
        val noteY = PAGE_H - 16f
        val footerNote = buildString {
            if (fs.showSystemGeneratedNote) append("This is a computer-generated document and does not require a physical signature.   ")
            append("Generated by CrewBook")
        }
        val np = txt(c.muted, 6.8f, bold = false)
        pager.canvas.drawText(footerNote, MARGIN + 6f, noteY, np)
        if (pager.pageNum > 1) {
            drawRight(pager.canvas, "Page ${pager.pageNum}", MARGIN + CONTENT_W - 6f, noteY, np)
        }

        pager.finish()
    }

    // ─── Header Variants ────────────────────────────────────────────────────────

    private fun drawModernHeader(
        canvas: Canvas, c: PdfThemeColors, doc: GstDocument, firm: BusinessProfile?,
        firmName: String, gstin: String, pan: String, docTitle: String, copyLabel: String,
        showCopyStamp: Boolean, dateFmt: String, fs: GstFirmSettings
    ): Float {
        val h = 84f
        canvas.drawRect(RectF(MARGIN, MARGIN, MARGIN + CONTENT_W, MARGIN + h), fill(c.primary))
        canvas.drawText(firmName.take(36), MARGIN + 14f, MARGIN + 27f, txt(c.white, 15.5f, bold = true))
        var ly = MARGIN + 40f
        firm?.address?.takeIf { it.isNotBlank() }?.let { addr ->
            wrapText(addr, 56, 2).forEach { l ->
                canvas.drawText(l, MARGIN + 14f, ly, txt(Color.argb(225, 255, 255, 255), 7.6f, bold = false))
                ly += 9.5f
            }
        }
        val meta = buildSellerMeta(gstin, pan, firm)
        if (meta.isNotBlank()) {
            canvas.drawText(meta.take(70), MARGIN + 14f, ly, txt(Color.argb(235, 255, 255, 255), 7.3f, bold = false))
        }

        if (showCopyStamp) {
            drawRight(canvas, copyLabel, MARGIN + CONTENT_W - 14f, MARGIN + 16f, txt(Color.argb(210, 255, 255, 255), 6.2f, bold = true).apply { letterSpacing = 0.08f })
        }
        drawRight(canvas, docTitle, MARGIN + CONTENT_W - 14f, MARGIN + 33f, txt(c.white, 12.0f, bold = true).apply { letterSpacing = 0.10f })
        drawRight(canvas, doc.docNumber.ifBlank { "DRAFT" }, MARGIN + CONTENT_W - 14f, MARGIN + 49f, txt(c.white, 10.5f, bold = true, mono = true))
        val dispDate = GstTaxEngine.formatDisplayDate(doc.issueDate, dateFmt).ifBlank { doc.issueDate }
        drawRight(canvas, "Date: $dispDate", MARGIN + CONTENT_W - 14f, MARGIN + 62f, txt(Color.argb(230, 255, 255, 255), 7.4f, bold = false))
        if (fs.showDueDate && doc.dueDate.isNotBlank() && doc.docType.tracksPayment) {
            drawRight(canvas, "Due: ${GstTaxEngine.formatDisplayDate(doc.dueDate, dateFmt)}", MARGIN + CONTENT_W - 14f, MARGIN + 73f, txt(Color.argb(230, 255, 255, 255), 7.4f, bold = false))
        }
        return MARGIN + h
    }

    private fun drawTallyHeader(
        canvas: Canvas, c: PdfThemeColors, doc: GstDocument, firm: BusinessProfile?,
        firmName: String, gstin: String, pan: String, docTitle: String, copyLabel: String,
        showCopyStamp: Boolean, dateFmt: String, fs: GstFirmSettings
    ): Float {
        var y = MARGIN
        val titleBand = 22f
        canvas.drawRect(RectF(MARGIN, y, MARGIN + CONTENT_W, y + titleBand), fill(c.softBg))
        canvas.drawLine(MARGIN, y + titleBand, MARGIN + CONTENT_W, y + titleBand, stroke(c.ink, 0.9f))
        val tp = txt(c.ink, 10.2f, bold = true).apply { letterSpacing = 0.08f }
        canvas.drawText(docTitle, MARGIN + CONTENT_W / 2f - tp.measureText(docTitle) / 2f, y + 14.5f, tp)
        if (showCopyStamp) {
            drawRight(canvas, "($copyLabel)", MARGIN + CONTENT_W - 8f, y + 14f, txt(c.muted, 6.4f, bold = true))
        }
        y += titleBand

        val boxH = 74f
        val splitX = MARGIN + CONTENT_W * 0.56f
        canvas.drawLine(splitX, y, splitX, y + boxH, stroke(c.ink, 0.8f))
        canvas.drawText(firmName.uppercase(Locale.US).take(38), MARGIN + 8f, y + 16f, txt(c.ink, 11.8f, bold = true))
        var ly = y + 28f
        firm?.address?.takeIf { it.isNotBlank() }?.let { addr ->
            wrapText(addr, 46, 2).forEach { l ->
                canvas.drawText(l, MARGIN + 8f, ly, txt(c.body, 7.6f, bold = false))
                ly += 9.5f
            }
        }
        if (gstin.isNotBlank()) {
            canvas.drawText("GSTIN/UIN: $gstin", MARGIN + 8f, ly, txt(c.ink, 7.5f, bold = true))
            ly += 9.5f
        }
        val stateTxt = "State: ${IndianStates.labelForCode(doc.firmStateCode)}" + if (pan.isNotBlank()) "  ·  PAN: $pan" else ""
        canvas.drawText(stateTxt.take(52), MARGIN + 8f, ly, txt(c.muted, 7.1f, bold = false))

        // Right 2x2 meta cells (Tally style)
        val midX = splitX + (MARGIN + CONTENT_W - splitX) / 2f
        val row1 = y + 37f
        canvas.drawLine(splitX, row1, MARGIN + CONTENT_W, row1, stroke(c.ink, 0.6f))
        canvas.drawLine(midX, y, midX, y + boxH, stroke(c.ink, 0.6f))
        drawCell(canvas, splitX + 5f, y + 10f, "Invoice No.", doc.docNumber.ifBlank { "DRAFT" }, c, monoVal = true)
        drawCell(canvas, midX + 5f, y + 10f, "Dated", GstTaxEngine.formatDisplayDate(doc.issueDate, dateFmt), c)
        val poTxt = doc.poNumber.ifBlank { doc.deliveryNote.ifBlank { "—" } }
        drawCell(canvas, splitX + 5f, row1 + 10f, "Buyer's Order / Ref", poTxt, c)
        val dueTxt = if (fs.showDueDate && doc.dueDate.isNotBlank()) GstTaxEngine.formatDisplayDate(doc.dueDate, dateFmt) else (doc.paymentTerms.ifBlank { "—" })
        drawCell(canvas, midX + 5f, row1 + 10f, if (fs.showDueDate && doc.dueDate.isNotBlank()) "Due Date" else "Terms", dueTxt, c)

        y += boxH
        canvas.drawLine(MARGIN, y, MARGIN + CONTENT_W, y, stroke(c.ink, 0.9f))
        return y
    }

    private fun drawClassicHeader(
        canvas: Canvas, c: PdfThemeColors, doc: GstDocument, firm: BusinessProfile?,
        firmName: String, gstin: String, pan: String, docTitle: String, copyLabel: String,
        showCopyStamp: Boolean, dateFmt: String, fs: GstFirmSettings
    ): Float {
        var y = MARGIN + 12f
        val fp = txt(c.primaryDark, 16f, bold = true)
        canvas.drawText(firmName.uppercase(Locale.US).take(40), MARGIN + CONTENT_W / 2f - fp.measureText(firmName.uppercase(Locale.US).take(40)) / 2f, y + 12f, fp)
        y += 23f
        firm?.address?.takeIf { it.isNotBlank() }?.let { addr ->
            val a = addr.replace("\n", " ").take(84)
            val ap = txt(c.body, 7.6f, bold = false)
            canvas.drawText(a, MARGIN + CONTENT_W / 2f - ap.measureText(a) / 2f, y, ap)
            y += 10f
        }
        val meta = buildSellerMeta(gstin, pan, firm)
        if (meta.isNotBlank()) {
            val mp = txt(c.muted, 7.3f, bold = false)
            val ms = meta.take(92)
            canvas.drawText(ms, MARGIN + CONTENT_W / 2f - mp.measureText(ms) / 2f, y, mp)
            y += 10f
        }
        canvas.drawLine(MARGIN, y + 3f, MARGIN + CONTENT_W, y + 3f, stroke(c.primary, 1.5f))
        canvas.drawLine(MARGIN, y + 6f, MARGIN + CONTENT_W, y + 6f, stroke(c.border, 0.6f))
        y += 12f

        canvas.drawRect(RectF(MARGIN, y, MARGIN + CONTENT_W, y + 26f), fill(c.softBg))
        canvas.drawText(docTitle, MARGIN + 10f, y + 17f, txt(c.primaryDark, 11f, bold = true).apply { letterSpacing = 0.10f })
        val noStr = "#${doc.docNumber.ifBlank { "DRAFT" }}   ·   Date: ${GstTaxEngine.formatDisplayDate(doc.issueDate, dateFmt)}"
        drawRight(canvas, noStr, MARGIN + CONTENT_W - 10f, y + 12f, txt(c.ink, 8.2f, bold = true, mono = true))
        val subRight = buildList {
            if (showCopyStamp) add(copyLabel)
            if (fs.showDueDate && doc.dueDate.isNotBlank() && doc.docType.tracksPayment) add("Due: ${GstTaxEngine.formatDisplayDate(doc.dueDate, dateFmt)}")
        }.joinToString("  ·  ")
        if (subRight.isNotBlank()) drawRight(canvas, subRight, MARGIN + CONTENT_W - 10f, y + 22f, txt(c.muted, 6.4f, bold = true))
        y += 26f
        canvas.drawLine(MARGIN, y, MARGIN + CONTENT_W, y, stroke(c.border, 0.8f))
        return y
    }

    private fun drawBoxedHeader(
        canvas: Canvas, c: PdfThemeColors, doc: GstDocument, firm: BusinessProfile?,
        firmName: String, gstin: String, pan: String, docTitle: String, copyLabel: String,
        showCopyStamp: Boolean, dateFmt: String, fs: GstFirmSettings
    ): Float {
        var y = MARGIN
        val h = 72f
        val splitX = MARGIN + CONTENT_W * 0.62f
        canvas.drawRect(RectF(splitX, y, MARGIN + CONTENT_W, y + h), fill(c.softBg))
        canvas.drawLine(splitX, y, splitX, y + h, stroke(c.border, 0.9f))
        canvas.drawText(firmName.uppercase(Locale.US).take(36), MARGIN + 10f, y + 20f, txt(c.primaryDark, 13.5f, bold = true))
        var ly = y + 32f
        firm?.address?.takeIf { it.isNotBlank() }?.let { addr ->
            wrapText(addr, 50, 2).forEach { l ->
                canvas.drawText(l, MARGIN + 10f, ly, txt(c.body, 7.6f, bold = false))
                ly += 9.5f
            }
        }
        val meta = buildSellerMeta(gstin, pan, firm)
        if (meta.isNotBlank()) canvas.drawText(meta.take(62), MARGIN + 10f, ly, txt(c.muted, 7.2f, bold = false))

        canvas.drawText(docTitle, splitX + 10f, y + 17f, txt(c.primary, 9.8f, bold = true).apply { letterSpacing = 0.08f })
        canvas.drawText(doc.docNumber.ifBlank { "DRAFT" }, splitX + 10f, y + 32f, txt(c.ink, 11.2f, bold = true, mono = true))
        canvas.drawText("Date: ${GstTaxEngine.formatDisplayDate(doc.issueDate, dateFmt)}", splitX + 10f, y + 45f, txt(c.body, 7.5f, bold = false))
        if (fs.showDueDate && doc.dueDate.isNotBlank() && doc.docType.tracksPayment) {
            canvas.drawText("Due: ${GstTaxEngine.formatDisplayDate(doc.dueDate, dateFmt)}", splitX + 10f, y + 56f, txt(c.body, 7.5f, bold = false))
        }
        if (showCopyStamp) {
            canvas.drawText(copyLabel, splitX + 10f, y + 66f, txt(c.muted, 6.0f, bold = true))
        }
        y += h
        canvas.drawLine(MARGIN, y, MARGIN + CONTENT_W, y, stroke(c.border, 0.9f))
        return y
    }

    private fun drawMinimalHeader(
        canvas: Canvas, c: PdfThemeColors, doc: GstDocument, firm: BusinessProfile?,
        firmName: String, gstin: String, pan: String, docTitle: String, copyLabel: String,
        showCopyStamp: Boolean, dateFmt: String, fs: GstFirmSettings
    ): Float {
        var y = MARGIN + 8f
        canvas.drawText(firmName.uppercase(Locale.US).take(40), MARGIN, y + 14f, txt(c.ink, 15.5f, bold = true))
        var ly = y + 27f
        firm?.address?.takeIf { it.isNotBlank() }?.let { addr ->
            wrapText(addr, 58, 2).forEach { l ->
                canvas.drawText(l, MARGIN, ly, txt(c.body, 7.8f, bold = false))
                ly += 10f
            }
        }
        val meta = buildSellerMeta(gstin, pan, firm)
        if (meta.isNotBlank()) {
            wrapText(meta, 68, 2).forEach { l ->
                canvas.drawText(l, MARGIN, ly, txt(c.muted, 7.3f, bold = false))
                ly += 9.5f
            }
        }

        var ry = y + 10f
        if (showCopyStamp) {
            drawRight(canvas, copyLabel, MARGIN + CONTENT_W, ry - 8f, txt(c.muted, 5.8f, bold = true).apply { letterSpacing = 0.08f })
        }
        drawRight(canvas, docTitle, MARGIN + CONTENT_W, ry + 2f, txt(c.primary, 9.5f, bold = true).apply { letterSpacing = 0.14f })
        ry += 16f
        drawRight(canvas, doc.docNumber.ifBlank { "DRAFT" }, MARGIN + CONTENT_W, ry, txt(c.ink, 13.0f, bold = true, mono = true))
        ry += 12f
        drawRight(canvas, "Date  ${GstTaxEngine.formatDisplayDate(doc.issueDate, dateFmt)}", MARGIN + CONTENT_W, ry, txt(c.muted, 7.6f, bold = false))
        if (fs.showDueDate && doc.dueDate.isNotBlank() && doc.docType.tracksPayment) {
            ry += 10.5f
            drawRight(canvas, "Due  ${GstTaxEngine.formatDisplayDate(doc.dueDate, dateFmt)}", MARGIN + CONTENT_W, ry, txt(c.muted, 7.6f, bold = false))
        }
        y = maxOf(ly, ry) + 8f
        canvas.drawLine(MARGIN, y, MARGIN + CONTENT_W, y, stroke(c.primary, 1.4f))
        return y + 4f
    }

    // ─── Party & Dispatch Block ────────────────────────────────────────────────

    private fun drawPartyAndDispatchBlock(
        canvas: Canvas, startY: Float, c: PdfThemeColors, layout: GstInvoiceLayout, doc: GstDocument, dateFmt: String
    ): Float {
        val x0 = MARGIN
        val xPad = if (layout == GstInvoiceLayout.MINIMAL) 0f else 8f
        val splitX = MARGIN + CONTENT_W * 0.56f

        val billLbl = if (doc.docType == GstDocType.QUOTATION) "QUOTE FOR" else "BILL TO"
        var ly = startY + 11f
        canvas.drawText(billLbl, x0 + xPad, ly, txt(c.muted, 6.4f, bold = true).apply { letterSpacing = 0.08f })
        ly += 11f
        canvas.drawText(doc.partyName.ifBlank { "Cash / Walk-in" }.take(44), x0 + xPad, ly, txt(c.ink, 9.4f, bold = true))
        ly += 10.5f
        if (doc.partyAddress.isNotBlank()) {
            wrapText(doc.partyAddress, 48, 2).forEach { l ->
                canvas.drawText(l, x0 + xPad, ly, txt(c.body, 7.5f, bold = false))
                ly += 9.5f
            }
        }
        val pMeta = buildList {
            if (doc.partyGstin.isNotBlank()) add("GSTIN: ${doc.partyGstin}")
            if (doc.partyPhone.isNotBlank()) add("Ph: ${doc.partyPhone}")
            if (doc.partyEmail.isNotBlank()) add(doc.partyEmail)
        }.joinToString("  ·  ")
        if (pMeta.isNotBlank()) {
            canvas.drawText(pMeta.take(58), x0 + xPad, ly, txt(c.muted, 7.2f, bold = false))
            ly += 9.5f
        }
        if (doc.shippingAddress.isNotBlank() && doc.shippingAddress != doc.partyAddress) {
            canvas.drawText("SHIP TO: ${doc.shippingAddress.replace("\n", ", ").take(48)}", x0 + xPad, ly, txt(c.body, 7.1f, bold = false))
            ly += 9.5f
        }

        // Right metadata: PoS, Tax Type, PO/Order, Vehicle/Transport, Service Period
        var ry = startY + 11f
        val rx = splitX + 8f
        canvas.drawText("DETAILS", rx, ry, txt(c.muted, 6.4f, bold = true).apply { letterSpacing = 0.08f })
        ry += 11f
        val rows = buildList {
            add("Place of Supply" to IndianStates.labelForCode(doc.placeOfSupplyCode))
            if (doc.docType.appliesGst) {
                val supplyKind = when {
                    doc.isInterState -> "Inter-State (IGST)"
                    doc.isIntraUt -> "Intra-UT (CGST + UTGST)"
                    else -> "Intra-State (CGST + SGST)"
                }
                add("Supply Type" to supplyKind)
            }
            if (doc.poNumber.isNotBlank()) add("PO / Order" to doc.poNumber + if (doc.buyerOrderDate.isNotBlank()) " (${GstTaxEngine.formatDisplayDate(doc.buyerOrderDate, dateFmt)})" else "")
            if (doc.siteLocation.isNotBlank()) add("Site" to doc.siteLocation)
            if (doc.vehicleNumber.isNotBlank()) add("Vehicle No" to doc.vehicleNumber)
            if (doc.dispatchedThrough.isNotBlank() || doc.transportMode.isNotBlank()) add("Dispatch" to doc.dispatchedThrough.ifBlank { doc.transportMode })
            if (doc.destination.isNotBlank()) add("Destination" to doc.destination)
            if (doc.servicePeriodFrom.isNotBlank()) {
                val to = if (doc.servicePeriodTo.isNotBlank()) " to ${GstTaxEngine.formatDisplayDate(doc.servicePeriodTo, dateFmt)}" else ""
                add("Period" to "${GstTaxEngine.formatDisplayDate(doc.servicePeriodFrom, dateFmt)}$to")
            }
        }
        rows.take(5).forEach { (k, v) ->
            canvas.drawText("$k:", rx, ry, txt(c.muted, 7.1f, bold = false))
            canvas.drawText(v.take(30), rx + 64f, ry, txt(c.ink, 7.3f, bold = true))
            ry += 9.8f
        }

        val endY = maxOf(ly, ry) + 5f
        if (layout == GstInvoiceLayout.BOXED || layout == GstInvoiceLayout.TALLY || layout == GstInvoiceLayout.CLASSIC) {
            canvas.drawLine(splitX, startY, splitX, endY, stroke(if (layout == GstInvoiceLayout.TALLY) c.ink else c.border, 0.7f))
        }
        canvas.drawLine(MARGIN, endY, MARGIN + CONTENT_W, endY, stroke(c.border, 0.8f))
        return endY
    }

    // ─── Line Items Table ──────────────────────────────────────────────────────

    private data class ColSpec(val idxW: Float, val nameW: Float, val hsnW: Float, val qtyW: Float, val rateW: Float, val discW: Float, val taxW: Float, val amtW: Float)

    private fun buildColumns(hasHsn: Boolean, hasDisc: Boolean, hasTax: Boolean, showUnit: Boolean): ColSpec {
        val hsnW = if (hasHsn) 48f else 0f
        val discW = if (hasDisc) 42f else 0f
        val taxW = if (hasTax) 44f else 0f
        val qtyW = if (showUnit) 58f else 44f
        val idxW = 22f
        val rateW = 62f
        val amtW = 74f
        val nameW = CONTENT_W - idxW - hsnW - qtyW - rateW - discW - taxW - amtW
        return ColSpec(idxW, nameW, hsnW, qtyW, rateW, discW, taxW, amtW)
    }

    private fun drawTableHeader(canvas: Canvas, y: Float, c: PdfThemeColors, layout: GstInvoiceLayout, cols: ColSpec): Float {
        val h = 21f
        val bg = when (layout) {
            GstInvoiceLayout.MODERN -> c.primary
            GstInvoiceLayout.MINIMAL -> Color.WHITE
            else -> c.softBg
        }
        val fg = if (layout == GstInvoiceLayout.MODERN) c.white else c.ink
        if (bg != Color.WHITE) canvas.drawRect(RectF(MARGIN, y, MARGIN + CONTENT_W, y + h), fill(bg))
        val th = txt(fg, 6.8f, bold = true).apply { letterSpacing = 0.05f }

        var x = MARGIN
        canvas.drawText("#", x + 5f, y + 13.5f, th); x += cols.idxW
        canvas.drawText("ITEM / SERVICE", x + 4f, y + 13.5f, th); x += cols.nameW
        if (cols.hsnW > 0f) { canvas.drawText("HSN/SAC", x + 2f, y + 13.5f, th); x += cols.hsnW }
        drawRight(canvas, "QTY", x + cols.qtyW - 4f, y + 13.5f, th); x += cols.qtyW
        drawRight(canvas, "RATE", x + cols.rateW - 4f, y + 13.5f, th); x += cols.rateW
        if (cols.discW > 0f) { drawRight(canvas, "DISC", x + cols.discW - 4f, y + 13.5f, th); x += cols.discW }
        if (cols.taxW > 0f) { drawRight(canvas, "GST", x + cols.taxW - 4f, y + 13.5f, th); x += cols.taxW }
        drawRight(canvas, "AMOUNT (₹)", x + cols.amtW - 5f, y + 13.5f, th)

        if (layout == GstInvoiceLayout.BOXED || layout == GstInvoiceLayout.TALLY) {
            drawColumnDividers(canvas, y, y + h, cols, stroke(if (layout == GstInvoiceLayout.TALLY) c.ink else c.border, 0.55f))
        }
        canvas.drawLine(MARGIN, y + h, MARGIN + CONTENT_W, y + h, stroke(if (layout == GstInvoiceLayout.MINIMAL) c.primary else c.ink, 0.85f))
        return y + h
    }

    private fun drawLineRow(
        canvas: Canvas, y: Float, h: Float, idx: Int, line: GstLineItem,
        nameLines: List<String>, descLines: List<String>, extraMeta: String,
        c: PdfThemeColors, layout: GstInvoiceLayout, cols: ColSpec,
        hasAnyTax: Boolean, showUnit: Boolean
    ) {
        if (layout == GstInvoiceLayout.MODERN && idx % 2 == 1) {
            canvas.drawRect(RectF(MARGIN, y, MARGIN + CONTENT_W, y + h), fill(c.paleBg))
        }
        val numP = txt(c.ink, 7.6f, bold = false, mono = true)
        val amtP = txt(c.ink, 7.8f, bold = true, mono = true)
        val mutP = txt(c.muted, 6.9f, bold = false)

        var x = MARGIN
        canvas.drawText((idx + 1).toString(), x + 5f, y + 12f, txt(c.muted, 7.3f, bold = false, mono = true)); x += cols.idxW

        var ty = y + 12f
        nameLines.forEach { l ->
            canvas.drawText(l, x + 4f, ty, txt(c.ink, 8.0f, bold = true))
            ty += 10f
        }
        descLines.forEach { l ->
            canvas.drawText(l, x + 4f, ty, mutP)
            ty += 8.6f
        }
        if (extraMeta.isNotBlank()) {
            canvas.drawText(extraMeta.take(56), x + 4f, ty, txt(c.primaryDark, 6.6f, bold = false))
        }
        x += cols.nameW

        if (cols.hsnW > 0f) {
            canvas.drawText(line.hsnSac.take(8), x + 2f, y + 12f, mutP)
            x += cols.hsnW
        }
        val qtyStr = if (showUnit && line.unit.isNotBlank()) "${trimQty(line.quantity)} ${line.unit}" else trimQty(line.quantity)
        drawRight(canvas, qtyStr.take(11), x + cols.qtyW - 4f, y + 12f, numP)
        x += cols.qtyW
        drawRight(canvas, formatPlain(line.rate), x + cols.rateW - 4f, y + 12f, numP)
        x += cols.rateW
        if (cols.discW > 0f) {
            val dTxt = when {
                line.discountType == "fixed" && line.discountValue > 0.0 -> "₹${trimQty(line.discountValue)}"
                line.discountPct > 0.0 -> "${trimQty(line.discountPct)}%"
                else -> "—"
            }
            drawRight(canvas, dTxt, x + cols.discW - 4f, y + 12f, mutP)
            x += cols.discW
        }
        if (cols.taxW > 0f) {
            drawRight(canvas, if (hasAnyTax && line.gstRate > 0.0) "${trimQty(line.gstRate)}%" else "0%", x + cols.taxW - 4f, y + 12f, mutP)
            x += cols.taxW
        }
        drawRight(canvas, formatPlain(if (hasAnyTax) line.lineTotal else line.taxableValue), x + cols.amtW - 5f, y + 12f, amtP)

        if (layout == GstInvoiceLayout.BOXED || layout == GstInvoiceLayout.TALLY) {
            drawColumnDividers(canvas, y, y + h, cols, stroke(if (layout == GstInvoiceLayout.TALLY) c.ink else c.border, 0.5f))
        }
        canvas.drawLine(MARGIN, y + h, MARGIN + CONTENT_W, y + h, stroke(c.softBorder, 0.55f))
    }

    private fun drawColumnDividers(canvas: Canvas, yTop: Float, yBot: Float, cols: ColSpec, p: Paint) {
        var x = MARGIN + cols.idxW
        canvas.drawLine(x, yTop, x, yBot, p); x += cols.nameW
        if (cols.hsnW > 0f) { canvas.drawLine(x, yTop, x, yBot, p); x += cols.hsnW }
        canvas.drawLine(x, yTop, x, yBot, p); x += cols.qtyW
        canvas.drawLine(x, yTop, x, yBot, p); x += cols.rateW
        if (cols.discW > 0f) { canvas.drawLine(x, yTop, x, yBot, p); x += cols.discW }
        if (cols.taxW > 0f) { canvas.drawLine(x, yTop, x, yBot, p); x += cols.taxW }
        canvas.drawLine(x, yTop, x, yBot, p)
    }

    // ─── Totals & Bank / Words Section ──────────────────────────────────────────

    private fun drawTotalsAndBankSection(
        canvas: Canvas, startY: Float, c: PdfThemeColors, layout: GstInvoiceLayout,
        doc: GstDocument, fs: GstFirmSettings, hasAnyTax: Boolean
    ): Float {
        val splitX = MARGIN + CONTENT_W * 0.56f
        val leftX = MARGIN + if (layout == GstInvoiceLayout.MINIMAL) 0f else 8f
        var ly = startY + 12f

        if (fs.showAmountWords) {
            canvas.drawText("AMOUNT IN WORDS", leftX, ly, txt(c.muted, 6.2f, bold = true).apply { letterSpacing = 0.08f })
            ly += 10.5f
            val words = doc.amountInWords.ifBlank { GstTaxEngine.amountInWordsInr(doc.grandTotal) }
            wrapText(words, 48, 3).forEach { l ->
                canvas.drawText(l, leftX, ly, txt(c.ink, 7.6f, bold = true))
                ly += 9.5f
            }
            ly += 5f
        }
        if ((fs.showTaxInWords || layout == GstInvoiceLayout.TALLY) && hasAnyTax && doc.totalTax > 0.01) {
            canvas.drawText("TAX IN WORDS", leftX, ly, txt(c.muted, 6.2f, bold = true).apply { letterSpacing = 0.08f })
            ly += 10f
            wrapText(GstTaxEngine.amountInWordsInr(doc.totalTax), 52, 2).forEach { l ->
                canvas.drawText(l, leftX, ly, txt(c.body, 7.2f, bold = false))
                ly += 9f
            }
            ly += 5f
        }
        if (fs.showBankDetails && (fs.bankName.isNotBlank() || fs.bankAccountNumber.isNotBlank())) {
            canvas.drawText("BANK DETAILS", leftX, ly, txt(c.muted, 6.2f, bold = true).apply { letterSpacing = 0.08f })
            ly += 10f
            if (fs.bankName.isNotBlank()) { canvas.drawText("Bank: ${fs.bankName}", leftX, ly, txt(c.ink, 7.4f, bold = true)); ly += 9f }
            if (fs.bankAccountNumber.isNotBlank()) { canvas.drawText("A/c: ${fs.bankAccountNumber}", leftX, ly, txt(c.body, 7.3f, bold = false, mono = true)); ly += 9f }
            if (fs.bankIfsc.isNotBlank()) { canvas.drawText("IFSC: ${fs.bankIfsc}", leftX, ly, txt(c.body, 7.3f, bold = false, mono = true)); ly += 9f }
            ly += 3f
        }
        if (fs.showUpi && fs.upiId.isNotBlank()) {
            canvas.drawText("UPI: ${fs.upiId}", leftX, ly, txt(c.primaryDark, 7.5f, bold = true, mono = true))
            ly += 10f
        }

        // Right Totals Stack
        var ry = startY + 13f
        val rxL = splitX + 10f
        val rxR = MARGIN + CONTENT_W - 8f
        val lblP = txt(c.body, 7.8f, bold = false)
        val valP = txt(c.ink, 7.9f, bold = false, mono = true)

        fun totRow(label: String, amount: Double, neg: Boolean = false) {
            canvas.drawText(label, rxL, ry, lblP)
            drawRight(canvas, (if (neg) "- " else "") + "₹ ${formatPlain(kotlin.math.abs(amount))}", rxR, ry, valP)
            ry += 12.5f
        }

        if (doc.billDiscountAmount > 0.009) {
            totRow(if (doc.billDiscountBeforeGst) "Bill Discount (pre-GST)" else "Bill Discount", doc.billDiscountAmount, neg = true)
        }
        totRow(if (hasAnyTax) "Taxable Value" else "Subtotal", doc.taxableTotal)
        if (hasAnyTax) {
            if (doc.isInterState && doc.igstTotal > 0.001) {
                totRow("IGST", doc.igstTotal)
            } else {
                if (doc.cgstTotal > 0.001) totRow("CGST", doc.cgstTotal)
                if (doc.sgstTotal > 0.001) totRow("SGST", doc.sgstTotal)
                if (doc.utgstTotal > 0.001) totRow("UTGST", doc.utgstTotal)
            }
        }
        if (fs.showRoundOff && kotlin.math.abs(doc.roundOff) > 0.001) {
            val sign = if (doc.roundOff >= 0) "+" else "-"
            canvas.drawText("Round Off", rxL, ry, lblP)
            drawRight(canvas, "$sign₹ ${formatPlain(kotlin.math.abs(doc.roundOff))}", rxR, ry, valP)
            ry += 12.5f
        }

        // Grand Total Band
        val bandY = ry + 1f
        val bandBg = if (layout == GstInvoiceLayout.MODERN) c.primary else c.softBg
        val bandFg = if (layout == GstInvoiceLayout.MODERN) c.white else c.ink
        canvas.drawRect(RectF(splitX, bandY, MARGIN + CONTENT_W, bandY + 24f), fill(bandBg))
        canvas.drawText("GRAND TOTAL", rxL, bandY + 15.5f, txt(bandFg, 9.2f, bold = true))
        drawRight(canvas, "₹ ${formatPlain(doc.grandTotal)}", rxR, bandY + 16f, txt(bandFg, 10.6f, bold = true, mono = true))
        ry = bandY + 34f

        if (doc.docType.tracksPayment && doc.paidAmount > 0.01) {
            totRow("Paid", doc.paidAmount)
            canvas.drawText("Balance Due", rxL, ry, txt(c.primaryDark, 8.2f, bold = true))
            drawRight(canvas, "₹ ${formatPlain(doc.balanceDue)}", rxR, ry, txt(c.primaryDark, 8.6f, bold = true, mono = true))
            ry += 13f
        }

        val endY = maxOf(ly, ry) + 6f
        if (layout != GstInvoiceLayout.MINIMAL) {
            canvas.drawLine(splitX, startY, splitX, endY, stroke(if (layout == GstInvoiceLayout.TALLY) c.ink else c.border, 0.7f))
        }
        canvas.drawLine(MARGIN, endY, MARGIN + CONTENT_W, endY, stroke(c.border, 0.8f))
        return endY
    }

    // ─── HSN/SAC Summary Table ──────────────────────────────────────────────────

    private fun drawHsnSummaryTable(
        canvas: Canvas, startY: Float, c: PdfThemeColors, layout: GstInvoiceLayout,
        rows: List<com.example.data.model.GstHsnSummaryRow>, isInterState: Boolean, isIntraUt: Boolean
    ): Float {
        var y = startY + 6f
        canvas.drawText("HSN / SAC TAX SUMMARY", MARGIN + 8f, y + 7f, txt(c.muted, 6.4f, bold = true).apply { letterSpacing = 0.08f })
        y += 11f
        canvas.drawRect(RectF(MARGIN, y, MARGIN + CONTENT_W, y + 16f), fill(c.softBg))
        val th = txt(c.ink, 6.6f, bold = true)
        canvas.drawText("HSN/SAC", MARGIN + 8f, y + 11f, th)
        drawRight(canvas, "TAXABLE", MARGIN + 190f, y + 11f, th)
        drawRight(canvas, "RATE", MARGIN + 245f, y + 11f, th)
        if (isInterState) {
            drawRight(canvas, "IGST", MARGIN + 390f, y + 11f, th)
        } else {
            drawRight(canvas, "CGST", MARGIN + 325f, y + 11f, th)
            drawRight(canvas, if (isIntraUt) "UTGST" else "SGST", MARGIN + 410f, y + 11f, th)
        }
        drawRight(canvas, "TOTAL TAX", MARGIN + CONTENT_W - 8f, y + 11f, th)
        y += 16f
        val mp = txt(c.ink, 7.0f, bold = false, mono = true)
        rows.forEach { r ->
            canvas.drawText(r.hsnSac, MARGIN + 8f, y + 10.5f, mp)
            drawRight(canvas, formatPlain(r.taxableValue), MARGIN + 190f, y + 10.5f, mp)
            drawRight(canvas, "${trimQty(r.gstRate)}%", MARGIN + 245f, y + 10.5f, mp)
            if (isInterState) {
                drawRight(canvas, formatPlain(r.igstAmount), MARGIN + 390f, y + 10.5f, mp)
            } else {
                drawRight(canvas, formatPlain(r.cgstAmount), MARGIN + 325f, y + 10.5f, mp)
                drawRight(canvas, formatPlain(if (isIntraUt) r.utgstAmount else r.sgstAmount), MARGIN + 410f, y + 10.5f, mp)
            }
            drawRight(canvas, formatPlain(r.totalTax), MARGIN + CONTENT_W - 8f, y + 10.5f, txt(c.ink, 7.0f, bold = true, mono = true))
            y += 14f
            canvas.drawLine(MARGIN, y, MARGIN + CONTENT_W, y, stroke(c.softBorder, 0.5f))
        }
        return y + 4f
    }

    // ─── Footer (Notes, Terms, Declaration, Seal, Signature) ───────────────────

    private fun drawFooterSection(
        canvas: Canvas, startY: Float, c: PdfThemeColors, layout: GstInvoiceLayout,
        doc: GstDocument, fs: GstFirmSettings, firmName: String, effectiveTerms: String
    ) {
        val leftX = MARGIN + if (layout == GstInvoiceLayout.MINIMAL) 0f else 8f
        val splitX = MARGIN + CONTENT_W * 0.58f
        var fy = startY + 12f
        if (fs.showNotes && doc.notes.isNotBlank()) {
            canvas.drawText("NOTES", leftX, fy, txt(c.muted, 6.2f, bold = true).apply { letterSpacing = 0.08f })
            fy += 10f
            doc.notes.lines().filter { it.isNotBlank() }.take(3).forEach { seg ->
                wrapText(seg, 54, 2).forEach { l ->
                    canvas.drawText(l, leftX, fy, txt(c.ink, 7.4f, bold = false))
                    fy += 9.2f
                }
            }
            fy += 4f
        }
        if (fs.showTerms && effectiveTerms.isNotBlank()) {
            canvas.drawText("TERMS & CONDITIONS", leftX, fy, txt(c.muted, 6.2f, bold = true).apply { letterSpacing = 0.08f })
            fy += 10f
            effectiveTerms.lines().filter { it.isNotBlank() }.take(6).forEach { seg ->
                wrapText(seg, 58, 2).forEach { l ->
                    if (fy < PAGE_H - 46f) {
                        canvas.drawText(l, leftX, fy, txt(c.muted, 6.9f, bold = false))
                        fy += 8.6f
                    }
                }
            }
        }
        if (fs.showDeclaration && fs.declaration.isNotBlank() && fy < PAGE_H - 58f) {
            fy += 4f
            canvas.drawText("DECLARATION", leftX, fy, txt(c.muted, 6.2f, bold = true).apply { letterSpacing = 0.08f })
            fy += 9.5f
            wrapText(fs.declaration, 60, 2).forEach { l ->
                canvas.drawText(l, leftX, fy, txt(c.body, 6.8f, bold = false))
                fy += 8.4f
            }
        }

        val sigTop = startY + 14f
        val rxR = MARGIN + CONTENT_W - 8f
        if (fs.showCustomerSeal) {
            canvas.drawText("Customer Seal & Sign", splitX + 6f, sigTop + 56f, txt(c.muted, 6.6f, bold = false))
            canvas.drawLine(splitX + 6f, sigTop + 47f, splitX + 94f, sigTop + 47f, stroke(c.border, 0.7f))
        }
        drawRight(canvas, "For ${firmName.uppercase(Locale.US).take(28)}", rxR, sigTop, txt(c.ink, 7.4f, bold = true))
        canvas.drawLine(rxR - 110f, sigTop + 47f, rxR, sigTop + 47f, stroke(c.muted, 0.7f))
        drawRight(canvas, fs.signatureLabel.ifBlank { "Authorised Signatory" }, rxR, sigTop + 57f, txt(c.muted, 6.8f, bold = false))
    }

    // ─── Helpers ───────────────────────────────────────────────────────────────

    private fun drawCancelledWatermark(canvas: Canvas, c: PdfThemeColors) {
        canvas.save()
        canvas.rotate(-34f, PAGE_W / 2f, PAGE_H / 2f)
        val wp = txt(Color.argb(46, Color.red(c.danger), Color.green(c.danger), Color.blue(c.danger)), 68f, bold = true)
        val txtW = wp.measureText("CANCELLED")
        canvas.drawText("CANCELLED", PAGE_W / 2f - txtW / 2f, PAGE_H / 2f + 22f, wp)
        canvas.restore()
    }

    private fun buildSellerMeta(gstin: String, pan: String, firm: BusinessProfile?): String = buildList {
        if (gstin.isNotBlank()) add("GSTIN: $gstin")
        if (pan.isNotBlank()) add("PAN: $pan")
        firm?.phone?.takeIf { it.isNotBlank() }?.let { add("Ph: $it") }
        firm?.email?.takeIf { it.isNotBlank() }?.let { add(it) }
    }.joinToString("   ")

    private fun buildLineMeta(line: GstLineItem): String = buildList {
        if (line.altUnitUsed && line.unitFactor > 1.0001 && line.baseUnit.isNotBlank()) {
            add("= ${trimQty(line.effectiveBaseQty)} ${line.baseUnit}")
        }
        if (line.freeQty > 0.001) add("+${trimQty(line.freeQty)} free")
        if (line.serialNo.isNotBlank()) add("S/N: ${line.serialNo}")
        if (line.isDeliveryCharge) add("Delivery")
    }.joinToString("  ·  ")

    private fun drawCell(canvas: Canvas, x: Float, y: Float, label: String, value: String, c: PdfThemeColors, monoVal: Boolean = false) {
        canvas.drawText(label, x, y, txt(c.muted, 6.2f, bold = false))
        canvas.drawText(value.take(20), x, y + 12f, txt(c.ink, 7.6f, bold = true, mono = monoVal))
    }

    private fun stroke(color: Int, w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        this.strokeWidth = w
        this.style = Paint.Style.STROKE
    }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        this.style = Paint.Style.FILL
    }

    private fun txt(color: Int, size: Float, bold: Boolean, mono: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        this.textSize = size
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
