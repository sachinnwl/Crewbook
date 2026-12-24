package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.example.data.model.DefaultFirms
import com.example.data.model.DefaultSites
import com.example.data.model.Employee
import com.example.data.model.PayrollFormatters
import com.example.ui.components.matchesEmployeeQuery
import com.example.util.HrLetterType
import com.example.util.HrLettersPdfGenerator
import com.example.util.SalarySlipPdfGenerator
import kotlinx.coroutines.launch

@Composable
fun HrLettersScreen(
    firms: List<BusinessProfile>,
    employees: List<Employee>,
    preselectedEmployeeId: String = ""
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preEmp = remember(preselectedEmployeeId, employees) { employees.firstOrNull { it.id == preselectedEmployeeId } }

    var selectedType by remember { mutableStateOf(HrLetterType.OFFER_LETTER) }
    var selectedFirmId by remember { mutableStateOf(preEmp?.firmId ?: firms.firstOrNull()?.id ?: DefaultFirms.UTILITY_ID) }
    var selectedSite by remember { mutableStateOf(preEmp?.siteLocation?.ifBlank { DefaultSites.ALL_SITES } ?: DefaultSites.ALL_SITES) }
    var selectedIds by remember(preEmp) { mutableStateOf(if (preEmp != null) setOf(preEmp.id) else emptySet()) }
    var searchQuery by remember { mutableStateOf("") }
    var clientCompany by remember { mutableStateOf("") }
    var validUntil by remember { mutableStateOf("") }
    var dailyRateNote by remember { mutableStateOf("") }
    var isGenerating by remember { mutableStateOf(false) }

    val firm = remember(firms, selectedFirmId) { firms.firstOrNull { it.id == selectedFirmId } }
    val sites = remember(firm, employees) { DefaultSites.sitesForFirm(firm, employees) }
    val candidates = remember(employees, selectedFirmId, selectedSite) {
        employees.filter { emp ->
            emp.firmId == selectedFirmId &&
                (selectedSite == DefaultSites.ALL_SITES || emp.siteLocation.equals(selectedSite, ignoreCase = true))
        }.sortedBy { it.fullName.lowercase() }
    }
    val visibleCandidates = remember(candidates, searchQuery) {
        if (searchQuery.isBlank()) candidates else candidates.filter { matchesEmployeeQuery(it, searchQuery) }
    }
    val selectedWorkers = remember(candidates, selectedIds) {
        candidates.filter { it.id in selectedIds }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Letter Type", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                items(HrLetterType.entries) { t ->
                    FilterChip(selected = selectedType == t, onClick = {
                        selectedType = t
                        if (t != HrLetterType.GATE_PASS_REQUEST && selectedIds.size > 1) {
                            selectedIds = setOfNotNull(selectedIds.firstOrNull())
                        }
                    }, label = { Text(t.label) })
                }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(firms, key = { it.id }) { f ->
                    FilterChip(selected = selectedFirmId == f.id, onClick = { selectedFirmId = f.id; selectedSite = DefaultSites.ALL_SITES; selectedIds = emptySet() }, label = { Text(DefaultFirms.shortLabelFor(f)) })
                }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = selectedSite == DefaultSites.ALL_SITES, onClick = { selectedSite = DefaultSites.ALL_SITES }, label = { Text("All Sites") }) }
                items(sites) { s -> FilterChip(selected = selectedSite == s, onClick = { selectedSite = s }, label = { Text(s) }) }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = clientCompany, onValueChange = { clientCompany = it }, label = { Text("Client Company Name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (selectedType == HrLetterType.GATE_PASS_REQUEST) {
                    OutlinedTextField(value = validUntil, onValueChange = { validUntil = it }, label = { Text("Valid Until (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (selectedType == HrLetterType.OFFER_LETTER) {
                    OutlinedTextField(value = dailyRateNote, onValueChange = { dailyRateNote = it }, label = { Text("Custom Wage Note (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (selectedType == HrLetterType.GATE_PASS_REQUEST) "Select Workers (${selectedWorkers.size})" else "Select Worker",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (selectedType == HrLetterType.GATE_PASS_REQUEST && visibleCandidates.isNotEmpty()) {
                        val allVisibleSelected = visibleCandidates.all { it.id in selectedIds }
                        FilterChip(
                            selected = allVisibleSelected,
                            onClick = {
                                val visibleIds = visibleCandidates.map { it.id }.toSet()
                                selectedIds = if (allVisibleSelected) selectedIds - visibleIds else selectedIds + visibleIds
                            },
                            label = { Text(if (allVisibleSelected) "Clear Visible" else "Select All (${visibleCandidates.size})") }
                        )
                    }
                }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search worker by name, code, site…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("hr_letters_search_input")
                )
            }
        }
        items(visibleCandidates, key = { it.id }) { emp ->
            val checked = emp.id in selectedIds
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().clickable {
                    selectedIds = if (selectedType == HrLetterType.GATE_PASS_REQUEST) {
                        if (checked) selectedIds - emp.id else selectedIds + emp.id
                    } else {
                        setOf(emp.id)
                    }
                }
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = checked, onCheckedChange = {
                        selectedIds = if (selectedType == HrLetterType.GATE_PASS_REQUEST) {
                            if (it) selectedIds + emp.id else selectedIds - emp.id
                        } else {
                            if (it) setOf(emp.id) else emptySet()
                        }
                    })
                    Column(Modifier.weight(1f)) {
                        Text(emp.fullName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text("${emp.empCode} • ${emp.designation.ifBlank { "Worker" }} • ${emp.siteLocation}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            Button(
                onClick = {
                    if (selectedWorkers.isEmpty() || isGenerating) return@Button
                    isGenerating = true
                    scope.launch {
                        val siteName = if (selectedSite == DefaultSites.ALL_SITES) selectedWorkers.first().siteLocation.ifBlank { "Contract Site" } else selectedSite
                        HrLettersPdfGenerator.generateLetterPdf(
                            context = context,
                            type = selectedType,
                            profile = firm,
                            employees = selectedWorkers,
                            siteName = siteName,
                            clientCompanyName = clientCompany.trim(),
                            validUntilIso = validUntil.trim(),
                            dailyRateNote = dailyRateNote.trim()
                        ).onSuccess { file ->
                            SalarySlipPdfGenerator.sharePdfFile(context, file, "${selectedType.label} — $siteName", "")
                        }.onFailure {
                            Toast.makeText(context, it.message ?: "PDF failed", Toast.LENGTH_SHORT).show()
                        }
                        isGenerating = false
                    }
                },
                enabled = selectedWorkers.isNotEmpty() && !isGenerating,
                modifier = Modifier.fillMaxWidth().testTag("hr_letter_generate_button")
            ) {
                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (isGenerating) "Generating PDF…" else "Generate & Share ${selectedType.label}")
            }
        }
    }
}
