package com.example.util

import com.example.data.model.GstDocStatus
import com.example.data.model.GstDocType
import com.example.data.model.GstDocument
import com.example.data.model.GstFirmSettings
import com.example.data.model.GstItemType
import com.example.data.model.GstLineItem
import com.example.data.model.GstParty
import com.example.data.model.GstPartyType
import com.example.data.model.GstPayment
import com.example.data.model.GstPaymentDirection
import com.example.data.model.GstPaymentMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GstTaxEngineTest {

    @Test
    fun intraStateTaxInvoice_splitsCgstAndSgst() {
        val doc = GstTaxEngine.computeDocumentTotals(
            GstDocument(
                id = "d1",
                docType = GstDocType.TAX_INVOICE,
                firmGstin = "27ABCDE1234F1Z5",
                firmStateCode = "27",
                placeOfSupplyCode = "27",
                issueDate = "2026-12-29",
                lines = listOf(
                    GstLineItem(
                        name = "Manpower Supply",
                        hsnSac = "998519",
                        quantity = 1.0,
                        rate = 10000.0,
                        gstRate = 18.0
                    )
                )
            )
        )
        assertFalse(doc.isInterState)
        assertEquals("2026-27", doc.fyKey)
        assertEquals(10000.0, doc.taxableTotal, 0.01)
        assertEquals(900.0, doc.cgstTotal, 0.01)
        assertEquals(900.0, doc.sgstTotal, 0.01)
        assertEquals(0.0, doc.igstTotal, 0.01)
        assertEquals(11800.0, doc.grandTotal, 0.01)
    }

    @Test
    fun interStateTaxInvoice_appliesIgstOnly() {
        val doc = GstTaxEngine.computeDocumentTotals(
            GstDocument(
                id = "d2",
                docType = GstDocType.TAX_INVOICE,
                firmGstin = "27ABCDE1234F1Z5",
                placeOfSupplyCode = "24", // Gujarat vs Maharashtra
                issueDate = "2026-04-10",
                lines = listOf(
                    GstLineItem(name = "Site Tools", itemType = GstItemType.GOODS, hsnSac = "8205", quantity = 2.0, rate = 500.0, discountPct = 10.0, gstRate = 12.0)
                )
            )
        )
        assertTrue(doc.isInterState)
        assertEquals(900.0, doc.taxableTotal, 0.01)
        assertEquals(0.0, doc.cgstTotal, 0.01)
        assertEquals(0.0, doc.sgstTotal, 0.01)
        assertEquals(108.0, doc.igstTotal, 0.01)
        assertEquals(1008.0, doc.grandTotal, 0.01)
    }

    @Test
    fun billOfSupply_hasZeroTax() {
        val doc = GstTaxEngine.computeDocumentTotals(
            GstDocument(
                id = "d3",
                docType = GstDocType.BILL_OF_SUPPLY,
                firmStateCode = "27",
                placeOfSupplyCode = "27",
                issueDate = "2026-03-15",
                lines = listOf(GstLineItem(name = "Exempt Item", quantity = 3.0, rate = 100.0, gstRate = 18.0))
            )
        )
        assertEquals("2025-26", doc.fyKey)
        assertEquals(0.0, doc.cgstTotal + doc.sgstTotal + doc.igstTotal, 0.001)
        assertEquals(300.0, doc.grandTotal, 0.01)
    }

    @Test
    fun amountInWords_usesIndianNumbering() {
        assertEquals("Rupees One Lakh Twenty Five Thousand Four Hundred Fifty Only", GstTaxEngine.amountInWordsInr(125450.0))
        assertEquals("Rupees One Crore Only", GstTaxEngine.amountInWordsInr(10_000_000.0))
        assertEquals("Rupees Zero Only", GstTaxEngine.amountInWordsInr(0.0))
    }

    @Test
    fun sequenceNumbering_incrementsPerFyAndType() {
        val s0 = GstFirmSettings(firmId = "utility", invoicePrefix = "INV")
        val (n1, s1) = GstTaxEngine.nextDocNumber(s0, "UES", GstDocType.TAX_INVOICE, "2026-27")
        val (n2, s2) = GstTaxEngine.nextDocNumber(s1, "UES", GstDocType.TAX_INVOICE, "2026-27")
        val (q1, _) = GstTaxEngine.nextDocNumber(s2, "UES", GstDocType.QUOTATION, "2026-27")
        assertEquals("INV/UES/2026-27/001", n1)
        assertEquals("INV/UES/2026-27/002", n2)
        assertEquals("QT/UES/2026-27/001", q1)
    }

    @Test
    fun stockDeltas_deductOnInvoiceAndReturnOnCreditNote() {
        val inv = GstDocument(
            id = "inv1",
            docType = GstDocType.TAX_INVOICE,
            status = GstDocStatus.SENT,
            lines = listOf(GstLineItem(itemId = "itm_gloves", itemType = GstItemType.GOODS, name = "Gloves", quantity = 10.0, rate = 50.0))
        )
        val deduct = GstTaxEngine.computeStockDeltas(null, inv)
        assertEquals(-10.0, deduct["itm_gloves"] ?: 0.0, 0.001)

        val cn = GstTaxEngine.createCreditNoteFromInvoice(inv, "cn1", "CN/UES/2026-27/001", "2026-12-29")
        val ret = GstTaxEngine.computeStockDeltas(null, cn)
        assertEquals(10.0, ret["itm_gloves"] ?: 0.0, 0.001)

        val draft = inv.copy(status = GstDocStatus.DRAFT)
        assertTrue(GstTaxEngine.computeStockDeltas(null, draft).isEmpty())
    }

    @Test
    fun partyLedger_computesRunningBalance() {
        val p = GstParty(id = "p1", type = GstPartyType.CUSTOMER, name = "Everest", openingBalance = 5000.0, openingIsDebit = true)
        val inv = GstTaxEngine.computeDocumentTotals(
            GstDocument(
                id = "inv1", docType = GstDocType.TAX_INVOICE, docNumber = "INV/001",
                partyId = "p1", partyName = "Everest", issueDate = "2026-12-01",
                status = GstDocStatus.SENT,
                lines = listOf(GstLineItem(name = "Work", quantity = 1.0, rate = 10000.0, gstRate = 0.0))
            )
        )
        val pay = GstPayment(id = "pay1", partyId = "p1", partyName = "Everest", direction = GstPaymentDirection.RECEIPT_IN, amount = 8000.0, mode = GstPaymentMode.BANK_NEFT, paymentDate = "2026-12-10")
        val ledger = GstTaxEngine.computePartyLedger(p, listOf(inv), listOf(pay))
        assertEquals(3, ledger.entries.size)
        assertEquals(7000.0, ledger.closingBalance, 0.01)
    }

    @Test
    fun prefillFromPayroll_buildsHsn998519Lines() {
        val lines = GstTaxEngine.buildPrefillLinesFromPayroll("Dec 2026", "Everest", 15, 200000.0, 10.0, 18.0)
        assertEquals(2, lines.size)
        assertEquals("998519", lines[0].hsnSac)
        assertEquals(200000.0, lines[0].rate, 0.01)
        assertEquals(20000.0, lines[1].rate, 0.01)
    }
}
