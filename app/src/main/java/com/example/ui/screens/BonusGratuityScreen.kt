package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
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
import androidx.compose.ui.unit.dp
import com.example.data.model.AttendanceEntry
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultFirms
import com.example.data.model.Employee
import com.example.data.model.PayrollFormatters
import com.example.ui.components.matchesEmployeeQuery
import com.example.ui.theme.JetBrainsMono
import com.example.util.ClraRegisterExporter
import com.example.util.LifecycleAndStatutoryEngine
import com.example.util.XlsxEngine
import kotlinx.coroutines.launch

@Composable
fun BonusGratuityScreen(
    firms: List<BusinessProfile>,
    employees: List<Employee>,
    attendance: List<AttendanceEntry>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedFirmId by remember { mutableStateOf(DefaultFirms.ALL_FIRMS_ID) }
    var fyStartYear by remember { mutableIntStateOf(LifecycleAndStatutoryEngine.currentFinancialYearStart()) }
    var bonusPct by remember { mutableDoubleStateOf(8.33) }
    var fixedTermOneYear by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val filteredEmployees = remember(employees, selectedFirmId) {
        employees.filter { selectedFirmId == DefaultFirms.ALL_FIRMS_ID || it.firmId == selectedFirmId }
    }
    val bonusRows = remember(filteredEmployees, attendance, fyStartYear, bonusPct) {
        LifecycleAndStatutoryEngine.calculateBonusTable(filteredEmployees, attendance, fyStartYear, bonusPct)
    }
    val gratuityRows = remember(filteredEmployees, fixedTermOneYear) {
        LifecycleAndStatutoryEngine.calculateGratuityTable(filteredEmployees, fixedTermOneYear)
    }
    val visibleBonusRows = remember(bonusRows, searchQuery) {
        if (searchQuery.isBlank()) bonusRows else bonusRows.filter { matchesEmployeeQuery(it.employee, searchQuery) }
    }
    val visibleGratuityRows = remember(gratuityRows, searchQuery) {
        if (searchQuery.isBlank()) gratuityRows else gratuityRows.filter { matchesEmployeeQuery(it.employee, searchQuery) }
    }
    val fyLabel = LifecycleAndStatutoryEngine.fyLabel(fyStartYear)

    Column(Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Bonus (${PayrollFormatters.formatNumber(bonusPct)}%)") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Gratuity (15/26)") })
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { FilterChip(selected = selectedFirmId == DefaultFirms.ALL_FIRMS_ID, onClick = { selectedFirmId = DefaultFirms.ALL_FIRMS_ID }, label = { Text("All Firms") }) }
                    items(firms, key = { it.id }) { f -> FilterChip(selected = selectedFirmId == f.id, onClick = { selectedFirmId = f.id }, label = { Text(DefaultFirms.shortLabelFor(f)) }) }
                }
            }

            if (selectedTab == 0) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf(8.33, 10.0, 12.0, 15.0, 20.0)) { pct ->
                            FilterChip(selected = bonusPct == pct, onClick = { bonusPct = pct }, label = { Text("${PayrollFormatters.formatNumber(pct)}%") })
                        }
                    }
                }
                item {
                    val total = bonusRows.sumOf { it.bonusAmount }
                    val elig = bonusRows.count { it.eligible }
                    SummaryStripCard("Projected Bonus • $fyLabel", PayrollFormatters.formatInr(total), "$elig of ${bonusRows.size} eligible (≥30 days)")
                }
            } else {
                item {
                    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text("Fixed-Term 1-Year Eligibility", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("Off = 5 yrs regular | On = 1 yr FTE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = fixedTermOneYear, onCheckedChange = { fixedTermOneYear = it })
                        }
                    }
                }
                item {
                    val total = gratuityRows.sumOf { it.gratuityAmount }
                    val elig = gratuityRows.count { it.eligible }
                    SummaryStripCard("Gratuity Provision", PayrollFormatters.formatInr(total), "$elig eligible • Formula: (Wage × 15 × Yrs) / 26")
                }
            }

            item {
                Button(
                    onClick = {
                        scope.launch {
                            ClraRegisterExporter.exportBonusGratuityXlsx(context, fyLabel, bonusRows, gratuityRows)
                                .onSuccess { file -> XlsxEngine.shareXlsxFile(context, file, "Bonus & Gratuity — $fyLabel", "") }
                                .onFailure { Toast.makeText(context, it.message ?: "Export failed", Toast.LENGTH_SHORT).show() }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("bonus_gratuity_export_btn")
                ) {
                    Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Export Bonus & Gratuity Workbook (.xlsx)")
                }
            }

            item {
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
                    modifier = Modifier.fillMaxWidth().testTag("bonus_gratuity_search_input")
                )
            }

            if (selectedTab == 0) {
                items(visibleBonusRows, key = { it.employee.id }) { row ->
                    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(row.employee.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text("${row.employee.siteLocation} • ${PayrollFormatters.formatNumber(row.daysWorked)} days • Wages ${PayrollFormatters.formatInr(row.annualWages)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(PayrollFormatters.formatInr(row.bonusAmount), style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono), fontWeight = FontWeight.Bold, color = if (row.eligible) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(if (row.eligible) "Eligible" else "<30 days", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            } else {
                items(visibleGratuityRows, key = { it.employee.id }) { row ->
                    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(row.employee.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text("DOJ: ${PayrollFormatters.formatReadableDate(row.employee.dateOfJoining)} • ${PayrollFormatters.formatNumber(row.serviceYears)} yrs", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(PayrollFormatters.formatInr(row.gratuityAmount), style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono), fontWeight = FontWeight.Bold, color = if (row.eligible) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(if (row.eligible) "${row.roundedYears} yrs" else "Not eligible", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryStripCard(title: String, value: String, subtitle: String) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(value, style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMono), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
        }
    }
}
