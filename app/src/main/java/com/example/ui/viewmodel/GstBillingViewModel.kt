package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firestore.GstBillingRepository
import com.example.data.model.BusinessProfile
import com.example.data.model.GstBillingSnapshot
import com.example.data.model.GstDocStatus
import com.example.data.model.GstDocType
import com.example.data.model.GstDocument
import com.example.data.model.GstFirmSettings
import com.example.data.model.GstItem
import com.example.data.model.GstParty
import com.example.data.model.GstPayment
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
    data class ShareFile(val file: File, val mimeType: String, val title: String) : GstBillingEvent
    data class ShareText(val text: String, val title: String) : GstBillingEvent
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
    val aging60Plus: Double = 0.0
)

class GstBillingViewModel(
    private val userId: String,
    private val repo: GstBillingRepository
) : ViewModel() {

    val snapshot: StateFlow<GstBillingSnapshot> = repo.observeSnapshot(userId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GstBillingSnapshot())

    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _events = MutableSharedFlow<GstBillingEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<GstBillingEvent> = _events.asSharedFlow()

    fun selectTab(index: Int) {
        _selectedTab.value = index.coerceIn(0, 4)
    }

    fun computeKpis(snap: GstBillingSnapshot): GstKpiStats {
        val today = PayrollFormatters.todayIso()
        val currentFy = GstTaxEngine.financialYearKey(today)
        val billedDocs = snap.documents.filter {
            it.status != GstDocStatus.DRAFT &&
                it.status != GstDocStatus.CANCELLED &&
                (it.docType == GstDocType.TAX_INVOICE || it.docType == GstDocType.BILL_OF_SUPPLY)
        }
        val fyDocs = billedDocs.filter { it.fyKey.ifBlank { GstTaxEngine.financialYearKey(it.issueDate) } == currentFy }
        val cnFy = snap.documents.filter {
            it.status != GstDocStatus.DRAFT &&
                it.status != GstDocStatus.CANCELLED &&
                it.docType == GstDocType.CREDIT_NOTE &&
                it.fyKey.ifBlank { GstTaxEngine.financialYearKey(it.issueDate) } == currentFy
        }.sumOf { it.grandTotal }

        val totalBilled = GstTaxEngine.round2((fyDocs.sumOf { it.grandTotal } - cnFy).coerceAtLeast(0.0))
        val collected = GstTaxEngine.round2(fyDocs.sumOf { it.paidAmount })
        val outstanding = GstTaxEngine.round2(billedDocs.sumOf { it.balanceDue })
        val overdueCount = billedDocs.count { it.status == GstDocStatus.OVERDUE && it.balanceDue > 0.5 }
        val lowStockCount = snap.items.count { it.isLowStock }

        var a0 = 0.0
        var a31 = 0.0
        var a60 = 0.0
        billedDocs.filter { it.balanceDue > 0.5 }.forEach { d ->
            val age = GstTaxEngine.exactDaysBetween(d.dueDate.ifBlank { d.issueDate }, today).coerceAtLeast(0L)
            when {
                age <= 30L -> a0 += d.balanceDue
                age <= 60L -> a31 += d.balanceDue
                else -> a60 += d.balanceDue
            }
        }
        return GstKpiStats(
            totalBilledFy = totalBilled,
            totalCollectedFy = collected,
            outstanding = outstanding,
            overdueCount = overdueCount,
            lowStockCount = lowStockCount,
            collectionRatio = if (totalBilled > 0.0) (collected / totalBilled).toFloat().coerceIn(0f, 1f) else 0f,
            aging0To30 = GstTaxEngine.round2(a0),
            aging31To60 = GstTaxEngine.round2(a31),
            aging60Plus = GstTaxEngine.round2(a60)
        )
    }

    fun saveParty(party: GstParty, onSaved: () -> Unit = {}) = runOp("Party saved.") {
        repo.saveParty(userId, party).getOrThrow()
        onSaved()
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

    fun adjustStock(itemId: String, qtyDelta: Double, moveType: GstStockMoveType, note: String, onDone: () -> Unit = {}) =
        runOp("Stock updated.") {
            repo.adjustStock(userId, itemId, qtyDelta, moveType, note).getOrThrow()
            onDone()
        }

    fun saveDocument(
        doc: GstDocument,
        firm: BusinessProfile?,
        markLinkedQuoteConverted: Boolean = false,
        onSaved: (GstDocument) -> Unit = {}
    ) = runOp("Document saved.") {
        val saved = repo.saveDocument(userId, doc, firm, markLinkedQuoteConverted).getOrThrow()
        onSaved(saved)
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

    fun convertQuoteToInvoice(quote: GstDocument, firm: BusinessProfile?) = runOp("Converted to Tax Invoice.") {
        val today = PayrollFormatters.todayIso()
        val draft = GstTaxEngine.convertQuotationToInvoice(
            quote = quote,
            newDocId = "gst_${UUID.randomUUID().toString().take(10)}",
            invoiceNumber = "",
            issueDate = today,
            dueDate = addDaysIso(today, 30)
        )
        repo.saveDocument(userId, draft, firm, markLinkedQuoteConverted = true).getOrThrow()
    }

    fun issueCreditNote(invoice: GstDocument, firm: BusinessProfile?) = runOp("Credit Note issued & stock reversed.") {
        val today = PayrollFormatters.todayIso()
        val cn = GstTaxEngine.createCreditNoteFromInvoice(
            invoice = invoice,
            newDocId = "gst_${UUID.randomUUID().toString().take(10)}",
            cnNumber = "",
            issueDate = today
        )
        repo.saveDocument(userId, cn, firm, markLinkedQuoteConverted = false).getOrThrow()
    }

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

    fun saveFirmSettings(firmId: String, settings: GstFirmSettings) = runOp("GST settings saved.") {
        repo.saveFirmSettings(userId, firmId, settings).getOrThrow()
    }

    fun shareDocumentPdf(context: Context, doc: GstDocument, firm: BusinessProfile?) {
        viewModelScope.launch {
            runCatching {
                val fs = snapshot.value.settings.forFirm(doc.firmId, firm?.gstNumber.orEmpty())
                GstPdfGenerator.generateDocumentPdf(context, doc, firm, fs)
            }.onSuccess { file ->
                _events.tryEmit(GstBillingEvent.ShareFile(file, "application/pdf", doc.docNumber.ifBlank { doc.docType.label }))
            }.onFailure { err ->
                _events.tryEmit(GstBillingEvent.ShowError(err.message ?: "Could not generate PDF."))
            }
        }
    }

    fun sharePartyStatementPdf(context: Context, party: GstParty, firmName: String) {
        viewModelScope.launch {
            runCatching {
                val snap = snapshot.value
                val ledger = GstTaxEngine.computePartyLedger(party, snap.documents, snap.payments)
                GstPdfGenerator.generatePartyStatementPdf(context, ledger, firmName)
            }.onSuccess { file ->
                _events.tryEmit(GstBillingEvent.ShareFile(file, "application/pdf", "Statement — ${party.name}"))
            }.onFailure { err ->
                _events.tryEmit(GstBillingEvent.ShowError(err.message ?: "Could not generate statement PDF."))
            }
        }
    }

    fun shareWhatsAppReminder(party: GstParty, balanceDue: Double, firmName: String) {
        val amt = PayrollFormatters.formatInr(balanceDue, showDecimals = true)
        val msg = "Hello ${party.name},\n\nFriendly payment reminder from $firmName: your current outstanding balance is $amt.\n\nPlease share payment confirmation once settled. Thank you!"
        _events.tryEmit(GstBillingEvent.ShareText(msg, "Payment Reminder"))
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
                _events.tryEmit(GstBillingEvent.ShareFile(file, "text/csv", "GST Summary $monthYear"))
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
                val file = File(outDir, "CrewBook_GST_Backup_${PayrollFormatters.todayIso()}.json")
                file.writeText(json)
                file
            }.onSuccess { file ->
                _events.tryEmit(GstBillingEvent.ShareFile(file, "application/json", "GST Backup JSON"))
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
                _events.tryEmit(
                    GstBillingEvent.ShowMessage(
                        "Imported ${plan.docsAdded} invoice(s), ${plan.partiesAdded} party(s), ${plan.itemsAdded} item(s). Next INV #${plan.nextInvoiceSeq}."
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
