package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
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
import java.time.LocalDate
import java.time.format.DateTimeFormatter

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
    var invoiceFor by remember {
        mutableStateOf(
            when {
                initialDoc.lines.isNotEmpty() -> {
                    val hasG = initialDoc.lines.any { it.itemType == GstItemType.GOODS }
                    val hasS = initialDoc.lines.any { it.itemType == GstItemType.SERVICE }
                    when {
                        hasG && hasS -> "MIXED"
                        hasG -> "GOODS"
                        else -> "SERVICES"
                    }
                }
                isTrader -> "GOODS"
                else -> "SERVICES"
            }
        )
    }

    val firmParties = remember(parties, firmId) {
        if (firmId.isBlank()) parties else parties.filter { it.firmId == firmId }
    }
    val firmItems = remember(items, firmId) {
        if (firmId.isBlank()) items else items.filter { it.firmId == firmId }
    }

    var issueDate by remember { mutableStateOf(initialDoc.issueDate.ifBlank { PayrollFormatters.todayIso() }) }
    var dueDate by remember { mutableStateOf(initialDoc.dueDate) }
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
    var dispatchedThrough by remember { mutableStateOf(initialDoc.dispatchedThrough) }
    var vehicleNumber by remember { mutableStateOf(initialDoc.vehicleNumber) }
    var destination by remember { mutableStateOf(initialDoc.destination) }
    var copyLabel by remember { mutableStateOf(initialDoc.copyLabel.ifBlank { "ORIGINAL FOR RECIPIENT" }) }
    var isTaxInclusive by remember { mutableStateOf(initialDoc.isTaxInclusive) }

    var billDiscType by remember { mutableStateOf(initialDoc.billDiscountType.ifBlank { "percent" }) }
    var billDiscValText by remember { mutableStateOf(if (initialDoc.billDiscountValue > 0.0) initialDoc.billDiscountValue.toString().removeSuffix(".0") else "") }
    var billDiscBeforeGst by remember { mutableStateOf(initialDoc.billDiscountBeforeGst) }
    var showBillDiscount by remember { mutableStateOf(initialDoc.billDiscountValue > 0.0) }
    var roundOffMode by remember { mutableStateOf(initialDoc.roundOffMode.ifBlank { firmSettings.roundOffMode }) }
    var receivedNowText by remember { mutableStateOf(if (initialDoc.receivedNowAmount > 0.0) initialDoc.receivedNowAmount.toString().removeSuffix(".0") else "") }
    var receivedNowMode by remember { mutableStateOf(initialDoc.receivedNowMode.ifBlank { GstPaymentMode.UPI.name }) }

    var barcodeQuery by remember { mutableStateOf("") }
    var serviceChargePctText by remember { mutableStateOf("10") }
    var notes by remember { mutableStateOf(initialDoc.notes) }
    var customTerms by remember { mutableStateOf(initialDoc.customTerms) }
    var isDraft by remember { mutableStateOf(initialDoc.status == GstDocStatus.DRAFT) }

    var showClientMore by remember {
        mutableStateOf(initialDoc.partyGstin.isNotBlank() || initialDoc.partyAddress.isNotBlank() || initialDoc.partyEmail.isNotBlank() || initialDoc.shippingAddress.isNotBlank())
    }
    var showInvoiceMore by remember {
        mutableStateOf(initialDoc.poNumber.isNotBlank() || initialDoc.workDetails.isNotBlank() || initialDoc.vehicleNumber.isNotBlank() || initialDoc.notes.isNotBlank() || initialDoc.customTerms.isNotBlank())
    }
    val expandedDescIndices = remember { mutableStateListOf<Int>().apply { initialDoc.lines.forEachIndexed { i, l -> if (l.description.isNotBlank()) add(i) } } }
    val expandedDiscIndices = remember { mutableStateListOf<Int>().apply { initialDoc.lines.forEachIndexed { i, l -> if (l.discountValue > 0.0) add(i) } } }

    val gstinCheck = remember(partyGstin) { GstTaxEngine.validateGstin(partyGstin) }

    val lines = remember {
        mutableStateListOf<GstLineItem>().apply {
            if (initialDoc.lines.isNotEmpty()) addAll(initialDoc.lines)
            else add(GstLineItem(name = "", unit = "Nos", itemType = if (isTrader) GstItemType.GOODS else GstItemType.SERVICE, gstRate = if (initialDoc.docType.appliesGst) 18.0 else 0.0))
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
        issueDate, dueDate, poNumber, buyerOrderDate, dispatchedThrough, vehicleNumber,
        destination, copyLabel, isTaxInclusive, billDiscType, billDiscValText, billDiscBeforeGst,
        roundOffMode, receivedNowText, receivedNowMode, notes, customTerms, isDraft, lines.toList()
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
                dispatchedThrough = dispatchedThrough.trim(),
                vehicleNumber = vehicleNumber.trim().uppercase(),
                destination = destination.trim(),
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

    val gstNoAllowed = remember(docNumber) { Regex("^[A-Za-z0-9\\-/]*$").matches(docNumber) }
    val gstNoValid = gstNoAllowed && docNumber.length <= 16

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.97f).heightIn(max = 820.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Studio top action bar
                Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (initialDoc.id.isBlank()) "New ${docType.shortLabel}" else "Edit ${docType.shortLabel}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            val taxLabel = when {
                                previewDoc.totalTax <= 0.001 -> "No GST"
                                previewDoc.isInterState -> "Interstate · IGST"
                                previewDoc.isIntraUt -> "Intra-UT · CGST+UTGST"
                                else -> "Intrastate · CGST+SGST"
                            }
                            Text(
                                "${if (isTrader) "Trader" else "Service Provider"} · $taxLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilterChip(
                            selected = !isDraft,
                            onClick = { isDraft = !isDraft },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (isDraft) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary)
                                )
                            },
                            label = { Text(if (isDraft) "Draft" else "Ready") }
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Card 1: Document type
                    StudioCard(title = "Document type", trailingText = selectedFirm?.companyName.orEmpty()) {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            GstDocType.entries.forEach { t ->
                                FilterChip(
                                    selected = docType == t,
                                    onClick = { docType = t; syncAutoNumber(t, firmId, issueDate) },
                                    label = { Text(t.shortLabel, maxLines = 1) }
                                )
                            }
                        }
                        Text("THIS INVOICE IS FOR", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("GOODS" to "Goods", "SERVICES" to "Services", "MIXED" to "Mixed").forEach { (id, lbl) ->
                                FilterChip(
                                    selected = invoiceFor == id,
                                    onClick = {
                                        invoiceFor = id
                                        for (i in lines.indices) {
                                            if (id == "SERVICES") lines[i] = lines[i].copy(itemType = GstItemType.SERVICE)
                                            else if (id == "GOODS") lines[i] = lines[i].copy(itemType = GstItemType.GOODS)
                                        }
                                    },
                                    label = { Text(lbl) }
                                )
                            }
                        }
                        val hintText = when (invoiceFor) {
                            "SERVICES" -> "Standard ${docType.label} · Use a SAC code in HSN/SAC."
                            "GOODS" -> "Standard ${docType.label} · Use an HSN code for goods."
                            else -> "Standard ${docType.label} · Use HSN for goods and SAC for services."
                        }
                        Text(hintText, style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    // Card 2: Billed To
                    StudioCard(
                        title = "Billed To",
                        trailingAction = {
                            Box {
                                TextButton(onClick = { partyMenu = true }) { Text("Saved Clients (${firmParties.size})") }
                                DropdownMenu(expanded = partyMenu, onDismissRequest = { partyMenu = false }) {
                                    if (firmParties.isEmpty()) {
                                        DropdownMenuItem(text = { Text("No saved clients for this firm") }, onClick = { partyMenu = false })
                                    } else {
                                        firmParties.forEach { p ->
                                            DropdownMenuItem(
                                                text = { Text("${p.name} · ${p.phone.ifBlank { p.type.label }}") },
                                                onClick = {
                                                    partyId = p.id; partyName = p.name; partyGstin = p.gstin
                                                    partyPhone = p.phone; partyEmail = p.email; partyAddress = p.address
                                                    shippingAddress = p.shippingAddress
                                                    posCode = GstTaxEngine.inferStateCodeFromGstin(p.gstin, p.stateCode)
                                                    partyMenu = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    ) {
                        OutlinedTextField(
                            value = partyPhone,
                            onValueChange = { raw ->
                                partyPhone = raw
                                val digits = raw.filter { it.isDigit() }.takeLast(10)
                                if (digits.length == 10) {
                                    val hit = firmParties.firstOrNull { it.phone.filter { ch -> ch.isDigit() }.takeLast(10) == digits }
                                    if (hit != null && hit.id != partyId) {
                                        partyId = hit.id; partyName = hit.name; partyGstin = hit.gstin
                                        partyEmail = hit.email; partyAddress = hit.address; shippingAddress = hit.shippingAddress
                                        posCode = GstTaxEngine.inferStateCodeFromGstin(hit.gstin, hit.stateCode)
                                    }
                                }
                            },
                            label = { Text("Customer Phone (auto-finds client)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = partyName,
                            onValueChange = { partyName = it },
                            label = { Text("Client Name *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("gst_editor_party_name")
                        )
                        TextButton(onClick = { showClientMore = !showClientMore }) {
                            Icon(if (showClientMore) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (showClientMore) "Hide client details" else "More client details (address, GSTIN, email)")
                        }
                        if (showClientMore) {
                            OutlinedTextField(value = partyAddress, onValueChange = { partyAddress = it }, label = { Text("Billing Address") }, minLines = 2, maxLines = 3, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(
                                value = partyGstin,
                                onValueChange = {
                                    val up = it.uppercase().take(15)
                                    partyGstin = up
                                    if (up.length >= 2 && up.take(2).all { ch -> ch.isDigit() }) posCode = up.take(2)
                                },
                                label = { Text("Buyer GSTIN") },
                                isError = !gstinCheck.valid,
                                supportingText = if (gstinCheck.message.isNotBlank()) { { Text(gstinCheck.message) } } else null,
                                singleLine = true, modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(value = partyEmail, onValueChange = { partyEmail = it }, label = { Text("Email (for sharing)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = shippingAddress, onValueChange = { shippingAddress = it }, label = { Text("Shipping Address (if different)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                    }

                    // Card 3: Line Items
                    StudioCard(
                        title = "Line Items (${lines.size})",
                        trailingAction = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box {
                                    TextButton(onClick = { itemPickerMenu = true }) { Text("+ Catalog") }
                                    DropdownMenu(expanded = itemPickerMenu, onDismissRequest = { itemPickerMenu = false }) {
                                        val list = if (isTrader) firmItems else firmItems.filter { it.type == GstItemType.SERVICE }.ifEmpty { firmItems }
                                        if (list.isEmpty()) {
                                            DropdownMenuItem(text = { Text("No catalog items") }, onClick = { itemPickerMenu = false })
                                        } else {
                                            list.forEach { itm ->
                                                val stockTag = if (isTrader && itm.type == GstItemType.GOODS) " · ${itm.currentStock.toString().removeSuffix(".0")} left" else ""
                                                DropdownMenuItem(
                                                    text = { Text("${itm.name} · ${PayrollFormatters.formatInr(itm.salePrice)}$stockTag") },
                                                    onClick = {
                                                        lines.add(
                                                            GstLineItem(
                                                                itemId = itm.id, name = itm.name, description = itm.description,
                                                                itemType = itm.type, hsnSac = itm.hsnSac, quantity = 1.0,
                                                                unit = itm.unit.ifBlank { "Nos" }, baseUnit = itm.unit,
                                                                rate = itm.salePrice, purchaseCost = itm.purchasePrice, gstRate = itm.gstRate
                                                            )
                                                        )
                                                        itemPickerMenu = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { isTaxInclusive = !isTaxInclusive }) {
                            Checkbox(checked = isTaxInclusive, onCheckedChange = { isTaxInclusive = it }, enabled = docType.appliesGst)
                            Text("Prices include tax", style = MaterialTheme.typography.bodySmall)
                        }

                        if (!isTrader) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = serviceChargePctText,
                                    onValueChange = { serviceChargePctText = it },
                                    label = { Text("Fee %") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true, modifier = Modifier.weight(0.32f)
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
                                            gstRate = if (docType.appliesGst) 18.0 else 0.0
                                        )
                                        if (prefill.isNotEmpty()) {
                                            workDetails = "MANPOWER SUPPLY — ${siteLocation.ifBlank { "ALL SITES" }} (${PayrollFormatters.monthLabelFromKey(currentMonthKey)})"
                                            lines.clear()
                                            lines.addAll(prefill)
                                            expandedDescIndices.clear()
                                            expandedDescIndices.add(0)
                                        }
                                    },
                                    modifier = Modifier.weight(0.68f).height(52.dp).testTag("gst_prefill_salary_btn")
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Salary Sheet ${PayrollFormatters.monthLabelFromKey(currentMonthKey)}", maxLines = 1)
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = barcodeQuery,
                                onValueChange = { q ->
                                    barcodeQuery = q
                                    val hit = firmItems.firstOrNull { it.skuBarcode.isNotBlank() && it.skuBarcode.equals(q.trim(), ignoreCase = true) }
                                    if (hit != null) {
                                        lines.add(GstLineItem(itemId = hit.id, name = hit.name, description = hit.description, itemType = hit.type, hsnSac = hit.hsnSac, quantity = 1.0, unit = hit.unit, baseUnit = hit.unit, rate = hit.salePrice, purchaseCost = hit.purchasePrice, gstRate = hit.gstRate))
                                        barcodeQuery = ""
                                    }
                                },
                                label = { Text("Quick Add by Barcode / SKU") },
                                singleLine = true, modifier = Modifier.fillMaxWidth().testTag("gst_editor_barcode_input")
                            )
                        }

                        lines.forEachIndexed { idx, line ->
                            val descShown = expandedDescIndices.contains(idx) || line.description.isNotBlank()
                            val discShown = expandedDiscIndices.contains(idx) || line.discountValue > 0.0
                            val computedLine = previewDoc.lines.getOrNull(idx)
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(
                                            value = line.name,
                                            onValueChange = { lines[idx] = line.copy(name = it) },
                                            label = { Text("Item #${idx + 1}") },
                                            singleLine = true, modifier = Modifier.weight(1.3f)
                                        )
                                        OutlinedTextField(
                                            value = line.hsnSac,
                                            onValueChange = { lines[idx] = line.copy(hsnSac = it) },
                                            label = { Text(if (invoiceFor == "SERVICES") "SAC" else "HSN/SAC") },
                                            singleLine = true, modifier = Modifier.weight(0.75f)
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedTextField(
                                            value = if (line.quantity == 0.0) "" else line.quantity.toString().removeSuffix(".0"),
                                            onValueChange = { lines[idx] = line.copy(quantity = it.toDoubleOrNull() ?: 0.0) },
                                            label = { Text("Qty") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true, modifier = Modifier.weight(0.7f)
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
                                        OutlinedTextField(
                                            value = line.gstRate.toString().removeSuffix(".0"),
                                            onValueChange = { lines[idx] = line.copy(gstRate = (it.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 28.0)) },
                                            label = { Text("GST %") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true, enabled = docType.appliesGst, modifier = Modifier.weight(0.75f)
                                        )
                                    }
                                    if (descShown) {
                                        OutlinedTextField(
                                            value = line.description,
                                            onValueChange = { lines[idx] = line.copy(description = it) },
                                            label = { Text("Description (printed below item)") },
                                            minLines = 1, maxLines = 3, modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    if (discShown) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            OutlinedTextField(
                                                value = if (line.discountValue > 0.0) line.discountValue.toString().removeSuffix(".0") else "",
                                                onValueChange = { val v = (it.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0); lines[idx] = line.copy(discountValue = v, discountPct = if (line.discountType == "percent") v else 0.0) },
                                                label = { Text(if (line.discountType == "fixed") "Disc ₹" else "Disc %") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                singleLine = true, modifier = Modifier.weight(1f)
                                            )
                                            FilterChip(selected = line.discountType == "percent", onClick = { lines[idx] = line.copy(discountType = "percent", discountPct = line.discountValue) }, label = { Text("%") })
                                            FilterChip(selected = line.discountType == "fixed", onClick = { lines[idx] = line.copy(discountType = "fixed", discountPct = 0.0) }, label = { Text("₹") })
                                        }
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            FilterChip(
                                                selected = descShown,
                                                onClick = { if (expandedDescIndices.contains(idx)) expandedDescIndices.remove(idx) else expandedDescIndices.add(idx) },
                                                label = { Text("+ Desc") }
                                            )
                                            FilterChip(
                                                selected = discShown,
                                                onClick = { if (expandedDiscIndices.contains(idx)) expandedDiscIndices.remove(idx) else expandedDiscIndices.add(idx) },
                                                label = { Text("+ Disc") }
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                PayrollFormatters.formatInr(if (previewDoc.totalTax > 0.001) (computedLine?.lineTotal ?: 0.0) else (computedLine?.taxableValue ?: 0.0)),
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (lines.size > 1) {
                                                IconButton(onClick = { lines.removeAt(idx) }) {
                                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove line", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = {
                                    lines.add(GstLineItem(unit = "Nos", itemType = if (invoiceFor == "GOODS") GstItemType.GOODS else GstItemType.SERVICE, gstRate = if (docType.appliesGst) 18.0 else 0.0))
                                },
                                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Item")
                            }
                            TextButton(onClick = { showBillDiscount = !showBillDiscount }) {
                                Text(if (showBillDiscount) "− Hide discount" else "+ Bill discount")
                            }
                        }

                        if (showBillDiscount) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = billDiscValText,
                                    onValueChange = { billDiscValText = it },
                                    label = { Text("Bill Discount") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true, modifier = Modifier.weight(1f)
                                )
                                FilterChip(selected = billDiscType == "percent", onClick = { billDiscType = "percent" }, label = { Text("%") })
                                FilterChip(selected = billDiscType == "fixed", onClick = { billDiscType = "fixed" }, label = { Text("₹") })
                                FilterChip(selected = billDiscBeforeGst, onClick = { billDiscBeforeGst = !billDiscBeforeGst }, label = { Text("Pre-GST") })
                            }
                        }

                        if (initialDoc.id.isBlank() && docType.tracksPayment && !isDraft) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = receivedNowText,
                                    onValueChange = { receivedNowText = it },
                                    label = { Text("Received now ₹") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true, modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = { receivedNowText = previewDoc.grandTotal.toString().removeSuffix(".0") },
                                    modifier = Modifier.height(52.dp)
                                ) { Text("Full") }
                            }
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(GstPaymentMode.UPI, GstPaymentMode.CASH, GstPaymentMode.BANK_NEFT, GstPaymentMode.CHEQUE).forEach { m ->
                                    FilterChip(selected = receivedNowMode == m.name, onClick = { receivedNowMode = m.name }, label = { Text(m.label.substringBefore(" ")) })
                                }
                            }
                        }
                    }

                    // Card 4: Invoice Details
                    StudioCard(title = "Invoice Details") {
                        OutlinedTextField(
                            value = docNumber,
                            onValueChange = { docNumber = it; docNumberTouched = true },
                            label = { Text("Invoice Number") },
                            isError = !gstNoValid,
                            supportingText = {
                                Text(
                                    "${docNumber.length}/16 · GST allows letters, digits, - and /",
                                    color = if (gstNoValid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                                )
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                            modifier = Modifier.fillMaxWidth().testTag("gst_editor_doc_number")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = issueDate, onValueChange = { issueDate = it; if (it.length == 10) syncAutoNumber(docType, firmId, it) }, label = { Text("Invoice Date") }, placeholder = { Text("YYYY-MM-DD") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = dueDate, onValueChange = { dueDate = it }, label = { Text("Due Date") }, placeholder = { Text("YYYY-MM-DD") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Due in", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            listOf(7, 15, 30).forEach { d ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        val base = runCatching { LocalDate.parse(issueDate) }.getOrElse { LocalDate.now() }
                                        dueDate = base.plusDays(d.toLong()).format(DateTimeFormatter.ISO_LOCAL_DATE)
                                    },
                                    label = { Text("$d days") }
                                )
                            }
                        }
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(value = IndianStates.labelForCode(posCode), onValueChange = {}, readOnly = true, enabled = false, label = { Text("Place of Supply") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Box(modifier = Modifier.matchParentSize().clickable { posMenu = true })
                            DropdownMenu(expanded = posMenu, onDismissRequest = { posMenu = false }) {
                                IndianStates.ALL.forEach { s ->
                                    DropdownMenuItem(text = { Text("${s.code} - ${s.name}") }, onClick = { posCode = s.code; posMenu = false })
                                }
                            }
                        }

                        TextButton(onClick = { showInvoiceMore = !showInvoiceMore }) {
                            Icon(if (showInvoiceMore) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (showInvoiceMore) "Hide extra details" else "More invoice details (firm, PO, notes, terms)")
                        }
                        if (showInvoiceMore) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(value = selectedFirm?.companyName ?: "Select Firm", onValueChange = {}, readOnly = true, enabled = false, label = { Text("Billing Firm") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                Box(modifier = Modifier.matchParentSize().clickable { firmMenu = true })
                                DropdownMenu(expanded = firmMenu, onDismissRequest = { firmMenu = false }) {
                                    firms.forEach { f ->
                                        DropdownMenuItem(text = { Text(f.companyName) }, onClick = {
                                            firmId = f.id; syncAutoNumber(docType, f.id, issueDate); firmMenu = false
                                        })
                                    }
                                }
                            }
                            OutlinedTextField(value = workDetails, onValueChange = { workDetails = it }, label = { Text("Work Details / Subject") }, modifier = Modifier.fillMaxWidth().testTag("gst_editor_work_details"))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = poNumber, onValueChange = { poNumber = it }, label = { Text("Buyer PO #") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = buyerOrderDate, onValueChange = { buyerOrderDate = it }, label = { Text("PO Date") }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = siteLocation, onValueChange = { siteLocation = it }, label = { Text("Site / Location") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = vehicleNumber, onValueChange = { vehicleNumber = it.uppercase() }, label = { Text("Vehicle No.") }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = dispatchedThrough, onValueChange = { dispatchedThrough = it }, label = { Text("Dispatched Via") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = destination, onValueChange = { destination = it }, label = { Text("Destination") }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("nearest" to "Nearest ₹1", "up" to "Round Up", "down" to "Round Down", "none" to "Exact").forEach { (id, lbl) ->
                                    FilterChip(selected = roundOffMode == id, onClick = { roundOffMode = id }, label = { Text(lbl) })
                                }
                            }
                            if (docType.showsCopyStamp) {
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("ORIGINAL FOR RECIPIENT" to "Original", "DUPLICATE FOR TRANSPORTER" to "Duplicate", "TRIPLICATE FOR SUPPLIER" to "Triplicate", "" to "No Stamp").forEach { (v, lbl) ->
                                        FilterChip(selected = copyLabel == v, onClick = { copyLabel = v }, label = { Text(lbl) })
                                    }
                                }
                            }
                            OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (printed on invoice)") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = customTerms, onValueChange = { customTerms = it }, label = { Text("Terms & Conditions (blank uses firm default)") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())
                        }
                    }

                    // Live Totals Summary Card
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            TotalLine(if (previewDoc.totalTax > 0.001) "Taxable Amount" else "Subtotal", previewDoc.taxableTotal)
                            if (previewDoc.billDiscountAmount > 0.009) TotalLine("Bill Discount", -previewDoc.billDiscountAmount)
                            if (previewDoc.totalTax > 0.001) {
                                if (previewDoc.isInterState) TotalLine("IGST", previewDoc.igstTotal)
                                else {
                                    TotalLine("CGST", previewDoc.cgstTotal)
                                    TotalLine(if (previewDoc.isIntraUt) "UTGST" else "SGST", if (previewDoc.isIntraUt) previewDoc.utgstTotal else previewDoc.sgstTotal)
                                }
                            }
                            if (kotlin.math.abs(previewDoc.roundOff) > 0.001) TotalLine("Round Off", previewDoc.roundOff)
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Total Due", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(PayrollFormatters.formatInr(previewDoc.grandTotal), style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono), fontWeight = FontWeight.Bold)
                            }
                            Text(previewDoc.amountInWords, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                // Sticky bottom bar
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(0.95f)) {
                            Text("TOTAL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                PayrollFormatters.formatInr(previewDoc.grandTotal),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(
                            onClick = { onSave(previewDoc, selectedFirm) },
                            enabled = !isBusy && gstinCheck.valid && previewDoc.partyName.isNotBlank() && previewDoc.lines.isNotEmpty(),
                            modifier = Modifier.weight(0.9f).height(48.dp).testTag("gst_save_doc_btn")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isBusy) "…" else "Save", maxLines = 1)
                        }
                        Button(
                            onClick = { onSaveAndShare(previewDoc, selectedFirm) },
                            enabled = !isBusy && gstinCheck.valid && previewDoc.partyName.isNotBlank() && previewDoc.lines.isNotEmpty(),
                            modifier = Modifier.weight(1.15f).height(48.dp).testTag("gst_save_share_btn")
                        ) { Text("Save & PDF", maxLines = 1) }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioCard(
    title: String,
    trailingText: String = "",
    trailingAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                when {
                    trailingAction != null -> trailingAction()
                    trailingText.isNotBlank() -> Text(trailingText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            content()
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
