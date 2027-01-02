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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.GstFirmSettings
import com.example.data.model.PayrollFormatters
import com.example.ui.theme.JetBrainsMono
import com.example.util.CrewBookRuleEngine
import com.example.util.GroupPnlSummary
import com.example.util.GstrItcSummary
import com.example.util.OwnerCalendarItem

/** Consolidated 3-Firm Group P&L & Cash View shown on Owner Cockpit when All Firms is selected. */
@Composable
fun GroupPnlOverviewCard(
    summary: GroupPnlSummary,
    onSelectFirm: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (summary.rows.size < 2) return
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("group_pnl_card"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Group P&L & Cash (All Firms)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("Tap any firm to isolate its data & books", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                    Text(
                        text = "${summary.rows.size} Firms",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GroupMiniMetric("Total Billed", PayrollFormatters.formatInr(summary.totalBilledFy), Modifier.weight(1f))
                GroupMiniMetric("Collected", PayrollFormatters.formatInr(summary.totalCollected), Modifier.weight(1f))
                GroupMiniMetric("Net Cash", PayrollFormatters.formatInr(summary.totalNetCash), Modifier.weight(1f), highlightNegative = summary.totalNetCash < 0.0)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            summary.rows.forEach { r ->
                val dotColor = when (r.health) {
                    "ROSE" -> MaterialTheme.colorScheme.error
                    "AMBER" -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.primary
                }
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable { onSelectFirm(r.firmId) }.testTag("group_firm_row_${r.firmId}"),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(dotColor))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(r.firmName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Surface(shape = RoundedCornerShape(6.dp), color = if (r.isTrader) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer) {
                                    Text(
                                        text = if (r.isTrader) "TRADER" else "SERVICE",
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (r.isTrader) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                            Text(
                                text = if (r.isTrader) {
                                    "Overdue ${PayrollFormatters.formatInr(r.overdueAmount)} · ${r.lowStockCount} low stock"
                                } else {
                                    "Crew ${r.activeCrewCount} · Payroll ${PayrollFormatters.formatInr(r.payrollOut)} · Overdue ${PayrollFormatters.formatInr(r.overdueAmount)}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = PayrollFormatters.formatInr(r.billedFy),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupMiniMetric(label: String, value: String, modifier: Modifier = Modifier, highlightNegative: Boolean = false) {
    Surface(modifier = modifier, shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(modifier = Modifier.padding(8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                color = if (highlightNegative) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Smart Monthly Workflow & Statutory Calendar (24th–23rd cycle, 1st/3rd consultant handoff, 5th client pay, 7th salary, 11th/15th/20th returns — no TDS deposit). */
@Composable
fun MonthlyOwnerCalendarCard(
    monthLabel: String,
    items: List<OwnerCalendarItem>,
    onToggleDone: (String) -> Unit,
    cycleLabel: String = "",
    openTasksCount: Int = 0,
    onOpenTasks: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val doneCount = items.count { it.status == "DONE" }
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("owner_statutory_calendar"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Monthly Cycle & Filing · $monthLabel", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (cycleLabel.isNotBlank()) {
                        Text("Service cycle: $cycleLabel · Payout: 7th", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text("$doneCount/${items.size} done", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
            }
            if (onOpenTasks != null) {
                OutlinedButton(
                    onClick = onOpenTasks,
                    modifier = Modifier.fillMaxWidth().testTag("open_owner_tasks_btn")
                ) {
                    Text(if (openTasksCount > 0) "Tasks & Sound Alerts ($openTasksCount open)" else "Tasks & Sound Alerts")
                }
            }
            items.forEach { it ->
                val isDone = it.status == "DONE"
                val badgeColor = when (it.status) {
                    "DONE" -> MaterialTheme.colorScheme.primaryContainer
                    "OVERDUE" -> MaterialTheme.colorScheme.errorContainer
                    "DUE_SOON" -> MaterialTheme.colorScheme.tertiaryContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                }
                val badgeText = when (it.status) {
                    "DONE" -> "Done"
                    "OVERDUE" -> "${-it.daysLeft}d late"
                    "DUE_SOON" -> if (it.daysLeft == 0L) "Today" else "In ${it.daysLeft}d"
                    else -> "${it.dayOfMonth}th"
                }
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onToggleDone(it.key) }.padding(vertical = 4.dp).testTag("cal_item_${it.key}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (isDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = if (isDone) "Done" else "Mark done",
                        tint = if (isDone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(it.title, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                    Surface(shape = RoundedCornerShape(8.dp), color = badgeColor) {
                        Text(badgeText, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }
        }
    }
}

/** Editable GST 2.0 Slabs, E-Way/TDS 194C Thresholds & 1-Click CA Pack Export card inside Billing Settings. */
@Composable
fun GstTaxSlabsAndCaPackCard(
    firmName: String,
    monthKey: String,
    settings: GstFirmSettings,
    gstrItc: GstrItcSummary,
    onSaveRuleSettings: (GstFirmSettings) -> Unit,
    onExportCaPackCsv: () -> Unit
) {
    var slabsCsv by remember(settings.firmId, settings.gstSlabsCsv) { mutableStateOf(settings.gstSlabsCsv.ifBlank { "0,5,18,40" }) }
    var includeLegacy by remember(settings.firmId, settings.includeLegacySlabs) { mutableStateOf(settings.includeLegacySlabs) }
    var customSlabInput by remember { mutableStateOf("") }
    var ewayText by remember(settings.firmId, settings.ewayThreshold) { mutableStateOf(settings.ewayThreshold.toInt().toString()) }
    var tdsIndText by remember(settings.firmId, settings.tds194cIndPct) { mutableStateOf(settings.tds194cIndPct.toString().removeSuffix(".0")) }
    var tdsCoText by remember(settings.firmId, settings.tds194cCoPct) { mutableStateOf(settings.tds194cCoPct.toString().removeSuffix(".0")) }

    val activeSlabs = remember(slabsCsv, includeLegacy) {
        CrewBookRuleEngine.resolveActiveGstSlabs(CrewBookRuleEngine.parseSlabsCsv(slabsCsv), includeLegacy)
    }

    Surface(
        modifier = Modifier.fillMaxWidth().testTag("v55_tax_rules_ca_pack_card"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Tax Rules, GST 2.0 Slabs & CA Pack", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Icon(Icons.Rounded.Lock, contentDescription = "Historical records stay locked", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            }
            Text(
                "Older invoices keep their saved tax rate permanently. Changes apply only to new drafts.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Active GST slabs strip
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                activeSlabs.forEach { rate ->
                    FilterChip(
                        selected = true,
                        onClick = {
                            val next = activeSlabs.filterNot { it == rate }
                            if (next.isNotEmpty()) slabsCsv = next.joinToString(",") { it.toString().removeSuffix(".0") }
                        },
                        label = { Text("${rate.toString().removeSuffix(".0")}%") }
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = customSlabInput,
                    onValueChange = { customSlabInput = it },
                    label = { Text("Add custom % (e.g. 3)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = {
                    val v = customSlabInput.trim().toDoubleOrNull()
                    if (v != null && v in 0.0..100.0) {
                        val next = (activeSlabs + v).distinct().sorted()
                        slabsCsv = next.joinToString(",") { it.toString().removeSuffix(".0") }
                        customSlabInput = ""
                    }
                }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add slab", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add")
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Show legacy 12% & 28% slabs on new drafts", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Switch(checked = includeLegacy, onCheckedChange = { includeLegacy = it })
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(value = ewayText, onValueChange = { ewayText = it }, label = { Text("E-Way Limit (₹)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1.2f))
                OutlinedTextField(value = tdsIndText, onValueChange = { tdsIndText = it }, label = { Text("194C Ind %") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(0.9f))
                OutlinedTextField(value = tdsCoText, onValueChange = { tdsCoText = it }, label = { Text("194C Co %") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(0.9f))
            }

            Button(
                onClick = {
                    onSaveRuleSettings(
                        settings.copy(
                            gstSlabsCsv = slabsCsv.ifBlank { "0,5,18,40" },
                            includeLegacySlabs = includeLegacy,
                            ewayThreshold = ewayText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 50000.0,
                            tds194cIndPct = tdsIndText.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 1.0,
                            tds194cCoPct = tdsCoText.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 2.0
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth().testTag("save_tax_rules_btn")
            ) { Text("Save Tax Rules & Thresholds") }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text("GSTR-3B & ITC Snapshot ($monthKey)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GroupMiniMetric("Output GST", PayrollFormatters.formatInr(gstrItc.totalOutputTax), Modifier.weight(1f))
                GroupMiniMetric("Purchase ITC", PayrollFormatters.formatInr(gstrItc.totalItc), Modifier.weight(1f))
                GroupMiniMetric("Net Payable", PayrollFormatters.formatInr(gstrItc.netTaxPayable), Modifier.weight(1f))
            }
            OutlinedButton(
                onClick = onExportCaPackCsv,
                modifier = Modifier.fillMaxWidth().testTag("export_ca_pack_btn")
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export CA Pack CSV ($firmName)")
            }
        }
    }
}
