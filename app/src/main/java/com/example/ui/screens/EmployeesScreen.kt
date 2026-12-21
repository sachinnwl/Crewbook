package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.example.data.model.Employee
import com.example.data.model.EmploymentStatus
import com.example.data.model.PayrollFormatters
import com.example.data.model.UiState
import com.example.ui.components.CrewBookSearchField
import com.example.ui.components.EmployeeAvatar
import com.example.ui.components.EmptyStateView
import com.example.ui.components.EmploymentStatusPill
import com.example.ui.components.FirmBadge
import com.example.ui.components.FirmSwitcherBar
import com.example.ui.theme.JetBrainsMono
import com.example.ui.viewmodel.EmployeeFilter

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
    onGenerateSlipForEmployee: (String) -> Unit
) {
    val context = LocalContext.current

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
        val allLoadedEmployees = (employeesState as? UiState.Success)?.data.orEmpty()
        val availableSites = remember(activeFirmForSites, allLoadedEmployees, selectedFirmId) {
            if (activeFirmForSites != null) {
                com.example.data.model.DefaultSites.sitesForFirm(activeFirmForSites, allLoadedEmployees)
            } else {
                (firms.flatMap { it.sitesList } + allLoadedEmployees.map { it.siteLocation.trim() })
                    .filter { it.isNotEmpty() }
                    .distinctBy { it.lowercase() }
            }
        }
        if (availableSites.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            com.example.ui.components.SiteSwitcherBar(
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
                val filtered = remember(all, selectedFirmId, selectedSite, searchQuery, activeFilter) {
                    val q = searchQuery.trim().lowercase()
                    all.filter { emp ->
                        val matchesFirm = selectedFirmId == DefaultFirms.ALL_FIRMS_ID || emp.firmId == selectedFirmId
                        val matchesSite = selectedSite == com.example.data.model.DefaultSites.ALL_SITES ||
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${filtered.size} ${if (filtered.size == 1) "employee" else "employees"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row {
                            TextButton(onClick = onOpenRateSheets) {
                                Text("Rate Excel")
                            }
                            TextButton(onClick = onImportEcr) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("ECR")
                            }
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filtered, key = { it.id }) { employee ->
                            EmployeeListCard(
                                employee = employee,
                                showFirmBadge = selectedFirmId == DefaultFirms.ALL_FIRMS_ID,
                                onClick = { onEmployeeClick(employee.id) },
                                onCall = {
                                    if (employee.mobileNumber.isNotBlank()) {
                                        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${employee.mobileNumber}"))
                                        context.startActivity(intent)
                                    }
                                },
                                onGenerateSlip = { onGenerateSlipForEmployee(employee.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmployeeListCard(
    employee: Employee,
    showFirmBadge: Boolean,
    onClick: () -> Unit,
    onCall: () -> Unit,
    onGenerateSlip: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("employee_card_${employee.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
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
