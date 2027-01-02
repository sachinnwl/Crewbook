package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.firestore.GstBillingRepository
import com.example.data.model.BusinessProfile
import com.example.data.model.GstBillingSnapshot
import com.example.data.model.GstDocType
import com.example.data.model.GstFirmBusinessType
import com.example.data.model.GstFirmSettings
import com.example.data.model.GstInvoiceLayout
import com.example.data.model.GstInvoiceThemes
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
    initialFirmId: String = "",
    initialMonth: String,
    onAddFirmClick: () -> Unit = {},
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
    var selectedFirmId by remember(initialFirmId, firms) {
        mutableStateOf(initialFirmId.ifBlank { firms.firstOrNull()?.id.orEmpty() })
    }
    val selectedFirm = firms.firstOrNull { it.id == selectedFirmId } ?: firms.firstOrNull()
    val loadedSettings = snapshot.settings.forFirm(selectedFirmId, selectedFirm?.gstNumber.orEmpty())
    val fyNow = remember { GstTaxEngine.financialYearKey(PayrollFormatters.todayIso()) }

    var businessType by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.businessType) }
    var pdfTemplate by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.layout.id) }
    var invoiceTheme by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.themePalette.id) }
    var roundOffMode by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.roundOffMode.ifBlank { "nearest" }) }
    var lowStockText by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.lowStockThreshold.toString().removeSuffix(".0")) }

    var invPrefix by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.invoicePrefix) }
    var brandPrefix by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.brandPrefix) }
    var separator by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.separator.ifBlank { "/" }) }
    var showFinYear by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.showFinYear) }
    var padDigitsText by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.padDigits.coerceIn(1, 6).toString()) }
    var startNumberText by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.startNumber.coerceAtLeast(1).toString()) }
    var dateFormat by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.dateFormat.ifBlank { "dd-mon-yyyy" }) }
    var qtPrefix by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.quotationPrefix) }
    var soPrefix by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.soPrefix) }
    var proformaPrefix by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.proformaPrefix) }
    var bosPrefix by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.bosPrefix) }
    var cnPrefix by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.creditNotePrefix) }
    var dcPrefix by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.challanPrefix) }
    var poPrefix by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.poPrefix) }
    var dnPrefix by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.dnPrefix) }

    var openingBankText by remember(selectedFirmId, loadedSettings) { mutableStateOf(if (loadedSettings.openingBankBalance == 0.0) "" else loadedSettings.openingBankBalance.toString()) }
    var openingCashText by remember(selectedFirmId, loadedSettings) { mutableStateOf(if (loadedSettings.openingCashBalance == 0.0) "" else loadedSettings.openingCashBalance.toString()) }
    var openingDate by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.openingBalanceDate) }

    var bankAccountName by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.bankAccountName) }
    var bankName by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.bankName) }
    var bankAc by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.bankAccountNumber) }
    var bankAccountType by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.bankAccountType.ifBlank { "CURRENT" }) }
    var bankIfsc by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.bankIfsc) }
    var upiId by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.upiId) }
    var terms by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.terms) }
    var declaration by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.declaration) }
    var signatureLabel by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.signatureLabel.ifBlank { "AUTHORIZED SIGNATORY" }) }

    var showBankDetails by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.showBankDetails) }
    var showAmountWords by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.showAmountWords) }
    var showTaxInWords by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.showTaxInWords) }
    var showDueDate by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.showDueDate) }
    var showItemUnit by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.showItemUnit) }
    var showNotes by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.showNotes) }
    var showTerms by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.showTerms) }
    var showDeclaration by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.showDeclaration) }
    var showCustomerSeal by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.showCustomerSeal) }
    var showSystemNote by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.showSystemGeneratedNote) }
    var showRoundOff by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.showRoundOff) }
    var showHsnSummary by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.showHsnSummary) }
    var showUpi by remember(selectedFirmId, loadedSettings) { mutableStateOf(loadedSettings.showUpi) }

    var firmMenu by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var pendingFreeGstPlan by remember { mutableStateOf<FreeGstImportPlan?>(null) }
    var importError by remember { mutableStateOf<String?>(null) }
    var isImportingFreeGst by remember { mutableStateOf(false) }

    val draftPreviewNumber = remember(loadedSettings, invPrefix, brandPrefix, separator, showFinYear, padDigitsText, startNumberText, fyNow) {
        val draft = loadedSettings.copy(
            invoicePrefix = invPrefix.trim().ifBlank { "INV" },
            brandPrefix = brandPrefix.trim(),
            separator = if (separator == "-") "-" else "/",
            showFinYear = showFinYear,
            padDigits = (padDigitsText.toIntOrNull() ?: 4).coerceIn(1, 6),
            startNumber = (startNumberText.toIntOrNull() ?: 1).coerceAtLeast(1)
        )
        GstTaxEngine.peekNextDocNumber(draft, GstDocType.TAX_INVOICE, fyNow)
    }

    val freeGstPicker = rememberLauncherForActivityResult(contract = ActivityResultContracts.OpenDocument()) { uri: Uri? ->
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
                            .onSuccess { pendingFreeGstPlan = it }
                            .onFailure { importError = it.message ?: "Failed to parse Free-GST-Billing backup." }
                    } else {
                        onImportBackup(text)
                    }
                }.onFailure { importError = it.message ?: "Unable to open selected JSON file." }
            }
        }
    }

    val shardUsagePct = (snapshot.maxShardBytes.toFloat() / GstBillingRepository.MAX_SHARD_BYTES.toFloat()).coerceIn(0f, 1f)

    LazyColumn(
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Active Firm selector + Business Type
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedTextField(
                                value = selectedFirm?.companyName ?: "Select Firm",
                                onValueChange = {}, readOnly = true, enabled = false,
                                label = { Text("Active Firm") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Box(modifier = Modifier.matchParentSize().clickable { firmMenu = true })
                            DropdownMenu(expanded = firmMenu, onDismissRequest = { firmMenu = false }) {
                                firms.forEach { f ->
                                    DropdownMenuItem(text = { Text(f.companyName) }, onClick = { selectedFirmId = f.id; firmMenu = false })
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = onAddFirmClick,
                            modifier = Modifier.height(54.dp).testTag("gst_settings_add_firm_btn")
                        ) {
                            Text("+ Firm", maxLines = 1)
                        }
                    }
                    Text("Firm Business Type", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        GstFirmBusinessType.entries.forEach { t ->
                            FilterChip(
                                selected = businessType == t,
                                onClick = { businessType = t },
                                label = { Text(if (t == GstFirmBusinessType.SERVICE_PROVIDER) "Service Provider" else "Trader / Stock") },
                                modifier = Modifier.weight(1f).testTag("gst_business_type_${t.name.lowercase()}")
                            )
                        }
                    }
                    Text(
                        if (businessType == GstFirmBusinessType.SERVICE_PROVIDER) {
                            "Clean workspace: hides inventory, POs, debit notes & stock clutter. Tax Invoice, Bill of Supply, Quotation & Delivery Challan stay available."
                        } else {
                            "Full material supply suite: unlocks stock tracking, secondary units, free qty, barcode lookup, Purchase Orders, Purchases, Debit Notes & low-stock alerts."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Invoice Design Studio: 6 Layouts × 8 Color Themes
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Invoice Design Studio (6 Layouts × 8 Themes)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GstInvoiceLayout.entries.forEach { layout ->
                            FilterChip(
                                selected = pdfTemplate == layout.id,
                                onClick = { pdfTemplate = layout.id },
                                label = { Text(layout.label) },
                                modifier = Modifier.testTag("gst_layout_${layout.id}")
                            )
                        }
                    }
                    Text("Color Theme", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GstInvoiceThemes.ALL.forEach { palette ->
                            val swatchColor = Color(android.graphics.Color.parseColor(palette.primaryHex))
                            val selected = invoiceTheme == palette.id
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { invoiceTheme = palette.id }
                                    .testTag("gst_theme_${palette.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(if (selected) 36.dp else 30.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(Icons.Rounded.Check, contentDescription = palette.label, tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Invoice Numbering Studio
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Document Numbering", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                            Text(draftPreviewNumber, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono), fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = invPrefix, onValueChange = { invPrefix = it.uppercase() }, label = { Text("INV") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = brandPrefix, onValueChange = { brandPrefix = it.uppercase() }, label = { Text("Brand (Opt)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = startNumberText, onValueChange = { startNumberText = it.filter(Char::isDigit) }, label = { Text("Start #") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(0.85f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(selected = separator != "-", onClick = { separator = "/" }, label = { Text("/") })
                        FilterChip(selected = separator == "-", onClick = { separator = "-" }, label = { Text("-") })
                        FilterChip(selected = showFinYear, onClick = { showFinYear = !showFinYear }, label = { Text("FY $fyNow") })
                        OutlinedTextField(value = padDigitsText, onValueChange = { padDigitsText = it.filter(Char::isDigit).take(1) }, label = { Text("Digits") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = qtPrefix, onValueChange = { qtPrefix = it.uppercase() }, label = { Text("QT") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = soPrefix, onValueChange = { soPrefix = it.uppercase() }, label = { Text("SO") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = proformaPrefix, onValueChange = { proformaPrefix = it.uppercase() }, label = { Text("EST") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = bosPrefix, onValueChange = { bosPrefix = it.uppercase() }, label = { Text("BOS") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = cnPrefix, onValueChange = { cnPrefix = it.uppercase() }, label = { Text("CN") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = dcPrefix, onValueChange = { dcPrefix = it.uppercase() }, label = { Text("DC") }, singleLine = true, modifier = Modifier.weight(1f))
                        if (businessType == GstFirmBusinessType.TRADER) {
                            OutlinedTextField(value = poPrefix, onValueChange = { poPrefix = it.uppercase() }, label = { Text("PO") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = dnPrefix, onValueChange = { dnPrefix = it.uppercase() }, label = { Text("DN") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("dd-mon-yyyy" to "14-Dec-2026", "dd/mm/yyyy" to "14/12/2026", "yyyy-mm-dd" to "2026-12-14").forEach { (id, lbl) ->
                            FilterChip(selected = dateFormat == id, onClick = { dateFormat = id }, label = { Text(lbl) })
                        }
                    }
                }
            }
        }

        // Opening Balances & Defaults
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Opening Balances & Defaults", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = openingBankText, onValueChange = { openingBankText = it }, label = { Text("Opening Bank ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = openingCashText, onValueChange = { openingCashText = it }, label = { Text("Opening Cash ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = openingDate, onValueChange = { openingDate = it }, label = { Text("As-Of Date") }, singleLine = true, modifier = Modifier.weight(1f))
                        if (businessType == GstFirmBusinessType.TRADER) {
                            OutlinedTextField(value = lowStockText, onValueChange = { lowStockText = it }, label = { Text("Low Stock Qty") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("nearest" to "Nearest ₹1", "up" to "Round Up", "down" to "Round Down").forEach { (id, lbl) ->
                            FilterChip(selected = roundOffMode == id, onClick = { roundOffMode = id }, label = { Text(lbl) })
                        }
                    }
                }
            }
        }

        // Bank Details, Print Toggles, Terms & Declaration
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Bank, UPI & PDF Print Options", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = bankAccountName, onValueChange = { bankAccountName = it }, label = { Text("A/C Name (defaults to Firm Name)") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("gst_bank_ac_name_input"))
                    OutlinedTextField(value = bankName, onValueChange = { bankName = it }, label = { Text("Bank Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = bankAc, onValueChange = { bankAc = it }, label = { Text("Account Number") }, singleLine = true, modifier = Modifier.weight(1.2f))
                        OutlinedTextField(value = bankIfsc, onValueChange = { bankIfsc = it.uppercase() }, label = { Text("IFSC") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf("CURRENT", "SAVINGS").forEach { kind ->
                            FilterChip(
                                selected = bankAccountType == kind,
                                onClick = { bankAccountType = kind },
                                label = { Text(kind) },
                                modifier = Modifier.testTag("gst_bank_type_${kind.lowercase()}")
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = upiId, onValueChange = { upiId = it }, label = { Text("UPI ID") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = signatureLabel, onValueChange = { signatureLabel = it }, label = { Text("Signature Label") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = showBankDetails, onClick = { showBankDetails = !showBankDetails }, label = { Text("Bank") })
                        FilterChip(selected = showAmountWords, onClick = { showAmountWords = !showAmountWords }, label = { Text("Words") })
                        FilterChip(selected = showTaxInWords, onClick = { showTaxInWords = !showTaxInWords }, label = { Text("Tax Words") })
                        FilterChip(selected = showDueDate, onClick = { showDueDate = !showDueDate }, label = { Text("Due Date") })
                        FilterChip(selected = showItemUnit, onClick = { showItemUnit = !showItemUnit }, label = { Text("Unit") })
                        FilterChip(selected = showNotes, onClick = { showNotes = !showNotes }, label = { Text("Notes") })
                        FilterChip(selected = showTerms, onClick = { showTerms = !showTerms }, label = { Text("Terms") })
                        FilterChip(selected = showDeclaration, onClick = { showDeclaration = !showDeclaration }, label = { Text("Declaration") })
                        FilterChip(selected = showCustomerSeal, onClick = { showCustomerSeal = !showCustomerSeal }, label = { Text("Seal") })
                        FilterChip(selected = showSystemNote, onClick = { showSystemNote = !showSystemNote }, label = { Text("Auto-Gen Note") })
                        FilterChip(selected = showRoundOff, onClick = { showRoundOff = !showRoundOff }, label = { Text("Round Off") })
                        FilterChip(selected = showHsnSummary, onClick = { showHsnSummary = !showHsnSummary }, label = { Text("HSN Table") })
                        FilterChip(selected = showUpi, onClick = { showUpi = !showUpi }, label = { Text("UPI") })
                    }
                    OutlinedTextField(value = terms, onValueChange = { terms = it }, label = { Text("Default Terms & Conditions") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    if (showDeclaration) {
                        OutlinedTextField(value = declaration, onValueChange = { declaration = it }, label = { Text("Declaration") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    }
                    Button(
                        onClick = {
                            onSaveFirmSettings(
                                selectedFirmId,
                                loadedSettings.copy(
                                    businessType = businessType,
                                    pdfTemplate = pdfTemplate,
                                    invoiceTheme = invoiceTheme,
                                    roundOffMode = roundOffMode,
                                    lowStockThreshold = (lowStockText.toDoubleOrNull() ?: 5.0).coerceAtLeast(0.0),
                                    invoicePrefix = invPrefix.trim().ifBlank { "INV" },
                                    brandPrefix = brandPrefix.trim(),
                                    separator = if (separator == "-") "-" else "/",
                                    showFinYear = showFinYear,
                                    padDigits = (padDigitsText.toIntOrNull() ?: 4).coerceIn(1, 6),
                                    startNumber = (startNumberText.toIntOrNull() ?: 1).coerceAtLeast(1),
                                    dateFormat = dateFormat,
                                    quotationPrefix = qtPrefix.trim().ifBlank { "QT" },
                                    soPrefix = soPrefix.trim().ifBlank { "SO" },
                                    proformaPrefix = proformaPrefix.trim().ifBlank { "EST" },
                                    bosPrefix = bosPrefix.trim().ifBlank { "BOS" },
                                    creditNotePrefix = cnPrefix.trim().ifBlank { "CN" },
                                    challanPrefix = dcPrefix.trim().ifBlank { "DC" },
                                    poPrefix = poPrefix.trim().ifBlank { "PO" },
                                    dnPrefix = dnPrefix.trim().ifBlank { "DN" },
                                    openingBankBalance = GstTaxEngine.round2(openingBankText.toDoubleOrNull() ?: 0.0),
                                    openingCashBalance = GstTaxEngine.round2(openingCashText.toDoubleOrNull() ?: 0.0),
                                    openingBalanceDate = openingDate.trim(),
                                    bankAccountName = bankAccountName.trim(),
                                    bankName = bankName.trim(),
                                    bankAccountNumber = bankAc.trim(),
                                    bankAccountType = bankAccountType.ifBlank { "CURRENT" },
                                    bankIfsc = bankIfsc.trim().uppercase(),
                                    upiId = upiId.trim(),
                                    signatureLabel = signatureLabel.trim().ifBlank { "AUTHORIZED SIGNATORY" },
                                    showBankDetails = showBankDetails,
                                    showAmountWords = showAmountWords,
                                    showTaxInWords = showTaxInWords,
                                    showDueDate = showDueDate,
                                    showItemUnit = showItemUnit,
                                    showNotes = showNotes,
                                    showTerms = showTerms,
                                    showDeclaration = showDeclaration,
                                    showCustomerSeal = showCustomerSeal,
                                    showSystemGeneratedNote = showSystemNote,
                                    showRoundOff = showRoundOff,
                                    showHsnSummary = showHsnSummary,
                                    showUpi = showUpi,
                                    terms = terms.trim(),
                                    declaration = declaration.trim()
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("gst_save_settings_btn")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Save Settings")
                    }
                }
            }
        }

        // Books CSV Export
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(modifier = Modifier.padding(14.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = monthKey, onValueChange = { if (it.length <= 7) monthKey = it }, label = { Text("Books Month (YYYY-MM)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { onExportCsv(monthKey, selectedFirmId) }, modifier = Modifier.testTag("gst_export_csv_btn")) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("CSV")
                    }
                }
            }
        }

        // v5.5 Future-Proof Tax Rules, GST 2.0 Slabs & 1-Click CA Pack
        item {
            val gstrItc = remember(snapshot.documents, snapshot.purchases, selectedFirmId, monthKey) {
                val fDocs = snapshot.documents.filter { selectedFirmId.isBlank() || it.firmId == selectedFirmId }
                val fPurchases = snapshot.purchases.filter { selectedFirmId.isBlank() || it.firmId == selectedFirmId }
                com.example.util.CrewBookRuleEngine.computeGstrSummaryAndItc(fDocs, fPurchases, monthKey)
            }
            GstTaxSlabsAndCaPackCard(
                firmName = selectedFirm?.companyName ?: "All Firms",
                monthKey = monthKey,
                settings = loadedSettings,
                gstrItc = gstrItc,
                onSaveRuleSettings = { updated ->
                    if (selectedFirmId.isNotBlank()) onSaveFirmSettings(selectedFirmId, updated)
                },
                onExportCaPackCsv = {
                    val fDocs = snapshot.documents.filter { selectedFirmId.isBlank() || it.firmId == selectedFirmId }
                    val fPurchases = snapshot.purchases.filter { selectedFirmId.isBlank() || it.firmId == selectedFirmId }
                    val csv = com.example.util.CrewBookRuleEngine.buildCaPackCsv(
                        firmName = selectedFirm?.companyName ?: "All Firms",
                        monthKey = monthKey,
                        salesDocs = fDocs,
                        purchaseBills = fPurchases,
                        slips = emptyList()
                    )
                    val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/csv"
                        putExtra(android.content.Intent.EXTRA_SUBJECT, "CrewBook CA Pack — ${selectedFirm?.companyName ?: "Group"} ($monthKey)")
                        putExtra(android.content.Intent.EXTRA_TEXT, csv)
                    }
                    context.startActivity(android.content.Intent.createChooser(sendIntent, "Share CA Pack CSV"))
                }
            )
        }

        // Free-GST-Billing Importer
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
                        "Non-destructive import for freegstbill-backup-*.json. Preserves bill numbering, Work Details, descriptions, terms, opening balances, parties, items & receipts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    importError?.let { msg -> Text(msg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error) }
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
                        color = if (shardUsagePct > 0.75f) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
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
                    Text("Target firm: ${plan.targetFirmName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("• Parties to add: ${plan.partiesAdded}", style = MaterialTheme.typography.bodySmall)
                            Text("• Items / services to add: ${plan.itemsAdded}", style = MaterialTheme.typography.bodySmall)
                            Text("• New bills to add: ${plan.docsAdded}", style = MaterialTheme.typography.bodySmall)
                            if (plan.docsUpdated > 0) Text("• Existing bills enriched: ${plan.docsUpdated}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                            Text("• Receipts to add: ${plan.paymentsAdded}", style = MaterialTheme.typography.bodySmall)
                            Text("• Duplicates skipped: ${plan.duplicatesSkipped}", style = MaterialTheme.typography.bodySmall)
                            if (plan.nextInvoiceNumber.isNotBlank()) Text("• Next invoice: ${plan.nextInvoiceNumber}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(enabled = !isImportingFreeGst, onClick = { pendingFreeGstPlan = null }, modifier = Modifier.weight(1f)) { Text("Cancel") }
                        Button(
                            enabled = !isImportingFreeGst,
                            onClick = {
                                isImportingFreeGst = true
                                onCommitFreeGstImport(plan) { isImportingFreeGst = false; pendingFreeGstPlan = null }
                            },
                            modifier = Modifier.weight(1.3f).testTag("confirm_freegst_import_btn")
                        ) { Text(if (isImportingFreeGst) "Importing..." else "Import") }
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
                    Text("Restore Backup JSON", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = jsonInput, onValueChange = { jsonInput = it }, label = { Text("Paste exported JSON") }, modifier = Modifier.fillMaxWidth().height(160.dp))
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
