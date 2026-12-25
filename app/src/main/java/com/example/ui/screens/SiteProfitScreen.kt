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
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultFirms
import com.example.data.model.DefaultSites
import com.example.data.model.Employee
import com.example.data.model.MonthlyBilling
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySlip
import com.example.data.model.SiteExpense
import com.example.ui.components.DatePickerField
import com.example.ui.components.FirmSwitcherBar
import com.example.ui.components.SiteDropdownField
import com.example.ui.components.SiteSwitcherBar
import com.example.ui.theme.JetBrainsMono
import com.example.util.PayrollCalculator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteProfitScreen(
    firms: List<BusinessProfile>,
    employees: List<Employee>,
    slips: List<SalarySlip>,
    monthlyBillings: List<MonthlyBilling>,
    siteExpenses: List<SiteExpense>,
    initialFirmId: String,
    initialSite: String,
    isSaving: Boolean,
    onBack: () -> Unit,
    onSaveExpense: (SiteExpense) -> Unit,
    onDeleteExpense: (String) -> Unit
) {
    val monthOptions = remember { PayrollFormatters.recentMonthOptions(18) }
    var selectedFirmId by remember { mutableStateOf(initialFirmId) }
    var selectedSite by remember { mutableStateOf(initialSite) }
    var selectedMonth by remember { mutableStateOf(PayrollFormatters.currentMonthYear()) }
    var showMonthMenu by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<SiteExpense?>(null) }

    val activeFirm = firms.firstOrNull { it.id == selectedFirmId } ?: DefaultFirms.list.first()
    val availableSites = remember(firms, activeFirm, selectedFirmId, employees) {
        if (selectedFirmId == DefaultFirms.ALL_FIRMS_ID) {
            (firms.flatMap { it.sitesList } + employees.map { it.siteLocation })
                .map { it.trim() }.filter { it.isNotBlank() }.distinct().sorted()
        } else {
            DefaultSites.sitesForFirm(activeFirm, employees)
        }
    }

    val filteredSlips = remember(slips, selectedFirmId, selectedSite, selectedMonth) {
        slips.filter { s ->
            s.monthYear == selectedMonth &&
                (selectedFirmId == DefaultFirms.ALL_FIRMS_ID || s.firmId == selectedFirmId) &&
                (selectedSite == DefaultSites.ALL_SITES || s.siteLocation.equals(selectedSite, ignoreCase = true))
        }
    }
    val filteredBillings = remember(monthlyBillings, selectedFirmId, selectedSite, selectedMonth) {
        monthlyBillings.filter { b ->
            b.monthYear == selectedMonth &&
                (selectedFirmId == DefaultFirms.ALL_FIRMS_ID || b.firmId == selectedFirmId) &&
                (selectedSite == DefaultSites.ALL_SITES || b.siteLocation.equals(selectedSite, ignoreCase = true))
        }
    }
    val filteredExpenses = remember(siteExpenses, selectedFirmId, selectedSite, selectedMonth) {
        siteExpenses.filter { e ->
            e.monthYear == selectedMonth &&
                (selectedFirmId == DefaultFirms.ALL_FIRMS_ID || e.firmId == selectedFirmId) &&
                (selectedSite == DefaultSites.ALL_SITES || e.siteLocation.equals(selectedSite, ignoreCase = true))
        }.sortedByDescending { it.expenseDate }
    }

    val clientBill = filteredBillings.sumOf { it.clientBillAmount }
    val grossWages = filteredSlips.sumOf { it.grossEarnings }
    val employerStatutory = filteredSlips.sumOf { it.employerPf + it.employerEsic + it.employerMlwf }
    val expenseTotal = filteredExpenses.sumOf { it.amount }
    val avgServicePct = filteredBillings.map { it.serviceChargePercent }.filter { it > 0.0 }.average().takeIf { !it.isNaN() } ?: 0.0

    val summary = PayrollCalculator.calculateBillingSummary(
        totalGross = grossWages,
        serviceChargePercent = avgServicePct,
        clientBillAmount = clientBill,
        employerStatutoryCost = employerStatutory,
        siteExpensesTotal = expenseTotal
    )
    val isProfit = summary.netProfit >= 0.0

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Site Expense & Profit", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("profit_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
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
                text = { Text("Add Expense") },
                modifier = Modifier.testTag("fab_add_expense")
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
                    onSelectFirm = { selectedFirmId = it }
                )
            }
            item {
                SiteSwitcherBar(
                    sites = availableSites,
                    selectedSite = selectedSite,
                    onSelectSite = { selectedSite = it }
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
                        text = "${filteredExpenses.size} expenses",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Net Profit Hero Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = if (isProfit) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(
                                Icons.Rounded.TrendingUp,
                                contentDescription = null,
                                tint = if (isProfit) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "TRUE NET PROFIT",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isProfit) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Text(
                            text = PayrollFormatters.formatInr(summary.netProfit),
                            style = MaterialTheme.typography.headlineLarge.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            color = if (isProfit) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onErrorContainer
                        )
                        HorizontalDivider(
                            color = (if (isProfit) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onErrorContainer).copy(alpha = 0.2f)
                        )
                        ProfitLine("Client Bill Received", PayrollFormatters.formatInr(clientBill))
                        ProfitLine("− Gross Wages (Slips)", PayrollFormatters.formatInr(grossWages))
                        ProfitLine("− Employer PF / ESIC / MLWF", PayrollFormatters.formatInr(employerStatutory))
                        ProfitLine("− Site Expenses", PayrollFormatters.formatInr(expenseTotal))
                    }
                }
            }

            item {
                Text(
                    text = "Site Expenses",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            if (filteredExpenses.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Text(
                            text = "No site expenses logged for this period. Tap + Add Expense to track transport, PPE, tools, lodging, or tea costs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(filteredExpenses, key = { it.id }) { exp ->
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = exp.category,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = listOf(
                                        exp.siteLocation.ifBlank { "General" },
                                        PayrollFormatters.formatReadableDate(exp.expenseDate),
                                        exp.note
                                    ).filter { it.isNotBlank() }.joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = PayrollFormatters.formatInr(exp.amount),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                            IconButton(onClick = { pendingDelete = exp }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete expense",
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
        AddExpenseDialog(
            firmId = if (selectedFirmId == DefaultFirms.ALL_FIRMS_ID) DefaultFirms.UTILITY_ID else selectedFirmId,
            siteLocation = if (selectedSite == DefaultSites.ALL_SITES) availableSites.firstOrNull().orEmpty() else selectedSite,
            availableSites = availableSites,
            monthYear = selectedMonth,
            isSaving = isSaving,
            onDismiss = { showAddDialog = false },
            onSave = {
                onSaveExpense(it)
                showAddDialog = false
            }
        )
    }

    pendingDelete?.let { exp ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete Expense?") },
            text = { Text("Remove ${exp.category} (${PayrollFormatters.formatInr(exp.amount)})?") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteExpense(exp.id)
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
private fun ProfitLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun AddExpenseDialog(
    firmId: String,
    siteLocation: String,
    availableSites: List<String>,
    monthYear: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (SiteExpense) -> Unit
) {
    var category by remember { mutableStateOf(SiteExpense.CATEGORIES.first()) }
    var amountText by remember { mutableStateOf("") }
    var siteText by remember { mutableStateOf(siteLocation) }
    var expenseDate by remember { mutableStateOf(PayrollFormatters.todayIso()) }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Site Expense") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SiteExpense.CATEGORIES.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat, maxLines = 1) }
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
                    modifier = Modifier.fillMaxWidth().testTag("expense_amount_input")
                )
                SiteDropdownField(
                    label = "Site / Company",
                    selectedSite = siteText,
                    availableSites = availableSites,
                    onSiteSelected = { siteText = DefaultSites.canonicalSiteName(it) },
                    allowAddNew = true,
                    testTag = "expense_site_dropdown"
                )
                DatePickerField(
                    label = "Expense Date",
                    isoDate = expenseDate,
                    onDateSelected = { expenseDate = it }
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
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (amt <= 0.0) {
                        error = "Enter an amount greater than 0."
                        return@Button
                    }
                    val effectiveMonth = if (expenseDate.length >= 7) expenseDate.take(7) else monthYear
                    onSave(
                        SiteExpense(
                            firmId = firmId,
                            siteLocation = DefaultSites.canonicalSiteName(siteText),
                            monthYear = effectiveMonth,
                            expenseDate = expenseDate,
                            category = category,
                            amount = amt,
                            note = note.trim()
                        )
                    )
                },
                modifier = Modifier.testTag("save_expense_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
