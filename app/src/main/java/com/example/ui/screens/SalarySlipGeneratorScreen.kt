package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.Employee
import com.example.data.model.PaymentStatus
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySlip
import com.example.ui.components.DatePickerField
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.SteelEmerald
import com.example.ui.viewmodel.PdfAction
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SalarySlipGeneratorScreen(
    employees: List<Employee>,
    preselectedEmployeeId: String?,
    isSaving: Boolean,
    onBack: () -> Unit,
    onAddEmployeeFirst: () -> Unit,
    onSaveAndExport: (SalarySlip, PdfAction?) -> Unit
) {
    val monthOptions = remember { PayrollFormatters.recentMonthOptions(18) }
    var selectedEmployee by remember(employees, preselectedEmployeeId) {
        mutableStateOf(
            employees.firstOrNull { it.id == preselectedEmployeeId } ?: employees.firstOrNull()
        )
    }
    var employeeMenuExpanded by remember { mutableStateOf(false) }
    var monthMenuExpanded by remember { mutableStateOf(false) }

    var selectedMonthPair by remember { mutableStateOf(monthOptions.first()) }
    var totalWorkingDays by remember { mutableStateOf("30") }
    var daysPresent by remember { mutableStateOf("30") }
    var autoProRata by remember { mutableStateOf(true) }
    var overtimeHours by remember { mutableStateOf("0") }

    var baseBasic by remember(selectedEmployee) {
        mutableStateOf(selectedEmployee?.baseMonthlySalary?.takeIf { it > 0 }?.roundToLong()?.toString().orEmpty())
    }
    var baseHra by remember(selectedEmployee) {
        mutableStateOf(selectedEmployee?.hraAmount?.takeIf { it > 0 }?.roundToLong()?.toString().orEmpty())
    }
    var conveyance by remember(selectedEmployee) {
        mutableStateOf(selectedEmployee?.otherAllowance?.takeIf { it > 0 }?.roundToLong()?.toString().orEmpty())
    }
    var overtimePay by remember { mutableStateOf("") }
    var bonus by remember { mutableStateOf("") }
    var otherEarnings by remember { mutableStateOf("") }

    var pfDeduction by remember { mutableStateOf("") }
    var esiDeduction by remember { mutableStateOf("") }
    var advanceDeduction by remember { mutableStateOf("") }
    var otherDeductions by remember { mutableStateOf("") }

    var paymentStatus by remember { mutableStateOf(PaymentStatus.PAID) }
    var paymentMode by remember { mutableStateOf("Bank Transfer") }
    var paymentDate by remember { mutableStateOf(PayrollFormatters.todayIso()) }
    var remarks by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val wDays = (totalWorkingDays.toDoubleOrNull() ?: 30.0).coerceIn(1.0, 31.0)
    val pDays = (daysPresent.toDoubleOrNull() ?: wDays).coerceIn(0.0, 31.0)
    val proRataFactor = if (autoProRata) (pDays / wDays).coerceIn(0.0, 1.5) else 1.0

    val earnedBasic = (baseBasic.toDoubleOrNull() ?: 0.0) * proRataFactor
    val earnedHra = (baseHra.toDoubleOrNull() ?: 0.0) * proRataFactor
    val earnedConv = (conveyance.toDoubleOrNull() ?: 0.0) * proRataFactor
    val otPayVal = overtimePay.toDoubleOrNull() ?: 0.0
    val bonusVal = bonus.toDoubleOrNull() ?: 0.0
    val otherEarnVal = otherEarnings.toDoubleOrNull() ?: 0.0
    val grossEarnings = earnedBasic + earnedHra + earnedConv + otPayVal + bonusVal + otherEarnVal

    val pfVal = pfDeduction.toDoubleOrNull() ?: 0.0
    val esiVal = esiDeduction.toDoubleOrNull() ?: 0.0
    val advVal = advanceDeduction.toDoubleOrNull() ?: 0.0
    val otherDedVal = otherDeductions.toDoubleOrNull() ?: 0.0
    val totalDeductions = pfVal + esiVal + advVal + otherDedVal
    val netPay = grossEarnings - totalDeductions

    fun buildSlip(): SalarySlip? {
        val emp = selectedEmployee
        if (emp == null) {
            validationError = "Please select an employee first."
            return null
        }
        validationError = null
        return SalarySlip(
            firmId = emp.firmId,
            firmName = emp.firmName,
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
            totalWorkingDays = wDays,
            daysPresent = pDays,
            overtimeHours = overtimeHours.toDoubleOrNull() ?: 0.0,
            basicSalary = earnedBasic,
            hra = earnedHra,
            conveyanceAllowance = earnedConv,
            overtimePay = otPayVal,
            bonus = bonusVal,
            otherEarnings = otherEarnVal,
            pfDeduction = pfVal,
            esiDeduction = esiVal,
            advanceDeduction = advVal,
            otherDeductions = otherDedVal,
            grossEarnings = grossEarnings,
            totalDeductions = totalDeductions,
            netPay = netPay,
            paymentStatus = paymentStatus.name,
            paymentMode = paymentMode,
            paymentDate = paymentDate,
            remarks = remarks.trim()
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Live Net Pay Preview Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(listOf(SteelEmerald, Color(0xFF115E59)))
                        )
                        .padding(18.dp)
                ) {
                    Column {
                        Text(
                            text = "LIVE NET PAYABLE",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFCCFBF1),
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = PayrollFormatters.formatInr(netPay),
                            style = MaterialTheme.typography.displaySmall.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = PayrollFormatters.amountInWordsIndian(netPay),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Gross: ${PayrollFormatters.formatInr(grossEarnings)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                color = Color(0xFFCCFBF1)
                            )
                            Text(
                                text = "Deductions: ${PayrollFormatters.formatInr(totalDeductions)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                color = Color(0xFFFDE68A)
                            )
                        }
                    }
                }
            }

            // Employee & Payroll Month Selector
            GeneratorCard("Employee & Period") {
                Box {
                    OutlinedTextField(
                        value = selectedEmployee?.let {
                            listOf(it.fullName, it.empCode).filter { s -> s.isNotBlank() }.joinToString(" • ")
                        }.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Select Employee") },
                        trailingIcon = {
                            IconButton(onClick = { employeeMenuExpanded = true }) {
                                Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Pick employee")
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { employeeMenuExpanded = true }
                            .testTag("slip_employee_selector")
                    )
                    DropdownMenu(
                        expanded = employeeMenuExpanded,
                        onDismissRequest = { employeeMenuExpanded = false }
                    ) {
                        employees.forEach { emp ->
                            DropdownMenuItem(
                                text = {
                                    Text("${emp.fullName} ${if (emp.empCode.isNotBlank()) "(${emp.empCode})" else ""}")
                                },
                                onClick = {
                                    selectedEmployee = emp
                                    employeeMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                Box {
                    OutlinedTextField(
                        value = selectedMonthPair.second,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Payroll Month") },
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

            // Attendance & Pro-Rata
            GeneratorCard("Attendance & Overtime") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField("Working Days", totalWorkingDays, { totalWorkingDays = it }, Modifier.weight(1f))
                    NumberField("Days Present", daysPresent, { daysPresent = it }, Modifier.weight(1f))
                    NumberField("OT Hours", overtimeHours, { overtimeHours = it }, Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto Pro-Rata Calculation",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Scales Basic, HRA & Allowance by days present / working days",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = autoProRata, onCheckedChange = { autoProRata = it })
                }
            }

            // Earnings
            GeneratorCard("Earnings (INR)") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField(
                        if (autoProRata) "Monthly Basic" else "Basic Salary",
                        baseBasic,
                        { baseBasic = it },
                        Modifier.weight(1f).testTag("slip_basic_input")
                    )
                    NumberField(
                        if (autoProRata) "Monthly HRA" else "HRA",
                        baseHra,
                        { baseHra = it },
                        Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField("Conveyance / Site", conveyance, { conveyance = it }, Modifier.weight(1f))
                    NumberField("Overtime Pay", overtimePay, { overtimePay = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField("Bonus / Incentive", bonus, { bonus = it }, Modifier.weight(1f))
                    NumberField("Other Earnings", otherEarnings, { otherEarnings = it }, Modifier.weight(1f))
                }
                if (autoProRata && proRataFactor != 1.0) {
                    Text(
                        text = "Pro-rated Basic earned: ${PayrollFormatters.formatInr(earnedBasic)} (${String.format("%.1f", proRataFactor * 100)}%)",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Deductions
            GeneratorCard("Deductions (INR)") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField("PF Deduction", pfDeduction, { pfDeduction = it }, Modifier.weight(1f))
                    NumberField("ESI Deduction", esiDeduction, { esiDeduction = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField("Advance Recovery", advanceDeduction, { advanceDeduction = it }, Modifier.weight(1f))
                    NumberField("Other Deductions", otherDeductions, { otherDeductions = it }, Modifier.weight(1f))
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

            // Action Buttons: Save & Share PDF, Save & WhatsApp, or Save Only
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
        label = { Text(label, maxLines = 1) },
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
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
