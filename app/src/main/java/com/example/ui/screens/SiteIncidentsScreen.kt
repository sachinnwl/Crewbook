package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultSites
import com.example.data.model.Employee
import com.example.ui.components.SiteDropdownField
import com.example.data.model.IncidentCategory
import com.example.data.model.IncidentClaimStatus
import com.example.data.model.IncidentSeverity
import com.example.data.model.IncidentStatus
import com.example.data.model.PayrollFormatters
import com.example.data.model.SiteIncident
import com.example.ui.components.CompactEmptyState
import com.example.ui.theme.JetBrainsMono
import com.example.util.ClraRegisterExporter
import com.example.util.SalarySlipPdfGenerator
import kotlinx.coroutines.launch

@Composable
fun SiteIncidentsScreen(
    firms: List<BusinessProfile>,
    employees: List<Employee>,
    incidents: List<SiteIncident>,
    onSaveIncident: (SiteIncident, () -> Unit) -> Unit,
    onDeleteIncident: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var statusFilter by remember { mutableStateOf<IncidentStatus?>(null) }
    var editing by remember { mutableStateOf<SiteIncident?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    val firmMap = remember(firms) { firms.associateBy { it.id } }
    val filtered = remember(incidents, statusFilter) {
        incidents.filter { statusFilter == null || it.statusEnum == statusFilter }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editing = null; showDialog = true },
                modifier = Modifier.testTag("incident_add_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Log safety incident")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(selected = statusFilter == null, onClick = { statusFilter = null }, label = { Text("All (${incidents.size})") })
                    }
                    items(IncidentStatus.entries) { st ->
                        val c = incidents.count { it.statusEnum == st }
                        FilterChip(
                            selected = statusFilter == st,
                            onClick = { statusFilter = if (statusFilter == st) null else st },
                            label = { Text("${st.label} ($c)") }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    CompactEmptyState(
                        icon = Icons.Rounded.HealthAndSafety,
                        title = "Zero safety incidents recorded",
                        subtitle = "Log injuries, near misses, violations, client complaints, or ESIC/WC claim cases.",
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                }
            } else {
                items(filtered, key = { it.id }) { inc ->
                    val isSevere = inc.severityEnum == IncidentSeverity.MAJOR || inc.severityEnum == IncidentSeverity.CRITICAL
                    Card(
                        onClick = { editing = inc; showDialog = true },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, if (isSevere && inc.statusEnum != IncidentStatus.CLOSED) MaterialTheme.colorScheme.error.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "${inc.categoryEnum.label} • ${inc.siteLocation.ifBlank { "General Site" }}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "${PayrollFormatters.formatReadableDate(inc.incidentDate)} • Claim: ${inc.claimStatusEnum.label}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isSevere) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        inc.severityEnum.label,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSevere) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                            if (inc.employeeNamesSummary.isNotBlank()) {
                                Text("Worker(s): ${inc.employeeNamesSummary}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            }
                            if (inc.description.isNotBlank()) {
                                Text(inc.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            ClraRegisterExporter.exportIncidentPdf(context, firmMap[inc.firmId], inc)
                                                .onSuccess { file ->
                                                    SalarySlipPdfGenerator.sharePdfFile(context, file, "HSE Incident — ${inc.siteLocation}", "")
                                                }
                                                .onFailure { Toast.makeText(context, it.message ?: "PDF failed", Toast.LENGTH_SHORT).show() }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("PDF")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val txt = "HSE Incident (${inc.severityEnum.label}): ${inc.categoryEnum.label} at ${inc.siteLocation} on ${PayrollFormatters.formatReadableDate(inc.incidentDate)}. Worker: ${inc.employeeNamesSummary}. Details: ${inc.description}. Action: ${inc.actionTaken}."
                                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"; putExtra(Intent.EXTRA_TEXT, txt)
                                        }, "Share Incident Report"))
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Share")
                                }
                                IconButton(onClick = { onDeleteIncident(inc.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete incident", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        IncidentFormDialog(
            firms = firms,
            employees = employees,
            existing = editing,
            onDismiss = { showDialog = false },
            onSave = { inc -> onSaveIncident(inc) { showDialog = false } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IncidentFormDialog(
    firms: List<BusinessProfile>,
    employees: List<Employee>,
    existing: SiteIncident?,
    onDismiss: () -> Unit,
    onSave: (SiteIncident) -> Unit
) {
    var category by remember { mutableStateOf(existing?.categoryEnum ?: IncidentCategory.NEAR_MISS) }
    var catExp by remember { mutableStateOf(false) }
    var severity by remember { mutableStateOf(existing?.severityEnum ?: IncidentSeverity.MINOR) }
    var sevExp by remember { mutableStateOf(false) }
    var claim by remember { mutableStateOf(existing?.claimStatusEnum ?: IncidentClaimStatus.NA) }
    var claimExp by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(existing?.statusEnum ?: IncidentStatus.OPEN) }
    var statusExp by remember { mutableStateOf(false) }
    var firmId by remember { mutableStateOf(existing?.firmId ?: firms.firstOrNull()?.id.orEmpty()) }
    var site by remember { mutableStateOf(existing?.siteLocation ?: "") }
    var date by remember { mutableStateOf(existing?.incidentDate ?: PayrollFormatters.todayIso()) }
    var workerNames by remember { mutableStateOf(existing?.employeeNamesSummary ?: "") }
    var desc by remember { mutableStateOf(existing?.description ?: "") }
    var action by remember { mutableStateOf(existing?.actionTaken ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Log Site Incident" else "Update Incident") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(expanded = catExp, onExpandedChange = { catExp = it }) {
                    OutlinedTextField(value = category.label, onValueChange = {}, readOnly = true, label = { Text("Category") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(catExp) }, modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable))
                    ExposedDropdownMenu(expanded = catExp, onDismissRequest = { catExp = false }) {
                        IncidentCategory.entries.forEach { DropdownMenuItem(text = { Text(it.label) }, onClick = { category = it; catExp = false }) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExposedDropdownMenuBox(expanded = sevExp, onExpandedChange = { sevExp = it }, modifier = Modifier.weight(1f)) {
                        OutlinedTextField(value = severity.label, onValueChange = {}, readOnly = true, label = { Text("Severity") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(sevExp) }, modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable))
                        ExposedDropdownMenu(expanded = sevExp, onDismissRequest = { sevExp = false }) {
                            IncidentSeverity.entries.forEach { DropdownMenuItem(text = { Text(it.label) }, onClick = { severity = it; sevExp = false }) }
                        }
                    }
                    ExposedDropdownMenuBox(expanded = statusExp, onExpandedChange = { statusExp = it }, modifier = Modifier.weight(1f)) {
                        OutlinedTextField(value = status.label, onValueChange = {}, readOnly = true, label = { Text("Status") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(statusExp) }, modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable))
                        ExposedDropdownMenu(expanded = statusExp, onDismissRequest = { statusExp = false }) {
                            IncidentStatus.entries.forEach { DropdownMenuItem(text = { Text(it.label) }, onClick = { status = it; statusExp = false }) }
                        }
                    }
                }
                val incSites = remember(firms, firmId, employees) {
                    DefaultSites.sitesForFirm(firms.firstOrNull { it.id == firmId }, employees)
                }
                SiteDropdownField(
                    label = "Site",
                    selectedSite = site,
                    availableSites = incSites,
                    onSiteSelected = { site = DefaultSites.canonicalSiteName(it) },
                    allowAddNew = true,
                    testTag = "incident_site_dropdown"
                )
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = workerNames, onValueChange = { workerNames = it }, label = { Text("Worker Name(s)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                ExposedDropdownMenuBox(expanded = claimExp, onExpandedChange = { claimExp = it }) {
                    OutlinedTextField(value = claim.label, onValueChange = {}, readOnly = true, label = { Text("ESIC / WC Claim Status") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(claimExp) }, modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable))
                    ExposedDropdownMenu(expanded = claimExp, onDismissRequest = { claimExp = false }) {
                        IncidentClaimStatus.entries.forEach { DropdownMenuItem(text = { Text(it.label) }, onClick = { claim = it; claimExp = false }) }
                    }
                }
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("What happened?") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = action, onValueChange = { action = it }, label = { Text("Corrective action taken") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        SiteIncident(
                            id = existing?.id.orEmpty(),
                            firmId = firmId,
                            siteLocation = DefaultSites.canonicalSiteName(site),
                            incidentDate = date.trim(),
                            category = category.name,
                            severity = severity.name,
                            employeeIdsCsv = existing?.employeeIdsCsv.orEmpty(),
                            employeeNamesSummary = workerNames.trim(),
                            description = desc.trim(),
                            actionTaken = action.trim(),
                            claimStatus = claim.name,
                            status = status.name
                        )
                    )
                },
                enabled = site.isNotBlank() && desc.isNotBlank()
            ) { Text("Save Report") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
