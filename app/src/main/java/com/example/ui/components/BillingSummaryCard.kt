package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.PayrollFormatters
import com.example.ui.theme.JetBrainsMono
import com.example.util.PayrollCalculator

@Composable
fun BillingSummaryCard(
    siteLabel: String,
    totalGross: Double,
    totalCarryForward: Double,
    serviceChargePercent: Double,
    clientBillAmount: Double,
    isSaving: Boolean,
    onServiceChargeChange: (Double) -> Unit,
    onClientBillChange: (Double) -> Unit,
    onSaveBilling: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    val summary = PayrollCalculator.calculateBillingSummary(
        totalGross = totalGross,
        serviceChargePercent = serviceChargePercent,
        clientBillAmount = clientBillAmount
    )
    val profitColor = if (summary.netProfit >= 0.0) {
        MaterialTheme.colorScheme.tertiary
    } else {
        MaterialTheme.colorScheme.error
    }

    var pctText by remember(serviceChargePercent) {
        mutableStateOf(if (serviceChargePercent == 0.0) "" else PayrollFormatters.formatNumber(serviceChargePercent))
    }
    var billText by remember(clientBillAmount) {
        mutableStateOf(if (clientBillAmount == 0.0) "" else PayrollFormatters.formatNumber(clientBillAmount))
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountBalanceWallet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Billing & Profit • $siteLabel",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        val hint = buildList {
                            if (summary.serviceChargePercent > 0.0) {
                                add("${PayrollFormatters.formatNumber(summary.serviceChargePercent)}% charge = ${PayrollFormatters.formatInr(summary.serviceChargeAmount)}")
                            }
                            if (summary.clientBillAmount > 0.0) {
                                add("Bill ${PayrollFormatters.formatInr(summary.clientBillAmount)}")
                            }
                        }.joinToString(" • ").ifEmpty { "Tap Edit to set service charge % or client bill" }
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("toggle_billing_card_button")
                ) {
                    Text(if (expanded) "Hide" else "Edit")
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Hide billing inputs" else "Edit billing inputs",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Live metric strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricCol(
                    label = if (summary.serviceChargePercent > 0.0) "Est. Bill (+${PayrollFormatters.formatNumber(summary.serviceChargePercent)}%)" else "Gross Wages",
                    value = PayrollFormatters.formatInr(if (summary.serviceChargePercent > 0.0) summary.estimatedBillAmount else totalGross),
                    valueColor = MaterialTheme.colorScheme.onSurface
                )
                MetricCol(
                    label = if (summary.clientBillAmount > 0.0) "Net Profit" else "Service Charge",
                    value = PayrollFormatters.formatInr(if (summary.clientBillAmount > 0.0) summary.netProfit else summary.serviceChargeAmount),
                    valueColor = profitColor,
                    alignEnd = true
                )
            }

            if (totalCarryForward > 0.0) {
                StatusPill(
                    text = "Next Month Adv Carry-Fwd: ${PayrollFormatters.formatInr(totalCarryForward)}",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = pctText,
                            onValueChange = { raw ->
                                val filtered = raw.filter { it.isDigit() || it == '.' }
                                pctText = filtered
                                onServiceChargeChange((filtered.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 100.0))
                            },
                            label = { Text("Service Charge %", maxLines = 1) },
                            placeholder = { Text("8") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(0.42f)
                                .testTag("billing_service_charge_input")
                        )
                        OutlinedTextField(
                            value = billText,
                            onValueChange = { raw ->
                                val filtered = raw.filter { it.isDigit() || it == '.' }
                                billText = filtered
                                onClientBillChange((filtered.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0))
                            },
                            label = { Text("Client Bill (₹)", maxLines = 1) },
                            placeholder = { Text("e.g. 854614") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(0.58f)
                                .testTag("billing_client_amount_input")
                        )
                    }
                    FilledTonalButton(
                        onClick = onSaveBilling,
                        enabled = !isSaving,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_billing_button")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save Billing for This Month")
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCol(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    alignEnd: Boolean = false
) {
    Column(horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
    }
}
