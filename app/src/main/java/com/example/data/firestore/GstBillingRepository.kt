package com.example.data.firestore

import android.content.Context
import com.example.R
import com.example.data.model.BusinessProfile
import com.example.data.model.GstBillingSnapshot
import com.example.data.model.GstDebitNote
import com.example.data.model.GstDocStatus
import com.example.data.model.GstDocType
import com.example.data.model.GstDocument
import com.example.data.model.GstFirmSettings
import com.example.data.model.GstItem
import com.example.data.model.GstOrderStatus
import com.example.data.model.GstParty
import com.example.data.model.GstPayment
import com.example.data.model.GstPaymentDirection
import com.example.data.model.GstPaymentMode
import com.example.data.model.GstPurchaseBill
import com.example.data.model.GstPurchaseOrder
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
 * Cloud-synced GST Billing & Books repository backed by hidden FY-sharded documents inside
 * `users/{userId}/profile/` (`cb_gst_*`). Android ↔ Desktop sync works instantaneously with
 * zero `firestore.rules` changes and zero leakage into visible Firm lists.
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
                var purchaseOrders = emptyList<GstPurchaseOrder>()
                var purchases = emptyList<GstPurchaseBill>()
                var debitNotes = emptyList<GstDebitNote>()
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
                        d.id == GstTaxEngine.DOC_ID_PURCHASE_ORDERS -> purchaseOrders = GstTaxEngine.parsePurchaseOrders(raw)
                        d.id == GstTaxEngine.DOC_ID_PURCHASES -> purchases = GstTaxEngine.parsePurchases(raw)
                        d.id == GstTaxEngine.DOC_ID_DEBIT_NOTES -> debitNotes = GstTaxEngine.parseDebitNotes(raw)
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
                    purchaseOrders = purchaseOrders.sortedWith(compareByDescending<GstPurchaseOrder> { it.issueDate }.thenByDescending { it.updatedAtMs }),
                    purchases = purchases.sortedWith(compareByDescending<GstPurchaseBill> { it.billDate }.thenByDescending { it.updatedAtMs }),
                    debitNotes = debitNotes.sortedWith(compareByDescending<GstDebitNote> { it.issueDate }.thenByDescending { it.updatedAtMs }),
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
            skuBarcode = item.skuBarcode.trim(),
            altUnit = item.altUnit.trim(),
            unitFactor = if (item.altUnit.isBlank()) 1.0 else item.unitFactor.coerceAtLeast(1.0),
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
        note: String,
        reason: String = "",
        firmId: String = ""
    ): Result<Unit> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        require(kotlin.math.abs(qtyDelta) > 0.0001) { "Enter a non-zero quantity." }
        val items = GstTaxEngine.parseItems(readRaw(uid, GstTaxEngine.DOC_ID_ITEMS)).toMutableList()
        val idx = items.indexOfFirst { it.id == itemId }
        require(idx >= 0) { "Item not found." }
        val item = items[idx]
        val nextStock = GstTaxEngine.round3(item.currentStock + qtyDelta)
        items[idx] = item.copy(currentStock = nextStock, updatedAtMs = System.currentTimeMillis())
        writeShard(uid, GstTaxEngine.DOC_ID_ITEMS, "GST Items", "ITM", GstTaxEngine.serializeItems(items))

        val log = GstTaxEngine.parseStockLog(readRaw(uid, GstTaxEngine.DOC_ID_STOCK_LOG)).toMutableList()
        log.add(
            0,
            GstStockMovement(
                id = "stk_${UUID.randomUUID().toString().take(8)}",
                firmId = firmId.ifBlank { item.firmId },
                itemId = item.id,
                itemName = item.name,
                moveType = moveType,
                qtyDelta = GstTaxEngine.round3(qtyDelta),
                reason = reason.trim(),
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

        val today = PayrollFormatters.todayIso()
        val fyKey = GstTaxEngine.financialYearKey(rawDoc.issueDate.ifBlank { today })
        val shardId = GstTaxEngine.shardDocIdForFy(fyKey)
        val shardDocs = GstTaxEngine.parseDocuments(readRaw(uid, shardId)).toMutableList()

        val id = rawDoc.id.ifBlank { "gst_${UUID.randomUUID().toString().take(10)}" }
        val existingIdx = shardDocs.indexOfFirst { it.id == id }
        val existingDoc = shardDocs.getOrNull(existingIdx)

        var docNumber = rawDoc.docNumber.trim()
        val settings = GstTaxEngine.parseSettings(readRaw(uid, GstTaxEngine.DOC_ID_SETTINGS))
        val firmSettings = settings.forFirm(rawDoc.firmId, firm?.gstNumber.orEmpty())
        val firmIsTrader = firmSettings.isTrader

        if (docNumber.isBlank()) {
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
        } else {
            val bumped = GstTaxEngine.raiseCounterIfHigher(firmSettings, rawDoc.docType, fyKey, docNumber)
            if (bumped != firmSettings) {
                val nextMap = settings.byFirm.toMutableMap()
                nextMap[rawDoc.firmId] = bumped
                writeShard(
                    uid,
                    GstTaxEngine.DOC_ID_SETTINGS,
                    "GST Settings",
                    "GST",
                    GstTaxEngine.serializeSettings(settings.copy(byFirm = nextMap, updatedAtMs = System.currentTimeMillis()))
                )
            }
        }

        val computed = GstTaxEngine.computeDocumentTotals(
            rawDoc.copy(
                id = id,
                docNumber = docNumber,
                fyKey = fyKey,
                updatedAtMs = System.currentTimeMillis()
            )
        )

        // Optional instant receipt on new issued invoice/BOS
        val applyReceivedNow = existingDoc == null &&
            computed.receivedNowAmount > 0.01 &&
            computed.docType.tracksPayment &&
            computed.status != GstDocStatus.DRAFT &&
            computed.status != GstDocStatus.CANCELLED &&
            computed.paidAmount <= 0.01
        val paidNow = if (applyReceivedNow) {
            GstTaxEngine.round2(computed.receivedNowAmount.coerceAtMost(computed.grandTotal))
        } else {
            computed.paidAmount
        }

        val withStatus = computed.copy(
            paidAmount = paidNow,
            status = GstTaxEngine.resolveStatus(computed.copy(paidAmount = paidNow), today)
        )
        val newStockApplied = GstTaxEngine.stockEffectMap(withStatus, firmIsTrader)
        val finalDoc = withStatus.copy(stockApplied = newStockApplied)

        if (existingIdx >= 0) shardDocs[existingIdx] = finalDoc else shardDocs.add(finalDoc)
        writeShard(uid, shardId, "GST Docs $fyKey", "DOC", GstTaxEngine.serializeDocuments(shardDocs))

        if (applyReceivedNow && paidNow > 0.01) {
            val mode = GstPaymentMode.fromName(finalDoc.receivedNowMode.ifBlank { GstPaymentMode.UPI.name })
            val payments = GstTaxEngine.parsePayments(readRaw(uid, GstTaxEngine.DOC_ID_PAYMENTS)).toMutableList()
            payments.add(
                0,
                GstPayment(
                    id = "pay_${UUID.randomUUID().toString().take(8)}",
                    partyId = finalDoc.partyId,
                    partyName = finalDoc.partyName,
                    docId = finalDoc.id,
                    docNumber = finalDoc.docNumber,
                    firmId = finalDoc.firmId,
                    direction = GstPaymentDirection.RECEIPT_IN,
                    amount = paidNow,
                    mode = mode,
                    paymentDate = finalDoc.issueDate.ifBlank { today },
                    note = "Received with ${finalDoc.docType.shortLabel}",
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            writeShard(uid, GstTaxEngine.DOC_ID_PAYMENTS, "GST Payments", "PAY", GstTaxEngine.serializePayments(payments))
        }

        if (markLinkedQuoteConverted && finalDoc.linkedDocId.isNotBlank()) {
            markSourceDocConverted(uid, finalDoc.linkedDocId)
        }

        val deltas = GstTaxEngine.computeStockDeltas(existingDoc, finalDoc, firmIsTrader)
        if (deltas.isNotEmpty()) {
            applyStockDeltas(uid, deltas, finalDoc.id, finalDoc.docNumber, finalDoc.firmId, finalDoc.docType)
        }

        // Auto-populate missing Party & Service/Item catalog entries from the saved invoice
        runCatching {
            val curParties = GstTaxEngine.parseParties(readRaw(uid, GstTaxEngine.DOC_ID_PARTIES))
            val curItems = GstTaxEngine.parseItems(readRaw(uid, GstTaxEngine.DOC_ID_ITEMS))
            val backfill = com.example.util.CrewBookRuleEngine.reconcilePartiesAndItemsFromDocs(
                docs = listOf(finalDoc),
                existingParties = curParties,
                existingItems = curItems,
                settingsByFirm = settings.byFirm
            )
            if (backfill.newParties.isNotEmpty()) {
                writeShard(uid, GstTaxEngine.DOC_ID_PARTIES, "GST Parties", "PTY", GstTaxEngine.serializeParties(backfill.mergedParties))
            }
            if (backfill.newItems.isNotEmpty()) {
                writeShard(uid, GstTaxEngine.DOC_ID_ITEMS, "GST Items", "ITM", GstTaxEngine.serializeItems(backfill.mergedItems))
            }
        }
        finalDoc
    }

    /** Idempotent backfill: extracts missing Parties and Services/Items from existing invoices and persists them. */
    suspend fun syncPartiesAndItemsFromDocs(
        userId: String,
        targetFirmId: String = ""
    ): Result<Pair<Int, Int>> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        val snap = profileCol(uid).get().await()
        var settings = GstSettings()
        var curParties = emptyList<GstParty>()
        var curItems = emptyList<GstItem>()
        val allDocs = mutableListOf<GstDocument>()
        snap.documents.filter { GstTaxEngine.isGstInternalDocId(it.id) }.forEach { d ->
            val raw = d.getString("defaultSlipFooter").orEmpty()
            when {
                d.id == GstTaxEngine.DOC_ID_SETTINGS -> settings = GstTaxEngine.parseSettings(raw)
                d.id == GstTaxEngine.DOC_ID_PARTIES -> curParties = GstTaxEngine.parseParties(raw)
                d.id == GstTaxEngine.DOC_ID_ITEMS -> curItems = GstTaxEngine.parseItems(raw)
                d.id.startsWith(GstTaxEngine.DOC_PREFIX_DOCS) -> allDocs.addAll(GstTaxEngine.parseDocuments(raw))
            }
        }
        val res = com.example.util.CrewBookRuleEngine.reconcilePartiesAndItemsFromDocs(
            docs = allDocs,
            existingParties = curParties,
            existingItems = curItems,
            settingsByFirm = settings.byFirm,
            targetFirmId = targetFirmId
        )
        if (res.newParties.isNotEmpty()) {
            writeShard(uid, GstTaxEngine.DOC_ID_PARTIES, "GST Parties", "PTY", GstTaxEngine.serializeParties(res.mergedParties))
        }
        if (res.newItems.isNotEmpty()) {
            writeShard(uid, GstTaxEngine.DOC_ID_ITEMS, "GST Items", "ITM", GstTaxEngine.serializeItems(res.mergedItems))
        }
        res.newParties.size to res.newItems.size
    }

    /** Cloud-synced Business Tasks & Reminder Config stored inside `cb_gst_tasks` (hidden from firm lists). */
    fun observeTasksAndConfig(userId: String): Flow<Pair<List<com.example.util.BusinessTask>, com.example.util.OwnerReminderConfig>> =
        profileCol(userId).document(DOC_ID_TASKS).snapshots()
            .map { snap ->
                val raw = if (snap.exists()) snap.getString("defaultSlipFooter").orEmpty() else ""
                parseTasksPayload(raw)
            }
            .catch { emit(emptyList<com.example.util.BusinessTask>() to com.example.util.OwnerReminderConfig()) }

    suspend fun saveTasksAndConfig(
        userId: String,
        tasks: List<com.example.util.BusinessTask>,
        config: com.example.util.OwnerReminderConfig
    ): Result<Unit> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        val json = serializeTasksPayload(tasks, config)
        writeShard(uid, DOC_ID_TASKS, "Owner Tasks & Reminders", "TSK", json)
    }

    private fun parseTasksPayload(raw: String): Pair<List<com.example.util.BusinessTask>, com.example.util.OwnerReminderConfig> {
        if (raw.isBlank()) return emptyList<com.example.util.BusinessTask>() to com.example.util.OwnerReminderConfig()
        return runCatching {
            val root = JSONObject(raw)
            val arr = root.optJSONArray("tasks")
            val list = mutableListOf<com.example.util.BusinessTask>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    list.add(
                        com.example.util.BusinessTask(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            firmId = o.optString("firmId"),
                            dueDate = o.optString("dueDate"),
                            dueTime = o.optString("dueTime", "09:00"),
                            repeatMode = o.optString("repeatMode", "NONE"),
                            priority = o.optString("priority", "NORMAL"),
                            soundEnabled = o.optBoolean("soundEnabled", true),
                            completed = o.optBoolean("completed", false),
                            completedAtMs = o.optLong("completedAtMs", 0L),
                            notes = o.optString("notes"),
                            updatedAtMs = o.optLong("updatedAtMs", 0L)
                        )
                    )
                }
            }
            val cfgObj = root.optJSONObject("config")
            val cfg = if (cfgObj != null) {
                com.example.util.OwnerReminderConfig(
                    soundEnabled = cfgObj.optBoolean("soundEnabled", true),
                    cycleRemindersEnabled = cfgObj.optBoolean("cycleRemindersEnabled", true),
                    morningDigestEnabled = cfgObj.optBoolean("morningDigestEnabled", true),
                    digestHour = cfgObj.optInt("digestHour", 9),
                    digestMinute = cfgObj.optInt("digestMinute", 0),
                    quietHoursStart = cfgObj.optInt("quietHoursStart", 21),
                    quietHoursEnd = cfgObj.optInt("quietHoursEnd", 8),
                    billingCycleStartDay = cfgObj.optInt("billingCycleStartDay", 24),
                    billingCycleEndDay = cfgObj.optInt("billingCycleEndDay", 23),
                    salaryPayoutDay = cfgObj.optInt("salaryPayoutDay", 7)
                )
            } else com.example.util.OwnerReminderConfig()
            list to cfg
        }.getOrDefault(emptyList<com.example.util.BusinessTask>() to com.example.util.OwnerReminderConfig())
    }

    private fun serializeTasksPayload(
        tasks: List<com.example.util.BusinessTask>,
        cfg: com.example.util.OwnerReminderConfig
    ): String {
        val arr = org.json.JSONArray()
        tasks.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("firmId", t.firmId)
                    put("dueDate", t.dueDate)
                    put("dueTime", t.dueTime)
                    put("repeatMode", t.repeatMode)
                    put("priority", t.priority)
                    put("soundEnabled", t.soundEnabled)
                    put("completed", t.completed)
                    put("completedAtMs", t.completedAtMs)
                    put("notes", t.notes)
                    put("updatedAtMs", t.updatedAtMs)
                }
            )
        }
        val cfgObj = JSONObject().apply {
            put("soundEnabled", cfg.soundEnabled)
            put("cycleRemindersEnabled", cfg.cycleRemindersEnabled)
            put("morningDigestEnabled", cfg.morningDigestEnabled)
            put("digestHour", cfg.digestHour)
            put("digestMinute", cfg.digestMinute)
            put("quietHoursStart", cfg.quietHoursStart)
            put("quietHoursEnd", cfg.quietHoursEnd)
            put("billingCycleStartDay", cfg.billingCycleStartDay)
            put("billingCycleEndDay", cfg.billingCycleEndDay)
            put("salaryPayoutDay", cfg.salaryPayoutDay)
        }
        return JSONObject().apply {
            put("tasks", arr)
            put("config", cfgObj)
            put("updatedAtMs", System.currentTimeMillis())
        }.toString()
    }

    suspend fun cancelDocument(userId: String, doc: GstDocument): Result<GstDocument> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        val fyKey = doc.fyKey.ifBlank { GstTaxEngine.financialYearKey(doc.issueDate) }
        val shardId = GstTaxEngine.shardDocIdForFy(fyKey)
        val shardDocs = GstTaxEngine.parseDocuments(readRaw(uid, shardId)).toMutableList()
        val idx = shardDocs.indexOfFirst { it.id == doc.id }
        require(idx >= 0) { "Document not found." }
        val prev = shardDocs[idx]
        val cancelled = prev.copy(
            status = GstDocStatus.CANCELLED,
            stockApplied = emptyMap(),
            updatedAtMs = System.currentTimeMillis()
        )
        shardDocs[idx] = cancelled
        writeShard(uid, shardId, "GST Docs $fyKey", "DOC", GstTaxEngine.serializeDocuments(shardDocs))

        val deltas = GstTaxEngine.computeStockDeltas(prev, cancelled, firmIsTrader = false)
        if (deltas.isNotEmpty()) {
            applyStockDeltas(uid, deltas, cancelled.id, "${cancelled.docNumber} (Cancelled)", cancelled.firmId, cancelled.docType)
        }
        cancelled
    }

    private suspend fun markSourceDocConverted(uid: String, sourceId: String) {
        val snap = profileCol(uid).get().await()
        val docShards = snap.documents.filter { it.id.startsWith(GstTaxEngine.DOC_PREFIX_DOCS) }
        for (s in docShards) {
            val list = GstTaxEngine.parseDocuments(s.getString("defaultSlipFooter").orEmpty()).toMutableList()
            val idx = list.indexOfFirst { it.id == sourceId }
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

        val deltas = GstTaxEngine.computeStockDeltas(doc, null, firmIsTrader = doc.stockApplied.isNotEmpty())
        if (deltas.isNotEmpty()) {
            applyStockDeltas(uid, deltas, doc.id, "${doc.docNumber} (Deleted)", doc.firmId, doc.docType)
        }
    }

    private suspend fun applyStockDeltas(
        uid: String,
        deltas: Map<String, Double>,
        refDocId: String,
        refDocNumber: String,
        firmId: String,
        docType: GstDocType?,
        overrideMoveType: GstStockMoveType? = null,
        noteOverride: String = ""
    ) {
        val items = GstTaxEngine.parseItems(readRaw(uid, GstTaxEngine.DOC_ID_ITEMS)).toMutableList()
        val log = GstTaxEngine.parseStockLog(readRaw(uid, GstTaxEngine.DOC_ID_STOCK_LOG)).toMutableList()
        var itemsChanged = false
        val today = PayrollFormatters.todayIso()
        val now = System.currentTimeMillis()
        deltas.forEach { (itemId, delta) ->
            val idx = items.indexOfFirst { it.id == itemId }
            if (idx >= 0) {
                val it = items[idx]
                items[idx] = it.copy(currentStock = GstTaxEngine.round3(it.currentStock + delta), updatedAtMs = now)
                itemsChanged = true
                val moveType = overrideMoveType ?: when {
                    docType == GstDocType.CREDIT_NOTE -> GstStockMoveType.CREDIT_RETURN
                    docType == GstDocType.DELIVERY_CHALLAN -> GstStockMoveType.CHALLAN_OUT
                    delta < 0 -> GstStockMoveType.SALE_OUT
                    else -> GstStockMoveType.ADJUSTMENT
                }
                log.add(
                    0,
                    GstStockMovement(
                        id = "stk_${UUID.randomUUID().toString().take(8)}",
                        firmId = firmId.ifBlank { it.firmId },
                        itemId = it.id,
                        itemName = it.name,
                        moveType = moveType,
                        qtyDelta = GstTaxEngine.round3(delta),
                        refDocId = refDocId,
                        refDocNumber = refDocNumber,
                        date = today,
                        note = noteOverride.ifBlank { docType?.label ?: moveType.label },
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

    // ─── Purchase Orders, Purchase Bills & Debit Notes (Trader Mode) ────────────

    suspend fun savePurchaseOrder(
        userId: String,
        po: GstPurchaseOrder,
        firm: BusinessProfile?
    ): Result<GstPurchaseOrder> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        require(po.vendorName.isNotBlank()) { "Select or enter a supplier name." }
        require(po.lines.isNotEmpty()) { "Add at least one line item." }

        val fyKey = GstTaxEngine.financialYearKey(po.issueDate.ifBlank { PayrollFormatters.todayIso() })
        val list = GstTaxEngine.parsePurchaseOrders(readRaw(uid, GstTaxEngine.DOC_ID_PURCHASE_ORDERS)).toMutableList()
        val id = po.id.ifBlank { "po_${UUID.randomUUID().toString().take(8)}" }
        var poNumber = po.poNumber.trim()
        if (poNumber.isBlank()) {
            val settings = GstTaxEngine.parseSettings(readRaw(uid, GstTaxEngine.DOC_ID_SETTINGS))
            val fs = settings.forFirm(po.firmId, firm?.gstNumber.orEmpty())
            val (genNo, updatedFs) = GstTaxEngine.nextSeriesNumber(fs, "PO", fs.poPrefix.ifBlank { "PO" }, fyKey)
            poNumber = genNo
            val map = settings.byFirm.toMutableMap()
            map[po.firmId] = updatedFs
            writeShard(uid, GstTaxEngine.DOC_ID_SETTINGS, "GST Settings", "GST", GstTaxEngine.serializeSettings(settings.copy(byFirm = map, updatedAtMs = System.currentTimeMillis())))
        }
        val interState = GstTaxEngine.isInterState(firm?.gstNumber?.take(2).orEmpty().ifBlank { "27" }, po.vendorStateCode)
        val computedLines = po.lines.map { GstTaxEngine.computeLine(it, GstDocType.TAX_INVOICE, interState, false, false) }
        val saved = po.copy(
            id = id,
            poNumber = poNumber,
            fyKey = fyKey,
            lines = computedLines,
            taxableTotal = GstTaxEngine.round2(computedLines.sumOf { it.taxableValue }),
            totalTax = GstTaxEngine.round2(computedLines.sumOf { it.cgstAmount + it.sgstAmount + it.utgstAmount + it.igstAmount }),
            grandTotal = GstTaxEngine.round2(computedLines.sumOf { it.lineTotal }),
            updatedAtMs = System.currentTimeMillis()
        )
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) list[idx] = saved else list.add(0, saved)
        writeShard(uid, GstTaxEngine.DOC_ID_PURCHASE_ORDERS, "GST Purchase Orders", "PO", GstTaxEngine.serializePurchaseOrders(list))
        saved
    }

    suspend fun deletePurchaseOrder(userId: String, poId: String): Result<Unit> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        val list = GstTaxEngine.parsePurchaseOrders(readRaw(uid, GstTaxEngine.DOC_ID_PURCHASE_ORDERS)).filterNot { it.id == poId }
        writeShard(uid, GstTaxEngine.DOC_ID_PURCHASE_ORDERS, "GST Purchase Orders", "PO", GstTaxEngine.serializePurchaseOrders(list))
    }

    suspend fun savePurchaseBill(
        userId: String,
        rawBill: GstPurchaseBill,
        firm: BusinessProfile?,
        markPoReceived: Boolean = false
    ): Result<GstPurchaseBill> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        require(rawBill.vendorName.isNotBlank()) { "Select or enter a supplier name." }
        require(rawBill.lines.isNotEmpty()) { "Add at least one line item." }

        val fyKey = GstTaxEngine.financialYearKey(rawBill.billDate.ifBlank { PayrollFormatters.todayIso() })
        val list = GstTaxEngine.parsePurchases(readRaw(uid, GstTaxEngine.DOC_ID_PURCHASES)).toMutableList()
        val id = rawBill.id.ifBlank { "pb_${UUID.randomUUID().toString().take(8)}" }
        val existing = list.firstOrNull { it.id == id }

        var billNo = rawBill.billNumber.trim()
        if (billNo.isBlank()) {
            val settings = GstTaxEngine.parseSettings(readRaw(uid, GstTaxEngine.DOC_ID_SETTINGS))
            val fs = settings.forFirm(rawBill.firmId, firm?.gstNumber.orEmpty())
            val (genNo, updatedFs) = GstTaxEngine.nextSeriesNumber(fs, "PB", "PB", fyKey)
            billNo = genNo
            val map = settings.byFirm.toMutableMap()
            map[rawBill.firmId] = updatedFs
            writeShard(uid, GstTaxEngine.DOC_ID_SETTINGS, "GST Settings", "GST", GstTaxEngine.serializeSettings(settings.copy(byFirm = map, updatedAtMs = System.currentTimeMillis())))
        }

        val computed = GstTaxEngine.computePurchaseTotals(
            rawBill.copy(id = id, billNumber = billNo, fyKey = fyKey, updatedAtMs = System.currentTimeMillis())
        )
        val newEffect = GstTaxEngine.purchaseStockEffect(computed.lines)
        val saved = computed.copy(stockApplied = newEffect)

        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) list[idx] = saved else list.add(0, saved)
        writeShard(uid, GstTaxEngine.DOC_ID_PURCHASES, "GST Purchases", "PB", GstTaxEngine.serializePurchases(list))

        val delta = GstTaxEngine.mapDelta(existing?.stockApplied.orEmpty(), newEffect)
        if (delta.isNotEmpty()) {
            applyStockDeltas(uid, delta, saved.id, saved.billNumber, saved.firmId, null, GstStockMoveType.PURCHASE_IN, "Purchase Bill")
        }

        if (markPoReceived && saved.linkedPoId.isNotBlank()) {
            val pos = GstTaxEngine.parsePurchaseOrders(readRaw(uid, GstTaxEngine.DOC_ID_PURCHASE_ORDERS)).toMutableList()
            val pIdx = pos.indexOfFirst { it.id == saved.linkedPoId }
            if (pIdx >= 0) {
                pos[pIdx] = pos[pIdx].copy(status = GstOrderStatus.RECEIVED, updatedAtMs = System.currentTimeMillis())
                writeShard(uid, GstTaxEngine.DOC_ID_PURCHASE_ORDERS, "GST Purchase Orders", "PO", GstTaxEngine.serializePurchaseOrders(pos))
            }
        }
        saved
    }

    suspend fun deletePurchaseBill(userId: String, bill: GstPurchaseBill): Result<Unit> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        val list = GstTaxEngine.parsePurchases(readRaw(uid, GstTaxEngine.DOC_ID_PURCHASES)).filterNot { it.id == bill.id }
        writeShard(uid, GstTaxEngine.DOC_ID_PURCHASES, "GST Purchases", "PB", GstTaxEngine.serializePurchases(list))

        val delta = GstTaxEngine.mapDelta(bill.stockApplied, emptyMap())
        if (delta.isNotEmpty()) {
            applyStockDeltas(uid, delta, bill.id, "${bill.billNumber} (Deleted)", bill.firmId, null, GstStockMoveType.ADJUSTMENT, "Purchase Deleted")
        }
    }

    suspend fun saveDebitNote(
        userId: String,
        rawDn: GstDebitNote,
        firm: BusinessProfile?
    ): Result<GstDebitNote> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        require(rawDn.vendorName.isNotBlank()) { "Select or enter a supplier name." }
        require(rawDn.lines.isNotEmpty()) { "Add at least one return line." }

        val fyKey = GstTaxEngine.financialYearKey(rawDn.issueDate.ifBlank { PayrollFormatters.todayIso() })
        val list = GstTaxEngine.parseDebitNotes(readRaw(uid, GstTaxEngine.DOC_ID_DEBIT_NOTES)).toMutableList()
        val id = rawDn.id.ifBlank { "dn_${UUID.randomUUID().toString().take(8)}" }
        val existing = list.firstOrNull { it.id == id }

        var dnNumber = rawDn.dnNumber.trim()
        if (dnNumber.isBlank()) {
            val settings = GstTaxEngine.parseSettings(readRaw(uid, GstTaxEngine.DOC_ID_SETTINGS))
            val fs = settings.forFirm(rawDn.firmId, firm?.gstNumber.orEmpty())
            val (genNo, updatedFs) = GstTaxEngine.nextSeriesNumber(fs, "DN", fs.dnPrefix.ifBlank { "DN" }, fyKey)
            dnNumber = genNo
            val map = settings.byFirm.toMutableMap()
            map[rawDn.firmId] = updatedFs
            writeShard(uid, GstTaxEngine.DOC_ID_SETTINGS, "GST Settings", "GST", GstTaxEngine.serializeSettings(settings.copy(byFirm = map, updatedAtMs = System.currentTimeMillis())))
        }

        val computed = GstTaxEngine.computeDebitNoteTotals(
            rawDn.copy(id = id, dnNumber = dnNumber, fyKey = fyKey, updatedAtMs = System.currentTimeMillis())
        )
        val newEffect = GstTaxEngine.debitNoteStockEffect(computed.lines)
        val saved = computed.copy(stockApplied = newEffect)

        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) list[idx] = saved else list.add(0, saved)
        writeShard(uid, GstTaxEngine.DOC_ID_DEBIT_NOTES, "GST Debit Notes", "DN", GstTaxEngine.serializeDebitNotes(list))

        val delta = GstTaxEngine.mapDelta(existing?.stockApplied.orEmpty(), newEffect)
        if (delta.isNotEmpty()) {
            applyStockDeltas(uid, delta, saved.id, saved.dnNumber, saved.firmId, null, GstStockMoveType.DEBIT_RETURN, saved.reason.ifBlank { "Debit Note Return" })
        }
        saved
    }

    suspend fun deleteDebitNote(userId: String, dn: GstDebitNote): Result<Unit> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        val list = GstTaxEngine.parseDebitNotes(readRaw(uid, GstTaxEngine.DOC_ID_DEBIT_NOTES)).filterNot { it.id == dn.id }
        writeShard(uid, GstTaxEngine.DOC_ID_DEBIT_NOTES, "GST Debit Notes", "DN", GstTaxEngine.serializeDebitNotes(list))

        val delta = GstTaxEngine.mapDelta(dn.stockApplied, emptyMap())
        if (delta.isNotEmpty()) {
            applyStockDeltas(uid, delta, dn.id, "${dn.dnNumber} (Deleted)", dn.firmId, null, GstStockMoveType.ADJUSTMENT, "Debit Note Deleted")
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
        } else if (saved.docId.isNotBlank() && saved.direction == GstPaymentDirection.PAYMENT_OUT) {
            val bills = GstTaxEngine.parsePurchases(readRaw(uid, GstTaxEngine.DOC_ID_PURCHASES)).toMutableList()
            val idx = bills.indexOfFirst { it.id == saved.docId }
            if (idx >= 0) {
                val b = bills[idx]
                val newPaid = GstTaxEngine.round2(b.paidAmount + saved.amount)
                val nextStatus = when {
                    newPaid >= b.grandTotal - 0.5 -> GstDocStatus.PAID
                    newPaid > 0.01 -> GstDocStatus.PARTIAL
                    else -> b.status
                }
                bills[idx] = b.copy(paidAmount = newPaid, status = nextStatus, updatedAtMs = System.currentTimeMillis())
                writeShard(uid, GstTaxEngine.DOC_ID_PURCHASES, "GST Purchases", "PB", GstTaxEngine.serializePurchases(bills))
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
        } else if (payment.docId.isNotBlank() && payment.direction == GstPaymentDirection.PAYMENT_OUT) {
            val bills = GstTaxEngine.parsePurchases(readRaw(uid, GstTaxEngine.DOC_ID_PURCHASES)).toMutableList()
            val idx = bills.indexOfFirst { it.id == payment.docId }
            if (idx >= 0) {
                val b = bills[idx]
                val newPaid = GstTaxEngine.round2((b.paidAmount - payment.amount).coerceAtLeast(0.0))
                val nextStatus = when {
                    newPaid >= b.grandTotal - 0.5 -> GstDocStatus.PAID
                    newPaid > 0.01 -> GstDocStatus.PARTIAL
                    else -> GstDocStatus.SENT
                }
                bills[idx] = b.copy(paidAmount = newPaid, status = nextStatus, updatedAtMs = System.currentTimeMillis())
                writeShard(uid, GstTaxEngine.DOC_ID_PURCHASES, "GST Purchases", "PB", GstTaxEngine.serializePurchases(bills))
            }
        }
    }

    suspend fun assignUnassignedRecordsToFirm(userId: String, firmId: String): Result<Int> = runCatchingSafe {
        val uid = requireMatchingUid(userId)
        require(firmId.isNotBlank()) { "Target firm ID is required." }
        var updatedCount = 0

        val snap = profileCol(uid).get().await()
        for (s in snap.documents.filter { it.id.startsWith(GstTaxEngine.DOC_PREFIX_DOCS) }) {
            val list = GstTaxEngine.parseDocuments(s.getString("defaultSlipFooter").orEmpty())
            var changed = 0
            val next = list.map { d ->
                if (d.firmId.isBlank()) {
                    changed++
                    d.copy(firmId = firmId, updatedAtMs = System.currentTimeMillis())
                } else d
            }
            if (changed > 0) {
                writeShard(uid, s.id, "GST Docs", "DOC", GstTaxEngine.serializeDocuments(next))
                updatedCount += changed
            }
        }

        val parties = GstTaxEngine.parseParties(readRaw(uid, GstTaxEngine.DOC_ID_PARTIES))
        val pChanged = parties.count { it.firmId.isBlank() }
        if (pChanged > 0) {
            writeShard(uid, GstTaxEngine.DOC_ID_PARTIES, "GST Parties", "PTY", GstTaxEngine.serializeParties(parties.map { if (it.firmId.isBlank()) it.copy(firmId = firmId) else it }))
            updatedCount += pChanged
        }

        val items = GstTaxEngine.parseItems(readRaw(uid, GstTaxEngine.DOC_ID_ITEMS))
        val iChanged = items.count { it.firmId.isBlank() }
        if (iChanged > 0) {
            writeShard(uid, GstTaxEngine.DOC_ID_ITEMS, "GST Items", "ITM", GstTaxEngine.serializeItems(items.map { if (it.firmId.isBlank()) it.copy(firmId = firmId) else it }))
            updatedCount += iChanged
        }

        val payments = GstTaxEngine.parsePayments(readRaw(uid, GstTaxEngine.DOC_ID_PAYMENTS))
        val payChanged = payments.count { it.firmId.isBlank() }
        if (payChanged > 0) {
            writeShard(uid, GstTaxEngine.DOC_ID_PAYMENTS, "GST Payments", "PAY", GstTaxEngine.serializePayments(payments.map { if (it.firmId.isBlank()) it.copy(firmId = firmId) else it }))
            updatedCount += payChanged
        }

        val stockLog = GstTaxEngine.parseStockLog(readRaw(uid, GstTaxEngine.DOC_ID_STOCK_LOG))
        val sChanged = stockLog.count { it.firmId.isBlank() }
        if (sChanged > 0) {
            writeShard(uid, GstTaxEngine.DOC_ID_STOCK_LOG, "GST Stock Log", "STK", GstTaxEngine.serializeStockLog(stockLog.map { if (it.firmId.isBlank()) it.copy(firmId = firmId) else it }))
            updatedCount += sChanged
        }

        val pos = GstTaxEngine.parsePurchaseOrders(readRaw(uid, GstTaxEngine.DOC_ID_PURCHASE_ORDERS))
        val poChanged = pos.count { it.firmId.isBlank() }
        if (poChanged > 0) {
            writeShard(uid, GstTaxEngine.DOC_ID_PURCHASE_ORDERS, "GST Purchase Orders", "PO", GstTaxEngine.serializePurchaseOrders(pos.map { if (it.firmId.isBlank()) it.copy(firmId = firmId) else it }))
            updatedCount += poChanged
        }

        val bills = GstTaxEngine.parsePurchases(readRaw(uid, GstTaxEngine.DOC_ID_PURCHASES))
        val bChanged = bills.count { it.firmId.isBlank() }
        if (bChanged > 0) {
            writeShard(uid, GstTaxEngine.DOC_ID_PURCHASES, "GST Purchases", "PB", GstTaxEngine.serializePurchases(bills.map { if (it.firmId.isBlank()) it.copy(firmId = firmId) else it }))
            updatedCount += bChanged
        }

        val dns = GstTaxEngine.parseDebitNotes(readRaw(uid, GstTaxEngine.DOC_ID_DEBIT_NOTES))
        val dnChanged = dns.count { it.firmId.isBlank() }
        if (dnChanged > 0) {
            writeShard(uid, GstTaxEngine.DOC_ID_DEBIT_NOTES, "GST Debit Notes", "DN", GstTaxEngine.serializeDebitNotes(dns.map { if (it.firmId.isBlank()) it.copy(firmId = firmId) else it }))
            updatedCount += dnChanged
        }

        updatedCount
    }

    fun exportBackupJson(snapshot: GstBillingSnapshot): String = JSONObject().apply {
        put("app", "CrewBook GST Billing")
        put("version", "5.1")
        put("exportedAt", PayrollFormatters.todayIso())
        put("settings", JSONObject(GstTaxEngine.serializeSettings(snapshot.settings)))
        put("parties", JSONObject(GstTaxEngine.serializeParties(snapshot.parties)))
        put("items", JSONObject(GstTaxEngine.serializeItems(snapshot.items)))
        put("documents", JSONObject(GstTaxEngine.serializeDocuments(snapshot.documents)))
        put("payments", JSONObject(GstTaxEngine.serializePayments(snapshot.payments)))
        put("stockMovements", JSONObject(GstTaxEngine.serializeStockLog(snapshot.stockMovements)))
        put("purchaseOrders", JSONObject(GstTaxEngine.serializePurchaseOrders(snapshot.purchaseOrders)))
        put("purchases", JSONObject(GstTaxEngine.serializePurchases(snapshot.purchases)))
        put("debitNotes", JSONObject(GstTaxEngine.serializeDebitNotes(snapshot.debitNotes)))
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
        root.optJSONObject("purchaseOrders")?.let {
            writeShard(uid, GstTaxEngine.DOC_ID_PURCHASE_ORDERS, "GST Purchase Orders", "PO", it.toString())
            count++
        }
        root.optJSONObject("purchases")?.let {
            writeShard(uid, GstTaxEngine.DOC_ID_PURCHASES, "GST Purchases", "PB", it.toString())
            count++
        }
        root.optJSONObject("debitNotes")?.let {
            writeShard(uid, GstTaxEngine.DOC_ID_DEBIT_NOTES, "GST Debit Notes", "DN", it.toString())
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
        const val MAX_SHARD_BYTES = 950_000
        const val DOC_ID_TASKS = "cb_gst_tasks"
    }
}
