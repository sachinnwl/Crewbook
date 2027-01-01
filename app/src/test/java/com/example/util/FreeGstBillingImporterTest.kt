package com.example.util

import com.example.data.model.BusinessProfile
import com.example.data.model.GstBillingSnapshot
import com.example.data.model.GstDocType
import com.example.data.model.GstItemType
import com.example.data.model.GstPartyType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FreeGstBillingImporterTest {

    private val vedantFirm = BusinessProfile(
        id = "vedant_eng",
        companyName = "Vedant Engineering Services",
        shortCode = "VES",
        gstNumber = "27BKYPJ9493F1Z7"
    )

    private val sampleBackupJson = """
        {
          "exportedAt": "2027-01-01T07:33:48.293Z",
          "version": "1.10.90",
          "__freegstbill_backup": true,
          "profile": {
            "businessName": "VEDANT ENGINEERING SERVICES",
            "state": "Maharashtra",
            "gstin": "27BKYPJ9493F1Z7",
            "bankName": "UNION BANK OF INDIA",
            "accountNumber": "504301010033435",
            "ifsc": " UBIN0550434",
            "upiId": ""
          },
          "profiles": [
            {
              "businessName": "VEDANT ENGINEERING SERVICES",
              "state": "Maharashtra",
              "gstin": "27BKYPJ9493F1Z7",
              "bankName": "UNION BANK OF INDIA",
              "accountNumber": "504301010033435",
              "ifsc": " UBIN0550434",
              "upiId": ""
            }
          ],
          "clients": [
            {
              "id": "cli_1",
              "name": "BirlaNu Limited",
              "address": "Gat no 347, Musarane Village",
              "city": "Thane",
              "pin": "",
              "state": "Maharashtra",
              "gstin": "27AAACH2676Q1Z0"
            },
            {
              "id": "cli_2",
              "name": " Everest Industries Ltd",
              "address": "Gat No 152, Lakhmapur , Dindori\t\t\t\t",
              "city": "Nasik",
              "pin": "422203",
              "state": "Maharashtra",
              "gstin": "27AAACE7550N1ZA"
            }
          ],
          "termsTemplates": [
            {
              "id": "default",
              "name": "Standard Terms",
              "content": "1. Payment is due within 30 days.\n2. Interest @ 18% p.a.\n<br>"
            },
            {
              "id": "tpl_2",
              "name": "My Terms",
              "content": "<span style=\"font-size: 13.6px;\">1. Custom Terms</span>"
            }
          ],
          "products": [
            { "id": "prod_pf", "name": "PF REIMBURSEMENT", "hsn": "9971", "unit": "NA", "kind": "service", "taxPercent": 0, "description": "EMPLOYER SHARE RS" },
            { "id": "prod_esi", "name": "ESIC REIMBURSEMENT", "hsn": "9971", "unit": "NA", "kind": "service", "taxPercent": 0, "description": "" },
            { "id": "prod_mp", "name": "MANPOWER SUPPLY FOR DAILY MAINTENANCE AND MACHINE OPERATIONS", "hsn": "998519", "unit": "NA", "kind": "service", "taxPercent": 0, "description": "BILL SUMMARY" }
          ],
          "bills": [
            {
              "id": "INV/2026-27/0074",
              "clientName": " Everest Industries Ltd",
              "invoiceNumber": "INV/2026-27/0074",
              "invoiceDate": "2026-12-14",
              "invoiceType": "tax-invoice",
              "status": "unpaid",
              "paidAmount": 0,
              "payments": [],
              "data": {
                "client": { "name": " Everest Industries Ltd", "address": "Gat No 152, Lakhmapur , Dindori\t\t\t\t", "city": "Nasik", "pin": "422203", "state": "Maharashtra", "gstin": "27AAACE7550N1ZA" },
                "details": { "invoiceNumber": "INV/2026-27/0074", "invoiceDate": "2026-12-14", "workDetails": " PF AND ESIC REIMBURSEMENT NOVEMBER 2026" },
                "customNotes": "All Compliance Related Documents Attached with invoice",
                "items": [
                  { "name": "PF REIMBURSEMENT", "hsn": "9971", "quantity": 1, "unit": "NA", "rate": 62105, "discount": 0, "taxPercent": 18, "productId": "prod_pf", "description": "Employers Share Rs 59716 + Admin Charges Rs 2389 Total 62105/-" },
                  { "name": "ESIC REIMBURSEMENT", "hsn": "9971", "quantity": 1, "unit": "NA", "rate": 26241, "discount": 0, "taxPercent": 18, "productId": "prod_esi", "description": "ESIC GROSS RS 807397.60 X3.25% = Rs26241/-" }
                ]
              }
            },
            {
              "id": "INV/2026-27/0075",
              "clientName": " Everest Industries Ltd",
              "invoiceNumber": "INV/2026-27/0075",
              "invoiceDate": "2026-12-14",
              "invoiceType": "tax-invoice",
              "status": "unpaid",
              "paidAmount": 0,
              "payments": [],
              "data": {
                "client": { "name": " Everest Industries Ltd", "address": "Gat No 152, Lakhmapur , Dindori\t\t\t\t", "city": "Nasik", "pin": "422203", "state": "Maharashtra", "gstin": "27AAACE7550N1ZA" },
                "details": { "invoiceNumber": "INV/2026-27/0075", "invoiceDate": "2026-12-14" },
                "items": [
                  { "name": "MANPOWER SUPPLY FOR DAILY MAINTENANCE AND MACHINE OPERATIONS", "hsn": "998519", "quantity": 1, "unit": "NA", "rate": 854743, "discount": 0, "taxPercent": 0, "productId": "prod_mp", "description": "BILL SUMMARY, ATTENDANCE SHEET,SCRUM INVOICES ATTACHED" }
                ]
              }
            }
          ],
          "receipts": [],
          "suppliers": [],
          "meta": {
            "counter_RCP": 3,
            "counter_INV": 75,
            "defaultTermsId@@27BKYPJ9493F1Z7": "default"
          }
        }
    """.trimIndent()

    @Test
    fun detectFreeGstBackup_acceptsBackupAndRejectsCrewBookNative() {
        assertTrue(FreeGstBillingImporter.isFreeGstBackup(sampleBackupJson))
        assertFalse(FreeGstBillingImporter.isFreeGstBackup("""{"app":"CrewBook GST Billing","version":"4.4"}"""))
        assertFalse(FreeGstBillingImporter.isFreeGstBackup("not json"))
    }

    @Test
    fun previewAndMap_sanitizesDataComputesExactTotalsAndAdvancesCounter() {
        val plan = FreeGstBillingImporter.previewAndMap(
            jsonText = sampleBackupJson,
            existing = GstBillingSnapshot(),
            firms = listOf(vedantFirm)
        )

        assertEquals("1.10.90", plan.sourceVersion)
        assertEquals(1, plan.firmsUpdated)
        assertEquals(2, plan.partiesAdded)
        assertEquals(3, plan.itemsAdded)
        assertEquals(2, plan.docsAdded)
        assertEquals(0, plan.duplicatesSkipped)
        assertEquals(76, plan.nextInvoiceSeq)
        assertEquals("INV/2026-27/0076", plan.nextInvoiceNumber)

        val fs = plan.mergedSettings.byFirm["vedant_eng"]
        assertNotNull(fs)
        assertEquals("UBIN0550434", fs!!.bankIfsc)
        assertEquals("UNION BANK OF INDIA", fs.bankName)
        assertFalse(fs.terms.contains("<br>"))
        assertFalse(fs.terms.contains("<span"))
        assertEquals(75, fs.countersByFy["2026-27"]?.get(GstDocType.TAX_INVOICE.name))

        val everest = plan.mergedParties.first { it.gstin == "27AAACE7550N1ZA" }
        assertEquals(GstPartyType.CUSTOMER, everest.type)
        assertEquals("Everest Industries Ltd", everest.name)
        assertFalse(everest.address.contains("\t"))

        assertTrue(plan.mergedItems.all { it.type == GstItemType.SERVICE })
        assertTrue(plan.mergedItems.any { it.name == "PF REIMBURSEMENT" && it.hsnSac == "9971" })

        val inv74 = plan.mergedDocuments.first { it.docNumber == "INV/2026-27/0074" }
        assertEquals(88346.0, inv74.taxableTotal, 0.01)
        assertEquals(7951.14, inv74.cgstTotal, 0.01)
        assertEquals(7951.14, inv74.sgstTotal, 0.01)
        assertEquals(-0.28, inv74.roundOff, 0.01)
        assertEquals(104248.0, inv74.grandTotal, 0.01)
        assertEquals("PF AND ESIC REIMBURSEMENT NOVEMBER 2026", inv74.workDetails)
        assertEquals("All Compliance Related Documents Attached with invoice", inv74.notes)
        assertTrue(inv74.lines[0].description.startsWith("Employers Share Rs 59716"))

        val inv75 = plan.mergedDocuments.first { it.docNumber == "INV/2026-27/0075" }
        assertEquals(854743.0, inv75.taxableTotal, 0.01)
        assertEquals(0.0, inv75.cgstTotal, 0.01)
        assertEquals(0.0, inv75.sgstTotal, 0.01)
        assertEquals(0.0, inv75.roundOff, 0.01)
        assertEquals(854743.0, inv75.grandTotal, 0.01)

        // Re-importing over older docs missing workDetails / line description enriches cleanly without duplicating
        val legacyDocs = plan.mergedDocuments.map { d ->
            if (d.docNumber == "INV/2026-27/0074") {
                d.copy(
                    workDetails = "",
                    customTerms = "",
                    notes = "",
                    lines = d.lines.map { it.copy(description = "") }
                )
            } else d
        }
        val legacySnapshot = GstBillingSnapshot(
            settings = plan.mergedSettings,
            parties = plan.mergedParties,
            items = plan.mergedItems,
            documents = legacyDocs,
            payments = plan.mergedPayments
        )
        val enrichPass = FreeGstBillingImporter.previewAndMap(sampleBackupJson, legacySnapshot, listOf(vedantFirm))
        assertEquals(0, enrichPass.docsAdded)
        assertTrue(enrichPass.docsUpdated >= 1)
        val enriched74 = enrichPass.mergedDocuments.first { it.docNumber == "INV/2026-27/0074" }
        assertEquals("PF AND ESIC REIMBURSEMENT NOVEMBER 2026", enriched74.workDetails)
        assertEquals("All Compliance Related Documents Attached with invoice", enriched74.notes)
        assertTrue(enriched74.lines[0].description.startsWith("Employers Share Rs 59716"))

        // 3rd pass over already-enriched docs must be fully idempotent (0 added, 0 updated)
        val existingAfterEnrich = GstBillingSnapshot(
            settings = enrichPass.mergedSettings,
            parties = enrichPass.mergedParties,
            items = enrichPass.mergedItems,
            documents = enrichPass.mergedDocuments,
            payments = enrichPass.mergedPayments
        )
        val thirdPass = FreeGstBillingImporter.previewAndMap(sampleBackupJson, existingAfterEnrich, listOf(vedantFirm))
        assertEquals(0, thirdPass.partiesAdded)
        assertEquals(0, thirdPass.itemsAdded)
        assertEquals(0, thirdPass.docsAdded)
        assertEquals(0, thirdPass.docsUpdated)
        assertTrue(thirdPass.duplicatesSkipped >= 7)
        assertEquals(76, thirdPass.nextInvoiceSeq)
    }

    @Test
    fun realAttachedBackupFile_ifPresent_parsesCleanly() {
        val candidate = File("../public/assets/aistudio/freegstbill-backup-2027-01-01_4c9d1d9c.json")
        if (!candidate.exists()) return
        val raw = candidate.readText(Charsets.UTF_8)
        assertTrue(FreeGstBillingImporter.isFreeGstBackup(raw))
        val plan = FreeGstBillingImporter.previewAndMap(raw, GstBillingSnapshot(), listOf(vedantFirm))
        assertEquals(2, plan.partiesAdded)
        assertEquals(3, plan.itemsAdded)
        assertEquals(2, plan.docsAdded)
        assertEquals(76, plan.nextInvoiceSeq)
        assertEquals("INV/2026-27/0076", plan.nextInvoiceNumber)
        assertEquals(170818.84, plan.openingBankBalance, 0.01)
        assertEquals(104248.0, plan.mergedDocuments.first { it.docNumber == "INV/2026-27/0074" }.grandTotal, 0.01)
        assertEquals(854743.0, plan.mergedDocuments.first { it.docNumber == "INV/2026-27/0075" }.grandTotal, 0.01)
    }
}
