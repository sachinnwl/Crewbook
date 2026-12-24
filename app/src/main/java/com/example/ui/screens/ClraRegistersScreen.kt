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
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.data.model.AdvanceEntry
import com.example.data.model.AttendanceEntry
import com.example.data.model.BusinessProfile
import com.example.data.model.DeductionConfig
import com.example.data.model.DefaultFirms
import com.example.data.model.DefaultSites
import com.example.data.model.Employee
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySheetType
import com.example.ui.theme.JetBrainsMono
import com.example.util.ClraFormType
import com.example.util.ClraRegisterExporter
import com.example.util.PayrollCalculator
import com.example.util.SalarySlipPdfGenerator
import com.example.util.XlsxEngine
import kotlinx.coroutines.launch

@Composable
fun ClraRegistersScreen(
    firms: List<BusinessProfile>,
    employees: List<Employee>,
    attendance: List<AttendanceEntry>,
    advances: List<AdvanceEntry>,
    configs: List<DeductionConfig>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedFirmId by remember { mutableStateOf(firms.firstOrNull()?.id ?: DefaultFirms.UTILITY_ID) }
    var selectedSite by remember { mutableStateOf(DefaultSites.ALL_SITES) }
    var selectedMonth by remember { mutableStateOf(PayrollFormatters.currentMonthYear()) }
    var sheetType by remember { mutableStateOf(SalarySheetType.COMPLIANCE) }
    var isExporting by remember { mutableStateOf(false) }

    val selectedFirm = remember(firms, selectedFirmId) { firms.firstOrNull { it.id == selectedFirmId } }
    val sites = remember(selectedFirm, employees) { DefaultSites.sitesForFirm(selectedFirm, employees) }
    val monthOptions = remember { PayrollFormatters.recentMonthOptions(12) }

    val filteredEmployees = remember(employees, selectedFirmId, selectedSite) {
        employees.filter { emp ->
            emp.firmId == selectedFirmId &&
                (selectedSite == DefaultSites.ALL_SITES || emp.siteLocation.equals(selectedSite, ignoreCase = true))
        }
    }
    val salaryRows = remember(filteredEmployees, attendance, configs, selectedFirmId, selectedMonth, sheetType) {
        val cfg = configs.firstOrNull { it.firmId == selectedFirmId && it.sheetType == sheetType.name }
            ?: DeductionConfig.defaultFor(selectedFirmId, sheetType)
        val attMap = attendance.filter { it.monthYear == selectedMonth }.associateBy { it.employeeId }
        filteredEmployees.map { emp ->
            val att = attMap[emp.id] ?: AttendanceEntry(employeeId = emp.id, monthYear = selectedMonth)
            PayrollCalculator.calculateRow(emp, att, cfg, sheetType, selectedMonth, 0.0)
        }
    }
    val filteredAdvances = remember(advances, selectedFirmId, selectedSite, selectedMonth) {
        advances.filter { adv ->
            adv.firmId == selectedFirmId &&
                adv.monthYear == selectedMonth &&
                (selectedSite == DefaultSites.ALL_SITES || adv.siteLocation.equals(selectedSite, ignoreCase = true))
        }
    }
    val siteLabel = if (selectedSite == DefaultSites.ALL_SITES) "All Sites" else selectedSite

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(firms, key = { it.id }) { firm ->
                    FilterChip(
                        selected = selectedFirmId == firm.id,
                        onClick = { selectedFirmId = firm.id; selectedSite = DefaultSites.ALL_SITES },
                        label = { Text(DefaultFirms.shortLabelFor(firm)) }
                    )
                }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(selected = selectedSite == DefaultSites.ALL_SITES, onClick = { selectedSite = DefaultSites.ALL_SITES }, label = { Text("All Sites") })
                }
                items(sites) { site ->
                    FilterChip(selected = selectedSite == site, onClick = { selectedSite = site }, label = { Text(site) })
                }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(monthOptions) { (key, label) ->
                    FilterChip(selected = selectedMonth == key, onClick = { selectedMonth = key }, label = { Text(label.take(8)) })
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SalarySheetType.entries.forEach { t ->
                    FilterChip(
                        selected = sheetType == t,
                        onClick = { sheetType = t },
                        label = { Text("${t.shortLabel} Wages") }
                    )
                }
            }
        }

        item {
            Button(
                onClick = {
                    if (isExporting) return@Button
                    isExporting = true
                    scope.launch {
                        ClraRegisterExporter.exportFullAuditPackXlsx(
                            context, selectedFirm, siteLabel, selectedMonth, filteredEmployees, salaryRows, filteredAdvances
                        ).onSuccess { file ->
                            XlsxEngine.shareXlsxFile(context, file, "CLRA Audit Pack — $siteLabel", "All 4 statutory registers attached.")
                        }.onFailure {
                            Toast.makeText(context, it.message ?: "Export failed", Toast.LENGTH_SHORT).show()
                        }
                        isExporting = false
                    }
                },
                enabled = !isExporting,
                modifier = Modifier.fillMaxWidth().testTag("clra_export_pack_button")
            ) {
                Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (isExporting) "Generating Audit Pack…" else "Export Complete 4-Form Audit Pack (.xlsx)")
            }
        }

        items(ClraFormType.entries) { form ->
            val countText = when (form) {
                ClraFormType.FORM_XIII -> "${filteredEmployees.size} workmen"
                ClraFormType.FORM_XVII -> "${salaryRows.size} rows • ${PayrollFormatters.formatInr(salaryRows.sumOf { it.netPay })}"
                ClraFormType.FORM_XXII -> "${filteredAdvances.size} advance entries"
                ClraFormType.FORM_XXIII -> "${salaryRows.count { it.otDays > 0 || it.otHours > 0 || it.otPay > 0 }} OT workers"
            }
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f)) {
                            Text("${form.code} — ${form.title}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(form.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(
                        countText,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    ClraRegisterExporter.exportFormXlsx(
                                        context, form, selectedFirm, siteLabel, selectedMonth, sheetType,
                                        filteredEmployees, salaryRows, filteredAdvances
                                    ).onSuccess { file ->
                                        XlsxEngine.shareXlsxFile(context, file, "${form.code} — $siteLabel", "")
                                    }.onFailure {
                                        Toast.makeText(context, it.message ?: "Export failed", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Excel")
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    ClraRegisterExporter.exportFormPdf(
                                        context, form, selectedFirm, siteLabel, selectedMonth,
                                        filteredEmployees, salaryRows, filteredAdvances
                                    ).onSuccess { file ->
                                        SalarySlipPdfGenerator.sharePdfFile(context, file, "${form.code} — $siteLabel", "")
                                    }.onFailure {
                                        Toast.makeText(context, it.message ?: "PDF failed", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF")
                        }
                    }
                }
            }
        }
    }
}
