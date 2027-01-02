package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.model.GstBillingSnapshot
import com.example.data.model.GstParty
import com.example.data.model.GstPartyType
import com.example.data.model.IndianStates
import com.example.data.model.PartyLedgerSummary
import com.example.data.model.PayrollFormatters
import com.example.ui.components.CategoryIconTile
import com.example.ui.components.CategoryTone
import com.example.ui.components.CompactEmptyState
import com.example.ui.theme.JetBrainsMono
import com.example.util.GstTaxEngine

@Composable
fun GstPartiesTab(
    snapshot: GstBillingSnapshot,
    activeFirmId: String = "",
    firmName: String,
    onAddParty: () -> Unit,
    onEditParty: (GstParty) -> Unit,
    onDeleteParty: (GstParty) -> Unit,
    onShareStatementPdf: (GstParty) -> Unit,
    onWhatsAppReminder: (GstParty, Double) -> Unit,
    onSyncFromInvoices: () -> Unit = {}
) {
    var typeFilter by remember { mutableStateOf<GstPartyType?>(null) }
    var ledgerParty by remember { mutableStateOf<GstParty?>(null) }

    val firmParties = remember(snapshot.parties, activeFirmId) {
        if (activeFirmId.isBlank()) snapshot.parties else snapshot.parties.filter { it.firmId == activeFirmId }
    }
    val firmDocs = remember(snapshot.documents, activeFirmId) {
        if (activeFirmId.isBlank()) snapshot.documents else snapshot.documents.filter { it.firmId == activeFirmId }
    }
    val firmPayments = remember(snapshot.payments, activeFirmId) {
        if (activeFirmId.isBlank()) snapshot.payments else snapshot.payments.filter { it.firmId == activeFirmId }
    }
    val firmPurchases = remember(snapshot.purchases, activeFirmId) {
        if (activeFirmId.isBlank()) snapshot.purchases else snapshot.purchases.filter { it.firmId == activeFirmId }
    }
    val firmDebitNotes = remember(snapshot.debitNotes, activeFirmId) {
        if (activeFirmId.isBlank()) snapshot.debitNotes else snapshot.debitNotes.filter { it.firmId == activeFirmId }
    }
    val filtered = remember(firmParties, typeFilter) {
        firmParties.filter { typeFilter == null || it.type == typeFilter }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(selected = typeFilter == null, onClick = { typeFilter = null }, label = { Text("All (${firmParties.size})") })
            FilterChip(
                selected = typeFilter == GstPartyType.CUSTOMER,
                onClick = { typeFilter = GstPartyType.CUSTOMER },
                label = { Text("Customers") }
            )
            FilterChip(
                selected = typeFilter == GstPartyType.VENDOR,
                onClick = { typeFilter = GstPartyType.VENDOR },
                label = { Text("Vendors") }
            )
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(androidx.compose.foundation.rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CompactEmptyState(
                        icon = Icons.Rounded.Group,
                        title = "No customers or vendors yet",
                        subtitle = if (firmDocs.isNotEmpty()) {
                            "Found ${firmDocs.size} invoice(s) for this firm. Tap below to auto-populate parties from them."
                        } else {
                            "Save client GSTINs, state codes, and opening balances to auto-fill invoices and view live account ledgers."
                        },
                        tone = CategoryTone.INDIGO,
                        actionLabel = if (firmDocs.isNotEmpty()) "Sync Parties from Invoices" else "Add Party",
                        actionTestTag = "gst_empty_add_party",
                        onAction = if (firmDocs.isNotEmpty()) onSyncFromInvoices else onAddParty
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { party ->
                    val ledger = remember(party, firmDocs, firmPayments, firmPurchases, firmDebitNotes) {
                        GstTaxEngine.computePartyLedger(party, firmDocs, firmPayments, firmPurchases, firmDebitNotes)
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { ledgerParty = party }
                            .testTag("gst_party_card_${party.id}"),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CategoryIconTile(
                                icon = Icons.Rounded.AccountBalanceWallet,
                                tone = if (party.type == GstPartyType.CUSTOMER) CategoryTone.EMERALD else CategoryTone.INDIGO,
                                size = 40.dp,
                                iconSize = 20.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(party.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val todayIso = remember { PayrollFormatters.todayIso() }
                                val maxOverdue = remember(party, firmDocs, todayIso) {
                                    firmDocs
                                        .filter { (it.partyId == party.id || it.partyName.equals(party.name, true)) && it.docType.tracksPayment && it.balanceDue > 0.5 && it.status != com.example.data.model.GstDocStatus.DRAFT && it.status != com.example.data.model.GstDocStatus.CANCELLED }
                                        .maxOfOrNull { GstTaxEngine.exactDaysBetween(it.dueDate.ifBlank { it.issueDate }, todayIso) }
                                        ?.coerceAtLeast(0L) ?: 0L
                                }
                                Text(
                                    "${party.type.label}${if (party.gstin.isNotBlank()) " · ${party.gstin}" else " · ${IndianStates.nameForCode(party.stateCode)}"}${if (maxOverdue > 0L) " · ${maxOverdue}d overdue" else ""}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = if (maxOverdue > 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    PayrollFormatters.formatInr(kotlin.math.abs(ledger.closingBalance)),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                    fontWeight = FontWeight.Bold,
                                    color = if (ledger.closingBalance > 0.5) Color(0xFFD97706) else Color(0xFF059669)
                                )
                                Text(
                                    if (ledger.closingBalance > 0.5) "Receivable" else if (ledger.closingBalance < -0.5) "Payable/Adv" else "Settled",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onEditParty(party) }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit party", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    ledgerParty?.let { party ->
        val summary = remember(party, firmDocs, firmPayments, firmPurchases, firmDebitNotes) {
            GstTaxEngine.computePartyLedger(party, firmDocs, firmPayments, firmPurchases, firmDebitNotes)
        }
        GstPartyLedgerDialog(
            ledger = summary,
            firmName = firmName,
            onDismiss = { ledgerParty = null },
            onSharePdf = { onShareStatementPdf(party) },
            onWhatsApp = { onWhatsAppReminder(party, summary.closingBalance.coerceAtLeast(0.0)) },
            onDeleteParty = {
                onDeleteParty(party)
                ledgerParty = null
            }
        )
    }
}

@Composable
private fun GstPartyLedgerDialog(
    ledger: PartyLedgerSummary,
    firmName: String,
    onDismiss: () -> Unit,
    onSharePdf: () -> Unit,
    onWhatsApp: () -> Unit,
    onDeleteParty: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().heightIn(max = 620.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(ledger.party.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Statement · Closing: ${PayrollFormatters.formatInr(kotlin.math.abs(ledger.closingBalance))} ${if (ledger.closingBalance >= 0) "Dr" else "Cr"}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close ledger") }
                }
                HorizontalDivider()
                Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (ledger.entries.isEmpty()) {
                        Text("No transactions recorded yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        ledger.entries.forEach { e ->
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(e.refNumber, style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono), fontWeight = FontWeight.Bold)
                                    Text("${e.date} · ${e.description}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        if (e.debit > 0) "+${PayrollFormatters.formatInr(e.debit)}" else "-${PayrollFormatters.formatInr(e.credit)}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                        color = if (e.debit > 0) Color(0xFFD97706) else Color(0xFF059669),
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text("Bal ${PayrollFormatters.formatInr(e.runningBalance)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onSharePdf, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("PDF")
                    }
                    if (ledger.closingBalance > 0.5) {
                        Button(onClick = onWhatsApp, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Remind (UPI)")
                        }
                    }
                    IconButton(onClick = onDeleteParty) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete party", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
fun GstPartyEditorDialog(
    initial: GstParty?,
    firmId: String = "",
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (GstParty) -> Unit
) {
    var type by remember { mutableStateOf(initial?.type ?: GstPartyType.CUSTOMER) }
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var gstin by remember { mutableStateOf(initial?.gstin.orEmpty()) }
    var stateCode by remember { mutableStateOf(initial?.stateCode ?: "27") }
    var phone by remember { mutableStateOf(initial?.phone.orEmpty()) }
    var email by remember { mutableStateOf(initial?.email.orEmpty()) }
    var address by remember { mutableStateOf(initial?.address.orEmpty()) }
    var openingBal by remember { mutableStateOf(if ((initial?.openingBalance ?: 0.0) > 0) initial!!.openingBalance.toString() else "") }
    var openingIsDebit by remember { mutableStateOf(initial?.openingIsDebit ?: true) }
    var stateMenu by remember { mutableStateOf(false) }
    val gstinCheck = remember(gstin) { GstTaxEngine.validateGstin(gstin) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
            Column(
                modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(if (initial == null) "Add Party" else "Edit Party", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GstPartyType.entries.forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label) })
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Party Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("gst_party_name_input"))
                OutlinedTextField(
                    value = gstin,
                    onValueChange = {
                        val up = it.uppercase().take(15)
                        gstin = up
                        if (up.length >= 2 && up.take(2).all { c -> c.isDigit() }) stateCode = up.take(2)
                    },
                    label = { Text("GSTIN (Optional)") },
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
                    modifier = Modifier.fillMaxWidth()
                )
                Box {
                    OutlinedTextField(value = IndianStates.labelForCode(stateCode), onValueChange = {}, readOnly = true, enabled = false, label = { Text("State") }, modifier = Modifier.fillMaxWidth())
                    Box(modifier = Modifier.matchParentSize().clickable { stateMenu = true })
                    DropdownMenu(expanded = stateMenu, onDismissRequest = { stateMenu = false }) {
                        IndianStates.ALL.forEach { s ->
                            DropdownMenuItem(text = { Text("${s.code} - ${s.name}") }, onClick = { stateCode = s.code; stateMenu = false })
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        value = openingBal,
                        onValueChange = { openingBal = it },
                        label = { Text("Opening ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = openingIsDebit, onClick = { openingIsDebit = true }, label = { Text("Dr (Receivable)") })
                    FilterChip(selected = !openingIsDebit, onClick = { openingIsDebit = false }, label = { Text("Cr (Payable/Adv)") })
                }
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Billing Address") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Cancel") }
                    Button(
                        onClick = {
                            onSave(
                                (initial ?: GstParty()).copy(
                                    firmId = initial?.firmId?.ifBlank { firmId } ?: firmId,
                                    type = type,
                                    name = name.trim(),
                                    gstin = gstin.trim().uppercase(),
                                    stateCode = stateCode,
                                    phone = phone.trim(),
                                    email = email.trim(),
                                    address = address.trim(),
                                    openingBalance = openingBal.toDoubleOrNull() ?: 0.0,
                                    openingIsDebit = openingIsDebit
                                )
                            )
                        },
                        enabled = !isBusy && gstinCheck.valid && name.isNotBlank(),
                        modifier = Modifier.weight(1f).testTag("gst_save_party_btn")
                    ) { Text("Save") }
                }
            }
        }
    }
}
