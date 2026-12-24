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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AttendanceEntry
import com.example.data.model.BusinessProfile
import com.example.data.model.DeductionConfig
import com.example.data.model.DefaultFirms
import com.example.data.model.DefaultSites
import com.example.data.model.Employee
import com.example.data.model.EmploymentStatus
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySheetType
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMono
import com.example.util.AttendanceImportEngine
import com.example.util.AttendanceUploadMode
import com.example.util.EcrParser
import com.example.util.ParsedAttendanceRow
import com.example.util.ParsedSheetOption
import com.example.util.XlsxEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttendanceUploadScreen(
    firms: List<BusinessProfile>,
    employees: List<Employee>,
    attendanceRecords: List<AttendanceEntry>,
    deductionConfigs: List<DeductionConfig>,
    initialFirmId: String,
    initialSite: String = DefaultSites.ALL_SITES,
    initialMonthYear: String,
    initialMode: AttendanceUploadMode,
    isSaving: Boolean,
    onBack: () -> Unit,
    onExportTemplate: (firm: BusinessProfile, monthYear: String, mode: AttendanceUploadMode, siteLocation: String) -> Unit,
    onImportAttendance: (
        firm: BusinessProfile,
        monthYear: String,
        mode: AttendanceUploadMode,
        rows: List<ParsedAttendanceRow>,
        treatAmbiguousOtAsHours: Boolean,
        siteLocation: String,
        onComplete: () -> Unit
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var mode by remember { mutableStateOf(initialMode) }
    var selectedFirmId by remember {
        mutableStateOf(
            firms.firstOrNull { it.id == initialFirmId }?.id
                ?: firms.firstOrNull()?.id
                ?: DefaultFirms.UTILITY_ID
        )
    }
    var selectedMonth by remember {
        mutableStateOf(initialMonthYear.ifBlank { PayrollFormatters.currentMonthYear() })
    }
    var selectedSite by remember {
        mutableStateOf(initialSite.ifBlank { DefaultSites.ALL_SITES })
    }
    var showMonthMenu by remember { mutableStateOf(false) }
    val monthOptions = remember { PayrollFormatters.recentMonthOptions(18) }

    var loadedFileName by remember { mutableStateOf<String?>(null) }
    var loadedSheets by remember { mutableStateOf<List<ParsedSheetOption>>(emptyList()) }
    var selectedSheetIdx by remember { mutableIntStateOf(0) }
    var parsedRows by remember { mutableStateOf<List<ParsedAttendanceRow>>(emptyList()) }
    var hasAmbiguousOt by remember { mutableStateOf(false) }
    var treatAmbiguousAsHours by remember { mutableStateOf(false) }
    var showPasteBox by remember { mutableStateOf(false) }
    var pastedText by remember { mutableStateOf("") }
    var isParsing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val selectedFirm = firms.firstOrNull { it.id == selectedFirmId } ?: firms.firstOrNull() ?: DefaultFirms.list.first()
    val firmShort = DefaultFirms.shortLabelFor(selectedFirm)
    val availableSites = remember(selectedFirm, employees) {
        DefaultSites.sitesForFirm(selectedFirm, employees)
    }
    val effectiveSite = remember(selectedSite, availableSites) {
        if (selectedSite == DefaultSites.ALL_SITES) DefaultSites.ALL_SITES
        else availableSites.firstOrNull { it.equals(selectedSite, ignoreCase = true) } ?: DefaultSites.ALL_SITES
    }
    val isSpecificSite = effectiveSite != DefaultSites.ALL_SITES
    val siteLabel = if (isSpecificSite) effectiveSite else "All Sites"
    val scopeShort = if (isSpecificSite) "$firmShort • $effectiveSite" else firmShort

    val monthLabel = PayrollFormatters.monthLabelFromKey(selectedMonth)
    val shortMonthLabel = remember(selectedMonth) {
        monthLabel.split(" ").let { parts ->
            if (parts.size == 2) "${parts[0].take(3)} ${parts[1]}" else selectedMonth
        }
    }

    val allFirmEmployees = remember(employees, selectedFirmId) {
        employees.filter { it.firmId == selectedFirmId }
    }
    val scopedActiveEmployees = remember(allFirmEmployees, effectiveSite, isSpecificSite) {
        allFirmEmployees.filter { emp ->
            emp.statusEnum != EmploymentStatus.INACTIVE &&
                (!isSpecificSite || emp.siteLocation.trim().equals(effectiveSite.trim(), ignoreCase = true))
        }
    }
    val scopedAllEmployees = remember(allFirmEmployees, effectiveSite, isSpecificSite) {
        allFirmEmployees.filter { emp ->
            !isSpecificSite || emp.siteLocation.trim().equals(effectiveSite.trim(), ignoreCase = true)
        }
    }
    val savedByEmp = remember(attendanceRecords, selectedMonth) {
        attendanceRecords.filter { it.monthYear == selectedMonth }.associateBy { it.employeeId }
    }
    val savedCountForMode = remember(scopedActiveEmployees, savedByEmp, mode) {
        scopedActiveEmployees.count { emp ->
            val rec = savedByEmp[emp.id] ?: return@count false
            if (mode == AttendanceUploadMode.MANDAYS) rec.presentDays > 0.0
            else (rec.otDays > 0.0 || rec.otHours > 0.0)
        }
    }

    val activeConfig = remember(deductionConfigs, selectedFirmId) {
        val docId = DeductionConfig.docIdFor(selectedFirmId, SalarySheetType.ACTUAL)
        deductionConfigs.firstOrNull { it.id == docId } ?: DeductionConfig.defaultFor(selectedFirmId, SalarySheetType.ACTUAL)
    }
    val hoursPerDay = activeConfig.hoursPerDay.coerceIn(1.0, 24.0)

    // Scoped match maps (strictly firm + selected site)
    val byCode = remember(scopedAllEmployees) {
        scopedAllEmployees.filter { it.empCode.isNotBlank() }.associateBy { it.empCode.trim().uppercase(Locale.US) }
    }
    val byUan = remember(scopedAllEmployees) {
        scopedAllEmployees.filter { it.uanNumber.isNotBlank() }.associateBy { it.uanNumber.trim() }
    }
    val byEsi = remember(scopedAllEmployees) {
        scopedAllEmployees.filter { it.esiNumber.isNotBlank() }.associateBy { it.esiNumber.trim() }
    }
    val byName = remember(scopedAllEmployees) {
        scopedAllEmployees.associateBy { EcrParser.normalizeName(it.fullName) }
    }

    // Whole-firm match maps to surface smart "At <OtherSite>" warnings
    val firmByCode = remember(allFirmEmployees) {
        allFirmEmployees.filter { it.empCode.isNotBlank() }.associateBy { it.empCode.trim().uppercase(Locale.US) }
    }
    val firmByUan = remember(allFirmEmployees) {
        allFirmEmployees.filter { it.uanNumber.isNotBlank() }.associateBy { it.uanNumber.trim() }
    }
    val firmByEsi = remember(allFirmEmployees) {
        allFirmEmployees.filter { it.esiNumber.isNotBlank() }.associateBy { it.esiNumber.trim() }
    }
    val firmByName = remember(allFirmEmployees) {
        allFirmEmployees.associateBy { EcrParser.normalizeName(it.fullName) }
    }

    fun matchEmployee(row: ParsedAttendanceRow): Employee? =
        (if (row.empCode.isNotBlank()) byCode[row.empCode.trim().uppercase(Locale.US)] else null)
            ?: (if (row.uanNumber.isNotBlank()) byUan[row.uanNumber.trim()] else null)
            ?: (if (row.esiNumber.isNotBlank()) byEsi[row.esiNumber.trim()] else null)
            ?: (if (row.fullName.isNotBlank()) byName[EcrParser.normalizeName(row.fullName)] else null)

    fun matchOtherSiteInFirm(row: ParsedAttendanceRow): Employee? =
        if (!isSpecificSite) null
        else (if (row.empCode.isNotBlank()) firmByCode[row.empCode.trim().uppercase(Locale.US)] else null)
            ?: (if (row.uanNumber.isNotBlank()) firmByUan[row.uanNumber.trim()] else null)
            ?: (if (row.esiNumber.isNotBlank()) firmByEsi[row.esiNumber.trim()] else null)
            ?: (if (row.fullName.isNotBlank()) firmByName[EcrParser.normalizeName(row.fullName)] else null)

    val matchedTotalCount = remember(parsedRows, byCode, byUan, byEsi, byName) {
        parsedRows.count { matchEmployee(it) != null }
    }
    val otherSiteMatchCount = remember(parsedRows, byCode, byUan, byEsi, byName, firmByCode, firmByUan, firmByEsi, firmByName, isSpecificSite) {
        if (!isSpecificSite) 0
        else parsedRows.count { matchEmployee(it) == null && matchOtherSiteInFirm(it) != null }
    }
    val matchedSelectedRows = remember(parsedRows, byCode, byUan, byEsi, byName) {
        parsedRows.filter { it.selected && matchEmployee(it) != null }
    }
    val totalUnitsSelected = remember(matchedSelectedRows, mode, hoursPerDay, treatAmbiguousAsHours) {
        if (mode == AttendanceUploadMode.MANDAYS) {
            matchedSelectedRows.sumOf { it.mandays ?: 0.0 }
        } else {
            matchedSelectedRows.sumOf {
                AttendanceImportEngine.resolveOtPair(it, hoursPerDay, treatAmbiguousAsHours)?.first ?: 0.0
            }
        }
    }

    fun reparseLoadedForMode(nextMode: AttendanceUploadMode) {
        mode = nextMode
        errorMsg = null
        if (loadedSheets.isNotEmpty()) {
            val opt = loadedSheets.getOrNull(selectedSheetIdx) ?: loadedSheets.first()
            val (rows, ambig, hint) = AttendanceImportEngine.parseSheetOption(opt, nextMode)
            parsedRows = rows
            hasAmbiguousOt = ambig
            errorMsg = hint
        } else if (pastedText.isNotBlank()) {
            val (rows, ambig, hint) = AttendanceImportEngine.parseText(pastedText, nextMode)
            parsedRows = rows
            hasAmbiguousOt = ambig
            errorMsg = hint
        } else {
            parsedRows = emptyList()
            hasAmbiguousOt = false
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            isParsing = true
            errorMsg = null
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: ByteArray(0)
                        val name = XlsxEngine.resolveDisplayName(context, uri, fallback = "${mode.fileTag}.xlsx")
                        name to AttendanceImportEngine.parseFileWithSheets(bytes, name, mode)
                    }
                }
                isParsing = false
                res.onSuccess { (name, result) ->
                    loadedFileName = name
                    loadedSheets = result.sheets
                    selectedSheetIdx = result.selectedSheetIndex
                    parsedRows = result.parsedRows
                    hasAmbiguousOt = result.hasAmbiguousOtColumn
                    errorMsg = result.errorHint
                }.onFailure { err ->
                    loadedSheets = emptyList()
                    parsedRows = emptyList()
                    hasAmbiguousOt = false
                    errorMsg = err.message ?: "Unable to read Excel/CSV file."
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (mode == AttendanceUploadMode.MANDAYS) "Upload Mandays" else "Upload OT Days",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$scopeShort • $monthLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("attendance_upload_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        bottomBar = {
            if (parsedRows.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        enabled = !isSaving && matchedSelectedRows.isNotEmpty(),
                        onClick = {
                            onImportAttendance(
                                selectedFirm,
                                selectedMonth,
                                mode,
                                parsedRows,
                                treatAmbiguousAsHours,
                                effectiveSite
                            ) {
                                onBack()
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .height(52.dp)
                            .testTag("confirm_attendance_upload_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Saving ${mode.shortLabel}...")
                        } else {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (matchedSelectedRows.isEmpty()) "Select Matched Rows"
                                else "Apply ${matchedSelectedRows.size} ${mode.shortLabel} • $scopeShort • $shortMonthLabel",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            SecondaryTabRow(selectedTabIndex = if (mode == AttendanceUploadMode.MANDAYS) 0 else 1) {
                Tab(
                    selected = mode == AttendanceUploadMode.MANDAYS,
                    onClick = { reparseLoadedForMode(AttendanceUploadMode.MANDAYS) },
                    text = { Text("Mandays") },
                    modifier = Modifier.testTag("attendance_upload_tab_mandays")
                )
                Tab(
                    selected = mode == AttendanceUploadMode.OT_DAYS,
                    onClick = { reparseLoadedForMode(AttendanceUploadMode.OT_DAYS) },
                    text = { Text("OT Days") },
                    modifier = Modifier.testTag("attendance_upload_tab_otdays")
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Step 1: Firm & Month Selector
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "1. Select Firm, Site & Month",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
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
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("attendance_firm_chip_${firm.id}")
                                    )
                                }
                            }

                            if (availableSites.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "Contract Site",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        item {
                                            FilterChip(
                                                selected = !isSpecificSite,
                                                onClick = { selectedSite = DefaultSites.ALL_SITES },
                                                label = { Text("All Sites (${allFirmEmployees.count { it.statusEnum != EmploymentStatus.INACTIVE }})", maxLines = 1) },
                                                modifier = Modifier.testTag("attendance_site_chip_all")
                                            )
                                        }
                                        itemsIndexed(availableSites) { _, site ->
                                            val count = allFirmEmployees.count {
                                                it.statusEnum != EmploymentStatus.INACTIVE &&
                                                    it.siteLocation.trim().equals(site.trim(), ignoreCase = true)
                                            }
                                            FilterChip(
                                                selected = effectiveSite.equals(site, ignoreCase = true),
                                                onClick = { selectedSite = site },
                                                label = { Text("$site ($count)", maxLines = 1) },
                                                modifier = Modifier.testTag("attendance_site_chip_${site.lowercase(Locale.US).replace(" ", "_")}")
                                            )
                                        }
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = { selectedMonth = PayrollFormatters.shiftMonthKey(selectedMonth, -1) },
                                        modifier = Modifier.testTag("attendance_prev_month_button")
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous month")
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clickable { showMonthMenu = true }
                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                            .testTag("attendance_month_dropdown_trigger")
                                    ) {
                                        Icon(
                                            Icons.Rounded.CalendarMonth,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = monthLabel,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        DropdownMenu(
                                            expanded = showMonthMenu,
                                            onDismissRequest = { showMonthMenu = false }
                                        ) {
                                            monthOptions.forEach { (key, label) ->
                                                DropdownMenuItem(
                                                    text = { Text(label) },
                                                    onClick = {
                                                        selectedMonth = key
                                                        showMonthMenu = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    IconButton(
                                        onClick = { selectedMonth = PayrollFormatters.shiftMonthKey(selectedMonth, 1) },
                                        modifier = Modifier.testTag("attendance_next_month_button")
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next month")
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "$savedCountForMode of ${scopedActiveEmployees.size} active crew ($siteLabel) already have ${mode.shortLabel} saved for $shortMonthLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                            Text(
                                text = if (mode == AttendanceUploadMode.MANDAYS) {
                                    "Safe update: uploading Mandays only updates Present Days (and optional Working Days) for $monthLabel. Existing OT Days, advances & deductions stay untouched."
                                } else {
                                    "Safe update: uploading OT Days only updates OT Days & OT Hours (1 day = ${PayrollFormatters.formatNumber(hoursPerDay)} hrs) for $monthLabel. Existing Mandays, advances & deductions stay untouched."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Step 2: Export Firm Template
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "2. Export ${mode.shortLabel} Template (.xlsx)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Download a ${if (isSpecificSite) "site-specific" else "site-wise"} Excel sheet for $scopeShort ($monthLabel) with existing ${mode.shortLabel} pre-filled. Fill in Excel and upload below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = { onExportTemplate(selectedFirm, selectedMonth, mode, effectiveSite) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("export_attendance_template_button")
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Export $scopeShort ${mode.shortLabel} ($shortMonthLabel)",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Step 3: Upload File or Paste Rows
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "3. Upload ${mode.shortLabel} Excel / CSV",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (mode == AttendanceUploadMode.MANDAYS) {
                                    "Pick a .xlsx or .csv containing Employee Name (or Emp Code / UAN) and Mandays / Present Days."
                                } else {
                                    "Pick a .xlsx or .csv containing Employee Name (or Emp Code / UAN) and OT Days (or OT Hours)."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("pick_attendance_file_button")
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = loadedFileName ?: "Select Filled .xlsx or .csv",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (isParsing) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Reading spreadsheet...", style = MaterialTheme.typography.bodySmall)
                                }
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
                                                    val (rows, ambig, hint) = AttendanceImportEngine.parseSheetOption(sheet, mode)
                                                    parsedRows = rows
                                                    hasAmbiguousOt = ambig
                                                    errorMsg = hint
                                                },
                                                label = { Text(sheet.name, maxLines = 1) }
                                            )
                                        }
                                    }
                                }
                            }

                            if (mode == AttendanceUploadMode.OT_DAYS && hasAmbiguousOt) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Column says \"OT\" — Unit?",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = if (treatAmbiguousAsHours) "Treating values as OT Hours (÷ ${PayrollFormatters.formatNumber(hoursPerDay)})"
                                                else "Treating values as OT Days (× ${PayrollFormatters.formatNumber(hoursPerDay)} hrs)",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                        Switch(
                                            checked = treatAmbiguousAsHours,
                                            onCheckedChange = { treatAmbiguousAsHours = it },
                                            modifier = Modifier.testTag("ot_unit_switch")
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                            TextButton(
                                onClick = { showPasteBox = !showPasteBox },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(if (showPasteBox) "Hide Paste Box" else "Or Paste Rows from Excel / Sheets")
                            }

                            if (showPasteBox) {
                                OutlinedTextField(
                                    value = pastedText,
                                    onValueChange = { pastedText = it },
                                    label = { Text("Paste header + rows") },
                                    placeholder = {
                                        Text(
                                            if (mode == AttendanceUploadMode.MANDAYS) {
                                                "Employee Name\tMandays\nRAMESH KUMAR\t24"
                                            } else {
                                                "Employee Name\tOT Days\nRAMESH KUMAR\t3.5"
                                            }
                                        )
                                    },
                                    minLines = 3,
                                    maxLines = 6,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("paste_attendance_rows_input")
                                )
                                OutlinedButton(
                                    enabled = pastedText.isNotBlank(),
                                    onClick = {
                                        val (rows, ambig, hint) = AttendanceImportEngine.parseText(pastedText, mode)
                                        loadedSheets = emptyList()
                                        loadedFileName = "Pasted Table"
                                        parsedRows = rows
                                        hasAmbiguousOt = ambig
                                        errorMsg = hint
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("parse_pasted_attendance_button")
                                ) {
                                    Text("Preview Pasted ${mode.shortLabel}")
                                }
                            }

                            if (errorMsg != null) {
                                Text(
                                    text = errorMsg.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                // Preview Section
                if (parsedRows.isNotEmpty()) {
                    if (matchedTotalCount == 0) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("attendance_zero_match_warning")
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
                                        text = when {
                                            isSpecificSite && otherSiteMatchCount > 0 ->
                                                "0 rows matched $scopeShort, but $otherSiteMatchCount matched another site in $firmShort. Switch site or tap All Sites."
                                            isSpecificSite ->
                                                "0 of ${parsedRows.size} rows matched workers in $scopeShort. Try switching the site or firm chip in Step 1."
                                            else ->
                                                "0 of ${parsedRows.size} rows matched workers in $firmShort. Try switching the firm chip in Step 1."
                                        },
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Preview (${matchedSelectedRows.size} matched & selected of ${parsedRows.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Total ${mode.shortLabel}: ${PayrollFormatters.formatNumber(totalUnitsSelected, 2)} days",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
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
                        val otherSiteMatch = if (match == null) matchOtherSiteInFirm(row) else null
                        val existing = match?.let { savedByEmp[it.id] }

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
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = match?.fullName ?: otherSiteMatch?.fullName ?: row.fullName.ifBlank { row.empCode },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        when {
                                            match != null -> StatusPill(
                                                text = "Matched",
                                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                            )
                                            otherSiteMatch != null -> StatusPill(
                                                text = "At ${otherSiteMatch.siteLocation.ifBlank { "Other Site" }}",
                                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                            else -> StatusPill(
                                                text = "Not found",
                                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        }
                                    }

                                    val diffText = if (mode == AttendanceUploadMode.MANDAYS) {
                                        buildList {
                                            row.siteLocation.takeIf { it.isNotBlank() }?.let { add(it) }
                                            row.mandays?.let { newP ->
                                                val oldP = existing?.presentDays ?: 0.0
                                                add("Mandays: ${PayrollFormatters.formatNumber(oldP)} → ${PayrollFormatters.formatNumber(newP)}")
                                            }
                                            row.workingDays?.let { newW ->
                                                val oldW = existing?.totalWorkingDays ?: 26.0
                                                add("WD: ${PayrollFormatters.formatNumber(oldW)} → ${PayrollFormatters.formatNumber(newW)}")
                                            }
                                        }.joinToString(" • ")
                                    } else {
                                        val otPair = AttendanceImportEngine.resolveOtPair(row, hoursPerDay, treatAmbiguousAsHours)
                                        buildList {
                                            row.siteLocation.takeIf { it.isNotBlank() }?.let { add(it) }
                                            otPair?.let { (newD, newH) ->
                                                val oldD = existing?.otDays ?: 0.0
                                                add(
                                                    "OT: ${PayrollFormatters.formatNumber(oldD, 3)} → ${PayrollFormatters.formatNumber(newD, 3)}d (${PayrollFormatters.formatNumber(newH, 2)}h)"
                                                )
                                            }
                                        }.joinToString(" • ")
                                    }

                                    if (diffText.isNotBlank()) {
                                        Text(
                                            text = diffText,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item { Spacer(modifier = Modifier.height(12.dp)) }
                }
            }
        }
    }
}
