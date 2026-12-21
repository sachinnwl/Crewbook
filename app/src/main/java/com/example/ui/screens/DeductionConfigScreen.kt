package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.model.BusinessProfile
import com.example.data.model.DeductionConfig
import com.example.data.model.DefaultFirms
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySheetType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeductionConfigScreen(
    firms: List<BusinessProfile>,
    initialFirmId: String,
    initialSheetType: SalarySheetType,
    configs: List<DeductionConfig>,
    isSaving: Boolean,
    onBack: () -> Unit,
    onSave: (DeductionConfig) -> Unit
) {
    var selectedFirmId by remember {
        mutableStateOf(
            firms.firstOrNull { it.id == initialFirmId }?.id
                ?: firms.firstOrNull()?.id
                ?: DefaultFirms.UTILITY_ID
        )
    }
    var selectedSheetType by remember { mutableStateOf(initialSheetType) }

    val baseConfig = remember(selectedFirmId, selectedSheetType, configs) {
        val docId = DeductionConfig.docIdFor(selectedFirmId, selectedSheetType)
        configs.firstOrNull { it.id == docId } ?: DeductionConfig.defaultFor(selectedFirmId, selectedSheetType)
    }

    var pfEnabled by remember(baseConfig) { mutableStateOf(baseConfig.pfEnabled) }
    var pfPercent by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.pfPercent)) }
    var pfEmployerPercent by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.pfEmployerPercent)) }
    var pfWageCap by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.pfWageCap)) }

    var esicEnabled by remember(baseConfig) { mutableStateOf(baseConfig.esicEnabled) }
    var esicPercent by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.esicPercent)) }
    var esicEmployerPercent by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.esicEmployerPercent)) }
    var esicWageCap by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.esicWageCap)) }
    var esicDailyExemptWage by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.esicDailyExemptWage)) }

    var ptrcEnabled by remember(baseConfig) { mutableStateOf(baseConfig.ptrcEnabled) }
    var ptrcMode by remember(baseConfig) { mutableStateOf(baseConfig.ptrcMode.ifBlank { "SLAB" }) }
    var ptrcFixedAmount by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.ptrcFixedAmount)) }
    var ptrcSlabLow by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.ptrcSlabLow)) }
    var ptrcSlabMid by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.ptrcSlabMid)) }
    var ptrcSlabMidAmt by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.ptrcSlabMidAmt)) }
    var ptrcSlabHighAmt by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.ptrcSlabHighAmt)) }
    var ptrcFebAmount by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.ptrcFebAmount)) }
    var ptrcFemaleExemption by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.ptrcFemaleExemption)) }

    var mlwfEnabled by remember(baseConfig) { mutableStateOf(baseConfig.mlwfEnabled) }
    var mlwfEmployeeAmount by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.mlwfEmployeeAmount)) }
    var mlwfEmployerAmount by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.mlwfEmployerAmount)) }

    var hoursPerDay by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.hoursPerDay)) }
    var otMultiplier by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.otMultiplier)) }
    var serviceChargePercent by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.serviceChargePercent)) }

    fun apply2026Defaults() {
        val def = DeductionConfig.defaultFor(selectedFirmId, selectedSheetType)
        pfEnabled = def.pfEnabled
        pfPercent = PayrollFormatters.formatNumber(def.pfPercent)
        pfEmployerPercent = PayrollFormatters.formatNumber(def.pfEmployerPercent)
        pfWageCap = PayrollFormatters.formatNumber(def.pfWageCap)
        esicEnabled = def.esicEnabled
        esicPercent = PayrollFormatters.formatNumber(def.esicPercent)
        esicEmployerPercent = PayrollFormatters.formatNumber(def.esicEmployerPercent)
        esicWageCap = PayrollFormatters.formatNumber(def.esicWageCap)
        esicDailyExemptWage = PayrollFormatters.formatNumber(def.esicDailyExemptWage)
        ptrcEnabled = def.ptrcEnabled
        ptrcMode = def.ptrcMode
        ptrcFixedAmount = PayrollFormatters.formatNumber(def.ptrcFixedAmount)
        ptrcSlabLow = PayrollFormatters.formatNumber(def.ptrcSlabLow)
        ptrcSlabMid = PayrollFormatters.formatNumber(def.ptrcSlabMid)
        ptrcSlabMidAmt = PayrollFormatters.formatNumber(def.ptrcSlabMidAmt)
        ptrcSlabHighAmt = PayrollFormatters.formatNumber(def.ptrcSlabHighAmt)
        ptrcFebAmount = PayrollFormatters.formatNumber(def.ptrcFebAmount)
        ptrcFemaleExemption = PayrollFormatters.formatNumber(def.ptrcFemaleExemption)
        mlwfEnabled = def.mlwfEnabled
        mlwfEmployeeAmount = PayrollFormatters.formatNumber(def.mlwfEmployeeAmount)
        mlwfEmployerAmount = PayrollFormatters.formatNumber(def.mlwfEmployerAmount)
        hoursPerDay = PayrollFormatters.formatNumber(def.hoursPerDay)
        otMultiplier = PayrollFormatters.formatNumber(def.otMultiplier)
        serviceChargePercent = PayrollFormatters.formatNumber(def.serviceChargePercent)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("PF, ESIC, PTRC & MLWF", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("deduction_config_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Firm & Sheet Type selector + Reset to 2026 Defaults
            item {
                RuleCard(title = "Firm & Sheet Type", icon = {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        firms.forEach { firm ->
                            FilterChip(
                                selected = selectedFirmId == firm.id,
                                onClick = { selectedFirmId = firm.id },
                                label = { Text(DefaultFirms.shortLabelFor(firm), maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        SalarySheetType.entries.forEach { type ->
                            FilterChip(
                                selected = selectedSheetType == type,
                                onClick = { selectedSheetType = type },
                                label = { Text(type.shortLabel, maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { apply2026Defaults() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("reset_2026_rules_button")
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reset to 2026 Defaults", maxLines = 1)
                    }
                }
            }

            // EPFO / PF Rules
            item {
                ToggleRuleCard(
                    title = "Provident Fund (EPFO)",
                    subtitle = "2026 default: 12% + 12%, ₹25,000 cap (max ₹3,000)",
                    checked = pfEnabled,
                    onCheckedChange = { pfEnabled = it }
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RuleNumberField("Emp %", pfPercent, { pfPercent = it }, Modifier.weight(1f))
                        RuleNumberField("Employer %", pfEmployerPercent, { pfEmployerPercent = it }, Modifier.weight(1f))
                    }
                    RuleNumberField("Monthly Wage Cap (₹)", pfWageCap, { pfWageCap = it }, Modifier.fillMaxWidth())
                }
            }

            // ESIC Rules
            item {
                ToggleRuleCard(
                    title = "ESIC Contribution",
                    subtitle = "2026 default: 0.75% + 3.25%, ≤₹21k cap, ≤₹176/day emp exempt",
                    checked = esicEnabled,
                    onCheckedChange = { esicEnabled = it }
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RuleNumberField("Emp %", esicPercent, { esicPercent = it }, Modifier.weight(1f))
                        RuleNumberField("Employer %", esicEmployerPercent, { esicEmployerPercent = it }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RuleNumberField("Gross Cap (₹)", esicWageCap, { esicWageCap = it }, Modifier.weight(1f))
                        RuleNumberField("Exempt ≤/Day (₹)", esicDailyExemptWage, { esicDailyExemptWage = it }, Modifier.weight(1f))
                    }
                }
            }

            // Maharashtra PTRC
            item {
                ToggleRuleCard(
                    title = "Maharashtra PTRC",
                    subtitle = "Male: >₹7.5k ₹175, >₹10k ₹200 (Feb ₹300) • Female: ≤₹25k Nil",
                    checked = ptrcEnabled,
                    onCheckedChange = { ptrcEnabled = it }
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf("SLAB" to "MH Slabs", "FIXED" to "Fixed Amt").forEach { (mode, label) ->
                            FilterChip(
                                selected = ptrcMode == mode,
                                onClick = { ptrcMode = mode },
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (ptrcMode == "FIXED") {
                        RuleNumberField("Fixed PTRC (₹)", ptrcFixedAmount, { ptrcFixedAmount = it }, Modifier.fillMaxWidth())
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RuleNumberField("Slab Low (₹)", ptrcSlabLow, { ptrcSlabLow = it }, Modifier.weight(1f))
                            RuleNumberField("Slab Mid (₹)", ptrcSlabMid, { ptrcSlabMid = it }, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RuleNumberField("Mid Amt (₹)", ptrcSlabMidAmt, { ptrcSlabMidAmt = it }, Modifier.weight(1f))
                            RuleNumberField("High Amt (₹)", ptrcSlabHighAmt, { ptrcSlabHighAmt = it }, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RuleNumberField("Feb Amt (₹)", ptrcFebAmount, { ptrcFebAmount = it }, Modifier.weight(1f))
                            RuleNumberField("Female Exempt (₹)", ptrcFemaleExemption, { ptrcFemaleExemption = it }, Modifier.weight(1f))
                        }
                    }
                }
            }

            // MLWF Rules
            item {
                ToggleRuleCard(
                    title = "Labour Welfare Fund (MLWF)",
                    subtitle = "Deducted in June & December only (₹25 + ₹75)",
                    checked = mlwfEnabled,
                    onCheckedChange = { mlwfEnabled = it }
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RuleNumberField("Employee (₹)", mlwfEmployeeAmount, { mlwfEmployeeAmount = it }, Modifier.weight(1f))
                        RuleNumberField("Employer (₹)", mlwfEmployerAmount, { mlwfEmployerAmount = it }, Modifier.weight(1f))
                    }
                }
            }

            // Shift & Contractor Service Charge
            item {
                RuleCard(title = "Shift, OT & Service Charge") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RuleNumberField("Hours / Day", hoursPerDay, { hoursPerDay = it }, Modifier.weight(1f))
                        RuleNumberField("OT Multiplier", otMultiplier, { otMultiplier = it }, Modifier.weight(1f))
                    }
                    RuleNumberField("Default Service Charge %", serviceChargePercent, { serviceChargePercent = it }, Modifier.fillMaxWidth())
                }
            }

            // Save button
            item {
                Button(
                    onClick = {
                        val updated = DeductionConfig(
                            id = DeductionConfig.docIdFor(selectedFirmId, selectedSheetType),
                            firmId = selectedFirmId,
                            sheetType = selectedSheetType.name,
                            pfEnabled = pfEnabled,
                            pfPercent = (pfPercent.toDoubleOrNull() ?: 12.0).coerceIn(0.0, 100.0),
                            pfEmployerPercent = (pfEmployerPercent.toDoubleOrNull() ?: 12.0).coerceIn(0.0, 100.0),
                            pfWageCap = (pfWageCap.toDoubleOrNull() ?: DeductionConfig.DEFAULT_PF_WAGE_CAP_2026).coerceAtLeast(0.0),
                            esicEnabled = esicEnabled,
                            esicPercent = (esicPercent.toDoubleOrNull() ?: 0.75).coerceIn(0.0, 100.0),
                            esicEmployerPercent = (esicEmployerPercent.toDoubleOrNull() ?: 3.25).coerceIn(0.0, 100.0),
                            esicWageCap = (esicWageCap.toDoubleOrNull() ?: DeductionConfig.DEFAULT_ESIC_WAGE_CAP).coerceAtLeast(0.0),
                            esicDailyExemptWage = (esicDailyExemptWage.toDoubleOrNull() ?: DeductionConfig.DEFAULT_ESIC_DAILY_EXEMPT).coerceAtLeast(0.0),
                            ptrcEnabled = ptrcEnabled,
                            ptrcMode = ptrcMode,
                            ptrcFixedAmount = (ptrcFixedAmount.toDoubleOrNull() ?: 200.0).coerceAtLeast(0.0),
                            ptrcSlabLow = (ptrcSlabLow.toDoubleOrNull() ?: 7500.0).coerceAtLeast(0.0),
                            ptrcSlabMid = (ptrcSlabMid.toDoubleOrNull() ?: 10000.0).coerceAtLeast(0.0),
                            ptrcSlabMidAmt = (ptrcSlabMidAmt.toDoubleOrNull() ?: 175.0).coerceAtLeast(0.0),
                            ptrcSlabHighAmt = (ptrcSlabHighAmt.toDoubleOrNull() ?: 200.0).coerceAtLeast(0.0),
                            ptrcFebAmount = (ptrcFebAmount.toDoubleOrNull() ?: DeductionConfig.DEFAULT_PTRC_FEB_AMOUNT).coerceAtLeast(0.0),
                            ptrcFemaleExemption = (ptrcFemaleExemption.toDoubleOrNull() ?: DeductionConfig.DEFAULT_PTRC_FEMALE_EXEMPT).coerceAtLeast(0.0),
                            mlwfEnabled = mlwfEnabled,
                            mlwfEmployeeAmount = (mlwfEmployeeAmount.toDoubleOrNull() ?: DeductionConfig.DEFAULT_MLWF_EMPLOYEE).coerceAtLeast(0.0),
                            mlwfEmployerAmount = (mlwfEmployerAmount.toDoubleOrNull() ?: DeductionConfig.DEFAULT_MLWF_EMPLOYER).coerceAtLeast(0.0),
                            hoursPerDay = (hoursPerDay.toDoubleOrNull() ?: 8.0).coerceIn(1.0, 24.0),
                            otMultiplier = (otMultiplier.toDoubleOrNull() ?: 1.0).coerceIn(0.5, 5.0),
                            serviceChargePercent = (serviceChargePercent.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 100.0)
                        )
                        onSave(updated)
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("save_deduction_config_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Saving Rules...")
                    } else {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Save ${selectedSheetType.shortLabel} Statutory Rules", fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun RuleCard(
    title: String,
    icon: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                icon?.invoke()
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            content()
        }
    }
}

@Composable
private fun ToggleRuleCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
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
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = checked, onCheckedChange = onCheckedChange)
            }
            if (checked) {
                content()
            }
        }
    }
}

@Composable
private fun RuleNumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { raw ->
            val filtered = raw.filter { it.isDigit() || it == '.' }
            if (filtered.count { it == '.' } <= 1) onValueChange(filtered)
        },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    )
}
