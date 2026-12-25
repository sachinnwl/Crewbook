package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.BusinessProfile
import com.example.data.model.ComplianceRecord
import com.example.data.model.DefaultSites
import com.example.ui.components.SiteDropdownField
import com.example.data.model.ComplianceRecordStatus
import com.example.data.model.ComplianceRecordType
import com.example.data.model.PayrollFormatters
import com.example.ui.components.CompactEmptyState
import com.example.ui.theme.JetBrainsMono
import com.example.util.LifecycleAndStatutoryEngine

@Composable
fun ComplianceVaultScreen(
    firms: List<BusinessProfile>,
    records: List<ComplianceRecord>,
    onSaveRecord: (ComplianceRecord, () -> Unit) -> Unit,
    onDeleteRecord: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var editingRecord by remember { mutableStateOf<ComplianceRecord?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    val monthKey = remember { PayrollFormatters.currentMonthYear() }
    val deadlines = remember(monthKey, records) {
        LifecycleAndStatutoryEngine.buildStatutoryCalendar(monthKey, records)
    }
    val vaultRecords = remember(records) {
        records.filter { it.typeEnum != ComplianceRecordType.STATUTORY_FILING }
    }

    Scaffold(
        floatingActionButton = {
            if (selectedTab == 1) {
                FloatingActionButton(
                    onClick = { editingRecord = null; showDialog = true },
                    modifier = Modifier.testTag("compliance_add_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add licence or policy")
                }
            }
        }
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Calendar (${PayrollFormatters.monthLabelFromKey(monthKey).take(3)})") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Licences & WC (${vaultRecords.size})") })
            }

            if (selectedTab == 0) {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(deadlines, key = { it.id }) { d ->
                        val urgent = !d.isFiled && d.daysRemaining <= 7
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, if (urgent) MaterialTheme.colorScheme.error.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    if (d.isFiled) Icons.Rounded.CheckCircle else Icons.Rounded.CalendarMonth,
                                    contentDescription = null,
                                    tint = if (d.isFiled) MaterialTheme.colorScheme.tertiary else if (urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(d.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(d.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        when {
                                            d.isFiled -> "Filed • Due ${PayrollFormatters.formatReadableDate(d.dueDateIso)}"
                                            d.daysRemaining < 0 -> "Overdue by ${-d.daysRemaining}d • ${PayrollFormatters.formatReadableDate(d.dueDateIso)}"
                                            else -> "Due in ${d.daysRemaining}d • ${PayrollFormatters.formatReadableDate(d.dueDateIso)}"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = if (d.isFiled) MaterialTheme.colorScheme.tertiary else if (d.daysRemaining < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!d.isFiled) {
                                    OutlinedButton(onClick = {
                                        onSaveRecord(
                                            ComplianceRecord(
                                                firmId = firms.firstOrNull()?.id.orEmpty(),
                                                recordType = ComplianceRecordType.STATUTORY_FILING.name,
                                                title = d.title,
                                                referenceNumber = d.id,
                                                issueDate = PayrollFormatters.todayIso(),
                                                expiryDate = d.dueDateIso,
                                                status = ComplianceRecordStatus.FILED.name
                                            )
                                        ) {}
                                    }) { Text("Mark Filed") }
                                }
                            }
                        }
                    }
                }
            } else {
                if (vaultRecords.isEmpty()) {
                    CompactEmptyState(
                        icon = Icons.Rounded.VerifiedUser,
                        title = "No licences or policies yet",
                        subtitle = "Track Labour Licences, WC Policies, Work Orders/POs, Safety Certs & Gate Passes.",
                        modifier = Modifier.padding(24.dp)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(vaultRecords, key = { it.id }) { rec ->
                            val eff = LifecycleAndStatutoryEngine.effectiveComplianceStatus(rec)
                            val daysLeft = LifecycleAndStatutoryEngine.daysBetweenToday(rec.expiryDate)
                            Card(
                                onClick = { editingRecord = rec; showDialog = true },
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(rec.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "${rec.typeEnum.label} • ${rec.siteLocation.ifBlank { "All Sites" }}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = when (eff) {
                                                ComplianceRecordStatus.EXPIRED -> MaterialTheme.colorScheme.errorContainer
                                                ComplianceRecordStatus.EXPIRING -> MaterialTheme.colorScheme.secondaryContainer
                                                else -> MaterialTheme.colorScheme.tertiaryContainer
                                            }
                                        ) {
                                            Text(
                                                daysLeft?.let { if (it < 0) "Expired" else "${it}d left" } ?: eff.label,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            "Ref: ${rec.referenceNumber.ifBlank { "—" }}  •  Exp: ${PayrollFormatters.formatReadableDate(rec.expiryDate)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        IconButton(onClick = { onDeleteRecord(rec.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete record", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        ComplianceRecordDialog(
            firms = firms,
            existing = editingRecord,
            onDismiss = { showDialog = false },
            onSave = { rec -> onSaveRecord(rec) { showDialog = false } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComplianceRecordDialog(
    firms: List<BusinessProfile>,
    existing: ComplianceRecord?,
    onDismiss: () -> Unit,
    onSave: (ComplianceRecord) -> Unit
) {
    val types = remember { ComplianceRecordType.entries.filter { it != ComplianceRecordType.STATUTORY_FILING } }
    var type by remember { mutableStateOf(existing?.typeEnum ?: ComplianceRecordType.LABOUR_LICENCE) }
    var typeExp by remember { mutableStateOf(false) }
    var firmId by remember { mutableStateOf(existing?.firmId ?: firms.firstOrNull()?.id.orEmpty()) }
    var site by remember { mutableStateOf(existing?.siteLocation ?: "") }
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var refNo by remember { mutableStateOf(existing?.referenceNumber ?: "") }
    var issueDate by remember { mutableStateOf(existing?.issueDate ?: PayrollFormatters.todayIso()) }
    var expiryDate by remember { mutableStateOf(existing?.expiryDate ?: "") }
    var maxHead by remember { mutableStateOf(existing?.maxHeadcount?.takeIf { it > 0 }?.toString() ?: "") }
    var note by remember { mutableStateOf(existing?.note ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Compliance Record" else "Edit Compliance Record") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(expanded = typeExp, onExpandedChange = { typeExp = it }) {
                    OutlinedTextField(
                        value = type.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Record Type") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(typeExp) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(expanded = typeExp, onDismissRequest = { typeExp = false }) {
                        types.forEach { t -> DropdownMenuItem(text = { Text(t.label) }, onClick = { type = t; typeExp = false }) }
                    }
                }
                val compSites = remember(firms, firmId) {
                    val f = firms.firstOrNull { it.id == firmId }
                    DefaultSites.parseCsv(f?.sitesCsv.orEmpty()).ifEmpty { listOf("Everest", "Birlanu") }
                }
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title (e.g. Everest WC Policy)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                SiteDropdownField(
                    label = "Site (or All Sites)",
                    selectedSite = if (site.isBlank()) DefaultSites.ALL_SITES else site,
                    availableSites = compSites,
                    onSiteSelected = { picked -> site = if (picked == DefaultSites.ALL_SITES) "" else DefaultSites.canonicalSiteName(picked) },
                    includeAllOption = true,
                    allOptionLabel = "All Sites",
                    allowAddNew = true,
                    testTag = "compliance_site_dropdown"
                )
                OutlinedTextField(value = refNo, onValueChange = { refNo = it }, label = { Text("Licence / Policy / PO Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = issueDate, onValueChange = { issueDate = it }, label = { Text("Issue Date") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = expiryDate, onValueChange = { expiryDate = it }, label = { Text("Expiry Date") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(
                    value = maxHead,
                    onValueChange = { maxHead = it.filter { c -> c.isDigit() } },
                    label = { Text("Licensed Headcount Limit (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Notes / Insurer Contact") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        ComplianceRecord(
                            id = existing?.id.orEmpty(),
                            firmId = firmId,
                            siteLocation = DefaultSites.canonicalSiteName(site),
                            recordType = type.name,
                            title = title.trim(),
                            referenceNumber = refNo.trim(),
                            issueDate = issueDate.trim(),
                            expiryDate = expiryDate.trim(),
                            maxHeadcount = maxHead.toIntOrNull() ?: 0,
                            status = ComplianceRecordStatus.ACTIVE.name,
                            note = note.trim()
                        )
                    )
                },
                enabled = title.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
