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
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.WorkspacePremium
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
import com.example.ui.components.SiteDropdownField
import com.example.data.model.Employee
import com.example.data.model.EmploymentStatus
import com.example.data.model.PayrollFormatters
import com.example.data.model.SkillLevel
import com.example.data.model.UiState
import com.example.ui.components.CompactFilterDropdown
import com.example.ui.components.CrewBookSearchField
import com.example.ui.components.EmployeeAvatar
import com.example.ui.components.EmployeeShareSheet
import com.example.ui.components.EmptyStateView
import com.example.ui.components.EmploymentStatusPill
import com.example.ui.components.FilterDropdownOption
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
    onOpenAllInOneImport: () -> Unit = {},
    skillLevels: List<SkillLevel> = emptyList(),
    onOpenSkillLevels: () -> Unit = {},
    onAssignSkillToEmployees: (
        employeeIds: List<String>,
        skill: SkillLevel,
        applyActualRates: Boolean,
        applyComplianceRates: Boolean,
        onDone: () -> Unit
    ) -> Unit = { _, _, _, _, _ -> },
    onAssignSkillWithDesignation: ((
        employeeIds: List<String>,
        skill: SkillLevel,
        applyActualRates: Boolean,
        applyComplianceRates: Boolean,
        updateDesignation: Boolean,
        onDone: () -> Unit
    ) -> Unit)? = null,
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
    var showAssignSkillDialog by remember { mutableStateOf(false) }
    var selectedSkillFilter by remember { mutableStateOf("ALL") } // ALL, UNASSIGNED, or skillLevel.id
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

        val scopedSkillLevels = remember(skillLevels, selectedFirmId, selectedSite) {
            skillLevels.filter { it.matchesFirmAndSite(selectedFirmId, selectedSite) }
        }
        LaunchedEffect(scopedSkillLevels) {
            if (selectedSkillFilter != "ALL" && selectedSkillFilter != "UNASSIGNED" &&
                scopedSkillLevels.none { it.id == selectedSkillFilter }
            ) {
                selectedSkillFilter = "ALL"
            }
        }
        val statusOptions = remember {
            EmployeeFilter.entries.map { f ->
                FilterDropdownOption(value = f, label = f.label)
            }
        }
        val skillOptions = remember(scopedSkillLevels) {
            buildList {
                add(FilterDropdownOption(value = "ALL", label = "All Skills"))
                scopedSkillLevels.forEach { sk ->
                    add(
                        FilterDropdownOption(
                            value = sk.id,
                            label = sk.name,
                            subtitle = if (sk.isSiteSpecific) sk.siteLocation else null
                        )
                    )
                }
                add(FilterDropdownOption(value = "UNASSIGNED", label = "No Skill Assigned"))
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CompactFilterDropdown(
                label = "Status",
                selectedValue = activeFilter,
                options = statusOptions,
                onSelect = onFilterChange,
                isHighlighted = activeFilter != EmployeeFilter.ACTIVE,
                testTag = "employee_status_dropdown",
                modifier = Modifier.weight(0.95f)
            )
            CompactFilterDropdown(
                label = "Skill Level",
                selectedValue = selectedSkillFilter,
                options = skillOptions,
                onSelect = { selectedSkillFilter = it },
                isHighlighted = selectedSkillFilter != "ALL",
                testTag = "employee_skill_dropdown",
                modifier = Modifier.weight(1.25f)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        when (employeesState) {
            is UiState.Loading -> {
                com.example.ui.components.ShimmerListSkeleton(
                    count = 6,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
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
                val filtered = remember(all, selectedFirmId, selectedSite, searchQuery, activeFilter, selectedSkillFilter, sortOrder) {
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
                        val matchesSkill = when (selectedSkillFilter) {
                            "ALL" -> true
                            "UNASSIGNED" -> emp.skillLevelId.isBlank()
                            else -> emp.skillLevelId == selectedSkillFilter
                        }
                        val matchesQuery = q.isEmpty() ||
                            emp.fullName.lowercase().contains(q) ||
                            emp.empCode.lowercase().contains(q) ||
                            emp.designation.lowercase().contains(q) ||
                            emp.skillLevelName.lowercase().contains(q) ||
                            emp.siteLocation.lowercase().contains(q) ||
                            emp.mobileNumber.contains(q) ||
                            emp.aadhaarNumber.contains(q) ||
                            emp.uanNumber.contains(q) ||
                            emp.esiNumber.contains(q) ||
                            emp.panNumber.lowercase().contains(q)
                        matchesFirm && matchesSite && matchesFilter && matchesSkill && matchesQuery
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
                        description = "Tap Add Crew to enter employees one by one or bulk import a PF / ESIC CSV.",
                        actionLabel = "Add Crew",
                        onActionClick = onAddEmployee,
                        actionTestTag = "employees_empty_add_button"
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
                                    onClick = { showAssignSkillDialog = true },
                                    enabled = selectedIds.isNotEmpty() && !isSaving,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier.testTag("assign_skill_selected_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WorkspacePremium,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Skill", maxLines = 1)
                                }
                                Spacer(modifier = Modifier.width(4.dp))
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
                                    onClick = onOpenAllInOneImport,
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.testTag("employees_open_importer_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.UploadFile,
                                        contentDescription = "All-in-One Import",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Import", maxLines = 1)
                                }
                                TextButton(
                                    onClick = onOpenSkillLevels,
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.testTag("employees_open_skills_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WorkspacePremium,
                                        contentDescription = "Skill Levels",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Skills", maxLines = 1)
                                }
                                TextButton(
                                    onClick = onOpenRateSheets,
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Text("Rates", maxLines = 1)
                                }
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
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

    if (showAssignSkillDialog) {
        val selectedEmployees = remember(allLoadedEmployees, selectedIds) {
            allLoadedEmployees.filter { it.id in selectedIds }
        }
        val selectedFirms = selectedEmployees.map { it.firmId }.distinct()
        val commonFirm = if (selectedFirms.size == 1) selectedFirms.first() else selectedFirmId
        val selectedSites = selectedEmployees.map { it.siteLocation }.filter { it.isNotBlank() }.distinct()
        val commonSite = if (selectedSites.size == 1) selectedSites.first() else selectedSite
        val bulkSkills = skillLevels.filter { it.matchesFirmAndSite(commonFirm, commonSite) }
            .ifEmpty { skillLevels }
        AssignSkillBulkDialog(
            selectedEmployees = selectedEmployees,
            skillLevels = bulkSkills,
            firms = firms,
            isSaving = isSaving,
            onDismiss = { if (!isSaving) showAssignSkillDialog = false },
            onOpenManageSkills = {
                showAssignSkillDialog = false
                onOpenSkillLevels()
            },
            onConfirm = { skill, applyActual, applyComp, updateDesig ->
                val ids = selectedIds.toList()
                val done: () -> Unit = {
                    showAssignSkillDialog = false
                    selectionMode = false
                    selectedIds = emptySet()
                }
                if (onAssignSkillWithDesignation != null) {
                    onAssignSkillWithDesignation(ids, skill, applyActual, applyComp, updateDesig, done)
                } else {
                    onAssignSkillToEmployees(ids, skill, applyActual, applyComp, done)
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
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = borderStroke,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("employee_card_${employee.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onClick() },
                    modifier = Modifier.testTag("select_checkbox_${employee.id}")
                )
            }
            EmployeeAvatar(
                fullName = employee.fullName,
                photoBase64 = employee.photoBase64,
                size = 40.dp
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // Line 1: Pin + Name + Code
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (employee.isPinned) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "Pinned",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Text(
                        text = employee.fullName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (employee.statusEnum != EmploymentStatus.ACTIVE) {
                        Text(
                            text = "• ${employee.statusEnum.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1
                        )
                    }
                }
                // Line 2: Compact metadata (Site / Firm / Rate or Missing KYC)
                val firmShort = if (showFirmBadge && employee.firmName.isNotBlank()) {
                    DefaultFirms.shortLabelForName(employee.firmName).replace(" Eng.", "")
                } else ""
                val rateTag = when {
                    employee.actualDailyRate > 0.0 -> "₹${PayrollFormatters.formatNumber(employee.actualDailyRate)}/d"
                    employee.complianceDailyRate > 0.0 -> "₹${PayrollFormatters.formatNumber(employee.complianceDailyRate)}/d"
                    else -> ""
                }
                val line2 = buildList {
                    if (employee.skillLevelName.isNotBlank()) add(employee.skillLevelName)
                    if (firmShort.isNotBlank()) add(firmShort)
                    if (employee.siteLocation.isNotBlank()) add(employee.siteLocation)
                    if (rateTag.isNotBlank()) add(rateTag)
                    if (employee.empCode.isNotBlank() && rateTag.isBlank()) add(employee.empCode)
                    if (!employee.hasCompleteKyc) add("${employee.missingKycItems.size} due")
                }.joinToString(" • ").ifBlank { "Tap for details" }
                Text(
                    text = line2,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = if (rateTag.isNotBlank()) JetBrainsMono else MaterialTheme.typography.labelSmall.fontFamily
                    ),
                    color = if (!employee.hasCompleteKyc) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (hasTenDigitMobile) {
                        IconButton(onClick = onWhatsApp) {
                            Icon(
                                imageVector = Icons.Rounded.Chat,
                                contentDescription = "WhatsApp ${employee.fullName}",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(onClick = onGenerateSlip) {
                        Icon(
                            imageVector = Icons.Rounded.ReceiptLong,
                            contentDescription = "Generate slip for ${employee.fullName}",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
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
        DefaultSites.canonicalSiteName(customSiteName)
    } else if (chosenSiteKey == UNASSIGNED_SITE_SENTINEL) {
        ""
    } else {
        DefaultSites.canonicalSiteName(chosenSiteKey)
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

                SiteDropdownField(
                    label = "Destination site",
                    selectedSite = if (effectiveSite.isBlank()) DefaultSites.ALL_SITES else effectiveSite,
                    availableSites = firmSites,
                    onSiteSelected = { picked ->
                        if (picked == DefaultSites.ALL_SITES) {
                            chosenSiteKey = UNASSIGNED_SITE_SENTINEL
                            customSiteName = ""
                        } else {
                            chosenSiteKey = DefaultSites.canonicalSiteName(picked)
                            customSiteName = ""
                        }
                    },
                    includeAllOption = true,
                    allOptionLabel = "Unassigned",
                    allowAddNew = true,
                    onAddNewSite = { newSite ->
                        chosenSiteKey = DefaultSites.canonicalSiteName(newSite)
                        customSiteName = ""
                    },
                    testTag = "move_site_dropdown"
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssignSkillBulkDialog(
    selectedEmployees: List<Employee>,
    skillLevels: List<SkillLevel>,
    firms: List<BusinessProfile>,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onOpenManageSkills: () -> Unit,
    onConfirm: (SkillLevel, Boolean, Boolean, Boolean) -> Unit
) {
    val selectedCount = selectedEmployees.size
    var chosenId by remember(skillLevels) { mutableStateOf(skillLevels.firstOrNull()?.id.orEmpty()) }
    var applyActual by remember { mutableStateOf(true) }
    var applyComp by remember { mutableStateOf(true) }
    var updateDesignation by remember { mutableStateOf(true) }
    val chosen = skillLevels.firstOrNull { it.id == chosenId }

    val oldActAvg = remember(selectedEmployees) {
        if (selectedEmployees.isEmpty()) 0.0 else selectedEmployees.map { it.actualDailyRate }.average()
    }
    val oldCompAvg = remember(selectedEmployees) {
        if (selectedEmployees.isEmpty()) 0.0 else selectedEmployees.map { it.complianceDailyRate }.average()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Assign / Upgrade Skill ($selectedCount crew)") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (skillLevels.isEmpty()) {
                    Text(
                        text = "No skill levels created yet. Create tiers like Unskilled, Semi-Skilled, or Skilled once with their rates.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = onOpenManageSkills, modifier = Modifier.fillMaxWidth()) {
                        Text("Open Skill Levels")
                    }
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        skillLevels.forEach { sk ->
                            FilterChip(
                                selected = chosenId == sk.id,
                                onClick = { chosenId = sk.id },
                                label = { Text(sk.name, maxLines = 1) }
                            )
                        }
                    }
                    chosen?.let { sk ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = sk.scopeBadge(firms),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Actual: ${if (sk.actualDailyRate > 0) "${PayrollFormatters.formatInr(sk.actualDailyRate)}/d" else "—"}  •  OT ${if (sk.actualOtHourlyRate > 0) "${PayrollFormatters.formatInr(sk.actualOtHourlyRate, true)}/hr" else "—"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = JetBrainsMono
                                )
                                Text(
                                    text = "Compliance: ${if (sk.complianceDailyRate > 0) "${PayrollFormatters.formatInr(sk.complianceDailyRate)}/d" else "—"}  •  OT ${if (sk.complianceOtHourlyRate > 0) "${PayrollFormatters.formatInr(sk.complianceOtHourlyRate, true)}/hr" else "—"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = JetBrainsMono
                                )
                                if (applyActual && sk.actualDailyRate > 0.0) {
                                    val actDelta = com.example.util.HrLettersPdfGenerator.computeRateDelta(oldActAvg, sk.actualDailyRate)
                                    Text(
                                        text = "Avg Actual: ${PayrollFormatters.formatInr(oldActAvg)} → ${PayrollFormatters.formatInr(sk.actualDailyRate)}/d (${actDelta.formatted})",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMono,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (applyComp && sk.complianceDailyRate > 0.0) {
                                    val compDelta = com.example.util.HrLettersPdfGenerator.computeRateDelta(oldCompAvg, sk.complianceDailyRate)
                                    Text(
                                        text = "Avg Comp: ${PayrollFormatters.formatInr(oldCompAvg)} → ${PayrollFormatters.formatInr(sk.complianceDailyRate)}/d (${compDelta.formatted})",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMono,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { updateDesignation = !updateDesignation }
                    ) {
                        Checkbox(checked = updateDesignation, onCheckedChange = { updateDesignation = it })
                        Text("Update Designation / Trade from Skill", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable { applyActual = !applyActual }
                        ) {
                            Checkbox(checked = applyActual, onCheckedChange = { applyActual = it })
                            Text("Actual Rates", style = MaterialTheme.typography.bodySmall)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable { applyComp = !applyComp }
                        ) {
                            Checkbox(checked = applyComp, onCheckedChange = { applyComp = it })
                            Text("Comp. Rates", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (chosen != null) {
                Button(
                    onClick = { onConfirm(chosen, applyActual, applyComp, updateDesignation) },
                    enabled = !isSaving,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(if (isSaving) "Applying…" else "Apply to $selectedCount")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Cancel") }
        }
    )
}

