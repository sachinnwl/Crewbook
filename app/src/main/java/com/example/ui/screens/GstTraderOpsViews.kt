package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.SwapHoriz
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.BusinessProfile
import com.example.data.model.GstDebitNote
import com.example.data.model.GstDocType
import com.example.data.model.GstItem
import com.example.data.model.GstItemType
import com.example.data.model.GstLineItem
import com.example.data.model.GstOrderStatus
import com.example.data.model.GstParty
import com.example.data.model.GstPurchaseBill
import com.example.data.model.GstPurchaseOrder
import com.example.data.model.GstStockMovement
import com.example.data.model.PayrollFormatters
import com.example.ui.theme.JetBrainsMono
import com.example.util.GstTaxEngine

enum class TraderEntryMode(val label: String) {
    PURCHASE_ORDER("Purchase Order"),
    PURCHASE_BILL("Purchase Bill"),
    DEBIT_NOTE("Debit Note (Return)")
}

@Composable
fun GstPurchasesPanel(
    purchaseOrders: List<GstPurchaseOrder>,
    purchases: List<GstPurchaseBill>,
    onNewPo: () -> Unit,
    onNewPurchase: () -> Unit,
    onConvertPo: (GstPurchaseOrder) -> Unit,
    onDeletePo: (GstPurchaseOrder) -> Unit,
    onDeletePurchase: (GstPurchaseBill) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onNewPo,
                    modifier = Modifier.weight(1f).testTag("gst_new_po_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("New PO", maxLines = 1)
                }
                Button(
                    onClick = onNewPurchase,
                    modifier = Modifier.weight(1f).testTag("gst_new_purchase_btn")
                ) {
                    Icon(Icons.Rounded.ShoppingCart, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Purchase Bill", maxLines = 1)
                }
            }
        }

        if (purchaseOrders.isNotEmpty()) {
            item {
                Text("Purchase Orders (${purchaseOrders.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            items(purchaseOrders, key = { it.id }) { po ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${po.poNumber.ifBlank { "PO" }} · ${po.status.label}",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${po.vendorName} · ${GstTaxEngine.formatDisplayDate(po.issueDate)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            PayrollFormatters.formatInr(po.grandTotal),
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold
                        )
                        if (po.status != GstOrderStatus.RECEIVED && po.status != GstOrderStatus.CANCELLED) {
                            IconButton(onClick = { onConvertPo(po) }, modifier = Modifier.testTag("gst_po_convert_${po.id}")) {
                                Icon(Icons.Rounded.SwapHoriz, contentDescription = "Convert PO to Purchase Bill", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        IconButton(onClick = { onDeletePo(po) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete PO", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        item {
            Text("Purchase Bills (${purchases.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        if (purchases.isEmpty()) {
            item {
                Text(
                    "No purchase bills logged yet. Record supplier bills here to auto-increment inventory and track vendor payables.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        } else {
            items(purchases, key = { it.id }) { pb ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                pb.billNumber.ifBlank { "PB" } + (if (pb.vendorInvoiceNo.isNotBlank()) " · Ref ${pb.vendorInvoiceNo}" else ""),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${pb.vendorName} · ${GstTaxEngine.formatDisplayDate(pb.billDate)} · ${pb.lines.size} item(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                PayrollFormatters.formatInr(pb.grandTotal),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold
                            )
                            if (pb.balanceDue > 0.5) {
                                Text(
                                    "Due ${PayrollFormatters.formatInr(pb.balanceDue)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        IconButton(onClick = { onDeletePurchase(pb) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete purchase bill", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GstDebitNotesPanel(
    debitNotes: List<GstDebitNote>,
    onNewDebitNote: () -> Unit,
    onDeleteDebitNote: (GstDebitNote) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Button(
                onClick = onNewDebitNote,
                modifier = Modifier.fillMaxWidth().testTag("gst_new_dn_btn")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text("New Debit Note (Supplier Return)")
            }
        }
        if (debitNotes.isEmpty()) {
            item {
                Text(
                    "No debit notes yet. Log defective or returned goods sent back to suppliers — stock deducts automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        } else {
            items(debitNotes, key = { it.id }) { dn ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                dn.dnNumber.ifBlank { "DN" },
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${dn.vendorName} · ${GstTaxEngine.formatDisplayDate(dn.issueDate)}${if (dn.reason.isNotBlank()) " · ${dn.reason}" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            PayrollFormatters.formatInr(dn.grandTotal),
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = { onDeleteDebitNote(dn) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete debit note", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GstItemHistoryDialog(
    item: GstItem,
    movements: List<GstStockMovement>,
    onDismiss: () -> Unit
) {
    val itemMoves = remember(item.id, movements) { movements.filter { it.itemId == item.id } }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.heightIn(max = 520.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        val altNote = if (item.hasAltUnit) "  (${item.altUnitStockLabel})" else ""
                        Text(
                            "In stock: ${item.currentStock.toString().removeSuffix(".0")} ${item.unit}$altNote",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close stock history")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (itemMoves.isEmpty()) {
                    Text(
                        "No stock movements recorded for this item yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(itemMoves, key = { it.id }) { m ->
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.moveType.label + (if (m.reason.isNotBlank()) " · ${m.reason}" else ""), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    Text("${GstTaxEngine.formatDisplayDate(m.date)}${if (m.refDocNumber.isNotBlank()) " · ${m.refDocNumber}" else ""}${if (m.note.isNotBlank()) " · ${m.note}" else ""}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    "${if (m.qtyDelta >= 0) "+" else ""}${m.qtyDelta.toString().removeSuffix(".0")} ${item.unit}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                    color = if (m.qtyDelta >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        }
                    }
                }
                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Done") }
            }
        }
    }
}

@Composable
fun GstTraderEntryDialog(
    mode: TraderEntryMode,
    firm: BusinessProfile?,
    parties: List<GstParty>,
    items: List<GstItem>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSavePo: (GstPurchaseOrder) -> Unit,
    onSavePurchase: (GstPurchaseBill) -> Unit,
    onSaveDebitNote: (GstDebitNote) -> Unit
) {
    var vendorId by remember { mutableStateOf("") }
    var vendorName by remember { mutableStateOf("") }
    var vendorGstin by remember { mutableStateOf("") }
    var vendorState by remember { mutableStateOf(firm?.gstNumber?.take(2).orEmpty().ifBlank { "27" }) }
    var vendorInvNo by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(PayrollFormatters.todayIso()) }
    var reason by remember { mutableStateOf("Defective / Returned") }
    var notes by remember { mutableStateOf("") }
    var barcodeQuery by remember { mutableStateOf("") }
    var vendorMenu by remember { mutableStateOf(false) }
    var itemMenu by remember { mutableStateOf(false) }

    val lines = remember { mutableStateListOf<GstLineItem>() }
    val firmState = GstTaxEngine.inferStateCodeFromGstin(firm?.gstNumber.orEmpty(), "27")
    val isInter = GstTaxEngine.isInterState(firmState, vendorState)
    val totalEst = lines.sumOf { GstTaxEngine.computeLine(it, GstDocType.TAX_INVOICE, isInter, false, false).lineTotal }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.95f).heightIn(max = 720.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(mode.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = vendorName,
                            onValueChange = { vendorName = it },
                            label = { Text("Supplier / Vendor *") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Box {
                            OutlinedButton(onClick = { vendorMenu = true }, modifier = Modifier.height(54.dp)) { Text("Pick") }
                            DropdownMenu(expanded = vendorMenu, onDismissRequest = { vendorMenu = false }) {
                                parties.forEach { p ->
                                    DropdownMenuItem(
                                        text = { Text("${p.name} (${p.type.label})") },
                                        onClick = {
                                            vendorId = p.id; vendorName = p.name; vendorGstin = p.gstin
                                            vendorState = GstTaxEngine.inferStateCodeFromGstin(p.gstin, p.stateCode)
                                            vendorMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date") }, singleLine = true, modifier = Modifier.weight(1f))
                        if (mode == TraderEntryMode.PURCHASE_BILL) {
                            OutlinedTextField(value = vendorInvNo, onValueChange = { vendorInvNo = it }, label = { Text("Supplier Bill No.") }, singleLine = true, modifier = Modifier.weight(1f))
                        } else if (mode == TraderEntryMode.DEBIT_NOTE) {
                            OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Return Reason") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                    }

                    // Barcode / SKU Quick Add + Delivery Charge
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = barcodeQuery,
                            onValueChange = { q ->
                                barcodeQuery = q
                                val hit = items.firstOrNull { it.skuBarcode.isNotBlank() && it.skuBarcode.equals(q.trim(), ignoreCase = true) }
                                if (hit != null) {
                                    lines.add(
                                        GstLineItem(
                                            itemId = hit.id, name = hit.name, itemType = hit.type,
                                            hsnSac = hit.hsnSac, quantity = 1.0, unit = hit.unit, baseUnit = hit.unit,
                                            rate = if (hit.purchasePrice > 0.0) hit.purchasePrice else hit.salePrice,
                                            gstRate = hit.gstRate
                                        )
                                    )
                                    barcodeQuery = ""
                                }
                            },
                            label = { Text("Scan Barcode / SKU") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Box {
                            OutlinedButton(onClick = { itemMenu = true }) { Text("+ Item") }
                            DropdownMenu(expanded = itemMenu, onDismissRequest = { itemMenu = false }) {
                                items.filter { it.type == GstItemType.GOODS }.ifEmpty { items }.forEach { hit ->
                                    DropdownMenuItem(
                                        text = { Text("${hit.name} (${hit.currentStock.toString().removeSuffix(".0")} ${hit.unit})") },
                                        onClick = {
                                            lines.add(
                                                GstLineItem(
                                                    itemId = hit.id, name = hit.name, itemType = hit.type,
                                                    hsnSac = hit.hsnSac, quantity = 1.0, unit = hit.unit, baseUnit = hit.unit,
                                                    rate = if (hit.purchasePrice > 0.0) hit.purchasePrice else hit.salePrice,
                                                    gstRate = hit.gstRate
                                                )
                                            )
                                            itemMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (mode == TraderEntryMode.PURCHASE_BILL) {
                        TextButton(
                            onClick = {
                                lines.add(
                                    GstLineItem(
                                        name = "Delivery / Freight Charges",
                                        itemType = GstItemType.SERVICE,
                                        hsnSac = "996812",
                                        quantity = 1.0,
                                        unit = "Trip",
                                        rate = 0.0,
                                        gstRate = 18.0,
                                        isDeliveryCharge = true
                                    )
                                )
                            }
                        ) {
                            Icon(Icons.Rounded.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Add Delivery Charge (SAC 996812)")
                        }
                    }

                    lines.forEachIndexed { idx, line ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(line.name.ifBlank { "Line #${idx + 1}" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { lines.removeAt(idx) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = line.quantity.toString().removeSuffix(".0"),
                                        onValueChange = { lines[idx] = line.copy(quantity = it.toDoubleOrNull() ?: 0.0) },
                                        label = { Text("Qty") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(0.8f)
                                    )
                                    OutlinedTextField(
                                        value = if (line.freeQty > 0.0) line.freeQty.toString().removeSuffix(".0") else "",
                                        onValueChange = { lines[idx] = line.copy(freeQty = it.toDoubleOrNull() ?: 0.0) },
                                        label = { Text("Free") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(0.65f)
                                    )
                                    OutlinedTextField(
                                        value = line.rate.toString().removeSuffix(".0"),
                                        onValueChange = { lines[idx] = line.copy(rate = it.toDoubleOrNull() ?: 0.0) },
                                        label = { Text("Cost ₹") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = line.gstRate.toString().removeSuffix(".0"),
                                        onValueChange = { lines[idx] = line.copy(gstRate = (it.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 28.0)) },
                                        label = { Text("Tax %") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(0.7f)
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text(
                        "Total: ${PayrollFormatters.formatInr(totalEst)}",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                        fontWeight = FontWeight.Bold
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Cancel") }
                    Button(
                        enabled = !isBusy && vendorName.isNotBlank() && lines.isNotEmpty(),
                        onClick = {
                            when (mode) {
                                TraderEntryMode.PURCHASE_ORDER -> onSavePo(
                                    GstPurchaseOrder(
                                        firmId = firm?.id.orEmpty(), vendorId = vendorId,
                                        vendorName = vendorName.trim(), vendorGstin = vendorGstin,
                                        vendorStateCode = vendorState, issueDate = date,
                                        lines = lines.toList(), notes = notes.trim()
                                    )
                                )
                                TraderEntryMode.PURCHASE_BILL -> onSavePurchase(
                                    GstPurchaseBill(
                                        firmId = firm?.id.orEmpty(), vendorId = vendorId,
                                        vendorName = vendorName.trim(), vendorGstin = vendorGstin,
                                        vendorInvoiceNo = vendorInvNo.trim(),
                                        vendorStateCode = vendorState, firmStateCode = firmState,
                                        isInterState = isInter, billDate = date,
                                        dueDate = date, lines = lines.toList(), notes = notes.trim()
                                    )
                                )
                                TraderEntryMode.DEBIT_NOTE -> onSaveDebitNote(
                                    GstDebitNote(
                                        firmId = firm?.id.orEmpty(), vendorId = vendorId,
                                        vendorName = vendorName.trim(), vendorGstin = vendorGstin,
                                        vendorStateCode = vendorState, firmStateCode = firmState,
                                        isInterState = isInter, issueDate = date,
                                        reason = reason.trim(), lines = lines.toList()
                                    )
                                )
                            }
                        },
                        modifier = Modifier.weight(1.3f).testTag("gst_save_trader_entry_btn")
                    ) { Text("Save") }
                }
            }
        }
    }
}
