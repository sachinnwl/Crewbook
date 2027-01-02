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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GstBridgeAndAgingTest {

    private val testFirm = BusinessProfile(
        id = "vedant_eng",
        companyName = "Vedant Engineering Services",
        gstNumber = "27BKYPJ9493F1Z7"
    )
    private val testSettings = GstFirmSettings(
        firmId = "vedant_eng",
        stateCode = "27",
        upiId = "vedant@okaxis",
        terms = "Payment due in 30 days."
    )

    @Test
    fun bumpMonthInText_advancesYearBoundaryAndPreservesCase() {
        assertEquals("January 2027", GstBridgeAndAging.bumpMonthInText("December 2026"))
        assertEquals("JAN 2027", GstBridgeAndAging.bumpMonthInText("DEC 2026"))
        assertEquals("mar-2027", GstBridgeAndAging.bumpMonthInText("feb-2027"))
        assertEquals("No month here", GstBridgeAndAging.bumpMonthInText("No month here"))
    }

    @Test
    fun cloneInvoiceForNextCycle_preservesCreditTermAndBumpsDescriptions() {
        val original = GstDocument(
            id = "doc_1",
            docType = GstDocType.TAX_INVOICE,
            docNumber = "INV/2026-27/0075",
            firmId = "vedant_eng",
            issueDate = "2026-12-01",
            dueDate = "2026-12-16", // 15-day credit term
            workDetails = "Manpower Supply — December 2026",
            lines = listOf(
                GstLineItem(
                    name = "MANPOWER SUPPLY FOR DEC 2026",
                    description = "Site attendance attached for December 2026",
                    hsnSac = "998519",
                    quantity = 1.0,
                    rate = 100000.0,
                    gstRate = 18.0
                )
            ),
            notes = "Billing period December 2026",
            paidAmount = 50000.0,
            status = GstDocStatus.PARTIAL
        )

        val cloned = GstBridgeAndAging.cloneInvoiceForNextCycle(original, todayIso = "2027-01-02")

        assertEquals("", cloned.id)
        assertEquals("", cloned.docNumber)
        assertEquals(GstDocStatus.DRAFT, cloned.status)
        assertEquals(0.0, cloned.paidAmount, 0.01)
        assertEquals("2027-01-02", cloned.issueDate)
        assertEquals("2027-01-17", cloned.dueDate)
        assertTrue(cloned.workDetails.contains("January 2027"))
        assertTrue(cloned.lines.first().name.contains("JAN 2027"))
        assertTrue(cloned.lines.first().description.contains("January 2027"))
        assertTrue(cloned.notes.contains("January 2027"))
    }

    @Test
    fun buildTaxInvoiceFromRaBill_usesGrossPlusServiceChargeAndMatchesPartyState() {
        val bill = ClientRaBill(
            id = "ra_1",
            firmId = "vedant_eng",
            siteLocation = "Everest Industries Ltd",
            monthYear = "2026-12",
            billNumber = "RA-012",
            dueDate = "2027-01-20",
            grossWorkValue = 100000.0,
            serviceChargeAmount = 10000.0,
            gstAmount = 19800.0 // 18% of 110000
        )
        val outOfStateParty = GstParty(
            id = "p_guj",
            firmId = "vedant_eng",
            name = "Everest Industries Ltd",
            stateCode = "24", // Gujarat -> inter-state IGST
            gstin = "24AAACE7550N1ZA"
        )

        val draft = GstBridgeAndAging.buildTaxInvoiceFromRaBill(
            bill = bill,
            firm = testFirm,
            firmSettings = testSettings,
            parties = listOf(outOfStateParty),
            todayIso = "2027-01-02"
        )

        assertEquals(GstDocType.TAX_INVOICE, draft.docType)
        assertEquals(GstDocStatus.DRAFT, draft.status)
        assertEquals("998519", draft.lines.first().hsnSac)
        assertEquals(110000.0, draft.lines.first().rate, 0.01)
        assertEquals(18.0, draft.lines.first().gstRate, 0.01)
        assertEquals(19800.0, draft.igstTotal, 0.01)
        assertEquals(0.0, draft.cgstTotal, 0.01)
        assertEquals(129800.0, draft.grandTotal, 0.01)
    }

    @Test
    fun buildTaxInvoiceFromSalarySheet_addsOptionalServiceChargeLine() {
        val intraParty = GstParty(
            id = "p_mh",
            firmId = "vedant_eng",
            name = "Birlanu Plant",
            stateCode = "27"
        )
        val draft = GstBridgeAndAging.buildTaxInvoiceFromSalarySheet(
            firm = testFirm,
            firmSettings = testSettings,
            site = "Birlanu Plant",
            monthKey = "2026-12",
            workerCount = 12,
            totalMandays = 312.0,
            wagesTotal = 200000.0,
            statutoryTotal = 25000.0,
            serviceChargePct = 10.0,
            gstRatePct = 18.0,
            clientParty = intraParty,
            todayIso = "2027-01-02",
            isCompliance = true
        )

        assertEquals(2, draft.lines.size)
        assertEquals("998519", draft.lines[0].hsnSac)
        assertEquals(225000.0, draft.lines[0].rate, 0.01)
        assertEquals(22500.0, draft.lines[1].rate, 0.01)
        assertEquals(247500.0, draft.taxableTotal, 0.01)
        assertEquals(0.0, draft.igstTotal, 0.01)
        assertTrue(draft.cgstTotal > 0.0 && draft.sgstTotal > 0.0)
    }

    @Test
    fun compute4BucketAging_andOverdueSorting_handleAllRanges() {
        val docs = listOf(
            GstDocument(id = "d1", docType = GstDocType.TAX_INVOICE, status = GstDocStatus.SENT, dueDate = "2026-12-20", grandTotal = 1000.0), // 13d -> 0_30
            GstDocument(id = "d2", docType = GstDocType.TAX_INVOICE, status = GstDocStatus.SENT, dueDate = "2026-11-20", grandTotal = 2000.0), // 43d -> 31_60
            GstDocument(id = "d3", docType = GstDocType.TAX_INVOICE, status = GstDocStatus.SENT, dueDate = "2026-10-20", grandTotal = 3000.0), // 74d -> 61_90
            GstDocument(id = "d4", docType = GstDocType.TAX_INVOICE, status = GstDocStatus.SENT, dueDate = "2026-09-10", grandTotal = 4000.0), // 114d -> 90_plus
            GstDocument(id = "draft", docType = GstDocType.TAX_INVOICE, status = GstDocStatus.DRAFT, dueDate = "2026-08-01", grandTotal = 9999.0), // ignored
            GstDocument(id = "quote", docType = GstDocType.QUOTATION, status = GstDocStatus.SENT, dueDate = "2026-08-01", grandTotal = 8888.0) // ignored
        )
        val aging = GstBridgeAndAging.compute4BucketAging(docs, todayIso = "2027-01-02")
        assertEquals(1000.0, aging.bucket0To30, 0.01)
        assertEquals(2000.0, aging.bucket31To60, 0.01)
        assertEquals(3000.0, aging.bucket61To90, 0.01)
        assertEquals(4000.0, aging.bucket90Plus, 0.01)
        assertEquals(10000.0, aging.total, 0.01)

        val overdue = GstBridgeAndAging.overdueDocsWithDays(docs, todayIso = "2027-01-02")
        assertEquals(listOf("d4", "d3", "d2", "d1"), overdue.map { it.doc.id })
        assertEquals("90_plus", overdue.first().bucketKey)
    }

    @Test
    fun whatsAppReminderMessages_includeUpiLinkOnlyWhenValid() {
        val doc = GstDocument(
            docNumber = "INV/0075",
            partyName = "Everest Ltd",
            dueDate = "2026-12-20",
            grandTotal = 5000.0,
            paidAmount = 1000.0
        )
        val withUpi = GstBridgeAndAging.buildWhatsAppOverdueMessage(doc, "Vedant Eng", "vedant@okaxis", "2027-01-02")
        assertTrue(withUpi.contains("INV/0075"))
        assertTrue(withUpi.contains("13 days"))
        assertTrue(withUpi.contains("vedant@okaxis"))
        assertTrue(withUpi.contains("upi://pay"))

        val withoutUpi = GstBridgeAndAging.buildWhatsAppOverdueMessage(doc, "Vedant Eng", "", "2027-01-02")
        assertFalse(withoutUpi.contains("upi://pay"))

        val partyMsg = GstBridgeAndAging.buildPartyWhatsAppReminderMessage("Everest Ltd", 4000.0, "Vedant Eng", "vedant@okaxis", 45)
        assertTrue(partyMsg.contains("oldest overdue: 45 days"))
        assertTrue(partyMsg.contains("vedant@okaxis"))

        val waLink = GstBridgeAndAging.buildWhatsAppDeepLink("9876543210", "Hi there")
        assertTrue(waLink.startsWith("https://wa.me/919876543210?text="))
    }

    @Test
    fun marginSummary_detectsNegativeMarginAndLowStock() {
        val items = listOf(
            GstItem(id = "i1", type = GstItemType.GOODS, name = "Helmet", purchasePrice = 100.0, salePrice = 150.0, currentStock = 10.0, lowStockThreshold = 5.0),
            GstItem(id = "i2", type = GstItemType.GOODS, name = "Gloves", purchasePrice = 80.0, salePrice = 60.0, currentStock = 2.0, lowStockThreshold = 5.0),
            GstItem(id = "s1", type = GstItemType.SERVICE, name = "Labour", purchasePrice = 0.0, salePrice = 500.0)
        )
        val neg = GstBridgeAndAging.computeItemMargin(items[1])
        assertTrue(neg.isNegative)
        assertEquals(-20.0, neg.unitMargin, 0.01)

        val summary = GstBridgeAndAging.computeCatalogMarginSummary(items)
        assertEquals(2, summary.goodsCount)
        assertEquals(1, summary.lowStockCount)
        assertEquals(1, summary.negativeMarginCount)
        assertEquals(1160.0, summary.totalCostValue, 0.01)
        assertEquals(1620.0, summary.totalRetailValue, 0.01)
        assertEquals(460.0, summary.totalPotentialProfit, 0.01)
    }

    @Test
    fun shouldShowOptionalModule_hidesOnlyWhenEmptyAndNotActivated() {
        assertFalse(GstBridgeAndAging.shouldShowOptionalModule(0, false))
        assertTrue(GstBridgeAndAging.shouldShowOptionalModule(0, true))
        assertTrue(GstBridgeAndAging.shouldShowOptionalModule(2, false))
    }
}
