package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultSites
import com.example.data.model.GstDocStatus
import com.example.data.model.GstDocType
import com.example.data.model.GstDocument
import com.example.data.model.GstItem
import com.example.data.model.GstItemType
import com.example.data.model.GstLineItem
import com.example.data.model.GstParty
import com.example.data.model.GstSettings
import com.example.data.model.IndianStates
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySheetType
import com.example.data.model.SalarySlip
import com.example.ui.theme.JetBrainsMono
import com.example.util.GstTaxEngine

@Composable
fun GstDocEditorDialog(
    initialDoc: GstDocument,
    firms: List<BusinessProfile>,
    parties: List<GstParty>,
    items: List<GstItem>,
    settings: GstSettings,
    salarySlips: List<SalarySlip>,
    currentMonthKey: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (GstDocument, BusinessProfile?) -> Unit
) {
    var docType by remember { mutableStateOf(initialDoc.docType) }
    var docNumber by remember { mutableStateOf(initialDoc.docNumber) }
    var firmId by remember { mutableStateOf(initialDoc.firmId.ifBlank { firms.firstOrNull()?.id.orEmpty() }) }
    val selectedFirm = firms.firstOrNull { it.id == firmId } ?: firms.firstOrNull()
    val firmSettings = settings.forFirm(firmId, selectedFirm?.gstNumber.orEmpty())

    var siteLocation by remember { mutableStateOf(initialDoc.siteLocation) }
    var partyId by remember { mutableStateOf(initialDoc.partyId) }
    var partyName by remember { mutableStateOf(initialDoc.partyName) }
    var partyGstin by remember { mutableStateOf(initialDoc.partyGstin) }
    var partyPhone by remember { mutableStateOf(initialDoc.partyPhone) }
    var partyAddress by remember { mutableStateOf(initialDoc.partyAddress) }
    var posCode by remember { mutableStateOf(initialDoc.placeOfSupplyCode.ifBlank { firmSettings.stateCode }) }
    var issueDate by remember { mutableStateOf(initialDoc.issueDate.ifBlank { PayrollFormatters.todayIso() }) }
    var dueDate by remember { mutableStateOf(initialDoc.dueDate.ifBlank { issueDate }) }
    var poNumber by remember { mutableStateOf(initialDoc.poNumber) }
    var vehicleNumber by remember { mutableStateOf(initialDoc.vehicleNumber) }
    var transportMode by remember { mutableStateOf(initialDoc.transportMode) }
    var dispatchFrom by remember { mutableStateOf(initialDoc.dispatchFrom) }
    var isTaxInclusive by remember { mutableStateOf(initialDoc.isTaxInclusive) }
    var serviceChargePctText by remember { mutableStateOf("10") }
    var notes by remember { mutableStateOf(initialDoc.notes) }
    var isDraft by remember { mutableStateOf(initialDoc.status == GstDocStatus.DRAFT) }
    val gstinCheck = remember(partyGstin) { GstTaxEngine.validateGstin(partyGstin) }

    val lines = remember {
        mutableStateListOf<GstLineItem>().apply {
            if (initialDoc.lines.isNotEmpty()) addAll(initialDoc.lines)
            else add(GstLineItem(name = "", itemType = GstItemType.SERVICE, hsnSac = "998519", quantity = 1.0, unit = "Month", rate = 0.0, gstRate = 18.0))
        }
    }

    var firmMenu by remember { mutableStateOf(false) }
    var partyMenu by remember { mutableStateOf(false) }
    var posMenu by remember { mutableStateOf(false) }
    var itemPickerMenu by remember { mutableStateOf(false) }

    val previewDoc = remember(
        docType, docNumber, firmId, selectedFirm, firmSettings, siteLocation,
        partyId, partyName, partyGstin, partyPhone, partyAddress, posCode,
        issueDate, dueDate, poNumber, vehicleNumber, transportMode, dispatchFrom,
        isTaxInclusive, notes, isDraft, lines.toList()
    ) {
        GstTaxEngine.computeDocumentTotals(
            initialDoc.copy(
                docType = docType,
                docNumber = docNumber,
                firmId = firmId,
                firmName = selectedFirm?.companyName.orEmpty(),
                firmGstin = selectedFirm?.gstNumber.orEmpty(),
                firmStateCode = GstTaxEngine.inferStateCodeFromGstin(selectedFirm?.gstNumber.orEmpty(), firmSettings.stateCode),
                siteLocation = siteLocation,
                partyId = partyId,
                partyName = partyName.trim(),
                partyGstin = partyGstin.trim().uppercase(),
                partyPhone = partyPhone.trim(),
                partyAddress = partyAddress.trim(),
                placeOfSupplyCode = posCode,
                issueDate = issueDate,
                dueDate = dueDate,
                poNumber = poNumber.trim(),
                vehicleNumber = vehicleNumber.trim().uppercase(),
                transportMode = transportMode.trim(),
                dispatchFrom = dispatchFrom.trim(),
                isTaxInclusive = isTaxInclusive,
                notes = notes.trim(),
                status = if (isDraft) GstDocStatus.DRAFT else if (initialDoc.status == GstDocStatus.DRAFT) GstDocStatus.SENT else initialDoc.status,
                lines = lines.filter { it.name.isNotBlank() || it.rate > 0.0 }
            )
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .heightIn(max = 760.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (initialDoc.id.isBlank()) "New ${docType.label}" else "Edit ${docType.shortLabel}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (previewDoc.isInterState) "Inter-State · IGST auto-applied" else if (docType.appliesGst) "Intra-State · CGST + SGST auto-applied" else "Zero-tax commercial document",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close editor")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Doc Type selector
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GstDocType.entries.forEach { t ->
                            FilterChip(
                                selected = docType == t,
                                onClick = { docType = t },
                                label = { Text(t.shortLabel, maxLines = 1) }
                            )
                        }
                    }

                    // Firm Picker
                    Box {
                        OutlinedTextField(
                            value = selectedFirm?.companyName ?: "Select Firm",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Billing Firm (Seller)") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { firmMenu = true },
                            enabled = false
                        )
                        Box(modifier = Modifier.matchParentSize().clickable { firmMenu = true })
                        DropdownMenu(expanded = firmMenu, onDismissRequest = { firmMenu = false }) {
                            firms.forEach { f ->
                                DropdownMenuItem(
                                    text = { Text(f.companyName) },
                                    onClick = {
                                        firmId = f.id
                                        firmMenu = false
                                    }
                                )
                            }
                        }
                    }

                    // Party selector + custom entry
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = partyName,
                            onValueChange = { partyName = it },
                            label = { Text("Party / Client Name *") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("gst_editor_party_name")
                        )
                        Box {
                            OutlinedButton(
                                onClick = { partyMenu = true },
                                modifier = Modifier.height(54.dp)
                            ) { Text("Pick") }
                            DropdownMenu(expanded = partyMenu, onDismissRequest = { partyMenu = false }) {
                                if (parties.isEmpty()) {
                                    DropdownMenuItem(text = { Text("No saved parties yet") }, onClick = { partyMenu = false })
                                } else {
                                    parties.forEach { p ->
                                        DropdownMenuItem(
                                            text = { Text("${p.name} (${p.type.label})") },
                                            onClick = {
                                                partyId = p.id
                                                partyName = p.name
                                                partyGstin = p.gstin
                                                partyPhone = p.phone
                                                partyAddress = p.address
                                                posCode = GstTaxEngine.inferStateCodeFromGstin(p.gstin, p.stateCode)
                                                partyMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = partyGstin,
                            onValueChange = {
                                val up = it.uppercase().take(15)
                                partyGstin = up
                                if (up.length >= 2 && up.take(2).all { ch -> ch.isDigit() }) {
                                    posCode = up.take(2)
                                }
                            },
                            label = { Text("Buyer GSTIN") },
                            isError = !gstinCheck.valid,
                            supportingText = if (gstinCheck.message.isNotBlank()) {
                                {
                                    Text(
                                        gstinCheck.message,
                                        color = if (gstinCheck.valid) Color(0xFF059669) else MaterialTheme.colorScheme.error
                                    )
                                }
                            } else null,
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedTextField(
                                value = IndianStates.labelForCode(posCode),
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Place of Supply") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                enabled = false
                            )
                            Box(modifier = Modifier.matchParentSize().clickable { posMenu = true })
                            DropdownMenu(expanded = posMenu, onDismissRequest = { posMenu = false }) {
                                IndianStates.ALL.forEach { s ->
                                    DropdownMenuItem(
                                        text = { Text("${s.code} - ${s.name}") },
                                        onClick = { posCode = s.code; posMenu = false }
                                    )
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = issueDate,
                            onValueChange = { issueDate = it },
                            label = { Text("Issue Date") },
                            placeholder = { Text("YYYY-MM-DD") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dueDate,
                            onValueChange = { dueDate = it },
                            label = { Text("Due Date") },
                            placeholder = { Text("YYYY-MM-DD") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = siteLocation,
                            onValueChange = { siteLocation = it },
                            label = { Text("Site (Optional)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = poNumber,
                            onValueChange = { poNumber = it },
                            label = { Text("PO / Ref No.") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = vehicleNumber,
                            onValueChange = { vehicleNumber = it.uppercase() },
                            label = { Text("Vehicle No.") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = transportMode,
                            onValueChange = { transportMode = it },
                            label = { Text("Transport") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dispatchFrom,
                            onValueChange = { dispatchFrom = it },
                            label = { Text("Dispatch From") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // One-Tap CrewBook Salary Sheet Bridge (configurable service charge %)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = serviceChargePctText,
                            onValueChange = { serviceChargePctText = it },
                            label = { Text("Fee %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(0.32f)
                        )
                        OutlinedButton(
                            onClick = {
                                val matchingSlips = salarySlips.filter {
                                    it.firmId == firmId &&
                                        it.monthYear == currentMonthKey &&
                                        it.sheetType == SalarySheetType.ACTUAL.name &&
                                        (siteLocation.isBlank() || it.siteLocation.equals(siteLocation, ignoreCase = true))
                                }
                                val totalGross = matchingSlips.sumOf { it.grossEarnings }
                                val feePct = (serviceChargePctText.toDoubleOrNull() ?: 10.0).coerceIn(0.0, 100.0)
                                val prefill = GstTaxEngine.buildPrefillLinesFromPayroll(
                                    monthLabel = PayrollFormatters.monthLabelFromKey(currentMonthKey),
                                    siteLabel = siteLocation.ifBlank { DefaultSites.ALL_SITES },
                                    workerCount = matchingSlips.size,
                                    grossWageValue = totalGross,
                                    serviceChargePct = feePct,
                                    gstRate = 18.0
                                )
                                if (prefill.isNotEmpty()) {
                                    lines.clear()
                                    lines.addAll(prefill)
                                }
                            },
                            modifier = Modifier.weight(0.68f).height(54.dp).testTag("gst_prefill_salary_btn")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Pre-fill ${PayrollFormatters.monthLabelFromKey(currentMonthKey)}", maxLines = 1)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = isTaxInclusive,
                            onClick = { isTaxInclusive = !isTaxInclusive },
                            enabled = docType.appliesGst,
                            label = { Text("Rates include GST") },
                            modifier = Modifier.testTag("gst_inclusive_toggle")
                        )
                    }

                    // Line Items Header + Item Catalog Picker
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Line Items (${lines.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box {
                                TextButton(onClick = { itemPickerMenu = true }) { Text("+ Catalog") }
                                DropdownMenu(expanded = itemPickerMenu, onDismissRequest = { itemPickerMenu = false }) {
                                    if (items.isEmpty()) {
                                        DropdownMenuItem(text = { Text("No catalog items yet") }, onClick = { itemPickerMenu = false })
                                    } else {
                                        items.forEach { itm ->
                                            DropdownMenuItem(
                                                text = { Text("${itm.name} · ${PayrollFormatters.formatInr(itm.salePrice)}") },
                                                onClick = {
                                                    lines.add(
                                                        GstLineItem(
                                                            itemId = itm.id,
                                                            name = itm.name,
                                                            itemType = itm.type,
                                                            hsnSac = itm.hsnSac,
                                                            quantity = 1.0,
                                                            unit = itm.unit,
                                                            rate = itm.salePrice,
                                                            gstRate = itm.gstRate
                                                        )
                                                    )
                                                    itemPickerMenu = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                            TextButton(
                                onClick = {
                                    lines.add(
                                        GstLineItem(
                                            name = "",
                                            itemType = GstItemType.SERVICE,
                                            hsnSac = "998519",
                                            quantity = 1.0,
                                            unit = "Nos",
                                            rate = 0.0,
                                            gstRate = 18.0
                                        )
                                    )
                                }
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("Line")
                            }
                        }
                    }

                    lines.forEachIndexed { idx, line ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = line.name,
                                        onValueChange = { lines[idx] = line.copy(name = it) },
                                        label = { Text("Item / Description #${idx + 1}") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (lines.size > 1) {
                                        IconButton(onClick = { lines.removeAt(idx) }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Remove line item", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = line.hsnSac,
                                        onValueChange = { lines[idx] = line.copy(hsnSac = it) },
                                        label = { Text("HSN/SAC") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = if (line.quantity == 0.0) "" else line.quantity.toString().removeSuffix(".0"),
                                        onValueChange = { lines[idx] = line.copy(quantity = it.toDoubleOrNull() ?: 0.0) },
                                        label = { Text("Qty") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(0.75f)
                                    )
                                    OutlinedTextField(
                                        value = if (line.rate == 0.0) "" else line.rate.toString().removeSuffix(".0"),
                                        onValueChange = { lines[idx] = line.copy(rate = it.toDoubleOrNull() ?: 0.0) },
                                        label = { Text("Rate ₹") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = line.gstRate.toString().removeSuffix(".0"),
                                        onValueChange = { lines[idx] = line.copy(gstRate = (it.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 28.0)) },
                                        label = { Text("GST%") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        enabled = docType.appliesGst,
                                        modifier = Modifier.weight(0.75f)
                                    )
                                }
                            }
                        }
                    }

                    // Draft toggle & notes
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = isDraft,
                            onClick = { isDraft = !isDraft },
                            label = { Text("Save as Draft (no stock deduct)") }
                        )
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Remarks / Delivery Note") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Live Totals Card
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF059669).copy(alpha = 0.09f),
                        border = BorderStroke(1.dp, Color(0xFF059669).copy(alpha = 0.30f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            TotalLine("Taxable Value", previewDoc.taxableTotal)
                            if (docType.appliesGst) {
                                if (previewDoc.isInterState) {
                                    TotalLine("IGST", previewDoc.igstTotal)
                                } else {
                                    TotalLine("CGST", previewDoc.cgstTotal)
                                    TotalLine("SGST", previewDoc.sgstTotal)
                                }
                            }
                            if (kotlin.math.abs(previewDoc.roundOff) > 0.001) {
                                TotalLine("Round Off", previewDoc.roundOff)
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Grand Total", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    PayrollFormatters.formatInr(previewDoc.grandTotal),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                previewDoc.amountInWords,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Cancel") }
                    Button(
                        onClick = { onSave(previewDoc, selectedFirm) },
                        enabled = !isBusy && gstinCheck.valid && previewDoc.partyName.isNotBlank() && previewDoc.lines.isNotEmpty(),
                        modifier = Modifier.weight(1.4f).testTag("gst_save_doc_btn")
                    ) { Text(if (isBusy) "Saving..." else "Save Document") }
                }
            }
        }
    }
}

@Composable
private fun TotalLine(label: String, value: Double) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            PayrollFormatters.formatInr(value),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
            fontWeight = FontWeight.Medium
        )
    }
}
