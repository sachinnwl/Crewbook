package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apartment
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultFirms
import com.example.data.model.Employee
import com.example.data.model.PayrollFormatters
import com.example.ui.components.StatusPill
import com.example.ui.components.UtilityVerifiedSyncCard
import com.example.ui.components.VedantVerifiedSyncCard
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
    onSyncVerifiedUtility: (groupASite: String, groupBSite: String, groupCSite: String) -> Unit = { _, _, _ -> },
    onSyncVerifiedVedant: (defaultSiteLocation: String, includeLeftService: Boolean) -> Unit = { _, _ -> },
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
        com.example.data.model.DefaultSites.sitesForFirm(selectedFirm, existingEmployees)
    }
    var targetSiteLocation by remember(selectedFirmId) { mutableStateOf("") }

    var ecrFormat by remember { mutableStateOf(EcrFormat.AUTO) }
    var rawText by remember { mutableStateOf("") }
    var loadedFileName by remember { mutableStateOf<String?>(null) }
    var parsedEntries by remember { mutableStateOf<List<ParsedEcrEntry>>(emptyList()) }
    var updateDuplicates by remember { mutableStateOf(true) }
    var importWagesAsBase by remember { mutableStateOf(false) }
    var parseMessage by remember { mutableStateOf<String?>(null) }

    val existingMatches = remember(existingEmployees, selectedFirmId) {
        val firmEmps = existingEmployees.filter { it.firmId == selectedFirmId }
        val uans = firmEmps.mapNotNull { it.uanNumber.takeIf { u -> u.isNotBlank() } }.toSet()
        val esis = firmEmps.mapNotNull { it.esiNumber.takeIf { e -> e.isNotBlank() } }.toSet()
        val names = firmEmps.map { EcrParser.normalizeName(it.fullName) }.toSet()
        Triple(uans, esis, names)
    }

    fun runParse(text: String, fmt: EcrFormat) {
        val entries = EcrParser.parse(text, fmt)
        parsedEntries = entries
        parseMessage = if (entries.isEmpty() && text.isNotBlank()) {
            "No employee rows detected. Make sure PF ECR lines contain #~# or ESIC file is CSV/tab-separated."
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
                        val displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "ECR file"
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

    val selectedCount = parsedEntries.count { it.selected }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Import PF / ESIC ECR", style = MaterialTheme.typography.titleLarge) },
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Verified Utility Nov 2026 One-Tap Sync
            item {
                UtilityVerifiedSyncCard(
                    existingEmployees = existingEmployees,
                    isSaving = isSaving,
                    onConfirmSync = onSyncVerifiedUtility
                )
            }

            // Verified Vedant Nov 2026 One-Tap Sync
            item {
                VedantVerifiedSyncCard(
                    existingEmployees = existingEmployees,
                    isSaving = isSaving,
                    onConfirmSync = onSyncVerifiedVedant
                )
            }

            // Firm Selector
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Apartment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "1. Choose Target Firm",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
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
                        Text(
                            text = "Employees will be added to ${selectedFirm.companyName}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Assign Company / Site (Optional)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (sitePresets.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                sitePresets.take(4).forEach { site ->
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
                            label = { Text("Company / Site Name") },
                            placeholder = { Text("e.g. Everest, Birlanu (leave blank to assign later)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ecr_site_input")
                        )
                    }
                }
            }

            // Upload / Paste Card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "2. Upload ECR File or Paste Rows",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

                        OutlinedButton(
                            onClick = {
                                fileLauncher.launch(arrayOf("text/plain", "text/csv", "text/*", "*/*"))
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("pick_ecr_file_button")
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = loadedFileName ?: "Select PF (.txt) or ESIC (.csv) File",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedTextField(
                            value = rawText,
                            onValueChange = { rawText = it },
                            label = { Text("Or paste ECR lines here") },
                            placeholder = {
                                Text("100123456789#~#RAMESH KUMAR#~#18500#~#...\nor IP Number,IP Name,Wages")
                            },
                            minLines = 3,
                            maxLines = 6,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ecr_paste_input")
                        )

                        Button(
                            onClick = { runParse(rawText, ecrFormat) },
                            enabled = rawText.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("parse_ecr_button")
                        ) {
                            Text("Preview Extracted Employees")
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

            // Import Options & Preview
            if (parsedEntries.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Merge with existing records", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Updates missing UAN / ESI if name or ID already exists in this firm.",
                                        style = MaterialTheme.typography.bodySmall,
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
                                    Text("Use Gross Wages as Base Salary", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Optional: pre-fill default salary from ECR gross wages column.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(checked = importWagesAsBase, onCheckedChange = { importWagesAsBase = it })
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
                            text = "Preview ($selectedCount of ${parsedEntries.size} selected)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row {
                            TextButton(onClick = {
                                parsedEntries = parsedEntries.map { it.copy(selected = true) }
                            }) { Text("All") }
                            TextButton(onClick = {
                                parsedEntries = parsedEntries.map { it.copy(selected = false) }
                            }) { Text("None") }
                        }
                    }
                }

                itemsIndexed(parsedEntries, key = { _, e -> e.key }) { index, entry ->
                    val isExisting = (entry.uanNumber.isNotBlank() && existingMatches.first.contains(entry.uanNumber)) ||
                        (entry.esiNumber.isNotBlank() && existingMatches.second.contains(entry.esiNumber)) ||
                        existingMatches.third.contains(EcrParser.normalizeName(entry.fullName))

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                parsedEntries = parsedEntries.toMutableList().also {
                                    it[index] = entry.copy(selected = !entry.selected)
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = entry.selected,
                                onCheckedChange = { checked ->
                                    parsedEntries = parsedEntries.toMutableList().also {
                                        it[index] = entry.copy(selected = checked)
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
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    StatusPill(
                                        text = if (isExisting) "Existing" else "New",
                                        containerColor = if (isExisting) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = if (isExisting) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                                val idLine = buildList {
                                    if (entry.uanNumber.isNotBlank()) add("UAN: ${entry.uanNumber}")
                                    if (entry.esiNumber.isNotBlank()) add("ESI: ${entry.esiNumber}")
                                    if (entry.grossWages > 0.0) add("Wages: ${PayrollFormatters.formatInr(entry.grossWages)}")
                                }.joinToString("  •  ")
                                if (idLine.isNotBlank()) {
                                    Text(
                                        text = idLine,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = {
                            onImport(selectedFirm, targetSiteLocation, parsedEntries, updateDuplicates, importWagesAsBase)
                        },
                        enabled = !isSaving && selectedCount > 0,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("confirm_ecr_import_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Importing...")
                        } else {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Import $selectedCount Employees to ${DefaultFirms.shortLabelFor(selectedFirm)}")
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}
