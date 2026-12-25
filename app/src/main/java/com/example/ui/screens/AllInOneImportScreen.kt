package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import com.example.data.model.AttendanceEntry
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultFirms
import com.example.data.model.DefaultSites
import com.example.data.model.Employee
import com.example.data.model.PayrollFormatters
import com.example.data.model.SkillLevel
import com.example.util.AllInOneCommitSummary
import com.example.util.AllInOneImportEngine
import com.example.util.ImportPreviewRow
import com.example.util.ImportRowStatus
import com.example.util.ImportTabKind
import com.example.util.ImportWorkbookPlan
import com.example.util.XlsxEngine
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllInOneImportScreen(
    firms: List<BusinessProfile>,
    employees: List<Employee>,
    attendanceRecords: List<AttendanceEntry>,
    skillLevels: List<SkillLevel> = emptyList(),
    initialFirmId: String,
    initialSite: String,
    isSaving: Boolean,
    onBack: () -> Unit,
    onCommitRows: (
        targetFirm: BusinessProfile,
        targetSite: String,
        targetMonthYear: String,
        rows: List<ImportPreviewRow>,
        onResult: (Result<AllInOneCommitSummary>) -> Unit
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val validInitialFirmId = remember(firms, initialFirmId) {
        firms.firstOrNull { it.id == initialFirmId }?.id
            ?: firms.firstOrNull()?.id
            ?: DefaultFirms.UTILITY_ID
    }
    val recentMonths = remember { PayrollFormatters.recentMonthOptions(8) }

    // Export selectors
    var exportFirmId by remember { mutableStateOf(validInitialFirmId) }
    var exportSite by remember { mutableStateOf(initialSite.ifBlank { DefaultSites.ALL_SITES }) }
    var exportMonth by remember { mutableStateOf(PayrollFormatters.currentMonthYear()) }
    var exportPrefilled by remember { mutableStateOf(true) }
    var isExporting by remember { mutableStateOf(false) }

    // Upload safety-lock selectors (re-selected independently when uploading!)
    var uploadFirmId by remember { mutableStateOf(validInitialFirmId) }
    var uploadSite by remember { mutableStateOf(initialSite.ifBlank { DefaultSites.ALL_SITES }) }
    var uploadMonth by remember { mutableStateOf(PayrollFormatters.currentMonthYear()) }
    var safetyConfirmed by remember { mutableStateOf(false) }

    var isParsing by remember { mutableStateOf(false) }
    var plan by remember { mutableStateOf<ImportWorkbookPlan?>(null) }
    var previewRows by remember { mutableStateOf<List<ImportPreviewRow>>(emptyList()) }
    var activeTabFilter by remember { mutableStateOf<ImportTabKind?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val exportFirm = firms.firstOrNull { it.id == exportFirmId } ?: firms.firstOrNull() ?: DefaultFirms.list.first()
    val exportSites = remember(exportFirm, employees) {
        listOf(DefaultSites.ALL_SITES) + DefaultSites.sitesForFirm(exportFirm, employees)
    }

    val uploadFirm = firms.firstOrNull { it.id == uploadFirmId } ?: firms.firstOrNull() ?: DefaultFirms.list.first()
    val uploadSites = remember(uploadFirm, employees) {
        listOf(DefaultSites.ALL_SITES) + DefaultSites.sitesForFirm(uploadFirm, employees)
    }

    fun triggerExport(singleTab: ImportTabKind?) {
        if (isExporting) return
        isExporting = true
        errorMessage = null
        statusMessage = null
        scope.launch {
            val res = AllInOneImportEngine.exportTemplateWorkbook(
                context = context,
                firm = exportFirm,
                siteLocation = exportSite,
                monthYear = exportMonth,
                employees = employees,
                attendanceRecords = attendanceRecords,
                prefilled = exportPrefilled,
                singleTab = singleTab
            )
            isExporting = false
            res.onSuccess { file ->
                val label = singleTab?.sheetTitle ?: "6-Tab All-in-One Template"
                XlsxEngine.shareXlsxFile(
                    context = context,
                    xlsxFile = file,
                    subject = "CrewBook $label — ${exportFirm.companyName}",
                    body = "Fill in only the columns you have. Leave blank cells empty so existing CrewBook records are never erased."
                )
                statusMessage = "Ready: ${file.name}"
            }.onFailure { err ->
                errorMessage = err.message ?: "Export failed"
            }
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isParsing = true
        errorMessage = null
        statusMessage = null
        safetyConfirmed = false
        scope.launch {
            val res = AllInOneImportEngine.parseWorkbookUri(
                context = context,
                uri = uri,
                targetFirm = uploadFirm,
                targetSite = uploadSite,
                targetMonthYear = uploadMonth,
                allEmployees = employees,
                attendanceRecords = attendanceRecords,
                skillLevels = skillLevels
            )
            isParsing = false
            res.onSuccess { parsed ->
                plan = parsed
                previewRows = parsed.rows
                activeTabFilter = null
                if (parsed.warning != null) errorMessage = parsed.warning
            }.onFailure { err ->
                plan = null
                previewRows = emptyList()
                errorMessage = err.message ?: "Could not parse selected spreadsheet"
            }
        }
    }

    val selectedCount = remember(previewRows) { previewRows.count { it.selected } }
    val crossCount = remember(previewRows) {
        previewRows.count { it.status == ImportRowStatus.CROSS_FIRM || it.status == ImportRowStatus.CROSS_SITE }
    }
    val displayedRows = remember(previewRows, activeTabFilter) {
        if (activeTabFilter == null) previewRows else previewRows.filter { it.tabKind == activeTabFilter }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text("All-in-One Importer", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("importer_back_button")) {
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
                .padding(innerPadding)
                .widthIn(max = 860.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // STEP 1: Export One 5-Tab Template or Single-Tab Templates
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.TableChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("1. Export Excel Template", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = "One workbook includes Employee Details, Daily & OT Rates, Mandays & OT, Advances, and Bank Details. Leave blank cells empty — they are always skipped on upload.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Firm chips
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            firms.forEach { firm ->
                                FilterChip(
                                    selected = exportFirmId == firm.id,
                                    onClick = {
                                        exportFirmId = firm.id
                                        exportSite = DefaultSites.ALL_SITES
                                    },
                                    label = { Text(DefaultFirms.shortLabelFor(firm)) },
                                    modifier = Modifier.testTag("importer_export_firm_${firm.id}")
                                )
                            }
                        }

                        // Site chips
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            exportSites.forEach { site ->
                                FilterChip(
                                    selected = exportSite == site,
                                    onClick = { exportSite = site },
                                    label = { Text(if (site == DefaultSites.ALL_SITES) "All Sites" else site) }
                                )
                            }
                        }

                        // Month chips
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            recentMonths.forEach { (mk, mLabel) ->
                                FilterChip(
                                    selected = exportMonth == mk,
                                    onClick = { exportMonth = mk },
                                    label = { Text(mLabel) }
                                )
                            }
                        }

                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = exportPrefilled,
                                onClick = { exportPrefilled = true },
                                shape = SegmentedButtonDefaults.itemShape(0, 2),
                                modifier = Modifier.testTag("importer_mode_prefilled")
                            ) {
                                Text("Pre-filled")
                            }
                            SegmentedButton(
                                selected = !exportPrefilled,
                                onClick = { exportPrefilled = false },
                                shape = SegmentedButtonDefaults.itemShape(1, 2),
                                modifier = Modifier.testTag("importer_mode_blank")
                            ) {
                                Text("Blank")
                            }
                        }

                        Button(
                            onClick = { triggerExport(null) },
                            enabled = !isExporting,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("importer_export_all_button")
                        ) {
                            if (isExporting) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            } else {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Export 6-Tab All-in-One .xlsx", fontWeight = FontWeight.Bold)
                        }

                        Text(
                            text = "Or export a single tab:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ImportTabKind.entries.forEach { kind ->
                                OutlinedButton(
                                    onClick = { triggerExport(kind) },
                                    enabled = !isExporting,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("importer_export_single_${kind.name.lowercase()}")
                                ) {
                                    Text(kind.shortLabel, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // STEP 2: Safety-Locked Upload
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("2. Upload with Firm & Site Safety Lock", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = "Re-select the target Firm, Site, and Month before uploading so data can never accidentally overwrite the wrong site.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            firms.forEach { firm ->
                                FilterChip(
                                    selected = uploadFirmId == firm.id,
                                    onClick = {
                                        uploadFirmId = firm.id
                                        uploadSite = DefaultSites.ALL_SITES
                                        plan = null
                                        previewRows = emptyList()
                                    },
                                    label = { Text(DefaultFirms.shortLabelFor(firm)) },
                                    modifier = Modifier.testTag("importer_upload_firm_${firm.id}")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            uploadSites.forEach { site ->
                                FilterChip(
                                    selected = uploadSite == site,
                                    onClick = {
                                        uploadSite = site
                                        plan = null
                                        previewRows = emptyList()
                                    },
                                    label = { Text(if (site == DefaultSites.ALL_SITES) "All Sites" else site) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            recentMonths.forEach { (mk, mLabel) ->
                                FilterChip(
                                    selected = uploadMonth == mk,
                                    onClick = {
                                        uploadMonth = mk
                                        plan = null
                                        previewRows = emptyList()
                                    },
                                    label = { Text(mLabel) }
                                )
                            }
                        }

                        Button(
                            onClick = {
                                filePickerLauncher.launch(
                                    arrayOf(
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "application/csv",
                                        "*/*"
                                    )
                                )
                            },
                            enabled = !isParsing && !isSaving,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("importer_pick_file_button")
                        ) {
                            if (isParsing) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            } else {
                                Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isParsing) "Scanning File..." else "Choose .xlsx or .csv File", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (statusMessage != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                            Text(statusMessage.orEmpty(), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            if (errorMessage != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(18.dp))
                            Text(errorMessage.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }

            // STEP 3: Preview & Safety Confirmation
            plan?.let { activePlan ->
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "3. Review Changes (${activePlan.fileName})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Detected: ${activePlan.detectedTabs.joinToString(" • ").ifBlank { "None" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (crossCount > 0) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "$crossCount row(s) belong to a different Firm or Site and are unchecked by default for safety.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = activeTabFilter == null,
                                    onClick = { activeTabFilter = null },
                                    label = { Text("All (${previewRows.size})") }
                                )
                                ImportTabKind.entries.forEach { k ->
                                    val c = previewRows.count { it.tabKind == k }
                                    if (c > 0) {
                                        FilterChip(
                                            selected = activeTabFilter == k,
                                            onClick = { activeTabFilter = k },
                                            label = { Text("${k.shortLabel} ($c)") }
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Checkbox(
                                    checked = safetyConfirmed,
                                    onCheckedChange = { safetyConfirmed = it },
                                    modifier = Modifier.testTag("importer_safety_confirm_checkbox")
                                )
                                Text(
                                    text = "Confirm target: ${uploadFirm.companyName} • ${if (uploadSite == DefaultSites.ALL_SITES) "All Sites" else uploadSite} • ${PayrollFormatters.monthLabelFromKey(uploadMonth)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Button(
                                onClick = {
                                    val toCommit = previewRows.filter { it.selected }
                                    if (toCommit.isEmpty()) return@Button
                                    onCommitRows(uploadFirm, uploadSite, uploadMonth, toCommit) { res ->
                                        res.onSuccess { summary ->
                                            val parts = buildList {
                                                if (summary.createdEmployees > 0) add("${summary.createdEmployees} added")
                                                if (summary.updatedEmployees > 0) add("${summary.updatedEmployees} employees updated")
                                                if (summary.updatedAttendance > 0) add("${summary.updatedAttendance} attendance rows")
                                                if (summary.addedAdvances > 0) add("${summary.addedAdvances} advances")
                                            }.joinToString(", ").ifEmpty { "No changes needed" }
                                            statusMessage = "Synced successfully: $parts"
                                            errorMessage = null
                                            plan = null
                                            previewRows = emptyList()
                                            safetyConfirmed = false
                                        }.onFailure { err ->
                                            errorMessage = err.message ?: "Import failed"
                                        }
                                    }
                                },
                                enabled = safetyConfirmed && selectedCount > 0 && !isSaving,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("importer_commit_button")
                            ) {
                                if (isSaving) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Syncing...")
                                } else {
                                    Text("Apply & Sync $selectedCount Selected Row${if (selectedCount == 1) "" else "s"}", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                items(displayedRows, key = { it.id }) { row ->
                    val badgeBg = when (row.status) {
                        ImportRowStatus.NEW -> MaterialTheme.colorScheme.primaryContainer
                        ImportRowStatus.UPDATE -> MaterialTheme.colorScheme.tertiaryContainer
                        ImportRowStatus.CROSS_FIRM, ImportRowStatus.CROSS_SITE -> MaterialTheme.colorScheme.errorContainer
                        ImportRowStatus.SKIP -> MaterialTheme.colorScheme.surfaceVariant
                    }
                    val badgeFg = when (row.status) {
                        ImportRowStatus.NEW -> MaterialTheme.colorScheme.onPrimaryContainer
                        ImportRowStatus.UPDATE -> MaterialTheme.colorScheme.onTertiaryContainer
                        ImportRowStatus.CROSS_FIRM, ImportRowStatus.CROSS_SITE -> MaterialTheme.colorScheme.onErrorContainer
                        ImportRowStatus.SKIP -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(
                                checked = row.selected,
                                enabled = row.status != ImportRowStatus.SKIP,
                                onCheckedChange = { checked ->
                                    previewRows = previewRows.map {
                                        if (it.id == row.id) it.copy(selected = checked) else it
                                    }
                                }
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = row.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Surface(shape = RoundedCornerShape(6.dp), color = badgeBg) {
                                        Text(
                                            text = row.status.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = badgeFg,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${row.tabKind.shortLabel} • Row ${row.rowNumber} • ${row.note}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (row.changesSummary.isNotBlank()) {
                                    Text(
                                        text = row.changesSummary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
