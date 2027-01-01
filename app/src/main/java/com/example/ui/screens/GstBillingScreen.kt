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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AssignmentReturn
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultFirms
import com.example.data.model.GstBillingSnapshot
import com.example.data.model.GstDocStatus
import com.example.data.model.GstDocType
import com.example.data.model.GstDocument
import com.example.data.model.GstItem
import com.example.data.model.GstParty
import com.example.data.model.GstPayment
import com.example.data.model.GstPaymentDirection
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

private val TAB_LABELS = listOf("Docs", "Parties", "Items & Stock", "Payments", "Summary")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GstBillingScreen(
    viewModel: GstBillingViewModel,
    snapshot: GstBillingSnapshot,
    selectedTab: Int,
    firms: List<BusinessProfile>,
    salarySlips: List<SalarySlip>,
    currentMonthKey: String,
    isBusy: Boolean
) {
    val context = LocalContext.current
    val haptics = rememberCrewBookHaptics()
    val kpis = remember(snapshot) { viewModel.computeKpis(snapshot) }
    val activeFirm = remember(firms, snapshot.settings.defaultFirmId) {
        firms.firstOrNull { it.id == snapshot.settings.defaultFirmId } ?: firms.firstOrNull()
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
    var convertingQuote by remember { mutableStateOf<GstDocument?>(null) }
    var issuingCnInvoice by remember { mutableStateOf<GstDocument?>(null) }
    var deletingParty by remember { mutableStateOf<GstParty?>(null) }
    var deletingItem by remember { mutableStateOf<GstItem?>(null) }
    var deletingPayment by remember { mutableStateOf<GstPayment?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact Emerald Hero Header + Collection Progress Ring
            GstHeroCard(
                kpis = kpis,
                fyKey = GstTaxEngine.financialYearKey(PayrollFormatters.todayIso()),
                isLoaded = snapshot.isLoaded
            )

            // 5-Tab Bar
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 12.dp,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                TAB_LABELS.forEachIndexed { idx, label ->
                    val badge = when (idx) {
                        0 -> if (kpis.overdueCount > 0) " (${kpis.overdueCount})" else ""
                        2 -> if (kpis.lowStockCount > 0) " (${kpis.lowStockCount})" else ""
                        else -> ""
                    }
                    Tab(
                        selected = selectedTab == idx,
                        onClick = {
                            haptics.tap()
                            viewModel.selectTab(idx)
                        },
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
                ShimmerListSkeleton(
                    count = 5,
                    modifier = Modifier
                        .weight(1f)
                        .padding(16.dp)
                )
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
                        onNewDoc = { type ->
                            editingDoc = GstDocument(
                                docType = type,
                                firmId = activeFirm?.id ?: DefaultFirms.UTILITY_ID,
                                firmName = activeFirm?.companyName.orEmpty(),
                                firmGstin = activeFirm?.gstNumber.orEmpty(),
                                firmStateCode = snapshot.settings.forFirm(
                                    activeFirm?.id ?: DefaultFirms.UTILITY_ID,
                                    activeFirm?.gstNumber.orEmpty()
                                ).stateCode,
                                issueDate = PayrollFormatters.todayIso(),
                                dueDate = GstBillingViewModel.addDaysIso(PayrollFormatters.todayIso(), 30),
                                status = GstDocStatus.SENT
                            )
                            showDocEditor = true
                        },
                        onEditDoc = {
                            editingDoc = it
                            showDocEditor = true
                        },
                        onDeleteDoc = { deletingDoc = it },
                        onPrintPdf = { d ->
                            viewModel.shareDocumentPdf(context, d, firms.firstOrNull { it.id == d.firmId } ?: activeFirm)
                        },
                        onRecordPayment = { d ->
                            payingDoc = d
                            showPaymentDialog = true
                        },
                        onConvertQuote = { q -> convertingQuote = q },
                        onIssueCreditNote = { inv -> issuingCnInvoice = inv },
                        onDuplicateDoc = { src ->
                            val today = PayrollFormatters.todayIso()
                            editingDoc = GstTaxEngine.duplicateAsDraft(
                                doc = src,
                                newDocId = "",
                                todayIso = today,
                                dueIso = GstBillingViewModel.addDaysIso(today, 30)
                            )
                            showDocEditor = true
                        }
                    )
                    1 -> GstPartiesTab(
                        snapshot = snapshot,
                        firmName = activeFirm?.companyName ?: "CrewBook",
                        onAddParty = {
                            editingParty = null
                            showPartyEditor = true
                        },
                        onEditParty = {
                            editingParty = it
                            showPartyEditor = true
                        },
                        onDeleteParty = { deletingParty = it },
                        onShareStatementPdf = { p ->
                            viewModel.sharePartyStatementPdf(context, p, activeFirm?.companyName ?: "CrewBook")
                        },
                        onWhatsAppReminder = { p, bal ->
                            viewModel.shareWhatsAppReminder(p, bal, activeFirm?.companyName ?: "CrewBook")
                        }
                    )
                    2 -> GstItemsTab(
                        snapshot = snapshot,
                        onAddItem = {
                            editingItem = null
                            showItemEditor = true
                        },
                        onEditItem = {
                            editingItem = it
                            showItemEditor = true
                        },
                        onDeleteItem = { deletingItem = it },
                        onAdjustStock = { itemId, delta, moveType, note ->
                            viewModel.adjustStock(itemId, delta, moveType, note)
                        }
                    )
                    3 -> GstPaymentsTab(
                        snapshot = snapshot,
                        kpis = kpis,
                        onRecordPayment = {
                            payingDoc = null
                            showPaymentDialog = true
                        },
                        onDeletePayment = { deletingPayment = it }
                    )
                    4 -> GstSummarySettingsTab(
                        snapshot = snapshot,
                        firms = firms,
                        initialMonth = currentMonthKey,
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

        // Contextual primary FAB
        if (selectedTab in 0..3) {
            FloatingActionButton(
                onClick = {
                    haptics.tap()
                    when (selectedTab) {
                        0 -> {
                            editingDoc = GstDocument(
                                docType = GstDocType.TAX_INVOICE,
                                firmId = activeFirm?.id ?: DefaultFirms.UTILITY_ID,
                                firmName = activeFirm?.companyName.orEmpty(),
                                firmGstin = activeFirm?.gstNumber.orEmpty(),
                                firmStateCode = snapshot.settings.forFirm(
                                    activeFirm?.id ?: DefaultFirms.UTILITY_ID,
                                    activeFirm?.gstNumber.orEmpty()
                                ).stateCode,
                                issueDate = PayrollFormatters.todayIso(),
                                dueDate = GstBillingViewModel.addDaysIso(PayrollFormatters.todayIso(), 30),
                                status = GstDocStatus.SENT
                            )
                            showDocEditor = true
                        }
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

    // Document Editor Dialog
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
                viewModel.saveDocument(doc, firm) {
                    showDocEditor = false
                }
            }
        )
    }

    // Party Editor Dialog
    if (showPartyEditor) {
        GstPartyEditorDialog(
            initial = editingParty,
            isBusy = isBusy,
            onDismiss = { showPartyEditor = false },
            onSave = { p -> viewModel.saveParty(p) { showPartyEditor = false } }
        )
    }

    // Item Editor Dialog
    if (showItemEditor) {
        GstItemEditorDialog(
            initial = editingItem,
            isBusy = isBusy,
            onDismiss = { showItemEditor = false },
            onSave = { item -> viewModel.saveItem(item) { showItemEditor = false } }
        )
    }

    // Payment Dialog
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
            " Note: ${linkedPays.size} linked payment(s) (${PayrollFormatters.formatInr(linkedPays.sumOf { it.amount })}) will remain on-account in the party ledger."
        } else ""
        FlagshipConfirmDialog(
            title = "Delete ${target.docType.shortLabel}?",
            message = "Remove ${target.docNumber.ifBlank { "this draft" }} from your GST register.",
            detail = "Any stock deducted from Goods lines will be restored automatically. You can undo right after.$orphanNote",
            confirmLabel = "Delete",
            isDanger = true,
            onConfirm = {
                viewModel.deleteDocument(target, firms.firstOrNull { it.id == target.firmId } ?: activeFirm)
                deletingDoc = null
            },
            onDismiss = { deletingDoc = null }
        )
    }

    convertingQuote?.let { quote ->
        FlagshipConfirmDialog(
            title = "Convert to Tax Invoice?",
            message = "Convert ${quote.docNumber.ifBlank { "this quotation" }} for ${quote.partyName} (${PayrollFormatters.formatInr(quote.grandTotal)}) into a numbered Tax Invoice.",
            detail = "Goods line items will deduct from current stock.",
            confirmLabel = "Convert",
            onConfirm = {
                viewModel.convertQuoteToInvoice(quote, firms.firstOrNull { it.id == quote.firmId } ?: activeFirm)
                convertingQuote = null
            },
            onDismiss = { convertingQuote = null }
        )
    }

    issuingCnInvoice?.let { inv ->
        FlagshipConfirmDialog(
            title = "Issue Credit Note?",
            message = "Create a Credit Note for ${inv.partyName} (${PayrollFormatters.formatInr(inv.grandTotal)}) linked to ${inv.docNumber}.",
            detail = "Goods line items will be returned to stock automatically.",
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
            onConfirm = {
                viewModel.deleteParty(party.id)
                deletingParty = null
            },
            onDismiss = { deletingParty = null }
        )
    }

    deletingItem?.let { item ->
        FlagshipConfirmDialog(
            title = "Delete ${item.name}?",
            message = "Removes this item from your catalog and stops low-stock alerts for it.",
            confirmLabel = "Delete",
            isDanger = true,
            onConfirm = {
                viewModel.deleteItem(item.id)
                deletingItem = null
            },
            onDismiss = { deletingItem = null }
        )
    }

    deletingPayment?.let { payment ->
        FlagshipConfirmDialog(
            title = "Remove Payment Entry?",
            message = "Delete ${PayrollFormatters.formatInr(payment.amount)} payment for ${payment.partyName}?",
            detail = if (payment.docId.isNotBlank()) "Linked invoice paid balance will be updated automatically." else null,
            confirmLabel = "Remove",
            isDanger = true,
            onConfirm = {
                viewModel.deletePayment(payment)
                deletingPayment = null
            },
            onDismiss = { deletingPayment = null }
        )
    }
}

@Composable
private fun GstHeroCard(
    kpis: GstKpiStats,
    fyKey: String,
    isLoaded: Boolean
) {
    val gradient = Brush.linearGradient(
        listOf(
            Color(0xFF064E3B),
            Color(0xFF0F2F2E),
            Color(0xFF0F172A)
        )
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        tonalElevation = 0.dp
    ) {
        Box(
            modifier = Modifier
                .background(gradient)
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PulsingStatusDot(
                            color = if (isLoaded) Color(0xFF34D399) else Color(0xFFFBBF24),
                            size = 7.dp
                        )
                        Text(
                            text = "GST BILLING · FY $fyKey",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFA7F3D0),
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
                            Text("Due", style = MaterialTheme.typography.labelSmall, color = Color(0xFFCBD5E1))
                            Text(
                                PayrollFormatters.formatInr(kpis.outstanding),
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                color = if (kpis.overdueCount > 0) Color(0xFFFCA5A5) else Color(0xFFFDE68A),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column {
                            Text("Collected", style = MaterialTheme.typography.labelSmall, color = Color(0xFFCBD5E1))
                            Text(
                                PayrollFormatters.formatInr(kpis.totalCollectedFy),
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                color = Color(0xFF6EE7B7),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                ProgressRing(
                    progress = kpis.collectionRatio,
                    size = 64.dp,
                    strokeWidth = 6.dp,
                    activeColor = Color(0xFF34D399),
                    trackColor = Color.White.copy(alpha = 0.16f),
                    centerText = "${(kpis.collectionRatio * 100).toInt()}%",
                    centerTextColor = Color.White,
                    subtitle = "Paid"
                )
            }
        }
    }
}

@Composable
private fun GstDocsTab(
    snapshot: GstBillingSnapshot,
    firms: List<BusinessProfile>,
    onNewDoc: (GstDocType) -> Unit,
    onEditDoc: (GstDocument) -> Unit,
    onDeleteDoc: (GstDocument) -> Unit,
    onPrintPdf: (GstDocument) -> Unit,
    onRecordPayment: (GstDocument) -> Unit,
    onConvertQuote: (GstDocument) -> Unit,
    onIssueCreditNote: (GstDocument) -> Unit,
    onDuplicateDoc: (GstDocument) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf<GstDocType?>(null) }

    val filtered = remember(snapshot.documents, search, typeFilter) {
        snapshot.documents.filter { d ->
            val matchType = typeFilter == null || d.docType == typeFilter
            val q = search.trim().lowercase()
            val matchQ = q.isEmpty() ||
                d.docNumber.lowercase().contains(q) ||
                d.partyName.lowercase().contains(q) ||
                d.siteLocation.lowercase().contains(q)
            matchType && matchQ
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Quick create strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GstDocType.entries.forEach { t ->
                FilterChip(
                    selected = typeFilter == t,
                    onClick = { typeFilter = if (typeFilter == t) null else t },
                    label = { Text(t.shortLabel, maxLines = 1) },
                    modifier = Modifier.testTag("gst_filter_${t.name.lowercase()}")
                )
            }
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search invoice no., party, or site") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .testTag("gst_docs_search")
        )
        Spacer(Modifier.height(8.dp))

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.TopCenter) {
                CompactEmptyState(
                    icon = Icons.Rounded.ReceiptLong,
                    title = "No GST documents yet",
                    subtitle = "Create a Tax Invoice, Quotation, Bill of Supply, Credit Note, or Delivery Challan — or pre-fill straight from a Salary Sheet.",
                    tone = CategoryTone.AMBER,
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
                        onPrintPdf = { onPrintPdf(doc) },
                        onRecordPayment = { onRecordPayment(doc) },
                        onConvertQuote = { onConvertQuote(doc) },
                        onIssueCreditNote = { onIssueCreditNote(doc) },
                        onDuplicate = { onDuplicateDoc(doc) }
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
    onPrintPdf: () -> Unit,
    onRecordPayment: () -> Unit,
    onConvertQuote: () -> Unit,
    onIssueCreditNote: () -> Unit,
    onDuplicate: () -> Unit
) {
    val statusColor = when (doc.status) {
        GstDocStatus.PAID -> Color(0xFF059669)
        GstDocStatus.OVERDUE -> Color(0xFFDC2626)
        GstDocStatus.PARTIAL -> Color(0xFFD97706)
        GstDocStatus.CONVERTED -> Color(0xFF4F46E5)
        GstDocStatus.DRAFT -> Color(0xFF64748B)
        else -> Color(0xFF0284C7)
    }
    val tone = when (doc.docType) {
        GstDocType.TAX_INVOICE -> CategoryTone.EMERALD
        GstDocType.QUOTATION -> CategoryTone.INDIGO
        GstDocType.BILL_OF_SUPPLY -> CategoryTone.AMBER
        GstDocType.CREDIT_NOTE -> CategoryTone.ROSE
        GstDocType.DELIVERY_CHALLAN -> CategoryTone.SKY
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .testTag("gst_doc_card_${doc.id}"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CategoryIconTile(
                    icon = Icons.Rounded.Description,
                    tone = tone,
                    size = 40.dp,
                    iconSize = 20.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            doc.docNumber.ifBlank { "DRAFT" },
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = statusColor.copy(alpha = 0.14f)
                        ) {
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
                    Text(
                        "${GstTaxEngine.formatDisplayDate(doc.issueDate)}${if (firmName.isNotBlank()) " · $firmName" else ""}${if (doc.isInterState) " · IGST" else if (doc.docType.appliesGst) " · CGST+SGST" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        PayrollFormatters.formatInr(doc.grandTotal),
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                        fontWeight = FontWeight.Bold
                    )
                    if (doc.docType.affectsReceivable && doc.docType != GstDocType.CREDIT_NOTE && doc.balanceDue > 0.5) {
                        Text(
                            "Due ${PayrollFormatters.formatInr(doc.balanceDue)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            color = if (doc.status == GstDocStatus.OVERDUE) Color(0xFFDC2626) else Color(0xFFD97706)
                        )
                    }
                }
            }

            // Action strip (48.dp min touch target on every IconButton)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPrintPdf, modifier = Modifier.testTag("gst_doc_pdf_${doc.id}")) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Share A4 GST PDF", modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onDuplicate, modifier = Modifier.testTag("gst_doc_dup_${doc.id}")) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate as Draft", modifier = Modifier.size(18.dp))
                }
                if (doc.docType == GstDocType.QUOTATION && doc.status != GstDocStatus.CONVERTED) {
                    IconButton(onClick = onConvertQuote, modifier = Modifier.testTag("gst_doc_convert_${doc.id}")) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = "Convert Quotation to Tax Invoice", modifier = Modifier.size(20.dp))
                    }
                }
                if ((doc.docType == GstDocType.TAX_INVOICE || doc.docType == GstDocType.BILL_OF_SUPPLY) && doc.balanceDue > 0.5) {
                    IconButton(onClick = onRecordPayment, modifier = Modifier.testTag("gst_doc_pay_${doc.id}")) {
                        Icon(Icons.Rounded.Payments, contentDescription = "Record Payment", tint = Color(0xFF059669), modifier = Modifier.size(20.dp))
                    }
                }
                if (doc.docType == GstDocType.TAX_INVOICE && doc.status != GstDocStatus.DRAFT) {
                    IconButton(onClick = onIssueCreditNote, modifier = Modifier.testTag("gst_doc_cn_${doc.id}")) {
                        Icon(Icons.Rounded.AssignmentReturn, contentDescription = "Issue Credit Note", modifier = Modifier.size(20.dp))
                    }
                }
                IconButton(onClick = onEdit, modifier = Modifier.testTag("gst_doc_edit_${doc.id}")) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit Document", modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("gst_doc_delete_${doc.id}")) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete Document", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}
