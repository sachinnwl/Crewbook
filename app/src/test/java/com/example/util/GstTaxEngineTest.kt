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
        assertEquals("INV/2026-27/0001", n1)
        assertEquals("INV/2026-27/0002", n2)
        assertEquals("QT/2026-27/0001", q1)
    }

    @Test
    fun dateFormatting_peekAndRaiseCounterIfHigher() {
        assertEquals("14-Dec-2026", GstTaxEngine.formatDisplayDate("2026-12-14"))
        assertEquals("14/12/2026", GstTaxEngine.formatDisplayDate("2026-12-14", "dd/mm/yyyy"))

        val s0 = GstFirmSettings(firmId = "vedant", invoicePrefix = "INV", startNumber = 74, padDigits = 4)
        val preview = GstTaxEngine.peekNextDocNumber(s0, GstDocType.TAX_INVOICE, "2026-27")
        assertEquals("INV/2026-27/0074", preview)
        assertTrue(s0.countersByFy.isEmpty())

        val sRaised = GstTaxEngine.raiseCounterIfHigher(s0, GstDocType.TAX_INVOICE, "2026-27", "INV/2026-27/0090")
        val nextAfterRaise = GstTaxEngine.peekNextDocNumber(sRaised, GstDocType.TAX_INVOICE, "2026-27")
        assertEquals("INV/2026-27/0091", nextAfterRaise)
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

    @Test
    fun validateGstin_checksFormatAndOptionalBlank() {
        assertTrue(GstTaxEngine.validateGstin("").valid)
        val validMh = GstTaxEngine.validateGstin("27ABCDE1234F1Z5")
        assertTrue(validMh.valid)
        assertEquals("27", validMh.stateCode)
        assertFalse(GstTaxEngine.validateGstin("27ABCDE1234F").valid)
        assertFalse(GstTaxEngine.validateGstin("99ZZZZZ9999Z9Z9").valid)
    }

    @Test
    fun buildUpiPaymentUri_encodesParams() {
        val uri = GstTaxEngine.buildUpiPaymentUri("merchant@upi", "Utility Services", 11800.5, "INV/UES/001")
        assertTrue(uri.startsWith("upi://pay?"))
        assertTrue(uri.contains("pa=merchant%40upi") || uri.contains("pa=merchant@upi"))
        assertTrue(uri.contains("am=11800.50"))
        assertTrue(uri.contains("cu=INR"))
    }

    @Test
    fun exactDaysBetween_handlesMonthAndLeapYearBoundaries() {
        assertEquals(1L, GstTaxEngine.exactDaysBetween("2024-02-28", "2024-02-29"))
        assertEquals(2L, GstTaxEngine.exactDaysBetween("2024-02-28", "2024-03-01"))
        assertEquals(1L, GstTaxEngine.exactDaysBetween("2025-02-28", "2025-03-01"))
        assertEquals(31L, GstTaxEngine.exactDaysBetween("2026-01-01", "2026-02-01"))
        assertEquals(0L, GstTaxEngine.exactDaysBetween("2026-05-10", "2026-05-10"))
    }

    @Test
    fun taxInclusiveInvoice_backCalculatesTaxableAndSplitTaxes() {
        val intra = GstTaxEngine.computeDocumentTotals(
            GstDocument(
                id = "inc1",
                docType = GstDocType.TAX_INVOICE,
                firmStateCode = "27",
                placeOfSupplyCode = "27",
                issueDate = "2026-12-29",
                isTaxInclusive = true,
                lines = listOf(GstLineItem(name = "Service", quantity = 1.0, rate = 1180.0, gstRate = 18.0))
            )
        )
        assertEquals(1000.0, intra.taxableTotal, 0.01)
        assertEquals(90.0, intra.cgstTotal, 0.01)
        assertEquals(90.0, intra.sgstTotal, 0.01)
        assertEquals(1180.0, intra.grandTotal, 0.01)

        val inter = GstTaxEngine.computeDocumentTotals(
            GstDocument(
                id = "inc2",
                docType = GstDocType.TAX_INVOICE,
                firmStateCode = "27",
                placeOfSupplyCode = "24",
                issueDate = "2026-12-29",
                isTaxInclusive = true,
                lines = listOf(GstLineItem(name = "Goods", quantity = 1.0, rate = 1120.0, gstRate = 12.0))
            )
        )
        assertEquals(1000.0, inter.taxableTotal, 0.01)
        assertEquals(120.0, inter.igstTotal, 0.01)
        assertEquals(1120.0, inter.grandTotal, 0.01)
    }

    @Test
    fun duplicateAsDraft_resetsStatusPaidAndDates() {
        val orig = GstDocument(
            id = "orig1",
            firmId = "utility",
            docType = GstDocType.TAX_INVOICE,
            docNumber = "INV/UES/2026-27/010",
            status = GstDocStatus.PAID,
            paidAmount = 5000.0,
            grandTotal = 5000.0,
            issueDate = "2026-12-01",
            dueDate = "2026-12-15",
            transportMode = "Road",
            dispatchFrom = "Pune",
            vehicleNumber = "MH12AB1234",
            isTaxInclusive = true,
            lines = listOf(GstLineItem(name = "Work", quantity = 1.0, rate = 5000.0, gstRate = 18.0))
        )
        val dup = GstTaxEngine.duplicateAsDraft(orig, "dup1", "2026-12-30", "2027-01-14")
        assertEquals("dup1", dup.id)
        assertEquals(GstDocStatus.DRAFT, dup.status)
        assertEquals("", dup.docNumber)
        assertEquals(0.0, dup.paidAmount, 0.001)
        assertEquals("2026-12-30", dup.issueDate)
        assertEquals("2027-01-14", dup.dueDate)
        assertEquals("Road", dup.transportMode)
        assertTrue(dup.isTaxInclusive)
    }

    @Test
    fun stockValuation_andFirmScopedMonthlySummary() {
        val items = listOf(
            com.example.data.model.GstItem(id = "i1", type = GstItemType.GOODS, name = "Helmet", currentStock = 10.0, purchasePrice = 150.0, salePrice = 250.0),
            com.example.data.model.GstItem(id = "i2", type = GstItemType.SERVICE, name = "Labor", currentStock = 0.0, purchasePrice = 500.0, salePrice = 800.0)
        )
        val valuation = GstTaxEngine.computeStockValuation(items)
        assertEquals(1500.0, valuation.totalValue, 0.01)
        assertEquals(1, valuation.goodsCount)

        val d1 = GstTaxEngine.computeDocumentTotals(
            GstDocument(id = "u1", firmId = "utility", docType = GstDocType.TAX_INVOICE, status = GstDocStatus.SENT, issueDate = "2026-12-10",
                lines = listOf(GstLineItem(name = "A", quantity = 1.0, rate = 1000.0, gstRate = 18.0)))
        )
        val d2 = GstTaxEngine.computeDocumentTotals(
            GstDocument(id = "v1", firmId = "vedant", docType = GstDocType.TAX_INVOICE, status = GstDocStatus.SENT, issueDate = "2026-12-12",
                lines = listOf(GstLineItem(name = "B", quantity = 1.0, rate = 2000.0, gstRate = 18.0)))
        )
        val sumAll = GstTaxEngine.buildMonthlySummary(listOf(d1, d2), "2026-12")
        val sumUtil = GstTaxEngine.buildMonthlySummary(listOf(d1, d2), "2026-12", "utility")
        assertEquals(3000.0, sumAll.taxableTotal, 0.01)
        assertEquals(1000.0, sumUtil.taxableTotal, 0.01)
    }

    @Test
    fun exactSplitRounding_usesCeilAndFloorPaise() {
        // Taxable 100.05 * 5% = 5.0025 -> taxPaise = 500 -> 2.50 + 2.50
        // Taxable 100.10 * 5% = 5.005 -> taxPaise = 501 -> CGST 2.51, SGST 2.50
        val doc = GstTaxEngine.computeDocumentTotals(
            GstDocument(
                id = "split1",
                docType = GstDocType.TAX_INVOICE,
                firmStateCode = "27",
                placeOfSupplyCode = "27",
                issueDate = "2026-12-29",
                roundOffMode = "none",
                lines = listOf(GstLineItem(name = "Part", quantity = 1.0, rate = 100.10, gstRate = 5.0))
            )
        )
        assertEquals(2.51, doc.cgstTotal, 0.001)
        assertEquals(2.50, doc.sgstTotal, 0.001)
        assertEquals(0.0, doc.utgstTotal, 0.001)
        assertEquals(105.11, doc.grandTotal, 0.001)
    }

    @Test
    fun unionTerritory_appliesCgstAndUtgst() {
        val doc = GstTaxEngine.computeDocumentTotals(
            GstDocument(
                id = "ut1",
                docType = GstDocType.TAX_INVOICE,
                firmStateCode = "04", // Chandigarh (UT without legislature)
                placeOfSupplyCode = "04",
                issueDate = "2026-12-29",
                lines = listOf(GstLineItem(name = "Cable", quantity = 1.0, rate = 1000.0, gstRate = 18.0))
            )
        )
        assertTrue(doc.isIntraUt)
        assertEquals(90.0, doc.cgstTotal, 0.01)
        assertEquals(90.0, doc.utgstTotal, 0.01)
        assertEquals(0.0, doc.sgstTotal, 0.01)
        assertEquals(1180.0, doc.grandTotal, 0.01)
    }

    @Test
    fun billDiscountBeforeGst_andRoundOffModes() {
        val base = GstDocument(
            id = "bd1",
            docType = GstDocType.TAX_INVOICE,
            firmStateCode = "27",
            placeOfSupplyCode = "27",
            issueDate = "2026-12-29",
            billDiscountType = "percent",
            billDiscountValue = 10.0,
            billDiscountBeforeGst = true,
            roundOffMode = "nearest",
            lines = listOf(GstLineItem(name = "Material", quantity = 1.0, rate = 1000.0, gstRate = 18.0))
        )
        val calc = GstTaxEngine.computeDocumentTotals(base)
        assertEquals(900.0, calc.taxableTotal, 0.01)
        assertEquals(100.0, calc.billDiscountAmount, 0.01)
        assertEquals(1062.0, calc.grandTotal, 0.01)

        val fractional = GstDocument(
            id = "ro1",
            docType = GstDocType.TAX_INVOICE,
            firmStateCode = "27",
            placeOfSupplyCode = "27",
            issueDate = "2026-12-29",
            lines = listOf(GstLineItem(name = "X", quantity = 1.0, rate = 100.20, gstRate = 0.0))
        )
        assertEquals(101.0, GstTaxEngine.computeDocumentTotals(fractional.copy(roundOffMode = "up")).grandTotal, 0.001)
        assertEquals(100.0, GstTaxEngine.computeDocumentTotals(fractional.copy(roundOffMode = "down")).grandTotal, 0.001)
        assertEquals(100.20, GstTaxEngine.computeDocumentTotals(fractional.copy(roundOffMode = "none")).grandTotal, 0.001)
    }

    @Test
    fun traderVsServiceProvider_secondaryUnitFreeQtyAndDamagedReturn() {
        val inv = GstDocument(
            id = "t1",
            docType = GstDocType.TAX_INVOICE,
            status = GstDocStatus.SENT,
            lines = listOf(
                GstLineItem(itemId = "itm_box", itemType = GstItemType.GOODS, name = "Bolts", quantity = 2.0, freeQty = 1.0, altUnitUsed = true, unitFactor = 10.0),
                GstLineItem(itemId = "", itemType = GstItemType.SERVICE, name = "Delivery", hsnSac = "996812", quantity = 1.0, rate = 200.0, isDeliveryCharge = true)
            )
        )
        // Trader: (2 + 1) * 10 = 30 deducted; delivery charge ignored
        assertEquals(-30.0, GstTaxEngine.computeStockDeltas(null, inv, firmIsTrader = true)["itm_box"] ?: 0.0, 0.001)
        // Service Provider: zero stock delta even for Goods line
        assertTrue(GstTaxEngine.computeStockDeltas(null, inv, firmIsTrader = false).isEmpty())

        val cnGood = inv.copy(docType = GstDocType.CREDIT_NOTE, lines = listOf(inv.lines[0].copy(returnCondition = "Good")))
        val cnDmg = inv.copy(docType = GstDocType.CREDIT_NOTE, lines = listOf(inv.lines[0].copy(returnCondition = "Damaged")))
        assertEquals(30.0, GstTaxEngine.computeStockDeltas(null, cnGood, firmIsTrader = true)["itm_box"] ?: 0.0, 0.001)
        assertTrue(GstTaxEngine.computeStockDeltas(null, cnDmg, firmIsTrader = true).isEmpty())
    }

    @Test
    fun purchaseAndDebitNoteStockEffects_andGstinChecksum() {
        val lines = listOf(
            GstLineItem(itemId = "cement", itemType = GstItemType.GOODS, name = "Cement", quantity = 10.0, freeQty = 2.0, unitFactor = 1.0),
            GstLineItem(itemId = "freight", itemType = GstItemType.SERVICE, name = "Delivery", hsnSac = "996812", quantity = 1.0, isDeliveryCharge = true)
        )
        val purEff = GstTaxEngine.purchaseStockEffect(lines)
        val dnEff = GstTaxEngine.debitNoteStockEffect(lines)
        assertEquals(12.0, purEff["cement"] ?: 0.0, 0.001)
        assertFalse(purEff.containsKey("freight"))
        assertEquals(-12.0, dnEff["cement"] ?: 0.0, 0.001)
        assertFalse(GstTaxEngine.gstinChecksumOk("27ABCDE1234F1Z5") && GstTaxEngine.gstinChecksumOk("27ABCDE1234F1Z6"))
    }

    @Test
    fun executiveLayout_defaultsFormattingAndBankSettingsRoundTrip() {
        assertEquals(com.example.data.model.GstInvoiceLayout.EXECUTIVE, com.example.data.model.GstInvoiceLayout.fromId(""))
        assertEquals(com.example.data.model.GstInvoiceLayout.EXECUTIVE, com.example.data.model.GstInvoiceLayout.fromId("executive"))
        assertEquals(com.example.data.model.GstInvoiceLayout.EXECUTIVE, com.example.data.model.GstInvoiceLayout.fromId("exact"))
        assertEquals("14 DEC 2026", GstTaxEngine.formatExecutiveDate("2026-12-14"))
        assertEquals("BKYPJ9493F", GstTaxEngine.derivePanFromGstin("27BKYPJ9493F1Z7"))
        assertEquals(
            "Eight Lakh Fifty Four Thousand Seven Hundred And Forty Three Rupees Only",
            GstTaxEngine.amountInWordsExecutive(854743.0)
        )
        val fs = GstFirmSettings(firmId = "vedant")
        assertEquals("executive", fs.pdfTemplate)
        assertEquals("CURRENT", fs.bankAccountType)
        assertEquals("AUTHORIZED SIGNATORY", fs.signatureLabel)
    }

    @Test
    fun strictPerFirmIsolation_neverLeaksBlankOrOtherFirmRecords() {
        val docs = listOf(
            GstTaxEngine.computeDocumentTotals(
                GstDocument(id = "d_u", firmId = "utility", docType = GstDocType.TAX_INVOICE, status = GstDocStatus.SENT, issueDate = "2026-12-10",
                    lines = listOf(GstLineItem(name = "Manpower U", quantity = 1.0, rate = 1000.0, gstRate = 18.0)))
            ),
            GstTaxEngine.computeDocumentTotals(
                GstDocument(id = "d_v", firmId = "vedant", docType = GstDocType.TAX_INVOICE, status = GstDocStatus.SENT, issueDate = "2026-12-11",
                    lines = listOf(GstLineItem(name = "Manpower V", quantity = 1.0, rate = 2000.0, gstRate = 18.0)))
            ),
            GstTaxEngine.computeDocumentTotals(
                GstDocument(id = "d_t", firmId = "apex_traders", docType = GstDocType.TAX_INVOICE, status = GstDocStatus.SENT, issueDate = "2026-12-12",
                    lines = listOf(GstLineItem(name = "Cement", quantity = 5.0, rate = 400.0, gstRate = 28.0)))
            ),
            GstTaxEngine.computeDocumentTotals(
                GstDocument(id = "d_blank", firmId = "", docType = GstDocType.TAX_INVOICE, status = GstDocStatus.SENT, issueDate = "2026-12-12",
                    lines = listOf(GstLineItem(name = "Legacy", quantity = 1.0, rate = 5000.0, gstRate = 18.0)))
            )
        )
        assertEquals(1000.0, GstTaxEngine.buildMonthlySummary(docs, "2026-12", "utility").taxableTotal, 0.01)
        assertEquals(2000.0, GstTaxEngine.buildMonthlySummary(docs, "2026-12", "vedant").taxableTotal, 0.01)
        assertEquals(2000.0, GstTaxEngine.buildMonthlySummary(docs, "2026-12", "apex_traders").taxableTotal, 0.01)
        assertEquals(1, docs.count { it.firmId == "apex_traders" })
        assertEquals(1, docs.count { it.firmId.isBlank() })
    }
}
