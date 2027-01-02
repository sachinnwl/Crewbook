package com.example.util

import com.example.data.model.BusinessProfile
import com.example.data.model.ClientRaBill
import com.example.data.model.Employee
import com.example.data.model.GstDocStatus
import com.example.data.model.GstDocType
import com.example.data.model.GstDocument
import com.example.data.model.GstFirmBusinessType
import com.example.data.model.GstFirmSettings
import com.example.data.model.GstItem
import com.example.data.model.GstItemType
import com.example.data.model.GstLineItem
import com.example.data.model.GstPayment
import com.example.data.model.GstPaymentDirection
import com.example.data.model.GstPaymentMode
import com.example.data.model.GstPurchaseBill
import com.example.data.model.SalarySlip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure JVM unit tests for CrewBook v5.5 rule, multi-firm Group P&L, CA Pack & guardrail engine. */
class CrewBookRuleEngineTest {

    @Test
    fun resolveActiveGstSlabs_handlesDefaultLegacyCustomAndLockedRate() {
        val defaultSlabs = CrewBookRuleEngine.resolveActiveGstSlabs()
        assertEquals(listOf(0.0, 5.0, 18.0, 40.0), defaultSlabs)

        val withLegacy = CrewBookRuleEngine.resolveActiveGstSlabs(includeLegacy = true)
        assertEquals(listOf(0.0, 5.0, 12.0, 18.0, 28.0, 40.0), withLegacy)

        val customPlusLocked = CrewBookRuleEngine.resolveActiveGstSlabs(
            customSlabs = CrewBookRuleEngine.parseSlabsCsv("0, 3, 5, 18, 40"),
            includeLegacy = false,
            alwaysIncludeRate = 12.0
        )
        assertEquals(listOf(0.0, 3.0, 5.0, 12.0, 18.0, 40.0), customPlusLocked)
    }

    @Test
    fun resolveEffectiveStatutoryRule_locksHistoricalMonths() {
        val v1 = StatutoryRuleVersion(id = "r1", effectiveFrom = "2026-04", pfWageCap = 15000.0)
        val v2 = StatutoryRuleVersion(id = "r2", effectiveFrom = "2027-01", pfWageCap = 25000.0)
        val versions = listOf(v2, v1)

        assertEquals("r1", CrewBookRuleEngine.resolveEffectiveStatutoryRule(versions, "2026-11").id)
        assertEquals("r2", CrewBookRuleEngine.resolveEffectiveStatutoryRule(versions, "2027-01").id)
        assertEquals("r2", CrewBookRuleEngine.resolveEffectiveStatutoryRule(versions, "2027-06").id)
        assertEquals("r1", CrewBookRuleEngine.resolveEffectiveStatutoryRule(versions, "2025-12").id)
    }

    @Test
    fun evaluateWageCode50Pct_andPreviewRuleImpact_calculatesAddBack() {
        val check = CrewBookRuleEngine.evaluateWageCode50Pct(gross = 20000.0, basicPlusDa = 9000.0, thresholdPct = 50.0)
        assertTrue(check.isBelowFloor)
        assertEquals(45.0, check.ratioPct, 0.01)
        assertEquals(1000.0, check.addBackAmount, 0.01)
        assertEquals(10000.0, check.adjustedPfWageBase, 0.01)

        val oldRule = StatutoryRuleVersion(pfWageCap = 15000.0, pfEmpPct = 12.0, esiWageCap = 21000.0, esiEmpPct = 0.75, wageCode50Enabled = false)
        val newRule = oldRule.copy(pfWageCap = 25000.0, wageCode50Enabled = true)
        val preview = CrewBookRuleEngine.previewRuleImpact(20000.0, 9000.0, oldRule, newRule)

        assertEquals(1080.0, preview.oldPfEmp, 0.01) // 12% of 9,000
        assertEquals(1200.0, preview.newPfEmp, 0.01) // 12% of 10,000
        assertEquals(150.0, preview.oldEsiEmp, 0.01) // 0.75% of 20,000
        assertEquals(-120.0, preview.deltaNet, 0.01)
    }

    @Test
    fun computeEwayBillStatus_checksTraderThresholdAndVehicle() {
        val bigNoVeh = GstDocument(docType = GstDocType.TAX_INVOICE, grandTotal = 55000.0, status = GstDocStatus.SENT)
        val s1 = CrewBookRuleEngine.computeEwayBillStatus(bigNoVeh, isTraderFirm = true)
        assertTrue(s1.required)
        assertFalse(s1.ready)

        val bigWithVeh = bigNoVeh.copy(vehicleNumber = "MH12AB1234")
        val s2 = CrewBookRuleEngine.computeEwayBillStatus(bigWithVeh, isTraderFirm = true)
        assertTrue(s2.required)
        assertTrue(s2.ready)

        val serviceBig = CrewBookRuleEngine.computeEwayBillStatus(bigNoVeh, isTraderFirm = false)
        assertFalse(serviceBig.required)

        val customLimit = CrewBookRuleEngine.computeEwayBillStatus(bigNoVeh, isTraderFirm = true, thresholdInr = 100000.0)
        assertFalse(customLimit.required)
    }

    @Test
    fun computeTds194c_appliesIndividualAndCompanyRates() {
        val ind = CrewBookRuleEngine.computeTds194c(100000.0, isIndividualOrHuf = true)
        assertEquals(1.0, ind.ratePct, 0.01)
        assertEquals(1000.0, ind.tdsAmount, 0.01)
        assertEquals(99000.0, ind.netReceivable, 0.01)

        val co = CrewBookRuleEngine.computeTds194c(100000.0, isIndividualOrHuf = false, indRatePct = 1.0, coRatePct = 2.5)
        assertEquals(2.5, co.ratePct, 0.01)
        assertEquals(2500.0, co.tdsAmount, 0.01)
        assertEquals(97500.0, co.netReceivable, 0.01)
    }

    @Test
    fun computeGroupPnlRollup_isolatesThreeFirmsAndTotalsCorrectly() {
        val f1 = BusinessProfile(id = "f1", companyName = "Alpha Traders")
        val f2 = BusinessProfile(id = "f2", companyName = "Beta Services")
        val f3 = BusinessProfile(id = "f3", companyName = "Gamma Manpower")

        val settings = mapOf(
            "f1" to GstFirmSettings(firmId = "f1", businessType = GstFirmBusinessType.TRADER),
            "f2" to GstFirmSettings(firmId = "f2", businessType = GstFirmBusinessType.SERVICE_PROVIDER),
            "f3" to GstFirmSettings(firmId = "f3", businessType = GstFirmBusinessType.SERVICE_PROVIDER)
        )
        val docs = listOf(
            GstDocument(id = "d1", firmId = "f1", docType = GstDocType.TAX_INVOICE, grandTotal = 50000.0, paidAmount = 20000.0, issueDate = "2026-11-01", dueDate = "2026-11-15", status = GstDocStatus.SENT),
            GstDocument(id = "d2", firmId = "f2", docType = GstDocType.TAX_INVOICE, grandTotal = 80000.0, paidAmount = 80000.0, issueDate = "2026-12-01", dueDate = "2026-12-31", status = GstDocStatus.PAID),
            GstDocument(id = "d3", firmId = "f3", docType = GstDocType.QUOTATION, grandTotal = 99999.0, status = GstDocStatus.SENT)
        )
        val payments = listOf(
            GstPayment(id = "p1", firmId = "f1", direction = GstPaymentDirection.RECEIPT_IN, amount = 20000.0, mode = GstPaymentMode.BANK_NEFT),
            GstPayment(id = "p2", firmId = "f2", direction = GstPaymentDirection.RECEIPT_IN, amount = 80000.0, mode = GstPaymentMode.UPI)
        )
        val slips = listOf(
            SalarySlip(id = "s1", firmId = "f2", sheetType = "ACTUAL", netPay = 30000.0),
            SalarySlip(id = "s2", firmId = "f2", sheetType = "COMPLIANCE", pfDeduction = 1800.0, employerPf = 1800.0)
        )
        val items = listOf(
            GstItem(id = "i1", firmId = "f1", type = GstItemType.GOODS, currentStock = 2.0, lowStockThreshold = 5.0)
        )
        val employees = listOf(
            Employee(id = "e1", firmId = "f2", fullName = "Ramesh", employmentStatus = "ACTIVE"),
            Employee(id = "e2", firmId = "f3", fullName = "Suresh", employmentStatus = "INACTIVE")
        )

        val summary = CrewBookRuleEngine.computeGroupPnlRollup(
            firms = listOf(f1, f2, f3),
            docs = docs,
            payments = payments,
            slips = slips,
            items = items,
            employees = employees,
            settingsByFirm = settings,
            todayIso = "2027-01-02"
        )

        assertEquals(3, summary.rows.size)
        assertEquals(130000.0, summary.totalBilledFy, 0.01) // ignores quotation
        assertEquals(100000.0, summary.totalCollected, 0.01)
        assertEquals(30000.0, summary.totalOverdue, 0.01)
        assertEquals(30000.0, summary.totalPayrollOut, 0.01)
        assertEquals(3600.0, summary.totalStatutory, 0.01)
        assertEquals(70000.0, summary.totalNetCash, 0.01)
        assertEquals("ROSE", summary.rows[0].health) // f1 overdue > 30 days
        assertEquals(1, summary.rows[0].lowStockCount)
        assertEquals("GREEN", summary.rows[1].health)
        assertEquals(1, summary.rows[1].activeCrewCount)
        assertEquals(0, summary.rows[2].activeCrewCount)
    }

    @Test
    fun computeGstrSummaryAndItc_andBuildCaPackCsv_excludesQuotesAndComputesCarryForward() {
        val sales = listOf(
            GstDocument(
                id = "t1", docNumber = "INV/001", docType = GstDocType.TAX_INVOICE, status = GstDocStatus.SENT,
                issueDate = "2026-12-10", partyName = "Acme", partyGstin = "27AABCU9603R1ZM",
                taxableTotal = 10000.0, cgstTotal = 900.0, sgstTotal = 900.0, grandTotal = 11800.0,
                lines = listOf(GstLineItem(gstRate = 18.0, taxableValue = 10000.0))
            ),
            GstDocument(
                id = "q1", docNumber = "QT/001", docType = GstDocType.QUOTATION, status = GstDocStatus.SENT,
                issueDate = "2026-12-12", partyName = "Lead",
                taxableTotal = 50000.0, cgstTotal = 4500.0, sgstTotal = 4500.0, grandTotal = 59000.0
            ),
            GstDocument(
                id = "c1", docNumber = "CN/001", docType = GstDocType.CREDIT_NOTE, status = GstDocStatus.SENT,
                issueDate = "2026-12-15", partyName = "Acme", partyGstin = "27AABCU9603R1ZM",
                taxableTotal = 2000.0, cgstTotal = 180.0, sgstTotal = 180.0, grandTotal = 2360.0,
                lines = listOf(GstLineItem(gstRate = 18.0, taxableValue = 2000.0))
            )
        )
        val purchases = listOf(
            GstPurchaseBill(id = "pb1", billDate = "2026-12-05", cgstTotal = 1000.0, sgstTotal = 1000.0, grandTotal = 12000.0)
        )
        val gstr = CrewBookRuleEngine.computeGstrSummaryAndItc(sales, purchases, "2026-12")
        assertEquals(1, gstr.b2bCount)
        assertEquals(0, gstr.b2cCount)
        assertEquals(1, gstr.creditNoteCount)
        assertEquals(8000.0, gstr.outwardTaxable, 0.01)
        assertEquals(1440.0, gstr.totalOutputTax, 0.01)
        assertEquals(2000.0, gstr.totalItc, 0.01)
        assertEquals(0.0, gstr.netTaxPayable, 0.01)
        assertEquals(560.0, gstr.creditCarryForward, 0.01)
        assertEquals(8000.0, gstr.slabBreakdown[18.0] ?: 0.0, 0.01)

        val csv = CrewBookRuleEngine.buildCaPackCsv(
            firmName = "Beta Services",
            monthKey = "2026-12",
            salesDocs = sales,
            purchaseBills = purchases,
            slips = listOf(SalarySlip(monthYear = "2026-12", pfDeduction = 1800.0, employerPf = 1800.0, ptrcDeduction = 200.0))
        )
        assertTrue(csv.contains("CREWBOOK CA PACK,\"Beta Services\",\"2026-12\""))
        assertTrue(csv.contains("ITC Carry Forward,560.0"))
        assertTrue(csv.contains("EPF (Emp + Er),3600.0"))
    }

    @Test
    fun computePoUtilization_classifiesWarnCriticalAndExpired() {
        val po = ClientContractPo(id = "po1", firmId = "f1", clientName = "Everest", poNumber = "PO-101", contractValue = 100000.0, endDate = "2027-01-20")
        val docs = listOf(GstDocument(firmId = "f1", poNumber = "PO-101", docType = GstDocType.TAX_INVOICE, status = GstDocStatus.SENT, grandTotal = 88000.0))
        val ra = listOf(ClientRaBill(firmId = "f1", siteLocation = "Everest", grossWorkValue = 100000.0, serviceChargeAmount = 5000.0))

        val warn = CrewBookRuleEngine.computePoUtilization(po, docs, emptyList(), "2027-01-02")
        assertEquals(88.0, warn.utilizationPct, 0.01)
        assertEquals("WARN", warn.alertLevel)

        val crit = CrewBookRuleEngine.computePoUtilization(po, docs, ra, "2027-01-02")
        assertEquals(105.0, crit.utilizationPct, 0.01)
        assertEquals("CRITICAL", crit.alertLevel)

        val expired = CrewBookRuleEngine.computePoUtilization(po.copy(endDate = "2026-12-31"), emptyList(), emptyList(), "2027-01-02")
        assertEquals("EXPIRED", expired.alertLevel)
    }

    @Test
    fun buildMonthlyOwnerCalendar_uses24To23CycleAndRemovesTdsDeposit() {
        val cycle = CrewBookRuleEngine.computeBillingCycleWindow("2026-12")
        assertEquals("2026-11-24", cycle.startIso)
        assertEquals("2026-12-23", cycle.endIso)
        assertEquals("24 Nov – 23 Dec", cycle.label)

        val items = CrewBookRuleEngine.buildMonthlyOwnerCalendar(
            monthKey = "2026-12",
            completedKeys = setOf("cycle_close_23", "sal_prep_1"),
            todayIso = "2027-01-02"
        )
        assertEquals(9, items.size)
        val byKey = items.associateBy { it.key }
        assertNull(byKey["tds_7"]) // auto-deducted by clients — must not appear
        assertEquals("2026-12-23", byKey["cycle_close_23"]?.dueDateIso)
        assertEquals("DONE", byKey["cycle_close_23"]?.status)
        assertEquals("2027-01-01", byKey["sal_prep_1"]?.dueDateIso)
        assertEquals("DONE", byKey["sal_prep_1"]?.status)
        assertEquals("2027-01-03", byKey["consultant_ca_3"]?.dueDateIso)
        assertEquals("DUE_SOON", byKey["consultant_ca_3"]?.status) // tomorrow!
        assertEquals("2027-01-05", byKey["client_pay_5"]?.dueDateIso)
        assertEquals("DUE_SOON", byKey["client_pay_5"]?.status)
        assertEquals("2027-01-07", byKey["salary_pay_7"]?.dueDateIso)
        assertEquals("UPCOMING", byKey["salary_pay_7"]?.status)
        assertEquals("2027-01-11", byKey["gstr1_11"]?.dueDateIso)
        assertEquals("2027-01-15", byKey["epf_15"]?.dueDateIso)
        assertEquals("2027-01-15", byKey["esi_15"]?.dueDateIso)
        assertEquals("2027-01-20", byKey["gstr3b_20"]?.dueDateIso)
    }

    @Test
    fun reconcilePartiesAndItemsFromDocs_populatesEverestWithoutDuplicates() {
        val docs = listOf(
            GstDocument(
                id = "d1", firmId = "vedant_eng", docType = GstDocType.TAX_INVOICE, status = GstDocStatus.SENT,
                partyName = "Everest Industries Ltd", partyGstin = "27AABCE1234F1Z5",
                lines = listOf(
                    GstLineItem(name = "PF and ESIC Reimbursement", hsnSac = "998519", rate = 104248.0, gstRate = 18.0)
                )
            ),
            GstDocument(
                id = "d2", firmId = "vedant_eng", docType = GstDocType.TAX_INVOICE, status = GstDocStatus.SENT,
                partyName = "everest industries ltd", partyGstin = "27AABCE1234F1Z5",
                lines = listOf(
                    GstLineItem(name = "Manpower Supply Services", hsnSac = "998519", rate = 854743.0, gstRate = 18.0),
                    GstLineItem(name = "PF and ESIC Reimbursement", hsnSac = "998519", rate = 104248.0, gstRate = 18.0)
                )
            ),
            GstDocument(
                id = "d3", firmId = "vedant_eng", docType = GstDocType.TAX_INVOICE, status = GstDocStatus.CANCELLED,
                partyName = "Cancelled Party",
                lines = listOf(GstLineItem(name = "Ignored Service", rate = 500.0))
            )
        )
        val first = CrewBookRuleEngine.reconcilePartiesAndItemsFromDocs(docs, emptyList(), emptyList(), emptyMap(), nowMs = 1L)
        assertEquals(1, first.newParties.size)
        assertEquals("Everest Industries Ltd", first.newParties[0].name, )
        assertEquals("27", first.newParties[0].stateCode)
        assertEquals(2, first.newItems.size)
        assertTrue(first.newItems.all { it.type == GstItemType.SERVICE })

        // Re-running is strictly idempotent (zero duplicates)
        val second = CrewBookRuleEngine.reconcilePartiesAndItemsFromDocs(docs, first.mergedParties, first.mergedItems, emptyMap(), nowMs = 2L)
        assertFalse(second.hasChanges)
    }

    @Test
    fun computeNextTaskDueDate_advancesDailyWeeklyAndMonthlySafely() {
        assertEquals("2027-01-03", CrewBookRuleEngine.computeNextTaskDueDate("2027-01-02", "DAILY"))
        assertEquals("2027-01-09", CrewBookRuleEngine.computeNextTaskDueDate("2027-01-02", "WEEKLY"))
        assertEquals("2027-02-28", CrewBookRuleEngine.computeNextTaskDueDate("2027-01-31", "MONTHLY_DAY"))
        assertEquals("2027-01-03", CrewBookRuleEngine.computeNextTaskDueDate("2026-12-03", "MONTHLY_DAY"))
    }

    @Test
    fun guardrailsAndBankCashSplit_workAccurately() {
        val docs = listOf(
            GstDocument(id = "d1", firmId = "f1", docNumber = "INV/2026/001", status = GstDocStatus.SENT),
            GstDocument(id = "d2", firmId = "f1", docNumber = "INV/2026/002", status = GstDocStatus.CANCELLED)
        )
        assertTrue(CrewBookRuleEngine.findDuplicateDocNumber(docs, "f1", "inv/2026/001"))
        assertFalse(CrewBookRuleEngine.findDuplicateDocNumber(docs, "f1", "INV/2026/001", excludeDocId = "d1"))
        assertFalse(CrewBookRuleEngine.findDuplicateDocNumber(docs, "f1", "INV/2026/002")) // cancelled ignored
        assertFalse(CrewBookRuleEngine.findDuplicateDocNumber(docs, "f2", "INV/2026/001")) // other firm isolated

        assertNull(CrewBookRuleEngine.checkGstinPosMismatch("27AABCU9603R1ZM", "27"))
        assertNotNull(CrewBookRuleEngine.checkGstinPosMismatch("29AABCU9603R1ZM", "27"))

        val payments = listOf(
            GstPayment(firmId = "f1", direction = GstPaymentDirection.RECEIPT_IN, mode = GstPaymentMode.BANK_NEFT, amount = 10000.0),
            GstPayment(firmId = "f1", direction = GstPaymentDirection.RECEIPT_IN, mode = GstPaymentMode.CASH, amount = 2500.0),
            GstPayment(firmId = "f1", direction = GstPaymentDirection.PAYMENT_OUT, mode = GstPaymentMode.CASH, amount = 500.0)
        )
        val split = CrewBookRuleEngine.computeBankCashSplit(payments, "f1")
        assertEquals(10000.0, split.netBank, 0.01)
        assertEquals(2000.0, split.netCash, 0.01)
    }
}
