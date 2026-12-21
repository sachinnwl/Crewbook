package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySlip
import com.example.ui.components.FirmSwitcherBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMono
import com.example.util.ChallanExporter
import com.example.util.ChallanSummaryLine
import com.example.util.PayrollCalculator
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChallanSummaryScreen(
    firms: List<BusinessProfile>,
    slips: List<SalarySlip>,
    initialFirmId: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val monthOptions = remember { PayrollFormatters.recentMonthOptions(18) }
    var selectedFirmId by remember { mutableStateOf(initialFirmId) }
    var selectedMonth by remember { mutableStateOf(PayrollFormatters.currentMonthYear()) }
    var showMonthMenu by remember { mutableStateOf(false) }

    val firmLabel = remember(firms, selectedFirmId) {
        if (selectedFirmId == DefaultFirms.ALL_FIRMS_ID) "All Firms (UES + VES)"
        else firms.firstOrNull { it.id == selectedFirmId }?.companyName ?: "Firm"
    }

    val filteredSlips = remember(slips, selectedFirmId, selectedMonth) {
        slips.filter { slip ->
            slip.monthYear == selectedMonth &&
                (selectedFirmId == DefaultFirms.ALL_FIRMS_ID || slip.firmId == selectedFirmId)
        }
    }

    val lines = remember(filteredSlips, selectedMonth) {
        PayrollCalculator.buildChallanLines(filteredSlips, selectedMonth)
    }

    val totalEmpShare = lines.sumOf { it.employeeShare }
    val totalErShare = lines.sumOf { it.employerShare }
    val grandTotal = totalEmpShare + totalErShare

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Statutory Challan Summary", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("challan_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(top = 6.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                FirmSwitcherBar(
                    firms = firms,
                    selectedFirmId = selectedFirmId,
                    onSelectFirm = { selectedFirmId = it }
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        OutlinedButton(
                            onClick = { showMonthMenu = true },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(PayrollFormatters.monthLabelFromKey(selectedMonth))
                        }
                        DropdownMenu(expanded = showMonthMenu, onDismissRequest = { showMonthMenu = false }) {
                            monthOptions.forEach { (key, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = { selectedMonth = key; showMonthMenu = false }
                                )
                            }
                        }
                    }
                    Text(
                        text = "${filteredSlips.size} slips",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Grand total hero card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "TOTAL STATUTORY PAYABLE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = PayrollFormatters.formatInr(grandTotal),
                            style = MaterialTheme.typography.headlineLarge.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Employee: ${PayrollFormatters.formatInr(totalEmpShare)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Employer: ${PayrollFormatters.formatInr(totalErShare)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val res = ChallanExporter.exportPdf(context, firmLabel, selectedMonth, lines)
                                        res.fold(
                                            onSuccess = { file ->
                                                ChallanExporter.shareFile(context, file, "application/pdf", "Statutory Challan $selectedMonth")
                                            },
                                            onFailure = {
                                                Toast.makeText(context, it.message ?: "PDF export failed", Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).testTag("challan_export_pdf_button")
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Export PDF", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val res = ChallanExporter.exportCsv(context, firmLabel, selectedMonth, lines)
                                        res.fold(
                                            onSuccess = { file ->
                                                ChallanExporter.shareFile(context, file, "text/csv", "Statutory Challan CSV $selectedMonth")
                                            },
                                            onFailure = {
                                                Toast.makeText(context, it.message ?: "CSV export failed", Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).testTag("challan_export_csv_button")
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Export CSV", maxLines = 1)
                            }
                        }
                    }
                }
            }

            items(lines, key = { it.code }) { line ->
                ChallanCard(line)
            }
        }
    }
}

@Composable
private fun ChallanCard(line: ChallanSummaryLine) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(line.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(line.cycleNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill(
                    text = "${line.eligibleWorkers} crew",
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Employee", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        PayrollFormatters.formatInr(line.employeeShare),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Column {
                    Text("Employer", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        PayrollFormatters.formatInr(line.employerShare),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Total Payable", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        PayrollFormatters.formatInr(line.totalPayable),
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                text = "Due: ${line.dueDateLabel}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}
