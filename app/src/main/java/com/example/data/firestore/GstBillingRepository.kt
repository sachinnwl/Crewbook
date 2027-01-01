package com.example.data.firestore

import android.content.Context
import com.example.R
import com.example.data.model.BusinessProfile
import com.example.data.model.GstBillingSnapshot
import com.example.data.model.GstDocStatus
import com.example.data.model.GstDocType
import com.example.data.model.GstDocument
import com.example.data.model.GstFirmSettings
import com.example.data.model.GstItem
import com.example.data.model.GstParty
import com.example.data.model.GstPayment
import com.example.data.model.GstPaymentDirection
import com.example.data.model.GstSettings
import com.example.data.model.GstStockMoveType
import com.example.data.model.GstStockMovement
import com.example.data.model.PayrollFormatters
import com.example.util.FreeGstImportPlan
import com.example.util.GstTaxEngine
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.util.UUID

/**
 * Cloud-synced GST Billing repository backed by hidden FY-sharded documents inside
 * `users/{userId}/profile/` (`cb_gst_*`) — reusing the exact live-sync pattern of
 * `cb_skill_registry` so Android ↔ Desktop sync works instantaneously with zero
 * `firestore.rules` deployment risk and zero leakage into visible Firm lists.
 */
class GstBillingRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireMatchingUid(expectedUid: String): String {
        val currentUid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to save billing records.")
        check(currentUid == expectedUid) { "Active account changed; please try again." }
        return currentUid
    }

    private fun profileCol(userId: String) =
        db.collection("users").document(userId).collection("profile")

    fun observeSnapshot(userId: String): Flow<GstBillingSnapshot> =
        profileCol(userId).snapshots()
            .map { snapshot ->
                val gstDocs = snapshot.documents.filter { GstTaxEngine.isGstInternalDocId(it.id) }
                var settings = GstSettings()
                var parties = emptyList<GstParty>()
                var items = emptyList<GstItem>()
                var payments = emptyList<GstPayment>()
                var stockLog = emptyList<GstStockMovement>()
                val docs = mutableListOf<GstDocument>()
                var maxShardBytes = 0
                var totalBytes = 0
                val today = PayrollFormatters.todayIso()

                gstDocs.forEach { d ->
                    val raw = d.getString("defaultSlipFooter").orEmpty()
                    val sizeBytes = raw.toByteArray(Charsets.UTF_8).size
                    totalBytes += sizeBytes
                    if (sizeBytes > maxShardBytes) maxShardBytes = sizeBytes
                    when {
                        d.id == GstTaxEngine.DOC_ID_SETTINGS -> settings = GstTaxEngine.parseSettings(raw)
                        d.id == GstTaxEngine.DOC_ID_PARTIES -> parties = GstTaxEngine.parseParties(raw)
                        d.id == GstTaxEngine.DOC_ID_ITEMS -> items = GstTaxEngine.parseItems(raw)
                        d.id == GstTaxEngine.DOC_ID_PAYMENTS -> payments = GstTaxEngine.parsePayments(raw)
                        d.id == GstTaxEngine.DOC_ID_STOCK_LOG -> stockLog = GstTaxEngine.parseStockLog(raw)
                        d.id.startsWith(GstTaxEngine.DOC_PREFIX_DOCS) -> docs.addAll(GstTaxEngine.parseDocuments(raw))
                    }
                }

                val resolvedDocs = docs
                    .map { it.copy(status = GstTaxEngine.resolveStatus(it, today)) }
                    .sortedWith(compareByDescending<GstDocument> { it.issueDate }.thenByDescending { it.updatedAtMs })

                GstBillingSnapshot(
                    settings = settings,
                    parties = parties.sortedBy { it.name.lowercase() },
                    items = items.sortedBy { it.name.lowercase() },
                    documents = resolvedDocs,
                    payments = payments.sortedWith(compareByDescending<GstPayment> { it.paymentDate }.thenByDescending { it.updatedAtMs }),
                    stockMovements = stockLog.sortedByDescending { it.timestampMs },
                    maxShardBytes = maxShardBytes,
                    totalCloudBytes = totalBytes,
                    isLoaded = true
                )
            }
            .catch { emit(GstBillingSnapshot(isLoaded = true)) }

    private suspend fun readRaw(userId: String, docId: String): String {
        val snap = profileCol(userId).document(docId).get().await()
        return if (snap.exists()) snap.getString("defaultSlipFooter").orEmpty() else ""
    }

    private suspend fun writeShard(userId: String, docId: String, label: String, shortCode: String, json: String) {
        val byteLen = json.toByteArray(Charsets.UTF_8).size
        require(byteLen < MAX_SHARD_BYTES) {
            "GST cloud shard $docId is too large (${byteLen / 1024} KB). Please export a backup and archive older entries."
        }
        val docRef = profileCol(userId).document(docId)
        val exists = docRef.get().await().exists()
        if (exists) {
            docRef.update(
                mapOf(
                    "companyName" to label,
                    "shortCode" to shortCode,
                    "sitesCsv" to "",
                    "defaultSlipFooter" to json,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            docRef.set(
                mapOf(
                    "userId" to userId,
                    "companyName" to label,
                    "shortCode" to shortCode,
                    "ownerName" to "",
                    "phone" to "",
                    "email" to "",
                    "address" to "",
                    "gstNumber" to "",
                    "panNumber" to "",
                    "sitesCsv" to "",
                    "defaultSlipFooter" to json,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun saveFirmSettings(userId: String, firmId: String, firmSettings: GstFirmSettings): Result<Unit> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        val current = GstTaxEngine.parseSettings(readRaw(uid, GstTaxEngine.DOC_ID_SETTINGS))
        val map = current.byFirm.toMutableMap()
        map[firmId] = firmSettings.copy(firmId = firmId)
        val next = current.copy(byFirm = map, updatedAtMs = System.currentTimeMillis())
        writeShard(uid, GstTaxEngine.DOC_ID_SETTINGS, "GST Settings", "GST", GstTaxEngine.serializeSettings(next))
    }

    suspend fun saveParty(userId: String, party: GstParty): Result<GstParty> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        val cleanName = party.name.trim()
        require(cleanName.isNotEmpty()) { "Party name is required." }
        val current = GstTaxEngine.parseParties(readRaw(uid, GstTaxEngine.DOC_ID_PARTIES)).toMutableList()
        val id = party.id.ifBlank { "pty_${UUID.randomUUID().toString().take(8)}" }
        val stateCode = GstTaxEngine.inferStateCodeFromGstin(party.gstin, party.stateCode)
        val saved = party.copy(
            id = id,
            name = cleanName,
            gstin = party.gstin.trim().uppercase(),
            stateCode = stateCode,
            updatedAtMs = System.currentTimeMillis()
        )
        val idx = current.indexOfFirst { it.id == id }
        if (idx >= 0) current[idx] = saved else current.add(saved)
        writeShard(uid, GstTaxEngine.DOC_ID_PARTIES, "GST Parties", "PTY", GstTaxEngine.serializeParties(current))
        saved
    }

    suspend fun deleteParty(userId: String, partyId: String): Result<Unit> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        val next = GstTaxEngine.parseParties(readRaw(uid, GstTaxEngine.DOC_ID_PARTIES)).filterNot { it.id == partyId }
        writeShard(uid, GstTaxEngine.DOC_ID_PARTIES, "GST Parties", "PTY", GstTaxEngine.serializeParties(next))
    }

    suspend fun saveItem(userId: String, item: GstItem): Result<GstItem> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        val cleanName = item.name.trim()
        require(cleanName.isNotEmpty()) { "Item / Service name is required." }
        val current = GstTaxEngine.parseItems(readRaw(uid, GstTaxEngine.DOC_ID_ITEMS)).toMutableList()
        val id = item.id.ifBlank { "itm_${UUID.randomUUID().toString().take(8)}" }
        val isNew = current.none { it.id == id }
        val saved = item.copy(
            id = id,
            name = cleanName,
            hsnSac = item.hsnSac.trim(),
            currentStock = if (isNew) item.openingStock else item.currentStock,
            updatedAtMs = System.currentTimeMillis()
        )
        val idx = current.indexOfFirst { it.id == id }
        if (idx >= 0) current[idx] = saved else current.add(saved)
        writeShard(uid, GstTaxEngine.DOC_ID_ITEMS, "GST Items", "ITM", GstTaxEngine.serializeItems(current))
        saved
    }

    suspend fun deleteItem(userId: String, itemId: String): Result<Unit> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        val next = GstTaxEngine.parseItems(readRaw(uid, GstTaxEngine.DOC_ID_ITEMS)).filterNot { it.id == itemId }
        writeShard(uid, GstTaxEngine.DOC_ID_ITEMS, "GST Items", "ITM", GstTaxEngine.serializeItems(next))
    }

    suspend fun adjustStock(
        userId: String,
        itemId: String,
        qtyDelta: Double,
        moveType: GstStockMoveType,
        note: String
    ): Result<Unit> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        require(kotlin.math.abs(qtyDelta) > 0.0001) { "Enter a non-zero quantity." }
        val items = GstTaxEngine.parseItems(readRaw(uid, GstTaxEngine.DOC_ID_ITEMS)).toMutableList()
        val idx = items.indexOfFirst { it.id == itemId }
        require(idx >= 0) { "Item not found." }
        val item = items[idx]
        val nextStock = GstTaxEngine.round2(item.currentStock + qtyDelta)
        items[idx] = item.copy(currentStock = nextStock, updatedAtMs = System.currentTimeMillis())
        writeShard(uid, GstTaxEngine.DOC_ID_ITEMS, "GST Items", "ITM", GstTaxEngine.serializeItems(items))

        val log = GstTaxEngine.parseStockLog(readRaw(uid, GstTaxEngine.DOC_ID_STOCK_LOG)).toMutableList()
        log.add(
            0,
            GstStockMovement(
                id = "stk_${UUID.randomUUID().toString().take(8)}",
                itemId = item.id,
                itemName = item.name,
                moveType = moveType,
                qtyDelta = GstTaxEngine.round2(qtyDelta),
                date = PayrollFormatters.todayIso(),
                note = note.trim(),
                timestampMs = System.currentTimeMillis()
            )
        )
        writeShard(uid, GstTaxEngine.DOC_ID_STOCK_LOG, "GST Stock Log", "STK", GstTaxEngine.serializeStockLog(log))
    }

    suspend fun saveDocument(
        userId: String,
        rawDoc: GstDocument,
        firm: BusinessProfile?,
        markLinkedQuoteConverted: Boolean = false
    ): Result<GstDocument> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        require(rawDoc.partyName.isNotBlank()) { "Select or enter a party name." }
        require(rawDoc.lines.isNotEmpty()) { "Add at least one line item." }

        val fyKey = GstTaxEngine.financialYearKey(rawDoc.issueDate.ifBlank { PayrollFormatters.todayIso() })
        val shardId = GstTaxEngine.shardDocIdForFy(fyKey)
        val shardDocs = GstTaxEngine.parseDocuments(readRaw(uid, shardId)).toMutableList()

        val id = rawDoc.id.ifBlank { "gst_${UUID.randomUUID().toString().take(10)}" }
        val existingIdx = shardDocs.indexOfFirst { it.id == id }
        val existingDoc = shardDocs.getOrNull(existingIdx)

        var docNumber = rawDoc.docNumber.trim()
        if (docNumber.isBlank()) {
            val settings = GstTaxEngine.parseSettings(readRaw(uid, GstTaxEngine.DOC_ID_SETTINGS))
            val firmSettings = settings.forFirm(rawDoc.firmId, firm?.gstNumber.orEmpty())
            val (genNo, updatedFirmSettings) = GstTaxEngine.nextDocNumber(
                firmSettings = firmSettings,
                firmShortCode = firm?.shortCode.orEmpty(),
                docType = rawDoc.docType,
                fyKey = fyKey
            )
            docNumber = genNo
            val nextMap = settings.byFirm.toMutableMap()
            nextMap[rawDoc.firmId] = updatedFirmSettings
            writeShard(
                uid,
                GstTaxEngine.DOC_ID_SETTINGS,
                "GST Settings",
                "GST",
                GstTaxEngine.serializeSettings(settings.copy(byFirm = nextMap, updatedAtMs = System.currentTimeMillis()))
            )
        }

        val computed = GstTaxEngine.computeDocumentTotals(
            rawDoc.copy(
                id = id,
                docNumber = docNumber,
                fyKey = fyKey,
                updatedAtMs = System.currentTimeMillis()
            )
        )
        val finalDoc = computed.copy(status = GstTaxEngine.resolveStatus(computed, PayrollFormatters.todayIso()))

        if (existingIdx >= 0) shardDocs[existingIdx] = finalDoc else shardDocs.add(finalDoc)
        writeShard(uid, shardId, "GST Docs $fyKey", "DOC", GstTaxEngine.serializeDocuments(shardDocs))

        // Optionally mark source quotation as CONVERTED
        if (markLinkedQuoteConverted && finalDoc.linkedDocId.isNotBlank()) {
            markQuotationConverted(uid, finalDoc.linkedDocId)
        }

        // Apply automatic Goods stock deltas & log
        val deltas = GstTaxEngine.computeStockDeltas(existingDoc, finalDoc)
        if (deltas.isNotEmpty()) {
            applyStockDeltas(uid, deltas, finalDoc)
        }
        finalDoc
    }

    private suspend fun markQuotationConverted(uid: String, quoteId: String) {
        val snap = profileCol(uid).get().await()
        val docShards = snap.documents.filter { it.id.startsWith(GstTaxEngine.DOC_PREFIX_DOCS) }
        for (s in docShards) {
            val list = GstTaxEngine.parseDocuments(s.getString("defaultSlipFooter").orEmpty()).toMutableList()
            val idx = list.indexOfFirst { it.id == quoteId }
            if (idx >= 0) {
                list[idx] = list[idx].copy(status = GstDocStatus.CONVERTED, updatedAtMs = System.currentTimeMillis())
                writeShard(uid, s.id, "GST Docs", "DOC", GstTaxEngine.serializeDocuments(list))
                return
            }
        }
    }

    suspend fun deleteDocument(userId: String, doc: GstDocument): Result<Unit> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        val fyKey = doc.fyKey.ifBlank { GstTaxEngine.financialYearKey(doc.issueDate) }
        val shardId = GstTaxEngine.shardDocIdForFy(fyKey)
        val shardDocs = GstTaxEngine.parseDocuments(readRaw(uid, shardId))
        val remaining = shardDocs.filterNot { it.id == doc.id }
        writeShard(uid, shardId, "GST Docs $fyKey", "DOC", GstTaxEngine.serializeDocuments(remaining))

        val deltas = GstTaxEngine.computeStockDeltas(doc, null)
        if (deltas.isNotEmpty()) {
            applyStockDeltas(uid, deltas, doc.copy(docNumber = "${doc.docNumber} (Deleted)"))
        }
    }

    private suspend fun applyStockDeltas(uid: String, deltas: Map<String, Double>, refDoc: GstDocument) {
        val items = GstTaxEngine.parseItems(readRaw(uid, GstTaxEngine.DOC_ID_ITEMS)).toMutableList()
        val log = GstTaxEngine.parseStockLog(readRaw(uid, GstTaxEngine.DOC_ID_STOCK_LOG)).toMutableList()
        var itemsChanged = false
        val today = PayrollFormatters.todayIso()
        val now = System.currentTimeMillis()
        deltas.forEach { (itemId, delta) ->
            val idx = items.indexOfFirst { it.id == itemId }
            if (idx >= 0) {
                val it = items[idx]
                items[idx] = it.copy(currentStock = GstTaxEngine.round2(it.currentStock + delta), updatedAtMs = now)
                itemsChanged = true
                val moveType = when {
                    refDoc.docType == GstDocType.CREDIT_NOTE -> GstStockMoveType.CREDIT_RETURN
                    refDoc.docType == GstDocType.DELIVERY_CHALLAN -> GstStockMoveType.CHALLAN_OUT
                    delta < 0 -> GstStockMoveType.SALE_OUT
                    else -> GstStockMoveType.ADJUSTMENT
                }
                log.add(
                    0,
                    GstStockMovement(
                        id = "stk_${UUID.randomUUID().toString().take(8)}",
                        itemId = it.id,
                        itemName = it.name,
                        moveType = moveType,
                        qtyDelta = delta,
                        refDocId = refDoc.id,
                        refDocNumber = refDoc.docNumber,
                        date = today,
                        note = refDoc.docType.label,
                        timestampMs = now
                    )
                )
            }
        }
        if (itemsChanged) {
            writeShard(uid, GstTaxEngine.DOC_ID_ITEMS, "GST Items", "ITM", GstTaxEngine.serializeItems(items))
            writeShard(uid, GstTaxEngine.DOC_ID_STOCK_LOG, "GST Stock Log", "STK", GstTaxEngine.serializeStockLog(log))
        }
    }

    suspend fun recordPayment(userId: String, payment: GstPayment): Result<GstPayment> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        require(payment.amount > 0.0) { "Payment amount must be greater than zero." }
        require(payment.partyName.isNotBlank()) { "Select a party." }

        val payments = GstTaxEngine.parsePayments(readRaw(uid, GstTaxEngine.DOC_ID_PAYMENTS)).toMutableList()
        val id = payment.id.ifBlank { "pay_${UUID.randomUUID().toString().take(8)}" }
        val saved = payment.copy(id = id, amount = GstTaxEngine.round2(payment.amount), updatedAtMs = System.currentTimeMillis())
        payments.add(0, saved)
        writeShard(uid, GstTaxEngine.DOC_ID_PAYMENTS, "GST Payments", "PAY", GstTaxEngine.serializePayments(payments))

        // Update linked document paidAmount & status automatically
        if (saved.docId.isNotBlank() && saved.direction == GstPaymentDirection.RECEIPT_IN) {
            val snap = profileCol(uid).get().await()
            val today = PayrollFormatters.todayIso()
            for (s in snap.documents.filter { it.id.startsWith(GstTaxEngine.DOC_PREFIX_DOCS) }) {
                val list = GstTaxEngine.parseDocuments(s.getString("defaultSlipFooter").orEmpty()).toMutableList()
                val idx = list.indexOfFirst { it.id == saved.docId }
                if (idx >= 0) {
                    val d = list[idx]
                    val newPaid = GstTaxEngine.round2(d.paidAmount + saved.amount)
                    val updated = d.copy(paidAmount = newPaid, updatedAtMs = System.currentTimeMillis())
                    list[idx] = updated.copy(status = GstTaxEngine.resolveStatus(updated, today))
                    writeShard(uid, s.id, "GST Docs", "DOC", GstTaxEngine.serializeDocuments(list))
                    break
                }
            }
        }
        saved
    }

    suspend fun deletePayment(userId: String, payment: GstPayment): Result<Unit> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        val payments = GstTaxEngine.parsePayments(readRaw(uid, GstTaxEngine.DOC_ID_PAYMENTS)).filterNot { it.id == payment.id }
        writeShard(uid, GstTaxEngine.DOC_ID_PAYMENTS, "GST Payments", "PAY", GstTaxEngine.serializePayments(payments))

        if (payment.docId.isNotBlank() && payment.direction == GstPaymentDirection.RECEIPT_IN) {
            val snap = profileCol(uid).get().await()
            val today = PayrollFormatters.todayIso()
            for (s in snap.documents.filter { it.id.startsWith(GstTaxEngine.DOC_PREFIX_DOCS) }) {
                val list = GstTaxEngine.parseDocuments(s.getString("defaultSlipFooter").orEmpty()).toMutableList()
                val idx = list.indexOfFirst { it.id == payment.docId }
                if (idx >= 0) {
                    val d = list[idx]
                    val newPaid = GstTaxEngine.round2((d.paidAmount - payment.amount).coerceAtLeast(0.0))
                    val updated = d.copy(paidAmount = newPaid, updatedAtMs = System.currentTimeMillis())
                    list[idx] = updated.copy(status = GstTaxEngine.resolveStatus(updated, today))
                    writeShard(uid, s.id, "GST Docs", "DOC", GstTaxEngine.serializeDocuments(list))
                    break
                }
            }
        }
    }

    fun exportBackupJson(snapshot: GstBillingSnapshot): String = JSONObject().apply {
        put("app", "CrewBook GST Billing")
        put("version", "4.2")
        put("exportedAt", PayrollFormatters.todayIso())
        put("settings", JSONObject(GstTaxEngine.serializeSettings(snapshot.settings)))
        put("parties", JSONObject(GstTaxEngine.serializeParties(snapshot.parties)))
        put("items", JSONObject(GstTaxEngine.serializeItems(snapshot.items)))
        put("documents", JSONObject(GstTaxEngine.serializeDocuments(snapshot.documents)))
        put("payments", JSONObject(GstTaxEngine.serializePayments(snapshot.payments)))
        put("stockMovements", JSONObject(GstTaxEngine.serializeStockLog(snapshot.stockMovements)))
    }.toString(2)

    suspend fun importBackupJson(userId: String, jsonText: String): Result<Int> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        val root = JSONObject(jsonText)
        var count = 0
        root.optJSONObject("settings")?.let {
            writeShard(uid, GstTaxEngine.DOC_ID_SETTINGS, "GST Settings", "GST", it.toString())
            count++
        }
        root.optJSONObject("parties")?.let {
            writeShard(uid, GstTaxEngine.DOC_ID_PARTIES, "GST Parties", "PTY", it.toString())
            count++
        }
        root.optJSONObject("items")?.let {
            writeShard(uid, GstTaxEngine.DOC_ID_ITEMS, "GST Items", "ITM", it.toString())
            count++
        }
        root.optJSONObject("payments")?.let {
            writeShard(uid, GstTaxEngine.DOC_ID_PAYMENTS, "GST Payments", "PAY", it.toString())
            count++
        }
        root.optJSONObject("stockMovements")?.let {
            writeShard(uid, GstTaxEngine.DOC_ID_STOCK_LOG, "GST Stock Log", "STK", it.toString())
            count++
        }
        root.optJSONObject("documents")?.let { docsObj ->
            val allDocs = GstTaxEngine.parseDocuments(docsObj.toString())
            val byFy = allDocs.groupBy { it.fyKey.ifBlank { GstTaxEngine.financialYearKey(it.issueDate) } }
            byFy.forEach { (fy, list) ->
                val shardId = GstTaxEngine.shardDocIdForFy(fy)
                writeShard(uid, shardId, "GST Docs $fy", "DOC", GstTaxEngine.serializeDocuments(list))
                count++
            }
        }
        count
    }

    suspend fun importFreeGstPlan(userId: String, plan: FreeGstImportPlan): Result<Int> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        var shardsWritten = 0
        writeShard(uid, GstTaxEngine.DOC_ID_SETTINGS, "GST Settings", "GST", GstTaxEngine.serializeSettings(plan.mergedSettings))
        shardsWritten++
        writeShard(uid, GstTaxEngine.DOC_ID_PARTIES, "GST Parties", "PTY", GstTaxEngine.serializeParties(plan.mergedParties))
        shardsWritten++
        writeShard(uid, GstTaxEngine.DOC_ID_ITEMS, "GST Items", "ITM", GstTaxEngine.serializeItems(plan.mergedItems))
        shardsWritten++
        writeShard(uid, GstTaxEngine.DOC_ID_PAYMENTS, "GST Payments", "PAY", GstTaxEngine.serializePayments(plan.mergedPayments))
        shardsWritten++
        val byFy = plan.mergedDocuments.groupBy { it.fyKey.ifBlank { GstTaxEngine.financialYearKey(it.issueDate) } }
        val targetFys = if (plan.touchedFyKeys.isNotEmpty()) plan.touchedFyKeys else byFy.keys
        for (fy in targetFys) {
            val list = byFy[fy] ?: continue
            writeShard(uid, GstTaxEngine.shardDocIdForFy(fy), "GST Docs $fy", "DOC", GstTaxEngine.serializeDocuments(list))
            shardsWritten++
        }
        shardsWritten
    }

    private suspend inline fun <T> runCatchingSafe(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    companion object {
        const val MAX_SHARD_BYTES = 950_000 // Safe buffer under Firestore's 1 MiB document cap
    }
}
