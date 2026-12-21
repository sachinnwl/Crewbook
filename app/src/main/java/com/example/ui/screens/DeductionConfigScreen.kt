package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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

    val existingConfig = remember(configs, selectedFirmId, selectedSheetType) {
        val docId = DeductionConfig.docIdFor(selectedFirmId, selectedSheetType)
        configs.firstOrNull { it.id == docId } ?: DeductionConfig.defaultFor(selectedFirmId, selectedSheetType)
    }

    var pfEnabled by remember(existingConfig) { mutableStateOf(existingConfig.pfEnabled) }
    var pfPercent by remember(existingConfig) { mutableStateOf(PayrollFormatters.formatNumber(existingConfig.pfPercent)) }
    var pfEmployerPercent by remember(existingConfig) { mutableStateOf(PayrollFormatters.formatNumber(existingConfig.pfEmployerPercent)) }
    var pfCap by remember(existingConfig) { mutableStateOf(PayrollFormatters.formatNumber(existingConfig.pfWageCap)) }

    var esicEnabled by remember(existingConfig) { mutableStateOf(existingConfig.esicEnabled) }
    var esicPercent by remember(existingConfig) { mutableStateOf(PayrollFormatters.formatNumber(existingConfig.esicPercent)) }
    var esicEmployerPercent by remember(existingConfig) { mutableStateOf(PayrollFormatters.formatNumber(existingConfig.esicEmployerPercent)) }
    var esicCap by remember(existingConfig) { mutableStateOf(PayrollFormatters.formatNumber(existingConfig.esicWageCap)) }
    var esicDailyExempt by remember(existingConfig) { mutableStateOf(PayrollFormatters.formatNumber(existingConfig.esicDailyExemptWage)) }

    var ptrcEnabled by remember(existingConfig) { mutableStateOf(existingConfig.ptrcEnabled) }
    var ptrcMode by remember(existingConfig) { mutableStateOf(existingConfig.ptrcMode.ifBlank { "SLAB" }) }
    var ptrcFixed by remember(existingConfig) { mutableStateOf(PayrollFormatters.formatNumber(existingConfig.ptrcFixedAmount)) }
    var ptrcLow by remember(existingConfig) { mutableStateOf(PayrollFormatters.formatNumber(existingConfig.ptrcSlabLow)) }
    var ptrcMid by remember(existingConfig) { mutableStateOf(PayrollFormatters.formatNumber(existingConfig.ptrcSlabMid)) }
    var ptrcMidAmt by remember(existingConfig) { mutableStateOf(PayrollFormatters.formatNumber(existingConfig.ptrcSlabMidAmt)) }
    var ptrcHighAmt by remember(existingConfig) { mutableStateOf(PayrollFormatters.formatNumber(existingConfig.ptrcSlabHighAmt)) }
    var ptrcFebAmt by remember(existingConfig) { mutableStateOf(PayrollFormatters.formatNumber(existingConfig.ptrcFebAmount)) }
    var ptrcFemaleExemption by remember(existingConfig) { mutableStateOf(PayrollFormatters.formatNumber(existingConfig.ptrcFemaleExemption)) }

    var mlwfEnabled by remember(existingConfig) { mutableStateOf(existingConfig.mlwfEnabled) }
    var mlwfEmpAmt by remember(existingConfig) { mutableStateOf(PayrollFormatters.formatNumber(existingConfig.mlwfEmployeeAmount)) }
    var mlwfErAmt by remember(existingConfig) { mutableStateOf(PayrollFormatters.formatNumber(existingConfig.mlwfEmployerAmount)) }

    var hoursPerDay by remember(existingConfig) { mutableStateOf(PayrollFormatters.formatNumber(existingConfig.hoursPerDay)) }
    var otMultiplier by remember(existingConfig) { mutableStateOf(PayrollFormatters.formatNumber(existingConfig.otMultiplier)) }
    var serviceChargePercent by remember(existingConfig) { mutableStateOf(PayrollFormatters.formatNumber(existingConfig.serviceChargePercent)) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("PF, ESIC, PTRC & MLWF", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("deductions_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Firm & Sheet Type selector
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Configure Rules For", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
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
                    Text(
                        text = if (selectedSheetType == SalarySheetType.ACTUAL) {
                            "Auto-deduction rules for Actual Labour Payment sheets (defaults to 2026 MH rules; customize freely)."
                        } else {
                            "Statutory rules for Compliance Salary Sheets (2026 EPFO ₹25k, ESIC, MH PTRC & MLWF)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // PF Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Provident Fund (EPFO 2026)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("12% emp + 12% employer up to ₹25,000 wage ceiling (max ₹3,000 each; 0 = no cap).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = pfEnabled, onCheckedChange = { pfEnabled = it })
                    }
                    if (pfEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = pfPercent,
                                onValueChange = { pfPercent = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text("Emp %") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = pfEmployerPercent,
                                onValueChange = { pfEmployerPercent = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text("Er %") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = pfCap,
                                onValueChange = { pfCap = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text("Cap (₹)") },
                                placeholder = { Text("25000") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1.2f)
                            )
                        }
                    }
                }
            }

            // ESIC Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("ESIC Contribution", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("0.75% emp + 3.25% employer up to ₹21,000 gross. Daily wage ≤ ₹176 exempts employee share.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = esicEnabled, onCheckedChange = { esicEnabled = it })
                    }
                    if (esicEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = esicPercent,
                                onValueChange = { esicPercent = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text("Emp %") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = esicEmployerPercent,
                                onValueChange = { esicEmployerPercent = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text("Er %") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = esicCap,
                                onValueChange = { esicCap = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text("Ceiling (₹)") },
                                placeholder = { Text("21000") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = esicDailyExempt,
                                onValueChange = { esicDailyExempt = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text("Daily Exempt (₹)") },
                                placeholder = { Text("176") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // PTRC Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("PTRC (Professional Tax)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("Choose fixed monthly amount or state slab brackets.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = ptrcEnabled, onCheckedChange = { ptrcEnabled = it })
                    }
                    if (ptrcEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = ptrcMode == "SLAB",
                                onClick = { ptrcMode = "SLAB" },
                                label = { Text("Salary Slab") }
                            )
                            FilterChip(
                                selected = ptrcMode == "FIXED",
                                onClick = { ptrcMode = "FIXED" },
                                label = { Text("Fixed Monthly") }
                            )
                        }
                        if (ptrcMode == "FIXED") {
                            OutlinedTextField(
                                value = ptrcFixed,
                                onValueChange = { ptrcFixed = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text("Fixed PTRC Amount (₹)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = ptrcLow,
                                    onValueChange = { ptrcLow = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text("₹0 up to") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = ptrcMid,
                                    onValueChange = { ptrcMid = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text("Mid slab up to") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = ptrcMidAmt,
                                    onValueChange = { ptrcMidAmt = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text("Mid PTRC (₹)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = ptrcHighAmt,
                                    onValueChange = { ptrcHighAmt = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text("High PTRC (₹)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = ptrcFebAmt,
                                    onValueChange = { ptrcFebAmt = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text("Feb Slab (₹)") },
                                    placeholder = { Text("300") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = ptrcFemaleExemption,
                                    onValueChange = { ptrcFemaleExemption = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text("Female Exempt ≤₹") },
                                    placeholder = { Text("25000") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // MLWF Card (Maharashtra Labour Welfare Fund — June & December only)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Maharashtra MLWF", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("Auto-applied in June & December only (₹25 emp + ₹75 employer; ₹0 in other months).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = mlwfEnabled, onCheckedChange = { mlwfEnabled = it })
                    }
                    if (mlwfEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = mlwfEmpAmt,
                                onValueChange = { mlwfEmpAmt = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text("Employee (₹)") },
                                placeholder = { Text("25") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = mlwfErAmt,
                                onValueChange = { mlwfErAmt = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text("Employer (₹)") },
                                placeholder = { Text("75") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Shift & OT Rules
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Shift Hours & Overtime Formula", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Used whenever an employee's custom OT hourly rate is blank: (Daily Rate ÷ Hours/Day) × Multiplier.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = hoursPerDay,
                            onValueChange = { hoursPerDay = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Hours / Day") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = otMultiplier,
                            onValueChange = { otMultiplier = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("OT Multiplier") },
                            placeholder = { Text("1.0 or 2.0") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = serviceChargePercent,
                        onValueChange = { serviceChargePercent = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Default Contractor Service Charge (%)") },
                        placeholder = { Text("e.g. 8 for Birlanu") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Button(
                onClick = {
                    val updated = DeductionConfig(
                        id = DeductionConfig.docIdFor(selectedFirmId, selectedSheetType),
                        firmId = selectedFirmId,
                        sheetType = selectedSheetType.name,
                        pfEnabled = pfEnabled,
                        pfPercent = pfPercent.toDoubleOrNull() ?: 12.0,
                        pfEmployerPercent = pfEmployerPercent.toDoubleOrNull() ?: 12.0,
                        pfWageCap = pfCap.toDoubleOrNull() ?: 25000.0,
                        esicEnabled = esicEnabled,
                        esicPercent = esicPercent.toDoubleOrNull() ?: 0.75,
                        esicEmployerPercent = esicEmployerPercent.toDoubleOrNull() ?: 3.25,
                        esicWageCap = esicCap.toDoubleOrNull() ?: 21000.0,
                        esicDailyExemptWage = esicDailyExempt.toDoubleOrNull() ?: 176.0,
                        ptrcEnabled = ptrcEnabled,
                        ptrcMode = ptrcMode,
                        ptrcFixedAmount = ptrcFixed.toDoubleOrNull() ?: 200.0,
                        ptrcSlabLow = ptrcLow.toDoubleOrNull() ?: 7500.0,
                        ptrcSlabMid = ptrcMid.toDoubleOrNull() ?: 10000.0,
                        ptrcSlabMidAmt = ptrcMidAmt.toDoubleOrNull() ?: 175.0,
                        ptrcSlabHighAmt = ptrcHighAmt.toDoubleOrNull() ?: 200.0,
                        ptrcFebAmount = ptrcFebAmt.toDoubleOrNull() ?: 300.0,
                        ptrcFemaleExemption = ptrcFemaleExemption.toDoubleOrNull() ?: 25000.0,
                        mlwfEnabled = mlwfEnabled,
                        mlwfEmployeeAmount = mlwfEmpAmt.toDoubleOrNull() ?: 25.0,
                        mlwfEmployerAmount = mlwfErAmt.toDoubleOrNull() ?: 75.0,
                        hoursPerDay = hoursPerDay.toDoubleOrNull() ?: 8.0,
                        otMultiplier = otMultiplier.toDoubleOrNull() ?: 1.0,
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
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Saving...")
                } else {
                    Text("Save ${selectedSheetType.shortLabel} Deduction Rules", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
