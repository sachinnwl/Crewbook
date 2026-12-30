package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.Employee
import com.example.data.model.GstDocument
import com.example.data.model.GstItem
import com.example.data.model.GstParty
import com.example.data.model.PayrollFormatters
import com.example.ui.navigation.Routes

data class QuickJumpEntry(
    val id: String,
    val group: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val icon: ImageVector,
    val tone: CategoryTone,
    val searchText: String,
    val onSelect: () -> Unit
)

/**
 * Flagship Android Quick Jump Command Palette (mirrors Desktop Cmd/Ctrl+K).
 * Searches Quick Actions, Modules, Crew Directory, Sites, and GST Invoices/Parties/Items.
 */
@Composable
fun QuickJumpPaletteDialog(
    employees: List<Employee>,
    sites: List<String>,
    gstDocs: List<GstDocument>,
    gstParties: List<GstParty>,
    gstItems: List<GstItem>,
    onNavigate: (String) -> Unit,
    onOpenEmployee: (String) -> Unit,
    onOpenAddEmployee: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberCrewBookHaptics()
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    val entries = remember(query, employees, sites, gstDocs, gstParties, gstItems) {
        val q = query.trim().lowercase()
        val all = mutableListOf<QuickJumpEntry>()

        // Quick Actions
        all += QuickJumpEntry(
            id = "act_add_worker", group = "Quick Actions",
            title = "Add New Worker", subtitle = "Open onboarding form immediately",
            badge = "Action", icon = Icons.Rounded.PersonAdd, tone = CategoryTone.INDIGO,
            searchText = "add new worker onboard employee hire",
            onSelect = { onDismiss(); onOpenAddEmployee() }
        )
        all += QuickJumpEntry(
            id = "act_gst", group = "Quick Actions",
            title = "New GST Invoice / Quotation", subtitle = "Open GST Billing & Inventory",
            badge = "Action", icon = Icons.Rounded.ReceiptLong, tone = CategoryTone.AMBER,
            searchText = "new gst tax invoice quotation bill of supply credit note challan billing",
            onSelect = { onDismiss(); onNavigate(Routes.GST_BILLING) }
        )
        all += QuickJumpEntry(
            id = "act_sheets", group = "Quick Actions",
            title = "Run Monthly Salary Sheet", subtitle = "Actual & Compliance wage sheets",
            badge = "Action", icon = Icons.Rounded.Assessment, tone = CategoryTone.EMERALD,
            searchText = "run generate salary sheet payroll wages",
            onSelect = { onDismiss(); onNavigate(Routes.SHEETS) }
        )
        all += QuickJumpEntry(
            id = "act_adv", group = "Quick Actions",
            title = "Record Advance / Payout", subtitle = "Worker advances and deductions",
            badge = "Action", icon = Icons.Rounded.Payments, tone = CategoryTone.SKY,
            searchText = "record advance payout deduction",
            onSelect = { onDismiss(); onNavigate(Routes.ADVANCES) }
        )

        // Modules
        val modules = listOf(
            Triple(Routes.DASHBOARD, "Executive Home", Icons.Rounded.Home to CategoryTone.EMERALD),
            Triple(Routes.EMPLOYEES, "Crew Directory", Icons.Rounded.Groups to CategoryTone.INDIGO),
            Triple(Routes.SHEETS, "Salary Sheets", Icons.Rounded.Assessment to CategoryTone.EMERALD),
            Triple(Routes.SLIPS, "Salary Slips", Icons.Rounded.Description to CategoryTone.EMERALD),
            Triple(Routes.GST_BILLING, "GST Billing & Inventory", Icons.Rounded.ReceiptLong to CategoryTone.AMBER),
            Triple(Routes.SITE_COMMAND, "Site Command Center", Icons.Rounded.LocationCity to CategoryTone.SKY),
            Triple(Routes.HIRING_BOARD, "Client Hiring Board", Icons.Rounded.WorkOutline to CategoryTone.INDIGO),
            Triple(Routes.HR_LETTERS, "HR Letters & Gate Passes", Icons.Rounded.Badge to CategoryTone.INDIGO),
            Triple(Routes.BANK_PAYOUT, "Bank NEFT Payout", Icons.Rounded.AccountBalance to CategoryTone.EMERALD),
            Triple(Routes.RA_BILLS, "Client RA Bills", Icons.Rounded.Description to CategoryTone.AMBER),
            Triple(Routes.SITE_PROFIT, "Site Expenses & Profit", Icons.Rounded.Assessment to CategoryTone.EMERALD),
            Triple(Routes.COMPLIANCE_VAULT, "Compliance Vault", Icons.Rounded.Shield to CategoryTone.AMBER),
            Triple(Routes.CHALLAN, "Statutory Challan", Icons.Rounded.Shield to CategoryTone.AMBER),
            Triple(Routes.SETTINGS, "More & Settings", Icons.Rounded.Settings to CategoryTone.SLATE)
        )
        modules.forEach { (route, label, iconTone) ->
            all += QuickJumpEntry(
                id = "mod_$route", group = "Modules",
                title = label, subtitle = "Open module",
                badge = "Open", icon = iconTone.first, tone = iconTone.second,
                searchText = "$label $route",
                onSelect = { onDismiss(); onNavigate(route) }
            )
        }

        if (q.isNotBlank()) {
            employees.filter {
                "${it.fullName} ${it.empCode} ${it.siteLocation} ${it.designation} ${it.mobileNumber}".lowercase().contains(q)
            }.take(8).forEach { emp ->
                val sub = listOfNotNull(
                    emp.empCode.takeIf { it.isNotBlank() },
                    emp.siteLocation.takeIf { it.isNotBlank() },
                    emp.designation.takeIf { it.isNotBlank() }
                ).joinToString(" • ").ifBlank { "Worker profile" }
                all += QuickJumpEntry(
                    id = "emp_${emp.id}", group = "Crew Directory",
                    title = emp.fullName, subtitle = sub,
                    badge = "Worker", icon = Icons.Rounded.Groups, tone = CategoryTone.INDIGO,
                    searchText = "$q",
                    onSelect = { onDismiss(); onOpenEmployee(emp.id) }
                )
            }

            sites.filter { it.lowercase().contains(q) }.take(5).forEach { st ->
                all += QuickJumpEntry(
                    id = "site_$st", group = "Sites",
                    title = st, subtitle = "Open Site Command Center",
                    badge = "Site", icon = Icons.Rounded.LocationCity, tone = CategoryTone.SKY,
                    searchText = "$q",
                    onSelect = { onDismiss(); onNavigate(Routes.SITE_COMMAND) }
                )
            }

            gstDocs.filter {
                "${it.docNumber} ${it.partyName} ${it.docType.label}".lowercase().contains(q)
            }.take(6).forEach { doc ->
                all += QuickJumpEntry(
                    id = "gst_doc_${doc.id}", group = "GST Documents",
                    title = doc.docNumber.ifBlank { doc.docType.label },
                    subtitle = "${doc.partyName} • ${PayrollFormatters.formatInr(doc.grandTotal)}",
                    badge = doc.docType.shortLabel, icon = Icons.Rounded.ReceiptLong, tone = CategoryTone.AMBER,
                    searchText = "$q",
                    onSelect = { onDismiss(); onNavigate(Routes.GST_BILLING) }
                )
            }

            gstParties.filter {
                "${it.name} ${it.gstin} ${it.phone}".lowercase().contains(q)
            }.take(5).forEach { party ->
                all += QuickJumpEntry(
                    id = "gst_pty_${party.id}", group = "GST Parties",
                    title = party.name,
                    subtitle = listOfNotNull(party.type.name, party.gstin.takeIf { it.isNotBlank() } ?: party.phone.takeIf { it.isNotBlank() }).joinToString(" • "),
                    badge = "Party", icon = Icons.Rounded.Groups, tone = CategoryTone.AMBER,
                    searchText = "$q",
                    onSelect = { onDismiss(); onNavigate(Routes.GST_BILLING) }
                )
            }

            gstItems.filter {
                "${it.name} ${it.hsnSac} ${it.description}".lowercase().contains(q)
            }.take(5).forEach { item ->
                all += QuickJumpEntry(
                    id = "gst_itm_${item.id}", group = "GST Items & Stock",
                    title = item.name,
                    subtitle = "HSN ${item.hsnSac.ifBlank { "—" }} • ${PayrollFormatters.formatInr(item.salePrice)}",
                    badge = "Item", icon = Icons.Rounded.Inventory2, tone = CategoryTone.AMBER,
                    searchText = "$q",
                    onSelect = { onDismiss(); onNavigate(Routes.GST_BILLING) }
                )
            }
        }

        val filtered = if (q.isBlank()) {
            all.filter { it.group == "Quick Actions" || it.group == "Modules" }.take(12)
        } else {
            all.filter { it.searchText.contains(q) }
        }
        filtered
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 580.dp)
                .testTag("quick_jump_dialog")
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        placeholder = { Text("Jump to module, worker, site, or GST invoice…") },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                            .testTag("quick_jump_input")
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("quick_jump_close")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close quick jump")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                if (entries.isEmpty()) {
                    CompactEmptyState(
                        icon = Icons.Rounded.Search,
                        title = "No matching results",
                        subtitle = "Try searching for a worker name, site, module, or invoice number.",
                        tone = CategoryTone.SLATE,
                        actionLabel = "Clear Search",
                        onAction = { query = "" },
                        modifier = Modifier.padding(16.dp)
                    )
                } else {
                    val grouped = remember(entries) { entries.groupBy { it.group } }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                    ) {
                        grouped.forEach { (group, groupItems) ->
                            item(key = "hdr_$group") {
                                Text(
                                    text = group.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                )
                            }
                            items(groupItems, key = { it.id }) { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                        .clickable {
                                            haptics.tap()
                                            entry.onSelect()
                                        }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                        .testTag("qj_item_${entry.id}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CategoryIconTile(
                                        icon = entry.icon,
                                        tone = entry.tone,
                                        size = 38.dp,
                                        iconSize = 18.dp,
                                        cornerRadius = 10.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = entry.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text(
                                            text = entry.badge,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
