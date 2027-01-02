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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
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
import com.example.data.model.CustomWageComponent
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
    var pfStrictComplianceOnly by remember(baseConfig) { mutableStateOf(baseConfig.pfStrictComplianceOnly) }
    var pfSelectedSet by remember(baseConfig) { mutableStateOf(baseConfig.pfComponentSet()) }

    var esicEnabled by remember(baseConfig) { mutableStateOf(baseConfig.esicEnabled) }
    var esicPercent by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.esicPercent)) }
    var esicEmployerPercent by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.esicEmployerPercent)) }
    var esicWageCap by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.esicWageCap)) }
    var esicDailyExemptWage by remember(baseConfig) { mutableStateOf(PayrollFormatters.formatNumber(baseConfig.esicDailyExemptWage)) }
    var esiSelectedSet by remember(baseConfig) { mutableStateOf(baseConfig.esiComponentSet()) }
    var applyFiftyPctWageRule by remember(baseConfig) { mutableStateOf(baseConfig.applyFiftyPctWageRule) }
    var customComponents by remember(baseConfig) { mutableStateOf(baseConfig.customComponentsList()) }
    var newCompLabel by remember { mutableStateOf("") }
    var newCompInPf by remember { mutableStateOf(false) }
    var newCompInEsi by remember { mutableStateOf(true) }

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
        pfStrictComplianceOnly = def.pfStrictComplianceOnly
        pfSelectedSet = def.pfComponentSet()
        esicEnabled = def.esicEnabled
        esicPercent = PayrollFormatters.formatNumber(def.esicPercent)
        esicEmployerPercent = PayrollFormatters.formatNumber(def.esicEmployerPercent)
        esicWageCap = PayrollFormatters.formatNumber(def.esicWageCap)
        esicDailyExemptWage = PayrollFormatters.formatNumber(def.esicDailyExemptWage)
        esiSelectedSet = def.esiComponentSet()
        applyFiftyPctWageRule = def.applyFiftyPctWageRule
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
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    ) {
                        firms.forEach { firm ->
                            FilterChip(
                                selected = selectedFirmId == firm.id,
                                onClick = { selectedFirmId = firm.id },
                                label = { Text(DefaultFirms.shortLabelFor(firm), maxLines = 1) }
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

            // v5.5 State Presets + Live What-If & 50% Wage Code Preview
            item {
                val sampleGross = 20000.0
                val sampleBasicDa = 9000.0 // 45% to clearly illustrate 50% Wage Code check
                val draftRule = com.example.util.StatutoryRuleVersion(
                    pfWageCap = pfWageCap.toDoubleOrNull() ?: 25000.0,
                    pfEmpPct = pfPercent.toDoubleOrNull() ?: 12.0,
                    esiWageCap = esicWageCap.toDoubleOrNull() ?: 21000.0,
                    esiEmpPct = esicPercent.toDoubleOrNull() ?: 0.75,
                    wageCode50Enabled = applyFiftyPctWageRule,
                    wageCodeFloorPct = 50.0
                )
                val baselineRule = com.example.util.StatutoryRuleVersion(
                    pfWageCap = baseConfig.pfWageCap,
                    pfEmpPct = baseConfig.pfPercent,
                    esiWageCap = baseConfig.esicWageCap,
                    esiEmpPct = baseConfig.esicPercent,
                    wageCode50Enabled = baseConfig.applyFiftyPctWageRule,
                    wageCodeFloorPct = 50.0
                )
                val impact = com.example.util.CrewBookRuleEngine.previewRuleImpact(sampleGross, sampleBasicDa, baselineRule, draftRule)
                RuleCard(title = "State Presets & Live What-If Preview") {
                    Text(
                        "Past closed payrolls stay locked to their saved slips. Tap a state preset to prefill PT & MLWF rules:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    ) {
                        com.example.util.CrewBookRuleEngine.STATE_PRESETS.forEach { preset ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    ptrcEnabled = preset.ptrcEnabled
                                    ptrcMode = "SLAB"
                                    ptrcSlabLow = PayrollFormatters.formatNumber(preset.ptrcSlabLow)
                                    ptrcSlabMid = PayrollFormatters.formatNumber(preset.ptrcSlabMid)
                                    ptrcSlabMidAmt = PayrollFormatters.formatNumber(preset.ptrcSlabMidAmt)
                                    ptrcSlabHighAmt = PayrollFormatters.formatNumber(preset.ptrcSlabHighAmt)
                                    ptrcFebAmount = PayrollFormatters.formatNumber(preset.ptrcFebAmount)
                                    ptrcFemaleExemption = PayrollFormatters.formatNumber(preset.ptrcFemaleExemption)
                                    mlwfEnabled = preset.mlwfEnabled
                                    mlwfEmployeeAmount = PayrollFormatters.formatNumber(preset.mlwfEmpAmount)
                                    mlwfEmployerAmount = PayrollFormatters.formatNumber(preset.mlwfErAmount)
                                },
                                label = { Text(preset.statePreset, maxLines = 1) }
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "Sample ₹20,000 Gross (₹9,000 Basic+DA = ${impact.wageCodeCheck.ratioPct}%)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "PF Emp: ${PayrollFormatters.formatInr(impact.oldPfEmp)} → ${PayrollFormatters.formatInr(impact.newPfEmp)}  |  ESI Emp: ${PayrollFormatters.formatInr(impact.newEsiEmp)}  |  Net Δ: ${PayrollFormatters.formatInr(impact.deltaNet)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (impact.wageCodeCheck.isBelowFloor) {
                                Text(
                                    if (applyFiftyPctWageRule) "50% Wage Code ON — add-back ${PayrollFormatters.formatInr(impact.wageCodeCheck.addBackAmount)} applied to PF wage base."
                                    else "50% Wage Code check: Basic+DA is below 50% (shortfall ${PayrollFormatters.formatInr(impact.wageCodeCheck.addBackAmount)}).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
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

            // PF & ESI Wage Component Matrix + 50% Rule + Custom Components
            item {
                RuleCard(title = "PF & ESIC Wage Components") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("PF strictly on Compliance working", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text("Keeps Actual payout sheet free of PF deductions", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = pfStrictComplianceOnly, onCheckedChange = { pfStrictComplianceOnly = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("50% Wage Floor Rule (Social Security Code)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text("If selected components < 50% of gross, raises base to 50%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = applyFiftyPctWageRule, onCheckedChange = { applyFiftyPctWageRule = it })
                    }

                    Text("Include in PF Calculation:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    DeductionConfig.STANDARD_WAGE_COMPONENTS.chunked(3).forEach { chunk ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            chunk.forEach { (key, label) ->
                                val on = pfSelectedSet.contains(key)
                                FilterChip(
                                    selected = on,
                                    onClick = {
                                        pfSelectedSet = if (on && pfSelectedSet.size > 1) pfSelectedSet - key else pfSelectedSet + key
                                    },
                                    label = { Text(label, maxLines = 1) }
                                )
                            }
                        }
                    }

                    Text("Include in ESIC Calculation:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    DeductionConfig.STANDARD_WAGE_COMPONENTS.chunked(3).forEach { chunk ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            chunk.forEach { (key, label) ->
                                val on = esiSelectedSet.contains(key)
                                FilterChip(
                                    selected = on,
                                    onClick = {
                                        esiSelectedSet = if (on && esiSelectedSet.size > 1) esiSelectedSet - key else esiSelectedSet + key
                                    },
                                    label = { Text(label, maxLines = 1) }
                                )
                            }
                        }
                    }

                    Text("Custom Compliance Components (${customComponents.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                    customComponents.forEach { comp ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(comp.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                FilterChip(
                                    selected = comp.includeInPf,
                                    onClick = {
                                        val next = !comp.includeInPf
                                        customComponents = customComponents.map { if (it.id == comp.id) it.copy(includeInPf = next) else it }
                                        pfSelectedSet = if (next) pfSelectedSet + comp.id else pfSelectedSet - comp.id
                                    },
                                    label = { Text("PF", maxLines = 1) }
                                )
                                FilterChip(
                                    selected = comp.includeInEsi,
                                    onClick = {
                                        val next = !comp.includeInEsi
                                        customComponents = customComponents.map { if (it.id == comp.id) it.copy(includeInEsi = next) else it }
                                        esiSelectedSet = if (next) esiSelectedSet + comp.id else esiSelectedSet - comp.id
                                    },
                                    label = { Text("ESI", maxLines = 1) }
                                )
                                IconButton(
                                    onClick = {
                                        customComponents = customComponents.filterNot { it.id == comp.id }
                                        pfSelectedSet = pfSelectedSet - comp.id
                                        esiSelectedSet = esiSelectedSet - comp.id
                                    }
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete ${comp.label}", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = newCompLabel,
                            onValueChange = { newCompLabel = it.take(36) },
                            label = { Text("New Component (e.g. Special Allow.)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).testTag("custom_comp_name_input")
                        )
                        Button(
                            onClick = {
                                val lbl = newCompLabel.trim()
                                if (lbl.isNotEmpty()) {
                                    val id = CustomWageComponent.slugify(lbl, customComponents.map { it.id }.toSet())
                                    customComponents = customComponents + CustomWageComponent(id, lbl, newCompInPf, newCompInEsi)
                                    if (newCompInPf) pfSelectedSet = pfSelectedSet + id
                                    if (newCompInEsi) esiSelectedSet = esiSelectedSet + id
                                    newCompLabel = ""
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(52.dp).testTag("add_custom_comp_btn")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add component", modifier = Modifier.size(18.dp))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = newCompInPf, onClick = { newCompInPf = !newCompInPf }, label = { Text("New in PF") })
                        FilterChip(selected = newCompInEsi, onClick = { newCompInEsi = !newCompInEsi }, label = { Text("New in ESI") })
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
                            pfStrictComplianceOnly = pfStrictComplianceOnly,
                            pfComponentsCsv = pfSelectedSet.joinToString(",").ifBlank { DeductionConfig.DEFAULT_PF_COMPONENTS },
                            esicEnabled = esicEnabled,
                            esicPercent = (esicPercent.toDoubleOrNull() ?: 0.75).coerceIn(0.0, 100.0),
                            esicEmployerPercent = (esicEmployerPercent.toDoubleOrNull() ?: 3.25).coerceIn(0.0, 100.0),
                            esicWageCap = (esicWageCap.toDoubleOrNull() ?: DeductionConfig.DEFAULT_ESIC_WAGE_CAP).coerceAtLeast(0.0),
                            esicDailyExemptWage = (esicDailyExemptWage.toDoubleOrNull() ?: DeductionConfig.DEFAULT_ESIC_DAILY_EXEMPT).coerceAtLeast(0.0),
                            esiComponentsCsv = esiSelectedSet.joinToString(",").ifBlank { DeductionConfig.DEFAULT_ESI_COMPONENTS },
                            applyFiftyPctWageRule = applyFiftyPctWageRule,
                            customComponentsJson = CustomWageComponent.serializeList(customComponents),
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
