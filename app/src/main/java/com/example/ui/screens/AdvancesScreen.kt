package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AdvanceEntry
import com.example.data.model.AdvanceType
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultFirms
import com.example.data.model.Employee
import com.example.data.model.PayrollFormatters
import com.example.ui.components.DatePickerField
import com.example.ui.components.FirmSwitcherBar
import com.example.ui.components.SearchableEmployeePickerField
import com.example.ui.components.StatusPill
import com.example.ui.components.matchesEmployeeQuery
import com.example.ui.theme.JetBrainsMono
import com.example.util.LocalizedText
import com.example.util.PayrollCalculator
import com.example.util.SlipLanguage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdvancesScreen(
    firms: List<BusinessProfile>,
    employees: List<Employee>,
    advances: List<AdvanceEntry>,
    initialFirmId: String,
    preselectedEmployeeId: String? = null,
    isSaving: Boolean,
    onBack: () -> Unit,
    onSaveEntry: (AdvanceEntry) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onSaveBulkEntries: (List<AdvanceEntry>) -> Unit = {}
) {
    val context = LocalContext.current
    var selectedFirmId by remember { mutableStateOf(initialFirmId) }
    var selectedEmployeeFilter by remember { mutableStateOf(preselectedEmployeeId.orEmpty()) }
    var receiptLang by remember { mutableStateOf(SlipLanguage.ENGLISH) }
    var showAddDialog by remember { mutableStateOf(preselectedEmployeeId != null) }
    var showBulkDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<AdvanceEntry?>(null) }

    val firmEmployees = remember(employees, selectedFirmId) {
        if (selectedFirmId == DefaultFirms.ALL_FIRMS_ID) employees
        else employees.filter { it.firmId == selectedFirmId }
    }
    val employeesById = remember(employees) { employees.associateBy { it.id } }

    val filteredAdvances = remember(advances, selectedFirmId, selectedEmployeeFilter) {
        advances.filter { entry ->
            (selectedFirmId == DefaultFirms.ALL_FIRMS_ID || entry.firmId == selectedFirmId) &&
                (selectedEmployeeFilter.isBlank() || entry.employeeId == selectedEmployeeFilter)
        }.sortedByDescending { it.entryDate }
    }

    val totalGiven = remember(filteredAdvances) {
        filteredAdvances.filter { it.typeEnum == AdvanceType.ADVANCE }.sumOf { it.amount }
    }
    val totalRecovered = remember(filteredAdvances) {
        filteredAdvances.filter { it.typeEnum == AdvanceType.RECOVERY }.sumOf { it.amount }
    }
    val pendingBalance = (totalGiven - totalRecovered).coerceAtLeast(0.0)
    val balancesByEmp = remember(advances) { PayrollCalculator.advanceBalancesByEmployee(advances) }

    val workersWithBalance = remember(firmEmployees, balancesByEmp) {
        firmEmployees
            .map { it to (balancesByEmp[it.id] ?: 0.0) }
            .filter { it.second > 0.0 }
            .sortedByDescending { it.second }
    }

    fun sendWhatsAppReceipt(entry: AdvanceEntry) {
        val emp = employeesById[entry.employeeId]
        val firmName = firms.firstOrNull { it.id == entry.firmId }?.companyName ?: emp?.firmName.orEmpty()
        val runningBal = balancesByEmp[entry.employeeId] ?: 0.0
        val message = LocalizedText.whatsappAdvanceReceipt(firmName, entry, runningBal, receiptLang)
        val digits = emp?.mobileNumber.orEmpty().filter { it.isDigit() }.let {
            if (it.length == 12 && it.startsWith("91")) it.substring(2)
            else if (it.length >= 10) it.takeLast(10) else ""
        }
        runCatching {
            if (digits.length == 10) {
                val url = "https://wa.me/91$digits?text=${Uri.encode(message)}"
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } else {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, message)
                }
                context.startActivity(Intent.createChooser(share, "Share Advance Receipt"))
            }
        }.onFailure {
            Toast.makeText(context, "Could not open WhatsApp", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Advance Ledger", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("advances_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(
                        onClick = { showBulkDialog = true },
                        modifier = Modifier.testTag("advances_bulk_button")
                    ) {
                        Text("Bulk Payout")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Log Advance") },
                modifier = Modifier.testTag("fab_log_advance")
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                FirmSwitcherBar(
                    firms = firms,
                    selectedFirmId = selectedFirmId,
                    onSelectFirm = {
                        selectedFirmId = it
                        selectedEmployeeFilter = ""
                    }
                )
            }

            // Summary card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (selectedEmployeeFilter.isBlank()) "Pending Carry-Forward Balance" else "Worker Pending Balance",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = PayrollFormatters.formatInr(pendingBalance),
                            style = MaterialTheme.typography.headlineLarge.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Given: ${PayrollFormatters.formatInr(totalGiven)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Recovered: ${PayrollFormatters.formatInr(totalRecovered)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "WhatsApp Receipt:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            SlipLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = receiptLang == lang,
                                    onClick = { receiptLang = lang },
                                    label = { Text(lang.label, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
            }

            // Workers with active balance chips
            if (workersWithBalance.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Workers With Pending Balance",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedEmployeeFilter.isBlank(),
                                onClick = { selectedEmployeeFilter = "" },
                                label = { Text("All (${filteredAdvances.size})") }
                            )
                            workersWithBalance.forEach { (emp, bal) ->
                                FilterChip(
                                    selected = selectedEmployeeFilter == emp.id,
                                    onClick = {
                                        selectedEmployeeFilter = if (selectedEmployeeFilter == emp.id) "" else emp.id
                                    },
                                    label = {
                                        Text("${emp.fullName.substringBefore(" ")} • ${PayrollFormatters.formatInr(bal)}")
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (filteredAdvances.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Payments,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                            Text("No advance entries yet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "Log cash/UPI advances or recoveries here. Balances auto-pull into Salary Sheets & Slips.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredAdvances, key = { it.id }) { entry ->
                    val isRecovery = entry.typeEnum == AdvanceType.RECOVERY
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = entry.employeeName.ifBlank { "Worker" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    StatusPill(
                                        text = if (isRecovery) "RECOVERED" else "ADVANCE",
                                        containerColor = if (isRecovery) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = if (isRecovery) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                Text(
                                    text = listOf(
                                        PayrollFormatters.formatReadableDate(entry.entryDate),
                                        entry.paymentMode,
                                        entry.note
                                    ).filter { it.isNotBlank() }.joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = (if (isRecovery) "−" else "+") + PayrollFormatters.formatInr(entry.amount),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold,
                                color = if (isRecovery) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                            )
                            IconButton(onClick = { sendWhatsAppReceipt(entry) }) {
                                Icon(
                                    Icons.Rounded.Chat,
                                    contentDescription = "Share WhatsApp receipt",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(onClick = { pendingDelete = entry }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete entry",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        LogAdvanceDialog(
            employees = firmEmployees.ifEmpty { employees },
            preselectedEmployeeId = preselectedEmployeeId ?: selectedEmployeeFilter.takeIf { it.isNotBlank() },
            isSaving = isSaving,
            onDismiss = { showAddDialog = false },
            onSave = { entry ->
                onSaveEntry(entry)
                showAddDialog = false
            }
        )
    }

    if (showBulkDialog) {
        BulkAdvanceDialog(
            employees = firmEmployees.ifEmpty { employees },
            onDismiss = { showBulkDialog = false },
            onSaveBulk = { entries ->
                onSaveBulkEntries(entries)
                showBulkDialog = false
            }
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete Advance Entry?") },
            text = { Text("Remove ${PayrollFormatters.formatInr(target.amount)} for ${target.employeeName}?") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteEntry(target.id)
                    pendingDelete = null
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LogAdvanceDialog(
    employees: List<Employee>,
    preselectedEmployeeId: String?,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (AdvanceEntry) -> Unit
) {
    var selectedEmployee by remember(employees, preselectedEmployeeId) {
        mutableStateOf(employees.firstOrNull { it.id == preselectedEmployeeId } ?: employees.firstOrNull())
    }
    var empMenuExpanded by remember { mutableStateOf(false) }
    var entryType by remember { mutableStateOf(AdvanceType.ADVANCE) }
    var amountText by remember { mutableStateOf("") }
    var entryDate by remember { mutableStateOf(PayrollFormatters.todayIso()) }
    var paymentMode by remember { mutableStateOf("Cash") }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Advance / Recovery") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SearchableEmployeePickerField(
                    employees = employees,
                    selectedEmployee = selectedEmployee,
                    onSelect = { selectedEmployee = it; error = null },
                    label = "Worker (${employees.size})",
                    dialogTitle = "Select Worker for Advance",
                    testTag = "advance_worker_picker"
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdvanceType.entries.forEach { type ->
                        FilterChip(
                            selected = entryType == type,
                            onClick = { entryType = type },
                            label = { Text(if (type == AdvanceType.ADVANCE) "Give Advance" else "Recovery") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' }; error = null },
                    label = { Text("Amount (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("advance_amount_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Cash", "UPI", "Bank").forEach { mode ->
                        FilterChip(
                            selected = paymentMode == mode,
                            onClick = { paymentMode = mode },
                            label = { Text(mode) }
                        )
                    }
                }
                DatePickerField(
                    label = "Date",
                    isoDate = entryDate,
                    onDateSelected = { entryDate = it }
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(150) },
                    label = { Text("Note (Optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(error.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    val emp = selectedEmployee
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (emp == null) {
                        error = "Please select a worker."
                        return@Button
                    }
                    if (amt <= 0.0) {
                        error = "Enter an amount greater than 0."
                        return@Button
                    }
                    val monthKey = if (entryDate.length >= 7) entryDate.take(7) else PayrollFormatters.currentMonthYear()
                    onSave(
                        AdvanceEntry(
                            employeeId = emp.id,
                            employeeName = emp.fullName,
                            firmId = emp.firmId,
                            siteLocation = emp.siteLocation,
                            monthYear = monthKey,
                            entryDate = entryDate,
                            type = entryType.name,
                            amount = amt,
                            paymentMode = paymentMode,
                            note = note.trim()
                        )
                    )
                },
                modifier = Modifier.testTag("save_advance_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun BulkAdvanceDialog(
    employees: List<Employee>,
    onDismiss: () -> Unit,
    onSaveBulk: (List<AdvanceEntry>) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    var amountStr by remember { mutableStateOf("1000") }
    var paymentMode by remember { mutableStateOf("Cash") }
    var note by remember { mutableStateOf("Bulk site payout") }
    val filteredEmployees = remember(employees, searchQuery) {
        employees.filter { matchesEmployeeQuery(it, searchQuery) }
    }
    val amount = amountStr.toDoubleOrNull() ?: 0.0
    val totalCash = selectedIds.size * amount

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fast Bulk Advance Payout") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("500", "1000", "2000").forEach { chip ->
                        FilterChip(
                            selected = amountStr == chip,
                            onClick = { amountStr = chip },
                            label = { Text("₹$chip") }
                        )
                    }
                }
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Amount per worker (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Cash", "UPI", "Bank").forEach { m ->
                        FilterChip(selected = paymentMode == m, onClick = { paymentMode = m }, label = { Text(m) })
                    }
                }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search name, code, site…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("bulk_advance_search_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Selected: ${selectedIds.size} • Showing ${filteredEmployees.size}/${employees.size}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = {
                        val visibleIds = filteredEmployees.map { it.id }.toSet()
                        selectedIds = if (visibleIds.isNotEmpty() && visibleIds.all { it in selectedIds }) {
                            selectedIds - visibleIds
                        } else {
                            selectedIds + visibleIds
                        }
                    }) {
                        Text(if (filteredEmployees.isNotEmpty() && filteredEmployees.all { it.id in selectedIds }) "Clear" else "Select All")
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth().height(175.dp)
                ) {
                    LazyColumn(contentPadding = PaddingValues(6.dp)) {
                        items(filteredEmployees, key = { it.id }) { emp ->
                            val checked = emp.id in selectedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedIds = if (checked) selectedIds - emp.id else selectedIds + emp.id
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                androidx.compose.material3.Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        selectedIds = if (it) selectedIds + emp.id else selectedIds - emp.id
                                    }
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(emp.fullName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    Text(emp.siteLocation.ifBlank { "No site" }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(150) },
                    label = { Text("Note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Total Cash Out: ${PayrollFormatters.formatInr(totalCash)}",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            Button(
                enabled = selectedIds.isNotEmpty() && amount > 0.0,
                onClick = {
                    val today = PayrollFormatters.todayIso()
                    val monthKey = PayrollFormatters.currentMonthYear()
                    val entries = employees.filter { it.id in selectedIds }.map { emp ->
                        AdvanceEntry(
                            employeeId = emp.id,
                            employeeName = emp.fullName,
                            firmId = emp.firmId,
                            siteLocation = emp.siteLocation,
                            monthYear = monthKey,
                            entryDate = today,
                            type = AdvanceType.ADVANCE.name,
                            amount = amount,
                            paymentMode = paymentMode,
                            note = note.trim()
                        )
                    }
                    onSaveBulk(entries)
                    val summary = "Bulk Advance Payout (${PayrollFormatters.formatReadableDate(today)}): ${entries.size} workers × ${PayrollFormatters.formatInr(amount)} = ${PayrollFormatters.formatInr(totalCash)} ($paymentMode)."
                    runCatching {
                        context.startActivity(
                            Intent.createChooser(
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, summary)
                                },
                                "Share Bulk Advance Summary"
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("confirm_bulk_advance_button")
            ) {
                Text("Pay ${selectedIds.size}")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

