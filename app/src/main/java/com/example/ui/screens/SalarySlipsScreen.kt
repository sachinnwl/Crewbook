package com.example.ui.screens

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
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultFirms
import com.example.data.model.DefaultSites
import com.example.data.model.PaymentStatus
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySlip
import com.example.data.model.UiState
import com.example.ui.components.CompactFilterDropdown
import com.example.ui.components.CrewBookSearchField
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FilterDropdownOption
import com.example.ui.components.FirmBadge
import com.example.ui.components.FirmSwitcherBar
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.SegmentedViewToggle
import com.example.ui.components.SiteSwitcherBar
import com.example.ui.theme.JetBrainsMono

@Composable
fun SalarySlipsScreen(
    slipsState: UiState<List<SalarySlip>>,
    firms: List<BusinessProfile>,
    selectedFirmId: String,
    monthFilter: String,
    onSelectFirm: (String) -> Unit,
    onMonthFilterChange: (String) -> Unit,
    onGenerateNew: () -> Unit,
    onPreviewSlip: (SalarySlip) -> Unit,
    onShareSlip: (SalarySlip) -> Unit,
    onWhatsAppSlip: (SalarySlip) -> Unit,
    onTogglePaid: (SalarySlip) -> Unit,
    onDeleteSlip: (String) -> Unit,
    onOpenBankPayout: (firmId: String, site: String, monthYear: String) -> Unit = { _, _, _ -> },
    isTableMode: Boolean = true,
    onTableModeChange: (Boolean) -> Unit = {},
    onMarkSlipsPaidBatch: (
        slipIds: List<String>,
        paymentDate: String,
        paymentMode: String,
        onDone: () -> Unit
    ) -> Unit = { _, _, _, _ -> }
) {
    val context = LocalContext.current
    var pendingDeleteSlip by remember { mutableStateOf<SalarySlip?>(null) }
    var siteFilter by remember { mutableStateOf(DefaultSites.ALL_SITES) }
    var sheetTypeFilter by remember { mutableStateOf("ALL") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBulkPayDialog by remember { mutableStateOf(false) }
    var expandedSlipId by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = selectionMode) {
        selectionMode = false
        selectedIds = emptySet()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 6.dp)
    ) {
        FirmSwitcherBar(
            firms = firms,
            selectedFirmId = selectedFirmId,
            onSelectFirm = onSelectFirm
        )

        when (slipsState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(slipsState.message, color = MaterialTheme.colorScheme.error)
                }
            }
            is UiState.Success -> {
                val allSlips = slipsState.data
                val firmSlips = remember(allSlips, selectedFirmId) {
                    if (selectedFirmId == DefaultFirms.ALL_FIRMS_ID) allSlips
                    else allSlips.filter { it.firmId == selectedFirmId }
                }

                if (firmSlips.isEmpty()) {
                    EmptyStateView(
                        drawableRes = R.drawable.img_empty_slips,
                        title = "No salary slips generated",
                        description = "Create itemized salary slips using each firm's letterhead and share clean PDFs directly with your staff.",
                        actionLabel = "Generate Salary Slip",
                        onActionClick = onGenerateNew,
                        actionTestTag = "slips_empty_generate_button"
                    )
                } else {
                    val availableSites = remember(firmSlips) {
                        firmSlips.map { it.siteLocation.trim() }
                            .filter { it.isNotEmpty() }
                            .distinctBy { it.lowercase(Locale.US) }
                            .sorted()
                    }
                    val effectiveSiteFilter = remember(siteFilter, availableSites) {
                        if (siteFilter == DefaultSites.ALL_SITES) DefaultSites.ALL_SITES
                        else availableSites.firstOrNull { it.equals(siteFilter, ignoreCase = true) } ?: DefaultSites.ALL_SITES
                    }
                    val monthKeys = remember(firmSlips) {
                        listOf("ALL") + firmSlips.map { it.monthYear }.distinct().sortedDescending()
                    }
                    val filtered = remember(firmSlips, effectiveSiteFilter, monthFilter, sheetTypeFilter, statusFilter, searchQuery) {
                        val q = searchQuery.trim().lowercase()
                        firmSlips.filter { slip ->
                            val matchesSite = effectiveSiteFilter == DefaultSites.ALL_SITES ||
                                slip.siteLocation.trim().equals(effectiveSiteFilter.trim(), ignoreCase = true)
                            val matchesMonth = monthFilter == "ALL" || slip.monthYear == monthFilter
                            val matchesType = sheetTypeFilter == "ALL" || slip.sheetType.equals(sheetTypeFilter, ignoreCase = true)
                            val matchesStatus = when (statusFilter) {
                                "PAID" -> slip.paymentStatusEnum == PaymentStatus.PAID
                                "PENDING" -> slip.paymentStatusEnum != PaymentStatus.PAID
                                else -> true
                            }
                            val matchesQuery = q.isEmpty() ||
                                slip.employeeName.lowercase().contains(q) ||
                                slip.empCode.lowercase().contains(q) ||
                                slip.siteLocation.lowercase().contains(q)
                            matchesSite && matchesMonth && matchesType && matchesStatus && matchesQuery
                        }
                    }
                    val totalNet = filtered.sumOf { it.netPay }
                    val paidSlips = filtered.filter { it.paymentStatusEnum == PaymentStatus.PAID }
                    val paidTotal = paidSlips.sumOf { it.netPay }
                    val pendingTotal = totalNet - paidTotal

                    if (availableSites.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        SiteSwitcherBar(
                            sites = availableSites,
                            selectedSite = effectiveSiteFilter,
                            onSelectSite = { siteFilter = it }
                        )
                    }

                    CrewBookSearchField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = "Search employee, site, or code...",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        testTag = "slips_search_input"
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CompactFilterDropdown(
                            label = "Sheet",
                            selectedValue = sheetTypeFilter,
                            options = listOf(
                                FilterDropdownOption("ALL", "All"),
                                FilterDropdownOption("ACTUAL", "Actual"),
                                FilterDropdownOption("COMPLIANCE", "Compliance")
                            ),
                            onSelect = { sheetTypeFilter = it },
                            isHighlighted = sheetTypeFilter != "ALL",
                            testTag = "slips_sheet_dropdown",
                            modifier = Modifier.weight(1f)
                        )
                        CompactFilterDropdown(
                            label = "Status",
                            selectedValue = statusFilter,
                            options = listOf(
                                FilterDropdownOption("ALL", "All"),
                                FilterDropdownOption("PENDING", "Pending"),
                                FilterDropdownOption("PAID", "Paid")
                            ),
                            onSelect = { statusFilter = it },
                            isHighlighted = statusFilter != "ALL",
                            testTag = "slips_status_dropdown",
                            modifier = Modifier.weight(0.95f)
                        )
                        CompactFilterDropdown(
                            label = "Month",
                            selectedValue = monthFilter,
                            options = monthKeys.map { key ->
                                FilterDropdownOption(
                                    value = key,
                                    label = if (key == "ALL") "All Months" else PayrollFormatters.monthLabelFromKey(key)
                                )
                            },
                            onSelect = onMonthFilterChange,
                            isHighlighted = monthFilter != "ALL",
                            testTag = "slips_month_dropdown",
                            modifier = Modifier.weight(1.2f)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "${filtered.size} slips • ${paidSlips.size} paid",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = if (monthFilter == "ALL") "Total Net Payroll"
                                        else PayrollFormatters.monthLabelFromKey(monthFilter),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                    )
                                }
                                Text(
                                    text = PayrollFormatters.formatInr(totalNet),
                                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMono),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Paid: ${PayrollFormatters.formatInr(paidTotal)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Pending: ${PayrollFormatters.formatInr(pendingTotal)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (pendingTotal > 0.0) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                                    }
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = selectionMode) {
                        val pendingFilteredIds = filtered
                            .filter { it.paymentStatusEnum != PaymentStatus.PAID }
                            .mapTo(HashSet()) { it.id }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .testTag("slips_selection_bar")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 4.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = {
                                    selectionMode = false
                                    selectedIds = emptySet()
                                }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Exit selection")
                                }
                                Text(
                                    text = "${selectedIds.size} selected",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1
                                )
                                TextButton(onClick = {
                                    selectedIds = if (selectedIds == pendingFilteredIds && pendingFilteredIds.isNotEmpty()) {
                                        emptySet()
                                    } else {
                                        pendingFilteredIds
                                    }
                                }) {
                                    Text("Pending", maxLines = 1)
                                }
                                Button(
                                    onClick = { showBulkPayDialog = true },
                                    enabled = selectedIds.isNotEmpty(),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier.testTag("slips_bulk_mark_paid_button")
                                ) {
                                    Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Mark Paid", maxLines = 1)
                                }
                            }
                        }
                    }

                    if (!selectionMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    selectionMode = true
                                    selectedIds = filtered
                                        .filter { it.paymentStatusEnum != PaymentStatus.PAID }
                                        .mapTo(HashSet()) { it.id }
                                },
                                modifier = Modifier.testTag("slips_select_mode_button")
                            ) {
                                Icon(Icons.Rounded.Checklist, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Mark Paid", maxLines = 1)
                            }
                            TextButton(
                                onClick = {
                                    val firmLabel = firms.firstOrNull { it.id == selectedFirmId }
                                        ?.companyName ?: "Utility & Vedant Engineering"
                                    val siteLbl = if (effectiveSiteFilter == DefaultSites.ALL_SITES) "All Sites" else effectiveSiteFilter
                                    val monthLbl = if (monthFilter == "ALL") "All Months" else PayrollFormatters.monthLabelFromKey(monthFilter)
                                    val totalGross = filtered.sumOf { it.grossEarnings }
                                    val totalDed = filtered.sumOf { it.totalDeductions }
                                    val summaryText = buildString {
                                        appendLine("*$firmLabel*")
                                        appendLine("Salary Slips Summary • $siteLbl")
                                        appendLine("Period: $monthLbl")
                                        appendLine("──────────────────")
                                        appendLine("Slips: ${filtered.size} (${paidSlips.size} paid, ${filtered.size - paidSlips.size} pending)")
                                        appendLine("Gross Total: ${PayrollFormatters.formatInr(totalGross)}")
                                        appendLine("Deductions: ${PayrollFormatters.formatInr(totalDed)}")
                                        appendLine("*Net Total: ${PayrollFormatters.formatInr(totalNet)}*")
                                        appendLine("Paid: ${PayrollFormatters.formatInr(paidTotal)}")
                                        appendLine("Pending: ${PayrollFormatters.formatInr(pendingTotal)}")
                                    }
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Salary Slips Summary — $siteLbl ($monthLbl)")
                                        putExtra(Intent.EXTRA_TEXT, summaryText)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Share Slips Summary"))
                                },
                                modifier = Modifier.testTag("slips_share_summary_button")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Share Summary", maxLines = 1)
                            }
                            TextButton(
                                onClick = {
                                    val targetFirm = if (selectedFirmId == DefaultFirms.ALL_FIRMS_ID) {
                                        firms.firstOrNull()?.id ?: DefaultFirms.UTILITY_ID
                                    } else selectedFirmId
                                    val targetMonth = if (monthFilter == "ALL") PayrollFormatters.currentMonthYear() else monthFilter
                                    onOpenBankPayout(targetFirm, effectiveSiteFilter, targetMonth)
                                },
                                modifier = Modifier.testTag("slips_open_bank_payout_button")
                            ) {
                                Icon(Icons.Rounded.AccountBalance, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Bank Payout", maxLines = 1)
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            SegmentedViewToggle(
                                isTableMode = isTableMode,
                                onToggle = onTableModeChange,
                                testTagPrefix = "slips_view"
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = if (isTableMode) 0.dp else 14.dp,
                            end = if (isTableMode) 0.dp else 14.dp,
                            top = 4.dp,
                            bottom = 96.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(if (isTableMode) 0.dp else 6.dp)
                    ) {
                        if (isTableMode) {
                            item { SlipLedgerHeader() }
                            items(filtered.size, key = { filtered[it].id }) { idx ->
                                val slip = filtered[idx]
                                val isSelected = slip.id in selectedIds
                                val isExpanded = expandedSlipId == slip.id
                                SlipLedgerRow(
                                    slip = slip,
                                    index = idx,
                                    showFirmBadge = selectedFirmId == DefaultFirms.ALL_FIRMS_ID,
                                    selectionMode = selectionMode,
                                    isSelected = isSelected,
                                    expanded = isExpanded,
                                    onToggleExpand = {
                                        expandedSlipId = if (isExpanded) null else slip.id
                                    },
                                    onToggleSelect = {
                                        selectedIds = if (isSelected) selectedIds - slip.id else selectedIds + slip.id
                                    },
                                    onPreview = { onPreviewSlip(slip) },
                                    onWhatsApp = { onWhatsAppSlip(slip) },
                                    onTogglePaid = { onTogglePaid(slip) },
                                    onDelete = { pendingDeleteSlip = slip }
                                )
                            }
                        } else {
                            items(filtered, key = { it.id }) { slip ->
                                val isSelected = slip.id in selectedIds
                                SalarySlipCard(
                                    slip = slip,
                                    showFirmBadge = selectedFirmId == DefaultFirms.ALL_FIRMS_ID,
                                    selectionMode = selectionMode,
                                    isSelected = isSelected,
                                    onPreview = {
                                        if (selectionMode) {
                                            selectedIds = if (isSelected) selectedIds - slip.id else selectedIds + slip.id
                                        } else {
                                            onPreviewSlip(slip)
                                        }
                                    },
                                    onLongClick = {
                                        selectionMode = true
                                        selectedIds = selectedIds + slip.id
                                    },
                                    onShare = { onShareSlip(slip) },
                                    onWhatsApp = { onWhatsAppSlip(slip) },
                                    onTogglePaid = { onTogglePaid(slip) },
                                    onDelete = { pendingDeleteSlip = slip }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBulkPayDialog) {
        val defaultDate = remember { SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH).format(Date()) }
        var payDate by remember { mutableStateOf(defaultDate) }
        var payMode by remember { mutableStateOf("Bank Transfer") }
        AlertDialog(
            onDismissRequest = { showBulkPayDialog = false },
            title = { Text("Mark ${selectedIds.size} Slips Paid") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = payDate,
                        onValueChange = { payDate = it.take(15) },
                        label = { Text("Payment Date") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Payment Mode", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Bank Transfer", "UPI", "Cash").forEach { mode ->
                            FilterChip(
                                selected = payMode == mode,
                                onClick = { payMode = mode },
                                label = { Text(mode, maxLines = 1) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val ids = selectedIds.toList()
                    onMarkSlipsPaidBatch(ids, payDate, payMode) {
                        showBulkPayDialog = false
                        selectionMode = false
                        selectedIds = emptySet()
                    }
                }) {
                    Text("Confirm Paid")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkPayDialog = false }) { Text("Cancel") }
            }
        )
    }

    pendingDeleteSlip?.let { slip ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSlip = null },
            title = { Text("Delete Salary Slip?") },
            text = { Text("Delete ${slip.periodLabel} salary slip for ${slip.employeeName}? This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSlip(slip.id)
                        pendingDeleteSlip = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSlip = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SalarySlipCard(
    slip: SalarySlip,
    showFirmBadge: Boolean,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onPreview: () -> Unit,
    onLongClick: () -> Unit = {},
    onShare: () -> Unit,
    onWhatsApp: () -> Unit,
    onTogglePaid: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selectionMode && isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            if (selectionMode && isSelected) 1.5.dp else 1.dp,
            if (selectionMode && isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onPreview, onLongClick = onLongClick)
            .testTag("salary_slip_card_${slip.id}")
    ) {
        Column(modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectionMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onPreview() },
                        modifier = Modifier.padding(end = 2.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = slip.employeeName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildList {
                        add(slip.periodLabel)
                        add(if (slip.sheetType.equals("COMPLIANCE", ignoreCase = true)) "Comp." else "Actual")
                        if (showFirmBadge && slip.firmName.isNotBlank()) {
                            add(DefaultFirms.shortLabelForName(slip.firmName).replace(" Eng.", ""))
                        }
                        if (slip.siteLocation.isNotBlank()) {
                            add(slip.siteLocation)
                        }
                    }.joinToString(" • ")
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    Text(
                        text = PayrollFormatters.formatInr(slip.netPay),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                        fontWeight = FontWeight.Bold
                    )
                    PaymentStatusPill(status = slip.paymentStatusEnum)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "G ${PayrollFormatters.formatInr(slip.grossEarnings)} • D ${PayrollFormatters.formatInr(slip.totalDeductions)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onTogglePaid) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Toggle paid status",
                            tint = if (slip.paymentStatusEnum == PaymentStatus.PAID) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onWhatsApp) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share PDF via WhatsApp",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onShare) {
                        Icon(
                            imageVector = Icons.Rounded.PictureAsPdf,
                            contentDescription = "Share PDF",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete slip",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
