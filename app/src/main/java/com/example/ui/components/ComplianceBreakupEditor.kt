package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.ComplianceWageBreakup
import com.example.data.model.CustomWageComponent
import com.example.data.model.PayrollFormatters
import com.example.ui.theme.JetBrainsMono
import kotlin.math.abs

/**
 * Editable state strings for the 7 standard daily Compliance Wage Breakup sub-sections
 * plus any user-defined custom compliance components configured in Statutory Rules.
 */
data class ComplianceBreakupDraft(
    val basic: String = "",
    val da: String = "",
    val hra: String = "",
    val teaCanteen: String = "",
    val conveyance: String = "",
    val washing: String = "",
    val leaveWithWages: String = "",
    val custom: Map<String, String> = emptyMap()
) {
    fun toBreakup(): ComplianceWageBreakup {
        val customVals = custom.mapValues { (_, v) ->
            v.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        }.filterValues { it > 0.0 }
        return ComplianceWageBreakup(
            basic = basic.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
            da = da.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
            hra = hra.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
            teaCanteen = teaCanteen.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
            conveyance = conveyance.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
            washing = washing.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
            leaveWithWages = leaveWithWages.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
            customAmounts = customVals
        ).sanitized()
    }

    val total: Double get() = toBreakup().total

    companion object {
        fun fromBreakup(bk: ComplianceWageBreakup): ComplianceBreakupDraft {
            fun fmt(v: Double): String = if (v > 0.0) PayrollFormatters.formatNumber(v) else ""
            return ComplianceBreakupDraft(
                basic = fmt(bk.basic),
                da = fmt(bk.da),
                hra = fmt(bk.hra),
                teaCanteen = fmt(bk.teaCanteen),
                conveyance = fmt(bk.conveyance),
                washing = fmt(bk.washing),
                leaveWithWages = fmt(bk.leaveWithWages),
                custom = bk.customAmounts.filterValues { it > 0.0 }.mapValues { (_, v) -> fmt(v) }
            )
        }
    }
}

private fun filterDecimal(raw: String): String {
    val clean = raw.filter { it.isDigit() || it == '.' }
    val firstDot = clean.indexOf('.')
    return if (firstDot >= 0) {
        clean.substring(0, firstDot + 1) + clean.substring(firstDot + 1).replace(".", "")
    } else clean
}

/**
 * Reusable Compliance Rate Breakup Editor showing all 7 sub-sections + live TOTAL
 * + difference note against any previously assigned Compliance Daily Rate.
 */
@Composable
fun ComplianceBreakupEditorSection(
    draft: ComplianceBreakupDraft,
    onDraftChange: (ComplianceBreakupDraft) -> Unit,
    previouslyAssignedDailyRate: Double,
    modifier: Modifier = Modifier,
    unitLabel: String = "/day",
    customComponents: List<CustomWageComponent> = emptyList()
) {
    val total = draft.total
    val diff = total - previouslyAssignedDailyRate
    val hasMismatch = previouslyAssignedDailyRate > 0.0 && total > 0.0 && abs(diff) > 0.01

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Compliance Rate Breakup (BASIC → LEAVE WITH WAGES)",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "Used ONLY for Compliance Salary Sheets & Slips — never shown on Actual sheets.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BreakupNumField(
                label = "BASIC (₹)",
                value = draft.basic,
                onValueChange = { onDraftChange(draft.copy(basic = filterDecimal(it))) },
                modifier = Modifier.weight(1f).testTag("comp_breakup_basic")
            )
            BreakupNumField(
                label = "DA (₹)",
                value = draft.da,
                onValueChange = { onDraftChange(draft.copy(da = filterDecimal(it))) },
                modifier = Modifier.weight(1f).testTag("comp_breakup_da")
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BreakupNumField(
                label = "HRA (₹)",
                value = draft.hra,
                onValueChange = { onDraftChange(draft.copy(hra = filterDecimal(it))) },
                modifier = Modifier.weight(1f).testTag("comp_breakup_hra")
            )
            BreakupNumField(
                label = "TEA / CANTEEN (₹)",
                value = draft.teaCanteen,
                onValueChange = { onDraftChange(draft.copy(teaCanteen = filterDecimal(it))) },
                modifier = Modifier.weight(1f).testTag("comp_breakup_tea")
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BreakupNumField(
                label = "CONVEYANCE (₹)",
                value = draft.conveyance,
                onValueChange = { onDraftChange(draft.copy(conveyance = filterDecimal(it))) },
                modifier = Modifier.weight(1f).testTag("comp_breakup_conveyance")
            )
            BreakupNumField(
                label = "WASHING (₹)",
                value = draft.washing,
                onValueChange = { onDraftChange(draft.copy(washing = filterDecimal(it))) },
                modifier = Modifier.weight(1f).testTag("comp_breakup_washing")
            )
        }
        BreakupNumField(
            label = "LEAVE WITH WAGES (₹)",
            value = draft.leaveWithWages,
            onValueChange = { onDraftChange(draft.copy(leaveWithWages = filterDecimal(it))) },
            modifier = Modifier.fillMaxWidth().testTag("comp_breakup_leave")
        )

        if (customComponents.isNotEmpty()) {
            Text(
                text = "Custom Compliance Components",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary
            )
            customComponents.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { comp ->
                        val flags = buildList {
                            if (comp.includeInPf) add("PF")
                            if (comp.includeInEsi) add("ESI")
                        }.joinToString("/")
                        val lbl = if (flags.isNotEmpty()) "${comp.label} ($flags)" else comp.label
                        BreakupNumField(
                            label = "$lbl (₹)",
                            value = draft.custom[comp.id].orEmpty(),
                            onValueChange = { raw ->
                                val nextMap = draft.custom.toMutableMap()
                                val clean = filterDecimal(raw)
                                if (clean.isEmpty()) nextMap.remove(comp.id) else nextMap[comp.id] = clean
                                onDraftChange(draft.copy(custom = nextMap))
                            },
                            modifier = Modifier.weight(1f).testTag("comp_breakup_custom_${comp.id}")
                        )
                    }
                    if (pair.size == 1) {
                        androidx.compose.foundation.layout.Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (hasMismatch) {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
            },
            border = BorderStroke(
                1.dp,
                if (hasMismatch) MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TOTAL (BASIC → LEAVE W/ WAGES)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (hasMismatch) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "${PayrollFormatters.formatInr(total)}$unitLabel",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                        fontWeight = FontWeight.ExtraBold,
                        color = if (hasMismatch) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
                if (hasMismatch) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.error.copy(alpha = 0.2f))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        val sign = if (diff > 0) "+" else ""
                        Text(
                            text = "Differs from assigned rate ${PayrollFormatters.formatInr(previouslyAssignedDailyRate)}$unitLabel (${sign}${PayrollFormatters.formatNumber(diff)}). Saving will ask for confirmation.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                } else if (previouslyAssignedDailyRate > 0.0 && total > 0.0) {
                    Text(
                        text = "Matches assigned Compliance rate (${PayrollFormatters.formatInr(previouslyAssignedDailyRate)}$unitLabel).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

@Composable
private fun BreakupNumField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    )
}

@Composable
fun ComplianceRateMismatchConfirmDialog(
    title: String = "Confirm Compliance Rate Change",
    previousRate: Double,
    newBreakupTotal: Double,
    unitLabel: String = "/day",
    extraNote: String? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val diff = newBreakupTotal - previousRate
    val sign = if (diff > 0) "+" else ""
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "The calculated Compliance breakup TOTAL does not match the previously assigned rate.",
                    style = MaterialTheme.typography.bodySmall
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Previously Assigned: ${PayrollFormatters.formatInr(previousRate)}$unitLabel",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono)
                        )
                        Text(
                            text = "New Breakup Total: ${PayrollFormatters.formatInr(newBreakupTotal)}$unitLabel",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Difference: ${sign}${PayrollFormatters.formatNumber(diff)}$unitLabel",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                if (!extraNote.isNullOrBlank()) {
                    Text(
                        text = extraNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("confirm_comp_mismatch_button")
            ) {
                Text("Confirm & Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Review") }
        }
    )
}
