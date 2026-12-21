package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultFirms
import com.example.data.model.DefaultSites
import com.example.data.model.Employee
import com.example.data.model.EmploymentStatus
import com.example.data.model.PayrollFormatters
import com.example.data.model.UiState
import com.example.ui.components.CrewBookSearchField
import com.example.ui.components.EmployeeAvatar
import com.example.ui.components.EmployeeShareSheet
import com.example.ui.components.EmptyStateView
import com.example.ui.components.EmploymentStatusPill
import com.example.ui.components.FirmBadge
import com.example.ui.components.FirmSwitcherBar
import com.example.ui.components.SiteSwitcherBar
import com.example.ui.theme.JetBrainsMono
import com.example.ui.viewmodel.EmployeeFilter

private const val UNASSIGNED_SITE_SENTINEL = "__UNASSIGNED_SITE__"

private enum class EmployeeSort(val label: String) {
    NAME("Name A–Z"),
    RATE("Highest Rate"),
    SITE("Site"),
    DOJ("DOJ")
}

@Composable
fun EmployeesScreen(
    employeesState: UiState<List<Employee>>,
    firms: List<BusinessProfile>,
    selectedFirmId: String,
    selectedSite: String,
    searchQuery: String,
    activeFilter: EmployeeFilter,
    onSelectFirm: (String) -> Unit,
    onSelectSite: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterChange: (EmployeeFilter) -> Unit,
    onEmployeeClick: (String) -> Unit,
    onAddEmployee: () -> Unit,
    onImportEcr: () -> Unit,
    onOpenRateSheets: () -> Unit,
    onGenerateSlipForEmployee: (String) -> Unit,
    isSaving: Boolean = false,
    onMoveEmployeesToSite: (
        employeeIds: List<String>,
        targetSite: String,
        targetFirm: BusinessProfile?,
        onDone: () -> Unit
    ) -> Unit = { _, _, _, _ -> }
) {
    val context = LocalContext.current
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var shareTargetEmployees by remember { mutableStateOf<List<Employee>?>(null) }
    var shareTargetTitle by remember { mutableStateOf<String?>(null) }
    var sortOrder by remember { mutableStateOf(EmployeeSort.NAME) }
    var showSortMenu by remember { mutableStateOf(false) }

    val allLoadedEmployees = (employeesState as? UiState.Success)?.data.orEmpty()

    LaunchedEffect(allLoadedEmployees) {
        if (selectedIds.isNotEmpty()) {
            val validIds = allLoadedEmployees.mapTo(HashSet()) { it.id }
            val pruned = selectedIds.intersect(validIds)
            if (pruned.size != selectedIds.size) {
                selectedIds = pruned
                if (pruned.isEmpty()) selectionMode = false
            }
        }
    }

    BackHandler(enabled = selectionMode) {
        selectionMode = false
        selectedIds = emptySet()
    }

    val allKnownSites = remember(firms, allLoadedEmployees) {
        (firms.flatMap { it.sitesList } + allLoadedEmployees.map { it.siteLocation.trim() })
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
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
        val activeFirmForSites = firms.firstOrNull { it.id == selectedFirmId }
        val availableSites = remember(activeFirmForSites, allLoadedEmployees, selectedFirmId, allKnownSites) {
            if (activeFirmForSites != null) {
                DefaultSites.sitesForFirm(activeFirmForSites, allLoadedEmployees)
            } else {
                allKnownSites
            }
        }
        if (availableSites.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            SiteSwitcherBar(
                sites = availableSites,
                selectedSite = selectedSite,
                onSelectSite = onSelectSite
            )
        }
        Spacer(modifier = Modifier.height(8.dp))

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            CrewBookSearchField(
                query = searchQuery,
                onQueryChange = onSearchChange,
                placeholder = "Search name, UAN, ESI, code, mobile, Aadhaar...",
                testTag = "employee_search_input"
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EmployeeFilter.entries.forEach { filter ->
                FilterChip(
                    selected = activeFilter == filter,
                    onClick = { onFilterChange(filter) },
                    label = { Text(filter.label) },
                    modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}")
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        when (employeesState) {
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
                    Text(
                        text = employeesState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            is UiState.Success -> {
                val all = employeesState.data
                val filtered = remember(all, selectedFirmId, selectedSite, searchQuery, activeFilter, sortOrder) {
                    val q = searchQuery.trim().lowercase()
                    val matched = all.filter { emp ->
                        val matchesFirm = selectedFirmId == DefaultFirms.ALL_FIRMS_ID || emp.firmId == selectedFirmId
                        val matchesSite = selectedSite == DefaultSites.ALL_SITES ||
                            emp.siteLocation.equals(selectedSite, ignoreCase = true)
                        val matchesFilter = when (activeFilter) {
                            EmployeeFilter.ALL -> true
                            EmployeeFilter.ACTIVE -> emp.statusEnum == EmploymentStatus.ACTIVE
                            EmployeeFilter.ON_LEAVE -> emp.statusEnum == EmploymentStatus.ON_LEAVE
                            EmployeeFilter.INACTIVE -> emp.statusEnum == EmploymentStatus.INACTIVE
                            EmployeeFilter.KYC_PENDING -> !emp.hasCompleteKyc
                        }
                        val matchesQuery = q.isEmpty() ||
                            emp.fullName.lowercase().contains(q) ||
                            emp.empCode.lowercase().contains(q) ||
                            emp.designation.lowercase().contains(q) ||
                            emp.siteLocation.lowercase().contains(q) ||
                            emp.mobileNumber.contains(q) ||
                            emp.aadhaarNumber.contains(q) ||
                            emp.uanNumber.contains(q) ||
                            emp.esiNumber.contains(q) ||
                            emp.panNumber.lowercase().contains(q)
                        matchesFirm && matchesSite && matchesFilter && matchesQuery
                    }
                    val sorted = when (sortOrder) {
                        EmployeeSort.NAME -> matched.sortedWith(
                            compareByDescending<Employee> { it.isPinned }.thenBy { it.fullName.lowercase() }
                        )
                        EmployeeSort.RATE -> matched.sortedWith(
                            compareByDescending<Employee> { it.isPinned }
                                .thenByDescending { maxOf(it.actualDailyRate, it.complianceDailyRate, it.totalPackageMonthly) }
                                .thenBy { it.fullName.lowercase() }
                        )
                        EmployeeSort.SITE -> matched.sortedWith(
                            compareByDescending<Employee> { it.isPinned }
                                .thenBy { it.siteLocation.ifBlank { "zzz" }.lowercase() }
                                .thenBy { it.fullName.lowercase() }
                        )
                        EmployeeSort.DOJ -> matched.sortedWith(
                            compareByDescending<Employee> { it.isPinned }
                                .thenBy { dojSortKey(it.dateOfJoining) }
                                .thenBy { it.fullName.lowercase() }
                        )
                    }
                    sorted
                }

                if (all.isEmpty()) {
                    EmptyStateView(
                        drawableRes = R.drawable.img_empty_crew,
                        title = "Build your crew directory",
                        description = "Import your PF / ESIC ECR to add names & UANs in bulk, or add employees one by one.",
                        actionLabel = "Import PF / ESIC ECR",
                        onActionClick = onImportEcr,
                        actionTestTag = "employees_empty_import_button"
                    )
                } else if (filtered.isEmpty()) {
                    EmptyStateView(
                        drawableRes = R.drawable.img_empty_crew,
                        title = "No matching employees",
                        description = "Try switching the firm filter or clearing your search.",
                        actionLabel = "Add Employee",
                        onActionClick = onAddEmployee
                    )
                } else {
                    val filteredIds = remember(filtered) { filtered.mapTo(HashSet()) { it.id } }
                    val allFilteredSelected = filteredIds.isNotEmpty() && filteredIds.all { it in selectedIds }

                    AnimatedVisibility(
                        visible = selectionMode,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            tonalElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .testTag("selection_action_bar")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        selectionMode = false
                                        selectedIds = emptySet()
                                    },
                                    modifier = Modifier.testTag("exit_selection_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Exit selection mode",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Text(
                                    text = "${selectedIds.size} selected",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        selectedIds = if (allFilteredSelected) {
                                            selectedIds - filteredIds
                                        } else {
                                            selectedIds + filteredIds
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier.testTag("select_all_employees_button")
                                ) {
                                    Text(
                                        text = if (allFilteredSelected) "Clear" else "All",
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val selected = allLoadedEmployees.filter { it.id in selectedIds }
                                        if (selected.isNotEmpty()) {
                                            shareTargetTitle = "Selected Crew (${selected.size})"
                                            shareTargetEmployees = selected
                                        }
                                    },
                                    enabled = selectedIds.isNotEmpty() && !isSaving,
                                    modifier = Modifier.testTag("share_selected_employees_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = "Share selected employees",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Button(
                                    onClick = { showMoveDialog = true },
                                    enabled = selectedIds.isNotEmpty() && !isSaving,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier.testTag("move_selected_site_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DriveFileMove,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Move", maxLines = 1)
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = !selectionMode,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${filtered.size} ${if (filtered.size == 1) "employee" else "employees"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            Row(
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Box {
                                    TextButton(
                                        onClick = { showSortMenu = true },
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier.testTag("sort_employees_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                                            contentDescription = "Sort employees",
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (sortOrder == EmployeeSort.NAME) "Sort" else sortOrder.label,
                                            maxLines = 1
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showSortMenu,
                                        onDismissRequest = { showSortMenu = false }
                                    ) {
                                        EmployeeSort.entries.forEach { option ->
                                            DropdownMenuItem(
                                                text = { Text(option.label) },
                                                trailingIcon = if (sortOrder == option) {
                                                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                                } else null,
                                                onClick = {
                                                    sortOrder = option
                                                    showSortMenu = false
                                                }
                                            )
                                        }
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        selectionMode = true
                                        selectedIds = emptySet()
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.testTag("select_employees_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Checklist,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Select", maxLines = 1)
                                }
                                TextButton(
                                    onClick = {
                                        val firmLabel = firms.firstOrNull { it.id == selectedFirmId }
                                            ?.let { DefaultFirms.shortLabelFor(it) } ?: "All Firms"
                                        val siteSuffix = if (selectedSite != DefaultSites.ALL_SITES) " • $selectedSite" else ""
                                        shareTargetTitle = "$firmLabel$siteSuffix (${filtered.size})"
                                        shareTargetEmployees = filtered
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.testTag("share_filtered_crew_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = "Share employee list",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Share", maxLines = 1)
                                }
                                TextButton(
                                    onClick = onOpenRateSheets,
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Text("Rates", maxLines = 1)
                                }
                                TextButton(
                                    onClick = onImportEcr,
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.UploadFile,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("ECR", maxLines = 1)
                                }
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filtered, key = { it.id }) { employee ->
                            val isSelected = employee.id in selectedIds
                            EmployeeListCard(
                                employee = employee,
                                showFirmBadge = selectedFirmId == DefaultFirms.ALL_FIRMS_ID,
                                selectionMode = selectionMode,
                                isSelected = isSelected,
                                onClick = {
                                    if (selectionMode) {
                                        selectedIds = if (isSelected) selectedIds - employee.id else selectedIds + employee.id
                                    } else {
                                        onEmployeeClick(employee.id)
                                    }
                                },
                                onLongClick = {
                                    if (!selectionMode) {
                                        selectionMode = true
                                        selectedIds = setOf(employee.id)
                                    } else {
                                        selectedIds = if (isSelected) selectedIds - employee.id else selectedIds + employee.id
                                    }
                                },
                                onCall = {
                                    if (employee.mobileNumber.isNotBlank()) {
                                        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${employee.mobileNumber}"))
                                        context.startActivity(intent)
                                    }
                                },
                                onWhatsApp = {
                                    openWhatsAppChat(context, employee.mobileNumber)
                                },
                                onGenerateSlip = { onGenerateSlipForEmployee(employee.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showMoveDialog) {
        val selectedEmployees = remember(allLoadedEmployees, selectedIds) {
            allLoadedEmployees.filter { it.id in selectedIds }
        }
        MoveEmployeesSiteDialog(
            selectedCount = selectedEmployees.size,
            firms = firms,
            defaultFirmId = selectedFirmId,
            existingSites = allKnownSites,
            isSaving = isSaving,
            onDismiss = { if (!isSaving) showMoveDialog = false },
            onConfirm = { targetSite, targetFirm ->
                val ids = selectedIds.toList()
                onMoveEmployeesToSite(ids, targetSite, targetFirm) {
                    showMoveDialog = false
                    selectionMode = false
                    selectedIds = emptySet()
                }
            }
        )
    }

    shareTargetEmployees?.let { targetList ->
        EmployeeShareSheet(
            employees = targetList,
            firms = firms,
            title = shareTargetTitle,
            onDismiss = {
                shareTargetEmployees = null
                shareTargetTitle = null
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EmployeeListCard(
    employee: Employee,
    showFirmBadge: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCall: () -> Unit,
    onWhatsApp: () -> Unit,
    onGenerateSlip: () -> Unit
) {
    val containerColor = if (selectionMode && isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val borderStroke = if (selectionMode && isSelected) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = borderStroke,
        tonalElevation = if (selectionMode && isSelected) 2.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("employee_card_${employee.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectionMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onClick() },
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .testTag("select_checkbox_${employee.id}")
                    )
                }
                EmployeeAvatar(
                    fullName = employee.fullName,
                    photoBase64 = employee.photoBase64,
                    size = 52.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (employee.isPinned) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = "Pinned",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = employee.fullName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (employee.empCode.isNotBlank()) {
                            Text(
                                text = employee.empCode,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    val roleOrUan = when {
                        employee.designation.isNotBlank() -> employee.designation
                        employee.uanNumber.isNotBlank() -> "UAN: ${employee.uanNumber}"
                        else -> "Manpower Staff"
                    }
                    Text(
                        text = roleOrUan,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = if (employee.designation.isBlank() && employee.uanNumber.isNotBlank()) JetBrainsMono else MaterialTheme.typography.bodySmall.fontFamily
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EmploymentStatusPill(status = employee.statusEnum)
                        if (showFirmBadge && employee.firmName.isNotBlank()) {
                            FirmBadge(firmName = employee.firmName)
                        }
                        if (employee.siteLocation.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = employee.siteLocation,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (!employee.hasCompleteKyc) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = "Incomplete KYC",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Missing: ${employee.missingKycItems.joinToString(", ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Text(
                            text = "Base Pkg: ${PayrollFormatters.formatInr(employee.totalPackageMonthly)}/mo",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (!selectionMode) {
                    val hasTenDigitMobile = extractIndianMobile10(employee.mobileNumber) != null
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (employee.mobileNumber.isNotBlank()) {
                            IconButton(onClick = onCall) {
                                Icon(
                                    imageVector = Icons.Rounded.Call,
                                    contentDescription = "Call ${employee.fullName}",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (hasTenDigitMobile) {
                            IconButton(onClick = onWhatsApp) {
                                Icon(
                                    imageVector = Icons.Rounded.Chat,
                                    contentDescription = "WhatsApp ${employee.fullName}",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        IconButton(onClick = onGenerateSlip) {
                            Icon(
                                imageVector = Icons.Rounded.ReceiptLong,
                                contentDescription = "Generate salary slip for ${employee.fullName}",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun extractIndianMobile10(raw: String): String? {
    val digits = raw.filter { it.isDigit() }
    return when {
        digits.length == 10 -> digits
        digits.length == 12 && digits.startsWith("91") -> digits.substring(2)
        digits.length > 10 -> digits.takeLast(10)
        else -> null
    }
}

private fun openWhatsAppChat(context: Context, mobileNumber: String) {
    val digits = extractIndianMobile10(mobileNumber) ?: run {
        Toast.makeText(context, "Valid 10-digit mobile number missing.", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        val uri = Uri.parse("https://wa.me/91$digits")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, "Could not open WhatsApp.", Toast.LENGTH_SHORT).show()
    }
}

private fun dojSortKey(rawDoj: String): String {
    val trimmed = rawDoj.trim()
    if (trimmed.isEmpty()) return "9999-99-99"
    val parts = trimmed.split("-", "/")
    return if (parts.size == 3 && parts[2].length == 4) {
        "${parts[2]}-${parts[1].padStart(2, '0')}-${parts[0].padStart(2, '0')}"
    } else if (parts.size == 3 && parts[0].length == 4) {
        "${parts[0]}-${parts[1].padStart(2, '0')}-${parts[2].padStart(2, '0')}"
    } else {
        "9998-$trimmed"
    }
}

private fun csvEscape(value: String): String {
    val escaped = value.replace("\"", "\"\"")
    return if (escaped.contains(',') || escaped.contains('"') || escaped.contains('\n')) {
        "\"$escaped\""
    } else {
        escaped
    }
}

private fun shareCrewCsv(context: Context, employees: List<Employee>) {
    if (employees.isEmpty()) {
        Toast.makeText(context, "No employees to export.", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        val dir = File(context.cacheDir, "salary_slips").apply { mkdirs() }
        val file = File(dir, "CrewBook_Roster.csv")
        val header = listOf(
            "Firm", "Site", "Emp Code", "Name", "Status", "Designation",
            "Mobile", "Gender", "DOB", "DOJ", "UAN", "ESIC IP", "IFSC",
            "Actual Daily Rate", "Compliance Daily Rate", "Notes"
        ).joinToString(",")
        val body = employees.joinToString("\n") { emp ->
            listOf(
                emp.firmName,
                emp.siteLocation,
                emp.empCode,
                emp.fullName,
                emp.statusEnum.label,
                emp.designation,
                emp.mobileNumber,
                emp.gender,
                emp.dateOfBirth,
                emp.dateOfJoining,
                emp.uanNumber,
                emp.esiNumber,
                emp.ifscCode,
                if (emp.actualDailyRate > 0.0) PayrollFormatters.formatNumber(emp.actualDailyRate) else "",
                if (emp.complianceDailyRate > 0.0) PayrollFormatters.formatNumber(emp.complianceDailyRate) else "",
                emp.notes
            ).joinToString(",") { csvEscape(it) }
        }
        file.writeText("$header\n$body\n", Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "CrewBook Employee Roster (${employees.size})")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Roster CSV"))
    } catch (e: Exception) {
        Toast.makeText(context, e.localizedMessage ?: "Failed to export CSV.", Toast.LENGTH_SHORT).show()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoveEmployeesSiteDialog(
    selectedCount: Int,
    firms: List<BusinessProfile>,
    defaultFirmId: String,
    existingSites: List<String>,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (targetSite: String, targetFirm: BusinessProfile?) -> Unit
) {
    var chosenSiteKey by remember { mutableStateOf(existingSites.firstOrNull() ?: UNASSIGNED_SITE_SENTINEL) }
    var customSiteName by remember { mutableStateOf("") }
    var targetFirmId by remember { mutableStateOf<String?>(null) }

    val resolvedTargetFirm = remember(targetFirmId, firms) {
        targetFirmId?.let { id -> firms.firstOrNull { it.id == id } }
    }
    val firmSites = remember(resolvedTargetFirm, defaultFirmId, firms, existingSites) {
        val activeFirm = resolvedTargetFirm ?: firms.firstOrNull { it.id == defaultFirmId }
        if (activeFirm != null && activeFirm.sitesList.isNotEmpty()) {
            (activeFirm.sitesList + existingSites).distinctBy { it.lowercase() }
        } else {
            existingSites
        }
    }

    val effectiveSite = if (customSiteName.isNotBlank()) {
        customSiteName.trim()
    } else if (chosenSiteKey == UNASSIGNED_SITE_SENTINEL) {
        ""
    } else {
        chosenSiteKey
    }

    val canConfirm = !isSaving && (customSiteName.isNotBlank() || chosenSiteKey.isNotEmpty())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Move $selectedCount ${if (selectedCount == 1) "employee" else "employees"}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Choose destination site. Rates, attendance, and KYC records remain unchanged.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Destination site",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        firmSites.forEach { site ->
                            FilterChip(
                                selected = customSiteName.isBlank() && chosenSiteKey.equals(site, ignoreCase = true),
                                onClick = {
                                    chosenSiteKey = site
                                    customSiteName = ""
                                },
                                label = { Text(site) },
                                modifier = Modifier.testTag("move_site_chip_${site.lowercase().replace(" ", "_")}")
                            )
                        }
                        FilterChip(
                            selected = customSiteName.isBlank() && chosenSiteKey == UNASSIGNED_SITE_SENTINEL,
                            onClick = {
                                chosenSiteKey = UNASSIGNED_SITE_SENTINEL
                                customSiteName = ""
                            },
                            label = { Text("Unassigned") },
                            modifier = Modifier.testTag("move_site_chip_unassigned")
                        )
                    }
                }

                OutlinedTextField(
                    value = customSiteName,
                    onValueChange = { customSiteName = it },
                    label = { Text("Or enter new site name") },
                    placeholder = { Text("e.g., Birlanu Plant 2") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("move_new_site_input")
                )

                if (firms.size > 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Firm (optional)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = targetFirmId == null,
                                onClick = { targetFirmId = null },
                                label = { Text("Keep current") }
                            )
                            firms.forEach { firm ->
                                FilterChip(
                                    selected = targetFirmId == firm.id,
                                    onClick = { targetFirmId = firm.id },
                                    label = { Text(DefaultFirms.shortLabelFor(firm)) }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(effectiveSite, resolvedTargetFirm) },
                enabled = canConfirm,
                modifier = Modifier.testTag("confirm_move_site_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Moving...")
                } else {
                    Text(if (effectiveSite.isEmpty()) "Clear Site" else "Move to $effectiveSite")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text("Cancel")
            }
        }
    )
}
