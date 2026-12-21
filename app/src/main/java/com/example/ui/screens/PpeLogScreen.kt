package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultFirms
import com.example.data.model.Employee
import com.example.data.model.PayrollFormatters
import com.example.data.model.PpeIssue
import com.example.data.model.PpeStatus
import com.example.ui.components.DatePickerField
import com.example.ui.theme.JetBrainsMono

private enum class PpeFilterChip(val label: String) {
    ISSUED("Issued"),
    ALL("All"),
    RETURNED("Returned"),
    LOST_DAMAGED("Lost / Damaged")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PpeLogScreen(
    firms: List<BusinessProfile>,
    employees: List<Employee>,
    issues: List<PpeIssue>,
    initialFirmId: String,
    preselectedEmployeeId: String? = null,
    isSaving: Boolean,
    onBack: () -> Unit,
    onSaveIssue: (PpeIssue) -> Unit,
    onDeleteIssue: (String) -> Unit
) {
    var activeFirmId by remember { mutableStateOf(initialFirmId) }
    var activeFilter by remember { mutableStateOf(PpeFilterChip.ISSUED) }
    var workerFilterId by remember { mutableStateOf(preselectedEmployeeId.orEmpty()) }
    var showIssueDialog by remember { mutableStateOf(false) }
    var pendingDeleteIssue by remember { mutableStateOf<PpeIssue?>(null) }

    val firmFiltered = remember(issues, activeFirmId, workerFilterId) {
        issues.filter { issue ->
            (activeFirmId == DefaultFirms.ALL_FIRMS_ID || issue.firmId == activeFirmId) &&
                (workerFilterId.isBlank() || issue.employeeId == workerFilterId)
        }
    }

    val unreturnedItems = remember(firmFiltered) { firmFiltered.filter { it.statusEnum == PpeStatus.ISSUED } }
    val unreturnedCount = remember(unreturnedItems) { unreturnedItems.sumOf { it.quantity.coerceAtLeast(1) } }
    val unreturnedValue = remember(unreturnedItems) { unreturnedItems.sumOf { it.totalCost } }

    val displayItems = remember(firmFiltered, activeFilter) {
        when (activeFilter) {
            PpeFilterChip.ISSUED -> firmFiltered.filter { it.statusEnum == PpeStatus.ISSUED }
            PpeFilterChip.ALL -> firmFiltered
            PpeFilterChip.RETURNED -> firmFiltered.filter { it.statusEnum == PpeStatus.RETURNED }
            PpeFilterChip.LOST_DAMAGED -> firmFiltered.filter {
                it.statusEnum == PpeStatus.LOST || it.statusEnum == PpeStatus.DAMAGED
            }
        }
    }

    val workerFilterName = remember(employees, workerFilterId) {
        employees.firstOrNull { it.id == workerFilterId }?.fullName
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("PPE & Uniform Log", fontWeight = FontWeight.Bold)
                        if (workerFilterName != null) {
                            Text(
                                text = workerFilterName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("ppe_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showIssueDialog = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Issue Item") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("ppe_issue_fab")
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Firm Filter Row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = activeFirmId == DefaultFirms.ALL_FIRMS_ID,
                        onClick = { activeFirmId = DefaultFirms.ALL_FIRMS_ID },
                        label = { Text("All Firms") }
                    )
                    firms.forEach { firm ->
                        FilterChip(
                            selected = activeFirmId == firm.id,
                            onClick = { activeFirmId = firm.id },
                            label = { Text(DefaultFirms.shortLabelFor(firm)) }
                        )
                    }
                    if (workerFilterId.isNotBlank()) {
                        FilterChip(
                            selected = true,
                            onClick = { workerFilterId = "" },
                            label = { Text("Clear Worker Filter") }
                        )
                    }
                }
            }

            // Summary Banner
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.HealthAndSafety,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "UNRETURNED GEAR",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "$unreturnedCount ${if (unreturnedCount == 1) "item" else "items"} out",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "VALUE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                            Text(
                                text = PayrollFormatters.formatInr(unreturnedValue),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            // Status Filter Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PpeFilterChip.entries.forEach { chip ->
                        FilterChip(
                            selected = activeFilter == chip,
                            onClick = { activeFilter = chip },
                            label = { Text(chip.label) },
                            modifier = Modifier.testTag("ppe_filter_${chip.name.lowercase()}")
                        )
                    }
                }
            }

            if (displayItems.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Engineering,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "No PPE records in this view",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Tap \"Issue Item\" to log helmets, safety shoes, uniforms, tools, or ID badges issued to your crew.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(displayItems, key = { it.id }) { issue ->
                    PpeIssueCard(
                        issue = issue,
                        firmShort = firms.firstOrNull { it.id == issue.firmId }?.let { DefaultFirms.shortLabelFor(it) }.orEmpty(),
                        onMarkStatus = { newStatus ->
                            val retDate = if (newStatus == PpeStatus.RETURNED) PayrollFormatters.todayIso() else issue.returnDate
                            onSaveIssue(issue.copy(status = newStatus.name, returnDate = retDate))
                        },
                        onDelete = { pendingDeleteIssue = issue }
                    )
                }
            }
        }
    }

    if (showIssueDialog) {
        val candidateWorkers = employees.filter {
            activeFirmId == DefaultFirms.ALL_FIRMS_ID || it.firmId == activeFirmId
        }.ifEmpty { employees }
        IssuePpeDialog(
            employees = candidateWorkers,
            defaultEmployeeId = workerFilterId.ifBlank { candidateWorkers.firstOrNull()?.id.orEmpty() },
            isSaving = isSaving,
            onDismiss = { showIssueDialog = false },
            onSave = { issue ->
                onSaveIssue(issue)
                showIssueDialog = false
            }
        )
    }

    pendingDeleteIssue?.let { issue ->
        AlertDialog(
            onDismissRequest = { pendingDeleteIssue = null },
            title = { Text("Delete PPE Record?") },
            text = { Text("Remove ${issue.quantity}× ${issue.category} for ${issue.employeeName}?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteIssue(issue.id)
                        pendingDeleteIssue = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteIssue = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PpeIssueCard(
    issue: PpeIssue,
    firmShort: String,
    onMarkStatus: (PpeStatus) -> Unit,
    onDelete: () -> Unit
) {
    val status = issue.statusEnum
    val badgeColor = when (status) {
        PpeStatus.ISSUED -> MaterialTheme.colorScheme.tertiaryContainer
        PpeStatus.RETURNED -> MaterialTheme.colorScheme.secondaryContainer
        PpeStatus.LOST, PpeStatus.DAMAGED -> MaterialTheme.colorScheme.errorContainer
    }
    val badgeTextColor = when (status) {
        PpeStatus.ISSUED -> MaterialTheme.colorScheme.onTertiaryContainer
        PpeStatus.RETURNED -> MaterialTheme.colorScheme.onSecondaryContainer
        PpeStatus.LOST, PpeStatus.DAMAGED -> MaterialTheme.colorScheme.onErrorContainer
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${issue.quantity}× ${issue.category}" +
                            if (issue.itemLabel.isNotBlank()) " • ${issue.itemLabel}" else "",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = buildString {
                            append(issue.employeeName.ifBlank { "Worker" })
                            if (issue.siteLocation.isNotBlank()) append(" • ${issue.siteLocation}")
                            if (firmShort.isNotBlank()) append(" ($firmShort)")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(shape = RoundedCornerShape(10.dp), color = badgeColor) {
                    Text(
                        text = status.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = badgeTextColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Issued: ${PayrollFormatters.formatReadableDate(issue.issueDate)}" +
                        if (issue.returnDate.isNotBlank()) " • Ret: ${PayrollFormatters.formatReadableDate(issue.returnDate)}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (issue.totalCost > 0.0) {
                    Text(
                        text = PayrollFormatters.formatInr(issue.totalCost),
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (issue.note.isNotBlank()) {
                Text(
                    text = issue.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (status == PpeStatus.ISSUED) {
                    OutlinedButton(
                        onClick = { onMarkStatus(PpeStatus.RETURNED) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Return", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onMarkStatus(PpeStatus.LOST) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.ReportProblem, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Lost", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onMarkStatus(PpeStatus.DAMAGED) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Damaged", maxLines = 1)
                    }
                } else {
                    TextButton(
                        onClick = { onMarkStatus(PpeStatus.ISSUED) },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Re-mark Issued")
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete PPE entry",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IssuePpeDialog(
    employees: List<Employee>,
    defaultEmployeeId: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (PpeIssue) -> Unit
) {
    var selectedEmpId by remember { mutableStateOf(defaultEmployeeId) }
    var empMenuExpanded by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf(PpeIssue.CATEGORIES.first()) }
    var itemLabel by remember { mutableStateOf("") }
    var qtyText by remember { mutableStateOf("1") }
    var unitCostText by remember { mutableStateOf("") }
    var issueDate by remember { mutableStateOf(PayrollFormatters.todayIso()) }
    var note by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val selectedEmp = employees.firstOrNull { it.id == selectedEmpId }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Issue Safety Gear / Uniform", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = empMenuExpanded,
                    onExpandedChange = { empMenuExpanded = it }
                ) {
                    OutlinedTextField(
                        value = selectedEmp?.let { "${it.fullName} (${it.siteLocation.ifBlank { "No Site" }})" }
                            ?: "Select Worker",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Worker *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = empMenuExpanded) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = empMenuExpanded,
                        onDismissRequest = { empMenuExpanded = false }
                    ) {
                        employees.forEach { emp ->
                            DropdownMenuItem(
                                text = { Text("${emp.fullName} • ${emp.siteLocation.ifBlank { "Unassigned" }}") },
                                onClick = {
                                    selectedEmpId = emp.id
                                    empMenuExpanded = false
                                    errorMsg = null
                                }
                            )
                        }
                    }
                }

                Text("Category", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PpeIssue.CATEGORIES.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }

                OutlinedTextField(
                    value = itemLabel,
                    onValueChange = { itemLabel = it.take(120) },
                    label = { Text("Size / Brand / Details (Optional)") },
                    placeholder = { Text("e.g. Size 9 Steel Toe") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it.filter { ch -> ch.isDigit() }.take(3) },
                        label = { Text("Qty") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(0.4f)
                    )
                    OutlinedTextField(
                        value = unitCostText,
                        onValueChange = { unitCostText = it.filter { ch -> ch.isDigit() || ch == '.' }.take(8) },
                        label = { Text("Unit Cost (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(0.6f)
                    )
                }

                DatePickerField(
                    label = "Issue Date",
                    isoDate = issueDate,
                    onDateSelected = { issueDate = it }
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(300) },
                    label = { Text("Note (Optional)") },
                    maxLines = 2,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorMsg != null) {
                    Text(errorMsg.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    val emp = selectedEmp
                    if (emp == null) {
                        errorMsg = "Please select a worker."
                        return@Button
                    }
                    val qty = qtyText.toIntOrNull()?.coerceIn(1, 1000) ?: 1
                    val cost = unitCostText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    onSave(
                        PpeIssue(
                            firmId = emp.firmId.ifBlank { DefaultFirms.UTILITY_ID },
                            employeeId = emp.id,
                            employeeName = emp.fullName,
                            siteLocation = emp.siteLocation,
                            category = category,
                            itemLabel = itemLabel.trim(),
                            quantity = qty,
                            unitCost = cost,
                            issueDate = issueDate,
                            status = PpeStatus.ISSUED.name,
                            note = note.trim()
                        )
                    )
                },
                modifier = Modifier.testTag("ppe_dialog_save_button")
            ) {
                Text("Save Issue")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
