package com.example.util

import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultFirms
import com.example.data.model.GstBillingSnapshot
import com.example.data.model.GstDocStatus
import com.example.data.model.GstDocType
import com.example.data.model.GstDocument
import com.example.data.model.GstFirmSettings
import com.example.data.model.GstItem
import com.example.data.model.GstItemType
import com.example.data.model.GstLineItem
import com.example.data.model.GstParty
import com.example.data.model.GstPartyType
import com.example.data.model.GstPayment
import com.example.data.model.GstPaymentDirection
import com.example.data.model.GstPaymentMode
import com.example.data.model.GstSettings
import com.example.data.model.IndianStates
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/**
 * Non-destructive one-click importer for backups exported from Free-GST-Billing-Software
 * (https://github.com/IamRamgarhia/Free-GST-Billing-Software, schema v1.10.x).
 * Pure JVM Kotlin with zero Android framework dependency so unit tests execute instantaneously.
 */
data class FreeGstImportPlan(
    val sourceVersion: String,
    val exportedAt: String,
    val targetFirmName: String,
    val firmsUpdated: Int,
    val partiesAdded: Int,
    val itemsAdded: Int,
    val docsAdded: Int,
    val docsUpdated: Int = 0,
    val paymentsAdded: Int,
    val duplicatesSkipped: Int,
    val nextInvoiceSeq: Int,
    val nextInvoiceNumber: String = "",
    val openingBankBalance: Double = 0.0,
    val openingCashBalance: Double = 0.0,
    val warnings: List<String>,
    val mergedSettings: GstSettings,
    val mergedParties: List<GstParty>,
    val mergedItems: List<GstItem>,
    val mergedDocuments: List<GstDocument>,
    val mergedPayments: List<GstPayment>,
    val touchedFyKeys: Set<String>,
    val sampleDocNumbers: List<String>
) {
    val totalNewRecords: Int get() = partiesAdded + itemsAdded + docsAdded + paymentsAdded
}

object FreeGstBillingImporter {

    private val HTML_BREAK_REGEX = Regex("(?i)<br\\s*/?>|</p>|</div>|</li>")
    private val HTML_TAG_REGEX = Regex("<[^>]+>")
    private val TRAILING_SEQ_REGEX = Regex("(\\d+)\\s*$")
    private val MULTI_SPACE_REGEX = Regex("[ \\t\\x0B\\f\\r]+")
    private val MULTI_NL_REGEX = Regex("\\n{3,}")

    fun isFreeGstBackup(jsonText: String): Boolean {
        val trimmed = jsonText.trim()
        if (!trimmed.startsWith("{")) return false
        return runCatching {
            val root = JSONObject(trimmed)
            if (root.optBoolean("__freegstbill_backup", false)) return@runCatching true
            val hasBills = root.optJSONArray("bills") != null
            val hasCore = root.optJSONObject("profile") != null ||
                root.optJSONArray("profiles") != null ||
                root.optJSONArray("clients") != null ||
                root.optJSONArray("products") != null
            hasBills && hasCore
        }.getOrDefault(false)
    }

    fun cleanText(raw: String?): String {
        if (raw.isNullOrEmpty()) return ""
        return raw
            .replace('\u00A0', ' ')
            .replace('\t', ' ')
            .split('\n')
            .joinToString("\n") { line -> line.replace(MULTI_SPACE_REGEX, " ").trim() }
            .replace(MULTI_NL_REGEX, "\n\n")
            .trim()
    }

    fun stripHtmlPreserveLines(raw: String?): String {
        if (raw.isNullOrEmpty()) return ""
        val withBreaks = raw
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace(HTML_BREAK_REGEX, "\n")
            .replace(HTML_TAG_REGEX, "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
        return cleanText(withBreaks)
    }

    private fun normKey(raw: String?): String =
        cleanText(raw).lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")

    private fun inferStateCode(gstin: String, stateName: String, fallback: String = "27"): String {
        val g = cleanText(gstin).uppercase(Locale.US)
        if (g.length >= 2 && g[0].isDigit() && g[1].isDigit()) return g.take(2)
        val sn = cleanText(stateName).lowercase(Locale.US)
        if (sn.isNotEmpty()) {
            IndianStates.ALL.firstOrNull { it.name.lowercase(Locale.US) == sn }?.let { return it.code }
            IndianStates.ALL.firstOrNull { it.name.lowercase(Locale.US).contains(sn) || sn.contains(it.name.lowercase(Locale.US)) }?.let { return it.code }
        }
        return fallback.trim().padStart(2, '0').ifBlank { "27" }
    }

    private fun mapDocType(raw: String?): GstDocType = when (cleanText(raw).lowercase(Locale.US)) {
        "quotation", "estimate", "quote" -> GstDocType.QUOTATION
        "bill-of-supply", "bill_of_supply", "composition", "bos" -> GstDocType.BILL_OF_SUPPLY
        "credit-note", "credit_note", "cn" -> GstDocType.CREDIT_NOTE
        "delivery-challan", "delivery_challan", "challan", "dc" -> GstDocType.DELIVERY_CHALLAN
        else -> GstDocType.TAX_INVOICE
    }

    private fun mapStatus(raw: String?, paid: Double, total: Double): GstDocStatus = when (cleanText(raw).lowercase(Locale.US)) {
        "paid" -> GstDocStatus.PAID
        "partial", "partially-paid", "partially_paid" -> GstDocStatus.PARTIAL
        "draft" -> GstDocStatus.DRAFT
        "converted" -> GstDocStatus.CONVERTED
        "cancelled", "canceled", "void" -> GstDocStatus.CANCELLED
        else -> when {
            total > 0.0 && paid >= total - 0.5 -> GstDocStatus.PAID
            paid > 0.01 -> GstDocStatus.PARTIAL
            else -> GstDocStatus.SENT
        }
    }

    private fun mapPaymentMode(raw: String?): GstPaymentMode {
        val m = cleanText(raw).lowercase(Locale.US)
        return when {
            m.contains("upi") || m.contains("gpay") || m.contains("phonepe") || m.contains("paytm") -> GstPaymentMode.UPI
            m.contains("cash") -> GstPaymentMode.CASH
            m.contains("cheque") || m.contains("check") -> GstPaymentMode.CHEQUE
            else -> GstPaymentMode.BANK_NEFT
        }
    }

    private fun parseTrailingSeq(docNumber: String): Int {
        val match = TRAILING_SEQ_REGEX.find(docNumber.trim()) ?: return 0
        return match.groupValues.getOrNull(1)?.toIntOrNull() ?: 0
    }

    private fun matchCrewBookFirm(
        srcProfile: JSONObject?,
        firms: List<BusinessProfile>,
        preferredFirmId: String
    ): BusinessProfile? {
        if (firms.isEmpty()) return null
        val srcGstin = cleanText(srcProfile?.optString("gstin")).uppercase(Locale.US)
        if (srcGstin.isNotEmpty()) {
            firms.firstOrNull { it.gstNumber.trim().uppercase(Locale.US) == srcGstin }?.let { return it }
        }
        val srcNameKey = normKey(srcProfile?.optString("businessName"))
        if (srcNameKey.isNotEmpty()) {
            firms.firstOrNull { normKey(it.companyName) == srcNameKey }?.let { return it }
            firms.firstOrNull {
                val fn = normKey(it.companyName)
                fn.isNotEmpty() && (fn.contains(srcNameKey) || srcNameKey.contains(fn))
            }?.let { return it }
        }
        if (preferredFirmId.isNotBlank()) {
            firms.firstOrNull { it.id == preferredFirmId }?.let { return it }
        }
        return firms.first()
    }

    private fun resolveDefaultTerms(root: JSONObject, srcProfile: JSONObject?): String {
        val templates = root.optJSONArray("termsTemplates") ?: JSONArray()
        val meta = root.optJSONObject("meta")
        val bizGstin = cleanText(srcProfile?.optString("gstin")).uppercase(Locale.US)
        val bizNameKey = cleanText(srcProfile?.optString("businessName")).lowercase(Locale.US)
        val preferredTplId = meta?.optString("defaultTermsId@@$bizGstin")?.takeIf { it.isNotBlank() }
            ?: meta?.optString("defaultTermsId@@NAME:$bizNameKey")?.takeIf { it.isNotBlank() }
            ?: "default"

        for (i in 0 until templates.length()) {
            val tpl = templates.optJSONObject(i) ?: continue
            if (tpl.optString("id") == preferredTplId) {
                val stripped = stripHtmlPreserveLines(tpl.optString("content"))
                if (stripped.isNotBlank()) return stripped
            }
        }
        for (i in 0 until templates.length()) {
            val tpl = templates.optJSONObject(i) ?: continue
            val stripped = stripHtmlPreserveLines(tpl.optString("content"))
            if (stripped.isNotBlank()) return stripped
        }
        return ""
    }

    fun previewAndMap(
        jsonText: String,
        existing: GstBillingSnapshot,
        firms: List<BusinessProfile>,
        preferredFirmId: String = ""
    ): FreeGstImportPlan {
        val root = JSONObject(jsonText)
        require(isFreeGstBackup(jsonText)) {
            "This file is not a valid Free-GST-Billing-Software JSON backup."
        }

        val now = System.currentTimeMillis()
        val warnings = mutableListOf<String>()
        val sourceVersion = cleanText(root.optString("version")).ifBlank { "unknown" }
        val exportedAt = cleanText(root.optString("exportedAt"))
        val meta = root.optJSONObject("meta")

        // 1. Resolve Firm Profiles & Settings
        val settingsByFirm = existing.settings.byFirm.toMutableMap()
        val srcProfiles = mutableListOf<JSONObject>()
        root.optJSONArray("profiles")?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { srcProfiles.add(it) }
        }
        root.optJSONObject("profile")?.let { p ->
            if (srcProfiles.isEmpty()) srcProfiles.add(p)
        }
        val primarySrcProfile = srcProfiles.firstOrNull()
        val primaryFirm = matchCrewBookFirm(primarySrcProfile, firms, preferredFirmId)
        val defaultTerms = resolveDefaultTerms(root, primarySrcProfile)
        var firmsUpdated = 0

        val invNumSettings = meta?.optJSONObject("invoiceNumberSettings")
        val invFormatMode = cleanText(invNumSettings?.optString("format")).ifBlank { "branded" }
        val invBrandPrefix = cleanText(invNumSettings?.optString("brandPrefix"))
        val invSep = cleanText(invNumSettings?.optString("separator")).let { if (it == "-") "-" else "/" }
        val invShowFy = invNumSettings?.optBoolean("showFinYear", true) ?: true
        val invStartNumber = invNumSettings?.optInt("startNumber", 1)?.coerceAtLeast(1) ?: 1
        val invPadDigits = invNumSettings?.optInt("padDigits", 4)?.coerceIn(1, 6) ?: 4

        val localStorageObj = root.optJSONObject("localStorage")
        val rawPrintSettings = localStorageObj?.optString("gst_printSettings").orEmpty()
        val parsedPrint = runCatching { if (rawPrintSettings.isNotBlank()) JSONObject(rawPrintSettings) else null }.getOrNull()
        val importedDateFormat = cleanText(parsedPrint?.optString("dateFormat")).ifBlank { "dd-mon-yyyy" }
        val importedTemplate = cleanText(parsedPrint?.optString("pdfTemplate")).ifBlank { "minimalist" }
        val importedShowUpi = parsedPrint?.optBoolean("showUPI", false) ?: false

        // Extract opening Bank / Cash balances from transfers[] (kind == "opening")
        var importedOpeningBank = 0.0
        var importedOpeningCash = 0.0
        var importedOpeningDate = ""
        root.optJSONArray("transfers")?.let { transfers ->
            for (ti in 0 until transfers.length()) {
                val tr = transfers.optJSONObject(ti) ?: continue
                if (!cleanText(tr.optString("kind")).equals("opening", ignoreCase = true)) continue
                val amt = tr.optDouble("amount", 0.0).takeIf { it.isFinite() } ?: 0.0
                val dest = cleanText(tr.optString("to")).lowercase(Locale.US)
                val dt = cleanText(tr.optString("date")).take(10)
                if (dt.isNotBlank() && importedOpeningDate.isBlank()) importedOpeningDate = dt
                if (dest == "cash") importedOpeningCash += amt
                else importedOpeningBank += amt
            }
        }
        importedOpeningBank = GstTaxEngine.round2(importedOpeningBank)
        importedOpeningCash = GstTaxEngine.round2(importedOpeningCash)

        for (sp in srcProfiles) {
            val target = matchCrewBookFirm(sp, firms, preferredFirmId)
            val targetId = target?.id ?: preferredFirmId.ifBlank { DefaultFirms.UTILITY_ID }
            val currentFs = settingsByFirm[targetId] ?: existing.settings.forFirm(targetId, target?.gstNumber.orEmpty())
            val gstin = cleanText(sp.optString("gstin")).uppercase(Locale.US)
            val stCode = inferStateCode(gstin, sp.optString("state"), currentFs.stateCode)
            val bankName = cleanText(sp.optString("bankName")).ifBlank { currentFs.bankName }
            val bankAc = cleanText(sp.optString("accountNumber")).ifBlank { currentFs.bankAccountNumber }
            val bankIfsc = cleanText(sp.optString("ifsc")).uppercase(Locale.US).ifBlank { currentFs.bankIfsc }
            val upiId = cleanText(sp.optString("upiId")).ifBlank { currentFs.upiId }
            val terms = defaultTerms.ifBlank { currentFs.terms }

            settingsByFirm[targetId] = currentFs.copy(
                firmId = targetId,
                stateCode = stCode,
                brandPrefix = invBrandPrefix,
                separator = invSep,
                showFinYear = invShowFy,
                numberFormatMode = invFormatMode,
                padDigits = invPadDigits,
                startNumber = invStartNumber,
                dateFormat = importedDateFormat,
                pdfTemplate = importedTemplate,
                showUpi = importedShowUpi,
                showHsnSummary = false,
                openingBankBalance = if (importedOpeningBank > 0.0 || currentFs.openingBankBalance == 0.0) importedOpeningBank else currentFs.openingBankBalance,
                openingCashBalance = if (importedOpeningCash > 0.0 || currentFs.openingCashBalance == 0.0) importedOpeningCash else currentFs.openingCashBalance,
                openingBalanceDate = importedOpeningDate.ifBlank { currentFs.openingBalanceDate },
                bankName = bankName,
                bankAccountNumber = bankAc,
                bankIfsc = bankIfsc,
                upiId = upiId,
                terms = terms
            )
            firmsUpdated++
        }

        // 2. Merge Parties (clients -> CUSTOMER, suppliers -> VENDOR)
        val mergedParties = existing.parties.toMutableList()
        val partyByKey = mutableMapOf<String, GstParty>()
        val partyByGstin = mutableMapOf<String, GstParty>()
        mergedParties.forEach { p ->
            partyByKey["${p.type.name}|${normKey(p.name)}"] = p
            if (p.gstin.isNotBlank()) partyByGstin["${p.type.name}|${p.gstin.trim().uppercase(Locale.US)}"] = p
        }
        var partiesAdded = 0
        var duplicatesSkipped = 0

        fun ingestPartyArray(arr: JSONArray?, partyType: GstPartyType) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = cleanText(obj.optString("name"))
                if (name.isEmpty()) continue
                val gstin = cleanText(obj.optString("gstin")).uppercase(Locale.US)
                val gKey = if (gstin.isNotEmpty()) "${partyType.name}|$gstin" else ""
                val nKey = "${partyType.name}|${normKey(name)}"
                if ((gKey.isNotEmpty() && partyByGstin.containsKey(gKey)) || partyByKey.containsKey(nKey)) {
                    duplicatesSkipped++
                    continue
                }
                val addressParts = listOf(
                    cleanText(obj.optString("address")),
                    cleanText(obj.optString("city")),
                    cleanText(obj.optString("pin")).let { if (it.isNotEmpty()) "- $it" else "" }
                ).filter { it.isNotEmpty() }
                val creditDays = cleanText(obj.optString("creditDays")).toIntOrNull() ?: 30
                val openingBal = obj.optString("openingBalance").toDoubleOrNull() ?: 0.0
                val openingIsDr = cleanText(obj.optString("openingBalanceType")).lowercase(Locale.US) != "cr"
                val created = GstParty(
                    id = cleanText(obj.optString("id")).ifBlank { "pty_${UUID.randomUUID().toString().take(8)}" },
                    type = partyType,
                    name = name,
                    gstin = gstin,
                    stateCode = inferStateCode(gstin, obj.optString("state"), "27"),
                    phone = cleanText(obj.optString("phone")),
                    email = cleanText(obj.optString("email")),
                    address = addressParts.joinToString(", ").replace(", - ", " - "),
                    creditDays = creditDays.coerceIn(0, 365),
                    openingBalance = GstTaxEngine.round2(openingBal.coerceAtLeast(0.0)),
                    openingIsDebit = openingIsDr,
                    notes = if (obj.optBoolean("isSEZ", false)) "SEZ" else "",
                    updatedAtMs = now
                )
                mergedParties.add(created)
                partyByKey[nKey] = created
                if (gKey.isNotEmpty()) partyByGstin[gKey] = created
                partiesAdded++
            }
        }
        ingestPartyArray(root.optJSONArray("clients"), GstPartyType.CUSTOMER)
        ingestPartyArray(root.optJSONArray("suppliers"), GstPartyType.VENDOR)

        // 3. Merge Items / Services (products[])
        val mergedItems = existing.items.toMutableList()
        val itemByKey = mutableMapOf<String, GstItem>()
        val itemBySourceId = mutableMapOf<String, GstItem>()
        mergedItems.forEach { it ->
            itemByKey[normKey(it.name)] = it
            itemBySourceId[it.id] = it
        }
        var itemsAdded = 0
        root.optJSONArray("products")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = cleanText(obj.optString("name"))
                if (name.isEmpty()) continue
                val nKey = normKey(name)
                val existingItem = itemByKey[nKey]
                if (existingItem != null) {
                    val srcId = cleanText(obj.optString("id"))
                    if (srcId.isNotEmpty()) itemBySourceId[srcId] = existingItem
                    duplicatesSkipped++
                    continue
                }
                val isService = cleanText(obj.optString("kind")).equals("service", ignoreCase = true)
                val sale = obj.optDouble("sellingPrice", Double.NaN).takeIf { it.isFinite() && it > 0.0 }
                    ?: obj.optDouble("rate", 0.0).takeIf { it.isFinite() } ?: 0.0
                val purchase = obj.optDouble("purchasePrice", 0.0).takeIf { it.isFinite() } ?: 0.0
                val taxPct = obj.optDouble("taxPercent", 0.0).takeIf { it.isFinite() } ?: 0.0
                val hsn = cleanText(obj.optString("hsn")).ifBlank { if (isService) "9985" else "" }
                val rawUnit = cleanText(obj.optString("unit"))
                val unit = if (rawUnit.isEmpty() || rawUnit.equals("NA", ignoreCase = true)) {
                    if (isService) "Service" else "Nos"
                } else rawUnit
                val srcId = cleanText(obj.optString("id")).ifBlank { "itm_${UUID.randomUUID().toString().take(8)}" }
                val stock = obj.optDouble("stock", obj.optDouble("openingStock", 0.0)).takeIf { it.isFinite() } ?: 0.0
                val created = GstItem(
                    id = srcId,
                    type = if (isService) GstItemType.SERVICE else GstItemType.GOODS,
                    name = name,
                    hsnSac = hsn,
                    unit = unit,
                    salePrice = GstTaxEngine.round2(sale.coerceAtLeast(0.0)),
                    purchasePrice = GstTaxEngine.round2(purchase.coerceAtLeast(0.0)),
                    gstRate = taxPct.coerceIn(0.0, 28.0),
                    openingStock = if (isService) 0.0 else GstTaxEngine.round2(stock),
                    currentStock = if (isService) 0.0 else GstTaxEngine.round2(stock),
                    description = stripHtmlPreserveLines(obj.optString("description")),
                    updatedAtMs = now
                )
                mergedItems.add(created)
                itemByKey[nKey] = created
                itemBySourceId[srcId] = created
                itemsAdded++
            }
        }

        // 4. Merge Documents (bills[])
        val mergedDocs = existing.documents.toMutableList()
        val existingDocIndexByKey = mutableMapOf<String, Int>()
        mergedDocs.forEachIndexed { idx, d -> existingDocIndexByKey["${d.firmId}|${normKey(d.docNumber)}"] = idx }
        val docByNumber = mergedDocs.associateBy { normKey(it.docNumber) }.toMutableMap()
        val touchedFyKeys = mutableSetOf<String>()
        val sampleDocNumbers = mutableListOf<String>()
        val maxSeqByFirmFy = mutableMapOf<String, MutableMap<String, MutableMap<String, Int>>>()
        var docsAdded = 0
        var docsUpdated = 0

        val mergedPayments = existing.payments.toMutableList()
        val existingPayKeys = mergedPayments.map { "${it.id}|${normKey(it.docNumber)}|${GstTaxEngine.round2(it.amount)}|${it.paymentDate}" }.toMutableSet()
        val existingPayIds = mergedPayments.map { it.id }.toMutableSet()
        var paymentsAdded = 0

        root.optJSONArray("bills")?.let { bills ->
            for (i in 0 until bills.length()) {
                val bill = bills.optJSONObject(i) ?: continue
                val data = bill.optJSONObject("data") ?: JSONObject()
                val billProfile = data.optJSONObject("profile") ?: primarySrcProfile
                val targetFirm = matchCrewBookFirm(billProfile, firms, preferredFirmId) ?: primaryFirm
                val targetFirmId = targetFirm?.id ?: preferredFirmId.ifBlank { DefaultFirms.UTILITY_ID }
                val targetFirmName = targetFirm?.companyName
                    ?: cleanText(billProfile?.optString("businessName")).ifBlank { "Primary Firm" }
                val targetFirmGstin = cleanText(billProfile?.optString("gstin")).uppercase(Locale.US)
                    .ifBlank { targetFirm?.gstNumber.orEmpty() }
                val firmStateCode = inferStateCode(targetFirmGstin, billProfile?.optString("state").orEmpty(), "27")

                val details = data.optJSONObject("details") ?: JSONObject()
                val docNumber = cleanText(bill.optString("invoiceNumber"))
                    .ifBlank { cleanText(details.optString("invoiceNumber")) }
                    .ifBlank { cleanText(bill.optString("id")) }
                val dedupeKey = "$targetFirmId|${normKey(docNumber)}"
                val existingDocIdx = if (docNumber.isNotEmpty()) existingDocIndexByKey[dedupeKey] else null
                val existingMatch = existingDocIdx?.let { mergedDocs[it] }
                val canEnrichExisting = existingMatch != null && (
                    existingMatch.id.startsWith("fgst_") &&
                        (existingMatch.workDetails.isBlank() ||
                            existingMatch.customTerms.isBlank() ||
                            existingMatch.lines.any { it.description.isBlank() })
                    )
                if (existingMatch != null && !canEnrichExisting) {
                    duplicatesSkipped++
                    continue
                }

                val issueDate = cleanText(bill.optString("invoiceDate"))
                    .ifBlank { cleanText(details.optString("invoiceDate")) }
                    .take(10)
                    .ifBlank { exportedAt.take(10) }
                val dueDate = cleanText(details.optString("dueDate")).take(10)
                val fyKey = GstTaxEngine.financialYearKey(issueDate)
                val docType = mapDocType(bill.optString("invoiceType").ifBlank { data.optString("invoiceType") })

                val clientObj = data.optJSONObject("client") ?: JSONObject()
                val partyName = cleanText(clientObj.optString("name"))
                    .ifBlank { cleanText(bill.optString("clientName")) }
                val partyGstin = cleanText(clientObj.optString("gstin")).uppercase(Locale.US)
                val matchedParty = (if (partyGstin.isNotEmpty()) partyByGstin["${GstPartyType.CUSTOMER.name}|$partyGstin"] else null)
                    ?: partyByKey["${GstPartyType.CUSTOMER.name}|${normKey(partyName)}"]
                val partyAddressParts = listOf(
                    cleanText(clientObj.optString("address")),
                    cleanText(clientObj.optString("city")),
                    cleanText(clientObj.optString("pin")).let { if (it.isNotEmpty()) "- $it" else "" }
                ).filter { it.isNotEmpty() }
                val posCode = inferStateCode(
                    partyGstin,
                    cleanText(details.optString("placeOfSupply")).ifBlank { cleanText(clientObj.optString("state")) },
                    firmStateCode
                )

                val lineItems = mutableListOf<GstLineItem>()
                data.optJSONArray("items")?.let { arr ->
                    for (li in 0 until arr.length()) {
                        val lObj = arr.optJSONObject(li) ?: continue
                        val itemName = cleanText(lObj.optString("name"))
                        if (itemName.isEmpty()) continue
                        val prodId = cleanText(lObj.optString("productId"))
                        val matchedItem = itemBySourceId[prodId] ?: itemByKey[normKey(itemName)]
                        val desc = stripHtmlPreserveLines(lObj.optString("description"))
                        val rawUnit = cleanText(lObj.optString("unit"))
                        val cleanUnit = if (rawUnit.equals("NA", ignoreCase = true)) "" else rawUnit
                        lineItems.add(
                            GstLineItem(
                                itemId = matchedItem?.id ?: prodId,
                                name = itemName,
                                description = desc,
                                itemType = matchedItem?.type ?: GstItemType.SERVICE,
                                hsnSac = cleanText(lObj.optString("hsn")).ifBlank { matchedItem?.hsnSac.orEmpty() },
                                quantity = lObj.optDouble("quantity", 1.0).takeIf { it.isFinite() && it >= 0.0 } ?: 1.0,
                                unit = cleanUnit,
                                rate = lObj.optDouble("rate", 0.0).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                                discountPct = lObj.optDouble("discount", 0.0).takeIf { it.isFinite() } ?: 0.0,
                                gstRate = lObj.optDouble("taxPercent", 0.0).takeIf { it.isFinite() } ?: 0.0
                            )
                        )
                    }
                }
                if (lineItems.isEmpty()) {
                    warnings.add("Skipped $docNumber (no line items).")
                    continue
                }

                val workDetails = cleanText(details.optString("workDetails"))
                val customNotes = stripHtmlPreserveLines(data.optString("customNotes"))
                val customTerms = stripHtmlPreserveLines(data.optString("customTerms"))
                val internalNote = stripHtmlPreserveLines(data.optString("internalNote"))

                val importedPaid = GstTaxEngine.round2(bill.optDouble("paidAmount", 0.0).coerceAtLeast(0.0))
                val paidAmount = if (existingMatch != null) maxOf(existingMatch.paidAmount, importedPaid) else importedPaid
                val isTaxIncl = data.optBoolean("taxInclusive", false)
                val baseDoc = GstDocument(
                    id = existingMatch?.id ?: "fgst_${normKey(docNumber).ifBlank { UUID.randomUUID().toString().take(8) }}",
                    docType = docType,
                    docNumber = docNumber,
                    fyKey = fyKey,
                    firmId = targetFirmId,
                    firmName = targetFirmName,
                    firmGstin = targetFirmGstin,
                    firmStateCode = firmStateCode,
                    partyId = matchedParty?.id.orEmpty().ifBlank { existingMatch?.partyId.orEmpty() },
                    partyName = matchedParty?.name ?: partyName,
                    partyGstin = partyGstin,
                    partyPhone = cleanText(clientObj.optString("phone")).ifBlank { matchedParty?.phone.orEmpty() },
                    partyAddress = partyAddressParts.joinToString(", ").replace(", - ", " - ").ifBlank { matchedParty?.address.orEmpty() },
                    placeOfSupplyCode = posCode,
                    issueDate = issueDate,
                    dueDate = dueDate,
                    linkedDocNumber = cleanText(details.optString("originalInvoiceRef")),
                    isTaxInclusive = isTaxIncl,
                    lines = lineItems,
                    paidAmount = paidAmount,
                    workDetails = workDetails,
                    notes = customNotes,
                    customTerms = customTerms,
                    internalNote = internalNote,
                    updatedAtMs = now
                )
                val computed = GstTaxEngine.computeDocumentTotals(baseDoc)
                val status = if (existingMatch != null && existingMatch.paidAmount > 0.01) {
                    GstTaxEngine.resolveStatus(computed, exportedAt.take(10))
                } else {
                    mapStatus(bill.optString("status"), paidAmount, computed.grandTotal)
                }
                val finalDoc = computed.copy(status = status)
                if (existingDocIdx != null && existingMatch != null) {
                    val didChange = existingMatch.workDetails != finalDoc.workDetails ||
                        existingMatch.notes != finalDoc.notes ||
                        existingMatch.customTerms != finalDoc.customTerms ||
                        existingMatch.internalNote != finalDoc.internalNote ||
                        existingMatch.lines.size != finalDoc.lines.size ||
                        existingMatch.lines.indices.any { i ->
                            existingMatch.lines[i].description != finalDoc.lines[i].description ||
                                existingMatch.lines[i].unit != finalDoc.lines[i].unit
                        }
                    if (didChange) {
                        mergedDocs[existingDocIdx] = finalDoc
                        docsUpdated++
                        touchedFyKeys.add(fyKey)
                    } else {
                        duplicatesSkipped++
                    }
                } else {
                    mergedDocs.add(finalDoc)
                    existingDocIndexByKey[dedupeKey] = mergedDocs.lastIndex
                    docsAdded++
                    touchedFyKeys.add(fyKey)
                }
                docByNumber[normKey(docNumber)] = if (existingDocIdx != null) mergedDocs[existingDocIdx] else finalDoc
                if (sampleDocNumbers.size < 5) sampleDocNumbers.add(docNumber)

                // Track max invoice number sequence per firm/FY/docType
                val seq = parseTrailingSeq(docNumber)
                if (seq > 0) {
                    val fyMap = maxSeqByFirmFy.getOrPut(targetFirmId) { mutableMapOf() }
                    val dtMap = fyMap.getOrPut(fyKey) { mutableMapOf() }
                    dtMap[docType.name] = maxOf(dtMap[docType.name] ?: 0, seq)
                }

                // Inline bill payments[]
                bill.optJSONArray("payments")?.let { pays ->
                    for (pi in 0 until pays.length()) {
                        val pObj = pays.optJSONObject(pi) ?: continue
                        val amt = GstTaxEngine.round2(pObj.optDouble("amount", 0.0))
                        if (amt <= 0.0) continue
                        val pDate = cleanText(pObj.optString("date")).take(10).ifBlank { issueDate }
                        val pId = cleanText(pObj.optString("id")).ifBlank { "fpay_${normKey(docNumber)}_$pi" }
                        val pKey = "$pId|${normKey(docNumber)}|$amt|$pDate"
                        if (pId in existingPayIds || pKey in existingPayKeys) continue
                        mergedPayments.add(
                            GstPayment(
                                id = pId,
                                partyId = finalDoc.partyId,
                                partyName = finalDoc.partyName,
                                docId = finalDoc.id,
                                docNumber = finalDoc.docNumber,
                                firmId = targetFirmId,
                                direction = GstPaymentDirection.RECEIPT_IN,
                                amount = amt,
                                mode = mapPaymentMode(pObj.optString("mode").ifBlank { pObj.optString("method") }),
                                referenceNo = cleanText(pObj.optString("reference").ifBlank { pObj.optString("ref") }),
                                paymentDate = pDate,
                                note = cleanText(pObj.optString("note")),
                                updatedAtMs = now
                            )
                        )
                        existingPayIds.add(pId)
                        existingPayKeys.add(pKey)
                        paymentsAdded++
                    }
                }
            }
        }

        // 5. Top-level receipts[]
        root.optJSONArray("receipts")?.let { receipts ->
            for (i in 0 until receipts.length()) {
                val r = receipts.optJSONObject(i) ?: continue
                val amt = GstTaxEngine.round2(r.optDouble("amount", 0.0))
                if (amt <= 0.0) continue
                val rId = cleanText(r.optString("id")).ifBlank { "frcp_${UUID.randomUUID().toString().take(8)}" }
                if (rId in existingPayIds) {
                    duplicatesSkipped++
                    continue
                }
                val refDocNo = cleanText(r.optString("invoiceNumber").ifBlank { r.optString("billId") })
                val linkedDoc = if (refDocNo.isNotEmpty()) docByNumber[normKey(refDocNo)] else null
                val pName = cleanText(r.optString("clientName").ifBlank { r.optString("partyName") })
                    .ifBlank { linkedDoc?.partyName.orEmpty() }
                val matchedParty = partyByKey["${GstPartyType.CUSTOMER.name}|${normKey(pName)}"]
                val rDate = cleanText(r.optString("date")).take(10).ifBlank { exportedAt.take(10) }
                mergedPayments.add(
                    GstPayment(
                        id = rId,
                        partyId = linkedDoc?.partyId ?: matchedParty?.id.orEmpty(),
                        partyName = pName,
                        docId = linkedDoc?.id.orEmpty(),
                        docNumber = refDocNo,
                        firmId = linkedDoc?.firmId ?: primaryFirm?.id ?: DefaultFirms.UTILITY_ID,
                        direction = GstPaymentDirection.RECEIPT_IN,
                        amount = amt,
                        mode = mapPaymentMode(r.optString("mode").ifBlank { r.optString("method") }),
                        referenceNo = cleanText(r.optString("receiptNumber").ifBlank { r.optString("reference") }),
                        paymentDate = rDate,
                        note = stripHtmlPreserveLines(r.optString("note").ifBlank { r.optString("notes") }),
                        updatedAtMs = now
                    )
                )
                existingPayIds.add(rId)
                paymentsAdded++
            }
        }

        // 6. Advance invoice counters using meta.counter_INV and max parsed bill suffix
        val primaryFirmId = primaryFirm?.id ?: preferredFirmId.ifBlank { DefaultFirms.UTILITY_ID }
        val metaInvCounter = meta?.optInt("counter_INV", 0) ?: 0
        val currentFy = GstTaxEngine.financialYearKey(
            exportedAt.take(10).ifBlank {
                mergedDocs.maxByOrNull { it.issueDate }?.issueDate ?: "2026-12-14"
            }
        )
        var highestInvSeq = 0
        val targetFirmIds = (maxSeqByFirmFy.keys + primaryFirmId).toSet()
        for (fid in targetFirmIds) {
            val fs = settingsByFirm[fid] ?: existing.settings.forFirm(fid)
            val counters = fs.countersByFy.mapValues { it.value.toMutableMap() }.toMutableMap()
            val firmFySeqs = maxSeqByFirmFy[fid].orEmpty()
            firmFySeqs.forEach { (fy, dtMap) ->
                val targetMap = counters.getOrPut(fy) { mutableMapOf() }
                dtMap.forEach { (dtName, seq) ->
                    val next = maxOf(targetMap[dtName] ?: 0, seq)
                    targetMap[dtName] = next
                    if (dtName == GstDocType.TAX_INVOICE.name && next > highestInvSeq) highestInvSeq = next
                }
            }
            if (fid == primaryFirmId && metaInvCounter > 0) {
                val fyForMeta = firmFySeqs.keys.maxOrNull() ?: currentFy
                val targetMap = counters.getOrPut(fyForMeta) { mutableMapOf() }
                val next = maxOf(targetMap[GstDocType.TAX_INVOICE.name] ?: 0, metaInvCounter)
                targetMap[GstDocType.TAX_INVOICE.name] = next
                if (next > highestInvSeq) highestInvSeq = next
            }
            settingsByFirm[fid] = fs.copy(firmId = fid, countersByFy = counters)
        }

        // Report skipped unsupported modules honestly (no silent fake imports)
        val expensesCount = root.optJSONArray("expenses")?.length() ?: 0
        val purchasesCount = root.optJSONArray("purchases")?.length() ?: 0
        if (expensesCount > 0) warnings.add("$expensesCount expense entry(ies) skipped (not in CrewBook GST schema).")
        if (purchasesCount > 0) warnings.add("$purchasesCount purchase entry(ies) skipped (not in CrewBook GST schema).")

        val primarySettings = settingsByFirm[primaryFirmId] ?: existing.settings.forFirm(primaryFirmId)
        val previewFy = maxSeqByFirmFy[primaryFirmId]?.keys?.maxOrNull() ?: currentFy
        val nextInvNumber = GstTaxEngine.peekNextDocNumber(primarySettings, GstDocType.TAX_INVOICE, previewFy)

        return FreeGstImportPlan(
            sourceVersion = sourceVersion,
            exportedAt = exportedAt,
            targetFirmName = primaryFirm?.companyName
                ?: cleanText(primarySrcProfile?.optString("businessName")).ifBlank { "Primary Firm" },
            firmsUpdated = firmsUpdated,
            partiesAdded = partiesAdded,
            itemsAdded = itemsAdded,
            docsAdded = docsAdded,
            docsUpdated = docsUpdated,
            paymentsAdded = paymentsAdded,
            duplicatesSkipped = duplicatesSkipped,
            nextInvoiceSeq = highestInvSeq + 1,
            nextInvoiceNumber = nextInvNumber,
            openingBankBalance = importedOpeningBank,
            openingCashBalance = importedOpeningCash,
            warnings = warnings,
            mergedSettings = existing.settings.copy(byFirm = settingsByFirm, updatedAtMs = now),
            mergedParties = mergedParties,
            mergedItems = mergedItems,
            mergedDocuments = mergedDocs,
            mergedPayments = mergedPayments,
            touchedFyKeys = touchedFyKeys,
            sampleDocNumbers = sampleDocNumbers
        )
    }
}
