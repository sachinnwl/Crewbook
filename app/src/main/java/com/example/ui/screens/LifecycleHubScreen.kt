package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AssignmentTurnedIn
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AdvanceEntry
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultFirms
import com.example.data.model.DefaultSites
import com.example.data.model.Employee
import com.example.data.model.EmploymentStatus
import com.example.data.model.ExitReason
import com.example.data.model.ExitSettlement
import com.example.data.model.PayrollFormatters
import com.example.data.model.PpeIssue
import com.example.ui.components.SiteDropdownField
import com.example.data.model.SettlementStatus
import com.example.data.model.WorkerTransfer
import com.example.ui.components.CompactEmptyState
import com.example.ui.components.CompactFilterDropdown
import com.example.ui.components.FilterDropdownOption
import com.example.ui.components.FirmBadge
import com.example.ui.components.HrLetterCompletionDialog
import com.example.ui.components.SearchableEmployeePickerField
import com.example.ui.theme.JetBrainsMono
import com.example.util.HrLetterType
import com.example.util.HrLettersPdfGenerator
import com.example.util.LifecycleAndStatutoryEngine
import com.example.util.SalarySlipPdfGenerator
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LifecycleHubScreen(
    firms: List<BusinessProfile>,
    employees: List<Employee>,
    advances: List<AdvanceEntry>,
    ppeIssues: List<PpeIssue>,
    transfers: List<WorkerTransfer>,
    settlements: List<ExitSettlement>,
    skillLevels: List<com.example.data.model.SkillLevel> = emptyList(),
    initialTab: Int = 0,
    onTransferEmployee: (Employee, String, String, String, String, String, String, () -> Unit) -> Unit,
    onTogglePortalExit: (String, Boolean, Boolean, String) -> Unit,
    onSaveSettlement: (ExitSettlement, Boolean, Boolean, List<String>, (String) -> Unit) -> Unit,
    onDeleteSettlement: (String) -> Unit,
    onOpenEmployee: (String) -> Unit,
    onOpenAddEmployee: () -> Unit,
    onOpenHrLetters: (String, HrLetterType) -> Unit,
    onSaveEmployee: (Employee, (String) -> Unit) -> Unit = { _, cb -> cb("") },
    onAddSiteToFirm: (BusinessProfile, String) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    var selectedFirmId by remember { mutableStateOf(DefaultFirms.ALL_FIRMS_ID) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var transferTarget by remember { mutableStateOf<Employee?>(null) }
    var showFnfDialog by remember { mutableStateOf(false) }
    var fnfTarget by remember { mutableStateOf<Employee?>(null) }
    var editingSettlement by remember { mutableStateOf<ExitSettlement?>(null) }
    var pendingLetterEmp by remember { mutableStateOf<Employee?>(null) }
    var pendingLetterType by remember { mutableStateOf(HrLetterType.OFFER_LETTER) }
    var generatingLetterEmpId by remember { mutableStateOf<String?>(null) }
    var isSavingLetterProfile by remember { mutableStateOf(false) }

    val firmMap = remember(firms) { firms.associateBy { it.id } }
    val filteredEmployees = remember(employees, selectedFirmId) {
        employees.filter { selectedFirmId == DefaultFirms.ALL_FIRMS_ID || it.firmId == selectedFirmId }
    }
    val currentMonth = remember { PayrollFormatters.currentMonthYear() }
    val prevMonth = remember(currentMonth) { PayrollFormatters.previousMonthKey(currentMonth) }
    val recentJoiners = remember(filteredEmployees, currentMonth, prevMonth) {
        filteredEmployees
            .filter { it.dateOfJoining.startsWith(currentMonth) || it.dateOfJoining.startsWith(prevMonth) }
            .sortedByDescending { it.dateOfJoining }
            .ifEmpty {
                filteredEmployees
                    .filter { it.dateOfJoining.isNotBlank() }
                    .sortedByDescending { it.dateOfJoining }
                    .take(15)
            }
    }
    val filteredTransfers = remember(transfers, selectedFirmId) {
        transfers.filter {
            selectedFirmId == DefaultFirms.ALL_FIRMS_ID || it.fromFirmId == selectedFirmId || it.toFirmId == selectedFirmId
        }
    }
    val exitedWorkers = remember(filteredEmployees) {
        filteredEmployees.filter {
            it.statusEnum == EmploymentStatus.INACTIVE || it.dateOfExit.isNotBlank()
        }.sortedByDescending { it.dateOfExit.ifBlank { it.dateOfJoining } }
    }
    val pendingPortalCount = remember(exitedWorkers) {
        exitedWorkers.count {
            (it.uanNumber.isNotBlank() && !it.epfoExitMarked) ||
                (it.esiNumber.isNotBlank() && !it.esicExitMarked)
        }
    }
    val filteredSettlements = remember(settlements, selectedFirmId) {
        settlements.filter { selectedFirmId == DefaultFirms.ALL_FIRMS_ID || it.firmId == selectedFirmId }
    }
    val pendingFnfCount = remember(filteredSettlements) {
        filteredSettlements.count { it.statusEnum == SettlementStatus.PENDING }
    }

    fun generateAndShareLetter(
        emp: Employee,
        type: HrLetterType,
        clientCompany: String = "",
        customNote: String = "",
        rateBasis: com.example.data.model.SalarySheetType = com.example.data.model.SalarySheetType.ACTUAL,
        effectiveDateIso: String = "",
        prevSkillName: String = "",
        prevDailyRate: Double = 0.0,
        onComplete: () -> Unit = {}
    ) {
        val firmProfile = firmMap[emp.firmId]
        val siteName = emp.siteLocation.ifBlank { "Contract Site" }
        generatingLetterEmpId = emp.id
        scope.launch {
            HrLettersPdfGenerator.generateLetterPdf(
                context = context,
                type = type,
                profile = firmProfile,
                employees = listOf(emp),
                siteName = siteName,
                clientCompanyName = clientCompany,
                validUntilIso = "",
                dailyRateNote = "",
                customRemarks = customNote,
                rateBasis = rateBasis,
                effectiveDateIso = effectiveDateIso,
                prevSkillName = prevSkillName,
                prevDailyRate = prevDailyRate
            ).onSuccess { file ->
                SalarySlipPdfGenerator.sharePdfFile(context, file, "${type.label} — ${emp.fullName}", "")
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Failed to generate letter PDF", Toast.LENGTH_SHORT).show()
            }
            generatingLetterEmpId = null
            onComplete()
        }
    }

    fun launchLetterWithCheck(emp: Employee, type: HrLetterType) {
        if (generatingLetterEmpId != null || isSavingLetterProfile) return
        val readiness = HrLettersPdfGenerator.checkReadiness(emp, type, firmMap[emp.firmId])
        if (readiness.isReady) {
            generateAndShareLetter(emp, type)
        } else {
            pendingLetterEmp = emp
            pendingLetterType = type
        }
    }

    Scaffold(
        floatingActionButton = {
            when (selectedTab) {
                0 -> FloatingActionButton(
                    onClick = onOpenAddEmployee,
                    modifier = Modifier.testTag("lifecycle_add_joiner_fab")
                ) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = "Add new joiner")
                }
                1 -> FloatingActionButton(
                    onClick = { transferTarget = null; showTransferDialog = true },
                    modifier = Modifier.testTag("lifecycle_new_transfer_fab")
                ) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = "Transfer worker")
                }
                3 -> FloatingActionButton(
                    onClick = { fnfTarget = null; editingSettlement = null; showFnfDialog = true },
                    modifier = Modifier.testTag("lifecycle_new_fnf_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Create F&F settlement")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val firmOptions = remember(firms) {
                listOf(FilterDropdownOption(DefaultFirms.ALL_FIRMS_ID, "All Firms")) +
                    firms.map { FilterDropdownOption(it.id, DefaultFirms.shortLabelFor(it), it.companyName) }
            }
            CompactFilterDropdown(
                label = "Firm",
                selectedValue = selectedFirmId,
                options = firmOptions,
                onSelect = { selectedFirmId = it },
                isHighlighted = selectedFirmId != DefaultFirms.ALL_FIRMS_ID,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                testTag = "lifecycle_firm_dropdown"
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LifecycleStatCard("Joiners", "${recentJoiners.size}", Modifier.weight(1f))
                LifecycleStatCard("Transfers", "${filteredTransfers.size}", Modifier.weight(1f))
                LifecycleStatCard("Portal Pending", "$pendingPortalCount", Modifier.weight(1f))
                LifecycleStatCard("Open F&F", "$pendingFnfCount", Modifier.weight(1f))
            }

            val tabs = listOf("Joiners", "Transfers", "Exits", "F&F")
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("lifecycle_tab_$idx")
                    )
                }
            }

            when (selectedTab) {
                0 -> {
                    if (recentJoiners.isEmpty()) {
                        CompactEmptyState(
                            icon = Icons.Rounded.PersonAdd,
                            title = "No joiners recorded",
                            subtitle = "Add a worker with Date of Joining to track onboarding & Offer Letters.",
                            modifier = Modifier.padding(24.dp)
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(recentJoiners, key = { it.id }) { emp ->
                                val readiness = remember(emp, firmMap[emp.firmId]) {
                                    HrLettersPdfGenerator.checkReadiness(emp, HrLetterType.OFFER_LETTER, firmMap[emp.firmId])
                                }
                                JoinerCard(
                                    employee = emp,
                                    missingCount = readiness.missingCount,
                                    isGenerating = generatingLetterEmpId == emp.id,
                                    onOpen = { onOpenEmployee(emp.id) },
                                    onOfferLetter = { launchLetterWithCheck(emp, HrLetterType.OFFER_LETTER) },
                                    onTransfer = {
                                        transferTarget = emp
                                        showTransferDialog = true
                                    }
                                )
                            }
                        }
                    }
                }

                1 -> {
                    if (filteredTransfers.isEmpty()) {
                        CompactEmptyState(
                            icon = Icons.Rounded.SwapHoriz,
                            title = "No transfers logged",
                            subtitle = "Tap + to move a worker between sites or firms with full history.",
                            modifier = Modifier.padding(24.dp)
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredTransfers, key = { it.id }) { tr ->
                                val fromLabel = firmMap[tr.fromFirmId]?.let { DefaultFirms.shortLabelFor(it) } ?: tr.fromFirmId
                                val toLabel = firmMap[tr.toFirmId]?.let { DefaultFirms.shortLabelFor(it) } ?: tr.toFirmId
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(tr.employeeName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                PayrollFormatters.formatReadableDate(tr.transferDate),
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            "$fromLabel (${tr.fromSite.ifBlank { "—" }})  →  $toLabel (${tr.toSite.ifBlank { "—" }})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Medium
                                        )
                                        if (tr.reason.isNotBlank() || tr.note.isNotBlank()) {
                                            Text(
                                                listOf(tr.reason, tr.note).filter { it.isNotBlank() }.joinToString(" • "),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    if (exitedWorkers.isEmpty()) {
                        CompactEmptyState(
                            icon = Icons.Rounded.PersonOff,
                            title = "No exited workers",
                            subtitle = "Workers marked Inactive or processed in F&F appear here for EPFO/ESIC exit tracking.",
                            modifier = Modifier.padding(24.dp)
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(exitedWorkers, key = { it.id }) { emp ->
                                val expReadiness = remember(emp, firmMap[emp.firmId]) {
                                    HrLettersPdfGenerator.checkReadiness(emp, HrLetterType.EXPERIENCE_CERT, firmMap[emp.firmId])
                                }
                                ExitPortalCard(
                                    employee = emp,
                                    missingExpCount = expReadiness.missingCount,
                                    isGenerating = generatingLetterEmpId == emp.id,
                                    onCopy = { label, value ->
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText(label, value))
                                        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
                                    },
                                    onToggleEpfo = { checked ->
                                        onTogglePortalExit(emp.id, true, checked, PayrollFormatters.todayIso())
                                    },
                                    onToggleEsic = { checked ->
                                        onTogglePortalExit(emp.id, false, checked, PayrollFormatters.todayIso())
                                    },
                                    onOpenFnf = {
                                        fnfTarget = emp
                                        editingSettlement = filteredSettlements.firstOrNull { it.employeeId == emp.id }
                                        showFnfDialog = true
                                    },
                                    onExperienceLetter = { launchLetterWithCheck(emp, HrLetterType.EXPERIENCE_CERT) }
                                )
                            }
                        }
                    }
                }

                3 -> {
                    if (filteredSettlements.isEmpty()) {
                        CompactEmptyState(
                            icon = Icons.Rounded.AssignmentTurnedIn,
                            title = "No F&F settlements yet",
                            subtitle = "Tap + to calculate final dues with automatic Advance & PPE deductions.",
                            modifier = Modifier.padding(24.dp)
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredSettlements, key = { it.id }) { st ->
                                SettlementCard(
                                    settlement = st,
                                    onEdit = {
                                        fnfTarget = employees.firstOrNull { it.id == st.employeeId }
                                        editingSettlement = st
                                        showFnfDialog = true
                                    },
                                    onPdf = {
                                        scope.launch {
                                            HrLettersPdfGenerator.generateFnfVoucherPdf(
                                                context = context,
                                                settlement = st,
                                                profile = firmMap[st.firmId]
                                            ).onSuccess { file ->
                                                SalarySlipPdfGenerator.sharePdfFile(
                                                    context, file, "F&F No-Dues Voucher — ${st.employeeName}", ""
                                                )
                                            }.onFailure {
                                                Toast.makeText(context, it.message ?: "PDF failed", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    onDelete = { onDeleteSettlement(st.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTransferDialog) {
        TransferWorkerDialog(
            firms = firms,
            employees = employees,
            preselected = transferTarget,
            onDismiss = { showTransferDialog = false },
            onConfirm = { emp, toFirm, toSite, date, reason, note ->
                onTransferEmployee(emp, toFirm.id, toFirm.companyName, toSite, date, reason, note) {
                    showTransferDialog = false
                }
            }
        )
    }

    if (showFnfDialog) {
        FnfSettlementDialog(
            employees = employees,
            advances = advances,
            ppeIssues = ppeIssues,
            preselectedEmployee = fnfTarget,
            existing = editingSettlement,
            onDismiss = { showFnfDialog = false },
            onSave = { st, markInactive, logRecovery, ppeIds ->
                onSaveSettlement(st, markInactive, logRecovery, ppeIds) {
                    showFnfDialog = false
                }
            }
        )
    }

    pendingLetterEmp?.let { targetEmp ->
        val targetFirm = firmMap[targetEmp.firmId]
        val availSites = remember(targetFirm, employees) { DefaultSites.sitesForFirm(targetFirm, employees) }
        HrLetterCompletionDialog(
            employee = targetEmp,
            firm = targetFirm,
            availableSites = availSites,
            letterType = pendingLetterType,
            skillLevels = skillLevels,
            allowModeSwitch = pendingLetterType.isAppointmentFamily,
            isBusy = isSavingLetterProfile || generatingLetterEmpId == targetEmp.id,
            onDismiss = {
                if (!isSavingLetterProfile && generatingLetterEmpId == null) {
                    pendingLetterEmp = null
                }
            },
            onAddNewSite = { newSite ->
                if (targetFirm != null) onAddSiteToFirm(targetFirm, newSite)
            },
            onSaveAndGenerateExtended = { res ->
                isSavingLetterProfile = true
                onSaveEmployee(res.updatedEmployee) { _ ->
                    isSavingLetterProfile = false
                    pendingLetterEmp = null
                    generateAndShareLetter(
                        emp = res.updatedEmployee,
                        type = res.letterType,
                        clientCompany = res.clientCompany,
                        customNote = res.customNote,
                        rateBasis = res.rateBasis,
                        effectiveDateIso = res.effectiveDateIso,
                        prevSkillName = res.prevSkillName,
                        prevDailyRate = res.prevDailyRate
                    )
                }
            }
        )
    }
}

@Composable
private fun LifecycleStatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                value,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun JoinerCard(
    employee: Employee,
    missingCount: Int,
    isGenerating: Boolean,
    onOpen: () -> Unit,
    onOfferLetter: () -> Unit,
    onTransfer: () -> Unit
) {
    val isReady = missingCount == 0
    Card(
        onClick = onOpen,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(employee.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${employee.empCode.ifBlank { "No Code" }} • ${employee.designation.ifBlank { "No Trade" }} • ${employee.siteLocation.ifBlank { "No Site" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FirmBadge(firmName = employee.firmName)
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "DOJ: ${PayrollFormatters.formatReadableDate(employee.dateOfJoining)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isReady) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                    else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
                ) {
                    Text(
                        text = if (isReady) "Letter Ready" else "Missing $missingCount field${if (missingCount == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isReady) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onOfferLetter,
                    enabled = !isGenerating,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("joiner_offer_letter_${employee.id}")
                ) {
                    if (isGenerating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(6.dp))
                    } else {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(if (isGenerating) "Generating…" else "Offer Letter", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onTransfer,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("joiner_transfer_${employee.id}")
                ) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Transfer", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun ExitPortalCard(
    employee: Employee,
    missingExpCount: Int,
    isGenerating: Boolean,
    onCopy: (String, String) -> Unit,
    onToggleEpfo: (Boolean) -> Unit,
    onToggleEsic: (Boolean) -> Unit,
    onOpenFnf: () -> Unit,
    onExperienceLetter: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(employee.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${employee.siteLocation.ifBlank { "—" }} • Exit: ${PayrollFormatters.formatReadableDate(employee.dateOfExit)} • ${employee.exitReason.ifBlank { "Inactive" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FirmBadge(firmName = employee.firmName)
            }
            HorizontalDivider()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = employee.epfoExitMarked, onCheckedChange = onToggleEpfo)
                Column(Modifier.weight(1f)) {
                    Text("EPFO Date of Exit Marked", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    Text(
                        if (employee.uanNumber.isNotBlank()) "UAN: ${employee.uanNumber}" else "No UAN recorded",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (employee.uanNumber.isNotBlank()) {
                    IconButton(onClick = { onCopy("UAN", employee.uanNumber) }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy UAN", modifier = Modifier.size(18.dp))
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = employee.esicExitMarked, onCheckedChange = onToggleEsic)
                Column(Modifier.weight(1f)) {
                    Text("ESIC Exit Marked", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    Text(
                        if (employee.esiNumber.isNotBlank()) "IP: ${employee.esiNumber}" else "No ESIC IP recorded",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (employee.esiNumber.isNotBlank()) {
                    IconButton(onClick = { onCopy("ESIC IP", employee.esiNumber) }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy ESIC IP", modifier = Modifier.size(18.dp))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onOpenFnf,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("exit_fnf_${employee.id}")
                ) {
                    Text("F&F Dues", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onExperienceLetter,
                    enabled = !isGenerating,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("exit_exp_cert_${employee.id}")
                ) {
                    if (isGenerating) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = when {
                            isGenerating -> "Generating…"
                            missingExpCount > 0 -> "Exp. Cert ($missingExpCount)"
                            else -> "Experience Cert."
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SettlementCard(
    settlement: ExitSettlement,
    onEdit: () -> Unit,
    onPdf: () -> Unit,
    onDelete: () -> Unit
) {
    val isSettled = settlement.statusEnum == SettlementStatus.SETTLED
    Card(
        onClick = onEdit,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(settlement.employeeName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${settlement.siteLocation.ifBlank { "—" }} • ${settlement.exitReason} • ${PayrollFormatters.formatReadableDate(settlement.dateOfExit)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSettled) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        settlement.statusEnum.label,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSettled) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "Adv Ded: ${PayrollFormatters.formatInr(settlement.advanceDeduction)}  •  PPE: ${PayrollFormatters.formatInr(settlement.ppeDeduction)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "Net ${PayrollFormatters.formatInr(settlement.netSettlement)}",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = onPdf, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("No-Dues PDF")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete F&F", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransferWorkerDialog(
    firms: List<BusinessProfile>,
    employees: List<Employee>,
    preselected: Employee?,
    onDismiss: () -> Unit,
    onConfirm: (Employee, BusinessProfile, String, String, String, String) -> Unit
) {
    var selectedEmp by remember { mutableStateOf(preselected ?: employees.firstOrNull { it.statusEnum == EmploymentStatus.ACTIVE } ?: employees.firstOrNull()) }
    var empExpanded by remember { mutableStateOf(false) }
    var selectedFirm by remember { mutableStateOf(firms.firstOrNull { it.id == selectedEmp?.firmId } ?: firms.firstOrNull()) }
    var firmExpanded by remember { mutableStateOf(false) }
    val siteOptions = remember(selectedFirm, employees) { DefaultSites.sitesForFirm(selectedFirm, employees) }
    var toSite by remember(selectedFirm) { mutableStateOf(siteOptions.firstOrNull() ?: "") }
    var transferDate by remember { mutableStateOf(PayrollFormatters.todayIso()) }
    var reason by remember { mutableStateOf("Client Requirement") }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Transfer Worker Site / Firm") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SearchableEmployeePickerField(
                    employees = employees,
                    selectedEmployee = selectedEmp,
                    onSelect = { selectedEmp = it },
                    label = "Worker (${employees.size})",
                    dialogTitle = "Select Worker to Transfer",
                    testTag = "transfer_worker_picker"
                )
                ExposedDropdownMenuBox(expanded = firmExpanded, onExpandedChange = { firmExpanded = it }) {
                    OutlinedTextField(
                        value = selectedFirm?.companyName ?: "Select firm",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Destination Firm") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(firmExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(expanded = firmExpanded, onDismissRequest = { firmExpanded = false }) {
                        firms.forEach { f ->
                            DropdownMenuItem(
                                text = { Text(f.companyName) },
                                onClick = { selectedFirm = f; firmExpanded = false }
                            )
                        }
                    }
                }
                SiteDropdownField(
                    label = "Destination Site",
                    selectedSite = toSite,
                    availableSites = siteOptions,
                    onSiteSelected = { toSite = DefaultSites.canonicalSiteName(it) },
                    allowAddNew = true,
                    testTag = "transfer_site_dropdown"
                )
                OutlinedTextField(
                    value = transferDate,
                    onValueChange = { transferDate = it },
                    label = { Text("Effective Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val emp = selectedEmp ?: return@Button
                    val firm = selectedFirm ?: return@Button
                    onConfirm(emp, firm, DefaultSites.canonicalSiteName(toSite), transferDate.trim(), reason.trim(), note.trim())
                },
                enabled = selectedEmp != null && selectedFirm != null && toSite.isNotBlank()
            ) { Text("Confirm Transfer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FnfSettlementDialog(
    employees: List<Employee>,
    advances: List<AdvanceEntry>,
    ppeIssues: List<PpeIssue>,
    preselectedEmployee: Employee?,
    existing: ExitSettlement?,
    onDismiss: () -> Unit,
    onSave: (ExitSettlement, Boolean, Boolean, List<String>) -> Unit
) {
    var selectedEmp by remember {
        mutableStateOf(
            preselectedEmployee ?: existing?.let { ex -> employees.firstOrNull { it.id == ex.employeeId } } ?: employees.firstOrNull()
        )
    }
    var empExpanded by remember { mutableStateOf(false) }
    val prefill = remember(selectedEmp, advances, ppeIssues) {
        selectedEmp?.let { LifecycleAndStatutoryEngine.calculateFnfPrefill(it.id, advances, ppeIssues) }
    }
    var exitDate by remember { mutableStateOf(existing?.dateOfExit?.ifBlank { PayrollFormatters.todayIso() } ?: PayrollFormatters.todayIso()) }
    var exitReason by remember { mutableStateOf(existing?.exitReason ?: ExitReason.RESIGNED.label) }
    var reasonExpanded by remember { mutableStateOf(false) }
    var pendingWages by remember { mutableStateOf(existing?.pendingWages?.toString() ?: "") }
    var otPay by remember { mutableStateOf(existing?.otPay?.toString() ?: "") }
    var bonus by remember { mutableStateOf(existing?.bonusOrArrears?.toString() ?: "") }
    var advDed by remember(prefill, existing) {
        mutableStateOf(existing?.advanceDeduction?.toString() ?: (prefill?.advanceBalance?.takeIf { it > 0 }?.toString() ?: ""))
    }
    var ppeDed by remember(prefill, existing) {
        mutableStateOf(existing?.ppeDeduction?.toString() ?: (prefill?.unreturnedPpeValue?.takeIf { it > 0 }?.toString() ?: ""))
    }
    var statutoryDed by remember { mutableStateOf(existing?.statutoryDeduction?.toString() ?: "") }
    var otherDed by remember { mutableStateOf(existing?.otherDeduction?.toString() ?: "") }
    var isSettled by remember { mutableStateOf(existing?.statusEnum == SettlementStatus.SETTLED) }
    var markInactive by remember { mutableStateOf(true) }
    var logRecovery by remember { mutableStateOf(true) }
    var deductPpe by remember { mutableStateOf((prefill?.unreturnedPpeItems?.isNotEmpty() == true) && existing == null) }
    var remarks by remember { mutableStateOf(existing?.remarks ?: "") }

    val wVal = pendingWages.toDoubleOrNull() ?: 0.0
    val oVal = otPay.toDoubleOrNull() ?: 0.0
    val bVal = bonus.toDoubleOrNull() ?: 0.0
    val aVal = advDed.toDoubleOrNull() ?: 0.0
    val pVal = ppeDed.toDoubleOrNull() ?: 0.0
    val sVal = statutoryDed.toDoubleOrNull() ?: 0.0
    val xVal = otherDed.toDoubleOrNull() ?: 0.0
    val net = (wVal + oVal + bVal) - (aVal + pVal + sVal + xVal)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New F&F Settlement" else "Update F&F Settlement") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SearchableEmployeePickerField(
                    employees = employees,
                    selectedEmployee = selectedEmp,
                    onSelect = { selectedEmp = it },
                    label = "Worker (${employees.size})",
                    dialogTitle = "Select Worker for F&F",
                    testTag = "fnf_worker_picker"
                )
                if (prefill != null && (prefill.advanceBalance > 0 || prefill.unreturnedPpeItems.isNotEmpty())) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                    ) {
                        Text(
                            "Auto-detected: Advance ${PayrollFormatters.formatInr(prefill.advanceBalance)} • ${prefill.unreturnedPpeItems.size} unreturned PPE (${PayrollFormatters.formatInr(prefill.unreturnedPpeValue)})",
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = exitDate,
                        onValueChange = { exitDate = it },
                        label = { Text("Exit Date") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    ExposedDropdownMenuBox(
                        expanded = reasonExpanded,
                        onExpandedChange = { reasonExpanded = it },
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedTextField(
                            value = exitReason,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Reason") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(reasonExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(expanded = reasonExpanded, onDismissRequest = { reasonExpanded = false }) {
                            ExitReason.entries.forEach { r ->
                                DropdownMenuItem(text = { Text(r.label) }, onClick = { exitReason = r.label; reasonExpanded = false })
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField("Pending Wages", pendingWages, { pendingWages = it }, Modifier.weight(1f))
                    NumField("OT Pay", otPay, { otPay = it }, Modifier.weight(1f))
                }
                NumField("Bonus / Arrears / Gratuity", bonus, { bonus = it }, Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField("Advance Ded.", advDed, { advDed = it }, Modifier.weight(1f))
                    NumField("PPE Ded.", ppeDed, { ppeDed = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField("PF/ESIC/PT Ded.", statutoryDed, { statutoryDed = it }, Modifier.weight(1f))
                    NumField("Other Ded.", otherDed, { otherDed = it }, Modifier.weight(1f))
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Net F&F Payable", fontWeight = FontWeight.SemiBold)
                        Text(
                            PayrollFormatters.formatInr(net),
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = markInactive, onCheckedChange = { markInactive = it })
                    Text("Mark worker Inactive & save exit date", style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isSettled, onCheckedChange = { isSettled = it })
                    Text("Mark settlement Paid / Settled", style = MaterialTheme.typography.bodySmall)
                }
                if (aVal > 0 && existing?.advanceRecoveryLogged != true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = logRecovery, onCheckedChange = { logRecovery = it })
                        Text("Auto-log Advance Recovery entry", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (prefill != null && prefill.unreturnedPpeItems.isNotEmpty() && existing == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = deductPpe, onCheckedChange = { deductPpe = it })
                        Text("Close ${prefill.unreturnedPpeItems.size} unreturned PPE items", style = MaterialTheme.typography.bodySmall)
                    }
                }
                OutlinedTextField(
                    value = remarks,
                    onValueChange = { remarks = it },
                    label = { Text("Remarks / No-Dues Note") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val emp = selectedEmp ?: return@Button
                    val st = ExitSettlement(
                        id = existing?.id.orEmpty(),
                        employeeId = emp.id,
                        employeeName = emp.fullName,
                        empCode = emp.empCode,
                        firmId = emp.firmId,
                        siteLocation = emp.siteLocation,
                        dateOfJoining = emp.dateOfJoining,
                        dateOfExit = exitDate.trim(),
                        exitReason = exitReason,
                        pendingWages = wVal,
                        otPay = oVal,
                        bonusOrArrears = bVal,
                        advanceDeduction = aVal,
                        ppeDeduction = pVal,
                        statutoryDeduction = sVal,
                        otherDeduction = xVal,
                        netSettlement = net,
                        settlementStatus = if (isSettled) SettlementStatus.SETTLED.name else SettlementStatus.PENDING.name,
                        paymentDate = if (isSettled) PayrollFormatters.todayIso() else existing?.paymentDate.orEmpty(),
                        settledPpeIdsCsv = existing?.settledPpeIdsCsv.orEmpty(),
                        advanceRecoveryLogged = existing?.advanceRecoveryLogged ?: false,
                        remarks = remarks.trim()
                    )
                    val ppeIds = if (deductPpe) prefill?.unreturnedPpeItems?.map { it.id }.orEmpty() else emptyList()
                    onSave(st, markInactive, logRecovery, ppeIds)
                },
                enabled = selectedEmp != null
            ) { Text("Save F&F") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun NumField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter { ch -> ch.isDigit() || ch == '.' }) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier
    )
}
