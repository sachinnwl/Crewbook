package com.example.ui.screens

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultFirms
import com.example.data.model.DefaultSites
import com.example.data.model.Employee
import com.example.data.model.PaymentStatus
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySheetType
import com.example.data.model.SalarySlip
import com.example.ui.theme.JetBrainsMono
import com.example.util.BankExportFormat
import com.example.util.BankPayoutRow
import com.example.util.BankTransferEngine
import com.example.util.EcrParser
import com.example.util.ParsedBankRow
import com.example.util.ParsedSheetOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BankPayoutScreen(
    firms: List<BusinessProfile>,
    employees: List<Employee>,
    slips: List<SalarySlip>,
    initialFirmId: String,
    initialSite: String = DefaultSites.ALL_SITES,
    initialMonthYear: String? = null,
    isSaving: Boolean,
    onBack: () -> Unit,
    onOpenEmployeeEdit: (String) -> Unit,
    onExportTemplate: (firmLabel: String, employees: List<Employee>) -> Unit,
    onExportPayout: (
        firm: BusinessProfile,
        monthYear: String,
        sheetType: SalarySheetType,
        format: BankExportFormat,
        rows: List<BankPayoutRow>
    ) -> Unit,
    onImportBankRows: (
        targetFirmId: String,
        rows: List<ParsedBankRow>,
        onlyFillBlanks: Boolean,
        onComplete: () -> Unit
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Export NEFT, 1 = Import Bank Sheet

    // Export state
    var exportFirmId by remember {
        mutableStateOf(
            if (initialFirmId == DefaultFirms.ALL_FIRMS_ID) {
                firms.firstOrNull()?.id ?: DefaultFirms.UTILITY_ID
            } else initialFirmId
        )
    }
    var exportSite by remember {
        mutableStateOf(initialSite.ifBlank { DefaultSites.ALL_SITES })
    }
    var monthYear by remember {
        mutableStateOf(initialMonthYear?.takeIf { it.isNotBlank() } ?: PayrollFormatters.currentMonthYear())
    }
    var sheetType by remember { mutableStateOf(SalarySheetType.ACTUAL) }
    var pendingOnly by remember { mutableStateOf(true) }
    var exportFormat by remember { mutableStateOf(BankExportFormat.UNIVERSAL_XLSX) }
    var heldSlipIds by remember { mutableStateOf(setOf<String>()) }

    // Import state
    var importFirmId by remember { mutableStateOf(DefaultFirms.ALL_FIRMS_ID) }
    var onlyFillBlanks by remember { mutableStateOf(true) }
    var isParsing by remember { mutableStateOf(false) }
    var loadedFileName by remember { mutableStateOf("") }
    var loadedSheets by remember { mutableStateOf<List<ParsedSheetOption>>(emptyList()) }
    var selectedSheetIdx by remember { mutableIntStateOf(0) }
    var parsedRows by remember { mutableStateOf<List<ParsedBankRow>>(emptyList()) }
    var parseError by remember { mutableStateOf<String?>(null) }
    var showPasteBox by remember { mutableStateOf(false) }
    var pasteText by remember { mutableStateOf("") }

    val exportFirm = firms.firstOrNull { it.id == exportFirmId } ?: firms.firstOrNull() ?: DefaultFirms.list.first()
    val exportSites = remember(exportFirm, employees) {
        DefaultSites.sitesForFirm(exportFirm, employees)
    }
    val effectiveExportSite = remember(exportSite, exportSites) {
        if (exportSite == DefaultSites.ALL_SITES || exportSites.any { it.equals(exportSite, ignoreCase = true) }) {
            exportSite
        } else {
            DefaultSites.ALL_SITES
        }
    }
    val employeesById = remember(employees) { employees.associateBy { it.id } }

    val payoutRows = remember(slips, employeesById, exportFirm, effectiveExportSite, monthYear, sheetType, pendingOnly) {
        val filteredSlips = slips.filter { s ->
            (s.firmId == exportFirm.id || s.firmName.equals(exportFirm.companyName, ignoreCase = true)) &&
                (effectiveExportSite == DefaultSites.ALL_SITES ||
                    s.siteLocation.trim().equals(effectiveExportSite.trim(), ignoreCase = true)) &&
                s.monthYear == monthYear &&
                s.sheetTypeEnum == sheetType &&
                (!pendingOnly || s.paymentStatusEnum == PaymentStatus.PENDING)
        }.sortedBy { it.employeeName.lowercase(Locale.US) }
        BankTransferEngine.buildPayoutRows(filteredSlips, employeesById, exportFirm.shortCode)
    }

    val readyRows = remember(payoutRows, heldSlipIds) {
        payoutRows.filter { it.isReady && it.slip.id !in heldSlipIds }
    }
    val issueRows = remember(payoutRows) { payoutRows.filter { !it.isReady } }
    val readyTotal = remember(readyRows) { readyRows.sumOf { it.amount } }

    // Import matching (keep parsedRows intact when switching firm chips!)
    val importPool = remember(employees, importFirmId) {
        employees.filter { importFirmId == DefaultFirms.ALL_FIRMS_ID || it.firmId == importFirmId }
    }
    val matchedLookup = remember(importPool, parsedRows) {
        val byCode = importPool.filter { it.empCode.isNotBlank() }.associateBy { it.empCode.trim().uppercase(Locale.US) }
        val byUan = importPool.filter { it.uanNumber.isNotBlank() }.associateBy { it.uanNumber.trim() }
        val byEsi = importPool.filter { it.esiNumber.isNotBlank() }.associateBy { it.esiNumber.trim() }
        val byName = importPool.associateBy { EcrParser.normalizeName(it.fullName) }
        parsedRows.associate { row ->
            val match = (if (row.empCode.isNotBlank()) byCode[row.empCode.trim().uppercase(Locale.US)] else null)
                ?: (if (row.uanNumber.isNotBlank()) byUan[row.uanNumber.trim()] else null)
                ?: (if (row.esiNumber.isNotBlank()) byEsi[row.esiNumber.trim()] else null)
                ?: (if (row.fullName.isNotBlank()) byName[EcrParser.normalizeName(row.fullName)] else null)
            row.rowKey to match
        }
    }
    val matchedSelectedCount = remember(parsedRows, matchedLookup) {
        parsedRows.count { it.selected && matchedLookup[it.rowKey] != null }
    }
    val totalMatchedCount = remember(parsedRows, matchedLookup) {
        parsedRows.count { matchedLookup[it.rowKey] != null }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isParsing = true
            parseError = null
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val name = runCatching {
                            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                                if (c.moveToFirst()) c.getString(0) else null
                            }
                        }.getOrNull().orEmpty().ifBlank { "bank_sheet.xlsx" }
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
                        name to BankTransferEngine.parseBankFileWithSheets(bytes, name)
                    }
                }
                isParsing = false
                result.onSuccess { (name, parsed) ->
                    loadedFileName = name
                    loadedSheets = parsed.sheets
                    selectedSheetIdx = parsed.selectedSheetIndex
                    parsedRows = parsed.parsedRows
                    parseError = parsed.errorHint
                }.onFailure { err ->
                    parseError = err.message ?: "Could not read selected file."
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Bank NEFT Payout", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("bank_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (activeTab == 0) {
                    Button(
                        enabled = readyRows.isNotEmpty() && !isSaving,
                        onClick = {
                            onExportPayout(exportFirm, monthYear, sheetType, exportFormat, readyRows)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .height(50.dp)
                            .testTag("export_neft_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (readyRows.isEmpty()) "Export Payout File"
                            else "Export ${exportFormat.shortLabel} (${readyRows.size} • ${PayrollFormatters.formatInr(readyTotal)})",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                } else {
                    Button(
                        enabled = matchedSelectedCount > 0 && !isSaving,
                        onClick = {
                            onImportBankRows(importFirmId, parsedRows, onlyFillBlanks) {
                                parsedRows = emptyList()
                                loadedFileName = ""
                                loadedSheets = emptyList()
                                activeTab = 0
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .height(50.dp)
                            .testTag("apply_bank_import_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = if (matchedSelectedCount > 0) "Apply $matchedSelectedCount Matched Updates"
                            else "Apply Matched Updates",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            SecondaryTabRow(selectedTabIndex = activeTab) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("Export NEFT") },
                    modifier = Modifier.testTag("bank_tab_export")
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("Import Bank Sheet") },
                    modifier = Modifier.testTag("bank_tab_import")
                )
            }

            if (activeTab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Firm & Month selector
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                firms.forEach { firm ->
                                    FilterChip(
                                        selected = exportFirmId == firm.id,
                                        onClick = {
                                            exportFirmId = firm.id
                                            exportSite = DefaultSites.ALL_SITES
                                        },
                                        label = { Text(DefaultFirms.shortLabelFor(firm)) }
                                    )
                                }
                            }
                            if (exportSites.isNotEmpty()) {
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    item {
                                        FilterChip(
                                            selected = effectiveExportSite == DefaultSites.ALL_SITES,
                                            onClick = { exportSite = DefaultSites.ALL_SITES },
                                            label = { Text("All Sites") },
                                            modifier = Modifier.testTag("bank_site_all")
                                        )
                                    }
                                    items(exportSites) { site ->
                                        val isSelected = effectiveExportSite.equals(site, ignoreCase = true)
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { exportSite = site },
                                            label = { Text(site) },
                                            modifier = Modifier.testTag("bank_site_${site.lowercase(Locale.US).replace(" ", "_")}")
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { monthYear = PayrollFormatters.shiftMonthKey(monthYear, -1) }) {
                                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous month")
                                        }
                                        Text(
                                            text = PayrollFormatters.monthLabelFromKey(monthYear),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        IconButton(onClick = { monthYear = PayrollFormatters.shiftMonthKey(monthYear, 1) }) {
                                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next month")
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(
                                        selected = sheetType == SalarySheetType.ACTUAL,
                                        onClick = { sheetType = SalarySheetType.ACTUAL },
                                        label = { Text("Actual") }
                                    )
                                    FilterChip(
                                        selected = sheetType == SalarySheetType.COMPLIANCE,
                                        onClick = { sheetType = SalarySheetType.COMPLIANCE },
                                        label = { Text("Compliance") }
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = pendingOnly,
                                    onClick = { pendingOnly = true },
                                    label = { Text("Pending Only") }
                                )
                                FilterChip(
                                    selected = !pendingOnly,
                                    onClick = { pendingOnly = false },
                                    label = { Text("All Slips") }
                                )
                            }
                        }
                    }

                    // Format Preset Chips
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Payout Format", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BankExportFormat.entries.forEach { fmt ->
                                    FilterChip(
                                        selected = exportFormat == fmt,
                                        onClick = { exportFormat = fmt },
                                        label = { Text(fmt.label) },
                                        modifier = Modifier.testTag("bank_format_${fmt.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }

                    // Pre-Flight Readiness Card
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (issueRows.isEmpty()) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (issueRows.isEmpty()) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                        contentDescription = null
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${readyRows.size} ready • ${PayrollFormatters.formatInr(readyTotal)}",
                                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (issueRows.isEmpty()) "All selected slips have valid bank account & IFSC."
                                            else "${issueRows.size} slip(s) missing Account No. or valid 11-char IFSC.",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                if (issueRows.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = { activeTab = 1 },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Import Bank Sheet to Fill Missing Details")
                                    }
                                }
                            }
                        }
                    }

                    if (payoutRows.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.AccountBalance, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("No salary slips for this filter", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "Generate slips for ${PayrollFormatters.monthLabelFromKey(monthYear)} (${sheetType.shortLabel}) or switch to \"All Slips\".",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(payoutRows, key = { it.slip.id }) { row ->
                            val isIncluded = row.isReady && row.slip.id !in heldSlipIds
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (!row.isReady) MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !row.isReady && row.employee != null) {
                                        row.employee?.let { onOpenEmployeeEdit(it.id) }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isIncluded,
                                        enabled = row.isReady,
                                        onCheckedChange = { checked ->
                                            heldSlipIds = if (checked) heldSlipIds - row.slip.id else heldSlipIds + row.slip.id
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(row.beneficiaryName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        if (row.isReady) {
                                            Text(
                                                text = "${row.bankName.ifBlank { "Bank" }} • ${row.accountNumber} • ${row.ifscCode}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        } else {
                                            Text(
                                                text = "${row.issueReason} — Tap to fix profile",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = PayrollFormatters.formatInr(row.amount),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // TAB 1: Import Bank Sheet
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Match Against Firm", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = importFirmId == DefaultFirms.ALL_FIRMS_ID,
                                        onClick = { importFirmId = DefaultFirms.ALL_FIRMS_ID },
                                        label = { Text("All Firms") }
                                    )
                                    firms.forEach { firm ->
                                        FilterChip(
                                            selected = importFirmId == firm.id,
                                            onClick = { importFirmId = firm.id },
                                            label = { Text(DefaultFirms.shortLabelFor(firm)) }
                                        )
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = {
                                            val label = if (importFirmId == DefaultFirms.ALL_FIRMS_ID) "AllFirms"
                                            else firms.firstOrNull { it.id == importFirmId }?.shortCode ?: "Firm"
                                            onExportTemplate(label, importPool)
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("export_bank_template_button")
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Template", maxLines = 1)
                                    }
                                    Button(
                                        onClick = {
                                            filePicker.launch(
                                                arrayOf(
                                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                                    "text/csv",
                                                    "text/comma-separated-values",
                                                    "text/plain",
                                                    "*/*"
                                                )
                                            )
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("pick_bank_file_button")
                                    ) {
                                        Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Select File", maxLines = 1)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Only fill blank fields", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "Protects already-entered bank account numbers & IFSC codes.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = onlyFillBlanks,
                                        onCheckedChange = { onlyFillBlanks = it },
                                        modifier = Modifier.testTag("only_fill_blanks_switch")
                                    )
                                }

                                TextButton(onClick = { showPasteBox = !showPasteBox }) {
                                    Text(if (showPasteBox) "Hide Paste Box" else "Or Paste Rows from Excel / Sheets")
                                }

                                if (showPasteBox) {
                                    OutlinedTextField(
                                        value = pasteText,
                                        onValueChange = { pasteText = it },
                                        label = { Text("Paste header + rows (Tab or Comma separated)") },
                                        minLines = 3,
                                        maxLines = 6,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = {
                                            val (rows, err) = BankTransferEngine.parseBankText(pasteText)
                                            loadedFileName = "Pasted rows"
                                            loadedSheets = emptyList()
                                            parsedRows = rows
                                            parseError = err
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Parse Pasted Rows")
                                    }
                                }
                            }
                        }
                    }

                    if (isParsing) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Reading spreadsheet...")
                            }
                        }
                    }

                    if (loadedSheets.size > 1) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Worksheet", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    loadedSheets.forEachIndexed { idx, opt ->
                                        FilterChip(
                                            selected = selectedSheetIdx == idx,
                                            onClick = {
                                                selectedSheetIdx = idx
                                                val (rows, err) = BankTransferEngine.parseBankSheetOption(opt)
                                                parsedRows = rows
                                                parseError = err
                                            },
                                            label = { Text(opt.name) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (parseError != null) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = parseError.orEmpty(),
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    if (parsedRows.isNotEmpty() && totalMatchedCount == 0) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "0 of ${parsedRows.size} rows matched this firm. Try switching to \"All Firms\" above or check Employee Name / Emp Code columns.",
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    if (parsedRows.isNotEmpty()) {
                        item {
                            Text(
                                text = "Preview ($loadedFileName): $totalMatchedCount matched / ${parsedRows.size} rows",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        items(parsedRows, key = { it.rowKey }) { row ->
                            val emp = matchedLookup[row.rowKey]
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Checkbox(
                                        checked = row.selected && emp != null,
                                        enabled = emp != null,
                                        onCheckedChange = { checked ->
                                            parsedRows = parsedRows.map {
                                                if (it.rowKey == row.rowKey) it.copy(selected = checked) else it
                                            }
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = emp?.fullName ?: row.fullName.ifBlank { row.empCode },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (emp == null) {
                                            Text(
                                                "No matching worker found",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        } else {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                            if (row.bankName.isNotBlank()) {
                                                PreviewDiffLine("Bank", emp.bankName, row.bankName, onlyFillBlanks)
                                            }
                                            if (row.accountNumber.isNotBlank()) {
                                                PreviewDiffLine("A/C", emp.bankAccountNumber, row.accountNumber, onlyFillBlanks)
                                            }
                                            if (row.ifscCode.isNotBlank()) {
                                                PreviewDiffLine("IFSC", emp.ifscCode, row.ifscCode, onlyFillBlanks, invalid = !row.isIfscValid)
                                            }
                                            if (row.mobileNumber.isNotBlank()) {
                                                PreviewDiffLine("Mobile", emp.mobileNumber, row.mobileNumber, onlyFillBlanks)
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
    }
}

@Composable
private fun PreviewDiffLine(
    label: String,
    oldVal: String,
    newVal: String,
    onlyFillBlanks: Boolean,
    invalid: Boolean = false
) {
    val willSkip = onlyFillBlanks && oldVal.isNotBlank()
    val displayText = when {
        invalid -> "$label: $newVal (Invalid 11-char IFSC — skipped)"
        willSkip -> "$label: keeping \"$oldVal\" (already filled)"
        oldVal.isBlank() -> "$label: (empty) → $newVal"
        else -> "$label: $oldVal → $newVal"
    }
    Text(
        text = displayText,
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
        color = when {
            invalid -> MaterialTheme.colorScheme.error
            willSkip -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.primary
        }
    )
}
