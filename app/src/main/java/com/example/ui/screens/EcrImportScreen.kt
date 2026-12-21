package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMono
import com.example.util.EcrFormat
import com.example.util.EcrParser
import com.example.util.ParsedEcrEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EcrImportScreen(
    firms: List<BusinessProfile>,
    initialFirmId: String,
    existingEmployees: List<Employee>,
    isSaving: Boolean,
    onBack: () -> Unit,
    onImport: (
        targetFirm: BusinessProfile,
        targetSiteLocation: String,
        entries: List<ParsedEcrEntry>,
        updateDuplicates: Boolean,
        importGrossWagesAsBase: Boolean
    ) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Import PF / ESIC CSV", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("ecr_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        BulkCsvImporterContent(
            firms = firms,
            initialFirmId = initialFirmId,
            existingEmployees = existingEmployees,
            isSaving = isSaving,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            onImport = onImport
        )
    }
}

private enum class CsvPreviewFilter(val label: String) {
    ALL("All"),
    NEW("New only"),
    MATCHES("Matches")
}

/**
 * Single unified PF / ESIC CSV bulk importer embedded inside Add Crew → Bulk CSV tab.
 * Supports PF ECR (#~# .txt), EPFO Active Members CSV, and ESIC CSV/TSV with preview checkboxes.
 */
@Composable
fun BulkCsvImporterContent(
    firms: List<BusinessProfile>,
    initialFirmId: String,
    existingEmployees: List<Employee>,
    isSaving: Boolean,
    modifier: Modifier = Modifier,
    onImport: (
        targetFirm: BusinessProfile,
        targetSiteLocation: String,
        entries: List<ParsedEcrEntry>,
        updateDuplicates: Boolean,
        importGrossWagesAsBase: Boolean
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedFirmId by remember(initialFirmId, firms) {
        mutableStateOf(
            firms.firstOrNull { it.id == initialFirmId }?.id
                ?: firms.firstOrNull()?.id
                ?: DefaultFirms.UTILITY_ID
        )
    }
    val selectedFirm = firms.firstOrNull { it.id == selectedFirmId } ?: DefaultFirms.list.first()
    val sitePresets = remember(selectedFirm, existingEmployees) {
        DefaultSites.sitesForFirm(selectedFirm, existingEmployees)
    }
    var targetSiteLocation by remember(selectedFirmId) { mutableStateOf("") }

    var ecrFormat by remember { mutableStateOf(EcrFormat.AUTO) }
    var rawText by remember { mutableStateOf("") }
    var loadedFileName by remember { mutableStateOf<String?>(null) }
    var parsedEntries by remember { mutableStateOf<List<ParsedEcrEntry>>(emptyList()) }
    var previewFilter by remember { mutableStateOf(CsvPreviewFilter.ALL) }
    var updateDuplicates by remember { mutableStateOf(true) }
    var importWagesAsBase by remember { mutableStateOf(false) }
    var showPasteBox by remember { mutableStateOf(false) }
    var parseMessage by remember { mutableStateOf<String?>(null) }

    val existingMatches = remember(existingEmployees, selectedFirmId) {
        val firmEmps = existingEmployees.filter { it.firmId == selectedFirmId }
        val uans = firmEmps.mapNotNull { it.uanNumber.takeIf { u -> u.isNotBlank() } }.toSet()
        val esis = firmEmps.mapNotNull { it.esiNumber.takeIf { e -> e.isNotBlank() } }.toSet()
        val names = firmEmps.map { EcrParser.normalizeName(it.fullName) }.toSet()
        Triple(uans, esis, names)
    }

    fun isMatch(entry: ParsedEcrEntry): Boolean =
        (entry.uanNumber.isNotBlank() && existingMatches.first.contains(entry.uanNumber)) ||
            (entry.esiNumber.isNotBlank() && existingMatches.second.contains(entry.esiNumber)) ||
            existingMatches.third.contains(EcrParser.normalizeName(entry.fullName))

    fun runParse(text: String, fmt: EcrFormat) {
        val entries = EcrParser.parse(text, fmt)
        parsedEntries = entries
        parseMessage = if (entries.isEmpty() && text.isNotBlank()) {
            "No employee rows found. Choose a valid PF (.csv/.txt) or ESIC (.csv) file."
        } else null
    }

    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val readResult = withContext(Dispatchers.IO) {
                    runCatching {
                        val content = context.contentResolver.openInputStream(uri)
                            ?.bufferedReader()
                            ?.use { it.readText() }
                            .orEmpty()
                        val displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "CSV file"
                        displayName to content
                    }
                }
                readResult.onSuccess { (name, content) ->
                    loadedFileName = name
                    rawText = content
                    runParse(content, ecrFormat)
                }.onFailure { err ->
                    parseMessage = err.message ?: "Unable to read file."
                }
            }
        }
    }

    val selectedNewCount = parsedEntries.count { it.selected && !isMatch(it) }
    val selectedMatchCount = parsedEntries.count { it.selected && isMatch(it) }
    val totalSelected = selectedNewCount + (if (updateDuplicates) selectedMatchCount else 0)
    val visibleEntries = remember(parsedEntries, previewFilter, existingMatches) {
        when (previewFilter) {
            CsvPreviewFilter.ALL -> parsedEntries
            CsvPreviewFilter.NEW -> parsedEntries.filter { !isMatch(it) }
            CsvPreviewFilter.MATCHES -> parsedEntries.filter { isMatch(it) }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Firm + Site + File Picker (single clean card)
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
                    Text(
                        text = "Bulk Add via PF or ESIC CSV",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Upload one PF (#~# .txt / Active Members .csv) or ESIC (.csv) file. Review matches before importing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        firms.forEach { firm ->
                            FilterChip(
                                selected = selectedFirmId == firm.id,
                                onClick = { selectedFirmId = firm.id },
                                label = { Text(DefaultFirms.shortLabelFor(firm), maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (sitePresets.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            sitePresets.take(6).forEach { site ->
                                FilterChip(
                                    selected = targetSiteLocation.equals(site, ignoreCase = true),
                                    onClick = {
                                        targetSiteLocation = if (targetSiteLocation.equals(site, ignoreCase = true)) "" else site
                                    },
                                    label = { Text(site, maxLines = 1) }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = targetSiteLocation,
                        onValueChange = { targetSiteLocation = it },
                        label = { Text("Default Site (Optional)") },
                        placeholder = { Text("e.g. Everest, Birlanu") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ecr_site_input")
                    )

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EcrFormat.entries.forEach { fmt ->
                            FilterChip(
                                selected = ecrFormat == fmt,
                                onClick = {
                                    ecrFormat = fmt
                                    if (rawText.isNotBlank()) runParse(rawText, fmt)
                                },
                                label = { Text(fmt.label, maxLines = 1) }
                            )
                        }
                    }

                    Button(
                        onClick = {
                            fileLauncher.launch(arrayOf("text/csv", "text/plain", "text/*", "*/*"))
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pick_ecr_file_button")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = loadedFileName ?: "Choose PF / ESIC CSV File",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    TextButton(
                        onClick = { showPasteBox = !showPasteBox },
                        modifier = Modifier.align(Alignment.Start)
                    ) {
                        Text(if (showPasteBox) "Hide paste box" else "Or paste rows manually")
                    }

                    if (showPasteBox) {
                        OutlinedTextField(
                            value = rawText,
                            onValueChange = { rawText = it },
                            label = { Text("Paste PF / ESIC lines") },
                            placeholder = { Text("100123456789#~#RAMESH KUMAR#~#18500#~#...") },
                            minLines = 3,
                            maxLines = 5,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ecr_paste_input")
                        )
                        OutlinedButton(
                            onClick = { runParse(rawText, ecrFormat) },
                            enabled = rawText.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("parse_ecr_button")
                        ) {
                            Text("Preview Rows")
                        }
                    }

                    if (parseMessage != null) {
                        Text(
                            text = parseMessage ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        // Preview & Options
        if (parsedEntries.isNotEmpty()) {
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Update matched employees", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Fill missing UAN, ESIC, DOB, DOJ, mobile or IFSC.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(checked = updateDuplicates, onCheckedChange = { updateDuplicates = it })
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Use gross wages as base salary", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Optional fallback for employees without daily rates.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(checked = importWagesAsBase, onCheckedChange = { importWagesAsBase = it })
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Preview (${parsedEntries.count { it.selected }} / ${parsedEntries.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row {
                            TextButton(onClick = {
                                parsedEntries = parsedEntries.map { it.copy(selected = true) }
                            }) { Text("All") }
                            TextButton(onClick = {
                                parsedEntries = parsedEntries.map { it.copy(selected = !isMatch(it)) }
                            }) { Text("New only") }
                            TextButton(onClick = {
                                parsedEntries = parsedEntries.map { it.copy(selected = false) }
                            }) { Text("None") }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CsvPreviewFilter.entries.forEach { f ->
                            FilterChip(
                                selected = previewFilter == f,
                                onClick = { previewFilter = f },
                                label = { Text(f.label, maxLines = 1) }
                            )
                        }
                    }
                }
            }

            itemsIndexed(visibleEntries, key = { _, e -> e.key }) { _, entry ->
                val actualIdx = parsedEntries.indexOfFirst { it.key == entry.key }
                val matched = isMatch(entry)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (actualIdx >= 0) {
                                parsedEntries = parsedEntries.toMutableList().also {
                                    it[actualIdx] = entry.copy(selected = !entry.selected)
                                }
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = entry.selected,
                            onCheckedChange = { checked ->
                                if (actualIdx >= 0) {
                                    parsedEntries = parsedEntries.toMutableList().also {
                                        it[actualIdx] = entry.copy(selected = checked)
                                    }
                                }
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = entry.fullName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                StatusPill(
                                    text = if (matched) "Match" else "New",
                                    containerColor = if (matched) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = if (matched) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            val meta = buildList {
                                if (entry.uanNumber.isNotBlank()) add("UAN ${entry.uanNumber}")
                                if (entry.esiNumber.isNotBlank()) add("ESI ${entry.esiNumber}")
                                if (entry.dateOfJoining.isNotBlank()) add("DOJ ${entry.dateOfJoining}")
                                if (entry.grossWages > 0.0) add(PayrollFormatters.formatInr(entry.grossWages))
                            }.joinToString(" • ")
                            if (meta.isNotBlank()) {
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = {
                        onImport(selectedFirm, targetSiteLocation, parsedEntries, updateDuplicates, importWagesAsBase)
                    },
                    enabled = !isSaving && totalSelected > 0,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("confirm_ecr_import_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Importing...")
                    } else {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        val label = buildList {
                            if (selectedNewCount > 0) add("Add $selectedNewCount new")
                            if (updateDuplicates && selectedMatchCount > 0) add("Update $selectedMatchCount")
                        }.joinToString(" • ").ifEmpty { "Select employees to import" }
                        Text(label, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
