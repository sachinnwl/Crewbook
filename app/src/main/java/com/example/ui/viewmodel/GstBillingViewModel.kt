package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firestore.GstBillingRepository
import com.example.data.model.BusinessProfile
import com.example.data.model.GstBillingSnapshot
import com.example.data.model.GstDebitNote
import com.example.data.model.GstDocStatus
import com.example.data.model.GstDocType
import com.example.data.model.GstDocument
import com.example.data.model.GstFirmBusinessType
import com.example.data.model.GstFirmSettings
import com.example.data.model.GstItem
import com.example.data.model.GstParty
import com.example.data.model.GstPayment
import com.example.data.model.GstPurchaseBill
import com.example.data.model.GstPurchaseOrder
import com.example.data.model.GstStockMoveType
import com.example.data.model.PayrollFormatters
import com.example.util.FreeGstBillingImporter
import com.example.util.FreeGstImportPlan
import com.example.util.GstPdfGenerator
import com.example.util.GstTaxEngine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

sealed interface GstBillingEvent {
    data class ShowMessage(val text: String) : GstBillingEvent
    data class ShowError(val text: String) : GstBillingEvent
    data class ShowUndo(val text: String, val onUndo: () -> Unit) : GstBillingEvent
    data class ShareFile(val file: File, val mimeType: String, val title: String, val bodyText: String = "") : GstBillingEvent
    data class ShareText(val text: String, val title: String) : GstBillingEvent
    data class ShareWhatsApp(val file: File, val message: String, val phone: String = "") : GstBillingEvent
    data class ShareEmail(val file: File, val toEmail: String, val subject: String, val body: String) : GstBillingEvent
    data class PrintPdf(val file: File, val jobName: String) : GstBillingEvent
    data class CopyText(val label: String, val text: String) : GstBillingEvent
}

data class GstKpiStats(
    val totalBilledFy: Double = 0.0,
    val totalCollectedFy: Double = 0.0,
    val outstanding: Double = 0.0,
    val overdueCount: Int = 0,
    val lowStockCount: Int = 0,
    val collectionRatio: Float = 0f,
    val aging0To30: Double = 0.0,
    val aging31To60: Double = 0.0,
    val aging60Plus: Double = 0.0,
    val aging61To90: Double = 0.0,
    val aging90Plus: Double = 0.0
)

class GstBillingViewModel(
    private val userId: String,
    private val repo: GstBillingRepository
) : ViewModel() {

    val snapshot: StateFlow<GstBillingSnapshot> = repo.observeSnapshot(userId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GstBillingSnapshot())

    val tasksAndConfig: StateFlow<Pair<List<com.example.util.BusinessTask>, com.example.util.OwnerReminderConfig>> =
        repo.observeTasksAndConfig(userId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList<com.example.util.BusinessTask>() to com.example.util.OwnerReminderConfig())

    private var didAutoBackfill = false

    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    private val _pendingInvoiceDraft = MutableStateFlow<GstDocument?>(null)
    val pendingInvoiceDraft: StateFlow<GstDocument?> = _pendingInvoiceDraft.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _events = MutableSharedFlow<GstBillingEvent>(extraBufferCapacity = 12)
    val events: SharedFlow<GstBillingEvent> = _events.asSharedFlow()

    fun selectTab(index: Int) {
        _selectedTab.value = index.coerceIn(0, 4)
    }

    fun queueInvoiceDraft(doc: GstDocument) {
        _selectedTab.value = 0
        _pendingInvoiceDraft.value = doc
    }

    fun consumeInvoiceDraft() {
        _pendingInvoiceDraft.value = null
    }

    fun computeKpis(snap: GstBillingSnapshot, firmId: String = ""): GstKpiStats {
        val today = PayrollFormatters.todayIso()
        val currentFy = GstTaxEngine.financialYearKey(today)
        val scopedDocs = if (firmId.isBlank()) snap.documents else snap.documents.filter { it.firmId == firmId }
        val billedDocs = scopedDocs.filter {
            it.status != GstDocStatus.DRAFT &&
                it.status != GstDocStatus.CANCELLED &&
                (it.docType == GstDocType.TAX_INVOICE || it.docType == GstDocType.BILL_OF_SUPPLY)
        }
        val fyDocs = billedDocs.filter { it.fyKey.ifBlank { GstTaxEngine.financialYearKey(it.issueDate) } == currentFy }
        val cnFy = scopedDocs.filter {
            it.status != GstDocStatus.DRAFT &&
                it.status != GstDocStatus.CANCELLED &&
                it.docType == GstDocType.CREDIT_NOTE &&
                it.fyKey.ifBlank { GstTaxEngine.financialYearKey(it.issueDate) } == currentFy
        }.sumOf { it.grandTotal }

        val totalBilled = GstTaxEngine.round2((fyDocs.sumOf { it.grandTotal } - cnFy).coerceAtLeast(0.0))
        val collected = GstTaxEngine.round2(fyDocs.sumOf { it.paidAmount })
        val outstanding = GstTaxEngine.round2(billedDocs.sumOf { it.balanceDue })
        val overdueCount = billedDocs.count { it.status == GstDocStatus.OVERDUE && it.balanceDue > 0.5 }
        val showInventory = if (firmId.isBlank()) {
            snap.settings.byFirm.values.any { it.isTrader }
        } else {
            snap.settings.forFirm(firmId).isTrader
        }
        val lowStockCount = if (!showInventory) 0 else {
            val threshold = if (firmId.isNotBlank()) snap.settings.forFirm(firmId).lowStockThreshold else 0.0
            snap.items.filter { firmId.isBlank() || it.firmId == firmId }
                .count { it.type == com.example.data.model.GstItemType.GOODS && it.currentStock <= (if (threshold > 0.0) threshold else it.lowStockThreshold) }
        }

        val aging = com.example.util.GstBridgeAndAging.compute4BucketAging(billedDocs, today)
        return GstKpiStats(
            totalBilledFy = totalBilled,
            totalCollectedFy = collected,
            outstanding = outstanding,
            overdueCount = overdueCount,
            lowStockCount = lowStockCount,
            collectionRatio = if (totalBilled > 0.0) (collected / totalBilled).toFloat().coerceIn(0f, 1f) else 0f,
            aging0To30 = aging.bucket0To30,
            aging31To60 = aging.bucket31To60,
            aging60Plus = GstTaxEngine.round2(aging.bucket61To90 + aging.bucket90Plus),
            aging61To90 = aging.bucket61To90,
            aging90Plus = aging.bucket90Plus
        )
    }

    fun toggleFirmBusinessType(firmId: String, firm: BusinessProfile?, target: GstFirmBusinessType) {
        val current = snapshot.value.settings.forFirm(firmId, firm?.gstNumber.orEmpty())
        if (current.businessType == target) return
        val label = if (target == GstFirmBusinessType.TRADER) "Trader / Material Supply (Inventory enabled)" else "Service Provider (Inventory hidden)"
        runOp("Switched to $label") {
            repo.saveFirmSettings(userId, firmId, current.copy(businessType = target)).getOrThrow()
        }
    }

    fun countUnassigned(snap: GstBillingSnapshot): Int =
        snap.documents.count { it.firmId.isBlank() } +
            snap.parties.count { it.firmId.isBlank() } +
            snap.items.count { it.firmId.isBlank() } +
            snap.payments.count { it.firmId.isBlank() } +
            snap.stockMovements.count { it.firmId.isBlank() } +
            snap.purchaseOrders.count { it.firmId.isBlank() } +
            snap.purchases.count { it.firmId.isBlank() } +
            snap.debitNotes.count { it.firmId.isBlank() }

    fun assignUnassignedToFirm(firmId: String, firmName: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repo.assignUnassignedRecordsToFirm(userId, firmId)
                .onSuccess { count ->
                    _events.tryEmit(GstBillingEvent.ShowMessage("Assigned $count legacy record(s) to $firmName."))
                }
                .onFailure { err ->
                    _events.tryEmit(GstBillingEvent.ShowError(err.message ?: "Could not assign records."))
                }
            _isBusy.value = false
        }
    }

    fun saveParty(party: GstParty, onSaved: () -> Unit = {}) = runOp("Party saved.") {
        repo.saveParty(userId, party).getOrThrow()
        onSaved()
    }

    /** Automatically extracts missing Parties & Services from existing invoices (runs once silently on load, or manually with toast). */
    fun maybeAutoBackfillFromDocs(snap: GstBillingSnapshot) {
        if (didAutoBackfill || !snap.isLoaded || snap.documents.isEmpty()) return
        val check = com.example.util.CrewBookRuleEngine.reconcilePartiesAndItemsFromDocs(
            docs = snap.documents,
            existingParties = snap.parties,
            existingItems = snap.items,
            settingsByFirm = snap.settings.byFirm
        )
        if (!check.hasChanges) {
            didAutoBackfill = true
            return
        }
        didAutoBackfill = true
        viewModelScope.launch {
            repo.syncPartiesAndItemsFromDocs(userId).onSuccess { (pCount, iCount) ->
                if (pCount > 0 || iCount > 0) {
                    _events.tryEmit(
                        GstBillingEvent.ShowMessage("Auto-synced $pCount party & $iCount service/item(s) from existing invoices.")
                    )
                }
            }
        }
    }

    fun syncPartiesAndItemsFromDocs(firmId: String = "") {
        viewModelScope.launch {
            _isBusy.value = true
            repo.syncPartiesAndItemsFromDocs(userId, firmId)
                .onSuccess { (pCount, iCount) ->
                    val msg = if (pCount == 0 && iCount == 0) {
                        "All parties & services from invoices are already synced."
                    } else {
                        "Synced $pCount party & $iCount service/item(s) from invoices."
                    }
                    _events.tryEmit(GstBillingEvent.ShowMessage(msg))
                }
                .onFailure { err ->
                    _events.tryEmit(GstBillingEvent.ShowError(err.message ?: "Sync failed."))
                }
            _isBusy.value = false
        }
    }

    fun saveTask(task: com.example.util.BusinessTask, onDone: () -> Unit = {}) {
        val (curTasks, curCfg) = tasksAndConfig.value
        val id = task.id.ifBlank { "tsk_${UUID.randomUUID().toString().take(8)}" }
        val saved = task.copy(id = id, title = task.title.trim(), updatedAtMs = System.currentTimeMillis())
        val next = curTasks.filterNot { it.id == id } + saved
        runOp("Task saved.") {
            repo.saveTasksAndConfig(userId, next.sortedBy { it.dueDate + it.dueTime }, curCfg).getOrThrow()
            onDone()
        }
    }

    fun toggleTaskDone(taskId: String) {
        val (curTasks, curCfg) = tasksAndConfig.value
        val target = curTasks.firstOrNull { it.id == taskId } ?: return
        val nextList = if (!target.completed && target.repeatMode != "NONE") {
            val nextDate = com.example.util.CrewBookRuleEngine.computeNextTaskDueDate(
                target.dueDate.ifBlank { PayrollFormatters.todayIso() },
                target.repeatMode
            )
            curTasks.map {
                if (it.id == taskId) it.copy(dueDate = nextDate, completed = false, completedAtMs = System.currentTimeMillis(), updatedAtMs = System.currentTimeMillis())
                else it
            }
        } else {
            curTasks.map {
                if (it.id == taskId) it.copy(completed = !it.completed, completedAtMs = if (!it.completed) System.currentTimeMillis() else 0L, updatedAtMs = System.currentTimeMillis())
                else it
            }
        }
        viewModelScope.launch {
            repo.saveTasksAndConfig(userId, nextList, curCfg)
        }
    }

    fun deleteTask(taskId: String) {
        val (curTasks, curCfg) = tasksAndConfig.value
        val next = curTasks.filterNot { it.id == taskId }
        runOp("Task removed.") {
            repo.saveTasksAndConfig(userId, next, curCfg).getOrThrow()
        }
    }

    fun saveReminderConfig(cfg: com.example.util.OwnerReminderConfig) {
        val (curTasks, _) = tasksAndConfig.value
        runOp("Reminder settings saved.") {
            repo.saveTasksAndConfig(userId, curTasks, cfg).getOrThrow()
        }
    }

    fun deleteParty(partyId: String) {
        val snap = snapshot.value.parties.firstOrNull { it.id == partyId }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repo.deleteParty(userId, partyId).getOrThrow()
                if (snap != null) {
                    _events.tryEmit(GstBillingEvent.ShowUndo("Removed ${snap.name}") {
                        runOp("Restored ${snap.name}.") { repo.saveParty(userId, snap).getOrThrow() }
                    })
                } else {
                    _events.tryEmit(GstBillingEvent.ShowMessage("Party removed."))
                }
            } catch (err: Throwable) {
                _events.tryEmit(GstBillingEvent.ShowError(err.message ?: "Operation failed."))
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun saveItem(item: GstItem, onSaved: () -> Unit = {}) = runOp("Item saved.") {
        repo.saveItem(userId, item).getOrThrow()
        onSaved()
    }

    fun deleteItem(itemId: String) {
        val snap = snapshot.value.items.firstOrNull { it.id == itemId }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repo.deleteItem(userId, itemId).getOrThrow()
                if (snap != null) {
                    _events.tryEmit(GstBillingEvent.ShowUndo("Deleted ${snap.name}") {
                        runOp("Restored ${snap.name}.") { repo.saveItem(userId, snap).getOrThrow() }
                    })
                } else {
                    _events.tryEmit(GstBillingEvent.ShowMessage("Item removed."))
                }
            } catch (err: Throwable) {
                _events.tryEmit(GstBillingEvent.ShowError(err.message ?: "Operation failed."))
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun adjustStock(
        itemId: String,
        qtyDelta: Double,
        moveType: GstStockMoveType,
        note: String,
        reason: String = "",
        firmId: String = "",
        onDone: () -> Unit = {}
    ) = runOp("Stock updated.") {
        repo.adjustStock(userId, itemId, qtyDelta, moveType, note, reason, firmId).getOrThrow()
        onDone()
    }

    fun saveDocument(
        doc: GstDocument,
        firm: BusinessProfile?,
        markLinkedQuoteConverted: Boolean = false,
        onSaved: (GstDocument) -> Unit = {}
    ) = runOp("${doc.docType.label} saved.") {
        val saved = repo.saveDocument(userId, doc, firm, markLinkedQuoteConverted).getOrThrow()
        onSaved(saved)
    }

    fun cancelDocument(doc: GstDocument) = runOp("${doc.docNumber.ifBlank { doc.docType.shortLabel }} cancelled.") {
        repo.cancelDocument(userId, doc).getOrThrow()
    }

    fun duplicateDocument(doc: GstDocument, firm: BusinessProfile?, onDuplicated: (GstDocument) -> Unit = {}) {
        val today = PayrollFormatters.todayIso()
        val draft = GstTaxEngine.duplicateAsDraft(
            doc = doc,
            newDocId = "gst_${UUID.randomUUID().toString().take(10)}",
            todayIso = today,
            dueIso = addDaysIso(today, 30)
        )
        runOp("Duplicated as draft.") {
            val saved = repo.saveDocument(userId, draft, firm, markLinkedQuoteConverted = false).getOrThrow()
            onDuplicated(saved)
        }
    }

    fun deleteDocument(doc: GstDocument, firm: BusinessProfile? = null) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repo.deleteDocument(userId, doc).getOrThrow()
                val label = doc.docNumber.ifBlank { doc.docType.shortLabel }
                _events.tryEmit(GstBillingEvent.ShowUndo("Deleted $label") {
                    runOp("Restored $label.") {
                        repo.saveDocument(userId, doc, firm, markLinkedQuoteConverted = false).getOrThrow()
                    }
                })
            } catch (err: Throwable) {
                _events.tryEmit(GstBillingEvent.ShowError(err.message ?: "Operation failed."))
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun convertQuoteToInvoice(quote: GstDocument, firm: BusinessProfile?) =
        convertDocToType(quote, GstDocType.TAX_INVOICE, firm)

    fun convertDocToType(source: GstDocument, targetType: GstDocType, firm: BusinessProfile?) =
        runOp("Converted to ${targetType.label}.") {
            val today = PayrollFormatters.todayIso()
            val draft = GstTaxEngine.convertDocToType(
                src = source,
                targetType = targetType,
                newDocId = "gst_${UUID.randomUUID().toString().take(10)}",
                newNumber = "",
                issueDate = today,
                dueDate = addDaysIso(today, 30)
            )
            repo.saveDocument(userId, draft, firm, markLinkedQuoteConverted = true).getOrThrow()
        }

    fun issueCreditNote(invoice: GstDocument, firm: BusinessProfile?) = runOp("Credit Note issued.") {
        val today = PayrollFormatters.todayIso()
        val cn = GstTaxEngine.createCreditNoteFromInvoice(
            invoice = invoice,
            newDocId = "gst_${UUID.randomUUID().toString().take(10)}",
            cnNumber = "",
            issueDate = today
        )
        repo.saveDocument(userId, cn, firm, markLinkedQuoteConverted = false).getOrThrow()
    }

    // ─── Purchase Orders, Purchase Bills & Debit Notes ─────────────────────────

    fun savePurchaseOrder(po: GstPurchaseOrder, firm: BusinessProfile?, onSaved: () -> Unit = {}) =
        runOp("Purchase Order saved.") {
            repo.savePurchaseOrder(userId, po, firm).getOrThrow()
            onSaved()
        }

    fun deletePurchaseOrder(poId: String) = runOp("Purchase Order deleted.") {
        repo.deletePurchaseOrder(userId, poId).getOrThrow()
    }

    fun convertPoToPurchaseBill(po: GstPurchaseOrder, firm: BusinessProfile?) =
        runOp("Purchase Bill created & stock added.") {
            val today = PayrollFormatters.todayIso()
            val firmState = GstTaxEngine.inferStateCodeFromGstin(firm?.gstNumber.orEmpty(), "27")
            val bill = GstPurchaseBill(
                id = "pb_${UUID.randomUUID().toString().take(8)}",
                firmId = po.firmId,
                vendorId = po.vendorId,
                vendorName = po.vendorName,
                vendorGstin = po.vendorGstin,
                vendorStateCode = po.vendorStateCode,
                firmStateCode = firmState,
                isInterState = GstTaxEngine.isInterState(firmState, po.vendorStateCode),
                billDate = today,
                dueDate = addDaysIso(today, 30),
                linkedPoId = po.id,
                linkedPoNumber = po.poNumber,
                lines = po.lines,
                notes = po.notes
            )
            repo.savePurchaseBill(userId, bill, firm, markPoReceived = true).getOrThrow()
        }

    fun savePurchaseBill(bill: GstPurchaseBill, firm: BusinessProfile?, onSaved: () -> Unit = {}) =
        runOp("Purchase Bill saved & stock updated.") {
            repo.savePurchaseBill(userId, bill, firm, markPoReceived = false).getOrThrow()
            onSaved()
        }

    fun deletePurchaseBill(bill: GstPurchaseBill) = runOp("Purchase Bill deleted & stock reversed.") {
        repo.deletePurchaseBill(userId, bill).getOrThrow()
    }

    fun saveDebitNote(dn: GstDebitNote, firm: BusinessProfile?, onSaved: () -> Unit = {}) =
        runOp("Debit Note saved & stock deducted.") {
            repo.saveDebitNote(userId, dn, firm).getOrThrow()
            onSaved()
        }

    fun deleteDebitNote(dn: GstDebitNote) = runOp("Debit Note deleted & stock restored.") {
        repo.deleteDebitNote(userId, dn).getOrThrow()
    }

    // ─── Payments & Settings ───────────────────────────────────────────────────

    fun recordPayment(payment: GstPayment, onSaved: () -> Unit = {}) = runOp("Payment recorded.") {
        repo.recordPayment(userId, payment).getOrThrow()
        onSaved()
    }

    fun deletePayment(payment: GstPayment) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repo.deletePayment(userId, payment).getOrThrow()
                _events.tryEmit(GstBillingEvent.ShowUndo("Payment removed") {
                    runOp("Payment restored.") { repo.recordPayment(userId, payment).getOrThrow() }
                })
            } catch (err: Throwable) {
                _events.tryEmit(GstBillingEvent.ShowError(err.message ?: "Operation failed."))
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun saveFirmSettings(firmId: String, settings: GstFirmSettings) = runOp("Invoice & Books settings saved.") {
        repo.saveFirmSettings(userId, firmId, settings).getOrThrow()
    }

    // ─── PDF Generation, WhatsApp, Email, Print & Copy Summary ─────────────────

    fun shareDocumentPdf(context: Context, doc: GstDocument, firm: BusinessProfile?, copyLabelOverride: String? = null) {
        viewModelScope.launch {
            runCatching {
                val fs = snapshot.value.settings.forFirm(doc.firmId, firm?.gstNumber.orEmpty())
                val file = GstPdfGenerator.generateDocumentPdf(context, doc, firm, fs, copyLabelOverride)
                file to GstTaxEngine.buildInvoiceShareText(doc, firm, fs)
            }.onSuccess { (file, summary) ->
                _events.tryEmit(
                    GstBillingEvent.ShareFile(
                        file = file,
                        mimeType = "application/pdf",
                        title = doc.docNumber.ifBlank { doc.docType.label },
                        bodyText = summary
                    )
                )
            }.onFailure { err ->
                _events.tryEmit(GstBillingEvent.ShowError(err.message ?: "Could not generate PDF."))
            }
        }
    }

    fun shareWhatsAppPdf(context: Context, doc: GstDocument, firm: BusinessProfile?, copyLabelOverride: String? = null) {
        viewModelScope.launch {
            runCatching {
                val fs = snapshot.value.settings.forFirm(doc.firmId, firm?.gstNumber.orEmpty())
                val file = GstPdfGenerator.generateDocumentPdf(context, doc, firm, fs, copyLabelOverride)
                val msg = GstTaxEngine.buildInvoiceShareText(doc, firm, fs)
                Triple(file, msg, doc.partyPhone)
            }.onSuccess { (file, msg, phone) ->
                _events.tryEmit(GstBillingEvent.ShareWhatsApp(file, msg, phone))
            }.onFailure { err ->
                _events.tryEmit(GstBillingEvent.ShowError(err.message ?: "Could not prepare WhatsApp PDF."))
            }
        }
    }

    fun shareEmailPdf(context: Context, doc: GstDocument, firm: BusinessProfile?, copyLabelOverride: String? = null) {
        viewModelScope.launch {
            runCatching {
                val fs = snapshot.value.settings.forFirm(doc.firmId, firm?.gstNumber.orEmpty())
                val file = GstPdfGenerator.generateDocumentPdf(context, doc, firm, fs, copyLabelOverride)
                val subject = GstTaxEngine.buildEmailSubject(doc, firm)
                val body = GstTaxEngine.buildInvoiceShareText(doc, firm, fs)
                val email = doc.partyEmail.ifBlank {
                    snapshot.value.parties.firstOrNull { it.id == doc.partyId }?.email.orEmpty()
                }
                Triple(file, email, subject to body)
            }.onSuccess { (file, email, sb) ->
                _events.tryEmit(GstBillingEvent.ShareEmail(file, email, sb.first, sb.second))
            }.onFailure { err ->
                _events.tryEmit(GstBillingEvent.ShowError(err.message ?: "Could not prepare Email PDF."))
            }
        }
    }

    fun printDocumentPdf(context: Context, doc: GstDocument, firm: BusinessProfile?, copyLabelOverride: String? = null) {
        viewModelScope.launch {
            runCatching {
                val fs = snapshot.value.settings.forFirm(doc.firmId, firm?.gstNumber.orEmpty())
                GstPdfGenerator.generateDocumentPdf(context, doc, firm, fs, copyLabelOverride)
            }.onSuccess { file ->
                _events.tryEmit(GstBillingEvent.PrintPdf(file, doc.docNumber.ifBlank { doc.docType.label }))
            }.onFailure { err ->
                _events.tryEmit(GstBillingEvent.ShowError(err.message ?: "Could not open print preview."))
            }
        }
    }

    fun copyPaymentSummary(doc: GstDocument, firm: BusinessProfile?) {
        val fs = snapshot.value.settings.forFirm(doc.firmId, firm?.gstNumber.orEmpty())
        val text = GstTaxEngine.buildInvoiceShareText(doc, firm, fs)
        _events.tryEmit(GstBillingEvent.CopyText(doc.docNumber.ifBlank { doc.docType.label }, text))
    }

    fun sharePartyStatementPdf(context: Context, party: GstParty, firmName: String) {
        viewModelScope.launch {
            runCatching {
                val snap = snapshot.value
                val targetFirm = party.firmId
                val ledger = GstTaxEngine.computePartyLedger(
                    party = party,
                    allDocs = if (targetFirm.isBlank()) snap.documents else snap.documents.filter { it.firmId == targetFirm },
                    allPayments = if (targetFirm.isBlank()) snap.payments else snap.payments.filter { it.firmId == targetFirm },
                    allPurchases = if (targetFirm.isBlank()) snap.purchases else snap.purchases.filter { it.firmId == targetFirm },
                    allDebitNotes = if (targetFirm.isBlank()) snap.debitNotes else snap.debitNotes.filter { it.firmId == targetFirm }
                )
                val fmt = (if (targetFirm.isNotBlank()) snap.settings.byFirm[targetFirm]?.dateFormat else snap.settings.byFirm.values.firstOrNull()?.dateFormat)
                    ?.ifBlank { "dd-mon-yyyy" } ?: "dd-mon-yyyy"
                GstPdfGenerator.generatePartyStatementPdf(context, ledger, firmName, fmt)
            }.onSuccess { file ->
                _events.tryEmit(GstBillingEvent.ShareFile(file, "application/pdf", "Statement — ${party.name}"))
            }.onFailure { err ->
                _events.tryEmit(GstBillingEvent.ShowError(err.message ?: "Could not generate statement PDF."))
            }
        }
    }

    fun shareWhatsAppReminder(party: GstParty, balanceDue: Double, firmName: String) {
        val snap = snapshot.value
        val upi = if (party.firmId.isNotBlank()) snap.settings.byFirm[party.firmId]?.upiId.orEmpty() else ""
        val today = PayrollFormatters.todayIso()
        val oldestDays = snap.documents
            .filter { (party.firmId.isBlank() || it.firmId == party.firmId) && (it.partyId == party.id || it.partyName.equals(party.name, true)) && it.balanceDue > 0.5 && it.docType.tracksPayment && it.status != GstDocStatus.DRAFT && it.status != GstDocStatus.CANCELLED }
            .maxOfOrNull { GstTaxEngine.exactDaysBetween(it.dueDate.ifBlank { it.issueDate }, today) }
            ?.coerceAtLeast(0L) ?: 0L
        val msg = com.example.util.GstBridgeAndAging.buildPartyWhatsAppReminderMessage(
            partyName = party.name,
            balanceDue = balanceDue,
            firmName = firmName,
            upiId = upi,
            overdueDays = oldestDays
        )
        _events.tryEmit(GstBillingEvent.ShareText(msg, "Payment Reminder"))
    }

    fun sendOverdueWhatsAppReminder(context: Context, doc: GstDocument, firm: BusinessProfile?) {
        val fs = snapshot.value.settings.forFirm(doc.firmId, firm?.gstNumber.orEmpty())
        val firmName = firm?.companyName?.ifBlank { doc.firmName } ?: doc.firmName.ifBlank { "CrewBook" }
        val msg = com.example.util.GstBridgeAndAging.buildWhatsAppOverdueMessage(
            doc = doc,
            firmName = firmName,
            upiId = fs.upiId,
            todayIso = PayrollFormatters.todayIso()
        )
        com.example.util.GstShareHelper.openWhatsAppText(context, doc.partyPhone, msg, "Overdue Payment Reminder")
    }

    fun exportMonthlyCsv(context: Context, monthYear: String, firmId: String = "") {
        viewModelScope.launch {
            runCatching {
                val allDocs = snapshot.value.documents
                val scopedDocs = if (firmId.isBlank()) allDocs else allDocs.filter { it.firmId == firmId }
                val summary = GstTaxEngine.buildMonthlySummary(scopedDocs, monthYear, firmId)
                val csv = GstTaxEngine.buildMonthlyCsv(summary, scopedDocs)
                GstPdfGenerator.writeCsvExport(context, summary, csv)
            }.onSuccess { file ->
                _events.tryEmit(GstBillingEvent.ShareFile(file, "text/csv", "Books Export $monthYear"))
            }.onFailure { err ->
                _events.tryEmit(GstBillingEvent.ShowError(err.message ?: "CSV export failed."))
            }
        }
    }

    fun exportBackupJson(context: Context) {
        viewModelScope.launch {
            runCatching {
                val json = repo.exportBackupJson(snapshot.value)
                val outDir = File(context.cacheDir, "gst_exports").apply { mkdirs() }
                val file = File(outDir, "CrewBook_Books_Backup_${PayrollFormatters.todayIso()}.json")
                file.writeText(json)
                file
            }.onSuccess { file ->
                _events.tryEmit(GstBillingEvent.ShareFile(file, "application/json", "Books Backup JSON"))
            }.onFailure { err ->
                _events.tryEmit(GstBillingEvent.ShowError(err.message ?: "Backup export failed."))
            }
        }
    }

    fun importBackupJson(jsonText: String) = runOp("Backup restored.") {
        val count = repo.importBackupJson(userId, jsonText).getOrThrow()
        _events.tryEmit(GstBillingEvent.ShowMessage("Restored $count GST cloud shard(s)."))
    }

    fun previewFreeGstImport(
        jsonText: String,
        firms: List<BusinessProfile>,
        preferredFirmId: String = ""
    ): Result<FreeGstImportPlan> = runCatching {
        FreeGstBillingImporter.previewAndMap(
            jsonText = jsonText,
            existing = snapshot.value,
            firms = firms,
            preferredFirmId = preferredFirmId
        )
    }

    fun commitFreeGstImport(plan: FreeGstImportPlan, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            runCatching {
                repo.importFreeGstPlan(userId, plan).getOrThrow()
            }.onSuccess {
                val updPart = if (plan.docsUpdated > 0) ", enriched ${plan.docsUpdated}" else ""
                val nextNo = plan.nextInvoiceNumber.ifBlank { "#${plan.nextInvoiceSeq}" }
                val bankPart = if (plan.openingBankBalance > 0.0) " Bank ${PayrollFormatters.formatInr(plan.openingBankBalance)}." else ""
                _events.tryEmit(
                    GstBillingEvent.ShowMessage(
                        "Imported ${plan.docsAdded} bill(s)$updPart. Next: $nextNo.$bankPart"
                    )
                )
                onDone()
            }.onFailure { err ->
                _events.tryEmit(GstBillingEvent.ShowError(err.message ?: "Import failed."))
            }
            _isBusy.value = false
        }
    }

    private fun runOp(successMsg: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            runCatching { block() }
                .onSuccess { _events.tryEmit(GstBillingEvent.ShowMessage(successMsg)) }
                .onFailure { err -> _events.tryEmit(GstBillingEvent.ShowError(err.message ?: "Action failed.")) }
            _isBusy.value = false
        }
    }

    companion object {
        fun addDaysIso(isoDate: String, days: Int): String = runCatching {
            val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            val cal = java.util.Calendar.getInstance()
            cal.time = sdf.parse(isoDate) ?: return isoDate
            cal.add(java.util.Calendar.DAY_OF_MONTH, days)
            sdf.format(cal.time)
        }.getOrDefault(isoDate)
    }
}
