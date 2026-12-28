package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DefaultFirms
import com.example.data.model.PaymentStatus
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySlip
import com.example.ui.components.FirmBadge
import com.example.ui.components.StatusDot
import com.example.ui.theme.JetBrainsMono
import com.example.util.SalarySheetRow

@Composable
internal fun SheetLedgerHeader() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "WORKER",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1.9f)
            )
            Text(
                text = "DAYS",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.65f)
            )
            Text(
                text = "OT",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.6f)
            )
            Text(
                text = "ADV",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.75f)
            )
            Text(
                text = "NET",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.95f)
            )
        }
    }
}

@Composable
internal fun SheetLedgerRow(
    row: SalarySheetRow,
    index: Int,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onChangePresent: (Double) -> Unit,
    onChangeOtDays: (Double) -> Unit,
    onChangeAdvance: (Double) -> Unit,
    onChangeOther: (Double) -> Unit
) {
    val dotColor = when {
        row.dailyRate <= 0.0 -> MaterialTheme.colorScheme.error
        row.presentDays <= 0.0 -> MaterialTheme.colorScheme.error
        row.otDays > 10.0 || (row.presentDays > 0.0 && row.otDays > row.presentDays) -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.tertiary
    }
    val stripeColor = if (index % 2 == 0) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
    }

    var presentText by remember(row.employee.id, row.presentDays, expanded) {
        mutableStateOf(if (row.presentDays == 0.0) "" else PayrollFormatters.formatNumber(row.presentDays))
    }
    var otText by remember(row.employee.id, row.otDays, expanded) {
        mutableStateOf(if (row.otDays == 0.0) "" else PayrollFormatters.formatNumber(row.otDays))
    }
    var advText by remember(row.employee.id, row.advanceDeduction, expanded) {
        mutableStateOf(if (row.advanceDeduction == 0.0) "" else PayrollFormatters.formatNumber(row.advanceDeduction))
    }
    var otherText by remember(row.employee.id, row.otherDeduction, expanded) {
        mutableStateOf(if (row.otherDeduction == 0.0) "" else PayrollFormatters.formatNumber(row.otherDeduction))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .background(stripeColor)
            .animateContentSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand)
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .testTag("sheet_ledger_row_${row.employee.id}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1.9f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusDot(color = dotColor, size = 7.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.employee.fullName,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOfNotNull(
                            row.employee.siteLocation.takeIf { it.isNotBlank() },
                            if (row.dailyRate > 0.0) "₹${PayrollFormatters.formatNumber(row.dailyRate)}/d" else "No rate"
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (row.dailyRate <= 0.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = PayrollFormatters.formatNumber(row.presentDays),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono, fontFeatureSettings = "tnum"),
                fontWeight = if (row.presentDays <= 0.0) FontWeight.Bold else FontWeight.Medium,
                color = if (row.presentDays <= 0.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.65f)
            )
            Text(
                text = if (row.otDays > 0.0) PayrollFormatters.formatNumber(row.otDays) else "—",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono, fontFeatureSettings = "tnum"),
                color = if (row.otDays > 10.0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.6f)
            )
            Text(
                text = if (row.advanceDeduction > 0.0) PayrollFormatters.formatInr(row.advanceDeduction) else "—",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono, fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.weight(0.75f)
            )
            Row(
                modifier = Modifier.weight(0.95f),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = PayrollFormatters.formatInr(row.netPay),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono, fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = "Edit row",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = presentText,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() || it == '.' }
                            presentText = clean
                            val parsed = clean.toDoubleOrNull()
                            if (parsed != null) onChangePresent(parsed)
                            else if (clean.isEmpty()) onChangePresent(0.0)
                        },
                        label = { Text("Days") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = otText,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() || it == '.' }
                            otText = clean
                            val parsed = clean.toDoubleOrNull()
                            if (parsed != null) onChangeOtDays(parsed)
                            else if (clean.isEmpty()) onChangeOtDays(0.0)
                        },
                        label = { Text("OT Days") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = advText,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() || it == '.' }
                            advText = clean
                            val parsed = clean.toDoubleOrNull()
                            if (parsed != null) onChangeAdvance(parsed)
                            else if (clean.isEmpty()) onChangeAdvance(0.0)
                        },
                        label = { Text("Advance ₹") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = otherText,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() || it == '.' }
                            otherText = clean
                            val parsed = clean.toDoubleOrNull()
                            if (parsed != null) onChangeOther(parsed)
                            else if (clean.isEmpty()) onChangeOther(0.0)
                        },
                        label = { Text("Other Ded ₹") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Gross ${PayrollFormatters.formatInr(row.grossPay)}  •  PF ${PayrollFormatters.formatInr(row.pfDeduction)}  •  ESIC ${PayrollFormatters.formatInr(row.esicDeduction)}  •  PT ${PayrollFormatters.formatInr(row.ptrcDeduction)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
internal fun SlipLedgerHeader() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
        shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "WORKER & SITE",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1.9f)
            )
            Text(
                text = "DAYS/OT",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.85f)
            )
            Text(
                text = "NET PAY",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.95f)
            )
            Text(
                text = "STATUS",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.75f)
            )
        }
    }
}

@Composable
internal fun SlipLedgerRow(
    slip: SalarySlip,
    index: Int,
    showFirmBadge: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onToggleSelect: () -> Unit,
    onPreview: () -> Unit,
    onWhatsApp: () -> Unit,
    onTogglePaid: () -> Unit,
    onDelete: () -> Unit
) {
    val isPaid = slip.paymentStatusEnum == PaymentStatus.PAID
    val stripe = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    } else if (index % 2 == 0) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .background(stripe)
            .animateContentSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { if (selectionMode) onToggleSelect() else onToggleExpand() }
                .padding(horizontal = if (selectionMode) 4.dp else 12.dp, vertical = 10.dp)
                .testTag("slip_ledger_row_${slip.id}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectionMode) {
                Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
            }
            Column(modifier = Modifier.weight(1.9f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = slip.employeeName,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (showFirmBadge) {
                        FirmBadge(firmName = slip.firmName)
                    }
                    Text(
                        text = listOfNotNull(
                            slip.siteLocation.takeIf { it.isNotBlank() },
                            slip.periodLabel
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = buildString {
                    append(PayrollFormatters.formatNumber(slip.daysPresent))
                    if (slip.otDays > 0.0) append("+${PayrollFormatters.formatNumber(slip.otDays)}")
                },
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono, fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.85f)
            )
            Text(
                text = PayrollFormatters.formatInr(slip.netPay),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono, fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.weight(0.95f)
            )
            Row(
                modifier = Modifier.weight(0.75f),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusDot(
                    color = if (isPaid) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                    size = 7.dp
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isPaid) "Paid" else "Pend",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isPaid) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
                )
            }
        }

        AnimatedVisibility(visible = expanded && !selectionMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                TextButton(onClick = onPreview) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("PDF", maxLines = 1)
                }
                TextButton(onClick = onWhatsApp) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Share", maxLines = 1)
                }
                TextButton(onClick = onTogglePaid) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isPaid) "Unpaid" else "Paid", maxLines = 1)
                }
                TextButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
