package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AssignmentReturn
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultFirms
import com.example.data.model.GstBillingSnapshot
import com.example.data.model.GstDocStatus
import com.example.data.model.GstDocType
import com.example.data.model.GstDocument
import com.example.data.model.GstFirmBusinessType
import com.example.data.model.GstItem
import com.example.data.model.GstParty
import com.example.data.model.GstPayment
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySlip
import com.example.ui.components.AnimatedCurrencyText
import com.example.ui.components.CategoryIconTile
import com.example.ui.components.CategoryTone
import com.example.ui.components.CompactEmptyState
import com.example.ui.components.FlagshipConfirmDialog
import com.example.ui.components.ProgressRing
import com.example.ui.components.PulsingStatusDot
import com.example.ui.components.ShimmerListSkeleton
import com.example.ui.components.rememberCrewBookHaptics
import com.example.ui.theme.JetBrainsMono
import com.example.ui.viewmodel.GstBillingViewModel
import com.example.ui.viewmodel.GstKpiStats
import com.example.util.GstTaxEngine

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GstBillingScreen(
    viewModel: GstBillingViewModel,
    snapshot: GstBillingSnapshot,
    selectedTab: Int,
    firms: List<BusinessProfile>,
    salarySlips: List<SalarySlip>,
    currentMonthKey: String,
    isBusy: Boolean,
    pendingDraft: GstDocument? = null,
    onConsumePendingDraft: () -> Unit = {},
    onAddFirm: (BusinessProfile, com.example.data.model.GstFirmSettings, () -> Unit) -> Unit = { _, _, done -> done() }
) {
    val context = LocalContext.current
    val haptics = rememberCrewBookHaptics()
    var activeFirmId by remember(snapshot.settings.defaultFirmId, firms) {
        mutableStateOf(
            firms.firstOrNull { it.id == snapshot.settings.defaultFirmId }?.id
                ?: firms.firstOrNull()?.id
                ?: DefaultFirms.UTILITY_ID
        )
    }
    val activeFirm = remember(firms, activeFirmId) {
        firms.firstOrNull { it.id == activeFirmId } ?: firms.firstOrNull()
    }
    val firmSettings = remember(snapshot.settings, activeFirmId, activeFirm) {
        snapshot.settings.forFirm(activeFirmId, activeFirm?.gstNumber.orEmpty())
    }
    val isTrader = firmSettings.isTrader
    val kpis = remember(snapshot, activeFirmId) { viewModel.computeKpis(snapshot, activeFirmId) }

    val tabLabels = remember(isTrader) {
        listOf("Invoices", "Parties", if (isTrader) "Items & Stock" else "Services", "Books", "Settings")
    }

    var editingDoc by remember { mutableStateOf<GstDocument?>(null) }
    var showDocEditor by remember { mutableStateOf(false) }
    var editingParty by remember { mutableStateOf<GstParty?>(null) }
    var showPartyEditor by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<GstItem?>(null) }
    var showItemEditor by remember { mutableStateOf(false) }
    var payingDoc by remember { mutableStateOf<GstDocument?>(null) }
    var showPaymentDialog by remember { mutableStateOf(false) }
    var deletingDoc by remember { mutableStateOf<GstDocument?>(null) }
    var cancellingDoc by remember { mutableStateOf<GstDocument?>(null) }
    var convertingPair by remember { mutableStateOf<Pair<GstDocument, GstDocType>?>(null) }
    var issuingCnInvoice by remember { mutableStateOf<GstDocument?>(null) }
    var deletingParty by remember { mutableStateOf<GstParty?>(null) }
    var deletingItem by remember { mutableStateOf<GstItem?>(null) }
    var deletingPayment by remember { mutableStateOf<GstPayment?>(null) }
    var showAddFirmDialog by remember { mutableStateOf(false) }
    val unassignedCount = remember(snapshot) { viewModel.countUnassigned(snapshot) }

    androidx.compose.runtime.LaunchedEffect(pendingDraft) {
        if (pendingDraft != null) {
            if (pendingDraft.firmId.isNotBlank()) activeFirmId = pendingDraft.firmId
            editingDoc = pendingDraft
            showDocEditor = true
            onConsumePendingDraft()
        }
    }

    val launchNewDoc: (GstDocType) -> Unit = { type ->
        val today = PayrollFormatters.todayIso()
        editingDoc = GstDocument(
            docType = type,
            firmId = activeFirm?.id ?: DefaultFirms.UTILITY_ID,
            firmName = activeFirm?.companyName.orEmpty(),
            firmGstin = activeFirm?.gstNumber.orEmpty(),
            firmStateCode = firmSettings.stateCode,
            issueDate = today,
            dueDate = GstBillingViewModel.addDaysIso(today, 30),
            status = GstDocStatus.SENT
        )
        showDocEditor = true
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            GstHeroCard(
                kpis = kpis,
                fyKey = GstTaxEngine.financialYearKey(PayrollFormatters.todayIso()),
                isLoaded = snapshot.isLoaded,
                firms = firms,
                activeFirm = activeFirm,
                isTrader = isTrader,
                onSelectFirm = { activeFirmId = it.id },
                onAddFirmClick = { showAddFirmDialog = true },
                onToggleBusinessType = {
                    val next = if (isTrader) GstFirmBusinessType.SERVICE_PROVIDER else GstFirmBusinessType.TRADER
                    viewModel.toggleFirmBusinessType(activeFirmId, activeFirm, next)
                }
            )

            if (snapshot.isLoaded && unassignedCount > 0 && activeFirm != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "$unassignedCount legacy record(s) have no firm assigned.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        androidx.compose.material3.TextButton(
                            enabled = !isBusy,
                            onClick = { viewModel.assignUnassignedToFirm(activeFirm.id, activeFirm.companyName) },
                            modifier = Modifier.testTag("gst_assign_unassigned_btn")
                        ) {
                            Text("Assign to ${activeFirm.shortCode.ifBlank { activeFirm.companyName.take(10) }}", maxLines = 1)
                        }
                    }
                }
            }

            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 12.dp,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                tabLabels.forEachIndexed { idx, label ->
                    val badge = when (idx) {
                        0 -> if (kpis.overdueCount > 0) " (${kpis.overdueCount})" else ""
                        2 -> if (isTrader && kpis.lowStockCount > 0) " (${kpis.lowStockCount})" else ""
                        else -> ""
                    }
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { haptics.tap(); viewModel.selectTab(idx) },
                        modifier = Modifier.testTag("gst_tab_$idx"),
                        text = {
                            Text(
                                text = label + badge,
                                fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (!snapshot.isLoaded) {
                ShimmerListSkeleton(count = 5, modifier = Modifier.weight(1f).padding(16.dp))
            } else AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                modifier = Modifier.weight(1f),
                label = "gst_tab_content"
            ) { tab ->
                when (tab) {
                    0 -> GstDocsTab(
                        snapshot = snapshot,
                        firms = firms,
                        activeFirmId = activeFirmId,
                        onNewDoc = launchNewDoc,
                        onEditDoc = { editingDoc = it; showDocEditor = true },
                        onDeleteDoc = { deletingDoc = it },
                        onCancelDoc = { cancellingDoc = it },
                        onSharePdf = { d -> viewModel.shareDocumentPdf(context, d, firms.firstOrNull { it.id == d.firmId } ?: activeFirm) },
                        onShareWhatsApp = { d -> viewModel.shareWhatsAppPdf(context, d, firms.firstOrNull { it.id == d.firmId } ?: activeFirm) },
                        onShareEmail = { d -> viewModel.shareEmailPdf(context, d, firms.firstOrNull { it.id == d.firmId } ?: activeFirm) },
                        onPrintPdf = { d -> viewModel.printDocumentPdf(context, d, firms.firstOrNull { it.id == d.firmId } ?: activeFirm) },
                        onCopySummary = { d -> viewModel.copyPaymentSummary(d, firms.firstOrNull { it.id == d.firmId } ?: activeFirm) },
                        onRecordPayment = { d -> payingDoc = d; showPaymentDialog = true },
                        onConvert = { doc, targetType -> convertingPair = doc to targetType },
                        onIssueCreditNote = { inv -> issuingCnInvoice = inv },
                        onDuplicateDoc = { src ->
                            val today = PayrollFormatters.todayIso()
                            editingDoc = com.example.util.GstBridgeAndAging.cloneInvoiceForNextCycle(
                                src = src,
                                todayIso = today,
                                fallbackDueDays = 30
                            )
                            showDocEditor = true
                        },
                        onOverdueReminder = { d ->
                            viewModel.sendOverdueWhatsAppReminder(context, d, firms.firstOrNull { it.id == d.firmId } ?: activeFirm)
                        }
                    )
                    1 -> GstPartiesTab(
                        snapshot = snapshot,
                        activeFirmId = activeFirmId,
                        firmName = activeFirm?.companyName ?: "CrewBook",
                        onAddParty = { editingParty = null; showPartyEditor = true },
                        onEditParty = { editingParty = it; showPartyEditor = true },
                        onDeleteParty = { deletingParty = it },
                        onShareStatementPdf = { p -> viewModel.sharePartyStatementPdf(context, p, activeFirm?.companyName ?: "CrewBook") },
                        onWhatsAppReminder = { p, bal -> viewModel.shareWhatsAppReminder(p, bal, activeFirm?.companyName ?: "CrewBook") },
                        onSyncFromInvoices = { viewModel.syncPartiesAndItemsFromDocs(activeFirmId) }
                    )
                    2 -> GstItemsTab(
                        snapshot = snapshot,
                        activeFirm = activeFirm,
                        isTrader = isTrader,
                        isBusy = isBusy,
                        onAddItem = { editingItem = null; showItemEditor = true },
                        onEditItem = { editingItem = it; showItemEditor = true },
                        onDeleteItem = { deletingItem = it },
                        onSyncFromInvoices = { viewModel.syncPartiesAndItemsFromDocs(activeFirmId) },
                        onAdjustStock = { itemId, delta, moveType, note, reason ->
                            viewModel.adjustStock(itemId, delta, moveType, note, reason, activeFirmId)
                        },
                        onSavePo = { po, done -> viewModel.savePurchaseOrder(po, activeFirm, done) },
                        onDeletePo = { po -> viewModel.deletePurchaseOrder(po.id) },
                        onConvertPo = { po -> viewModel.convertPoToPurchaseBill(po, activeFirm) },
                        onSavePurchase = { bill, done -> viewModel.savePurchaseBill(bill, activeFirm, done) },
                        onDeletePurchase = { bill -> viewModel.deletePurchaseBill(bill) },
                        onSaveDebitNote = { dn, done -> viewModel.saveDebitNote(dn, activeFirm, done) },
                        onDeleteDebitNote = { dn -> viewModel.deleteDebitNote(dn) }
                    )
                    3 -> GstPaymentsTab(
                        snapshot = snapshot,
                        kpis = kpis,
                        activeFirmId = activeFirmId,
                        onRecordPayment = { payingDoc = null; showPaymentDialog = true },
                        onDeletePayment = { deletingPayment = it },
                        onSendOverdueReminder = { doc ->
                            viewModel.sendOverdueWhatsAppReminder(context, doc, firms.firstOrNull { it.id == doc.firmId } ?: activeFirm)
                        }
                    )
                    4 -> GstSummarySettingsTab(
                        snapshot = snapshot,
                        firms = firms,
                        initialFirmId = activeFirmId,
                        initialMonth = currentMonthKey,
                        onAddFirmClick = { showAddFirmDialog = true },
                        onSaveFirmSettings = { firmId, fs -> viewModel.saveFirmSettings(firmId, fs) },
                        onExportCsv = { m, fId -> viewModel.exportMonthlyCsv(context, m, fId) },
                        onExportBackup = { viewModel.exportBackupJson(context) },
                        onImportBackup = { json -> viewModel.importBackupJson(json) },
                        onPreviewFreeGstImport = { json, fId -> viewModel.previewFreeGstImport(json, firms, fId) },
                        onCommitFreeGstImport = { plan, done -> viewModel.commitFreeGstImport(plan, done) }
                    )
                }
            }
        }

        if (selectedTab in 0..3) {
            FloatingActionButton(
                onClick = {
                    haptics.tap()
                    when (selectedTab) {
                        0 -> launchNewDoc(GstDocType.TAX_INVOICE)
                        1 -> { editingParty = null; showPartyEditor = true }
                        2 -> { editingItem = null; showItemEditor = true }
                        3 -> { payingDoc = null; showPaymentDialog = true }
                    }
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("gst_primary_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add new billing record")
            }
        }
    }

    if (showDocEditor && editingDoc != null) {
        GstDocEditorDialog(
            initialDoc = editingDoc!!,
            firms = firms,
            parties = snapshot.parties,
            items = snapshot.items,
            settings = snapshot.settings,
            salarySlips = salarySlips,
            currentMonthKey = currentMonthKey,
            isBusy = isBusy,
            onDismiss = { showDocEditor = false },
            onSave = { doc, firm ->
                viewModel.saveDocument(doc, firm) { showDocEditor = false }
            },
            onSaveAndShare = { doc, firm ->
                viewModel.saveDocument(doc, firm) { saved ->
                    showDocEditor = false
                    viewModel.shareDocumentPdf(context, saved, firm)
                }
            }
        )
    }

    if (showPartyEditor) {
        GstPartyEditorDialog(
            initial = editingParty,
            firmId = editingParty?.firmId?.ifBlank { activeFirmId } ?: activeFirmId,
            isBusy = isBusy,
            onDismiss = { showPartyEditor = false },
            onSave = { p -> viewModel.saveParty(p) { showPartyEditor = false } }
        )
    }

    if (showAddFirmDialog) {
        AddFirmDialog(
            existingFirmIds = firms.map { it.id }.toSet(),
            isBusy = isBusy,
            onDismiss = { showAddFirmDialog = false },
            onCreateFirm = { profile, fs ->
                onAddFirm(profile, fs) {
                    activeFirmId = profile.id
                    showAddFirmDialog = false
                }
            }
        )
    }

    if (showItemEditor) {
        GstItemEditorDialog(
            initial = editingItem,
            isTrader = isTrader,
            firmId = activeFirmId,
            isBusy = isBusy,
            onDismiss = { showItemEditor = false },
            onSave = { item -> viewModel.saveItem(item) { showItemEditor = false } }
        )
    }

    if (showPaymentDialog) {
        GstPaymentDialog(
            parties = snapshot.parties,
            documents = snapshot.documents,
            prefillDoc = payingDoc,
            defaultFirmId = activeFirm?.id ?: DefaultFirms.UTILITY_ID,
            isBusy = isBusy,
            onDismiss = { showPaymentDialog = false },
            onSave = { pay -> viewModel.recordPayment(pay) { showPaymentDialog = false } }
        )
    }

    deletingDoc?.let { target ->
        val linkedPays = snapshot.payments.filter { it.docId == target.id }
        val orphanNote = if (linkedPays.isNotEmpty()) {
            " Note: ${linkedPays.size} linked payment(s) (${PayrollFormatters.formatInr(linkedPays.sumOf { it.amount })}) remain on-account."
        } else ""
        FlagshipConfirmDialog(
            title = "Delete ${target.docType.shortLabel}?",
            message = "Remove ${target.docNumber.ifBlank { "this draft" }} from your register.",
            detail = "Any deducted stock restores automatically. You can undo right after.$orphanNote",
            confirmLabel = "Delete",
            isDanger = true,
            onConfirm = {
                viewModel.deleteDocument(target, firms.firstOrNull { it.id == target.firmId } ?: activeFirm)
                deletingDoc = null
            },
            onDismiss = { deletingDoc = null }
        )
    }

    cancellingDoc?.let { target ->
        FlagshipConfirmDialog(
            title = "Cancel ${target.docNumber.ifBlank { target.docType.shortLabel }}?",
            message = "Keeps the document number intact with a CANCELLED watermark on PDF.",
            detail = "Any stock deducted from this document is restored automatically.",
            confirmLabel = "Cancel Bill",
            isDanger = true,
            onConfirm = {
                viewModel.cancelDocument(target)
                cancellingDoc = null
            },
            onDismiss = { cancellingDoc = null }
        )
    }

    convertingPair?.let { (source, targetType) ->
        FlagshipConfirmDialog(
            title = "Convert to ${targetType.shortLabel}?",
            message = "Convert ${source.docNumber.ifBlank { source.docType.shortLabel }} for ${source.partyName} (${PayrollFormatters.formatInr(source.grandTotal)}) into a numbered ${targetType.label}.",
            confirmLabel = "Convert",
            onConfirm = {
                viewModel.convertDocToType(source, targetType, firms.firstOrNull { it.id == source.firmId } ?: activeFirm)
                convertingPair = null
            },
            onDismiss = { convertingPair = null }
        )
    }

    issuingCnInvoice?.let { inv ->
        FlagshipConfirmDialog(
            title = "Issue Credit Note?",
            message = "Create a Credit Note for ${inv.partyName} (${PayrollFormatters.formatInr(inv.grandTotal)}) linked to ${inv.docNumber}.",
            confirmLabel = "Issue CN",
            onConfirm = {
                viewModel.issueCreditNote(inv, firms.firstOrNull { it.id == inv.firmId } ?: activeFirm)
                issuingCnInvoice = null
            },
            onDismiss = { issuingCnInvoice = null }
        )
    }

    deletingParty?.let { party ->
        FlagshipConfirmDialog(
            title = "Remove ${party.name}?",
            message = "Past invoices keep their saved snapshot name, while this party leaves your directory.",
            confirmLabel = "Remove",
            isDanger = true,
            onConfirm = { viewModel.deleteParty(party.id); deletingParty = null },
            onDismiss = { deletingParty = null }
        )
    }

    deletingItem?.let { item ->
        FlagshipConfirmDialog(
            title = "Delete ${item.name}?",
            message = "Removes this item from your catalog.",
            confirmLabel = "Delete",
            isDanger = true,
            onConfirm = { viewModel.deleteItem(item.id); deletingItem = null },
            onDismiss = { deletingItem = null }
        )
    }

    deletingPayment?.let { payment ->
        FlagshipConfirmDialog(
            title = "Remove Payment Entry?",
            message = "Delete ${PayrollFormatters.formatInr(payment.amount)} payment for ${payment.partyName}?",
            confirmLabel = "Remove",
            isDanger = true,
            onConfirm = { viewModel.deletePayment(payment); deletingPayment = null },
            onDismiss = { deletingPayment = null }
        )
    }
}

@Composable
private fun GstHeroCard(
    kpis: GstKpiStats,
    fyKey: String,
    isLoaded: Boolean,
    firms: List<BusinessProfile>,
    activeFirm: BusinessProfile?,
    isTrader: Boolean,
    onSelectFirm: (BusinessProfile) -> Unit,
    onAddFirmClick: () -> Unit = {},
    onToggleBusinessType: () -> Unit
) {
    var firmMenu by remember { mutableStateOf(false) }
    val gradient = Brush.linearGradient(
        listOf(
            com.example.ui.theme.SlateNavyDark,
            com.example.ui.theme.SlateNavy,
            com.example.ui.theme.SlateNavyLight
        )
    )
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent
    ) {
        Box(modifier = Modifier.background(gradient).padding(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Firm Switcher + Service/Trader Mode Pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier.clickable { firmMenu = true }.testTag("gst_hero_firm_switcher")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Rounded.Business, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                Text(
                                    activeFirm?.shortCode?.ifBlank { activeFirm.companyName.take(16) } ?: "Firm",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                        DropdownMenu(expanded = firmMenu, onDismissRequest = { firmMenu = false }) {
                            firms.forEach { f ->
                                DropdownMenuItem(
                                    text = { Text(f.companyName) },
                                    onClick = { onSelectFirm(f); firmMenu = false }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("+ Add New Firm", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) },
                                leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = { firmMenu = false; onAddFirmClick() }
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = if (isTrader) 0.28f else 0.16f),
                        modifier = Modifier.clickable(onClick = onToggleBusinessType).testTag("gst_firm_type_pill")
                    ) {
                        Text(
                            if (isTrader) "Trader · Stock ON" else "Service · Clean",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PulsingStatusDot(color = Color.White.copy(alpha = if (isLoaded) 0.95f else 0.6f), size = 7.dp)
                            Text(
                                "INVOICES & BOOKS · FY $fyKey",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        AnimatedCurrencyText(
                            targetAmount = kpis.totalBilledFy,
                            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMono),
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Column {
                                Text("Due", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                                Text(
                                    PayrollFormatters.formatInr(kpis.outstanding),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column {
                                Text("Collected", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                                Text(
                                    PayrollFormatters.formatInr(kpis.totalCollectedFy),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    ProgressRing(
                        progress = kpis.collectionRatio,
                        size = 62.dp,
                        strokeWidth = 6.dp,
                        activeColor = Color.White,
                        trackColor = Color.White.copy(alpha = 0.22f),
                        centerText = "${(kpis.collectionRatio * 100).toInt()}%",
                        centerTextColor = Color.White,
                        subtitle = "Paid",
                        subtitleColor = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

@Composable
private fun GstDocsTab(
    snapshot: GstBillingSnapshot,
    firms: List<BusinessProfile>,
    activeFirmId: String,
    onNewDoc: (GstDocType) -> Unit,
    onEditDoc: (GstDocument) -> Unit,
    onDeleteDoc: (GstDocument) -> Unit,
    onCancelDoc: (GstDocument) -> Unit,
    onSharePdf: (GstDocument) -> Unit,
    onShareWhatsApp: (GstDocument) -> Unit,
    onShareEmail: (GstDocument) -> Unit,
    onPrintPdf: (GstDocument) -> Unit,
    onCopySummary: (GstDocument) -> Unit,
    onRecordPayment: (GstDocument) -> Unit,
    onConvert: (GstDocument, GstDocType) -> Unit,
    onIssueCreditNote: (GstDocument) -> Unit,
    onDuplicateDoc: (GstDocument) -> Unit,
    onOverdueReminder: (GstDocument) -> Unit = {}
) {
    var search by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf<GstDocType?>(null) }
    var showMoreTypes by remember { mutableStateOf(false) }

    val filtered = remember(snapshot.documents, search, typeFilter, activeFirmId) {
        snapshot.documents.filter { d ->
            val matchFirm = activeFirmId.isBlank() || d.firmId == activeFirmId
            val matchType = typeFilter == null || d.docType == typeFilter
            val q = search.trim().lowercase()
            val matchQ = q.isEmpty() ||
                d.docNumber.lowercase().contains(q) ||
                d.partyName.lowercase().contains(q) ||
                d.workDetails.lowercase().contains(q) ||
                d.siteLocation.lowercase().contains(q)
            matchFirm && matchType && matchQ
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Core 4 doc types always visible for all firms + expandable SO/Proforma/CN
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val shownTypes = if (showMoreTypes) GstDocType.entries else GstDocType.CORE_TYPES
            shownTypes.forEach { t ->
                FilterChip(
                    selected = typeFilter == t,
                    onClick = { typeFilter = if (typeFilter == t) null else t },
                    label = { Text(t.shortLabel, maxLines = 1) },
                    modifier = Modifier.testTag("gst_filter_${t.name.lowercase()}")
                )
            }
            FilterChip(
                selected = showMoreTypes,
                onClick = { showMoreTypes = !showMoreTypes },
                label = { Text(if (showMoreTypes) "Less" else "+ SO / Est / CN", maxLines = 1) },
                modifier = Modifier.testTag("gst_filter_more_types")
            )
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search invoice no., party, or work details") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).testTag("gst_docs_search")
        )
        Spacer(Modifier.height(8.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                CompactEmptyState(
                    icon = Icons.Rounded.ReceiptLong,
                    title = "No bills for this firm yet",
                    subtitle = "Create a Tax Invoice, Bill of Supply, Quotation, or Delivery Challan — or import your Free-GST-Billing backup in Settings.",
                    tone = CategoryTone.INDIGO,
                    actionLabel = "Create Tax Invoice",
                    actionTestTag = "gst_empty_create_invoice",
                    onAction = { onNewDoc(GstDocType.TAX_INVOICE) }
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { doc ->
                    GstDocCard(
                        doc = doc,
                        firmName = firms.firstOrNull { it.id == doc.firmId }?.companyName ?: doc.firmName,
                        onEdit = { onEditDoc(doc) },
                        onDelete = { onDeleteDoc(doc) },
                        onCancel = { onCancelDoc(doc) },
                        onSharePdf = { onSharePdf(doc) },
                        onShareWhatsApp = { onShareWhatsApp(doc) },
                        onShareEmail = { onShareEmail(doc) },
                        onPrintPdf = { onPrintPdf(doc) },
                        onCopySummary = { onCopySummary(doc) },
                        onRecordPayment = { onRecordPayment(doc) },
                        onConvert = { target -> onConvert(doc, target) },
                        onIssueCreditNote = { onIssueCreditNote(doc) },
                        onDuplicate = { onDuplicateDoc(doc) },
                        onOverdueReminder = { onOverdueReminder(doc) }
                    )
                }
            }
        }
    }
}

@Composable
private fun GstDocCard(
    doc: GstDocument,
    firmName: String,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
    onSharePdf: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onShareEmail: () -> Unit,
    onPrintPdf: () -> Unit,
    onCopySummary: () -> Unit,
    onRecordPayment: () -> Unit,
    onConvert: (GstDocType) -> Unit,
    onIssueCreditNote: () -> Unit,
    onDuplicate: () -> Unit,
    onOverdueReminder: () -> Unit = {}
) {
    var moreMenu by remember { mutableStateOf(false) }
    val isCancelled = doc.status == GstDocStatus.CANCELLED
    val statusColor = when (doc.status) {
        GstDocStatus.PAID -> MaterialTheme.colorScheme.primary
        GstDocStatus.OVERDUE, GstDocStatus.CANCELLED -> MaterialTheme.colorScheme.error
        GstDocStatus.PARTIAL -> MaterialTheme.colorScheme.tertiary
        GstDocStatus.CONVERTED -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val tone = when (doc.docType) {
        GstDocType.TAX_INVOICE -> CategoryTone.EMERALD
        GstDocType.QUOTATION, GstDocType.PROFORMA -> CategoryTone.INDIGO
        GstDocType.SALES_ORDER -> CategoryTone.SKY
        GstDocType.BILL_OF_SUPPLY -> CategoryTone.AMBER
        GstDocType.CREDIT_NOTE -> CategoryTone.ROSE
        GstDocType.DELIVERY_CHALLAN -> CategoryTone.SKY
    }
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onEdit).testTag("gst_doc_card_${doc.id}"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CategoryIconTile(icon = Icons.Rounded.Description, tone = tone, size = 40.dp, iconSize = 20.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            doc.docNumber.ifBlank { "DRAFT" },
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMono,
                                textDecoration = if (isCancelled) TextDecoration.LineThrough else TextDecoration.None
                            ),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(shape = RoundedCornerShape(6.dp), color = statusColor.copy(alpha = 0.14f)) {
                            Text(
                                doc.status.label,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Text(
                        "${doc.partyName} · ${doc.docType.shortLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val taxTag = when {
                        doc.totalTax <= 0.001 -> ""
                        doc.isInterState -> " · IGST"
                        doc.isIntraUt -> " · CGST+UTGST"
                        else -> " · CGST+SGST"
                    }
                    val subInfo = doc.workDetails.ifBlank { firmName }
                    Text(
                        "${GstTaxEngine.formatDisplayDate(doc.issueDate)}${if (subInfo.isNotBlank()) " · $subInfo" else ""}$taxTag",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        PayrollFormatters.formatInr(doc.grandTotal),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMono,
                            textDecoration = if (isCancelled) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        fontWeight = FontWeight.Bold
                    )
                    if (!isCancelled && doc.docType.tracksPayment && doc.balanceDue > 0.5) {
                        Text(
                            "Due ${PayrollFormatters.formatInr(doc.balanceDue)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            color = if (doc.status == GstDocStatus.OVERDUE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }

            // Full Share + Actions Bar (48.dp touch targets preserved on every IconButton)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onSharePdf, modifier = Modifier.testTag("gst_doc_pdf_${doc.id}")) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Share A4 PDF", modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = onShareWhatsApp, modifier = Modifier.testTag("gst_doc_wa_${doc.id}")) {
                        Icon(Icons.Rounded.Chat, contentDescription = "Share PDF on WhatsApp", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = onShareEmail, modifier = Modifier.testTag("gst_doc_email_${doc.id}")) {
                        Icon(Icons.Rounded.Email, contentDescription = "Share PDF via Email", modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = onPrintPdf, modifier = Modifier.testTag("gst_doc_print_${doc.id}")) {
                        Icon(Icons.Rounded.Print, contentDescription = "Print A4 PDF", modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = onCopySummary, modifier = Modifier.testTag("gst_doc_copy_${doc.id}")) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy payment summary", modifier = Modifier.size(18.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!isCancelled && doc.docType.tracksPayment && doc.balanceDue > 0.5) {
                        IconButton(onClick = onRecordPayment, modifier = Modifier.testTag("gst_doc_pay_${doc.id}")) {
                            Icon(Icons.Rounded.Payments, contentDescription = "Record Payment", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                    }
                    Box {
                        IconButton(onClick = { moreMenu = true }, modifier = Modifier.testTag("gst_doc_more_${doc.id}")) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More actions", modifier = Modifier.size(20.dp))
                        }
                        DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Edit") },
                                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                onClick = { moreMenu = false; onEdit() }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (doc.docType == GstDocType.TAX_INVOICE || doc.docType == GstDocType.BILL_OF_SUPPLY)
                                            "Repeat / Clone Invoice"
                                        else "Duplicate as Draft"
                                    )
                                },
                                leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                                onClick = { moreMenu = false; onDuplicate() }
                            )
                            if (!isCancelled && doc.docType.tracksPayment && doc.balanceDue > 0.5) {
                                DropdownMenuItem(
                                    text = { Text("WhatsApp Reminder (UPI)") },
                                    leadingIcon = { Icon(Icons.Rounded.Chat, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = { moreMenu = false; onOverdueReminder() }
                                )
                            }
                            if (doc.docType == GstDocType.QUOTATION || doc.docType == GstDocType.PROFORMA) {
                                DropdownMenuItem(
                                    text = { Text("Convert → Sales Order") },
                                    leadingIcon = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null) },
                                    onClick = { moreMenu = false; onConvert(GstDocType.SALES_ORDER) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Convert → Tax Invoice") },
                                    leadingIcon = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null) },
                                    onClick = { moreMenu = false; onConvert(GstDocType.TAX_INVOICE) }
                                )
                            }
                            if (doc.docType == GstDocType.SALES_ORDER || doc.docType == GstDocType.DELIVERY_CHALLAN) {
                                if (doc.docType == GstDocType.SALES_ORDER) {
                                    DropdownMenuItem(
                                        text = { Text("Convert → Delivery Challan") },
                                        leadingIcon = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null) },
                                        onClick = { moreMenu = false; onConvert(GstDocType.DELIVERY_CHALLAN) }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Convert → Tax Invoice") },
                                    leadingIcon = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null) },
                                    onClick = { moreMenu = false; onConvert(GstDocType.TAX_INVOICE) }
                                )
                            }
                            if (doc.docType == GstDocType.TAX_INVOICE && doc.status != GstDocStatus.DRAFT && !isCancelled) {
                                DropdownMenuItem(
                                    text = { Text("Issue Credit Note") },
                                    leadingIcon = { Icon(Icons.Rounded.AssignmentReturn, contentDescription = null) },
                                    onClick = { moreMenu = false; onIssueCreditNote() }
                                )
                            }
                            if (!isCancelled && doc.status != GstDocStatus.DRAFT) {
                                DropdownMenuItem(
                                    text = { Text("Cancel (Keep #)") },
                                    leadingIcon = { Icon(Icons.Rounded.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = { moreMenu = false; onCancel() }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Delete") },
                                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { moreMenu = false; onDelete() }
                            )
                        }
                    }
                }
            }
        }
    }
}
