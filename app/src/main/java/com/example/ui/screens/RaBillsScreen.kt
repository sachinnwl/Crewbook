package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AttendanceEntry
import com.example.data.model.BusinessProfile
import com.example.data.model.ClientRaBill
import com.example.data.model.DefaultSites
import com.example.ui.components.SiteDropdownField
import com.example.data.model.DeductionConfig
import com.example.data.model.DefaultFirms
import com.example.data.model.Employee
import com.example.data.model.PayrollFormatters
import com.example.data.model.RaBillStatus
import com.example.data.model.SalarySheetType
import com.example.ui.components.CompactEmptyState
import com.example.ui.components.ProgressRing
import com.example.ui.theme.JetBrainsMono
import com.example.util.PayrollCalculator
import kotlin.math.round

@Composable
fun RaBillsScreen(
    firms: List<BusinessProfile>,
    employees: List<Employee>,
    attendance: List<AttendanceEntry>,
    configs: List<DeductionConfig>,
    bills: List<ClientRaBill>,
    onSaveBill: (ClientRaBill, () -> Unit) -> Unit,
    onDeleteBill: (String) -> Unit,
    onCreateTaxInvoice: (ClientRaBill) -> Unit = {}
) {
    val context = LocalContext.current
    var selectedFirmId by remember { mutableStateOf(DefaultFirms.ALL_FIRMS_ID) }
    var selectedStatus by remember { mutableStateOf<RaBillStatus?>(null) }
    var editingBill by remember { mutableStateOf<ClientRaBill?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var paymentTarget by remember { mutableStateOf<ClientRaBill?>(null) }

    val firmMap = remember(firms) { firms.associateBy { it.id } }
    val today = remember { PayrollFormatters.todayIso() }
    val filtered = remember(bills, selectedFirmId, selectedStatus, today) {
        bills.filter { bill ->
            val firmOk = selectedFirmId == DefaultFirms.ALL_FIRMS_ID || bill.firmId == selectedFirmId
            val eff = bill.effectiveStatus(today)
            val statusOk = selectedStatus == null || eff == selectedStatus
            firmOk && statusOk
        }
    }
    val totalReceivable = remember(filtered) { filtered.sumOf { it.netReceivable } }
    val totalReceived = remember(filtered) { filtered.sumOf { it.receivedAmount } }
    val totalOverdue = remember(filtered, today) {
        filtered.filter { it.effectiveStatus(today) == RaBillStatus.OVERDUE }.sumOf { it.balancePending }
    }
    val collectionPct = if (totalReceivable > 0) (totalReceived / totalReceivable).toFloat().coerceIn(0f, 1f) else 0f

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editingBill = null; showCreateDialog = true },
                modifier = Modifier.testTag("ra_bill_add_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add RA bill")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        ProgressRing(
                            progress = collectionPct,
                            size = 68.dp,
                            strokeWidth = 6.dp,
                            activeColor = MaterialTheme.colorScheme.tertiary,
                            centerText = "${(collectionPct * 100).toInt()}%"
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("RA Bill Collections", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Received ${PayrollFormatters.formatInr(totalReceived)} of ${PayrollFormatters.formatInr(totalReceivable)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono)
                            )
                            Text(
                                "Overdue: ${PayrollFormatters.formatInr(totalOverdue)}  •  Pending: ${PayrollFormatters.formatInr((totalReceivable - totalReceived).coerceAtLeast(0.0))}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = if (totalOverdue > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedFirmId == DefaultFirms.ALL_FIRMS_ID,
                            onClick = { selectedFirmId = DefaultFirms.ALL_FIRMS_ID },
                            label = { Text("All Firms") }
                        )
                    }
                    items(firms, key = { it.id }) { firm ->
                        FilterChip(
                            selected = selectedFirmId == firm.id,
                            onClick = { selectedFirmId = firm.id },
                            label = { Text(DefaultFirms.shortLabelFor(firm)) }
                        )
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(selected = selectedStatus == null, onClick = { selectedStatus = null }, label = { Text("All") })
                    }
                    items(RaBillStatus.entries) { st ->
                        FilterChip(
                            selected = selectedStatus == st,
                            onClick = { selectedStatus = if (selectedStatus == st) null else st },
                            label = { Text(st.label) }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    CompactEmptyState(
                        icon = Icons.Rounded.ReceiptLong,
                        title = "No RA bills logged",
                        subtitle = "Create a monthly client invoice and pre-fill wages directly from your Salary Sheet.",
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                }
            } else {
                items(filtered, key = { it.id }) { bill ->
                    val eff = bill.effectiveStatus(today)
                    val firmShort = firmMap[bill.firmId]?.let { DefaultFirms.shortLabelFor(it) } ?: bill.firmId
                    Card(
                        onClick = { editingBill = bill; showCreateDialog = true },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "${bill.billNumber.ifBlank { "Draft Bill" }} • ${bill.siteLocation.ifBlank { "All Sites" }}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "$firmShort • ${PayrollFormatters.monthLabelFromKey(bill.monthYear)} • Due ${PayrollFormatters.formatReadableDate(bill.dueDate)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = when (eff) {
                                        RaBillStatus.PAID -> MaterialTheme.colorScheme.tertiaryContainer
                                        RaBillStatus.OVERDUE -> MaterialTheme.colorScheme.errorContainer
                                        else -> MaterialTheme.colorScheme.secondaryContainer
                                    }
                                ) {
                                    Text(
                                        eff.label,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = when (eff) {
                                            RaBillStatus.PAID -> MaterialTheme.colorScheme.onTertiaryContainer
                                            RaBillStatus.OVERDUE -> MaterialTheme.colorScheme.onErrorContainer
                                            else -> MaterialTheme.colorScheme.onSecondaryContainer
                                        }
                                    )
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "Net ${PayrollFormatters.formatInr(bill.netReceivable)}  •  Rec'd ${PayrollFormatters.formatInr(bill.receivedAmount)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "Bal ${PayrollFormatters.formatInr(bill.balancePending)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                    fontWeight = FontWeight.Bold,
                                    color = if (bill.balancePending > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (bill.challanAttached) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Challan attached", tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(16.dp))
                                    Text("PF/ESIC Docs Ready", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                                } else {
                                    Text("Attach PF/ESIC challan before release", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (eff != RaBillStatus.PAID) {
                                    Button(onClick = { paymentTarget = bill }, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Log Payment", maxLines = 1)
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        val msg = "Payment Reminder: RA Bill ${bill.billNumber} ($firmShort - ${bill.siteLocation}) for ${PayrollFormatters.monthLabelFromKey(bill.monthYear)}. Net: ${PayrollFormatters.formatInr(bill.netReceivable)}, Balance Pending: ${PayrollFormatters.formatInr(bill.balancePending)}. Due: ${PayrollFormatters.formatReadableDate(bill.dueDate)}."
                                        context.startActivity(
                                            Intent.createChooser(
                                                Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, msg)
                                                },
                                                "Send Payment Reminder"
                                            )
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Remind", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { onCreateTaxInvoice(bill) },
                                    modifier = Modifier.weight(1f).testTag("ra_to_invoice_${bill.id}")
                                ) {
                                    Text("Tax Invoice", maxLines = 1)
                                }
                                IconButton(onClick = { onDeleteBill(bill.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete bill", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        RaBillFormDialog(
            firms = firms,
            employees = employees,
            attendance = attendance,
            configs = configs,
            existing = editingBill,
            onDismiss = { showCreateDialog = false },
            onSave = { bill -> onSaveBill(bill) { showCreateDialog = false } }
        )
    }

    paymentTarget?.let { target ->
        var amountStr by remember { mutableStateOf(target.balancePending.toInt().toString()) }
        AlertDialog(
            onDismissRequest = { paymentTarget = null },
            title = { Text("Record Client Payment") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Bill: ${target.billNumber} • Balance ${PayrollFormatters.formatInr(target.balancePending)}", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Amount Received (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val add = amountStr.toDoubleOrNull() ?: 0.0
                    val newRec = (target.receivedAmount + add).coerceAtLeast(0.0)
                    val status = if (newRec >= target.netReceivable - 0.5) RaBillStatus.PAID else RaBillStatus.PARTIAL
                    onSaveBill(
                        target.copy(
                            receivedAmount = newRec,
                            receivedDate = PayrollFormatters.todayIso(),
                            status = status.name
                        )
                    ) { paymentTarget = null }
                }) { Text("Save Payment") }
            },
            dismissButton = { TextButton(onClick = { paymentTarget = null }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RaBillFormDialog(
    firms: List<BusinessProfile>,
    employees: List<Employee>,
    attendance: List<AttendanceEntry>,
    configs: List<DeductionConfig>,
    existing: ClientRaBill?,
    onDismiss: () -> Unit,
    onSave: (ClientRaBill) -> Unit
) {
    var selectedFirm by remember { mutableStateOf(firms.firstOrNull { it.id == existing?.firmId } ?: firms.firstOrNull()) }
    var firmExpanded by remember { mutableStateOf(false) }
    var site by remember { mutableStateOf(existing?.siteLocation ?: DefaultSites.sitesForFirm(selectedFirm, employees).firstOrNull().orEmpty()) }
    var monthYear by remember { mutableStateOf(existing?.monthYear ?: PayrollFormatters.currentMonthYear()) }
    var billNumber by remember { mutableStateOf(existing?.billNumber ?: "") }
    var billDate by remember { mutableStateOf(existing?.billDate?.ifBlank { PayrollFormatters.todayIso() } ?: PayrollFormatters.todayIso()) }
    var dueDate by remember { mutableStateOf(existing?.dueDate ?: PayrollFormatters.todayIso()) }
    var grossStr by remember { mutableStateOf(existing?.grossWorkValue?.takeIf { it > 0 }?.toString() ?: "") }
    var svcStr by remember { mutableStateOf(existing?.serviceChargeAmount?.takeIf { it > 0 }?.toString() ?: "") }
    var gstStr by remember { mutableStateOf(existing?.gstAmount?.takeIf { it > 0 }?.toString() ?: "") }
    var tdsStr by remember { mutableStateOf(existing?.tdsDeduction?.takeIf { it > 0 }?.toString() ?: "") }
    var retStr by remember { mutableStateOf(existing?.retentionDeduction?.takeIf { it > 0 }?.toString() ?: "") }
    var challanAttached by remember { mutableStateOf(existing?.challanAttached ?: false) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }

    val gross = grossStr.toDoubleOrNull() ?: 0.0
    val svc = svcStr.toDoubleOrNull() ?: 0.0
    val gst = gstStr.toDoubleOrNull() ?: 0.0
    val tds = tdsStr.toDoubleOrNull() ?: 0.0
    val ret = retStr.toDoubleOrNull() ?: 0.0
    val net = (gross + svc + gst - tds - ret).coerceAtLeast(0.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New Client RA Bill" else "Edit RA Bill") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExposedDropdownMenuBox(expanded = firmExpanded, onExpandedChange = { firmExpanded = it }) {
                    OutlinedTextField(
                        value = selectedFirm?.companyName ?: "Select Firm",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Firm") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(firmExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(expanded = firmExpanded, onDismissRequest = { firmExpanded = false }) {
                        firms.forEach { f -> DropdownMenuItem(text = { Text(f.companyName) }, onClick = { selectedFirm = f; firmExpanded = false }) }
                    }
                }
                val raSites = remember(selectedFirm, employees) {
                    DefaultSites.sitesForFirm(selectedFirm, employees)
                }
                SiteDropdownField(
                    label = "Contract Site",
                    selectedSite = site,
                    availableSites = raSites,
                    onSiteSelected = { site = DefaultSites.canonicalSiteName(it) },
                    allowAddNew = true,
                    testTag = "ra_bill_site_dropdown"
                )
                OutlinedTextField(value = monthYear, onValueChange = { monthYear = it }, label = { Text("Month (YYYY-MM)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedButton(
                    onClick = {
                        val firmId = selectedFirm?.id ?: return@OutlinedButton
                        val cfg = configs.firstOrNull { it.firmId == firmId && it.sheetType == SalarySheetType.COMPLIANCE.name }
                            ?: DeductionConfig.defaultFor(firmId, SalarySheetType.COMPLIANCE)
                        val matchingEmps = employees.filter {
                            it.firmId == firmId && (site.isBlank() || it.siteLocation.equals(site.trim(), ignoreCase = true))
                        }
                        val attMap = attendance.filter { it.monthYear == monthYear }.associateBy { it.employeeId }
                        val sumWages = matchingEmps.sumOf { emp ->
                            val att = attMap[emp.id] ?: AttendanceEntry(employeeId = emp.id, monthYear = monthYear)
                            val row = PayrollCalculator.calculateRow(emp, att, cfg, SalarySheetType.COMPLIANCE, monthYear, 0.0)
                            row.grossPay + row.employerPf + row.employerEsic + row.employerMlwf
                        }
                        val svcAmt = round(sumWages * (cfg.serviceChargePercent / 100.0))
                        val gstAmt = round((sumWages + svcAmt) * 0.18)
                        val tdsAmt = round((sumWages + svcAmt) * 0.02)
                        grossStr = round(sumWages).toInt().toString()
                        svcStr = svcAmt.toInt().toString()
                        gstStr = gstAmt.toInt().toString()
                        tdsStr = tdsAmt.toInt().toString()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Pre-fill from Salary Sheet")
                }
                OutlinedTextField(value = billNumber, onValueChange = { billNumber = it }, label = { Text("Invoice / RA Bill #") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = billDate, onValueChange = { billDate = it }, label = { Text("Bill Date") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = dueDate, onValueChange = { dueDate = it }, label = { Text("Due Date") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RaNum("Gross Wages", grossStr, { grossStr = it }, Modifier.weight(1f))
                    RaNum("Service Chg", svcStr, { svcStr = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RaNum("GST (₹)", gstStr, { gstStr = it }, Modifier.weight(1f))
                    RaNum("TDS (₹)", tdsStr, { tdsStr = it }, Modifier.weight(1f))
                }
                RaNum("Retention Holdback (₹)", retStr, { retStr = it }, Modifier.fillMaxWidth())
                Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Net Receivable", fontWeight = FontWeight.SemiBold)
                        Text(PayrollFormatters.formatInr(net), style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono), fontWeight = FontWeight.Bold)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = challanAttached, onCheckedChange = { challanAttached = it })
                    Text("PF / ESIC challan & wage docs attached", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes / PO Ref") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val firmId = selectedFirm?.id ?: return@Button
                    val recAmt = existing?.receivedAmount ?: 0.0
                    val status = when {
                        existing == null -> RaBillStatus.SUBMITTED
                        recAmt >= net - 0.5 -> RaBillStatus.PAID
                        recAmt > 0 -> RaBillStatus.PARTIAL
                        else -> existing.statusEnum
                    }
                    onSave(
                        ClientRaBill(
                            id = existing?.id.orEmpty(),
                            firmId = firmId,
                            siteLocation = DefaultSites.canonicalSiteName(site),
                            monthYear = monthYear.trim(),
                            billNumber = billNumber.trim(),
                            billDate = billDate.trim(),
                            dueDate = dueDate.trim(),
                            grossWorkValue = gross,
                            serviceChargeAmount = svc,
                            gstAmount = gst,
                            tdsDeduction = tds,
                            retentionDeduction = ret,
                            netReceivable = net,
                            receivedAmount = recAmt,
                            receivedDate = existing?.receivedDate.orEmpty(),
                            status = status.name,
                            challanAttached = challanAttached,
                            notes = notes.trim()
                        )
                    )
                },
                enabled = selectedFirm != null && billNumber.isNotBlank()
            ) { Text("Save Bill") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun RaNum(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter { c -> c.isDigit() || c == '.' }) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier
    )
}
