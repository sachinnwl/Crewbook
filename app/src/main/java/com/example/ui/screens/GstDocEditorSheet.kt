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
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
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
import com.example.data.model.GstPaymentMode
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
    onSave: (GstDocument, BusinessProfile?) -> Unit,
    onSaveAndShare: (GstDocument, BusinessProfile?) -> Unit = onSave
) {
    var docType by remember { mutableStateOf(initialDoc.docType) }
    var firmId by remember { mutableStateOf(initialDoc.firmId.ifBlank { firms.firstOrNull()?.id.orEmpty() }) }
    val selectedFirm = firms.firstOrNull { it.id == firmId } ?: firms.firstOrNull()
    val firmSettings = settings.forFirm(firmId, selectedFirm?.gstNumber.orEmpty())
    val isTrader = firmSettings.isTrader

    var issueDate by remember { mutableStateOf(initialDoc.issueDate.ifBlank { PayrollFormatters.todayIso() }) }
    var dueDate by remember { mutableStateOf(initialDoc.dueDate.ifBlank { issueDate }) }
    val initAutoNumber = remember {
        initialDoc.docNumber.ifBlank {
            GstTaxEngine.peekNextDocNumber(firmSettings, initialDoc.docType, GstTaxEngine.financialYearKey(issueDate))
        }
    }
    var docNumber by remember { mutableStateOf(initAutoNumber) }
    var docNumberTouched by remember { mutableStateOf(initialDoc.docNumber.isNotBlank()) }

    var workDetails by remember { mutableStateOf(initialDoc.workDetails) }
    var siteLocation by remember { mutableStateOf(initialDoc.siteLocation) }
    var partyId by remember { mutableStateOf(initialDoc.partyId) }
    var partyName by remember { mutableStateOf(initialDoc.partyName) }
    var partyGstin by remember { mutableStateOf(initialDoc.partyGstin) }
    var partyPhone by remember { mutableStateOf(initialDoc.partyPhone) }
    var partyEmail by remember { mutableStateOf(initialDoc.partyEmail) }
    var partyAddress by remember { mutableStateOf(initialDoc.partyAddress) }
    var shippingAddress by remember { mutableStateOf(initialDoc.shippingAddress) }
    var posCode by remember { mutableStateOf(initialDoc.placeOfSupplyCode.ifBlank { firmSettings.stateCode }) }
    var poNumber by remember { mutableStateOf(initialDoc.poNumber) }
    var buyerOrderDate by remember { mutableStateOf(initialDoc.buyerOrderDate) }
    var deliveryNote by remember { mutableStateOf(initialDoc.deliveryNote) }
    var dispatchedThrough by remember { mutableStateOf(initialDoc.dispatchedThrough) }
    var vehicleNumber by remember { mutableStateOf(initialDoc.vehicleNumber) }
    var destination by remember { mutableStateOf(initialDoc.destination) }
    var servicePeriodFrom by remember { mutableStateOf(initialDoc.servicePeriodFrom) }
    var servicePeriodTo by remember { mutableStateOf(initialDoc.servicePeriodTo) }
    var paymentTerms by remember { mutableStateOf(initialDoc.paymentTerms) }
    var deliveryTerms by remember { mutableStateOf(initialDoc.deliveryTerms) }
    var copyLabel by remember { mutableStateOf(initialDoc.copyLabel.ifBlank { "ORIGINAL FOR RECIPIENT" }) }
    var isTaxInclusive by remember { mutableStateOf(initialDoc.isTaxInclusive) }

    var billDiscType by remember { mutableStateOf(initialDoc.billDiscountType.ifBlank { "fixed" }) }
    var billDiscValText by remember { mutableStateOf(if (initialDoc.billDiscountValue > 0.0) initialDoc.billDiscountValue.toString().removeSuffix(".0") else "") }
    var billDiscBeforeGst by remember { mutableStateOf(initialDoc.billDiscountBeforeGst) }
    var roundOffMode by remember { mutableStateOf(initialDoc.roundOffMode.ifBlank { firmSettings.roundOffMode }) }
    var receivedNowText by remember { mutableStateOf(if (initialDoc.receivedNowAmount > 0.0) initialDoc.receivedNowAmount.toString().removeSuffix(".0") else "") }
    var receivedNowMode by remember { mutableStateOf(initialDoc.receivedNowMode.ifBlank { GstPaymentMode.UPI.name }) }

    var barcodeQuery by remember { mutableStateOf("") }
    var serviceChargePctText by remember { mutableStateOf("10") }
    var notes by remember { mutableStateOf(initialDoc.notes) }
    var customTerms by remember { mutableStateOf(initialDoc.customTerms) }
    var isDraft by remember { mutableStateOf(initialDoc.status == GstDocStatus.DRAFT) }

    var showExtras by remember {
        mutableStateOf(
            initialDoc.partyGstin.isNotBlank() || initialDoc.vehicleNumber.isNotBlank() ||
                initialDoc.billDiscountValue > 0.0 || initialDoc.lines.any { it.gstRate > 0.0 || it.hsnSac.isNotBlank() }
        )
    }

    val gstinCheck = remember(partyGstin) { GstTaxEngine.validateGstin(partyGstin) }

    val lines = remember {
        mutableStateListOf<GstLineItem>().apply {
            if (initialDoc.lines.isNotEmpty()) addAll(initialDoc.lines)
            else add(GstLineItem(name = "", itemType = if (isTrader) GstItemType.GOODS else GstItemType.SERVICE))
        }
    }

    var firmMenu by remember { mutableStateOf(false) }
    var partyMenu by remember { mutableStateOf(false) }
    var posMenu by remember { mutableStateOf(false) }
    var itemPickerMenu by remember { mutableStateOf(false) }

    val syncAutoNumber = { nextType: GstDocType, nextFirmId: String, nextDate: String ->
        if (initialDoc.id.isBlank() && !docNumberTouched) {
            val f = firms.firstOrNull { it.id == nextFirmId } ?: firms.firstOrNull()
            val fs = settings.forFirm(nextFirmId, f?.gstNumber.orEmpty())
            docNumber = GstTaxEngine.peekNextDocNumber(fs, nextType, GstTaxEngine.financialYearKey(nextDate))
        }
    }

    val previewDoc = remember(
        docType, docNumber, firmId, selectedFirm, firmSettings, workDetails, siteLocation,
        partyId, partyName, partyGstin, partyPhone, partyEmail, partyAddress, shippingAddress, posCode,
        issueDate, dueDate, poNumber, buyerOrderDate, deliveryNote, dispatchedThrough, vehicleNumber,
        destination, servicePeriodFrom, servicePeriodTo, paymentTerms, deliveryTerms, copyLabel,
        isTaxInclusive, billDiscType, billDiscValText, billDiscBeforeGst, roundOffMode,
        receivedNowText, receivedNowMode, notes, customTerms, isDraft, lines.toList()
    ) {
        GstTaxEngine.computeDocumentTotals(
            initialDoc.copy(
                docType = docType,
                docNumber = docNumber.trim(),
                firmId = firmId,
                firmName = selectedFirm?.companyName.orEmpty(),
                firmGstin = selectedFirm?.gstNumber.orEmpty(),
                firmStateCode = GstTaxEngine.inferStateCodeFromGstin(selectedFirm?.gstNumber.orEmpty(), firmSettings.stateCode),
                workDetails = workDetails.trim(),
                siteLocation = siteLocation.trim(),
                partyId = partyId,
                partyName = partyName.trim(),
                partyGstin = partyGstin.trim().uppercase(),
                partyPhone = partyPhone.trim(),
                partyEmail = partyEmail.trim(),
                partyAddress = partyAddress.trim(),
                shippingAddress = shippingAddress.trim(),
                placeOfSupplyCode = posCode,
                issueDate = issueDate,
                dueDate = dueDate,
                poNumber = poNumber.trim(),
                buyerOrderDate = buyerOrderDate.trim(),
                deliveryNote = deliveryNote.trim(),
                dispatchedThrough = dispatchedThrough.trim(),
                vehicleNumber = vehicleNumber.trim().uppercase(),
                destination = destination.trim(),
                servicePeriodFrom = servicePeriodFrom.trim(),
                servicePeriodTo = servicePeriodTo.trim(),
                paymentTerms = paymentTerms.trim(),
                deliveryTerms = deliveryTerms.trim(),
                copyLabel = copyLabel,
                isTaxInclusive = isTaxInclusive,
                billDiscountType = billDiscType,
                billDiscountValue = billDiscValText.toDoubleOrNull() ?: 0.0,
                billDiscountBeforeGst = billDiscBeforeGst,
                roundOffMode = roundOffMode,
                receivedNowAmount = receivedNowText.toDoubleOrNull() ?: 0.0,
                receivedNowMode = receivedNowMode,
                notes = notes.trim(),
                customTerms = customTerms.trim(),
                status = if (isDraft) GstDocStatus.DRAFT else if (initialDoc.status == GstDocStatus.DRAFT) GstDocStatus.SENT else initialDoc.status,
                lines = lines.filter { it.name.isNotBlank() || it.rate > 0.0 }
            )
        )
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.96f).heightIn(max = 790.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (initialDoc.id.isBlank()) "New ${docType.shortLabel}" else "Edit ${docType.shortLabel}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val taxLabel = when {
                            previewDoc.totalTax <= 0.001 -> "No GST applied"
                            previewDoc.isInterState -> "Inter-State · IGST"
                            previewDoc.isIntraUt -> "Intra-UT · CGST + UTGST"
                            else -> "Intra-State · CGST + SGST"
                        }
                        Text(
                            "${if (isTrader) "Trader Mode" else "Service Mode"} · $taxLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close editor") }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // All 7 document types selectable
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GstDocType.entries.forEach { t ->
                            FilterChip(
                                selected = docType == t,
                                onClick = { docType = t; syncAutoNumber(t, firmId, issueDate) },
                                label = { Text(t.shortLabel, maxLines = 1) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = docNumber,
                            onValueChange = { docNumber = it; docNumberTouched = true },
                            label = { Text("Doc / Bill No.") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                            modifier = Modifier.weight(1.05f).testTag("gst_editor_doc_number")
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedTextField(
                                value = selectedFirm?.companyName ?: "Select Firm",
                                onValueChange = {},
                                readOnly = true,
                                enabled = false,
                                label = { Text("Billing Firm") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Box(modifier = Modifier.matchParentSize().clickable { firmMenu = true })
                            DropdownMenu(expanded = firmMenu, onDismissRequest = { firmMenu = false }) {
                                firms.forEach { f ->
                                    DropdownMenuItem(text = { Text(f.companyName) }, onClick = {
                                        firmId = f.id; syncAutoNumber(docType, f.id, issueDate); firmMenu = false
                                    })
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = partyName,
                            onValueChange = { partyName = it },
                            label = { Text("Party / Client Name *") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("gst_editor_party_name")
                        )
                        Box {
                            OutlinedButton(onClick = { partyMenu = true }, modifier = Modifier.height(54.dp)) { Text("Pick") }
                            DropdownMenu(expanded = partyMenu, onDismissRequest = { partyMenu = false }) {
                                if (parties.isEmpty()) {
                                    DropdownMenuItem(text = { Text("No saved parties") }, onClick = { partyMenu = false })
                                } else {
                                    parties.forEach { p ->
                                        DropdownMenuItem(text = { Text("${p.name} (${p.type.label})") }, onClick = {
                                            partyId = p.id; partyName = p.name; partyGstin = p.gstin
                                            partyPhone = p.phone; partyEmail = p.email; partyAddress = p.address
                                            shippingAddress = p.shippingAddress
                                            posCode = GstTaxEngine.inferStateCodeFromGstin(p.gstin, p.stateCode)
                                            partyMenu = false
                                        })
                                    }
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = issueDate, onValueChange = { issueDate = it; if (it.length == 10) syncAutoNumber(docType, firmId, it) }, label = { Text("Issue Date") }, placeholder = { Text("YYYY-MM-DD") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = dueDate, onValueChange = { dueDate = it }, label = { Text("Due Date") }, placeholder = { Text("YYYY-MM-DD") }, singleLine = true, modifier = Modifier.weight(1f))
                    }

                    OutlinedTextField(
                        value = workDetails,
                        onValueChange = { workDetails = it },
                        label = { Text("Work Details / Subject") },
                        modifier = Modifier.fillMaxWidth().testTag("gst_editor_work_details")
                    )

                    // Service Provider Salary Sheet pre-fill bridge
                    if (!isTrader) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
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
                                        it.firmId == firmId && it.monthYear == currentMonthKey &&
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
                                        gstRate = 0.0
                                    )
                                    if (prefill.isNotEmpty()) {
                                        workDetails = "MANPOWER SUPPLY — ${siteLocation.ifBlank { "ALL SITES" }} (${PayrollFormatters.monthLabelFromKey(currentMonthKey)})"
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
                    } else {
                        // Trader: Instant Barcode / SKU Quick-Add
                        OutlinedTextField(
                            value = barcodeQuery,
                            onValueChange = { q ->
                                barcodeQuery = q
                                val hit = items.firstOrNull { it.skuBarcode.isNotBlank() && it.skuBarcode.equals(q.trim(), ignoreCase = true) }
                                if (hit != null) {
                                    lines.add(
                                        GstLineItem(
                                            itemId = hit.id, name = hit.name, description = hit.description,
                                            itemType = hit.type, hsnSac = hit.hsnSac, quantity = 1.0,
                                            unit = hit.unit, baseUnit = hit.unit, rate = hit.salePrice,
                                            purchaseCost = hit.purchasePrice, gstRate = hit.gstRate
                                        )
                                    )
                                    barcodeQuery = ""
                                }
                            },
                            label = { Text("Quick Add by Barcode / SKU") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("gst_editor_barcode_input")
                        )
                    }

                    // Line Items header
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Line Items (${lines.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Row {
                            Box {
                                TextButton(onClick = { itemPickerMenu = true }) { Text("+ Catalog") }
                                DropdownMenu(expanded = itemPickerMenu, onDismissRequest = { itemPickerMenu = false }) {
                                    val catalogList = if (isTrader) items else items.filter { it.type == GstItemType.SERVICE }.ifEmpty { items }
                                    if (catalogList.isEmpty()) {
                                        DropdownMenuItem(text = { Text("No catalog items yet") }, onClick = { itemPickerMenu = false })
                                    } else {
                                        catalogList.forEach { itm ->
                                            val stockTag = if (isTrader && itm.type == GstItemType.GOODS) " · ${itm.currentStock.toString().removeSuffix(".0")} left" else ""
                                            DropdownMenuItem(
                                                text = { Text("${itm.name} · ${PayrollFormatters.formatInr(itm.salePrice)}$stockTag") },
                                                onClick = {
                                                    lines.add(
                                                        GstLineItem(
                                                            itemId = itm.id, name = itm.name, description = itm.description,
                                                            itemType = itm.type, hsnSac = itm.hsnSac, quantity = 1.0,
                                                            unit = itm.unit, baseUnit = itm.unit,
                                                            rate = itm.salePrice, purchaseCost = itm.purchasePrice,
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
                            TextButton(onClick = { lines.add(GstLineItem(itemType = if (isTrader) GstItemType.GOODS else GstItemType.SERVICE)) }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("Line")
                            }
                        }
                    }

                    lines.forEachIndexed { idx, line ->
                        val linkedItem = items.firstOrNull { it.id == line.itemId }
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
                                        label = { Text("Item / Service #${idx + 1}") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (lines.size > 1) {
                                        IconButton(onClick = { lines.removeAt(idx) }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Remove line", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = line.description,
                                    onValueChange = { lines[idx] = line.copy(description = it) },
                                    label = { Text("Description (printed below item)") },
                                    minLines = 1, maxLines = 3,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = if (line.quantity == 0.0) "" else line.quantity.toString().removeSuffix(".0"),
                                        onValueChange = { lines[idx] = line.copy(quantity = it.toDoubleOrNull() ?: 0.0) },
                                        label = { Text("Qty") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true, modifier = Modifier.weight(0.75f)
                                    )
                                    OutlinedTextField(
                                        value = line.unit,
                                        onValueChange = { lines[idx] = line.copy(unit = it) },
                                        label = { Text("Unit") },
                                        singleLine = true, modifier = Modifier.weight(0.75f)
                                    )
                                    OutlinedTextField(
                                        value = if (line.rate == 0.0) "" else line.rate.toString().removeSuffix(".0"),
                                        onValueChange = { lines[idx] = line.copy(rate = it.toDoubleOrNull() ?: 0.0) },
                                        label = { Text("Rate ₹") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true, modifier = Modifier.weight(1.1f)
                                    )
                                }

                                // Trader-only controls: Secondary unit switch, Free Qty, Serial No, Return Condition
                                if (isTrader) {
                                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (linkedItem?.hasAltUnit == true) {
                                            FilterChip(
                                                selected = line.altUnitUsed,
                                                onClick = {
                                                    val useAlt = !line.altUnitUsed
                                                    lines[idx] = line.copy(
                                                        altUnitUsed = useAlt,
                                                        unit = if (useAlt) linkedItem.altUnit else linkedItem.unit,
                                                        baseUnit = linkedItem.unit,
                                                        unitFactor = if (useAlt) linkedItem.unitFactor else 1.0,
                                                        rate = if (useAlt) GstTaxEngine.round2(linkedItem.salePrice * linkedItem.unitFactor) else linkedItem.salePrice
                                                    )
                                                },
                                                label = { Text("Use ${linkedItem.altUnit} (=${linkedItem.unitFactor.toString().removeSuffix(".0")} ${linkedItem.unit})") }
                                            )
                                        }
                                        if (docType == GstDocType.CREDIT_NOTE) {
                                            FilterChip(
                                                selected = line.returnCondition == "Good",
                                                onClick = { lines[idx] = line.copy(returnCondition = "Good") },
                                                label = { Text("Good (Restock)") }
                                            )
                                            FilterChip(
                                                selected = line.returnCondition == "Damaged",
                                                onClick = { lines[idx] = line.copy(returnCondition = "Damaged") },
                                                label = { Text("Damaged (Scrap)") }
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedTextField(
                                            value = if (line.freeQty > 0.0) line.freeQty.toString().removeSuffix(".0") else "",
                                            onValueChange = { lines[idx] = line.copy(freeQty = it.toDoubleOrNull() ?: 0.0) },
                                            label = { Text("Free Qty") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true, modifier = Modifier.weight(0.7f)
                                        )
                                        OutlinedTextField(
                                            value = line.serialNo,
                                            onValueChange = { lines[idx] = line.copy(serialNo = it) },
                                            label = { Text("Serial / Batch") },
                                            singleLine = true, modifier = Modifier.weight(1.3f)
                                        )
                                    }
                                    if (line.altUnitUsed && line.unitFactor > 1.0001) {
                                        Text(
                                            "Stock impact: ${(line.effectiveStockQty).toString().removeSuffix(".0")} ${line.baseUnit}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                if (showExtras) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedTextField(value = line.hsnSac, onValueChange = { lines[idx] = line.copy(hsnSac = it) }, label = { Text("HSN/SAC") }, singleLine = true, modifier = Modifier.weight(1f))
                                        OutlinedTextField(
                                            value = if (line.discountValue > 0.0) line.discountValue.toString().removeSuffix(".0") else "",
                                            onValueChange = { val v = (it.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0); lines[idx] = line.copy(discountValue = v, discountPct = if (line.discountType == "percent") v else 0.0) },
                                            label = { Text(if (line.discountType == "fixed") "Disc ₹" else "Disc %") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true, modifier = Modifier.weight(0.8f)
                                        )
                                        OutlinedTextField(
                                            value = line.gstRate.toString().removeSuffix(".0"),
                                            onValueChange = { lines[idx] = line.copy(gstRate = (it.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 28.0)) },
                                            label = { Text("GST %") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true, enabled = docType.appliesGst, modifier = Modifier.weight(0.75f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Collapsible Optional Tax, Discount, GSTIN & Dispatch
                    OutlinedButton(onClick = { showExtras = !showExtras }, modifier = Modifier.fillMaxWidth().testTag("gst_toggle_extras_btn")) {
                        Icon(if (showExtras) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(if (showExtras) "Hide Tax, Discount & Dispatch" else "Tax, Discount, GSTIN & Dispatch")
                    }

                    if (showExtras) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = partyGstin,
                                        onValueChange = {
                                            val up = it.uppercase().take(15)
                                            partyGstin = up
                                            if (up.length >= 2 && up.take(2).all { ch -> ch.isDigit() }) posCode = up.take(2)
                                        },
                                        label = { Text("Buyer GSTIN") },
                                        isError = !gstinCheck.valid,
                                        supportingText = if (gstinCheck.message.isNotBlank()) {
                                            { Text(gstinCheck.message, color = if (gstinCheck.valid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error) }
                                        } else null,
                                        singleLine = true, modifier = Modifier.weight(1f)
                                    )
                                    Box(modifier = Modifier.weight(1f)) {
                                        OutlinedTextField(value = IndianStates.labelForCode(posCode), onValueChange = {}, readOnly = true, enabled = false, label = { Text("Place of Supply") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                        Box(modifier = Modifier.matchParentSize().clickable { posMenu = true })
                                        DropdownMenu(expanded = posMenu, onDismissRequest = { posMenu = false }) {
                                            IndianStates.ALL.forEach { s ->
                                                DropdownMenuItem(text = { Text("${s.code} - ${s.name}") }, onClick = { posCode = s.code; posMenu = false })
                                            }
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(value = poNumber, onValueChange = { poNumber = it }, label = { Text("Buyer PO #") }, singleLine = true, modifier = Modifier.weight(1f))
                                    OutlinedTextField(value = buyerOrderDate, onValueChange = { buyerOrderDate = it }, label = { Text("PO Date") }, singleLine = true, modifier = Modifier.weight(1f))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(value = deliveryNote, onValueChange = { deliveryNote = it }, label = { Text("Delivery Note") }, singleLine = true, modifier = Modifier.weight(1f))
                                    OutlinedTextField(value = dispatchedThrough, onValueChange = { dispatchedThrough = it }, label = { Text("Dispatched Via") }, singleLine = true, modifier = Modifier.weight(1f))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(value = vehicleNumber, onValueChange = { vehicleNumber = it.uppercase() }, label = { Text("Vehicle No.") }, singleLine = true, modifier = Modifier.weight(1f))
                                    OutlinedTextField(value = destination, onValueChange = { destination = it }, label = { Text("Destination") }, singleLine = true, modifier = Modifier.weight(1f))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(value = servicePeriodFrom, onValueChange = { servicePeriodFrom = it }, label = { Text("Period From") }, singleLine = true, modifier = Modifier.weight(1f))
                                    OutlinedTextField(value = servicePeriodTo, onValueChange = { servicePeriodTo = it }, label = { Text("Period To") }, singleLine = true, modifier = Modifier.weight(1f))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(value = paymentTerms, onValueChange = { paymentTerms = it }, label = { Text("Payment Terms") }, singleLine = true, modifier = Modifier.weight(1f))
                                    OutlinedTextField(value = deliveryTerms, onValueChange = { deliveryTerms = it }, label = { Text("Delivery Terms") }, singleLine = true, modifier = Modifier.weight(1f))
                                }
                                OutlinedTextField(value = shippingAddress, onValueChange = { shippingAddress = it }, label = { Text("Shipping Address (if different)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                                // Whole-Bill Discount
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = billDiscValText,
                                        onValueChange = { billDiscValText = it },
                                        label = { Text("Bill Disc") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true, modifier = Modifier.weight(0.9f)
                                    )
                                    FilterChip(selected = billDiscType == "fixed", onClick = { billDiscType = "fixed" }, label = { Text("₹") })
                                    FilterChip(selected = billDiscType == "percent", onClick = { billDiscType = "percent" }, label = { Text("%") })
                                    FilterChip(selected = billDiscBeforeGst, onClick = { billDiscBeforeGst = !billDiscBeforeGst }, label = { Text("Pre-GST") })
                                }

                                // Round-Off mode & Tax Inclusive
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(selected = isTaxInclusive, onClick = { isTaxInclusive = !isTaxInclusive }, enabled = docType.appliesGst, label = { Text("Rates incl. GST") })
                                    listOf("nearest" to "Nearest ₹1", "up" to "Round Up", "down" to "Round Down").forEach { (id, lbl) ->
                                        FilterChip(selected = roundOffMode == id, onClick = { roundOffMode = id }, label = { Text(lbl) })
                                    }
                                }

                                // Copy Stamp selector (for printable invoices/challans/BOS/CN)
                                if (docType.showsCopyStamp) {
                                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("ORIGINAL FOR RECIPIENT" to "Original", "DUPLICATE FOR TRANSPORTER" to "Duplicate", "TRIPLICATE FOR SUPPLIER" to "Triplicate").forEach { (valStr, lbl) ->
                                            FilterChip(selected = copyLabel == valStr, onClick = { copyLabel = valStr }, label = { Text(lbl) })
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Instant Received Now box on new issued Invoices/BOS
                    if (initialDoc.id.isBlank() && docType.tracksPayment && !isDraft) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = receivedNowText,
                                onValueChange = { receivedNowText = it },
                                label = { Text("Received Now ₹ (Optional)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true, modifier = Modifier.weight(1f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(GstPaymentMode.UPI, GstPaymentMode.CASH, GstPaymentMode.BANK_NEFT).forEach { m ->
                                    FilterChip(selected = receivedNowMode == m.name, onClick = { receivedNowMode = m.name }, label = { Text(m.label.substringBefore(" ")) })
                                }
                            }
                        }
                    }

                    FilterChip(selected = isDraft, onClick = { isDraft = !isDraft }, label = { Text("Save as Draft") })
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (printed on invoice)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = customTerms, onValueChange = { customTerms = it }, label = { Text("Terms & Conditions (blank uses firm default)") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())

                    // Live Totals Card
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            TotalLine(if (previewDoc.totalTax > 0.001) "Taxable Amount" else "Subtotal", previewDoc.taxableTotal)
                            if (previewDoc.billDiscountAmount > 0.009) TotalLine("Bill Discount", -previewDoc.billDiscountAmount)
                            if (previewDoc.totalTax > 0.001) {
                                if (previewDoc.isInterState) TotalLine("IGST", previewDoc.igstTotal)
                                else {
                                    TotalLine("CGST", previewDoc.cgstTotal)
                                    if (previewDoc.isIntraUt) TotalLine("UTGST", previewDoc.utgstTotal)
                                    else TotalLine("SGST", previewDoc.sgstTotal)
                                }
                            }
                            if (kotlin.math.abs(previewDoc.roundOff) > 0.001) TotalLine("Round Off", previewDoc.roundOff)
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Total", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(PayrollFormatters.formatInr(previewDoc.grandTotal), style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono), fontWeight = FontWeight.Bold)
                            }
                            if (isTrader && previewDoc.estimatedProfit > 0.01) {
                                Text(
                                    "Screen-only Est. Profit: ${PayrollFormatters.formatInr(previewDoc.estimatedProfit)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(previewDoc.amountInWords, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(0.8f)) { Text("Cancel") }
                    OutlinedButton(
                        onClick = { onSave(previewDoc, selectedFirm) },
                        enabled = !isBusy && gstinCheck.valid && previewDoc.partyName.isNotBlank() && previewDoc.lines.isNotEmpty(),
                        modifier = Modifier.weight(1f).testTag("gst_save_doc_btn")
                    ) { Text(if (isBusy) "Saving..." else "Save") }
                    Button(
                        onClick = { onSaveAndShare(previewDoc, selectedFirm) },
                        enabled = !isBusy && gstinCheck.valid && previewDoc.partyName.isNotBlank() && previewDoc.lines.isNotEmpty(),
                        modifier = Modifier.weight(1.25f).testTag("gst_save_share_btn")
                    ) { Text("Save & PDF", maxLines = 1) }
                }
            }
        }
    }
}

@Composable
private fun TotalLine(label: String, value: Double) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(PayrollFormatters.formatInr(value), style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono), fontWeight = FontWeight.Medium)
    }
}
