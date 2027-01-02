package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.model.BusinessProfile
import com.example.data.model.GstBillingSnapshot
import com.example.data.model.GstDebitNote
import com.example.data.model.GstDocument
import com.example.data.model.GstItem
import com.example.data.model.GstItemType
import com.example.data.model.GstParty
import com.example.data.model.GstPayment
import com.example.data.model.GstPaymentDirection
import com.example.data.model.GstPaymentMode
import com.example.data.model.GstPurchaseBill
import com.example.data.model.GstPurchaseOrder
import com.example.data.model.GstStockMoveType
import com.example.data.model.IndianStates
import com.example.data.model.PayrollFormatters
import com.example.ui.components.CategoryIconTile
import com.example.ui.components.CategoryTone
import com.example.ui.components.CompactEmptyState
import com.example.ui.theme.JetBrainsMono
import com.example.ui.viewmodel.GstKpiStats
import com.example.util.GstTaxEngine

@Composable
fun GstItemsTab(
    snapshot: GstBillingSnapshot,
    activeFirm: BusinessProfile?,
    isTrader: Boolean,
    isBusy: Boolean,
    onAddItem: () -> Unit,
    onEditItem: (GstItem) -> Unit,
    onDeleteItem: (GstItem) -> Unit,
    onAdjustStock: (String, Double, GstStockMoveType, String, String) -> Unit,
    onSavePo: (GstPurchaseOrder, () -> Unit) -> Unit = { _, done -> done() },
    onDeletePo: (GstPurchaseOrder) -> Unit = {},
    onConvertPo: (GstPurchaseOrder) -> Unit = {},
    onSavePurchase: (GstPurchaseBill, () -> Unit) -> Unit = { _, done -> done() },
    onDeletePurchase: (GstPurchaseBill) -> Unit = {},
    onSaveDebitNote: (GstDebitNote, () -> Unit) -> Unit = { _, done -> done() },
    onDeleteDebitNote: (GstDebitNote) -> Unit = {},
    onSyncFromInvoices: () -> Unit = {}
) {
    var subTab by remember(isTrader) { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var adjustingItem by remember { mutableStateOf<GstItem?>(null) }
    var historyItem by remember { mutableStateOf<GstItem?>(null) }
    var lowStockOnly by remember { mutableStateOf(false) }
    var activeTraderEntry by remember { mutableStateOf<TraderEntryMode?>(null) }

    val firmId = activeFirm?.id.orEmpty()
    val scopedItems = remember(snapshot.items, firmId, isTrader) {
        snapshot.items.filter { item ->
            val firmMatch = firmId.isBlank() || item.firmId == firmId
            if (!isTrader) firmMatch && item.type == GstItemType.SERVICE else firmMatch
        }
    }
    val valuation = remember(scopedItems, isTrader) {
        if (isTrader) GstTaxEngine.computeStockValuation(scopedItems) else null
    }
    val marginSummary = remember(scopedItems, isTrader) {
        if (isTrader) com.example.util.GstBridgeAndAging.computeCatalogMarginSummary(scopedItems) else null
    }
    val visibleItems = remember(scopedItems, lowStockOnly, search, isTrader) {
        val q = search.trim().lowercase()
        scopedItems.filter { item ->
            val lowOk = !isTrader || !lowStockOnly || item.isLowStock
            val qOk = q.isEmpty() || item.name.lowercase().contains(q) ||
                item.hsnSac.lowercase().contains(q) ||
                (isTrader && item.skuBarcode.lowercase().contains(q))
            lowOk && qOk
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Trader-only sub-navigation: Catalog | Purchases & POs | Debit Notes
        if (isTrader) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Catalog", "Purchases & POs", "Debit Notes").forEachIndexed { idx, lbl ->
                    FilterChip(
                        selected = subTab == idx,
                        onClick = { subTab = idx },
                        label = { Text(lbl, maxLines = 1) },
                        modifier = Modifier.testTag("gst_trader_subtab_$idx")
                    )
                }
            }
        }

        when {
            isTrader && subTab == 1 -> GstPurchasesPanel(
                purchaseOrders = snapshot.purchaseOrders.filter { firmId.isBlank() || it.firmId == firmId },
                purchases = snapshot.purchases.filter { firmId.isBlank() || it.firmId == firmId },
                onNewPo = { activeTraderEntry = TraderEntryMode.PURCHASE_ORDER },
                onNewPurchase = { activeTraderEntry = TraderEntryMode.PURCHASE_BILL },
                onConvertPo = onConvertPo,
                onDeletePo = onDeletePo,
                onDeletePurchase = onDeletePurchase
            )
            isTrader && subTab == 2 -> GstDebitNotesPanel(
                debitNotes = snapshot.debitNotes.filter { firmId.isBlank() || it.firmId == firmId },
                onNewDebitNote = { activeTraderEntry = TraderEntryMode.DEBIT_NOTE },
                onDeleteDebitNote = onDeleteDebitNote
            )
            scopedItems.isEmpty() -> {
                val hasDocsForFirm = snapshot.documents.any { firmId.isBlank() || it.firmId == firmId }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    CompactEmptyState(
                        icon = Icons.Rounded.Inventory2,
                        title = if (isTrader) "No products or materials yet" else "No services yet",
                        subtitle = if (hasDocsForFirm) {
                            "Existing invoices found for this firm. Tap below to auto-populate services/items from invoice lines."
                        } else if (isTrader) {
                            "Add stocked materials with secondary units, barcode/SKU, cost, and low-stock thresholds."
                        } else {
                            "Save recurring services with default rates and optional SAC codes for 1-tap invoicing."
                        },
                        tone = CategoryTone.SKY,
                        actionLabel = if (hasDocsForFirm) "Sync from Invoices" else (if (isTrader) "Add Item" else "Add Service"),
                        actionTestTag = "gst_empty_add_item",
                        onAction = if (hasDocsForFirm) onSyncFromInvoices else onAddItem
                    )
                }
            }
            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            placeholder = { Text(if (isTrader) "Search item name, HSN, or barcode" else "Search service name or SAC") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("gst_items_search")
                        )
                    }
                    if (isTrader && valuation != null && marginSummary != null) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                            Text("Stock Cost (${valuation.goodsCount})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(PayrollFormatters.formatInr(marginSummary.totalCostValue), style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono), fontWeight = FontWeight.Bold, maxLines = 1)
                                        }
                                    }
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                            Text("Avg Margin", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(
                                                if (marginSummary.pricedCount > 0) "${marginSummary.avgMarginPct}%" else "—",
                                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                                                fontWeight = FontWeight.Bold,
                                                color = if (marginSummary.avgMarginPct < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                            Text("Est. Profit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(PayrollFormatters.formatInr(marginSummary.totalPotentialProfit), style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono), fontWeight = FontWeight.Bold, maxLines = 1)
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Sale Value: ${PayrollFormatters.formatInr(marginSummary.totalRetailValue)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FilterChip(
                                        selected = lowStockOnly,
                                        onClick = { lowStockOnly = !lowStockOnly },
                                        label = { Text("Low Stock (${valuation.lowStockCount})") },
                                        modifier = Modifier.testTag("gst_low_stock_filter")
                                    )
                                }
                            }
                        }
                    }
                    items(visibleItems, key = { it.id }) { item ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { if (isTrader && item.type == GstItemType.GOODS) historyItem = item else onEditItem(item) }
                                .testTag("gst_item_card_${item.id}"),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                1.dp,
                                if (isTrader && item.isLowStock) MaterialTheme.colorScheme.error.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CategoryIconTile(
                                    icon = Icons.Rounded.Inventory2,
                                    tone = if (isTrader && item.isLowStock) CategoryTone.AMBER else if (item.type == GstItemType.GOODS) CategoryTone.SKY else CategoryTone.EMERALD,
                                    size = 40.dp, iconSize = 20.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val meta = buildList {
                                        if (item.hsnSac.isNotBlank()) add(item.hsnSac)
                                        if (item.gstRate > 0.0) add("GST ${item.gstRate.toString().removeSuffix(".0")}%")
                                        if (isTrader && item.skuBarcode.isNotBlank()) add("SKU ${item.skuBarcode}")
                                    }.joinToString(" · ")
                                    if (meta.isNotBlank()) {
                                        Text(meta, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    }
                                    if (isTrader && item.type == GstItemType.GOODS) {
                                        val altTxt = if (item.hasAltUnit) " (${item.altUnitStockLabel})" else ""
                                        Text(
                                            "Stock: ${item.currentStock.toString().removeSuffix(".0")} ${item.unit}$altTxt${if (item.isLowStock) " · LOW" else ""}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = if (item.isLowStock) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(PayrollFormatters.formatInr(item.salePrice), style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono), fontWeight = FontWeight.Bold)
                                    val margin = remember(item.salePrice, item.purchasePrice) { com.example.util.GstBridgeAndAging.computeItemMargin(item) }
                                    if (isTrader && margin.hasCost) {
                                        Text(
                                            "${if (margin.unitMargin >= 0) "+" else ""}${PayrollFormatters.formatInr(margin.unitMargin)} (${margin.marginPct}%)",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = if (margin.isNegative) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    } else if (item.unit.isNotBlank()) {
                                        Text("/ ${item.unit}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (isTrader && item.type == GstItemType.GOODS) {
                                    IconButton(onClick = { historyItem = item }) {
                                        Icon(Icons.Rounded.History, contentDescription = "Stock movement history", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { adjustingItem = item }) {
                                        Icon(Icons.Rounded.Tune, contentDescription = "Adjust stock", modifier = Modifier.size(18.dp))
                                    }
                                }
                                IconButton(onClick = { onEditItem(item) }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit item", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDeleteItem(item) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete item", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    historyItem?.let { item ->
        GstItemHistoryDialog(item = item, movements = snapshot.stockMovements, onDismiss = { historyItem = null })
    }

    activeTraderEntry?.let { mode ->
        GstTraderEntryDialog(
            mode = mode,
            firm = activeFirm,
            parties = snapshot.parties,
            items = scopedItems,
            isBusy = isBusy,
            onDismiss = { activeTraderEntry = null },
            onSavePo = { po -> onSavePo(po) { activeTraderEntry = null } },
            onSavePurchase = { bill -> onSavePurchase(bill) { activeTraderEntry = null } },
            onSaveDebitNote = { dn -> onSaveDebitNote(dn) { activeTraderEntry = null } }
        )
    }

    adjustingItem?.let { item ->
        var deltaText by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        var reason by remember { mutableStateOf(IndianStates.ADJUSTMENT_REASONS.first()) }
        var isIn by remember { mutableStateOf(false) }
        Dialog(onDismissRequest = { adjustingItem = null }) {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Adjust Stock — ${item.name}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = isIn, onClick = { isIn = true; reason = "Found / Surplus" }, label = { Text("Add (+)") })
                        FilterChip(selected = !isIn, onClick = { isIn = false; reason = "Damaged" }, label = { Text("Remove (-)") })
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IndianStates.ADJUSTMENT_REASONS.forEach { r ->
                            FilterChip(selected = reason == r, onClick = { reason = r }, label = { Text(r) })
                        }
                    }
                    OutlinedTextField(
                        value = deltaText,
                        onValueChange = { deltaText = it },
                        label = { Text("Quantity (${item.unit})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note / Ref") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { adjustingItem = null }, modifier = Modifier.weight(1f)) { Text("Cancel") }
                        Button(
                            onClick = {
                                val mag = deltaText.toDoubleOrNull() ?: 0.0
                                if (mag > 0) {
                                    val moveType = when {
                                        reason.startsWith("Damaged") -> GstStockMoveType.DAMAGED
                                        reason.startsWith("Lost") -> GstStockMoveType.LOST
                                        reason.startsWith("Found") -> GstStockMoveType.FOUND
                                        reason.startsWith("Opening") -> GstStockMoveType.OPENING
                                        isIn -> GstStockMoveType.PURCHASE_IN
                                        else -> GstStockMoveType.ADJUSTMENT
                                    }
                                    onAdjustStock(item.id, if (isIn) mag else -mag, moveType, note, reason)
                                    adjustingItem = null
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Update") }
                    }
                }
            }
        }
    }
}

@Composable
fun GstItemEditorDialog(
    initial: GstItem?,
    isTrader: Boolean,
    firmId: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (GstItem) -> Unit
) {
    var type by remember { mutableStateOf(initial?.type ?: if (isTrader) GstItemType.GOODS else GstItemType.SERVICE) }
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var hsnSac by remember { mutableStateOf(initial?.hsnSac.orEmpty()) }
    var unit by remember { mutableStateOf(initial?.unit ?: if (isTrader) "Pcs" else "Service") }
    var altUnit by remember { mutableStateOf(initial?.altUnit.orEmpty()) }
    var unitFactor by remember { mutableStateOf(if ((initial?.unitFactor ?: 1.0) > 1.0001) initial!!.unitFactor.toString().removeSuffix(".0") else "") }
    var skuBarcode by remember { mutableStateOf(initial?.skuBarcode.orEmpty()) }
    var salePrice by remember { mutableStateOf(if ((initial?.salePrice ?: 0.0) > 0) initial!!.salePrice.toString() else "") }
    var purchasePrice by remember { mutableStateOf(if ((initial?.purchasePrice ?: 0.0) > 0) initial!!.purchasePrice.toString() else "") }
    var gstRate by remember { mutableStateOf((initial?.gstRate ?: 0.0).toString().removeSuffix(".0")) }
    var openingStock by remember { mutableStateOf(if ((initial?.openingStock ?: 0.0) > 0) initial!!.openingStock.toString() else "") }
    var lowStock by remember { mutableStateOf((initial?.lowStockThreshold ?: 5.0).toString().removeSuffix(".0")) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (initial == null) (if (isTrader) "Add Product / Service" else "Add Service") else "Edit Item",
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold
                )
                if (isTrader) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GstItemType.entries.forEach { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label) })
                        }
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("gst_item_name_input"))
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Default Description") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("Base Unit") }, singleLine = true, modifier = Modifier.weight(0.9f))
                    OutlinedTextField(value = hsnSac, onValueChange = { hsnSac = it }, label = { Text(if (type == GstItemType.GOODS) "HSN" else "SAC") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = gstRate, onValueChange = { gstRate = it }, label = { Text("GST %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(0.75f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = salePrice, onValueChange = { salePrice = it }, label = { Text("Sale Price ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    if (isTrader) {
                        OutlinedTextField(value = purchasePrice, onValueChange = { purchasePrice = it }, label = { Text("Purchase ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
                if (isTrader && type == GstItemType.GOODS) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = altUnit, onValueChange = { altUnit = it }, label = { Text("Alt Unit (Box)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = unitFactor, onValueChange = { unitFactor = it }, label = { Text("Factor (e.g. 12)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = skuBarcode, onValueChange = { skuBarcode = it }, label = { Text("Barcode / SKU") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = openingStock, onValueChange = { openingStock = it }, label = { Text("Opening Stock") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = lowStock, onValueChange = { lowStock = it }, label = { Text("Low Alert Qty") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Cancel") }
                    Button(
                        onClick = {
                            onSave(
                                (initial ?: GstItem()).copy(
                                    firmId = initial?.firmId?.ifBlank { firmId } ?: firmId,
                                    type = if (isTrader) type else GstItemType.SERVICE,
                                    name = name.trim(),
                                    description = description.trim(),
                                    hsnSac = hsnSac.trim(),
                                    unit = unit.trim(),
                                    altUnit = if (isTrader && type == GstItemType.GOODS) altUnit.trim() else "",
                                    unitFactor = if (isTrader && type == GstItemType.GOODS) (unitFactor.toDoubleOrNull() ?: 1.0).coerceAtLeast(1.0) else 1.0,
                                    skuBarcode = if (isTrader) skuBarcode.trim() else "",
                                    salePrice = salePrice.toDoubleOrNull() ?: 0.0,
                                    purchasePrice = if (isTrader) (purchasePrice.toDoubleOrNull() ?: 0.0) else 0.0,
                                    gstRate = (gstRate.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 28.0),
                                    openingStock = if (isTrader && type == GstItemType.GOODS) (openingStock.toDoubleOrNull() ?: 0.0) else 0.0,
                                    lowStockThreshold = if (isTrader && type == GstItemType.GOODS) (lowStock.toDoubleOrNull() ?: 5.0) else 0.0
                                )
                            )
                        },
                        enabled = !isBusy && name.isNotBlank(),
                        modifier = Modifier.weight(1f).testTag("gst_save_item_btn")
                    ) { Text("Save") }
                }
            }
        }
    }
}

@Composable
fun GstPaymentsTab(
    snapshot: GstBillingSnapshot,
    kpis: GstKpiStats,
    activeFirmId: String = "",
    onRecordPayment: () -> Unit,
    onDeletePayment: (GstPayment) -> Unit,
    onSendOverdueReminder: (GstDocument) -> Unit = {}
) {
    var selectedBucket by remember { mutableStateOf<String?>(null) }
    val firmPayments = remember(snapshot.payments, activeFirmId) {
        if (activeFirmId.isBlank()) snapshot.payments else snapshot.payments.filter { it.firmId == activeFirmId }
    }
    val firmDocs = remember(snapshot.documents, activeFirmId) {
        if (activeFirmId.isBlank()) snapshot.documents else snapshot.documents.filter { it.firmId == activeFirmId }
    }
    val today = remember { PayrollFormatters.todayIso() }
    val overdueRows = remember(firmDocs, today) {
        com.example.util.GstBridgeAndAging.overdueDocsWithDays(firmDocs, today)
    }
    val filteredOverdue = remember(overdueRows, selectedBucket) {
        if (selectedBucket == null) overdueRows else overdueRows.filter { it.bucketKey == selectedBucket }
    }
    val (openingBank, openingCash) = remember(snapshot.settings, activeFirmId) {
        if (activeFirmId.isNotBlank()) {
            val fs = snapshot.settings.byFirm[activeFirmId]
            GstTaxEngine.round2(fs?.openingBankBalance ?: 0.0) to GstTaxEngine.round2(fs?.openingCashBalance ?: 0.0)
        } else {
            GstTaxEngine.round2(snapshot.settings.byFirm.values.sumOf { it.openingBankBalance }) to
                GstTaxEngine.round2(snapshot.settings.byFirm.values.sumOf { it.openingCashBalance })
        }
    }
    val (bankIn, bankOut, cashIn, cashOut) = remember(firmPayments) {
        var bIn = 0.0; var bOut = 0.0; var cIn = 0.0; var cOut = 0.0
        firmPayments.forEach { p ->
            val isCash = p.mode == GstPaymentMode.CASH
            if (p.direction == GstPaymentDirection.RECEIPT_IN) {
                if (isCash) cIn += p.amount else bIn += p.amount
            } else {
                if (isCash) cOut += p.amount else bOut += p.amount
            }
        }
        listOf(bIn, bOut, cIn, cOut)
    }
    val closingBank = GstTaxEngine.round2(openingBank + bankIn - bankOut)
    val closingCash = GstTaxEngine.round2(openingCash + cashIn - cashOut)

    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AgingMiniCard("Bank Balance", closingBank, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            AgingMiniCard("Cash Balance", closingCash, MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AgingMiniCard(
                "0–30d", kpis.aging0To30, MaterialTheme.colorScheme.primary,
                Modifier.weight(1f).clickable { selectedBucket = if (selectedBucket == "0_30") null else "0_30" }.testTag("aging_bucket_0_30"),
                selected = selectedBucket == "0_30"
            )
            AgingMiniCard(
                "31–60d", kpis.aging31To60, MaterialTheme.colorScheme.tertiary,
                Modifier.weight(1f).clickable { selectedBucket = if (selectedBucket == "31_60") null else "31_60" }.testTag("aging_bucket_31_60"),
                selected = selectedBucket == "31_60"
            )
            AgingMiniCard(
                "61–90d", kpis.aging61To90, MaterialTheme.colorScheme.secondary,
                Modifier.weight(1f).clickable { selectedBucket = if (selectedBucket == "61_90") null else "61_90" }.testTag("aging_bucket_61_90"),
                selected = selectedBucket == "61_90"
            )
            AgingMiniCard(
                "90+d", kpis.aging90Plus, MaterialTheme.colorScheme.error,
                Modifier.weight(1f).clickable { selectedBucket = if (selectedBucket == "90_plus") null else "90_plus" }.testTag("aging_bucket_90_plus"),
                selected = selectedBucket == "90_plus"
            )
        }
        if (filteredOverdue.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Overdue Follow-Up (${filteredOverdue.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                    filteredOverdue.take(4).forEach { row ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${row.doc.partyName} · ${row.doc.docNumber.ifBlank { row.doc.docType.shortLabel }}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${row.overdueDays}d overdue · ${PayrollFormatters.formatInr(row.balanceDue)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            IconButton(
                                onClick = { onSendOverdueReminder(row.doc) },
                                modifier = Modifier.testTag("overdue_remind_btn_${row.doc.id}")
                            ) {
                                Icon(Icons.Rounded.Chat, contentDescription = "Send WhatsApp UPI reminder", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }

        if (firmPayments.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.TopCenter) {
                CompactEmptyState(
                    icon = Icons.Rounded.Payments,
                    title = "No payments logged for this firm",
                    subtitle = "Record incoming customer receipts or vendor payments to update invoice balances and ledgers automatically.",
                    tone = CategoryTone.EMERALD,
                    actionLabel = "Record Payment",
                    actionTestTag = "gst_empty_record_pay",
                    onAction = onRecordPayment
                )
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 88.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(firmPayments, key = { it.id }) { p ->
                    val isIn = p.direction == GstPaymentDirection.RECEIPT_IN
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CategoryIconTile(icon = Icons.Rounded.Payments, tone = if (isIn) CategoryTone.EMERALD else CategoryTone.ROSE, size = 38.dp, iconSize = 19.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.partyName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${GstTaxEngine.formatDisplayDate(p.paymentDate)} · ${p.mode.label}${if (p.docNumber.isNotBlank()) " · ${p.docNumber}" else ""}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                "${if (isIn) "+" else "-"}${PayrollFormatters.formatInr(p.amount)}",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                color = if (isIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(onClick = { onDeletePayment(p) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete payment", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AgingMiniCard(
    label: String,
    amount: Double,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    selected: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accent.copy(alpha = 0.16f) else accent.copy(alpha = 0.08f),
        border = BorderStroke(if (selected) 2.dp else 1.dp, accent.copy(alpha = if (selected) 0.7f else 0.25f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(PayrollFormatters.formatInr(amount), style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
fun GstPaymentDialog(
    parties: List<GstParty>,
    documents: List<GstDocument>,
    prefillDoc: GstDocument?,
    defaultFirmId: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (GstPayment) -> Unit
) {
    var direction by remember { mutableStateOf(GstPaymentDirection.RECEIPT_IN) }
    var partyId by remember { mutableStateOf(prefillDoc?.partyId.orEmpty()) }
    var partyName by remember { mutableStateOf(prefillDoc?.partyName.orEmpty()) }
    var docId by remember { mutableStateOf(prefillDoc?.id.orEmpty()) }
    var docNumber by remember { mutableStateOf(prefillDoc?.docNumber.orEmpty()) }
    var amount by remember { mutableStateOf(prefillDoc?.balanceDue?.takeIf { it > 0.5 }?.toString().orEmpty()) }
    var mode by remember { mutableStateOf(GstPaymentMode.BANK_NEFT) }
    var refNo by remember { mutableStateOf("") }
    var payDate by remember { mutableStateOf(PayrollFormatters.todayIso()) }
    var partyMenu by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Record Payment", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GstPaymentDirection.entries.forEach { d ->
                        FilterChip(selected = direction == d, onClick = { direction = d }, label = { Text(d.label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = partyName, onValueChange = { partyName = it }, label = { Text("Party *") }, singleLine = true, modifier = Modifier.weight(1f))
                    Box {
                        OutlinedButton(onClick = { partyMenu = true }, modifier = Modifier.height(54.dp)) { Text("Pick") }
                        DropdownMenu(expanded = partyMenu, onDismissRequest = { partyMenu = false }) {
                            val scopedParties = if (defaultFirmId.isBlank()) parties else parties.filter { it.firmId == defaultFirmId }
                            if (scopedParties.isEmpty()) {
                                DropdownMenuItem(text = { Text("No parties for this firm") }, onClick = { partyMenu = false })
                            } else {
                                scopedParties.forEach { p ->
                                    DropdownMenuItem(text = { Text(p.name) }, onClick = { partyId = p.id; partyName = p.name; partyMenu = false })
                                }
                            }
                        }
                    }
                }
                if (docNumber.isNotBlank()) {
                    Text("Linked Invoice: $docNumber", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = MaterialTheme.colorScheme.primary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("Amount ₹ *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f).testTag("gst_pay_amount_input"))
                    OutlinedTextField(value = payDate, onValueChange = { payDate = it }, label = { Text("Date") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GstPaymentMode.entries.forEach { m ->
                        FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.label.substringBefore(" ")) })
                    }
                }
                OutlinedTextField(value = refNo, onValueChange = { refNo = it }, label = { Text("UTR / Cheque / Ref No.") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                val enteredAmt = amount.toDoubleOrNull() ?: 0.0
                val isOverpay = prefillDoc != null && direction == GstPaymentDirection.RECEIPT_IN && enteredAmt > prefillDoc.balanceDue + 0.5
                if (isOverpay) {
                    Text(
                        "Overpayment: extra ${PayrollFormatters.formatInr(enteredAmt - prefillDoc!!.balanceDue)} remains as advance credit in party ledger.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Cancel") }
                    Button(
                        onClick = {
                            if (enteredAmt > 0 && partyName.isNotBlank()) {
                                onSave(
                                    GstPayment(
                                        partyId = partyId, partyName = partyName.trim(), docId = docId, docNumber = docNumber,
                                        firmId = prefillDoc?.firmId ?: defaultFirmId, direction = direction, amount = enteredAmt,
                                        mode = mode, referenceNo = refNo.trim(), paymentDate = payDate.trim()
                                    )
                                )
                            }
                        },
                        enabled = !isBusy && enteredAmt > 0 && partyName.isNotBlank(),
                        modifier = Modifier.weight(1f).testTag("gst_save_payment_btn")
                    ) { Text(if (isOverpay) "Save Anyway" else "Save") }
                }
            }
        }
    }
}
