package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DefaultFirms
import com.example.data.model.Employee
import com.example.data.model.EmploymentStatus
import com.example.ui.theme.JetBrainsMono
import com.example.util.AffectedWorker
import com.example.util.AnomalySeverity
import com.example.util.PayrollAnomaly

fun matchesEmployeeQuery(emp: Employee, rawQuery: String): Boolean {
    val q = rawQuery.trim()
    if (q.isEmpty()) return true
    return emp.fullName.contains(q, ignoreCase = true) ||
        emp.empCode.contains(q, ignoreCase = true) ||
        emp.siteLocation.contains(q, ignoreCase = true) ||
        emp.designation.contains(q, ignoreCase = true) ||
        emp.mobileNumber.contains(q, ignoreCase = true) ||
        emp.firmName.contains(q, ignoreCase = true) ||
        emp.uanNumber.contains(q, ignoreCase = true) ||
        emp.esiNumber.contains(q, ignoreCase = true)
}

@Composable
fun SearchableEmployeePickerField(
    employees: List<Employee>,
    selectedEmployee: Employee?,
    onSelect: (Employee) -> Unit,
    label: String = "Worker",
    placeholder: String = "Tap to search & select worker",
    dialogTitle: String = "Select Worker",
    modifier: Modifier = Modifier,
    testTag: String = "searchable_employee_picker"
) {
    var showDialog by remember { mutableStateOf(false) }

    val displayText = remember(selectedEmployee) {
        selectedEmployee?.let { emp ->
            listOf(emp.fullName, emp.siteLocation, emp.empCode)
                .filter { it.isNotBlank() }
                .joinToString(" • ")
        }.orEmpty()
    }

    Box(modifier = modifier) {
        OutlinedTextField(
            value = displayText,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            singleLine = true,
            trailingIcon = {
                Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Open worker search")
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
        // Full-surface transparent clickable overlay so tapping anywhere opens the searchable picker
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable { showDialog = true }
        )
    }

    if (showDialog) {
        SearchableEmployeePickerDialog(
            title = dialogTitle,
            employees = employees,
            selectedEmployeeId = selectedEmployee?.id,
            onDismiss = { showDialog = false },
            onSelect = { emp ->
                onSelect(emp)
                showDialog = false
            }
        )
    }
}

@Composable
fun SearchableEmployeePickerDialog(
    title: String,
    employees: List<Employee>,
    selectedEmployeeId: String?,
    onDismiss: () -> Unit,
    onSelect: (Employee) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(employees, query) {
        employees.filter { matchesEmployeeQuery(it, query) }
            .sortedWith(
                compareByDescending<Employee> { it.id == selectedEmployeeId }
                    .thenBy { it.statusEnum == EmploymentStatus.INACTIVE }
                    .thenBy { it.fullName.lowercase() }
            )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Showing ${filtered.size} of ${employees.size} workers",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search name, code, site, phone…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("employee_picker_search_input")
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 320.dp)
                ) {
                    if (filtered.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "No workers match \"$query\"",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(contentPadding = PaddingValues(vertical = 4.dp)) {
                            items(filtered, key = { it.id }) { emp ->
                                val isSelected = emp.id == selectedEmployeeId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelect(emp) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = emp.fullName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val meta = buildList {
                                            if (emp.empCode.isNotBlank()) add(emp.empCode)
                                            if (emp.siteLocation.isNotBlank()) add(emp.siteLocation)
                                            val firmShort = DefaultFirms.shortLabelForName(emp.firmName)
                                            if (firmShort.isNotBlank()) add(firmShort)
                                            if (emp.statusEnum != EmploymentStatus.ACTIVE) add(emp.statusEnum.label)
                                        }.joinToString(" • ")
                                        Text(
                                            text = meta.ifBlank { emp.designation.ifBlank { "Worker" } },
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun AffectedWorkersDialog(
    anomaly: PayrollAnomaly,
    onDismiss: () -> Unit,
    onOpenWorker: (employeeId: String) -> Unit,
    onOpenActionTool: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(anomaly.affectedWorkers, query) {
        val q = query.trim()
        if (q.isEmpty()) anomaly.affectedWorkers
        else anomaly.affectedWorkers.filter { w ->
            w.fullName.contains(q, ignoreCase = true) ||
                w.empCode.contains(q, ignoreCase = true) ||
                w.siteLocation.contains(q, ignoreCase = true) ||
                w.firmName.contains(q, ignoreCase = true) ||
                w.reason.contains(q, ignoreCase = true)
        }
    }
    val pillColor = when (anomaly.severity) {
        AnomalySeverity.CRITICAL -> MaterialTheme.colorScheme.errorContainer
        AnomalySeverity.WARNING -> MaterialTheme.colorScheme.secondaryContainer
        AnomalySeverity.INFO -> MaterialTheme.colorScheme.primaryContainer
    }
    val pillTextColor = when (anomaly.severity) {
        AnomalySeverity.CRITICAL -> MaterialTheme.colorScheme.onErrorContainer
        AnomalySeverity.WARNING -> MaterialTheme.colorScheme.onSecondaryContainer
        AnomalySeverity.INFO -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = anomaly.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${filtered.size} of ${anomaly.affectedWorkers.size} worker${if (anomaly.affectedWorkers.size == 1) "" else "s"} • Tap any name to open profile",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (anomaly.affectedWorkers.size > 5) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search name, code, site, issue…") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("affected_workers_search_input")
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = 320.dp)
                ) {
                    LazyColumn(contentPadding = PaddingValues(vertical = 4.dp)) {
                        items(filtered, key = { "${it.employeeId}_${it.reason}" }) { worker ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        onOpenWorker(worker.employeeId)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = worker.fullName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val meta = listOf(
                                        worker.empCode,
                                        worker.siteLocation.ifBlank { "No Site" },
                                        DefaultFirms.shortLabelForName(worker.firmName)
                                    ).filter { it.isNotBlank() }.joinToString(" • ")
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (worker.reason.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = pillColor
                                        ) {
                                            Text(
                                                text = worker.reason,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Medium,
                                                color = pillTextColor,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "Open ${worker.fullName}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onOpenActionTool()
                },
                modifier = Modifier.testTag("affected_workers_action_button")
            ) {
                Text(anomaly.actionLabel)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
