package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.firestore.GstBillingRepository
import com.example.data.model.BusinessProfile
import com.example.data.model.GstBillingSnapshot
import com.example.data.model.GstFirmSettings
import com.example.data.model.IndianStates
import com.example.data.model.PayrollFormatters
import com.example.ui.theme.JetBrainsMono
import com.example.util.FreeGstBillingImporter
import com.example.util.FreeGstImportPlan
import com.example.util.GstTaxEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun GstSummarySettingsTab(
    snapshot: GstBillingSnapshot,
    firms: List<BusinessProfile>,
    initialMonth: String,
    onSaveFirmSettings: (String, GstFirmSettings) -> Unit,
    onExportCsv: (String, String) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: (String) -> Unit,
    onPreviewFreeGstImport: (String, String) -> Result<FreeGstImportPlan> = { json, firmId ->
        runCatching { FreeGstBillingImporter.previewAndMap(json, snapshot, firms, firmId) }
    },
    onCommitFreeGstImport: (FreeGstImportPlan, () -> Unit) -> Unit = { _, done -> done() }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var monthKey by remember { mutableStateOf(initialMonth) }
    var selectedFirmId by remember { mutableStateOf(firms.firstOrNull()?.id.orEmpty()) }
    val selectedFirm = firms.firstOrNull { it.id == selectedFirmId } ?: firms.firstOrNull()
    val summary = remember(snapshot.documents, monthKey, selectedFirmId) {
        GstTaxEngine.buildMonthlySummary(snapshot.documents, monthKey, selectedFirmId)
    }
    val loadedSettings = snapshot.settings.forFirm(selectedFirmId, selectedFirm?.gstNumber.orEmpty())

    var stateCode by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.stateCode) }
    var invPrefix by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.invoicePrefix) }
    var qtPrefix by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.quotationPrefix) }
    var bosPrefix by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.bosPrefix) }
    var cnPrefix by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.creditNotePrefix) }
    var dcPrefix by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.challanPrefix) }
    var bankName by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.bankName) }
    var bankAc by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.bankAccountNumber) }
    var bankIfsc by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.bankIfsc) }
    var upiId by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.upiId) }
    var terms by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.terms) }
    var firmMenu by remember { mutableStateOf(false) }
    var stateMenu by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var pendingFreeGstPlan by remember { mutableStateOf<FreeGstImportPlan?>(null) }
    var importError by remember { mutableStateOf<String?>(null) }
    var isImportingFreeGst by remember { mutableStateOf(false) }

    val freeGstPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            importError = null
            scope.launch {
                val readRes = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                            ?: error("Could not read selected file.")
                    }
                }
                readRes.onSuccess { text ->
                    if (FreeGstBillingImporter.isFreeGstBackup(text)) {
                        onPreviewFreeGstImport(text, selectedFirmId)
                            .onSuccess { plan -> pendingFreeGstPlan = plan }
                            .onFailure { err -> importError = err.message ?: "Failed to parse Free-GST-Billing backup." }
                    } else {
                        // Fall back cleanly to CrewBook native backup restore if user picked a CrewBook JSON
                        onImportBackup(text)
                    }
                }.onFailure { err ->
                    importError = err.message ?: "Unable to open selected JSON file."
                }
            }
        }
    }

    val shardUsagePct = (snapshot.maxShardBytes.toFloat() / GstBillingRepository.MAX_SHARD_BYTES.toFloat()).coerceIn(0f, 1f)

    LazyColumn(
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Monthly GST Output Summary
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column {
                            Text("Monthly GST Output Summary", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("${summary.invoiceCount} inv · ${summary.creditNoteCount} CN", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedTextField(
                            value = monthKey,
                            onValueChange = { if (it.length <= 7) monthKey = it },
                            label = { Text("YYYY-MM") },
                            singleLine = true,
                            modifier = Modifier.padding(start = 8.dp).size(width = 112.dp, height = 56.dp)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        SummaryStat("Taxable", summary.taxableTotal)
                        SummaryStat("CGST", summary.cgstTotal)
                        SummaryStat("SGST", summary.sgstTotal)
                        SummaryStat("IGST", summary.igstTotal)
                    }
                    HorizontalDivider()
                    Text(
                        "Firm: ${selectedFirm?.companyName ?: "All Firms"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Total Output Tax: ${PayrollFormatters.formatInr(summary.totalTax)}", style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        OutlinedButton(onClick = { onExportCsv(monthKey, selectedFirmId) }, modifier = Modifier.testTag("gst_export_csv_btn")) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("CSV")
                        }
                    }
                    if (summary.hsnRows.isNotEmpty()) {
                        HorizontalDivider()
                        Text("HSN / SAC Breakup", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        summary.hsnRows.forEach { r ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${r.hsnSac} (${r.gstRate.toString().removeSuffix(".0")}%)", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono))
                                Text("Taxable ${PayrollFormatters.formatInr(r.taxableValue)} · Tax ${PayrollFormatters.formatInr(r.totalTax)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        // Per-Firm Settings
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Firm Prefixes, Bank & UPI Settings", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Box {
                        OutlinedTextField(value = selectedFirm?.companyName ?: "Select Firm", onValueChange = {}, readOnly = true, enabled = false, label = { Text("Firm") }, modifier = Modifier.fillMaxWidth())
                        Box(modifier = Modifier.matchParentSize().clickable { firmMenu = true })
                        DropdownMenu(expanded = firmMenu, onDismissRequest = { firmMenu = false }) {
                            firms.forEach { f ->
                                DropdownMenuItem(text = { Text(f.companyName) }, onClick = { selectedFirmId = f.id; firmMenu = false })
                            }
                        }
                    }
                    Box {
                        OutlinedTextField(value = IndianStates.labelForCode(stateCode), onValueChange = {}, readOnly = true, enabled = false, label = { Text("Seller State Code") }, modifier = Modifier.fillMaxWidth())
                        Box(modifier = Modifier.matchParentSize().clickable { stateMenu = true })
                        DropdownMenu(expanded = stateMenu, onDismissRequest = { stateMenu = false }) {
                            IndianStates.ALL.forEach { s ->
                                DropdownMenuItem(text = { Text("${s.code} - ${s.name}") }, onClick = { stateCode = s.code; stateMenu = false })
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = invPrefix, onValueChange = { invPrefix = it.uppercase() }, label = { Text("INV Prefix") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = qtPrefix, onValueChange = { qtPrefix = it.uppercase() }, label = { Text("QT Prefix") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = bosPrefix, onValueChange = { bosPrefix = it.uppercase() }, label = { Text("BOS Prefix") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = cnPrefix, onValueChange = { cnPrefix = it.uppercase() }, label = { Text("CN Prefix") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = dcPrefix, onValueChange = { dcPrefix = it.uppercase() }, label = { Text("DC Prefix") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = bankName, onValueChange = { bankName = it }, label = { Text("Bank Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = bankAc, onValueChange = { bankAc = it }, label = { Text("Account Number") }, singleLine = true, modifier = Modifier.weight(1.2f))
                        OutlinedTextField(value = bankIfsc, onValueChange = { bankIfsc = it.uppercase() }, label = { Text("IFSC") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = upiId, onValueChange = { upiId = it }, label = { Text("UPI ID (Printed on PDF)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = terms, onValueChange = { terms = it }, label = { Text("Invoice Terms & Conditions") }, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            onSaveFirmSettings(
                                selectedFirmId,
                                loadedSettings.copy(
                                    stateCode = stateCode,
                                    invoicePrefix = invPrefix.trim().ifBlank { "INV" },
                                    quotationPrefix = qtPrefix.trim().ifBlank { "QT" },
                                    bosPrefix = bosPrefix.trim().ifBlank { "BOS" },
                                    creditNotePrefix = cnPrefix.trim().ifBlank { "CN" },
                                    challanPrefix = dcPrefix.trim().ifBlank { "DC" },
                                    bankName = bankName.trim(),
                                    bankAccountNumber = bankAc.trim(),
                                    bankIfsc = bankIfsc.trim().uppercase(),
                                    upiId = upiId.trim(),
                                    terms = terms.trim()
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("gst_save_settings_btn")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Save Firm GST Settings")
                    }
                }
            }
        }

        // One-Click Free-GST-Billing-Software Migration Importer
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Import from Free-GST-Billing-Software", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "One-click non-destructive import for freegstbill-backup-*.json. Merges business bank/terms, clients, suppliers, services/items, invoices, receipts, and invoice sequence numbers without overwriting existing CrewBook data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    importError?.let { msg ->
                        Text(msg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                    Button(
                        onClick = { freeGstPicker.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        modifier = Modifier.fillMaxWidth().testTag("import_freegst_json_btn")
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Import Free-GST-Billing JSON")
                    }
                }
            }
        }

        // Cloud Sync Health & JSON Backup
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Cloud Sync Health & Backup", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Largest FY shard: ${snapshot.maxShardBytes / 1024} KB / ${GstBillingRepository.MAX_SHARD_BYTES / 1024} KB safe cap · Total: ${snapshot.totalCloudBytes / 1024} KB",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LinearProgressIndicator(
                        progress = { shardUsagePct },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = if (shardUsagePct > 0.75f) Color(0xFFD97706) else Color(0xFF059669)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onExportBackup, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Export JSON")
                        }
                        OutlinedButton(onClick = { showImportDialog = true }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Restore JSON")
                        }
                    }
                }
            }
        }
    }

    pendingFreeGstPlan?.let { plan ->
        Dialog(onDismissRequest = { if (!isImportingFreeGst) pendingFreeGstPlan = null }) {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Import Preview (v${plan.sourceVersion})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Target firm: ${plan.targetFirmName}" + (if (plan.exportedAt.isNotBlank()) " • Exported ${plan.exportedAt.take(10)}" else ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("• Firm profiles updated: ${plan.firmsUpdated}", style = MaterialTheme.typography.bodySmall)
                            Text("• Parties to add: ${plan.partiesAdded}", style = MaterialTheme.typography.bodySmall)
                            Text("• Services / items to add: ${plan.itemsAdded}", style = MaterialTheme.typography.bodySmall)
                            Text("• Documents / invoices to add: ${plan.docsAdded}", style = MaterialTheme.typography.bodySmall)
                            Text("• Receipts / payments to add: ${plan.paymentsAdded}", style = MaterialTheme.typography.bodySmall)
                            Text("• Duplicates safely skipped: ${plan.duplicatesSkipped}", style = MaterialTheme.typography.bodySmall)
                            if (plan.nextInvoiceSeq > 1) {
                                Text(
                                    "• Next invoice counter: #${plan.nextInvoiceSeq.toString().padStart(4, '0')}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (plan.sampleDocNumbers.isNotEmpty()) {
                                Text(
                                    "Samples: ${plan.sampleDocNumbers.joinToString(", ")}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (plan.warnings.isNotEmpty()) {
                        plan.warnings.forEach { w ->
                            Text("Note: $w", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            enabled = !isImportingFreeGst,
                            onClick = { pendingFreeGstPlan = null },
                            modifier = Modifier.weight(1f)
                        ) { Text("Cancel") }
                        Button(
                            enabled = !isImportingFreeGst,
                            onClick = {
                                isImportingFreeGst = true
                                onCommitFreeGstImport(plan) {
                                    isImportingFreeGst = false
                                    pendingFreeGstPlan = null
                                }
                            },
                            modifier = Modifier.weight(1.3f).testTag("confirm_freegst_import_btn")
                        ) {
                            Text(if (isImportingFreeGst) "Importing..." else "Import All into CrewBook")
                        }
                    }
                }
            }
        }
    }

    if (showImportDialog) {
        var jsonInput by remember { mutableStateOf("") }
        Dialog(onDismissRequest = { showImportDialog = false }) {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Restore GST Backup JSON", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = jsonInput,
                        onValueChange = { jsonInput = it },
                        label = { Text("Paste exported JSON") },
                        modifier = Modifier.fillMaxWidth().height(160.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { showImportDialog = false }, modifier = Modifier.weight(1f)) { Text("Cancel") }
                        Button(
                            onClick = {
                                if (jsonInput.isNotBlank()) {
                                    if (FreeGstBillingImporter.isFreeGstBackup(jsonInput)) {
                                        onPreviewFreeGstImport(jsonInput, selectedFirmId)
                                            .onSuccess { pendingFreeGstPlan = it }
                                            .onFailure { importError = it.message ?: "Invalid backup JSON." }
                                    } else {
                                        onImportBackup(jsonInput)
                                    }
                                    showImportDialog = false
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Restore") }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: Double) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            PayrollFormatters.formatInr(value),
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
            fontWeight = FontWeight.Bold
        )
    }
}
