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
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import com.example.data.model.AdvanceEntry
import com.example.data.model.AttendanceEntry
import com.example.data.model.BusinessProfile
import com.example.data.model.ComplianceWageBreakup
import com.example.data.model.DeductionConfig
import com.example.data.model.DefaultFirms
import com.example.data.model.DefaultSites
import com.example.data.model.Employee
import com.example.data.model.PaymentStatus
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySheetType
import com.example.data.model.SalarySlip
import com.example.data.model.SkillLevel
import com.example.ui.components.CompactFilterDropdown
import com.example.ui.components.DatePickerField
import com.example.ui.components.FilterDropdownOption
import com.example.ui.components.SearchableEmployeePickerField
import com.example.ui.theme.DarkTertiaryContainer
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.SafetyAmberContainer
import com.example.ui.theme.SteelEmerald
import com.example.ui.theme.SteelEmeraldContainer
import com.example.ui.viewmodel.PdfAction
import com.example.util.PayrollCalculator
import com.example.util.SlipLanguage
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SalarySlipGeneratorScreen(
    employees: List<Employee>,
    firms: List<BusinessProfile> = emptyList(),
    initialFirmId: String = DefaultFirms.ALL_FIRMS_ID,
    initialSite: String = DefaultSites.ALL_SITES,
    initialMonthYear: String? = null,
    preselectedEmployeeId: String?,
    deductionConfigs: List<DeductionConfig> = emptyList(),
    attendanceRecords: List<AttendanceEntry> = emptyList(),
    advances: List<AdvanceEntry> = emptyList(),
    empCompBreakups: Map<String, ComplianceWageBreakup> = emptyMap(),
    skillLevels: List<SkillLevel> = emptyList(),
    isSaving: Boolean,
    onBack: () -> Unit,
    onAddEmployeeFirst: () -> Unit,
    onOpenRateSync: (firmId: String, sheetType: SalarySheetType) -> Unit = { _, _ -> },
    onSaveAndExport: (SalarySlip, PdfAction?) -> Unit
) {
    val monthOptions = remember { PayrollFormatters.recentMonthOptions(18) }
    var filterFirmId by rememberSaveable(preselectedEmployeeId, initialFirmId) {
        mutableStateOf(
            if (preselectedEmployeeId != null) DefaultFirms.ALL_FIRMS_ID else initialFirmId
        )
    }
    var filterSite by rememberSaveable(preselectedEmployeeId, initialSite) {
        mutableStateOf(
            if (preselectedEmployeeId != null) DefaultSites.ALL_SITES else initialSite
        )
    }
    val firmOptions = remember(firms, employees) {
        if (firms.isNotEmpty()) firms
        else DefaultFirms.list.filter { f -> employees.any { it.firmId == f.id } }
    }
    val availableSites = remember(filterFirmId, firmOptions, employees) {
        if (filterFirmId == DefaultFirms.ALL_FIRMS_ID) {
            employees.map { it.siteLocation.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase(Locale.US) }.sorted()
        } else {
            val f = firmOptions.firstOrNull { it.id == filterFirmId }
            if (f != null) DefaultSites.sitesForFirm(f, employees)
            else employees.filter { it.firmId == filterFirmId }.map { it.siteLocation.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase(Locale.US) }.sorted()
        }
    }
    val effectiveFilterSite = remember(filterSite, availableSites) {
        if (filterSite == DefaultSites.ALL_SITES) DefaultSites.ALL_SITES
        else availableSites.firstOrNull { it.equals(filterSite, ignoreCase = true) } ?: DefaultSites.ALL_SITES
    }
    val filteredEmployees = remember(employees, filterFirmId, effectiveFilterSite) {
        employees.filter { emp ->
            val firmOk = filterFirmId == DefaultFirms.ALL_FIRMS_ID || emp.firmId == filterFirmId
            val siteOk = effectiveFilterSite == DefaultSites.ALL_SITES ||
                emp.siteLocation.trim().equals(effectiveFilterSite.trim(), ignoreCase = true)
            firmOk && siteOk
        }.sortedWith(
            compareBy(
                { it.siteLocation.ifBlank { "ZZZ" }.lowercase(Locale.US) },
                { it.fullName.lowercase(Locale.US) }
            )
        )
    }

    var selectedEmployeeId by rememberSaveable(preselectedEmployeeId) {
        mutableStateOf(preselectedEmployeeId)
    }
    val selectedEmployee = remember(filteredEmployees, employees, selectedEmployeeId) {
        filteredEmployees.firstOrNull { it.id == selectedEmployeeId }
            ?: filteredEmployees.firstOrNull()
            ?: employees.firstOrNull { it.id == selectedEmployeeId }
    }
    var sheetTypeName by rememberSaveable { mutableStateOf(SalarySheetType.ACTUAL.name) }
    val sheetType = SalarySheetType.fromRaw(sheetTypeName)
    var slipLanguageCode by rememberSaveable { mutableStateOf(SlipLanguage.ENGLISH.code) }
    val slipLanguage = remember(slipLanguageCode) { SlipLanguage.fromCode(slipLanguageCode) }
    var employeeMenuExpanded by remember { mutableStateOf(false) }
    var monthMenuExpanded by remember { mutableStateOf(false) }
    var selectedMonthPair by remember {
        mutableStateOf(
            monthOptions.firstOrNull { it.first == initialMonthYear } ?: monthOptions.first()
        )
    }

    // Attendance & Overtime — strictly TWO boxes + OT Hours / OT Days flip switch (OT Hours default).
    var daysPresent by rememberSaveable { mutableStateOf("26") }
    var otInput by rememberSaveable { mutableStateOf("0") }
    var useOtDays by rememberSaveable { mutableStateOf(false) } // false = OT Hours (default), true = OT Days

    val activeConfig = remember(selectedEmployee?.firmId, sheetType, deductionConfigs) {
        val firmId = selectedEmployee?.firmId.orEmpty()
        deductionConfigs.firstOrNull {
            it.firmId == firmId && it.sheetTypeEnum == sheetType
        } ?: DeductionConfig.defaultFor(firmId, sheetType)
    }
    val hoursPerDay = activeConfig.hoursPerDay.takeIf { it > 0.0 } ?: 8.0

    val savedAttendance = remember(attendanceRecords, selectedEmployee?.id, selectedMonthPair.first) {
        val empId = selectedEmployee?.id ?: return@remember null
        attendanceRecords.firstOrNull { it.employeeId == empId && it.monthYear == selectedMonthPair.first }
    }
    var sheetSyncApplied by remember(selectedEmployee?.id, selectedMonthPair.first) { mutableStateOf(false) }

    fun applySavedAttendance(entry: AttendanceEntry) {
        daysPresent = if (entry.presentDays > 0.0) formatCompactDecimal(entry.presentDays) else "0"
        if (entry.otDays > 0.0 && useOtDays) {
            otInput = formatCompactDecimal(entry.otDays)
        } else if (entry.otHours > 0.0) {
            useOtDays = false
            otInput = formatCompactDecimal(entry.otHours)
        } else if (entry.otDays > 0.0) {
            useOtDays = true
            otInput = formatCompactDecimal(entry.otDays)
        } else {
            otInput = "0"
        }
        sheetSyncApplied = true
    }

    LaunchedEffect(savedAttendance?.id, savedAttendance?.presentDays, savedAttendance?.otDays, savedAttendance?.otHours) {
        val entry = savedAttendance ?: return@LaunchedEffect
        if (entry.presentDays > 0.0 || entry.otDays > 0.0 || entry.otHours > 0.0) {
            applySavedAttendance(entry)
        }
    }

    // Resolve rates accurately from the employee profile (with safe cross-sheet / monthly fallback)
    val resolvedDailyRate = remember(selectedEmployee, sheetType) {
        val emp = selectedEmployee ?: return@remember 0.0
        val primary = emp.dailyRateFor(sheetType)
        val other = emp.dailyRateFor(
            if (sheetType == SalarySheetType.ACTUAL) SalarySheetType.COMPLIANCE else SalarySheetType.ACTUAL
        )
        when {
            primary > 0.0 -> primary
            other > 0.0 -> other
            emp.baseMonthlySalary > 0.0 -> emp.baseMonthlySalary / 26.0
            else -> 0.0
        }
    }
    val resolvedOtHourlyRate = remember(selectedEmployee, sheetType, resolvedDailyRate, hoursPerDay) {
        val emp = selectedEmployee ?: return@remember 0.0
        val primary = emp.otHourlyRateFor(sheetType)
        val other = emp.otHourlyRateFor(
            if (sheetType == SalarySheetType.ACTUAL) SalarySheetType.COMPLIANCE else SalarySheetType.ACTUAL
        )
        when {
            primary > 0.0 -> primary
            other > 0.0 -> other
            resolvedDailyRate > 0.0 -> (resolvedDailyRate / hoursPerDay) * (activeConfig.otMultiplier.takeIf { it > 0.0 } ?: 1.0)
            else -> 0.0
        }
    }

    // Editable rate overrides (pre-populated automatically from employee profile!)
    var dailyRateText by remember(selectedEmployee?.id, sheetType, resolvedDailyRate) {
        mutableStateOf(
            resolvedDailyRate.takeIf { it > 0.0 }?.let { formatCompactDecimal(it) }.orEmpty()
        )
    }
    var otHourlyRateText by remember(selectedEmployee?.id, sheetType, resolvedOtHourlyRate) {
        mutableStateOf(
            resolvedOtHourlyRate.takeIf { it > 0.0 }?.let { formatCompactDecimal(it) }.orEmpty()
        )
    }

    var hraText by remember(selectedEmployee?.id) {
        mutableStateOf(selectedEmployee?.hraAmount?.takeIf { it > 0.0 }?.roundToLong()?.toString().orEmpty())
    }
    var conveyanceText by remember(selectedEmployee?.id) {
        mutableStateOf(selectedEmployee?.otherAllowance?.takeIf { it > 0.0 }?.roundToLong()?.toString().orEmpty())
    }
    var bonus by remember { mutableStateOf("") }
    var otherEarnings by remember { mutableStateOf("") }

    // Manual override toggles for Basic / OT Pay (null = auto-calculate live)
    var basicOverride by remember(selectedEmployee?.id, sheetType, resolvedDailyRate) { mutableStateOf<String?>(null) }
    var otPayOverride by remember(selectedEmployee?.id, sheetType, resolvedOtHourlyRate) { mutableStateOf<String?>(null) }

    // Manual override toggles for statutory deductions (null = live auto-calculate 2026 rules)
    var pfOverride by remember(selectedEmployee?.id, sheetType, selectedMonthPair.first) { mutableStateOf<String?>(null) }
    var esiOverride by remember(selectedEmployee?.id, sheetType, selectedMonthPair.first) { mutableStateOf<String?>(null) }
    var ptrcOverride by remember(selectedEmployee?.id, sheetType, selectedMonthPair.first) { mutableStateOf<String?>(null) }
    var mlwfOverride by remember(selectedEmployee?.id, sheetType, selectedMonthPair.first) { mutableStateOf<String?>(null) }
    var advanceOverride by remember(selectedEmployee?.id, sheetType, selectedMonthPair.first) { mutableStateOf<String?>(null) }
    var otherDeductions by remember { mutableStateOf("") }

    var paymentStatus by remember { mutableStateOf(PaymentStatus.PAID) }
    var paymentMode by remember { mutableStateOf("Bank Transfer") }
    var paymentDate by remember { mutableStateOf(PayrollFormatters.todayIso()) }
    var remarks by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val pDays = (daysPresent.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 31.0)
    val rawOtVal = (otInput.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
    val effectiveOtHours = if (useOtDays) rawOtVal * hoursPerDay else rawOtVal
    val effectiveOtDays = if (useOtDays) rawOtVal else rawOtVal / hoursPerDay

    val dailyRateVal = (dailyRateText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
    val otRatePerHourVal = (otHourlyRateText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)

    val isComplianceSlip = sheetType == SalarySheetType.COMPLIANCE
    val resolvedCompBreakupDaily = remember(selectedEmployee, empCompBreakups, skillLevels, dailyRateVal) {
        val emp = selectedEmployee
        val explicit = emp?.let { e ->
            empCompBreakups[e.id]?.takeIf { it.isConfigured }
                ?: skillLevels.firstOrNull { it.id == e.skillLevelId }?.complianceBreakup?.takeIf { it.isConfigured }
        }
        explicit?.sanitized() ?: ComplianceWageBreakup(basic = dailyRateVal)
    }
    val earnedCompBreakup = remember(isComplianceSlip, resolvedCompBreakupDaily, pDays) {
        if (isComplianceSlip) resolvedCompBreakupDaily.proRated(pDays) else ComplianceWageBreakup()
    }

    val autoEarnedBasic = if (isComplianceSlip && resolvedCompBreakupDaily.isConfigured) {
        earnedCompBreakup.total
    } else pDays * dailyRateVal
    val autoOtPay = effectiveOtHours * otRatePerHourVal

    val earnedBasic = basicOverride?.toDoubleOrNull() ?: autoEarnedBasic
    val otPayVal = otPayOverride?.toDoubleOrNull() ?: autoOtPay

    val standardMonthDays = remember(selectedMonthPair.first) { daysInMonth(selectedMonthPair.first).toDouble() }
    val bonusVal = bonus.toDoubleOrNull() ?: 0.0
    val otherEarnVal = otherEarnings.toDoubleOrNull() ?: 0.0
    val grossEarnings = if (isComplianceSlip) {
        earnedBasic + otPayVal + bonusVal + otherEarnVal
    } else {
        earnedBasic + otPayVal + bonusVal + otherEarnVal
    }

    val (pfWageBase, esiWageBase, fiftyApplied) = remember(
        activeConfig, isComplianceSlip, earnedCompBreakup, earnedBasic, otPayVal, otherEarnVal, grossEarnings
    ) {
        PayrollCalculator.computeStatutoryWageBases(
            config = activeConfig,
            earnedBreakup = if (isComplianceSlip && earnedCompBreakup.isConfigured) earnedCompBreakup else null,
            earnedWagesFallback = earnedBasic,
            otPay = otPayVal,
            otherEarnings = otherEarnVal,
            grossPay = grossEarnings
        )
    }

    // Live 2026 Indian & Maharashtra statutory auto-calculation (PF strictly on Compliance when enabled)
    val autoStatutory = remember(
        selectedEmployee, activeConfig, sheetType, selectedMonthPair.first,
        pfWageBase, esiWageBase, fiftyApplied, grossEarnings, dailyRateVal
    ) {
        val emp = selectedEmployee
        if (emp == null) com.example.util.StatutoryBreakdown()
        else PayrollCalculator.calculateStatutory(
            employee = emp,
            config = activeConfig,
            sheetType = sheetType,
            monthYear = selectedMonthPair.first,
            earnedBasicWages = pfWageBase,
            grossPay = grossEarnings,
            effectiveDailyRate = dailyRateVal,
            esicWageOverride = esiWageBase,
            fiftyPctRuleApplied = fiftyApplied
        )
    }

    val pfVal = pfOverride?.toDoubleOrNull() ?: autoStatutory.pfEmployee
    val esiVal = esiOverride?.toDoubleOrNull() ?: autoStatutory.esicEmployee
    val ptrcVal = ptrcOverride?.toDoubleOrNull() ?: autoStatutory.ptrcEmployee
    val mlwfVal = mlwfOverride?.toDoubleOrNull() ?: autoStatutory.mlwfEmployee
    val hasCustomStatutory = pfOverride != null || esiOverride != null || ptrcOverride != null || mlwfOverride != null

    val pendingAdvanceBalance = remember(selectedEmployee?.id, advances) {
        val empId = selectedEmployee?.id.orEmpty()
        PayrollCalculator.advanceBalanceFor(empId, advances)
    }
    val autoAdvanceRecovery = remember(pendingAdvanceBalance, grossEarnings, pfVal, esiVal, ptrcVal, mlwfVal) {
        val available = (grossEarnings - (pfVal + esiVal + ptrcVal + mlwfVal)).coerceAtLeast(0.0)
        minOf(pendingAdvanceBalance, available)
    }
    val advVal = advanceOverride?.toDoubleOrNull() ?: autoAdvanceRecovery
    val carryForwardVal = (pendingAdvanceBalance - advVal).coerceAtLeast(0.0)
    val otherDedVal = otherDeductions.toDoubleOrNull() ?: 0.0
    val totalDeductions = pfVal + esiVal + ptrcVal + mlwfVal + advVal + otherDedVal
    val netPay = grossEarnings - totalDeductions

    fun buildSlip(): SalarySlip? {
        val emp = selectedEmployee
        if (emp == null) {
            validationError = "Please select an employee first."
            return null
        }
        validationError = null
        val finalRemarks = if (isComplianceSlip && earnedCompBreakup.isConfigured) {
            val tag = earnedCompBreakup.toCompactTag()
            val cleanBase = ComplianceWageBreakup.stripCompactTag(remarks.trim())
            val maxBase = (296 - tag.length).coerceAtLeast(0)
            listOf(cleanBase.take(maxBase).trim(' ', '•'), tag).filter { it.isNotEmpty() }.joinToString(" ")
        } else remarks.trim().take(295)
        val outBasic = if (isComplianceSlip && earnedCompBreakup.isConfigured) earnedCompBreakup.basic else earnedBasic
        val outHra = if (isComplianceSlip && earnedCompBreakup.isConfigured) earnedCompBreakup.hra else 0.0
        val outConv = if (isComplianceSlip && earnedCompBreakup.isConfigured) earnedCompBreakup.conveyance else 0.0
        val outOtherEarn = if (isComplianceSlip && earnedCompBreakup.isConfigured) {
            earnedCompBreakup.da + earnedCompBreakup.teaCanteen + earnedCompBreakup.washing + earnedCompBreakup.leaveWithWages + otherEarnVal
        } else otherEarnVal
        return SalarySlip(
            firmId = emp.firmId,
            firmName = emp.firmName,
            sheetType = sheetType.name,
            employeeId = emp.id,
            employeeName = emp.fullName,
            empCode = emp.empCode,
            designation = emp.designation,
            siteLocation = emp.siteLocation,
            employeeMobile = emp.mobileNumber,
            aadhaarMasked = PayrollFormatters.maskAadhaar(emp.aadhaarNumber),
            panNumber = emp.panNumber,
            bankSummary = PayrollFormatters.buildBankSummary(emp.bankName, emp.bankAccountNumber),
            monthYear = selectedMonthPair.first,
            periodLabel = selectedMonthPair.second,
            totalWorkingDays = standardMonthDays,
            daysPresent = pDays,
            otDays = effectiveOtDays,
            overtimeHours = effectiveOtHours,
            dailyRateUsed = dailyRateVal,
            basicSalary = outBasic,
            hra = outHra,
            conveyanceAllowance = outConv,
            overtimePay = otPayVal,
            bonus = bonusVal,
            otherEarnings = outOtherEarn,
            pfDeduction = pfVal,
            esiDeduction = esiVal,
            ptrcDeduction = ptrcVal,
            mlwfDeduction = mlwfVal,
            employerPf = autoStatutory.pfEmployer,
            employerEsic = autoStatutory.esicEmployer,
            employerMlwf = autoStatutory.mlwfEmployer,
            advanceDeduction = advVal,
            carryForwardAdvance = carryForwardVal,
            otherDeductions = otherDedVal,
            grossEarnings = grossEarnings,
            totalDeductions = totalDeductions,
            netPay = netPay,
            paymentStatus = paymentStatus.name,
            paymentMode = paymentMode,
            paymentDate = paymentDate,
            languageCode = slipLanguage.code,
            remarks = finalRemarks
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Generate Salary Slip", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("generator_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        if (employees.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Add an employee first",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "You need at least one employee record to generate a PDF salary slip.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = onAddEmployeeFirst) {
                        Text("Add Employee")
                    }
                }
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live Net Pay Preview Card (compact)
            Surface(
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(listOf(SteelEmerald, DarkTertiaryContainer))
                        )
                        .padding(16.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "LIVE NET PAYABLE",
                                style = MaterialTheme.typography.labelSmall,
                                color = SteelEmeraldContainer,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = sheetType.shortLabel.uppercase(Locale.US),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = SafetyAmberContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = PayrollFormatters.formatInr(netPay),
                            style = MaterialTheme.typography.headlineLarge.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = PayrollFormatters.amountInWordsIndian(netPay),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Gross: ${PayrollFormatters.formatInr(grossEarnings)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                color = SteelEmeraldContainer
                            )
                            Text(
                                text = "Ded: ${PayrollFormatters.formatInr(totalDeductions)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                color = SafetyAmberContainer
                            )
                        }
                    }
                }
            }

            // Employee, Month & Sheet Type
            GeneratorCard("Employee & Period") {
                if (firmOptions.size > 1 || availableSites.isNotEmpty()) {
                    val firmDropdownOptions = remember(firmOptions) {
                        listOf(FilterDropdownOption(DefaultFirms.ALL_FIRMS_ID, "All Firms")) +
                            firmOptions.map { f -> FilterDropdownOption(f.id, DefaultFirms.shortLabelFor(f), f.companyName) }
                    }
                    val siteDropdownOptions = remember(availableSites) {
                        listOf(FilterDropdownOption(DefaultSites.ALL_SITES, "All Sites")) +
                            availableSites.map { s -> FilterDropdownOption(s, s) }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (firmOptions.size > 1) {
                            CompactFilterDropdown(
                                label = "Firm",
                                selectedValue = filterFirmId,
                                options = firmDropdownOptions,
                                onSelect = { nextId ->
                                    filterFirmId = nextId
                                    if (nextId != DefaultFirms.ALL_FIRMS_ID) {
                                        val f = firmOptions.firstOrNull { it.id == nextId }
                                        val nextSites = if (f != null) DefaultSites.sitesForFirm(f, employees) else emptyList()
                                        if (filterSite != DefaultSites.ALL_SITES && nextSites.none { it.equals(filterSite, true) }) {
                                            filterSite = DefaultSites.ALL_SITES
                                        }
                                    }
                                },
                                isHighlighted = filterFirmId != DefaultFirms.ALL_FIRMS_ID,
                                modifier = Modifier.weight(1f),
                                testTag = "slip_filter_firm_dropdown"
                            )
                        }
                        if (availableSites.isNotEmpty()) {
                            CompactFilterDropdown(
                                label = "Site",
                                selectedValue = effectiveFilterSite,
                                options = siteDropdownOptions,
                                onSelect = { filterSite = it },
                                isHighlighted = effectiveFilterSite != DefaultSites.ALL_SITES,
                                modifier = Modifier.weight(1f),
                                testTag = "slip_filter_site_dropdown"
                            )
                        }
                    }
                }
                SearchableEmployeePickerField(
                    employees = filteredEmployees,
                    selectedEmployee = selectedEmployee,
                    onSelect = { emp -> selectedEmployeeId = emp.id },
                    label = "Select Employee (${filteredEmployees.size})",
                    dialogTitle = "Select Employee for Salary Slip",
                    testTag = "slip_employee_selector"
                )

                // Auto-loaded profile rate summary pill + direct Sync Rates shortcut
                if (selectedEmployee != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (dailyRateVal > 0.0 || otRatePerHourVal > 0.0) {
                                    "Profile rates: ₹${formatCompactDecimal(dailyRateVal)}/day • OT ₹${formatCompactDecimal(otRatePerHourVal)}/hr"
                                } else {
                                    "No daily/OT rate saved on profile yet — tap Sync Rates or enter below."
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                        OutlinedButton(
                            onClick = { onOpenRateSync(selectedEmployee.firmId, sheetType) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("slip_sync_rates_button")
                        ) {
                            Icon(
                                Icons.Rounded.Sync,
                                contentDescription = "Sync Daily and OT rates from Excel",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Sync Rates", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedTextField(
                            value = selectedMonthPair.second,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Month") },
                            trailingIcon = {
                                IconButton(onClick = { monthMenuExpanded = true }) {
                                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Pick month")
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { monthMenuExpanded = true }
                        )
                        DropdownMenu(
                            expanded = monthMenuExpanded,
                            onDismissRequest = { monthMenuExpanded = false }
                        ) {
                            monthOptions.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.second) },
                                    onClick = {
                                        selectedMonthPair = option
                                        monthMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SalarySheetType.entries.forEach { type ->
                        FilterChip(
                            selected = sheetType == type,
                            onClick = { sheetTypeName = type.name },
                            label = { Text(type.shortLabel, maxLines = 1) },
                            modifier = Modifier.testTag("slip_sheet_type_${type.name.lowercase()}")
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Slip Language:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SlipLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = slipLanguage == lang,
                            onClick = { slipLanguageCode = lang.code },
                            label = { Text(lang.label, maxLines = 1) },
                            modifier = Modifier.testTag("slip_lang_${lang.code.lowercase()}")
                        )
                    }
                }
            }

            // Attendance & Overtime — EXACTLY TWO boxes + Flip Switch (OT Hours default)
            GeneratorCard("Attendance & Overtime") {
                if (savedAttendance != null && (savedAttendance.presentDays > 0.0 || savedAttendance.otDays > 0.0 || savedAttendance.otHours > 0.0)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Loaded from sheet: ${formatCompactDecimal(savedAttendance.presentDays)}d • OT ${formatCompactDecimal(savedAttendance.otDays)}d (${formatCompactDecimal(savedAttendance.otHours)}h)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    applySavedAttendance(savedAttendance)
                                    basicOverride = null
                                    otPayOverride = null
                                },
                                modifier = Modifier.testTag("slip_reload_sheet_attendance_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Sync,
                                    contentDescription = "Reload attendance from monthly sheet",
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NumberField(
                        label = "Present Days",
                        value = daysPresent,
                        onValueChange = { daysPresent = it },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("slip_present_days_input")
                    )
                    NumberField(
                        label = if (useOtDays) "OT Days" else "OT Hours",
                        value = otInput,
                        onValueChange = { otInput = it },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("slip_ot_input")
                    )
                    // Flip switch directly beside the Overtime box
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Text(
                            text = if (useOtDays) "Days" else "Hrs",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Switch(
                            checked = useOtDays,
                            onCheckedChange = { switchToDays ->
                                val current = otInput.toDoubleOrNull() ?: 0.0
                                if (current > 0.0) {
                                    val converted = if (switchToDays) {
                                        current / hoursPerDay
                                    } else {
                                        current * hoursPerDay
                                    }
                                    otInput = formatCompactDecimal(converted)
                                }
                                useOtDays = switchToDays
                                otPayOverride = null
                            },
                            modifier = Modifier.testTag("slip_ot_unit_switch")
                        )
                    }
                }

                val conversionSummary = if (effectiveOtHours > 0.0) {
                    if (useOtDays) {
                        "${formatCompactDecimal(rawOtVal)} OT days = ${formatCompactDecimal(effectiveOtHours)} hrs × ₹${formatCompactDecimal(otRatePerHourVal)}/hr = ${PayrollFormatters.formatInr(autoOtPay)}"
                    } else {
                        "${formatCompactDecimal(effectiveOtHours)} OT hrs (${formatCompactDecimal(effectiveOtDays)} days) × ₹${formatCompactDecimal(otRatePerHourVal)}/hr = ${PayrollFormatters.formatInr(autoOtPay)}"
                    }
                } else {
                    "Switch to Days only when entering OT days (1 day = ${formatCompactDecimal(hoursPerDay)} hrs). Default is OT Hours."
                }
                Text(
                    text = conversionSummary,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = if (effectiveOtHours > 0.0) JetBrainsMono else MaterialTheme.typography.labelSmall.fontFamily),
                    color = if (effectiveOtHours > 0.0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Rates & Auto-Calculated Earnings
            GeneratorCard(if (isComplianceSlip) "Compliance Wage Breakup (INR)" else "Mandays & OT Calculation (INR)") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField(
                        label = "Daily Rate (₹)",
                        value = dailyRateText,
                        onValueChange = {
                            dailyRateText = it
                            basicOverride = null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("slip_daily_rate_input")
                    )
                    NumberField(
                        label = "OT Rate / Hr (₹)",
                        value = otHourlyRateText,
                        onValueChange = {
                            otHourlyRateText = it
                            otPayOverride = null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("slip_ot_rate_input")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField(
                        label = if (isComplianceSlip) "Total Wage Breakup (Auto)" else "Manday Wage (Auto)",
                        value = basicOverride ?: formatCompactDecimal(autoEarnedBasic),
                        onValueChange = { basicOverride = it },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("slip_basic_input")
                    )
                    NumberField(
                        label = "OT Pay (Auto)",
                        value = otPayOverride ?: formatCompactDecimal(autoOtPay),
                        onValueChange = { otPayOverride = it },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("slip_ot_pay_input")
                    )
                }
                if (isComplianceSlip) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "Earned Compliance Breakup (${formatCompactDecimal(pDays)} days)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = buildList {
                                    add("BASIC ₹${earnedCompBreakup.basic.roundToLong()}")
                                    if (earnedCompBreakup.da > 0.0) add("DA ₹${earnedCompBreakup.da.roundToLong()}")
                                    if (earnedCompBreakup.hra > 0.0) add("HRA ₹${earnedCompBreakup.hra.roundToLong()}")
                                    if (earnedCompBreakup.teaCanteen > 0.0) add("Tea/Cnt ₹${earnedCompBreakup.teaCanteen.roundToLong()}")
                                    if (earnedCompBreakup.conveyance > 0.0) add("Conv ₹${earnedCompBreakup.conveyance.roundToLong()}")
                                    if (earnedCompBreakup.washing > 0.0) add("Wash ₹${earnedCompBreakup.washing.roundToLong()}")
                                    if (earnedCompBreakup.leaveWithWages > 0.0) add("LWW ₹${earnedCompBreakup.leaveWithWages.roundToLong()}")
                                }.joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField("Bonus / Inc.", bonus, { bonus = it }, Modifier.weight(1f))
                    NumberField("Other Earn.", otherEarnings, { otherEarnings = it }, Modifier.weight(1f))
                }
            }

            // Deductions — 2026 auto-rules applied by default on both Actual & Compliance
            GeneratorCard("Statutory & Advance Deductions (INR)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (hasCustomStatutory) {
                            "Custom override active — tap Reset Auto to reapply 2026 rules."
                        } else {
                            buildList {
                                add("Auto 2026 rules")
                                if (autoStatutory.isFebruaryPtrc) add("Feb PTRC ₹300")
                                if (autoStatutory.isMlwfCycle) add("MLWF cycle")
                                if (autoStatutory.esicExemptLowWage) add("ESIC ≤₹176 exempt")
                            }.joinToString(" • ")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasCustomStatutory) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    if (hasCustomStatutory) {
                        OutlinedButton(
                            onClick = {
                                pfOverride = null
                                esiOverride = null
                                ptrcOverride = null
                                mlwfOverride = null
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("slip_autofill_deductions_button")
                        ) {
                            Text("Reset Auto", maxLines = 1)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField("PF (Auto)", pfOverride ?: formatCompactDecimal(autoStatutory.pfEmployee), { pfOverride = it }, Modifier.weight(1f))
                    NumberField("ESIC (Auto)", esiOverride ?: formatCompactDecimal(autoStatutory.esicEmployee), { esiOverride = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField("PTRC (Auto)", ptrcOverride ?: formatCompactDecimal(autoStatutory.ptrcEmployee), { ptrcOverride = it }, Modifier.weight(1f))
                    NumberField("MLWF (Jun/Dec)", mlwfOverride ?: formatCompactDecimal(autoStatutory.mlwfEmployee), { mlwfOverride = it }, Modifier.weight(1f))
                }
                if (autoStatutory.totalEmployerStatutory > 0.0) {
                    Text(
                        text = "Employer share (not deducted from worker): PF ₹${autoStatutory.pfEmployer.roundToLong()} • ESIC ₹${autoStatutory.esicEmployer.roundToLong()} • MLWF ₹${autoStatutory.mlwfEmployer.roundToLong()}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(
                        label = "Advance Recovery",
                        value = advanceOverride ?: formatCompactDecimal(autoAdvanceRecovery),
                        onValueChange = { advanceOverride = it },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("slip_advance_input")
                    )
                    NumberField("Other Ded.", otherDeductions, { otherDeductions = it }, Modifier.weight(1f))
                }
                if (pendingAdvanceBalance > 0.0 || carryForwardVal > 0.0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Advance ledger balance: ${PayrollFormatters.formatInr(pendingAdvanceBalance)}  •  Carry-forward: ${PayrollFormatters.formatInr(carryForwardVal)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Payment Details
            GeneratorCard("Disbursement Details") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaymentStatus.entries.forEach { st ->
                        FilterChip(
                            selected = paymentStatus == st,
                            onClick = { paymentStatus = st },
                            label = { Text(st.label) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Bank Transfer", "UPI", "Cash").forEach { mode ->
                        FilterChip(
                            selected = paymentMode == mode,
                            onClick = { paymentMode = mode },
                            label = { Text(mode) }
                        )
                    }
                }
                DatePickerField(
                    label = "Payment Date",
                    isoDate = paymentDate,
                    onDateSelected = { paymentDate = it }
                )
                OutlinedTextField(
                    value = remarks,
                    onValueChange = { remarks = it.take(300) },
                    label = { Text("Remarks (Optional)") },
                    maxLines = 2,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (validationError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = validationError ?: "",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Button(
                onClick = { buildSlip()?.let { onSaveAndExport(it, PdfAction.SHARE) } },
                enabled = !isSaving,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_and_share_pdf_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Generating PDF...")
                } else {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Save & Share PDF", fontWeight = FontWeight.Bold)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { buildSlip()?.let { onSaveAndExport(it, PdfAction.WHATSAPP) } },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_and_whatsapp_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("WhatsApp")
                }
                OutlinedButton(
                    onClick = { buildSlip()?.let { onSaveAndExport(it, PdfAction.PREVIEW) } },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Preview PDF")
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

private fun formatCompactDecimal(value: Double): String {
    if (value == 0.0) return "0"
    return if (value % 1.0 == 0.0) value.roundToLong().toString()
    else String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
}

private fun daysInMonth(monthYear: String): Int {
    val parts = monthYear.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: return 30
    val month = parts.getOrNull(1)?.toIntOrNull() ?: return 30
    return Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
        set(Calendar.DAY_OF_MONTH, 1)
    }.getActualMaximum(Calendar.DAY_OF_MONTH)
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { raw -> onValueChange(raw.filter { it.isDigit() || it == '.' }) },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    )
}

@Composable
private fun GeneratorCard(
    title: String,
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
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}
