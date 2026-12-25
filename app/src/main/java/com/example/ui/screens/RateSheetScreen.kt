package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Warning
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultFirms
import com.example.data.model.DefaultSites
import com.example.data.model.Employee
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySheetType
import com.example.data.model.SkillLevel
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMono
import com.example.util.EcrParser
import com.example.util.ParsedRateRow
import com.example.util.ParsedSheetOption
import com.example.util.XlsxEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RateSheetScreen(
    firms: List<BusinessProfile>,
    initialFirmId: String,
    initialSite: String = DefaultSites.ALL_SITES,
    initialSheetType: SalarySheetType,
    employees: List<Employee>,
    skillLevels: List<SkillLevel> = emptyList(),
    isSaving: Boolean,
    onBack: () -> Unit,
    onExportTemplate: (firm: BusinessProfile, sheetType: SalarySheetType, siteLocation: String) -> Unit,
    onImportRates: (firm: BusinessProfile, sheetType: SalarySheetType, rows: List<ParsedRateRow>, siteLocation: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedFirmId by remember {
        mutableStateOf(
            firms.firstOrNull { it.id == initialFirmId }?.id
                ?: firms.firstOrNull()?.id
                ?: DefaultFirms.UTILITY_ID
        )
    }
    var selectedSite by remember { mutableStateOf(initialSite.ifBlank { DefaultSites.ALL_SITES }) }
    var selectedSheetType by remember { mutableStateOf(initialSheetType) }
    val selectedFirm = firms.firstOrNull { it.id == selectedFirmId } ?: DefaultFirms.list.first()
    val availableSites = remember(selectedFirm, employees) {
        DefaultSites.sitesForFirm(selectedFirm, employees)
    }
    val effectiveSite = remember(selectedSite, availableSites) {
        if (selectedSite == DefaultSites.ALL_SITES) DefaultSites.ALL_SITES
        else availableSites.firstOrNull { it.equals(selectedSite, ignoreCase = true) } ?: DefaultSites.ALL_SITES
    }
    val isSpecificSite = effectiveSite != DefaultSites.ALL_SITES
    val scopeLabel = if (isSpecificSite) "${DefaultFirms.shortLabelFor(selectedFirm)} • $effectiveSite" else DefaultFirms.shortLabelFor(selectedFirm)

    val allFirmEmployees = remember(employees, selectedFirmId) {
        employees.filter { it.firmId == selectedFirmId }
    }
    val firmEmployees = remember(allFirmEmployees, effectiveSite, isSpecificSite) {
        allFirmEmployees.filter { emp ->
            !isSpecificSite || emp.siteLocation.trim().equals(effectiveSite.trim(), ignoreCase = true)
        }
    }

    var parsedRows by remember { mutableStateOf<List<ParsedRateRow>>(emptyList()) }
    var loadedSheets by remember { mutableStateOf<List<ParsedSheetOption>>(emptyList()) }
    var selectedSheetIdx by remember { mutableStateOf(0) }
    var loadedFileName by remember { mutableStateOf<String?>(null) }
    var pastedText by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val byCode = remember(firmEmployees) {
        firmEmployees.filter { it.empCode.isNotBlank() }.associateBy { it.empCode.trim().uppercase(Locale.US) }
    }
    val byUan = remember(firmEmployees) {
        firmEmployees.filter { it.uanNumber.isNotBlank() }.associateBy { it.uanNumber.trim() }
    }
    val byEsi = remember(firmEmployees) {
        firmEmployees.filter { it.esiNumber.isNotBlank() }.associateBy { it.esiNumber.trim() }
    }
    val byName = remember(firmEmployees) {
        firmEmployees.associateBy { EcrParser.normalizeName(it.fullName) }
    }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: ByteArray(0)
                        val name = XlsxEngine.resolveDisplayName(context, uri)
                        name to XlsxEngine.parseRateFileWithSheets(bytes, name)
                    }
                }
                res.onSuccess { (name, parseResult) ->
                    loadedFileName = name
                    loadedSheets = parseResult.sheets
                    selectedSheetIdx = parseResult.selectedSheetIndex
                    parsedRows = parseResult.parsedRows
                    errorMsg = parseResult.errorHint
                }.onFailure { err ->
                    loadedSheets = emptyList()
                    parsedRows = emptyList()
                    errorMsg = err.message ?: "Unable to read Excel/CSV file. Try pasting rows below."
                }
            }
        }
    }

    fun matchEmployee(row: ParsedRateRow): Employee? =
        (if (row.empCode.isNotBlank()) byCode[row.empCode.trim().uppercase(Locale.US)] else null)
            ?: (if (row.uanNumber.isNotBlank()) byUan[row.uanNumber.trim()] else null)
            ?: (if (row.esiNumber.isNotBlank()) byEsi[row.esiNumber.trim()] else null)
            ?: (if (row.fullName.isNotBlank()) byName[EcrParser.normalizeName(row.fullName)] else null)

    val matchedTotalCount = remember(parsedRows, byCode, byUan, byEsi, byName) {
        parsedRows.count { matchEmployee(it) != null }
    }
    val matchedSelectedCount = remember(parsedRows, byCode, byUan, byEsi, byName) {
        parsedRows.count { it.selected && matchEmployee(it) != null }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (selectedSheetType == SalarySheetType.ACTUAL) "Actual Rate Uploader" else "Compliance Rate Uploader",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("rate_sheet_back_button")) {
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
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Firm & Sheet selector
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.TableChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("1. Choose Firm, Site & Sheet Type", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            firms.forEach { firm ->
                                FilterChip(
                                    selected = selectedFirmId == firm.id,
                                    onClick = {
                                        selectedFirmId = firm.id
                                        val nextSites = DefaultSites.sitesForFirm(firm, employees)
                                        if (selectedSite != DefaultSites.ALL_SITES &&
                                            nextSites.none { it.equals(selectedSite, ignoreCase = true) }
                                        ) {
                                            selectedSite = DefaultSites.ALL_SITES
                                        }
                                    },
                                    label = { Text(DefaultFirms.shortLabelFor(firm), maxLines = 1) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        if (availableSites.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    FilterChip(
                                        selected = !isSpecificSite,
                                        onClick = { selectedSite = DefaultSites.ALL_SITES },
                                        label = { Text("All Sites (${allFirmEmployees.size})", maxLines = 1) },
                                        modifier = Modifier.testTag("rate_site_chip_all")
                                    )
                                }
                                itemsIndexed(availableSites) { _, site ->
                                    val count = allFirmEmployees.count {
                                        it.siteLocation.trim().equals(site.trim(), ignoreCase = true)
                                    }
                                    FilterChip(
                                        selected = effectiveSite.equals(site, ignoreCase = true),
                                        onClick = { selectedSite = site },
                                        label = { Text("$site ($count)", maxLines = 1) },
                                        modifier = Modifier.testTag("rate_site_chip_${site.lowercase(Locale.US).replace(" ", "_")}")
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            SalarySheetType.entries.forEach { type ->
                                FilterChip(
                                    selected = selectedSheetType == type,
                                    onClick = { selectedSheetType = type },
                                    label = { Text(type.shortLabel, maxLines = 1) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Text(
                            text = "Kept strictly separate: ${selectedSheetType.label} rates never overwrite the other sheet. Uploaded Daily & OT rates sync automatically across Employee Profiles, Salary Sheets, and Salary Slips.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Step 2: Export Template
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("2. Export Crew List to Excel (.xlsx)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Exports ${firmEmployees.size} employees of $scopeLabel sorted site-wise with a Skill Level column. Enter a Skill Level (auto-fills rate), a custom Daily/OT Rate, or both!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { onExportTemplate(selectedFirm, selectedSheetType, effectiveSite) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("export_rate_template_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Export $scopeLabel Rate Excel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            // Step 3: Import Filled Sheet or Paste Rows
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("3. Import Filled ${selectedSheetType.shortLabel} Excel", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Upload your filled .xlsx or .csv file, or paste copied cells straight from Excel / Google Sheets.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { pickerLauncher.launch(arrayOf("*/*")) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("import_rate_file_button")
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = loadedFileName ?: "Select Filled .xlsx or .csv",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (loadedSheets.size > 1) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Select Worksheet (${loadedSheets.size} found)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    itemsIndexed(loadedSheets) { idx, sheet ->
                                        FilterChip(
                                            selected = selectedSheetIdx == idx,
                                            onClick = {
                                                selectedSheetIdx = idx
                                                val (rows, hint) = XlsxEngine.parseRateSheetOption(sheet)
                                                parsedRows = rows
                                                errorMsg = hint
                                            },
                                            label = { Text(sheet.name, maxLines = 1) }
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        OutlinedTextField(
                            value = pastedText,
                            onValueChange = { pastedText = it },
                            label = { Text("Or paste rows from Excel / Google Sheets") },
                            placeholder = { Text("Employee Name\tDaily Wage Rate\nANUP KUMAR MANNA\t650") },
                            minLines = 3,
                            maxLines = 6,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("paste_rate_rows_input")
                        )
                        Button(
                            onClick = {
                                val (rows, hint) = XlsxEngine.parseRateText(pastedText)
                                loadedSheets = emptyList()
                                loadedFileName = "Pasted Table"
                                parsedRows = rows
                                errorMsg = hint
                            },
                            enabled = pastedText.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("parse_pasted_rates_button")
                        ) {
                            Text("Preview Pasted Rates")
                        }

                        if (errorMsg != null) {
                            Text(errorMsg ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            if (parsedRows.isNotEmpty()) {
                if (matchedTotalCount == 0) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rate_sheet_zero_match_warning")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Warning,
                                    contentDescription = "No matching employees",
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = "0 of ${parsedRows.size} rows matched employees in $scopeLabel. Try switching the firm or site chip in Step 1.",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Preview ($matchedSelectedCount matched & selected of ${parsedRows.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row {
                            TextButton(onClick = { parsedRows = parsedRows.map { it.copy(selected = true) } }) {
                                Text("All")
                            }
                            TextButton(onClick = { parsedRows = parsedRows.map { it.copy(selected = false) } }) {
                                Text("None")
                            }
                        }
                    }
                }

                itemsIndexed(parsedRows, key = { _, r -> r.rowKey }) { idx, row ->
                    val match = matchEmployee(row)
                    val oldRate = match?.dailyRateFor(selectedSheetType) ?: 0.0

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                parsedRows = parsedRows.toMutableList().also {
                                    it[idx] = row.copy(selected = !row.selected)
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = row.selected,
                                onCheckedChange = { checked ->
                                    parsedRows = parsedRows.toMutableList().also {
                                        it[idx] = row.copy(selected = checked)
                                    }
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = row.fullName.ifBlank { row.empCode },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    StatusPill(
                                        text = if (match != null) "Matched" else "Not found",
                                        containerColor = if (match != null) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.errorContainer,
                                        contentColor = if (match != null) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                                val matchedSkill = row.skillLevelName.trim().takeIf { it.isNotEmpty() }?.let { rawSk ->
                                    val key = com.example.data.model.DefaultSkillLevels.normalizeKey(rawSk)
                                    skillLevels.firstOrNull {
                                        com.example.data.model.DefaultSkillLevels.normalizeKey(it.name) == key ||
                                            (it.shortCode.isNotBlank() && com.example.data.model.DefaultSkillLevels.normalizeKey(it.shortCode) == key)
                                    }
                                }
                                val previewDaily = row.dailyRate ?: matchedSkill?.dailyRateFor(selectedSheetType)?.takeIf { it > 0.0 }
                                val previewOt = row.otHourlyRate ?: matchedSkill?.otHourlyRateFor(selectedSheetType)?.takeIf { it > 0.0 }
                                val rateLine = buildList {
                                    row.siteLocation.takeIf { it.isNotBlank() }?.let { add("Site: $it") }
                                    if (matchedSkill != null) add("Skill: ${matchedSkill.name}")
                                    else if (row.skillLevelName.isNotBlank()) add("Skill?: ${row.skillLevelName}")
                                    previewDaily?.let {
                                        val tag = if (row.dailyRate == null && matchedSkill != null) " (auto)" else ""
                                        add("Day: ${PayrollFormatters.formatInr(oldRate)} → ${PayrollFormatters.formatInr(it)}$tag")
                                    }
                                    previewOt?.let {
                                        val tag = if (row.otHourlyRate == null && matchedSkill != null) " (auto)" else ""
                                        add("OT/hr: ${PayrollFormatters.formatInr(it, true)}$tag")
                                    }
                                }.joinToString("  •  ")
                                if (rateLine.isNotBlank()) {
                                    Text(
                                        text = rateLine,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Button(
                        onClick = { onImportRates(selectedFirm, selectedSheetType, parsedRows, effectiveSite) },
                        enabled = !isSaving && matchedSelectedCount > 0,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("confirm_rate_import_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Saving Rates...")
                        } else {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Apply $matchedSelectedCount Matched ${selectedSheetType.shortLabel} Rates")
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}
